"""Record the low-rate Auto guard only after comparing every matched HD group.
The user still needs to opt into Auto. The installed default is always Normal."""
import csv,json,statistics,sys,hashlib
from pathlib import Path
def digest(path):return hashlib.sha256(path.read_bytes()).hexdigest()
def read(root):
    scores=[];hashes={}
    for height in (720,1080):
        p=root/(str(height)+'-scores.csv');h=list(csv.DictReader(p.open()))
        hashes[p.name]=digest(p)
        for profile in dict.fromkeys(r['perfil'] for r in h):
            x=[r for r in h if r['perfil']==profile]
            def avg(mode,field):
                rows=[r for r in x if int(r['modo'])==mode]
                assert len(rows)==len(set((r['cuadro'],r['fuente']) for r in rows))==48
                return statistics.mean(float(r[field]) for r in rows)
            scores.append([height,profile]+[(1-avg(m,'grano')/avg(0,'grano'))*100 for m in (1,5)]+[avg(0,'psnr')-avg(m,'psnr') for m in (1,5)])
    assert len(scores)==24
    return dict(script=digest(root/'visual.py'),profile=digest(root/'visual.json'),shader=digest(root/'adapt.frag'),lut=digest(root/'policy.lut'),sources=hashes,columns=['height','profile','reduction_clean_pct','reduction_auto_pct','loss_clean_db','loss_auto_db'],rows=scores)
def accepted(d,assets):
    return (d.get('profile')==digest(assets/'visual.json') and d.get('script')==digest(assets/'visual.py') and len(d['rows'])==24 and all(min(row[2:4])>=10 and max(row[4:])<=.5 for row in d['rows']) and
       d['shader']==digest(assets/'adapt.frag') and d['lut']==digest(assets/'policy.lut'))
if __name__=='__main__':
    root=Path(sys.argv[1]);d=read(root);d['auto']=accepted(d,root)
    print('Auto selected',d['auto'],'min across 24',min(min(r[2:4]) for r in d['rows']),'max loss',max(max(r[4:]) for r in d['rows']))
    Path(sys.argv[2]).write_text(json.dumps(d,indent=2)+'\n')
