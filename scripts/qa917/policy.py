"""Offline exact enumeration of a constrained 8-bit quadratic objective."""
import hashlib,json,sys
from pathlib import Path
import numpy as np
src=Path(__file__).resolve().parent
def sha(b):return hashlib.sha256(b).hexdigest()
def compile_policy(cost,out):
    assert cost["schema"]==1 and len(cost["relativeCost"])==8
    assert cost["shader"]==sha((src/"gl/adapt.frag").read_bytes())
    c=np.array(cost['relativeCost'],dtype=np.int64)
    assert np.all((c>=0)&(c<=1000))
    # All scores are integers. Enumerate tuples lexicographically in module order.
    order=np.arange(256,dtype=np.int64)
    b=(order[:,None]>>np.arange(7,-1,-1))&1
    mask=b@(1<<np.arange(8));n,d,r,s,a,h,p,t=b.T
    prev=(np.arange(128)[:,None]>>np.arange(8))&1
    switching=(np.abs(b[:,None,:]-prev[None,:,:]).sum(axis=2))*14
    mem=b@np.array([1,1,2,6,1,3,1,2])
    time=b@c
    result=np.empty((6,128,2,2,3,128),dtype='u1')
    for mode in range(6):
     for scene in range(128):
      grain,shadow,texture,motion,turf,text,low=[(scene>>i)&1 for i in range(7)]
      for resize in range(2):
       for warm in range(2):
        for pressure in range(3):
         # Reduce only the admissible subspace. Penalties are linear and quadratic,
         # including the previous bit vector via the binary Hamming metric.
         ok=(t==0)&(s==resize)&(a+h<=1)&(p<=a)
         ok &= (p<=int(mode==2))&(h<=int(mode==3))&(n<=int(not turf))
         ok &= (r<=int(not motion and mode in (3,4)))&(d<=shadow)
         if mode==0 or mode==5 and (not low or turf):ok=mask==0
         if mode==1 or mode==5:ok &= (r+a+h+p==0)
         if mode==2:ok &= (r+d+n==0)
         if mode==3:ok &= (a+n+d==0)
         if mode==4:ok &= (p+h==0)
         if warm or pressure>=1:ok &= (h+r==0)
         if pressure>=2:ok &= (p+a+h+r==0)
         if mode==1 and turf:ok=mask==0
         utility=(92+98*grain+50*low-27*texture-17*motion)*n+(94+30*shadow)*d
         utility+=r*(108+70*texture-30*text)+s*360+a*(77+29*texture-32*text)
         utility+=h*(207-42*text-31*motion)+p*(128+50*turf+30*motion)
         utility+=16*n*d-20*n*r-21*r*a+18*h*r+20*a*p
         utility-=time*(1+pressure+warm)+mem*(2+warm)
         utility-=55*warm*(a+p+n)+50*pressure*(a+n+d)
         if mode==0 or (mode==5 and not low):utility=utility*0
         score=np.where(ok,700*utility-time*time*(1+warm+pressure),-1000000000)
         best=np.argmax(score[:,None]-700*switching,axis=0)
         assert np.all(ok[best])
         result[mode,scene,resize,warm,pressure]=mask[best]
    raw=result.tobytes()
    out.mkdir(parents=True,exist_ok=True)
    (out/'policy.lut').write_bytes(raw)
    (out/'meta.json').write_text(json.dumps(dict(schema=1,axes=['mode','scene','scale','warm','budget','previous'],dimensions=result.shape,modules=['clean','deband','reconstruct','scale','rcas','detail','sport','tone'],combinations=256,bytes=len(raw),sha256=sha(raw),calibration=cost),indent=2))
    print("LUT",len(raw),sha(raw),np.unique(result))
if __name__=='__main__':compile_policy(json.loads((src/'matriz.json').read_text()),Path(sys.argv[1]))
