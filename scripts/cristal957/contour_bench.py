"""Render the shipped GLSL on headless Mesa. Synthetic SDR anchors, never a device FPS test."""
import os
import re
import json
from pathlib import Path
from ctypes import (CDLL, c_char_p as S, c_float as F, c_int as I, c_void_p as P,
                    byref, create_string_buffer)
import numpy as np

os.environ.setdefault("EGL_PLATFORM", "surfaceless")
os.environ.setdefault("LIBGL_ALWAYS_SOFTWARE", "1")
egl = CDLL("libEGL.so.1")
gl = CDLL("libGLESv2.so.2")
for name in ("eglGetDisplay", "eglCreateContext", "eglCreatePbufferSurface"):
    getattr(egl, name).restype = P
root = Path(__file__).resolve().parents[2]
source = next((root/"module/shaders/src/main").rglob("EasuEffect.kt")).read_text()
overlay = json.loads((root/"app/src/main/assets/contours.json").read_text())
profiles = overlay["profiles"]
classes = {s["id"]: s for s in overlay["grainX"]["classes"]}
assert len(classes) == 4
W, H = 256, 128
display = P(egl.eglGetDisplay(None))
assert display and egl.eglInitialize(display, None, None)
conf, count = P(), I()
params = (I*13)(0x3033,1,0x3040,4,0x3024,8,0x3023,8,0x3022,8,0x3021,8,0x3038)
assert egl.eglChooseConfig(display, params, byref(conf), 1, byref(count)) and count.value
surface = P(egl.eglCreatePbufferSurface(display, conf, (I*5)(0x3057,W,0x3056,H,0x3038)))
context = P(egl.eglCreateContext(display, conf, None, (I*3)(0x3098,2,0x3038)))
assert surface and context and egl.eglMakeCurrent(display,surface,surface,context)
gl.glGetString.restype = S
print(gl.glGetString(0x1F01).decode())
program = gl.glCreateProgram()
for name, kind in (("VERTEX",0x8B31),("FRAGMENT",0x8B30)):
    src = S(re.search('val '+name+' = """(.*?)"""',source,re.S)[1].encode())
    shader = gl.glCreateShader(kind)
    gl.glShaderSource(shader,1,byref(src),None)
    gl.glCompileShader(shader)
    ok = I()
    gl.glGetShaderiv(shader,0x8B81,byref(ok))
    if not ok.value:
        buf = create_string_buffer(4096)
        gl.glGetShaderInfoLog(shader,len(buf),None,buf)
        raise RuntimeError(buf.value)
    gl.glAttachShader(program,shader)
gl.glLinkProgram(program)
gl.glGetProgramiv(program,0x8B82,byref(ok))
assert ok.value
gl.glUseProgram(program)
gl.glDisable(0x0BD0)
gl.glViewport(0,0,W,H)
pos = gl.glGetAttribLocation(program,b"aPosition")
verts = (F*8)(-1,-1,1,-1,-1,1,1,1)
gl.glVertexAttribPointer(pos,2,0x1406,0,0,verts)
gl.glEnableVertexAttribArray(pos)

def loc(n):
    index = gl.glGetUniformLocation(program,n.encode())
    assert index >= 0, n
    return index

gl.glUniform2f(loc("uStep"),F(1/W),F(1/H))
gl.glUniform1i(loc("uTex"),0)
gl.glUniform1i(loc("uPrev"),0)
tex = I()
gl.glGenTextures(1,byref(tex))
gl.glBindTexture(3553,tex)
for x, y in ((0x2800,9729),(0x2801,9729),(0x2802,33071),(0x2803,33071)):
    gl.glTexParameteri(3553,x,y)
image = np.zeros((H,W,4),np.uint8)
rgb = image[:,:,:3]
image[:,:,3] = 255
rng = np.random.default_rng(90510)
# Flat areas, a skin-toned patch, a soft transition, and hard edges with no headroom.
rgb[:48,:] = 128 + rng.integers(-4,5,(48,W,1))
rgb[48:80,:] = [184,129,94] + rng.integers(-3,4,(32,W,1))
rgb[80:96,:] = np.array([32]*127+[60,196]+[224]*127)[None,:,None]
rgb[96:112,128:] = 255
for i,col in enumerate(((0,0,0),(255,255,255),(16,16,16),(235,235,235),
                         (245,22,12),(0,230,30),(28,32,255),(184,129,94))):
    rgb[112:,32*i:32*i+32] = col
gl.glTexImage2D(3553,0,6408,W,H,0,6408,5121,P(image.ctypes.data))

def render(level,denoise,detail):
    for n,v in (("uLevel",level),("uContour",denoise),("uSharp",detail),("uSpatial",0),("uDnr",0)):
        gl.glUniform1f(loc(n),F(v))
    gl.glDrawArrays(5,0,4)
    out = np.empty_like(image)
    gl.glReadPixels(0,0,W,H,6408,5121,P(out.ctypes.data))
    assert gl.glGetError()==0
    return out[:,:,:3].astype(int)

assert np.array_equal(render(0,0,0),rgb)
base = rgb.astype(int)
def metrics(x):
    return (x[2:46,:,0].std(), x[50:78,:,0].std(), x[88,128,0]-x[88,127,0])
a,b,edge = metrics(base)
print("reference",round(a,4),round(b,4),edge)
assert len(profiles)==12
for profile in profiles:
    gx = classes[profile["grainClass"]]
    out = render(1,min(profile["denoiseMilli"]/1000,gx["spatialLuma"]*0.16),
                 min(profile["detailMilli"]/1000,gx["sharpLimit"]))
    diff = out-base
    f,s,e = metrics(out)
    bias = float(diff[2:46,:,0].mean())
    assert f<a and s<b and e>edge and abs(bias)<0.1
    assert np.abs(diff).max()<=3 and np.abs(diff[82:94]).max()<=2
    assert np.all(diff[98:110]==0) and np.all(diff[114:]==0)
    assert np.all(np.diff(diff,axis=2)==0)
    print(profile["id"],round(f,4),round(100*(1-f/a),2),round(s,4),round(100*(1-s/b),2),e,round(bias,4))
print("PASS identity, protected edges, black, white, chroma and 12 SDR settings")
