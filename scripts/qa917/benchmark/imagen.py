"""Secuencia numérica repetible. Imagen en escala de gris y RGB sRGB de 8 bits."""
from mesa import *
import subprocess as sp,hashlib
n=8
h0=int(sys.argv[1]) if len(sys.argv)>1 else 540
assert h0 in [540,720,1080]
w0=h0*16//9
scale=h0/540
def p(v):return round(v*scale)
prefix='' if h0==540 else str(h0)+'-'
y,x=np.mgrid[:h0,:w0].astype('f')/scale
def frame(i):
 rgb=np.zeros((h0,w0,3),'f')
 rgb[:p(140)]=[95,150,174]
 rgb[p(140):p(260)]=np.array([184,129,94])+ (2*np.sin(x*.18)+1.4*np.sin(y*.45+x*.43))[p(140):p(260),:,None]
 tex=(5*np.sin(x*1.04+y*.12)+5*np.cos(y*1.8+x*.14)+7*np.sin(x*.29+y*.1))
 rgb[p(260):p(420)]=np.array([65,130,53])+tex[p(260):p(420),:,None]
 # Círculo móvil, banda blanca y bordes fuertes
 circle=np.clip(20.75-np.hypot(x-556-36*i,y-350),0,1)
 rgb=rgb*(1-circle[:,:,None])+circle[:,:,None]*235
 rgb[p(420):]=24
 for j,v in enumerate([16,48,128,200,235]):rgb[p(420):,p(j*92):p((j+1)*92)]=v
 rgb[p(420):,p(480):]=np.where((((x[p(420):,p(480):]+3)//12)%2==0)[:,:,None],42,218)
 # Trazo monocolor y logotipo sintético de barras
 rgb[p(14):p(126),p(590):p(924)]=38
 for xx,dx in [(605,1),(615,2),(630,3),(650,5),(680,9),(706,17),(740,32)]:
  rgb[p(24):p(116),p(xx):p(xx+dx)]=226
 rgb[p(24):p(116),p(800):p(895)]=221;rgb[p(40):p(100),p(816):p(879)]=43
 return np.rint(rgb).astype('u1')
clean=np.stack([frame(i) for i in range(n)])
rng=np.random.default_rng(90514+h0-540)
noisy=np.clip(np.rint(clean+rng.normal(0,3.1,(n,h0,w0,1))+rng.normal(0,.75,clean.shape)),0,255).astype('u1')
def pipe(cmd,data):
 return sp.run(['ffmpeg','-v','error','-nostdin','-threads','1','-filter_threads','1']+cmd,check=True,input=data,stdout=sp.PIPE).stdout
def code(enc,fmt,q=21):
 opt=['-x265-params','pools=none:frame-threads=1:log-level=error'] if enc=='libx265' else []
 stream=pipe(['-f','rawvideo','-pix_fmt','rgb24','-s',f'{w0}x{h0}','-r','50','-i','pipe:0','-an','-vf','scale=out_color_matrix=bt709','-c:v',enc,'-threads','1','-preset','fast','-crf',str(q),'-pix_fmt','yuv420p','-colorspace','bt709']+opt+['-f',fmt,'pipe:1'],noisy.tobytes())
 raw=pipe(['-f',fmt,'-i','pipe:0','-pix_fmt','rgb24','-f','rawvideo','pipe:1'],stream)
 print(fmt,q,len(stream),hashlib.sha256(raw).hexdigest(),flush=True)
 return np.frombuffer(raw,'u1').reshape(clean.shape)
def Y(img):return img[:,:,0]*np.float32(.2126)+img[:,:,1]*np.float32(.7152)+img[:,:,2]*np.float32(.0722)
def rmse(x):return np.sqrt(np.mean(x*x,dtype=np.float64))
def metrics(out,ref,i):
 z=Y(out);d=z-ref
 rm=rmse(d)
 ball=556+36*i
 flat=d[p(12):p(127),p(16):p(540)];skin=d[p(150):p(252),p(16):p(540)];grass=d[p(270):p(406),p(16):p(498)]
 logo=d[p(18):p(122),p(598):p(910)];move=d[p(317):p(383),p(ball-33):p(ball+33)];edge=z[p(434):p(526),p(495):p(941)]
 contrast=(edge[:,0:p(432)].reshape(-1,p(12))[:,p(1)]-edge[:,0:p(432)].reshape(-1,p(12))[:,p(9)]).astype('f')
 # Escalón de referencia 42..218. Exceso medio, no interpretado como halo subjetivo.
 excess=np.maximum(0,np.maximum(42-edge,edge-218))
 return [rm,20*np.log10(255/rm) if rm!=0 else 120,flat.std(),rmse(skin),rmse(grass),rmse(logo),rmse(move),np.abs(contrast).mean(),excess.mean(),d.mean(),(np.sum((z<.5)|(z>254.5))/z.size*100)]
col=['rmse','psnr','grano','tono','textura','logo','balon','contraste','exceso','sesgo','recorte']
cases={'RGB':noisy,'AVC':code('libx264','h264'),'HEVC':code('libx265','hevc')} if h0==540 else {f'{name}-{q}':code(enc,fmt,q) for name,enc,fmt in [('AVC','libx264','h264'),('HEVC','libx265','hevc')] for q in (18,23,28)}
