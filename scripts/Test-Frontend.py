"""Run the frontend suite and save its console, exit code and native reports."""

from datetime import datetime, timezone
import json
from pathlib import Path
import subprocess
import sys

from test_result_paths import result_run


FRONTEND = Path(__file__).resolve().parents[1] / 'frontend'
SUITES = {
    'unit': ('unit/frontend/latest', 'vitest/vitest.mjs', 'run'),
    'e2e': ('api/portal-contract/latest', '@playwright/test/cli.js', 'test'),
}


def main():
    sys.stdout.reconfigure(encoding='utf-8', errors='replace')
    suite, *options = sys.argv[1:]
    directory, executable, command = SUITES[suite]
    cli = FRONTEND / 'node_modules' / executable
    started = datetime.now(timezone.utc).isoformat()
    code = 1
    with result_run(directory) as output:
        try:
            with (output / 'console.log').open('wb') as log:
                with subprocess.Popen(['node', cli, command, *options], cwd=FRONTEND,
                                      stdout=subprocess.PIPE, stderr=subprocess.STDOUT) as process:
                    for line in process.stdout:
                        log.write(line)
                        print(line.decode('utf-8', errors='replace'), end='', flush=True)
                    code = process.wait()
        finally:
            summary = {'suite': suite, 'startedUtc': started,
                       'finishedUtc': datetime.now(timezone.utc).isoformat(), 'exitCode': code}
            (output / 'run.json').write_text(json.dumps(summary, indent=2) + '\n', encoding='utf-8')
            print(f'Evidence: {output}')
    return code


if __name__ == '__main__':
    sys.exit(main())
