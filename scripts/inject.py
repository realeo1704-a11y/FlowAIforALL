#!/usr/bin/env python3
"""Adds the custom classes.dex and restores the Flutter assets apktool skipped."""
import sys
import zipfile


def main():
    if len(sys.argv) != 5:
        raise SystemExit('usage: inject.py <apktool.apk> <original.apk> <custom.dex> <out.apk>')
    built, original, dex, out = sys.argv[1:5]

    with zipfile.ZipFile(built) as source, zipfile.ZipFile(original) as base:
        existing = set(source.namelist())
        assets = [item for item in base.infolist()
                  if item.filename.startswith('assets/') and item.filename not in existing]

        with zipfile.ZipFile(out, 'w') as target:
            for item in source.infolist():
                target.writestr(item, source.read(item.filename))

            for item in assets:
                target.writestr(item, base.read(item.filename))

            with open(dex, 'rb') as handle:
                data = handle.read()
            info = zipfile.ZipInfo('classes5.dex')
            info.compress_type = zipfile.ZIP_DEFLATED
            target.writestr(info, data)

    print('assets restored:', len(assets), '| classes5.dex injected')


if __name__ == '__main__':
    main()