"""Run NF-01 through Nginx with an isolated Docker resource budget."""

import argparse
import datetime as dt
import importlib.util
import json
import os
from pathlib import Path
import re
import secrets
import shutil
import socket
import subprocess
import sys
import time

from test_result_paths import result_run


ROOT = Path(__file__).resolve().parents[1]
MIB = 1024 ** 2
CPU_MASK = '0-3'
STACK_LIMITS = {'backend': (2.5, 4096), 'mysql': (1, 3072),
                'frontend': (0.25, 256), 'wiremock': (0.25, 768)}
BACKEND_LIMITS = {'backend': (4, 8192)}
INSPECT_FORMAT = ('{{.HostConfig.NanoCpus}}|{{.HostConfig.Memory}}|{{.HostConfig.MemorySwap}}|'
                  '{{.HostConfig.CpusetCpus}}|{{.State.Status}}|{{.State.OOMKilled}}|'
                  '{{.RestartCount}}|{{.State.StartedAt}}')
CGROUP_FILES = ('cpu.max', 'memory.max', 'memory.swap.max', 'cpuset.cpus.effective')
CGROUP_COMMAND = (
    'set -eu; cd /sys/fs/cgroup; '
    f'for file in {" ".join(CGROUP_FILES)}; do cat "$file"; done'
)


def utc_now():
    return dt.datetime.now(dt.timezone.utc).isoformat()


def save(path, value):
    path.write_text(json.dumps(value, indent=2) + '\n', encoding='utf-8')


def docker(args, env, output, log='docker-commands.log', timeout=40):
    with (output / log).open('a', encoding='utf-8') as stream:
        stream.write(f'\n[{utc_now()}] docker {args[0]}\n')
        try:
            result = subprocess.run(['docker', *args], cwd=ROOT, env=env, capture_output=True,
                                    text=True, encoding='utf-8', errors='replace', timeout=timeout)
        except subprocess.TimeoutExpired as error:
            stream.write(f'Timed out after {timeout} seconds\n')
            raise RuntimeError(f'Docker command timed out. See {log}.') from error
        stream.write(result.stdout + result.stderr)
    if result.returncode:
        raise RuntimeError(f'Docker command returned {result.returncode}. See {log}.')
    return result.stdout.strip()


def prepare_compose(lab, version, limits):
    # Empty admin fields are required by the fixture, which verifies a fresh database.
    values = {
        'APP_VERSION': version, 'WEB_PORT': '28089', 'DEMO_DATA_ENABLED': 'false',
        'MYSQL_ROOT_PASSWORD': secrets.token_hex(24), 'MYSQL_PASSWORD': secrets.token_hex(24),
        'BOOTSTRAP_ADMIN_EMAIL': '', 'BOOTSTRAP_ADMIN_PASSWORD': '', 'SESSION_COOKIE_SECURE': 'false',
        'MAIL_HOST': 'disabled.invalid', 'MAIL_FROM': 'nf01@example.test',
        'MAIL_USERNAME': 'nf01@example.test', 'MAIL_PASSWORD': secrets.token_hex(24),
        'WIREMOCK_CALLBACK_SECRET': secrets.token_hex(32), 'WIREMOCK_CALLBACK_PREVIOUS_SECRET': '',
        'WALLET_PIN_PEPPER': secrets.token_hex(32), 'WALLET_PIN_PREVIOUS_PEPPER': '',
        'TRUSTED_EDGE_SECRET': secrets.token_hex(32),
    }
    config = lab / 'target.env'
    config.write_text(''.join(f'{key}={value}\n' for key, value in values.items()), encoding='utf-8')
    services = {name: {'restart': 'no'} for name in STACK_LIMITS}
    services['mysql']['ports'] = ['127.0.0.1:23307:3306']
    services['backend']['environment'] = {'JOBS_ENABLED': 'false', 'EMAIL_MODE': 'log'}
    for name, (cpus, memory_mib) in limits.items():
        memory = f'{memory_mib}m'
        services[name].update(cpus=cpus, cpuset=CPU_MASK, mem_limit=memory, memswap_limit=memory, cgroup='private')
    override = lab / 'limits.json'
    save(override, {'services': services})
    # Compose resolves variables from the shell before --env-file.
    env = {key: value for key, value in os.environ.items() if key.upper() not in values}
    compose = ['compose', '-p', lab.name, '--env-file', str(config),
               '-f', str(ROOT / 'config/compose.yaml'), '-f', str(override)]
    return compose, config, env


