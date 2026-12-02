"""Collect JaCoCo coverage without resolving a Maven coverage plugin."""

import argparse
import datetime as dt
import hashlib
import io
import json
import os
from pathlib import Path, PurePosixPath
import shutil
import subprocess
import urllib.error
import urllib.request
from xml.etree import ElementTree as ET
from zipfile import BadZipFile, ZipFile


ROOT = Path(__file__).resolve().parents[1]
BACKEND = ROOT / 'backend'
from test_result_paths import result_run
VERSION = '0.8.12'
PACKAGE = f'jacoco-{VERSION}.zip'
DOWNLOADS = (
    f'https://github.com/jacoco/jacoco/releases/download/v{VERSION}/{PACKAGE}',
    f'https://repo.maven.apache.org/maven2/org/jacoco/jacoco/{VERSION}/{PACKAGE}',
)
ARCHIVE_LIMIT = 16 * 1024 * 1024


def find_tools(archive):
    entries = {}
    for filename in ('jacocoagent.jar', 'jacococli.jar'):
        names = [entry for entry in archive.namelist()
                 if PurePosixPath(entry).parts[-2:] == ('lib', filename)]
        if len(names) != 1:
            raise ValueError(f'JaCoCo release must contain one lib/{filename}')
        if archive.getinfo(names[0]).file_size > ARCHIVE_LIMIT:
            raise ValueError(f'Unexpected JaCoCo release entry size: {filename}')
        entries[filename] = names[0]
    return entries


def setup_tools(build, supplied):
    cached = ROOT / '.local' / PACKAGE
    release = supplied or cached
    source = 'local release archive'
    if not release.is_file():
        if supplied:
            raise FileNotFoundError(supplied)
        failures = []
        for url in DOWNLOADS:
            try:
                with urllib.request.urlopen(url, timeout=20) as response:
                    artifact = response.read(ARCHIVE_LIMIT + 1)
                if len(artifact) > ARCHIVE_LIMIT:
                    raise ValueError('JaCoCo release archive is larger than expected')
                with ZipFile(io.BytesIO(artifact)) as downloaded:
                    find_tools(downloaded)
                cached.parent.mkdir(parents=True, exist_ok=True)
                cached.write_bytes(artifact)
                source = url
                break
            except (OSError, ValueError, BadZipFile) as error:
                attempt = f'{url}: {error}'
                failures.append(attempt)
                print(f'JaCoCo download failed from {attempt}', flush=True)
        else:
            raise RuntimeError(f'Download the official {PACKAGE} and supply it with --zip. ' + ' | '.join(failures))
    with ZipFile(release) as archive:
        for filename, entry in find_tools(archive).items():
            with archive.open(entry) as data, (build / filename).open('wb') as target:
                shutil.copyfileobj(data, target)
    cli = build / 'jacococli.jar'
    version = subprocess.check_output(['java', '-jar', str(cli), 'version'], text=True).strip()
    if version != VERSION and not version.startswith(VERSION + '.'):
        raise ValueError(f'Unexpected JaCoCo CLI version {version}')
    with release.open('rb') as archive:
        digest = hashlib.file_digest(archive, 'sha256').hexdigest()
    return version, source, digest


def p3_mysql_password():
    config = ROOT / '.local/development.test.env'
    values = {}
    for line in config.read_text(encoding='utf-8-sig').splitlines():
        key, separator, value = line.strip().partition('=')
        if separator and key in ('MYSQL_PORT', 'MYSQL_ROOT_PASSWORD'):
            values[key] = value.strip().strip('"').strip("'")
    if values.get('MYSQL_PORT') != '13307' or not values.get('MYSQL_ROOT_PASSWORD'):
        raise ValueError('Expected P3 MySQL host port 13307 and its private admin setting')
    return values['MYSQL_ROOT_PASSWORD']


def run_logged(args, log, env=None):
    with log.open('wb') as output:
        run = subprocess.run(args, cwd=ROOT, env=env, stdout=output, stderr=subprocess.STDOUT)
    if run.returncode != 0:
        raise RuntimeError(f'Process exited {run.returncode}; see {log.relative_to(ROOT)}')


