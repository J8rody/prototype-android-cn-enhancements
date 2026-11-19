"""Create a new local build workspace from user-supplied upstream source ZIPs.

No downloads, signing credentials, game files or binaries are included here.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import shutil
import subprocess
import zipfile
from pathlib import Path, PurePosixPath

HERE = Path(__file__).resolve().parent


def unpack_source(archive: Path, destination: Path):
    with zipfile.ZipFile(archive) as z:
        names = [e for e in z.infolist() if not e.is_dir()]
        if not names:
            raise ValueError('Empty source archive')
        prefix = names[0].filename.split('/')[0] + '/'
        for entry in names:
            if not entry.filename.startswith(prefix):
                raise ValueError('Expected a single top-level source directory')
            relative = PurePosixPath(entry.filename[len(prefix):])
            if relative.is_absolute() or '..' in relative.parts or any(':' in p for p in relative.parts):
                raise ValueError('Unsafe source archive path')
            target = destination.joinpath(*relative.parts)
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_bytes(z.read(entry))


def apply_patch(target: Path, patch: str, provenance):
    for record in provenance.get(patch, {}).get('files', []):
        file = target / record['path']
        expected = record['before_sha256']
        if expected is None:
            if file.exists():
                raise ValueError('New patch file already exists: ' + record['path'])
        elif not file.is_file() or hashlib.sha256(file.read_bytes().replace(b'\r\n', b'\n')).hexdigest() != expected:
            raise ValueError('Upstream source differs from the tested baseline: ' + record['path'])
    subprocess.run(['git', '-C', str(target), 'apply', '--check', str(HERE / patch)], check=True)
    subprocess.run(['git', '-C', str(target), 'apply', str(HERE / patch)], check=True)
    for record in provenance.get(patch, {}).get('files', []):
        actual = hashlib.sha256((target / record['path']).read_bytes().replace(b'\r\n', b'\n')).hexdigest()
        if actual != record['after_sha256']:
            raise ValueError('Patched source hash mismatch: ' + record['path'])


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--proto-zip', type=Path, required=True)
    parser.add_argument('--dxvk-zip', type=Path)
    parser.add_argument('--sdl-zip', type=Path)
    parser.add_argument('--output', type=Path, default=HERE / 'workspace')
    args = parser.parse_args()
    if not shutil.which('git'):
        parser.error('git is required to validate and apply the patches')
    output = args.output.resolve()
    if output.exists():
        parser.error('Output already exists; choose a new directory to preserve existing work')
    for source in [args.proto_zip, args.dxvk_zip, args.sdl_zip]:
        if source is not None and not source.is_file():
            parser.error('Source ZIP is missing: ' + str(source))
    provenance = json.loads((HERE / 'SOURCE_PROVENANCE.json').read_text('utf-8'))
    output.mkdir(parents=True)
    proto = output / 'proto-re-source/VinTeRuS-proto-re-47bfe9b'
    unpack_source(args.proto_zip, proto)
    apply_patch(proto, 'proto-re.patch', provenance)
    if args.dxvk_zip:
        dxvk = output / 'proto-re-source/dxvk-2.5.3-source/doitsujin-dxvk-3ab74e3'
        unpack_source(args.dxvk_zip, dxvk)
        apply_patch(dxvk, 'dxvk-lsfg.patch', provenance)
    if args.sdl_zip:
        unpack_source(args.sdl_zip, output / 'proto-re-source/SDL2-source/libsdl-org-SDL-c98c4fb')
    apply_patch(output, 'localization-tools.patch', provenance)
    (output / 'apk').mkdir(exist_ok=True)
    for name in ['build_bink_patch.ps1', 'build_proto_re_chinese.ps1']:
        shutil.copyfile(HERE / name, output / 'apk' / name)
    for name in ['analysis', 'translation', 'private-game']:
        (output / name).mkdir(exist_ok=True)
    print('Validated patches and created local workspace: ' + str(output))
    print('Supply your own required inputs before building; see BUILDING.md.')


if __name__ == '__main__':
    main()
