"""Private side-by-side lab package. Requires the byte-exact 90512 and user's lab signing material."""
import sys,os,re,hashlib,zipfile,struct,shutil,subprocess,copy,json,zlib,time
from pathlib import Path
from hooks import hook
from visualcompile import compile_visual
from gate import accepted
from policy import compile_policy,sha
here=Path(__file__).resolve().parent
tools=here.parent/'voraz'/'tooling'
sys.path.append(str(here.parent/'cristal957'))
import reader_abi
base=Path(os.environ['AND']).resolve()
old='com.hfrc.ottnavigator.voraz90512'
new='com.hfrc.ottnavigator.cristal921'
sig=re.compile(r'META-INF/(?:MANIFEST.MF|[^/]+\.(?:SF|RSA|DSA|EC))$',re.I)
cp=os.environ['CP']
def run(*args):
    t=time.monotonic()
    subprocess.run(list(map(str,args)),check=True)
    print('OK',str(args[0]),round(time.monotonic()-t,2),'s',flush=True)
def aligned(z,src,data):
    x=copy.copy(src);x.extra=b''
    if x.compress_type==zipfile.ZIP_STORED:
        n=16384 if x.filename.endswith('.so') else 4
        offset=z.fp.tell()+30+len(x.filename.encode())
        if offset%n:
            k=(-(offset+4))%n;x.extra=struct.pack('<HH',0xd935,k)+bytes(k)
    z.writestr(x,data)
def u(s):return s.encode('utf-16le')
def ident(k,d):
    assert len(old)==len(new)
    if k=='AndroidManifest.xml':
        assert d.count(u(old))==3 and d.count(u('9.5.7'))==1
        assert d.count(struct.pack('<I',90512))==1
        return d.replace(u(old),u(new)).replace(u('9.5.7'),u('921AP')).replace(struct.pack('<I',90512),struct.pack('<I',90521))
    assert d.count(b'Cristal x6 QA')==1 and d.count(u(old))>=1
    return d.replace(u(old),u(new)).replace(b'Cristal x6 QA',b'Cristal921-AP')
def dexnames(d):
    assert d[:4]==b'dex\n' and hashlib.sha1(d[32:]).digest()==d[12:32]
    num=lambda i:struct.unpack_from('<I',d,i)[0]
    assert num(8)==zlib.adler32(d[12:])
    for j in range(num(96)):
        cls=num(num(100)+32*j)
        k=num(num(60)+4*num(num(68)+4*cls))
        while d[k]&128:k+=1
        yield d[k+1:d.index(b'\0',k+1)]
