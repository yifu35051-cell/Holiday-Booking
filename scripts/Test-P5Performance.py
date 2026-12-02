"""Benchmark two read APIs against an isolated local or deployment fixture."""

import argparse
import collections
from concurrent.futures import ThreadPoolExecutor
import datetime as dt
import hashlib
import json
import math
import os
from pathlib import Path
import platform
import secrets
import socket
import subprocess
import time
from urllib.parse import urlencode

import bcrypt
import requests


ROOT = Path(__file__).resolve().parents[1]
from test_result_paths import result_run
TEST_CONFIG = ROOT / '.local/development.test.env'
APP_JAR = ROOT / 'backend/target/backend-0.0.1-SNAPSHOT.jar'
BASE = 'http://127.0.0.1:18082'
SESSION_COUNT = 50
SECONDS = 300


def read_config(path):
    values = {}
    for line in path.read_text(encoding='utf-8-sig').splitlines():
        key, equals, value = line.strip().partition('=')
        if equals and not key.startswith('#'):
            values[key] = value.strip().strip("'").strip('"')
    return values


def new_session():
    session = requests.Session()
    session.trust_env = False
    return session


def at(route):
    return BASE + '/api/v1' + route


def envelope(response):
    response.raise_for_status()
    return response.json()['data']


def login(number, password):
    with new_session() as session:
        csrf = envelope(session.get(at('/auth/csrf'), timeout=8))
        response = envelope(session.post(at('/auth/login'), timeout=10,
            headers={csrf['headerName']: csrf['token']},
            json={'email': f'p5-load-{number}@example.test', 'password': password, 'portalRole': 'CUSTOMER'}))
        if response['role'] != 'CUSTOMER' or int(response['id']) != number:
            raise AssertionError('Session login returned an unexpected account')
        return session.cookies.copy()


def establish_sessions(password):
    # Preserve the application's normal IP-based 20-logins/minute restriction.
    cookies = []
    for first, last in ((1, 20), (21, 40), (41, 50)):
        if cookies:
            time.sleep(61 - time.time() % 60)
        for number in range(first, last + 1):
            cookies.append(login(number, password))
        print(f'{len(cookies)} customer sessions authenticated', flush=True)
    return cookies


def run_fixture(connector, env, operation):
    subprocess.run(['java', '-cp', str(connector), str(ROOT / 'scripts/P5PerformanceFixture.java'), operation],
                   env=env, cwd=ROOT, check=True, timeout=65)


def wait_ready(app):
    deadline = time.monotonic() + 100
    with new_session() as session:
        while time.monotonic() < deadline and app.poll() is None:
            try:
                if session.get(BASE + '/actuator/health/readiness', timeout=3).status_code == 200:
                    return
            except requests.RequestException:
                pass
            time.sleep(2)
    raise RuntimeError('Isolated performance backend failed to start. See performance-backend.log.')


def observe(session, route, validate):
    started = time.perf_counter()
    try:
        response = session.get(at(route), timeout=7)
        status = str(response.status_code)
        valid = response.ok and validate(response.json()['data'])
    except (requests.RequestException, ValueError, KeyError, TypeError):
        status, valid = 'transport_or_response_error', False
    return round((time.perf_counter() - started) * 1000, 3), status, valid