def preflight(env, output):
    info = docker(['info', '--format', '{{.ServerVersion}}|{{.OSType}}|{{.NCPU}}|{{.MemTotal}}|{{.CgroupVersion}}'],
                  env, output, 'docker-engine.log')
    version, os_type, cpus, memory, cgroup = info.split('|')
    save(output / 'docker-engine.json', {'version': version, 'os': os_type, 'cpus': int(cpus),
                                        'memory_bytes': int(memory), 'cgroup_version': cgroup})
    if os_type != 'linux' or cgroup != '2':
        raise RuntimeError('Use the Docker Desktop Linux engine with cgroup v2.')
    if int(cpus) < 4 or int(memory) < 8192 * MIB:
        raise RuntimeError('The Docker VM must expose at least four CPUs and 8 GiB. See docker-engine.json and the runbook.')
    if not shutil.which('java') or not all(importlib.util.find_spec(name) for name in ('bcrypt', 'requests')):
        raise RuntimeError('The existing performance fixture needs Java, bcrypt and requests.')
    maven_cache = Path.home() / '.m2/repository/com/mysql/mysql-connector-j'
    if not any(maven_cache.glob('*/*[0-9].jar')):
        raise RuntimeError('The MySQL JDBC driver is missing from the local Maven cache.')
    for port in (28089, 23307):
        with socket.socket() as probe:
            probe.settimeout(1)
            if probe.connect_ex(('127.0.0.1', port)) == 0:
                raise RuntimeError(f'Loopback port {port} is already in use. Free the port before retrying.')


def observe_resources(compose, containers, limits, env, output, phase):
    observed = {}
    for service, container in containers.items():
        inspect = docker(['inspect', '--format', INSPECT_FORMAT, container], env, output)
        cpu, mem, mem_swap, mask, state, oom, restarts, started = inspect.split('|')
        observed[service] = {'container': container, 'nano_cpus': int(cpu), 'memory_bytes': int(mem),
                             'memory_and_swap_bytes': int(mem_swap), 'cpuset': mask, 'state': state,
                             'oom_killed': oom == 'true', 'restarts': int(restarts), 'started_at': started}
        if service in limits and state == 'running':
            values = docker(compose + ['exec', '-T', service, 'sh', '-c', CGROUP_COMMAND], env, output).splitlines()
            observed[service]['cgroup'] = dict(zip(CGROUP_FILES, values, strict=True))
    save(output / f'resources-{phase}.json', {'utc': utc_now(), 'services': observed})
    return observed


def limits_match(observed, limits):
    for service, (cpus, memory_mib) in limits.items():
        row = observed[service]
        direct = (row['nano_cpus'], row['memory_bytes'], row['memory_and_swap_bytes'], row['cpuset'])
        memory = memory_mib * MIB
        cgroup = row.get('cgroup', {})
        if direct != (int(cpus * 1_000_000_000), memory, memory, CPU_MASK) or set(cgroup) != set(CGROUP_FILES):
            return False
        quota, period = cgroup['cpu.max'].split()
        if (quota == 'max' or int(quota) != cpus * int(period)
                or cgroup['memory.max'] != str(memory) or cgroup['memory.swap.max'] != '0'
                or cgroup['cpuset.cpus.effective'] != CPU_MASK):
            return False
    return True


def healthy_run(before, after):
    return all(row['state'] == 'running' and not row['oom_killed'] and row['restarts'] == 0
               and row['started_at'] == before[service]['started_at'] for service, row in after.items())


def run_workload(config, containers, env, output):
    command = [sys.executable, '-B', '-u', str(ROOT / 'scripts/Test-P5Performance.py'),
               '--target', '--config', str(config), '--output', str(output)]
    deadline = time.monotonic() + 600
    samples = 0
    with (output / 'performance-run.log').open('wb') as log:
        with subprocess.Popen(command, cwd=ROOT, env=env, stdout=log, stderr=subprocess.STDOUT) as process:
            try:
                while process.poll() is None:
                    try:
                        docker(['stats', '--no-stream', '--format', '{{json .}}', *containers.values()],
                               env, output, 'resource-samples.log', timeout=10)
                        samples += 1
                    except RuntimeError as error:
                        print(error, flush=True)
                    remaining = deadline - time.monotonic()
                    if remaining <= 0:
                        raise RuntimeError('The fixture and workload did not finish within 10 minutes.')
                    try:
                        process.wait(timeout=min(15, remaining))
                    except subprocess.TimeoutExpired:
                        continue
            finally:
                if process.poll() is None:
                    process.kill()
                    process.wait()
    return process.returncode, samples


