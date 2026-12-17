"""Rebuild the independent 90522 lab after Gradle unit tests. No device operations.
Run from the project root with JDK 17, Android SDK 36 and a standard debug key.
"""
from pathlib import Path
import copy, hashlib, json, os, re, struct, subprocess, tempfile, zipfile, zlib

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
BASE = Path.home()/'Downloads/Cristal-921-APE-90521/Cristal-921-APE-90521-Lab.apk'
SHA = '66bcc14c6212ee8fca628e44c932f9843c2e1c14c69d02519105c8a00d2e82b6'
OUT = ROOT/'app/build/outputs/visual922'
OLD = 'com.hfrc.ottnavigator.cristal921'
NEW = 'com.hfrc.ottnavigator.cristal922'
OUTPUT = 'Cristal-922-APE-90522-Lab.apk'
SIGN = re.compile(r'META-INF/(?:MANIFEST[.]MF|[^/]+[.](?:SF|RSA|DSA|EC))',re.I)
PACKAGE = 'com/hfrc/ottnavigator/uhdextreme/'
PIN = {'assets/lab-3.json': '488fef17f3030a8898ac0fe4c0d6897afce46c5ed34e9a47c3ed122f4efe6493',
       'assets/contours.json': '0f37b7cbd01d78003959729e7458e00b0d840c4d7c56631a6b3ebdb30cb11ddb'}
DEX = ['classes.dex']+[f'classes{i}.dex' for i in range(2,8)]


def check(ok, why):
    if not ok:
        raise ValueError(why)


def sha(b):
    return hashlib.sha256(b).hexdigest()


def ident(name, data):
    def u(s): return s.encode('utf-16le')
    def code(i): return struct.pack('<I', i)
    manifest = name == 'AndroidManifest.xml'
    changes = [(u(OLD), u(NEW), 3 if manifest else 1)]
    changes += ([(u('921AP'), u('922AP'), 1), (code(90521),code(90522),1)]
                if manifest else [(b'Cristal921-AP', b'Cristal922-AP',1)])
    for before, after, count in changes:
        check(len(before)==len(after) and data.count(before)==count, name)
        data=data.replace(before,after)
    return data


def aligned(out, info, data):
    entry = copy.copy(info)
    entry.extra = b''
    if entry.compress_type==zipfile.ZIP_STORED:
        n=16384 if entry.filename.endswith('.so') else 4
        at=out.fp.tell()+30+len(entry.filename.encode())
        if at%n:
            k=(-(at+4))%n
            entry.extra=struct.pack('<HH',0xd935,k)+bytes(k)
    out.writestr(entry,data)


def collect(tmp, base):
    app=ROOT/'app/build/tmp/kotlin-classes/baseDebug'
    java=ROOT/'app/build/intermediates/javac/baseDebug/compileBaseDebugJavaWithJavac/classes'
    shader=ROOT/'module/shaders/build/tmp/kotlin-classes/debug'
    groups=[
        (app, PACKAGE+'playback/', 'ContourLab ContourWindow ThermalWindow NativeLiveRouting PlaybackShaderController PlaybackController'),
        (app, PACKAGE+'ui/', 'LabActivity'),
        (shader, PACKAGE+'module/shaders/', 'LiveFrameBudget'),
        (java, 'cristal/krystal/', 'Governor Lab Render Meter CrystalEffect HdrShader')]
    pins={v.encode():sha(base.read(k)).encode() for k,v in PIN.items()}
    roots=[]
    with zipfile.ZipFile(tmp/'changes.jar','w') as jar:
        for folder, package, names in groups:
            for stem in names.split():
                roots.append('L'+package+stem+';')
                parent=folder/package
                classes=[parent/(stem+'.class')]+sorted(parent.glob(stem+'$*.class'))
                for path in classes:
                    data=path.read_bytes()
                    for old,new in pins.items():
                        if path.name=='ContourLab.class':
                            check(old in data or new in data,'ContourLab asset pin '+old.decode())
                        data=data.replace(old,new)
                    jar.writestr(zipfile.ZipInfo(package+path.name),data)
    (tmp/'roots.txt').write_text('\n'.join(roots)+'\n', encoding='ascii')