def benchmark(cookies):
    day = dt.datetime.now(dt.timezone.utc).date() + dt.timedelta(days=14)
    query = urlencode({'checkIn': day, 'checkOut': day + dt.timedelta(days=1), 'guestsPerRoom': 2, 'rooms': 1})
    routes = {
        'availability': ('/availability?' + query, lambda rows: sum(row['availableRooms'] for row in rows) == 50),
        'bookings': ('/bookings?page=0&size=20', lambda data: data['total'] == 200 and len(data['items']) == 20),
    }
    def session_worker(item):
        index, cookie = item
        results = []
        with new_session() as session:
            session.cookies.update(cookie)
            # Spread the first requests and alternate the starting endpoint for an equal workload.
            due = started + index / SESSION_COUNT
            while due < stop:
                time.sleep(max(0, due - time.monotonic()))
                if time.monotonic() >= stop:
                    break
                endpoint = ('availability', 'bookings')[(index + len(results)) % 2]
                delay, status, valid = observe(session, *routes[endpoint])
                results.append((endpoint, delay, status, valid))
                due = max(due + 1, time.monotonic())
        return results

    with new_session() as session:
        session.cookies.update(cookies[0])
        for name, route in routes.items():
            _, status, valid = observe(session, *route)
            if not valid:
                raise AssertionError(f'Benchmark smoke check failed for {name}: {status}')
        for _ in range(25):
            for route in routes.values():
                _, _, valid = observe(session, *route)
                if not valid:
                    raise AssertionError('Benchmark warm-up failed')
    print(f'Running {SESSION_COUNT} paced sessions for {SECONDS} seconds...', flush=True)
    started = time.monotonic() + 2
    stop = started + SECONDS
    with ThreadPoolExecutor(max_workers=SESSION_COUNT) as pool:
        rows = [row for session_rows in pool.map(session_worker, enumerate(cookies)) for row in session_rows]

    reported = {}
    for endpoint in routes:
        selected = [row for row in rows if row[0] == endpoint]
        latencies = sorted(row[1] for row in selected)
        if not latencies:
            raise AssertionError(f'No samples for {endpoint}')
        histogram = dict(collections.Counter(row[2] for row in selected))
        reported[endpoint] = {'samples': len(latencies), 'p50_ms': latencies[math.ceil(len(latencies) * 0.50) - 1],
            'p95_ms': latencies[math.ceil(len(latencies) * 0.95) - 1], 'max_ms': latencies[-1],
            'invalid_responses': sum(not row[3] for row in selected), 'http_counts': histogram}
    return reported


def jdbc_connector():
    root = Path(os.environ['USERPROFILE']) / '.m2/repository/com/mysql/mysql-connector-j'
    candidates = sorted(root.glob('*/*[0-9].jar'), key=lambda file: file.stat().st_mtime, reverse=True)
    if not candidates:
        raise RuntimeError('The cached MySQL JDBC driver is required')
    return candidates[0]


def run_target(config_path, output):
    global BASE
    config = read_config(config_path)
    if config.get('WEB_PORT') != '28089' or config.get('DEMO_DATA_ENABLED') != 'false':
        raise ValueError('Use the dedicated, unseeded NF-01-TARGET deployment on 28089/23307')
    BASE = 'http://127.0.0.1:28089'
    output.mkdir(parents=True, exist_ok=True)
    result_file = output / 'performance.json'
    if result_file.exists():
        raise FileExistsError('Choose a new evidence directory and fresh database for each run')

    password = 'P5!a' + secrets.token_hex(20)
    fixture_env = dict(os.environ, P5_SCHEMA='holiday_booking', P5_DB_USER='holiday_booking',
                       P5_DB_PASSWORD=config['MYSQL_PASSWORD'],
                       P5_SYNTHETIC_PASSWORD_HASH=bcrypt.hashpw(password.encode(), bcrypt.gensalt(rounds=12)).decode())
    connector = jdbc_connector()
    run_fixture(connector, fixture_env, 'seed-target')
    cookies = establish_sessions(password)
    result = {
        'case': 'NF-01-TARGET', 'entry': BASE, 'utc_start': dt.datetime.now(dt.timezone.utc).isoformat(),
        'dataset': {'rooms': 100, 'bookings': 10000, 'customers': 50},
        'sessions': SESSION_COUNT, 'duration_seconds': SECONDS,
        'pacing': 'one request per second per session; alternating endpoints',
        'jdbc_jar': connector.name, 'metrics': benchmark(cookies),
        'utc_end': dt.datetime.now(dt.timezone.utc).isoformat(),
    }
    passed = all(metric['p95_ms'] <= 2000 and metric['invalid_responses'] == 0
                 for metric in result['metrics'].values())
    result['meets_http_latency_and_error_threshold'] = passed
    rendered = json.dumps(result, indent=2)
    result_file.write_text(rendered + '\n', encoding='utf-8')
    print(rendered, flush=True)
    return 0 if passed else 1


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--target', action='store_true', help='Use the dedicated Compose test target')
    parser.add_argument('--config', type=Path, help='Dedicated target configuration file')
    parser.add_argument('--output', type=Path, help='Evidence directory for the target run')
    args = parser.parse_args()
    if args.target:
        if not args.config:
            parser.error('--target requires --config')
        if args.output:
            return run_target(args.config, args.output)
        with result_run('non-functional/NF-01-TARGET/latest') as output:
            return run_target(args.config, output)
    if args.config or args.output:
        parser.error('--config and --output require --target')
    with result_run('non-functional/performance/local/latest') as output:
        return run_local(output)


