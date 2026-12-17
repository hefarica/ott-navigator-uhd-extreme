"""Reproducible source migration. A signed 923AP is the only release input.
Run before compilation. All hashes protect the actual UTF-8 or binary content."""
from pathlib import Path
from hashlib import sha256
import argparse,json,zipfile
HERE=Path(__file__).resolve().parent
ROOT=HERE.parents[1]
APK=Path.home()/'Downloads/Cristal-923-Lab/Cristal-923-APE-90523-Lab.apk'
BASE='576536624109eadbe2cfd42ab1afa3cedc49a8c2505b077d9c48c686b7cd60cd'
PREV='66bcc14c6212ee8fca628e44c932f9843c2e1c14c69d02519105c8a00d2e82b6'
CERT='1935b44070faa3a59386ebe3c83aeedf5b834d4b0bd4bed0c256439adc08faf2'
REL='assets/lab_bulletproof/'
OLD={'lab-4.json':'a1addbaa29df80d0d87bfff7d74034d2f4d9c38bac158e7132cdaddb8b5b3a87',
    'lut.bin':'81363a377e86193c02f66bda2fecd9375af442b6e5f65db7a587ca02091e8f17',
    'contours-4.json':'6599d9504ee9d2182e5008e3f764f03b463d41506c8e001068979edc2af043d8',
    'identidad.json':'62c4a75a408d51aa9ef7c1186c52efd104eb85b12a635ee9157b9a589d28fcef'}
def need(ok,msg):
    if not ok: raise ValueError(msg)
def h(raw):return sha256(raw).hexdigest()
def canonical(t):return (json.dumps(t,sort_keys=True,indent=1,ensure_ascii=False,allow_nan=False)+'\n').encode('utf8')
def migrate(path,check=False):
    need(h(path.read_bytes())==BASE,'Input must be 923AP')
    with zipfile.ZipFile(path) as z:
        raw={k:z.read(REL+k) for k in OLD}
        need({k:h(v) for k,v in raw.items()}==OLD,'Base assets')
        original=json.loads(raw['identidad.json'])
        need(original['base_sha256']==PREV and original['certificate_sha256']==CERT,'923AP identity')
        doc=json.loads(raw['lab-4.json'])
        meta=doc['_meta']
        policy=meta['apk_policy']
        new_apk=dict(apk=path.name,sha256=BASE,package=original['package'],version_code=90523,version_name='923AP',
                     min_sdk=23,target_sdk=36,signed=True,size_mb=round(path.stat().st_size/1_000_000,2))
        new_apk['apk']='Cristal-923-APE-90523-Lab.apk'
        policy['apk']=new_apk
        policy['anatomy']['apk_static']={('apk_sha256' if k=='sha256' else k):v for k,v in new_apk.items() if k!='apk'}
        meta['_fuentes']['apk_lab'].update(sha256=BASE,funcion='Base 923AP para la compilación 924')
        meta['version']=meta['version'].replace('(APK 921)','(APK 923)')
        for reader in policy.get('readers',[]):
            if reader.get('tipo')=='huella' and reader.get('archivo') in z.namelist():
                reader['funcion']='Huella del archivo en la APK 90523 · '+h(z.read(reader['archivo']))
        need(policy['playback']['fallback_ladder']==['ll_hls','dash_ll','hls_fmp4','hls_ts','mpeg_ts'],'order')
        need(doc['profiles']==json.loads(raw['lab-4.json'])['profiles'],'Profiles must not change')
        contour=json.loads(raw['contours-4.json'])
        need(contour['baseSha256']==OLD['lab-4.json'],'Contours input')
        lab=canonical(doc)
        contour['baseSha256']=h(lab)
        assets={'lab-4.json':lab,'lut.bin':raw['lut.bin'],'contours-4.json':canonical(contour)}
    summary={k:h(v) for k,v in assets.items()}
    outputs={HERE/'lab'/k:v for k,v in assets.items()}
    outputs[HERE/'huellas.json']=canonical(dict(apk=BASE,certificate=CERT,assets=summary,profiles=len(doc['profiles'])))
    java=ROOT/'app/src/main/java'
    pkg=java/'com/hfrc/ottnavigator/lab'
    kt=ROOT/'app/src/main/kotlin/com/hfrc/ottnavigator/uhdextreme/playback'
    pins={OLD[n]:summary[n] for n in ('lab-4.json','contours-4.json')}
    edits={pkg/'LabIdentity.java':{**pins,PREV:BASE,'cristal923':'cristal924','90523':'90524'},
        pkg/'AndroidAnatomySource.java':{'90523':'90524'},
        pkg/'Arranque.java':{'"LAB 4 · "+r.profiles.size()':'"LAB 4 activo · "+r.profiles.size()'},
        kt/'Lectura4.kt':{**pins,'(APK 921)':'(APK 923)'},
        kt/'Flujo.kt':{'"build",90523':'"build",90524'},
        ROOT/'scripts/voraz/src/Wire.java':{OLD['lab-4.json']:summary['lab-4.json'],'"voraz_build",90523':'"voraz_build",90524'},
        java/'cristal/metadata/CatalogStore.java':{'LAB_BUILD = 90523':'LAB_BUILD = 90524'},
        java/'cristal/metadata/CristalMetadata.java':{'base.build==90523':'(base.build==90523 || base.build==90524)'}}
    for f,changes in edits.items():
        s=f.read_text(encoding='utf8')
        before=s
        for old,new in changes.items():
            if new in s: continue
            need(old in s,f.name+' contract changed')
            s=s.replace(old,new)
        if s!=before: outputs[f]=s.encode()
    for f,b in outputs.items():
        if f.exists() and f.read_bytes()==b: continue
        need(not check,'Regenerate '+f.name)
        f.parent.mkdir(parents=True,exist_ok=True)
        f.write_bytes(b)
    print('LAB4 923AP -> 924',summary,flush=True)
if __name__=='__main__':
    parser=argparse.ArgumentParser()
    parser.add_argument('--base',type=Path,default=APK)
    parser.add_argument('--check',action='store_true')
    a=parser.parse_args()
    migrate(a.base,a.check)

