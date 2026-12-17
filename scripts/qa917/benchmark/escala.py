"""Cross-check real GL programs with the held-out 6 RGB frames of the FFmpeg 4K test.
Run from a copy of the extracted inputs. Pass source directory of FFmpeg test and output filename.
Optional fourth input is the Krystal 920 fragment for its separate reference run.
"""
from mesa import *
from controls import weights
import hashlib
root=Path(sys.argv[1]).resolve()
sys.path.insert(0,str(root))
from banco import medir
source=np.load(root/'fuente.npy',mmap_mode='r')
ref=np.load(root/'referencia.npy',mmap_mode='r')
assert source.shape==(6,1080,1920,3) and ref.shape==(6,2160,3840,3)
assert hashlib.sha256((root/'fuente.npy').read_bytes()).hexdigest()=='4cbfe0912086f7f00fc0aec45e27176f994b310a9c6e343ff094f592f4e18fe9'
out=[]
a,b=params('90511')['P3']
def measure(label,app,mask,mode):
    frames=np.empty_like(ref)
    for i,pic in enumerate(source):
        upload(pic,source[max(i-1,0)],(3840,2160))
        if app=='adapt':frames[i]=draw(app,mask,a,b,mode,0,ape=weights("P3",mode,2.))
        else:frames[i]=draw(app,mask,a,b,mode,0)
    row=dict(nombre=label,**medir(frames,ref),mask=int(mask),sha256=hashlib.sha256(frames).hexdigest())
    print(label,round(row['psnr_y_db'],4),round(row['logo_rmse'],4),round(row['ruido_sigma'],4),flush=True)
    out.append(row)
measure("Normal 90511 · P3","90511",1,0)
if len(sys.argv)>3:
    Path('krystal.vert').write_bytes(Path('90511.vert').read_bytes())
    Path('krystal.frag').write_bytes(Path(sys.argv[3]).read_bytes())
    progs['krystal']=compileGL('krystal')
    measure("920 · Mobile","krystal",1,0)
    measure("920 · Detail","krystal",2,0)
for label in ['917','921']:
    if label=='917':progs['legacy']=compileGL('legacy')
    lut=np.fromfile(label+'.lut',dtype='u1').reshape(6,128,2,2,3,128)
    # Same input, source profile, cooling, quality and exposure for every run.
    # No Máximo at 50 fps. Each test is a shader measurement with fixed scene gates.
    for mode,name in [(1,'Limpieza HD'),(2,'Deportes'),(3,'Detalle'),(5,'Auto')]:
        measure(label+' · '+name,'legacy' if label=='917' else 'adapt',int(lut[mode,103,1,0,0,0]),mode)
Path(sys.argv[2]).write_text(json.dumps(out,indent=2,ensure_ascii=False)+'\n')