def run_local(output):
    config = read_config(TEST_CONFIG)
    if (config.get('MYSQL_PORT'), config.get('SERVER_PORT')) != ('13307', '18080'):
        raise ValueError('The dedicated P3 MySQL configuration is required')
    with socket.socket() as check:
        if check.connect_ex(('127.0.0.1', 18082)) == 0:
            raise RuntimeError('The isolated performance port 18082 is already in use')
    run = secrets.token_hex(4)
    password = 'P5!a' + secrets.token_hex(20)
    if not APP_JAR.is_file():
        raise RuntimeError('Build the backend first')
    connector = jdbc_connector()
    env = {k: v for k, v in os.environ.items() if not k.upper().startswith(('DB_', 'BOOTSTRAP_', 'SPRING_', 'BOOKING_', 'MAIL_', 'JAVA_TOOL_OPTIONS', 'JDK_JAVA_OPTIONS'))}
    env.update(P5_ROOT_PASSWORD=config['MYSQL_ROOT_PASSWORD'], P5_SCHEMA='holiday_booking_perf_' + run,
               P5_DB_USER='p5_' + run, P5_DB_PASSWORD=secrets.token_hex(24),
               P5_SYNTHETIC_PASSWORD_HASH=bcrypt.hashpw(password.encode(), bcrypt.gensalt(rounds=12)).decode())
    run_fixture(connector, env, 'prepare')
    (output / 'performance-environment.json').write_text(json.dumps({'schema': env['P5_SCHEMA'], 'port': 18082,
        'fixture_id': run, 'jdbc_jar': connector.name}, indent=2)+'\n', encoding='utf-8')
    app_env = {k: v for k, v in env.items() if not k.startswith('P5_')}
    app_env.update(SPRING_PROFILES_ACTIVE='local', SERVER_ADDRESS='127.0.0.1', SERVER_PORT='18082',
                   DB_URL='jdbc:mysql://127.0.0.1:13307/' + env['P5_SCHEMA'] + '?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true',
                   DB_USERNAME=env['P5_DB_USER'], DB_PASSWORD=env['P5_DB_PASSWORD'], PAYMENT_MODE='disabled',
                   EMAIL_MODE='disabled', JOBS_ENABLED='false', DEMO_DATA_ENABLED='false', API_DOCS_ENABLED='false',
                   SESSION_COOKIE_SECURE='false')
    with (output / 'performance-backend.log').open('wb') as log:
        app = subprocess.Popen(['java', '-XX:ActiveProcessorCount=4', '-Xmx2g', '-jar', str(APP_JAR)], env=app_env,
                               cwd=ROOT, stdout=log, stderr=subprocess.STDOUT)
        try:
            wait_ready(app)
            run_fixture(connector, env, 'seed')
            metrics = benchmark(establish_sessions(password))
        finally:
            app.terminate()
            app.wait(timeout=30)

    with APP_JAR.open('rb') as archive:
        jar_digest = hashlib.file_digest(archive, 'sha256').hexdigest()
    result = {'scenario': 'NFR01', 'scope': 'Local Java + container MySQL; no Nginx in this run',
              'dataset': {'rooms': 100, 'bookings': 10000, 'customers': 50},
              'sessions': SESSION_COUNT, 'duration_seconds': SECONDS, 'pacing': 'one request per second per session; alternating endpoints',
              'utc': dt.datetime.now(dt.timezone.utc).isoformat(), 'os': platform.platform(),
              'host_logical_processors': os.cpu_count(), 'jvm_processors': 4, 'jvm_max_heap_gib': 2,
              'backend_jar_sha256': jar_digest,
              'metrics': metrics, 'meets_http_latency_and_error_threshold': all(m['p95_ms'] <= 2000 and m['invalid_responses'] == 0 for m in metrics.values())}
    (output / 'performance.json').write_text(json.dumps(result, indent=2)+'\n', encoding='utf-8')
    print(json.dumps(result, indent=2), flush=True)


if __name__ == '__main__':
    raise SystemExit(main())
