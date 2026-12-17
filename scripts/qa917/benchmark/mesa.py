"""Reproduce los programas extraídos de EasuProgram en un pbuffer RGBA8."""
import os,json,csv,time,sys
from pathlib import Path
from ctypes import CDLL,c_char_p as S,c_float as F,c_int as I,c_void_p as P,byref,create_string_buffer
import numpy as np
os.environ.update(EGL_PLATFORM='surfaceless', LIBGL_ALWAYS_SOFTWARE='1',LP_NUM_THREADS='5')
apps=['90511','90521','adapt']
W,H=3840,2160
eg=CDLL('libEGL.so.1')
g=CDLL('libGLESv2.so.2')
for n in ['eglGetDisplay','eglCreateContext','eglCreatePbufferSurface']:getattr(eg,n).restype=P
d=P(eg.eglGetDisplay(None)); assert d and eg.eglInitialize(d,None,None)
conf,count=P(),I()
assert eg.eglChooseConfig(d,(I*13)(12339,1,12352,4,12324,8,12323,8,12322,8,12321,8,12344),byref(conf),1,byref(count)) and count.value
surf=P(eg.eglCreatePbufferSurface(d,conf,(I*5)(12375,W,12374,H,12344)))
ct=P(eg.eglCreateContext(d,conf,None,(I*3)(12440,2,12344)))
assert surf and ct and eg.eglMakeCurrent(d,surf,surf,ct)
g.glGetString.restype=S
print(g.glGetString(0x1f01).decode(),g.glGetString(0x1f02).decode(),flush=True)
g.glDisable(0x0BD0)
verts=(F*8)(-1,-1,1,-1,-1,1,1,1)
def compileGL(a):
 p=g.glCreateProgram()
 for suffix,t in [('.vert',0x8B31),('.frag',0x8B30)]:
  shader=g.glCreateShader(t);source=S(Path(a+suffix).read_bytes())
  g.glShaderSource(shader,1,byref(source),None);g.glCompileShader(shader)
  ok=I();g.glGetShaderiv(shader,0x8b81,byref(ok))
  if not ok.value:
   buf=create_string_buffer(4096);g.glGetShaderInfoLog(shader,4096,None,buf);raise Exception(buf.value)
  g.glAttachShader(p,shader)
 g.glLinkProgram(p);g.glGetProgramiv(p,0x8b82,byref(ok));assert ok.value
 g.glUseProgram(p);pos=g.glGetAttribLocation(p,b'aPosition');assert pos>=0
 g.glVertexAttribPointer(pos,2,0x1406,0,0,verts);g.glEnableVertexAttribArray(pos)
 loc={n:g.glGetUniformLocation(p,('u'+n).encode()) for n in (['Ape','Tex','Prev','Step','Output','Mask','Mode','Noise','Detail','History'] if a=='adapt' else ['Tex','Prev','Step','Output','Mask','Mode','Noise','Detail','History'] if a=='legacy' else ['Tex','Prev','Step','Level','Dnr','Spatial','Contour','Sharp'])};assert min(loc.values())>=0
 g.glUniform1i(loc['Tex'],0);g.glUniform1i(loc['Prev'],1);return p,loc
progs={a:compileGL(a) for a in apps}
textures=(I*2)();g.glGenTextures(2,textures)
for i in range(2):
 g.glActiveTexture(0x84C0+i);g.glBindTexture(3553,textures[i])
 for x,y in [(0x2800,9729),(0x2801,9729),(0x2802,33071),(0x2803,33071)]:g.glTexParameteri(3553,x,y)
def upload(img,prev=None,out=None):
 global w,h,wo,ho
 h,w=img.shape[:2];wo,ho=out or (w,h)
 assert 0<wo<=W and 0<ho<=H
 g.glViewport(0,0,wo,ho)
 for i,b in enumerate((img,prev if prev is not None else img)):
  rgba=np.empty((h,w,4),'u1');rgba[:,:,:3]=b[:,:,:3];rgba[:,:,3]=255
  g.glActiveTexture(0x84c0+i);g.glTexImage2D(3553,0,6408,w,h,0,6408,5121,P(rgba.ctypes.data))
 assert g.glGetError()==0
def draw(a,level,contour,sharp,spatial=0,dnr=0,bench=False,ape=(.2,.3,.05,.08)):
 p,l=progs[a];g.glUseProgram(p);g.glUniform2f(l['Step'],F(1/w),F(1/h))
 if a=='adapt':g.glUniform4f(l['Ape'],*map(F,ape))
 if a in ('legacy','adapt'):g.glUniform2f(l['Output'],F(wo),F(ho))
 for n,v in ([('Mask',level),('Noise',contour),('Detail',sharp),('Mode',spatial),('History',dnr)] if a in ('legacy','adapt') else [('Level',level),('Contour',contour),('Sharp',sharp),('Spatial',spatial),('Dnr',dnr)]):g.glUniform1f(l[n],F(v))
 if bench:
  g.glFinish();t=time.perf_counter_ns();g.glDrawArrays(5,0,4);g.glFinish();elapsed=(time.perf_counter_ns()-t)/1e6;assert g.glGetError()==0;return elapsed
 g.glDrawArrays(5,0,4)
 result=np.empty((ho,wo,4),'u1')
 g.glReadPixels(0,0,wo,ho,6408,5121,P(result.ctypes.data));assert g.glGetError()==0
 return result[:,:,:3]
def params(a):
 c=json.load(open(a+'-perfiles.json'));gx={x['id']:x for x in c['grainX']['classes']}
 return {p['id']:(min(p['denoiseMilli']*.001,gx[p['grainClass']]['spatialLuma']*.16),min(p['detailMilli']*.001,gx[p['grainClass']]['sharpLimit'])) for p in c['profiles']}
