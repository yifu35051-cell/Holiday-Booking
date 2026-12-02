"""Keep one latest evidence directory per suite and preserve earlier runs as ZIP files."""

import argparse
from contextlib import contextmanager
from datetime import datetime, timezone
from pathlib import Path
import shutil
import stat
import uuid
from zipfile import ZIP_DEFLATED, ZipFile


RESULTS = Path(__file__).resolve().parents[1] / 'results'
GROUPS = {'unit', 'integration', 'api', 'system', 'failure-injection', 'non-functional'}


def result_directory(destination):
    base = RESULTS.resolve()
    requested = Path(destination)
    parts = requested.parts
    if (base != RESULTS.absolute() or requested.is_absolute() or '..' in parts
            or len(parts) < 3 or parts[0] not in GROUPS or parts[-1] != 'latest'):
        raise ValueError('Choose results/<dimension>/<suite>/latest')
    path = base / requested
    if path.resolve() != path:
        raise ValueError('The evidence directory must stay inside its requested suite')
    return path


def archive_previous(latest):
    if not latest.exists() or not any(latest.iterdir()):
        return
    files = []
    for entry in latest.rglob('*'):
        attrs = getattr(entry.lstat(), 'st_file_attributes', 0)
        if entry.is_symlink() or attrs & getattr(stat, 'FILE_ATTRIBUTE_REPARSE_POINT', 0):
            raise ValueError(f'Refusing to archive linked evidence: {entry}')
        if entry.is_file():
            files.append(entry)
    history = latest.parent / 'history'
    if history.resolve() != history:
        raise ValueError('The evidence history path must stay inside its suite directory')
    history.mkdir(exist_ok=True)
    stamp = datetime.now(timezone.utc).strftime('%Y%m%dT%H%M%S%fZ')
    archive = history / f'{stamp}-{uuid.uuid4().hex[:6]}.zip'
    staged = archive.with_suffix('.zip.tmp')
    try:
        with ZipFile(staged, 'x', compression=ZIP_DEFLATED) as output:
            for entry in files:
                output.write(entry, entry.relative_to(latest).as_posix())
        with ZipFile(staged) as output:
            if len(output.infolist()) != len(files) or output.testzip() is not None:
                raise RuntimeError('History archive verification failed; existing evidence was kept')
        staged.rename(archive)
        shutil.rmtree(latest)
    finally:
        staged.unlink(missing_ok=True)


def begin(destination, run):
    latest = result_directory(destination)
    latest.parent.mkdir(parents=True, exist_ok=True)
    lock = latest.parent / '.running'
    try:
        with lock.open('x', encoding='utf-8') as stream:
            stream.write(run + '\n')
    except FileExistsError as error:
        raise RuntimeError(f'An evidence run already owns {latest.parent}: {lock.read_text(encoding="utf-8").strip()}') from error
    try:
        archive_previous(latest)
        latest.mkdir(exist_ok=True)
    except Exception:
        lock.unlink()
        raise
    return latest


def finish(destination, run):
    lock = result_directory(destination).parent / '.running'
    if lock.exists() and lock.read_text(encoding='utf-8').strip() == run:
        lock.unlink()


@contextmanager
def result_run(destination):
    run = uuid.uuid4().hex
    latest = begin(destination, run)
    try:
        yield latest
    finally:
        finish(destination, run)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('action', choices=('begin', 'finish'))
    parser.add_argument('destination')
    parser.add_argument('run')
    args = parser.parse_args()
    try:
        if args.action == 'begin':
            print(begin(args.destination, args.run))
        else:
            finish(args.destination, args.run)
    except (OSError, RuntimeError, ValueError) as error:
        parser.exit(1, f'{error}\n')


if __name__ == '__main__':
    main()
