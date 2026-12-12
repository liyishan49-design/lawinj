#!/usr/bin/env python3
"""Fail if any .ps1 is missing a UTF-8 BOM.

Windows PowerShell 5.1 reads a BOM-less script as the system ANSI code page.
On Chinese Windows that is GBK, so a UTF-8 script with Chinese does not parse.

Default: every .ps1 in this repo's working tree, including untracked files.
--tracked: only files Git is tracking.
--path DIR: every .ps1 under DIR, including untracked files.
"""
import argparse
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SKIP = {'.git', 'node_modules', 'staging', 'dist', 'target'}


def _skip(path):
    return any(part in SKIP for part in path.parts)


def working_tree_scripts(root):
    found = []
    for path in sorted(root.rglob('*.ps1')):
        if _skip(path):
            continue
        found.append(path)
    return found


def tracked_scripts(root):
    out = subprocess.check_output(['git', 'ls-files', '*.ps1'], cwd=str(root), text=True)
    found = []
    for line in out.splitlines():
        path = (root / line).resolve()
        if path.suffix.lower() == '.ps1' and path.is_file() and not _skip(path):
            found.append(path)
    return found


def check(paths, label_root):
    bad = []
    for path in paths:
        data = path.read_bytes()
        if not data.startswith(b'\xef\xbb\xbf'):
            try:
                shown = path.resolve().relative_to(label_root.resolve()).as_posix()
            except ValueError:
                shown = str(path)
            bad.append(shown)
    if bad:
        print('PowerShell scripts missing a UTF-8 BOM:', file=sys.stderr)
        for name in bad:
            print('  ' + name, file=sys.stderr)
        return 1
    print('OK %d .ps1 files have a UTF-8 BOM' % len(paths))
    return 0


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--path', help='Scan every .ps1 under this directory, including untracked files')
    parser.add_argument('--tracked', action='store_true', help='Only .ps1 files Git is tracking in this repo')
    args = parser.parse_args()
    if args.path and args.tracked:
        print('Use either --path or --tracked, not both.', file=sys.stderr)
        return 2
    if args.path:
        root = Path(args.path).resolve()
        if not root.is_dir():
            print('Not a directory: %s' % root, file=sys.stderr)
            return 2
        return check(working_tree_scripts(root), root)
    if args.tracked:
        return check(tracked_scripts(ROOT), ROOT)
    return check(working_tree_scripts(ROOT), ROOT)


if __name__ == '__main__':
    sys.exit(main())
