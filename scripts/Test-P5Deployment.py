"""Probe the Nginx entry of a running local Docker deployment."""

import argparse
import datetime as dt
import json
from pathlib import Path
import urllib.error
import urllib.request


ROOT = Path(__file__).resolve().parents[1]
DEFAULT_PORT = 18088
OPENER = urllib.request.build_opener(urllib.request.ProxyHandler({}))


def fetch(target, route):
    try:
        response = OPENER.open(target + route, timeout=6)
    except urllib.error.HTTPError as error:
        response = error
    except (urllib.error.URLError, TimeoutError):
        return None, {}, b''
    with response:
        return response.status, response.headers, response.read()


def save(target, file, rows):
    report = {'target': target, 'checked_utc': dt.datetime.now(dt.timezone.utc).isoformat(), 'checks': rows}
    file.parent.mkdir(parents=True, exist_ok=True)
    file.write_text(json.dumps(report, indent=2) + '\n', encoding='utf-8')
    for row in rows:
        print(f"{row['status']}: {row['check']}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--port', type=int, default=DEFAULT_PORT, help='Existing localhost frontend port')
    args = parser.parse_args()
    if not 1 <= args.port <= 65535:
        parser.error('--port must be between 1 and 65535')
    target = f'http://127.0.0.1:{args.port}'
    filename = 'deployment-http.json' if args.port == DEFAULT_PORT else f'deployment-http-{args.port}.json'
    from test_result_paths import result_run

    with result_run(f'non-functional/deployment/port-{args.port}/latest') as output:
        return check(target, output / filename)


def check(target, file):
    rows = []

    def expect(name, outcome, **evidence):
        rows.append({'check': name, 'status': 'PASS' if outcome else 'FAIL', **evidence})

    status, _, body = fetch(target, '/healthz')
    if status is None:
        save(target, file, [{'check': 'P5 frontend TCP/HTTP readiness', 'status': 'BLOCKED',
                            'reason': f'No accessible listener at {target}'}])
        return 2
    expect('Nginx health', status == 200 and body.strip() == b'ok', http=status)
    status, headers, body = fetch(target, '/')
    expect('Built Vue entry', status == 200 and b'/assets/' in body and b'/@vite/client' not in body, http=status)
    header_names = ('Content-Security-Policy', 'X-Frame-Options', 'X-Content-Type-Options',
                    'Referrer-Policy', 'Permissions-Policy')
    verified = [name for name in header_names if headers.get(name)]
    expect('Deployment response security headers', len(verified) == len(header_names), present=verified)
    status, _, body = fetch(target, '/api/v1/room-types')
    try:
        catalog_ok = status == 200 and isinstance(json.loads(body)['data'], list)
    except (ValueError, KeyError, TypeError):
        catalog_ok = False
    expect('Public catalog proxied to Java', catalog_ok, http=status)
    for route in ('/api/v1/auth/me', '/api/v1/admin/users'):
        status, _, _ = fetch(target, route)
        expect('Anonymous access ' + route, status == 401, http=status)
    for route in ('/__admin/mappings', '/api/v1/payment-callbacks/wiremock', '/src/main.ts', '/.env', '/assets/test.js.map'):
        status, _, _ = fetch(target, route)
        expect('Deployment boundary ' + route, status == 404, http=status)
    save(target, file, rows)
    return 1 if any(row['status'] == 'FAIL' for row in rows) else 0


if __name__ == '__main__':
    raise SystemExit(main())