def main(out):
    assert __debug__ and sha(base.read_bytes())=='426ff3a2978f87aaddb91061035a91084eff1cdb880bcf9c49e5097935296539'
    out.mkdir(parents=True,exist_ok=False)
    assets=out/'qa917';classes=out/'classes';classes.mkdir()
    compile_policy(json.loads((here/'matriz.json').read_text()),assets)
    for filename in ['base.vert','adapt.frag']:shutil.copyfile(here/'gl'/filename,assets/filename)
    for name in ['visual.json','visual.py']:
        shutil.copyfile(here/name,assets/name)
    compiled=compile_visual(here/'visual.py')
    (assets/'vision.bin').write_bytes(compiled)
    pins='package cristal.krystal;\nfinal class Pins {\n'
    for name,f in [('VISUAL','visual.json'),('SCRIPT','visual.py'),('VM','vision.bin'),('VERTEX','base.vert'),('FRAGMENT','adapt.frag'),('POLICY','policy.lut')]:
        pins+='static final String '+name+'="'+sha((assets/f).read_bytes())+'";\n'
    with zipfile.ZipFile(base) as original:
        profiles=json.loads(original.read('assets/contours.json'))
    limits={v['id']:v['bppFloor'] for v in profiles['grainX']['classes']}
    pins+='static double bpp(String k){\n'
    for v in profiles['profiles']:
        assert re.fullmatch(r'P[0-5](?:[.]5)?',v['id'])
        pins+='if("'+v['id']+'".equals(k))return '+str(limits[v['grainClass']])+';\n'
    pins+='return 0.;}\n'
    gate=here/'auto.json'
    auto=gate.exists() and accepted(json.loads(gate.read_text()),assets)
    pins+='static final boolean AUTO='+str(auto).lower()+';\n'
    if gate.exists():shutil.copyfile(gate,assets/'auto.json')
    print('AUTO qualification',auto)
    (out/'Pins.java').write_text(pins+'}\n')
    run('java','--add-exports','java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED','-cp',cp,tools/'Headers.java',base,out/'headers.jar')
    run('java','-m','jdk.compiler/com.sun.tools.javac.Main','-source','8','-target','8','-Xlint:-options','-bootclasspath',os.environ['SDKJAR'],'-classpath',out/'headers.jar','-d',classes,*sorted((here/'src').glob('*.java')),out/'Pins.java')
    run('java','-cp',os.environ['DX'],'com.android.dx.command.Main','--dex','--min-sdk-version=21','--output='+str(out/'classes7.dex'),classes)
    with zipfile.ZipFile(base) as z:
        patch={k:ident(k,z.read(k)) for k in ('AndroidManifest.xml','resources.arsc')}
        z.extract('classes4.dex',out)
    run('java','-Xmx1024m','-cp',cp,'org.jf.baksmali.Main','d','-j','3',out/'classes4.dex','-o',out/'s4')
    hook(out/'s4',out/'changes')
    run('java','-cp',cp,'org.jf.smali.Main','a','--api','28','-j','2',out/'changes','-o',out/'edits.dex')
    run('java','-cp',cp,tools/'Merge.java',out/'classes4.dex',out/'edits.dex',out/'new4.dex')
    patch['classes4.dex']=(out/'new4.dex').read_bytes()
    patch['classes7.dex']=(out/'classes7.dex').read_bytes()
    for p in sorted(assets.iterdir()):patch['assets/qa917/'+p.name]=p.read_bytes()
    unsigned=out/'draft.apk'
    with zipfile.ZipFile(base) as src,zipfile.ZipFile(unsigned,'w') as z:
        for info in src.infolist():
            k=info.filename
            if not sig.fullmatch(k):aligned(z,info,patch[k] if k in patch else src.read(k))
        for k in patch:
            if k not in src.namelist():
                item=zipfile.ZipInfo(k,date_time=(2026,12,15,0,0,0));item.compress_type=8
                z.writestr(item,patch[k])
    apk=out/'Cristal-921-APE-90521-Lab.apk'
    signer=['java','-cp',os.environ['SIGNER'],'com.android.apksigner.ApkSignerTool']
    run(*signer,'sign','--ks',os.environ['LAB_KEY'],'--ks-pass','file:'+os.environ['LAB_PW_FILE'],
        '--v1-signing-enabled','true','--v2-signing-enabled','true','--v3-signing-enabled','true',
        '--v4-signing-enabled','false','--out',apk,unsigned)
    report=subprocess.check_output([*signer,'verify','--verbose','--print-certs',str(apk)],text=True)
    assert 'Verified using v2 scheme (APK Signature Scheme v2): true' in report
    cert=re.search('certificate SHA-256 digest: ([0-9a-f]+)',report)[1]
    same=cert in subprocess.check_output([*signer,'verify','--print-certs',str(base)],text=True)
    (out/'firma.txt').write_text(report)
    stats={};seen=set()
    with zipfile.ZipFile(apk) as z,zipfile.ZipFile(base) as oldapk:
        assert not z.testzip() and len(z.namelist())==len(set(z.namelist()))
        assert {k for k in z.namelist() if not sig.fullmatch(k)}=={k for k in oldapk.namelist() if not sig.fullmatch(k)}|set(patch)
        for item in z.infolist():
            k=item.filename
            if not item.compress_type:
                z.fp.seek(item.header_offset+26);a,b=struct.unpack('<HH',z.fp.read(4))
                assert (item.header_offset+30+a+b)%(16384 if k.endswith('.so') else 4)==0
            if sig.fullmatch(k):continue
            d=z.read(k)
            assert d==(patch[k] if k in patch else oldapk.read(k))
            if k.endswith('.dex'):
                cls=list(dexnames(d));assert not seen.intersection(cls) and len(cls)==len(set(cls))
                seen.update(cls);stats[k]={'sha':sha(d),'classes':len(cls)}
                if k=='classes7.dex':assert b'Lcristal/krystal/KrystalProbe;' in cls
        assert len(stats)==7 and all(len(json.loads(z.read('assets/lab-%s.json'%i))['profiles'])==12 for i in range(4))
    reader_abi.verify_transport(apk)
    run('java','-cp',cp,tools/'Links.java',apk)
    run('java','-cp',cp,here/'Links.java',apk)
    previous=Path(os.environ['REFERENCE917'])
    assert sha(previous.read_bytes())=='229be2084131b24a3afdf2c5325b4a3be31d3e7bb28169aa4c6dea76af0d48b8'
    with zipfile.ZipFile(apk) as z, zipfile.ZipFile(previous) as r:
        for k in set(z.namelist()) | set(r.namelist()):
            if sig.fullmatch(k) or k.startswith('assets/qa917/') or k in ('AndroidManifest.xml','resources.arsc','classes7.dex'):continue
            assert z.read(k)==r.read(k),k
        print('PASS payload parity 917 including DEX 1-6, all libraries and nonvisual assets')
    result=dict(applicationId=new,code=90521,versionName='921AP',sha=sha(apk.read_bytes()),baseline=sha(base.read_bytes()),reference917=sha(previous.read_bytes()),cert=cert,sameAs90512=same,classes=len(seen),dex=stats,delta={k:sha(d) for k,d in patch.items()},installed=False,device_tests='PENDING',accepted=False)
    (out/'binario.json').write_text(json.dumps(result,indent=2)+'\n')
    print('PASS',apk.name,result['sha'],'classes',len(seen),'same certificate',same)
if __name__=='__main__':main(Path(sys.argv[1]).resolve())
