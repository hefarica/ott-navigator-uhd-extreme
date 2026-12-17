"""Extract the compiled graphics inputs into a clean benchmark directory."""
import ast,json,os,re,subprocess,sys,zipfile
from pathlib import Path
for tag,key in [('90511','A'),('90521','CANDIDATE')]:
    with zipfile.ZipFile(os.environ[key]) as z:
        d=Path('inputs')/tag
        d.mkdir(parents=True,exist_ok=False)
        z.extract('classes4.dex',d)
        subprocess.run(['java','-Xmx1024m','-cp',os.environ['CP'],'org.jf.baksmali.Main','d','-j','3',str(d/'classes4.dex'),'-o',str(d/'s4')],check=True)
        p=next(d.rglob('EasuProgram.smali')).read_text()
        ctor=re.search(r'^\.method [^\n]+ <init>\(.*?^\.end method',p,re.M|re.S)[0]
        vert,frag=[ast.literal_eval(v) for v in re.findall(r'const-string(?:/jumbo)? [vp]\d+, (".*")$',ctor,re.M) if 'aPosition;' in v or 'gl_FragColor' in v]
        Path(tag+'.vert').write_bytes(vert.encode());Path(tag+'.frag').write_bytes(frag.encode())
        if tag=='90511':Path('90511-perfiles.json').write_bytes(z.read('assets/contours.json'))
        else:
            for fn,dst in [('visual.json','visual.json'),('visual.py','visual.py'),('vision.bin','vision.bin'),('policy.lut','policy.lut'),('base.vert','adapt.vert'),('adapt.frag','adapt.frag')]:
                Path(dst).write_bytes(z.read('assets/qa917/'+fn))
assert Path('90511.frag').read_bytes()==Path('90521.frag').read_bytes()
print('PASS original program preserved')
