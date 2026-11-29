"""Verify the public source snapshot; contains no signing credentials or network operations."""
from pathlib import Path
import argparse, ast, hashlib, json, re

BLOCKED = {'.apk','.aab','.aar','.so','.dll','.exe','.rcf','.p3d','.bik','.dat',
           '.p12','.pfx','.jks','.keystore','.pem','.key','.log','.dmp','.class','.dex','.pyc'}

def verify(root):
    root = root.resolve()
    manifest = json.loads((root / 'PUBLICATION_MANIFEST.json').read_text('utf-8'))
    expected = {record['path']:record for record in manifest['files']}
    actual = {}
    python_files = 0
    for path in root.rglob('*'):
        if not path.is_file():
            continue
        rel = path.relative_to(root)
        if any(part in {'.git','build','__pycache__'} for part in rel.parts):
            continue
        name = rel.as_posix()
        if name == 'PUBLICATION_MANIFEST.json':
            continue
        if path.suffix.lower() in BLOCKED or ('password' in path.name.lower() and path.suffix.lower()=='.txt'):
            raise ValueError('Private input or binary output in source directory: '+name)
        data = path.read_bytes()
        actual[name] = {'path':name,'bytes':len(data),'sha256':hashlib.sha256(data).hexdigest()}
        try:
            text = data.decode('utf-8-sig')
        except UnicodeError:
            if path.suffix.lower() not in {'.png','.ico'}:
                raise ValueError('Unexpected nontext source file: '+name)
            continue
        if re.search(r'-----BEGIN (?:RSA |EC |OPENSSH )?PRIVATE KEY-----|ghp_[A-Za-z0-9]{30,}|github_pat_[A-Za-z0-9_]{30,}',text):
            raise ValueError('Credential marker found: '+name)
        if re.search(r'D:[/\\]+CODEX|C:[/\\]+Users[/\\]+(?:Administrator|ADMINI)',text,re.I):
            raise ValueError('Original developer workstation path remains: '+name)
        if path.suffix == '.py':
            ast.parse(text,filename=name)
            python_files += 1
    if set(expected) != set(actual):
        raise ValueError('Snapshot membership mismatch: '+str({'missing':sorted(set(expected)-set(actual)),
                                                             'extra':sorted(set(actual)-set(expected))}))
    for name in expected:
        if expected[name] != actual[name]:
            raise ValueError('File hash/size mismatch: '+name)
    return {'status':'passed','source_files':len(actual),'python_syntax_files':python_files,
            'manifest_hashes_match':True,'blocked_files_absent':True,'credential_marker_scan':'passed',
            'personal_workstation_paths_absent':True}

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--root',type=Path,default=Path(__file__).resolve().parents[1])
    args=parser.parse_args()
    print(json.dumps(verify(args.root),ensure_ascii=False,indent=2))

if __name__=='__main__':
    main()
