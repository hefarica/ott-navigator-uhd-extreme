"""Build a side-by-side QA application from an authenticated, unmodified local 90511."""
from pathlib import Path
import os,copy,re,struct,subprocess,sys,zipfile,hashlib,json,gzip,shutil
from catalog import catalog,sha,check,DNA,CONTOUR
from hooks import edit
SRC=Path(__file__).resolve().parent
sys.path.insert(0,str(SRC.parent/'cristal957'))
import reader_abi
OLD='com.hfrc.ottnavigator.cristal957'
NEW='com.hfrc.ottnavigator.voraz90512'
SIGN=re.compile(r'META-INF/(?:MANIFEST.MF|[^/]+\.(?:SF|RSA|DSA|EC))$',re.I)
def run(*args):
    subprocess.run(list(map(str,args)),cwd=SRC,check=True)
def ident(x):return x.encode('utf-16le')
def patch(name,blob):
    check(len(NEW)==len(OLD),'identity length')
    if name=='AndroidManifest.xml':
        check(blob.count(ident(OLD))==3 and blob.count(struct.pack('<I',90511))==1,'AndroidManifest')
        return blob.replace(ident(OLD),ident(NEW)).replace(struct.pack('<I',90511),struct.pack('<I',90512))
    if name=='resources.arsc':
        check(blob.count(b'Cristal 9.5.7')==1 and len(b'Cristal 9.5.7')==len(b'Cristal x6 QA'),'app label')
        return blob.replace(ident(OLD),ident(NEW)).replace(b'Cristal 9.5.7',b'Cristal x6 QA')
    return blob
def aligned(z,info,data):
    entry=copy.copy(info);entry.extra=b''
    if entry.compress_type==zipfile.ZIP_STORED:
        n=16384 if entry.filename.endswith('.so') else 4
        offset=z.fp.tell()+30+len(entry.filename.encode())
        if offset%n:
            k=(-(offset+4))%n
            entry.extra=struct.pack('<HH',0xd935,k)+bytes(k)
    z.writestr(entry,data)
def verify(apk,src,out):
    pins={};classes=set()
    with zipfile.ZipFile(apk) as z, zipfile.ZipFile(src) as old:
        check(z.testzip()==None and len(z.namelist())==len(set(z.namelist())),'zip')
        for info in z.infolist():
            n=info.filename
            if not info.compress_type:
                z.fp.seek(info.header_offset+26)
                a,b=struct.unpack('<HH',z.fp.read(4))
                check((info.header_offset+30+a+b)%(16384 if n.endswith('.so') else 4)==0,n)
            if SIGN.fullmatch(n):continue
            x=z.read(n)
            if n in old.namelist() and old.read(n)==x:continue
            pins[n]=sha(x)
            if n in ('resources.arsc','AndroidManifest.xml'):
                check(x==patch(n,old.read(n)) and ident(OLD) not in x,'identity')
        check(set(pins)==set('classes4.dex classes5.dex classes6.dex AndroidManifest.xml resources.arsc assets/lab-3.json assets/contours.json assets/toma-backup.gz'.split()),'unexpected delta')
        check(set(n for n in old.namelist() if not SIGN.fullmatch(n))<=set(z.namelist()),'missing original')
        data=z.read('assets/lab-3.json')
        check(data==gzip.decompress(z.read('assets/toma-backup.gz')),'fallback')
        check(sha(data)==json.loads(z.read('assets/contours.json'))['baseSha256'],'contour seal')
        dex=z.read('classes4.dex')
        for n in ('assets/lab-3.json','assets/contours.json'):check(pins[n].encode() in dex,'PIN')
        check(DNA.encode() not in dex and CONTOUR.encode() not in dex,'stale PIN')
        for i in range(1,7):
            data=z.read('classes'+(str(i) if i>1 else '')+'.dex')
            check(hashlib.sha1(data[32:]).digest()==data[12:32],'DEX signature')
            def u32(p):return struct.unpack_from('<I',data,p)[0]
            for j in range(u32(96)):
                cls=u32(u32(100)+32*j)
                k=u32(u32(60)+4*u32(u32(68)+4*cls))
                while data[k]&128:k+=1
                name=data[k+1:data.index(b'\0',k+1)]
                check(name not in classes,'duplicate class')
                classes.add(name)
    reader_abi.verify_transport(apk)
    run('java','-cp',os.environ['CP'],'tooling/Links.java',apk)
    result={'applicationId':NEW,'code':90512,'baseline':sha(src.read_bytes()),'sha256':sha(apk.read_bytes()),'changed':pins,
        'classes':len(classes),'installed':False,'hardware_validation':'pending'}
    (out/'binario.json').write_text(json.dumps(result,indent=2)+'\n')
    print(json.dumps(result,indent=2))
