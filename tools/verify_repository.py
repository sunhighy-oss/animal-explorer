#!/usr/bin/env python3
"""Verify distributable assets, required credits and private-file exclusions."""
from pathlib import Path
import hashlib,json,re,sys
ROOT=Path(__file__).resolve().parents[1]
ALLOWED={'CC0','Public domain','CC BY 2.0','CC BY 3.0','CC BY 4.0','CC BY-SA 2.0','CC BY-SA 3.0','CC BY-SA 4.0','CC BY-SA 3.0 NL'}
PRIVATE=re.compile(r'/(?:Volumes|Users)/|BEGIN (?:RSA |OPENSSH |EC )?PRIVATE KEY|["\'](?:serial|device_serial|access_token)["\']\s*:',re.I)

def verify_media_item(root,item):
    root=Path(root);rel=Path(item['path'])
    assert not rel.is_absolute() and '..' not in rel.parts,'unsafe asset path'
    file=root/rel
    assert file.resolve().is_relative_to(root.resolve()) and not file.is_symlink(),'unsafe asset link'
    assert file.is_file(),'asset missing'
    assert hashlib.sha256(file.read_bytes()).hexdigest()==item['sha256'],'asset hash mismatch'
    assert item['license'] in ALLOWED and item['author'].strip() and '待核' not in item['author'],'incomplete attribution'
    assert item['source_url'].startswith('https://') and item['license_url'].startswith(('https://','http://')),'missing rights links'

def check(root=ROOT):
    root=Path(root);media=json.loads((root/'media/ATTRIBUTION.json').read_text(encoding='utf-8'));files=media['files'];seen=set()
    for item in files:
        verify_media_item(root,item)
        rel=Path(item['path'])
        assert not rel.is_absolute() and '..' not in rel.parts, 'unsafe asset path'
        assert item['path'] not in seen,'duplicate asset';seen.add(item['path'])
        file=root/rel;assert file.is_file(),str(rel)
        assert hashlib.sha256(file.read_bytes()).hexdigest()==item['sha256'],'asset hash mismatch: '+str(rel)
        assert item['license'] in ALLOWED and item['author'].strip() and '待核' not in item['author'],'incomplete attribution'
        assert item['source_url'].startswith('https://') and item['license_url'].startswith(('https://','http://')),'missing rights links'
    assets=root/'android/app/src/main/assets'
    actual={str(f.relative_to(root)) for f in assets.rglob('*') if f.suffix.lower() in ('.jpg','.wav','.mp4')}
    assert actual==seen,'unlisted or missing media files'
    index_ids={}
    for folder in ['media','candidates','videos']:
        rows=json.loads((assets/folder/'index.json').read_text(encoding='utf-8'));ids=set();index_ids[folder]=ids
        for row in rows:
            assert row['id'] not in ids,'duplicate animal index';ids.add(row['id'])
            entries=[row] if folder=='videos' else [row[k] for k in ['photo','sound'] if k in row]
            for item in entries:
                rel=str((assets/folder/item['file']).relative_to(root));assert rel in seen,'index lacks attribution: '+rel
                assert next(f for f in files if f['path']==rel)['sha256']==item['sha256'],'index hash differs'
            if folder=='videos':assert row['preview_only'] and row['activity_reviewed'],'video gate metadata'
            else:assert row['preview_only'] and not row['reviewed'],'child content cannot bypass parent gate'
    assert len(index_ids['candidates'])==146 and len(index_ids['videos'])==144
    for f in root.rglob('*'):
        rel=f.relative_to(root)
        if any(part in {'.git','build','dist','__pycache__','.gradle'} for part in rel.parts):continue
        assert not f.is_symlink(),'symlink not allowed'
        if not f.is_file():continue
        assert f.suffix.lower() not in {'.keystore','.jks','.pem','.key','.aiff','.apk'},'private/build artifact in public tree'
        if f.suffix.lower() in {'.md','.json','.java','.py','.yml','.xml','.gradle'}:
            data=f.read_text(encoding='utf-8');assert not PRIVATE.search(data),'private data pattern: '+str(rel)
    return {'media_files':len(files),'photos':146,'videos':144,'standalone_calls':8,'private_data_scan':'passed','index_and_attribution':'passed'}

if __name__=='__main__':
    try:print(json.dumps(check(),ensure_ascii=False,indent=2))
    except (AssertionError,ValueError,KeyError,OSError) as error:print('Repository check failed: '+str(error),file=sys.stderr);raise SystemExit(1)
