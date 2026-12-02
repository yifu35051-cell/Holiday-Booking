"""Restore the synthetic performance database into a fresh schema and verify the restored data."""

import datetime as dt
import hashlib
import json
import os
from pathlib import Path
import re
import secrets
import shutil
import subprocess
import time


ROOT = Path(__file__).resolve().parents[1]
from test_result_paths import result_run


def settings():
    values = {}
    config = ROOT / '.local/development.test.env'
    for raw in config.read_text(encoding='utf-8-sig').splitlines():
        key, separator, value = raw.strip().partition('=')
        if separator and not key.startswith('#'):
            values[key] = value.strip().strip("'").strip('"')
    if values.get('MYSQL_PORT') != '13307':
        raise ValueError('The isolated MySQL service on port 13307 is required')
    return values


def main():
    mysql, dump = shutil.which('mysql'), shutil.which('mysqldump')
    if not mysql or not dump:
        raise RuntimeError('The MySQL CLI clients mysql and mysqldump must be on PATH')
    source = json.loads((RESULT / 'performance-environment.json').read_text(encoding='utf-8'))['schema']
    if not re.fullmatch(r'holiday_booking_perf_[a-f0-9]{8}', source):
        raise ValueError('Restore input must be the synthetic performance database')
    target = 'holiday_booking_restore_' + secrets.token_hex(4)
    options = ['--protocol=TCP', '--host=127.0.0.1', '--port=13307', '--user=root', '--default-character-set=utf8mb4']
    env = os.environ | {'MYSQL_PWD': settings()['MYSQL_ROOT_PASSWORD']}

    def execute(sql, schema=None):
        command = [mysql, *options, '--batch', '--skip-column-names', '-e', sql]
        if schema:
            command.append(schema)
        output = subprocess.run(command, env=env, check=True, capture_output=True, timeout=40)
        return output.stdout.decode('utf-8').splitlines()

    checks = {
        'counts': 'select (select count(*) from room),(select count(*) from booking),(select count(*) from room_night),(select count(*) from booking_revision),(select count(*) from user_account)',
        'migrations': 'select installed_rank,version,checksum,success from flyway_schema_history order by installed_rank',
        'booking_sample': 'select b.id,b.status,b.check_in,b.total_amount,r.room_number from booking b join booking_room r on r.id=b.id where b.id in (1,5000,9999,10000) order by b.id',
        'foreign_keys': 'select count(*) from information_schema.table_constraints where constraint_schema=database() and constraint_type=\'FOREIGN KEY\'',
        'orphan_bookings': 'select count(*) from booking b left join user_account u on u.id=b.user_id left join booking_quote q on q.id=b.quote_id where u.id is null or q.id is null',
    }
    before = {key: execute(query, source) for key, query in checks.items()}
    if before['counts'] != ['100\t10000\t10000\t10000\t50']:
        raise AssertionError('Unexpected source fixture. The restore exercise requires the full test dataset')

    private = ROOT / '.local/p5-tools'
    private.mkdir(parents=True, exist_ok=True)
    archive = private / (source + '.sql')
    started = time.monotonic()
    with archive.open('wb') as out:
        subprocess.run([dump, *options, '--single-transaction', '--set-gtid-purged=OFF',
                        '--no-tablespaces', '--column-statistics=0', '--skip-add-drop-table', source],
                       env=env, stdout=out, check=True, timeout=100)
    backup_seconds = round(time.monotonic() - started, 3)
    with archive.open('rb') as stream:
        digest = hashlib.file_digest(stream, 'sha256').hexdigest()
    execute(f'create database {target} character set utf8mb4 collate utf8mb4_0900_ai_ci')
    started = time.monotonic()
    with archive.open('rb') as stream:
        subprocess.run([mysql, *options, target], env=env, stdin=stream, check=True, timeout=110)
    restore_seconds = round(time.monotonic() - started, 3)
    after = {key: execute(query, target) for key, query in checks.items()}
    passed = before == after and after['orphan_bookings'] == ['0']
    result = {'case': 'NF-03 backup restore', 'status': 'PASS' if passed else 'FAIL',
              'database_version': execute('select version()')[0], 'utc': dt.datetime.now(dt.timezone.utc).isoformat(),
              'scope': 'Fresh schema on the isolated test MySQL server', 'source': source, 'restored_schema': target,
              'archive_bytes': archive.stat().st_size, 'sha256': digest,
              'backup_seconds': backup_seconds, 'restore_seconds': restore_seconds,
              'counts_key': ['room', 'booking', 'room_night', 'booking_revision', 'customer'], 'before': before, 'after': after}
    with result_run('integration/database-restore/latest') as output:
        (output / 'database-restore.json').write_text(json.dumps(result, indent=2) + '\n', encoding='utf-8')
    print(f"{result['status']} database restore; backup {backup_seconds}s, restore {restore_seconds}s")
    if not passed:
        raise SystemExit(1)


if __name__ == '__main__':
    main()
