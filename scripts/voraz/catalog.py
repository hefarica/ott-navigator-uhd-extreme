"""Derive both TOMA assets from the immutable input, never from a previous candidate."""
from hashlib import sha256
import gzip, json, zipfile, sys
from pathlib import Path

PIN="831b7bba473be7945d22d3e7e04cd1d8f839a0cd17acadec5387f5a8ad635fda"
DNA="488fef17f3030a8898ac0fe4c0d6897afce46c5ed34e9a47c3ed122f4efe6493"
CONTOUR="0f37b7cbd01d78003959729e7458e00b0d840c4d7c56631a6b3ebdb30cb11ddb"
IDS="P0 P0.5 P1 P1.5 P2 P2.5 P3 P3.5 P4 P4.5 P5 P5.5".split()
TARGET=[90,120,144,120,144,120,162,120,180,120,102,120]
MIN=[9,12,15,12,15,12,17,12,19,12,11,12]
VOLUME=[2250,1344,720,1344,671.4,1680,378.675,1680,92.25,1680,22.95,1680]
def check(value,why):
    if not value: raise ValueError(why)
def sha(x):return sha256(x).hexdigest()
def catalog(apk,out):
    check(sha(apk.read_bytes())==PIN,'expected private baseline 90511')
    with zipfile.ZipFile(apk) as z:
        raw=z.read('assets/lab-3.json')
        check(sha(raw)==DNA and gzip.decompress(z.read('assets/toma-backup.gz'))==raw,'baseline')
        overlay=z.read('assets/contours.json')
        check(sha(overlay)==CONTOUR,'contour')
    d=json.loads(raw)
    n=d['_meta']['network_pressure']
    check([s['parallel'] for s in n['ladder']]==[1,2,3,3,4,4] and
          [s['prefetch_mul'] for s in n['ladder']]==[1,1.5,2,2.5,3,3.5] and
          [s['abr_up_margin'] for s in n['ladder']]==[.7,.7,.55,.45,.35,.35],'ladder')
    n['burst']={'schema':'cristal.voraz/1','level':5,'parallel':4,'prefetch_mul':6,'abr_up_margin':0,
        'change_variant':False,'refill_s':6,'sample_ms':1000,'steady_margin':.25,
        'stop_at_target':True,'until_target_only':True,'serial_ts':True,'write_parallel':1}
    check(list(d['profiles'])==IDS,'order')
    plan=[]
    for i,key in enumerate(IDS):
        p=d['profiles'][key]
        b=p['buffer_policy']
        e=b['effective']
        t=TARGET[i]
        c=p['source_truth']['declared_bitrate_mbps']
        check(e['target_s']*6==t and e['target_ms']*6==t*1000 and e['max_ms']*6==t*2000,key)
        check(e['min_ms']==MIN[i]*1000 and b['policy']['resume_ms']==3000 and
              b['policy']['startup_ms']==1500 and abs(c*t/8-VOLUME[i])<1e-7,key)
        e.update(target_s=t,target_ms=t*1000,max_ms=t*2000,exo_max_ms=t*2000)
        b['policy']['cap_s']=t
        b['declared'].update(target_s=t,max_sec=2*t)
        p['settings'].update(bufferTargetSec=t,bufferEffectiveSec=t,bufferMaxSec=t*2,buffer_total_ms=t*1000)
        p['prefetch_config']['buffer_target_seconds']=t
        p['hlsjs']['maxMaxBufferLength']=t*2
        # maxBufferSize is the resident allocator ceiling. It is not the disk quota.
        plan.append((key,t,c,e['prefetch_segments']))
    data=json.dumps(d,ensure_ascii=False,indent=2,allow_nan=False).encode()+b'\n'
    overlay=overlay.replace(DNA.encode(),sha(data).encode())
    check(json.loads(overlay)['baseSha256']==sha(data),'overlay linkage')
    out.mkdir(exist_ok=True,parents=True)
    for name,blob in [('lab-3.json',data),('toma-backup.gz',gzip.compress(data,mtime=0)),('contours.json',overlay)]:
        (out/name).write_bytes(blob)
    defs='package cristal.voraz;\nfinal class Catalog {\n static final String SHA="'+sha(data)+'";\n'
    for name,typ,field in [('ID','String',0),('GOAL','int',1),('RATE','double',2),('BASE','int',3)]:
        defs+=' static final '+typ+'[] '+name+'={'+','.join(json.dumps(row[field]) for row in plan)+'};\n'
    for name,k in [('PERIOD','sample_ms'),('REFILL','refill_s'),('FACTOR','prefetch_mul'),('MAX','parallel')]:
        defs+=' static final int '+name+'='+str(n['burst'][k])+';\n'
    defs+=' static final double MARGIN='+str(n['burst']['steady_margin'])+';\n'
    (out/'Catalog.java').write_text(defs+'}\n')
    for key,t,c,seg in plan:
        print(key,t,t*2,round(t*c/8,4),'MB')
    return sha(data),sha(overlay)
if __name__=='__main__':print(catalog(Path(sys.argv[1]),Path(sys.argv[2])))
