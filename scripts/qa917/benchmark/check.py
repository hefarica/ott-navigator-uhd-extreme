"""Use the unchanged five-way HD and football measurements. Synthetic scene flags,
independent of Android. Force an eligible stable window only for module comparisons."""
from mesa import *
from controls import weights
assert Path('adapt.frag').read_bytes()==(Path(__file__).resolve().parent.parent/'gl/adapt.frag').read_bytes(), 'Rebuild graphics before rerun'
lut=np.fromfile('policy.lut',dtype='u1').reshape(6,128,2,2,3,128)
profiles=params('90511')
def outputs(features):
 for profile,(noise,detail) in profiles.items():
  ref=draw('90511',1,noise,detail)
  for mode in range(6):
   flags=features
   mask=int(lut[mode,flags,0,0,0,0])
   # Auto is explicitly selected in this scenario. Low bitrate is a controlled flag.
   if mode==0:
    normal=draw('90521',1,noise,detail);assert np.array_equal(ref,normal)
   app=draw('adapt',mask,noise,detail,mode,0,ape=weights(profile,mode,1.,bool(features&16))) if mask else normal
   yield profile,mode,mask,app
def hd():
 from imagen import cases,clean,Y,metrics,col,h0
 with open(str(h0)+'-scores.csv','w',newline='') as f:
  wr=csv.writer(f);wr.writerow(['fuente','cuadro','perfil','modo','mask']+col)
  for case,seq in cases.items():
   for i,img in enumerate(seq):
    ref=Y(clean[i]);upload(img,seq[max(0,i-1)])
    cache={}
    for profile,mode,mask,frame in outputs(1+2+4+32+64):
     key=frame.tobytes()
     if key not in cache:cache[key]=metrics(frame,ref,i)
     wr.writerow([case,i,profile,mode,mask]+cache[key])
   f.flush();print('PASS',case,flush=True)
def soccer():
 from futbol import football,degrade,evaluate,row,ANCHORS,region_masks,convert
 with open('sports.csv','w',newline='') as f:
  wr=None
  for seed in (3,4,5,6,7):
   clean=football(540,960,seed=7); deg=degrade(clean,seed=seed)
   upload(convert(deg),convert(degrade(clean,seed=seed+15)))
   cache={}
   for profile,mode,mask,frame in outputs(1+4+8+16+32):
    key=frame.tobytes()
    if key not in cache:
     out=frame[::-1].astype('f')/255
     ev=evaluate(clean,deg,out); m=row(ev)
     ev['score']=sum(ANCHORS[k][0](v)*ANCHORS[k][1] for k,v in m.items())/100
     cache[key]=ev
    if wr is None:wr=csv.writer(f);wr.writerow(['seed','perfil','modo','mask']+list(ev))
    wr.writerow([seed,profile,mode,mask]+list(cache[key].values()))
def gray():
 with open('precision.csv','w',newline='') as f:
  wr=csv.writer(f);wr.writerow(['w','h','target-w','target-h','level','diff'])
  for w,h,out in [(1920,1080,(1920,1080)),(1280,720,(1920,1080)),(1920,1080,(3840,2160))]:
   upload(np.full((h,w,3),128,'u1'),out=out)
   for mask in sorted(set(lut.flatten().tolist())):
    if (mask&8>0)!=(w!=out[0]):continue
    x=draw('adapt',mask,.4,.2,3,1) if mask else draw('90521',1,.4,.2)
    bad=int(np.count_nonzero(np.any(x!=128,axis=2)))
    wr.writerow([w,h,*out,mask,bad])
    assert bad==0,(w,h,mask,bad)
  # Exercise both scalers with a real edge and a ramp.
  pat=np.zeros((720,1280,3),dtype='u1');pat[:,:640]=40;pat[:,640:]=210
  for r in [(1920,1080),(2560,1440)]:
   upload(pat,out=r);x=draw('adapt',8,.25,.18,3,0)
   assert 40==x.min() and 210==x.max() and np.all(x[:,:20]==40) and np.all(x[:,-20:]==210)
 print('gray + edge PASS')
if __name__=='__main__':
 if sys.argv[1]=='sport':soccer();gray()
 else:hd()