def build():
    baseline=Path(os.environ['AND']).resolve()
    out=Path(sys.argv[1]).resolve()
    out.mkdir(parents=True,exist_ok=False)
    cp=os.environ['CP'];jar=Path(os.environ['SDKJAR']).resolve()
    signer=os.environ['SIGNER']
    d=out/'dex';d.mkdir()
    derived=out/'derived';classes=out/'classes';classes.mkdir()
    dna,overlay=catalog(baseline,derived)
    with zipfile.ZipFile(baseline) as z:
        for i in (4,5):z.extract('classes%d.dex'%i,d)
    run('java','--add-exports','java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED','-cp',cp,'tooling/Headers.java',baseline,out/'headers.jar')
    run('java','-m','jdk.compiler/com.sun.tools.javac.Main','-source','8','-target','8','-Xlint:-options','-bootclasspath',jar,'-classpath',out/'headers.jar','-d',classes,*sorted((SRC/'src').glob('*.java')),derived/'Catalog.java')
    run('java','-cp',os.environ['DX'],'com.android.dx.command.Main','--dex','--min-sdk-version=21','--output='+str(d/'classes6.dex'),classes)
    for i in (4,5):
        run('java','-Xmx1100m','-cp',cp,'org.jf.baksmali.Main','d','-j','3',d/f'classes{i}.dex','-o',d/f's{i}')
    edit(d,dna,overlay)
    change={}
    for i in (4,5):
        run('java','-cp',cp,'org.jf.smali.Main','a','--api','28','-j','2',d/f'mod{i}','-o',d/f'edit{i}.dex')
        run('java','-cp',cp,'tooling/Merge.java',d/f'classes{i}.dex',d/f'edit{i}.dex',d/f'v{i}.dex')
        change[f'classes{i}.dex']=(d/f'v{i}.dex').read_bytes()
    for n in ['lab-3.json','contours.json','toma-backup.gz']:change['assets/'+n]=(derived/n).read_bytes()
    unsigned=out/'aligned.apk'
    with zipfile.ZipFile(baseline)as base, zipfile.ZipFile(unsigned,'w')as z:
        for item in base.infolist():
            n=item.filename
            if not SIGN.fullmatch(n):
                aligned(z,item,change[n] if n in change else patch(n,base.read(item)))
        z.writestr('classes6.dex',(d/'classes6.dex').read_bytes(),compress_type=8)
    apk=out/'Cristal-Voraz-x6-90512-Lab.apk'
    tool=['java','-cp',signer,'com.android.apksigner.ApkSignerTool']
    run(*tool,'sign','--ks',os.environ['LAB_KEY'],'--ks-pass','file:'+os.environ['LAB_PW_FILE'],
        '--v1-signing-enabled','true','--v2-signing-enabled','true','--v3-signing-enabled','true',
        '--v4-signing-enabled','false','--out',apk,unsigned)
    cert=subprocess.check_output([*tool,'verify','--verbose','--print-certs',str(apk)],text=True)
    check('Verified using v2 scheme (APK Signature Scheme v2): true' in cert,'v2')
    (out/'firma.txt').write_text(cert)
    verify(apk,baseline,out)
if __name__=='__main__':build()
