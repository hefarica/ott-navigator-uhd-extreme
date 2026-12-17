"""Calibrate relative terms with a fixed software rasterizer. Never a TV budget."""
from mesa import *
import hashlib
rng=np.random.default_rng(917)
grid=rng.integers(0,256,(360,640,3),dtype='u1')
rows=[]
for target in [(640,360),(960,540),(1280,720)]:
 upload(grid,out=target)
 tests=[0,1,2,4,8,16,32,64|16,17,34,68|16,28]
 for j in range(14):
  for k in (tests if j%2 else tests[::-1]):
   t=draw('adapt',k,.25,.21,2,0,True)
   if j>=2:rows.append([target[0],target[1],k,j-1,t])
with open('calibracion.csv','w',newline='') as f:
 w=csv.writer(f);w.writerow(['w','h','mask','n','ms']);w.writerows(rows)
t={}
for r in rows:t.setdefault((r[0],r[2]),[]).append(r[-1])
mid={k:np.median(v) for k,v in t.items()}
rel=[]
for m in [1,2,4,8,16,32,80]:
 values=[mid[w,m]/mid[w,0 if m!=80 else 16]-1 for w in [640,960,1280]]
 rel.append(int(round(100*np.clip(np.median(values),.05,1.50))))
rel.append(0)
d={'schema':1,'device':g.glGetString(0x1f01).decode(),'field':False,'relativeCost':rel,'n':len(rows),'shader':hashlib.sha256(Path('adapt.frag').read_bytes()).hexdigest(),'rawSha':hashlib.sha256(Path('calibracion.csv').read_bytes()).hexdigest()}
print(d);Path('matriz.json').write_text(json.dumps(d,indent=2))
