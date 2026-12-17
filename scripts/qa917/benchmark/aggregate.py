"""Aggregate strictly per mode. The historical reference minima stay those of the five-APK comparison."""
from pathlib import Path
import json,sys,csv,statistics,hashlib
p=Path(sys.argv[1])
def read(file):return list(csv.DictReader((p/file).open()))
def mean(rows,k):return statistics.mean(float(r[k]) for r in rows)
d=json.loads(Path(sys.argv[2]).read_text())
mins=[min(d['met'][c]) for c in ['grano','tono','textura','logo','balon']]
hd=read('720-scores.csv')+read('1080-scores.csv');sp=read('sports.csv')
assert len(sp)==360 and len(hd)==6912
records=[]
for m in range(6):
    rows=[r for r in hd if int(r['modo'])==m]
    football=[r for r in sp if int(r['modo'])==m]
    assert len(rows)==1152 and len(football)==60
    r={k:mean(rows,k) for k in ['grano','tono','textura','logo','balon','psnr']}
    r['y1080']=mean(rows[576:],'psnr')
    for k in ['score','edge_gain_vs_input_pct','grass_keep_pct','noise_out','psnr_out']:r[k]=mean(football,k)
    r['hd']=sum(min(1,best/e) for best,e in zip(mins,r.values()))*2
    r['image']=(r['hd']+r['score'])/2
    r['grain_reduction_pct']=100*(1-r['grano']/records[0]['grano']) if m else 0
    r['loss']=records[0]['psnr']-r['psnr'] if m else 0
    records.append(r)
assert abs(records[0]['image']-d['image'][0])<1e-8
for k in ['grano','tono','textura','logo','balon','psnr']:
    assert abs(records[0][k]-d['met'][k][0])<1e-8
precision=read('precision.csv');assert all(int(a['diff'])==0 for a in precision)
result={'modes':records,'ref':mins,'gray':len(precision),'gray1080':len([r for r in precision if r['w']=='1920' and r['target-w']=='1920']),'hd_rows':len(hd),'sports_rows':len(sp)}
Path(sys.argv[3]).write_text(json.dumps(result,indent=2))
for r in records:print(' '.join('%0.4f'%v for v in r.values()))