def run(args, output):
    started = utc_now()
    scope = args.scope
    limits = STACK_LIMITS if scope == 'stack' else BACKEND_LIMITS
    lab = ROOT / '.local' / f'hb-nf01-{secrets.token_hex(8)}'
    lab_created = False
    resources_verified = False
    startup_attempted = False
    status = 'BLOCKED'
    message = 'Run did not reach the workload.'
    cleanup = 'not-needed'
    print(f'Evidence: {output}', flush=True)
    try:
        lab.mkdir(parents=True)
        lab_created = True
        compose, config, env = prepare_compose(lab, args.version, limits)
        save(output / 'limits-plan.json', {'scope': scope, 'cpuset': CPU_MASK, 'services': limits})
        preflight(env, output)
        docker(compose + ['config', '--quiet'], env, output)
        names = docker(compose + ['config', '--images'], env, output).splitlines()
        images = {name: docker(['image', 'inspect', '--format', '{{.Id}}', name], env, output)
                  for name in names}
        save(output / 'images.json', images)
        print('Starting the isolated Compose project and verifying runtime limits.', flush=True)
        startup_attempted = True
        docker(compose + ['up', '-d', '--no-build', '--pull', 'never', '--wait', '--wait-timeout', '300'],
               env, output, 'startup.log', timeout=330)
        containers = {name: docker(compose + ['ps', '-q', name], env, output) for name in STACK_LIMITS}
        if any(not re.fullmatch(r'[0-9a-f]{12,64}', identifier) for identifier in containers.values()):
            raise RuntimeError('Expected one running container for each test service.')
        before = observe_resources(compose, containers, limits, env, output, 'before')
        if not limits_match(before, limits):
            raise RuntimeError('Docker and cgroup limits did not match the plan. See resources-before.json.')
        print('Limits verified. Seeding fresh MySQL and running 50 sessions for five minutes.', flush=True)
        workload_exit, samples = run_workload(config, containers, env, output)
        after = observe_resources(compose, containers, limits, env, output, 'after')
        resources_verified = limits_match(after, limits) and samples > 0
        performance = output / 'performance.json'
        if not healthy_run(before, after):
            status, message = 'FAIL', 'A service stopped, restarted or was OOM-killed. See resources-after.json.'
        elif not resources_verified:
            message = 'Resource evidence is incomplete. See resources-after.json and resource-samples.log.'
        elif performance.is_file():
            report = json.loads(performance.read_text(encoding='utf-8'))
            metrics = report['metrics']
            if workload_exit != 0 or not report['meets_http_latency_and_error_threshold']:
                status, message = 'FAIL', 'The HTTP latency or response threshold was not met.'
            elif metrics['availability']['samples'] != metrics['bookings']['samples']:
                message = 'The two endpoints did not receive equal sample counts. See performance.json.'
            else:
                status, message = 'PASS', 'Verified resource limits, balanced workload and HTTP thresholds.'
        else:
            message = 'No latency report was produced. See performance-run.log.'
    except (OSError, ValueError, RuntimeError, KeyError) as error:
        message = str(error)
    finally:
        if startup_attempted:
            # Only the randomly named test project's containers and disposable volumes are removed.
            try:
                docker(compose + ['down', '--volumes', '--timeout', '25'], env, output, 'cleanup.log', timeout=90)
                cleanup = 'removed'
            except (OSError, RuntimeError):
                cleanup = 'failed'
        if cleanup != 'failed' and lab_created:
            for name in ('target.env', 'limits.json'):
                (lab / name).unlink(missing_ok=True)
            lab.rmdir()
        summary = {'caseId': 'NF-01-TARGET', 'scope': scope, 'project': lab.name, 'version': args.version,
                   'started_utc': started, 'finished_utc': utc_now(), 'status': status, 'message': message,
                   'resources_verified': resources_verified, 'cleanup': cleanup}
        save(output / 'summary.json', summary)
        print(f'[{status}] {message}', flush=True)
        if cleanup == 'failed':
            print(f'Cleanup failed. See cleanup.log. Test configuration is in {lab}.', flush=True)
    return 0 if status == 'PASS' and cleanup != 'failed' else 1


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--scope', choices=('stack', 'backend'), default='stack')
    parser.add_argument('--version', default='local-v1', help='Existing backend and frontend image tag')
    args = parser.parse_args()
    if not re.fullmatch(r'[A-Za-z0-9_][A-Za-z0-9_.-]{0,127}', args.version):
        parser.error('Invalid Docker image tag')
    suite = 'non-functional/NF-01-TARGET'
    if args.scope == 'backend':
        suite += '/backend-container'
    with result_run(f'{suite}/latest') as output:
        return run(args, output)


if __name__ == '__main__':
    sys.exit(main())