def run_coverage(args, build, output):
    java_version, source, archive_sha = setup_tools(build, args.zip)
    relative = build.relative_to(BACKEND).as_posix()
    # Surefire and Failsafe fork from the backend module, so JVM paths here do not need spaces or escaping.
    agent = f'-javaagent:{relative}/jacocoagent.jar=destfile={relative}/jacoco.exec,append=true,includes=com.holidaybooking.backend.*'
    env = os.environ.copy()
    if args.p3_mysql:
        env['HOLIDAY_TEST_MYSQL_ROOT_PASSWORD'] = p3_mysql_password()
    else:
        env.pop('HOLIDAY_TEST_MYSQL_ROOT_PASSWORD', None)
    maven = BACKEND / ('mvnw.cmd' if os.name == 'nt' else 'mvnw')
    run_logged([str(maven), '-B', '-o', '-Daether.syncContext.named.factory=rwlock-local',
                '-Daether.syncContext.named.nameMapper=static', '-f', str(BACKEND / 'pom.xml'),
                f'-Dbackend.build.directory={build}', f'-Dtest.results.directory={output / "assertions"}',
                f'-DargLine={agent}', 'test', 'failsafe:integration-test', 'failsafe:verify'],
               output / 'maven.log', env)
    evidence = ['surefire-reports', 'failsafe-reports']
    for folder in evidence:
        reports = build / folder
        if not reports.is_dir():
            raise RuntimeError(f'Missing JUnit evidence from {folder}')
        shutil.copytree(reports, output / folder)
    exec_file = build / 'jacoco.exec'
    if not exec_file.is_file() or exec_file.stat().st_size == 0:
        raise RuntimeError('JaCoCo agent produced no execution data')
    shutil.copyfile(exec_file, output / 'jacoco.exec')
    report = output / 'jacoco'
    report.mkdir()
    run_logged(['java', '-jar', str(build / 'jacococli.jar'), 'report', str(exec_file),
                '--classfiles', str(build / 'classes'), '--sourcefiles', str(BACKEND / 'src/main/java'),
                '--encoding', 'UTF-8', '--html', str(report), '--xml', str(report / 'jacoco.xml')],
               output / 'jacoco.log')
    xml_report = ET.parse(report / 'jacoco.xml').getroot()

    def counter_values(node):
        return {counter.attrib['type']: {key: int(counter.attrib[key]) for key in ('covered', 'missed')}
                for counter in node.findall('counter')}

    counters = counter_values(xml_report)
    if not counters['LINE']['covered'] or not counters['BRANCH']['covered'] or not (report / 'index.html').is_file():
        raise RuntimeError('JaCoCo did not produce measurable line and branch coverage')
    return {'status': 'PASS', 'jacoco_cli_version': java_version, 'source': source, 'archive_sha256': archive_sha,
            'database': 'P3 MySQL with fresh isolated test schemas' if args.p3_mysql else 'Testcontainers',
            'counters': counters,
            'packages': {package.attrib['name']: counter_values(package) for package in xml_report.findall('package')}}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--p3-mysql', action='store_true', help='Reuse the running P3 MySQL on port 13307')
    parser.add_argument('--zip', type=Path, help=f'Path to the official {PACKAGE} if download is restricted')
    args = parser.parse_args()
    stamp = dt.datetime.now().strftime('run-%Y%m%d-%H%M%S-%f')
    build = BACKEND / 'target' / 'coverage' / stamp
    build.mkdir(parents=True)
    with result_run('non-functional/coverage/latest') as output:
        return write_coverage(args, build, output)


def write_coverage(args, build, output):
    try:
        summary = run_coverage(args, build, output)
    except (OSError, ValueError, RuntimeError, KeyError, BadZipFile, ET.ParseError, subprocess.SubprocessError) as error:
        summary = {'status': 'INCOMPLETE', 'reason': str(error)}
    (output / 'summary.json').write_text(json.dumps(summary, indent=2) + '\n', encoding='utf-8')
    print(f"{summary['status']}: {output.relative_to(ROOT)}", flush=True)
    if summary['status'] != 'PASS':
        print(summary['reason'], flush=True)
        return 1
    return 0


if __name__ == '__main__':
    raise SystemExit(main())
