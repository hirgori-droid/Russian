#!/usr/bin/env python3
from __future__ import annotations

from collections import Counter
from pathlib import Path
import sys
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parent.parent
CSV_PATH = ROOT / 'app/src/main/assets/words_seed.csv'
MANIFEST_PATH = ROOT / 'app/src/main/AndroidManifest.xml'
STRINGS_PATHS = [
    ROOT / 'app/src/main/res/values/strings.xml',
    ROOT / 'app/src/main/res/values-ru/strings.xml',
]
EXPECTED_BLOCK_SIZES = {
    'beginner_1000': 1000,
    'core_3000': 3000,
    'extended_6000': 6000,
}


def check_csv() -> list[str]:
    errors: list[str] = []
    rows = CSV_PATH.read_text(encoding='utf-8').strip().splitlines()
    if not rows:
        return ['CSV is empty']
    if rows[0] != 'block;russian;english':
        errors.append(f'Unexpected CSV header: {rows[0]!r}')
        return errors

    block_pairs: dict[str, list[tuple[str, str]]] = {}
    for index, row in enumerate(rows[1:], start=2):
        parts = row.split(';', 2)
        if len(parts) != 3:
            errors.append(f'Line {index} must contain exactly 3 columns separated by semicolons')
            continue
        block_id, russian, english = parts
        block_id = block_id.strip()
        russian = russian.strip()
        english = english.strip()
        if not block_id or not russian or not english:
            errors.append(f'Line {index} contains an empty column')
            continue
        block_pairs.setdefault(block_id, []).append((russian, english))

    total_rows = sum(len(items) for items in block_pairs.values())
    print(f'CSV OK: {total_rows} rows across {len(block_pairs)} block(s)')
    for block_id, pairs in sorted(block_pairs.items()):
        russian_counts = Counter(russian for russian, _ in pairs)
        duplicates = sorted(word for word, count in russian_counts.items() if count > 1)
        if duplicates:
            errors.append(f'Block {block_id} has duplicate Russian headwords: {duplicates[:10]}')
        print(f'Block {block_id}: {len(pairs)} rows, {len(set(pairs))} unique pairs')

    for block_id, expected_size in EXPECTED_BLOCK_SIZES.items():
        if block_id in block_pairs:
            actual_size = len(block_pairs[block_id])
            if actual_size != expected_size:
                errors.append(f'Block {block_id} must contain exactly {expected_size} rows, found {actual_size}')
        else:
            print(f'Block {block_id}: not bundled in CSV yet')
    return errors


def check_strings() -> list[str]:
    errors: list[str] = []
    parsed = []
    for path in STRINGS_PATHS:
        root = ET.parse(path).getroot()
        keys = [node.attrib['name'] for node in root.findall('string')]
        parsed.append((path.name, set(keys), len(keys)))
        print(f'{path.name} OK: {len(keys)} string keys')

    _, base_keys, _ = parsed[0]
    for name, keys, _ in parsed[1:]:
        missing = sorted(base_keys - keys)
        extra = sorted(keys - base_keys)
        if missing:
            errors.append(f'{name} is missing keys: {missing}')
        if extra:
            errors.append(f'{name} contains extra keys: {extra}')
    return errors


def check_manifest() -> list[str]:
    errors: list[str] = []
    text = MANIFEST_PATH.read_text(encoding='utf-8')
    if 'android.permission.INTERNET' in text:
        errors.append('Manifest requests INTERNET permission, but app should remain local-only')
    else:
        print('Manifest OK: INTERNET permission is absent')
    return errors


def main() -> int:
    all_errors: list[str] = []
    for check in (check_csv, check_strings, check_manifest):
        all_errors.extend(check())

    if all_errors:
        print('\nVALIDATION FAILED:')
        for error in all_errors:
            print(f'- {error}')
        return 1

    print('\nAll local validations passed.')
    return 0


if __name__ == '__main__':
    sys.exit(main())