def validate(apk,source,patch):
    stats={}
    with zipfile.ZipFile(apk) as z:
        check(z.testzip() is None and len(z.namelist())==len(set(z.namelist())),'ZIP')
        payload=lambda x: {n for n in x.namelist() if not SIGN.fullmatch(n)}
        check(payload(z)==payload(source),'Changed file list')
        for info in z.infolist():
            n=info.filename
            if info.compress_type==zipfile.ZIP_STORED:
                z.fp.seek(info.header_offset+26)
                a,b=struct.unpack('<HH',z.fp.read(4))
                check((info.header_offset+30+a+b)%(16384 if n.endswith('.so') else 4)==0,'Alignment '+n)
            if SIGN.fullmatch(n): continue
            data=z.read(n)
            check(data==(patch[n] if n in patch else source.read(n)),'Unexpected delta '+n)
            if n.endswith('.dex'):
                check(data[:4]==b'dex\n' and hashlib.sha1(data[32:]).digest()==data[12:32] and
                      struct.unpack_from('<I',data,8)[0]==zlib.adler32(data[12:]),'DEX '+n)
                stats[n]={'sha256':sha(data),'classes':struct.unpack_from('<I',data,96)[0],
                          'sameAs921':data==source.read(n)}
        check(set(stats)==set(DEX),'DEX inventory')
        check(all(len(json.loads(z.read(f'assets/lab-{i}.json'))['profiles'])==12 for i in range(4)), 'Profiles')
    return stats


def main():
    check(sha(BASE.read_bytes())==SHA,'Wrong base APK')
    sdk=Path(os.environ['LOCALAPPDATA'])/'Android/Sdk'
    lib=sdk/'build-tools/36.0.0/lib'
    ext=sdk/'cmdline-tools/latest/lib/external'
    jars=[]
    for name in ('dexlib2-2.5.2.jar','guava-31.0.1-jre.jar','failureaccess-*.jar','jsr305-*.jar'):
        files=sorted(ext.rglob(name))
        if not files and '*' in name: continue
        check(files,'Missing '+name)
        jars.append(str(files[0]))
    cp=os.pathsep.join(jars)
    key=Path.home()/'.android/debug.keystore'
    check(key.is_file(),'Missing default Android debug keystore')
    OUT.mkdir(parents=True,exist_ok=True)
    def run(*args):
        subprocess.run([str(v) for v in args],check=True)
    with tempfile.TemporaryDirectory(dir=OUT) as td, zipfile.ZipFile(BASE) as source:
        temp=Path(td)
        edits=temp/'d8'
        edits.mkdir()
        collect(temp,source)
        run('java','-Xmx1200m','-cp',lib/'d8.jar','com.android.tools.r8.D8','--min-api','23',
            '--lib',sdk/'platforms/android-36/android.jar','--output',edits,temp/'changes.jar')
        check([p.name for p in edits.glob('*.dex')]==['classes.dex'],'Expected one D8 output')
        run('java','-Xmx1800m','-cp',cp,HERE/'Select.java',BASE,edits/'classes.dex',temp,temp/'roots.txt')
        patch={n:ident(n,source.read(n)) for n in ('AndroidManifest.xml','resources.arsc')}
        for path in temp.glob('classes*.dex'):
            check(path.name in DEX, 'DEX name')
            patch[path.name]=path.read_bytes()
        check('classes4.dex' in patch and 'classes7.dex' in patch,'Expected player and visual changes')
        unsigned=temp/'aligned.apk'
        with zipfile.ZipFile(unsigned,'w') as dst:
            for info in source.infolist():
                name=info.filename
                if not SIGN.fullmatch(name):
                    aligned(dst,info,patch[name] if name in patch else source.read(name))
        apk=temp/OUTPUT
        tool=['java','-cp',str(lib/'apksigner.jar'),'com.android.apksigner.ApkSignerTool']
        run(*tool,'sign','--ks',key,'--ks-key-alias','androiddebugkey','--ks-pass','pass:android',
            '--key-pass','pass:android','--v1-signing-enabled','true','--v2-signing-enabled','true',
            '--v3-signing-enabled','true','--v4-signing-enabled','false','--out',apk,unsigned)
        report=subprocess.check_output([*tool,'verify','--verbose','--print-certs',str(apk)],text=True,errors='replace')
        for ver in (1,2,3):
            check(re.search(rf'Verified using v{ver} scheme .*: true',report),'Signature '+str(ver))
        cert=re.search(r'certificate SHA-256 digest: ([0-9a-f]{64})',report.replace('\r',''))
        check(cert,'Missing certificate fingerprint')
        stats=validate(apk,source,patch)
        selected=(temp/'classes.txt').read_text(encoding='ascii').splitlines()
        result=dict(applicationId=NEW,versionCode=90522,versionName='922AP',sha256=sha(apk.read_bytes()),
                    baseline=SHA,certificate=cert[1],dex=stats,selected=selected,installed=False,
                    deviceTests='PENDING',signature='local Android debug',assetsUnchanged=True)
        apk.replace(OUT/OUTPUT)
        (OUT/'binario.json').write_text(json.dumps(result,indent=2)+'\n',encoding='utf8')
        print('PASS',OUTPUT,result['sha256'],len(selected),'selected',flush=True)


if __name__=='__main__':
    main()
