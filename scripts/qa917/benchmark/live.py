"""Closed-loop visual test. The actual production Java classes read real 32x18 RGBA samples from the test renders.
CLI python3 live.py <reference> <build-assets> <jvm-dir> <results-json>. JSON_JAR is required.
"""
from mesa import *
import subprocess as sp,hashlib
root=Path(sys.argv[1]).resolve()
sys.path.insert(0,str(root))
from banco import medir
source=np.load(root/'fuente.npy',mmap_mode='r')
ref=np.load(root/'referencia.npy',mmap_mode='r')
assert hashlib.sha256((root/'fuente.npy').read_bytes()).hexdigest()=='4cbfe0912086f7f00fc0aec45e27176f994b310a9c6e343ff094f592f4e18fe9'
assets=Path(sys.argv[2])
assert (assets/'adapt.frag').read_bytes()==Path('adapt.frag').read_bytes()
vm=sp.Popen(['java','-cp',sys.argv[3]+os.pathsep+os.environ['JSON_JAR'],'cristal.krystal.VisionChecks',str(assets),'trace'],stdin=sp.PIPE,stdout=sp.PIPE)
def thumb(image):
    # 3840x2160 -> 32x18. Bilinear samples lie between the four middle pixel centres.
    p=image[59::120,59::120].astype('u2')+image[59::120,60::120]+image[60::120,59::120]+image[60::120,60::120]
    v=np.full((18,32,4),255,'u1');v[:,:,:3]=(p+2)//4
    return v
def previous(prev):
    g.glActiveTexture(0x84C1)
    g.glTexImage2D(3553,0,6408,32,18,0,6408,5121,P(prev.ctypes.data))
    assert g.glGetError()==0
a,b=params('90511')['P3']
frames=np.empty_like(ref);events=[]
upload(source[0],out=(3840,2160))
last=thumb(draw('90511',1,a,b,0,0))
try:
 for block in range(3):
    vm.stdin.write(last.tobytes());vm.stdin.flush()
    pending=last
    for i in range(6):
        state=json.loads(vm.stdout.readline());events.append(state)
        mask=state['mask']
        v=[state[k] for k in ('denoise','sharp','vibrance','microcontrast')]
        upload(source[i],out=(3840,2160))
        previous(last)
        frames[i]=(draw('adapt',mask,a,b,4,0 if state['cut'] else 1,ape=v)
                   if mask else draw('90511',1,a,b,0,0))
        if i==0:pending=thumb(frames[i])
    last=pending
 assert vm.wait(10)==0 and all(e['mask'] for e in events[-6:])
finally:
 if vm.poll() is None:vm.kill()
name=Path(sys.argv[4])
row=dict(nombre="921 · APE en vivo",**medir(frames,ref),sha256=hashlib.sha256(frames).hexdigest())
rows=[r for r in json.loads(name.read_text()) if r['nombre']!=row['nombre']]
name.write_text(json.dumps(rows+[row],indent=2,ensure_ascii=False)+'\n')
Path('operador.json').write_text(json.dumps(dict(window='50 fps simulated 6 ms available, 12 warmup + 6 frames',operator='local',events=events,metrics=row),indent=2)+'\n')
print('Masks',[e['mask'] for e in events])
print(row)
