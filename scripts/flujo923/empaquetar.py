"""Rebuild the independent 90523 lab after Gradle unit tests. No device operations.
Run from the project root with JDK 17, Android SDK 36 and a standard debug key.
"""
from pathlib import Path
import copy, hashlib, json, os, re, struct, subprocess, tempfile, zipfile, zlib

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
BASE = Path.home()/'Downloads/Cristal-921-APE-90521/Cristal-921-APE-90521-Lab.apk'
SHA = '66bcc14c6212ee8fca628e44c932f9843c2e1c14c69d02519105c8a00d2e82b6'
OUT = ROOT/'app/build/outputs/av923'
OLD = 'com.hfrc.ottnavigator.cristal921'
NEW = 'com.hfrc.ottnavigator.cristal923'
OUTPUT = 'Cristal-923-AV-90523.apk'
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


LAB = 'assets/lab_bulletproof/'
CERT = '1935b44070faa3a59386ebe3c83aeedf5b834d4b0bd4bed0c256439adc08faf2'
BUNDLE = {'lab-4.json':'a1addbaa29df80d0d87bfff7d74034d2f4d9c38bac158e7132cdaddb8b5b3a87',
          'contours-4.json':'6599d9504ee9d2182e5008e3f764f03b463d41506c8e001068979edc2af043d8',
          'lut.bin':'81363a377e86193c02f66bda2fecd9375af442b6e5f65db7a587ca02091e8f17'}
ABIS={'arm64-v8a':'aarch64-linux-android23','armeabi-v7a':'armv7a-linux-androideabi23','x86_64':'x86_64-linux-android23'}
NATIVE={'lib/'+abi+'/libcristalclock.so' for abi in ABIS}
EXTRA = {LAB+path for path in [*BUNDLE,'identidad.json']} | NATIVE


def digest(source,patch):
    h=hashlib.sha256()
    for n in sorted(set(source.namelist()) | set(patch),key=lambda s:s.encode('utf-16be')):
        if n.endswith('/') or n==LAB+'identidad.json' or SIGN.fullmatch(n): continue
        check('\n' not in n and '\r' not in n, 'Non-canonical path')
        h.update((sha(patch[n] if n in patch else source.read(n))+' '+n+'\n').encode())
    return h.hexdigest()


def ident(name, data):
    def u(s): return s.encode('utf-16le')
    def code(i): return struct.pack('<I', i)
    manifest = name == 'AndroidManifest.xml'
    changes = [(u(OLD), u(NEW), 3 if manifest else 1)]
    changes += ([(u('921AP'), u('923AV'), 1), (code(90521),code(90523),1)]
                if manifest else [(b'Cristal921-AP', b'Cristal923-AP',1)])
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
            k=(-(at+6))%n
            entry.extra=struct.pack('<HHH',0xd935,k+2,n)+bytes(k)
    out.writestr(entry,data)


def collect(tmp, base):
    app=ROOT/'app/build/tmp/kotlin-classes/baseDebug'
    java=ROOT/'app/build/intermediates/javac/baseDebug/compileBaseDebugJavaWithJavac/classes'
    shader=ROOT/'module/shaders/build/tmp/kotlin-classes/debug'
    net=ROOT/'core/net/build/tmp/kotlin-classes/debug'
    netjava=ROOT/'core/net/build/intermediates/javac/debug/compileDebugJavaWithJavac/classes'
    groups=[
        (app,PACKAGE+'playback/', 'SerialSwitchQueue'),
        (net,PACKAGE+'net/', 'ReglasHttp Resource UrlConnectionHttpTransport'),
        (netjava,'cristal/entrega/', 'DeliveryEvidence KrystalDeliverySelector'),
        (app,PACKAGE+'ingest/', 'IngestController'),
        (app,PACKAGE+'playback/net/', 'ResilientHttpEngine ResilientHttpConnection'),
        (app,PACKAGE+'playback/', 'ChannelAudioSync PcmAdjustment ProbeRenderersFactory LiveReadAhead Continuidad DecisionFlujo EventosFlujo Flujo LiveReserve LiveBody PulsoVideo LabStore Lectura4'),
        (java,'cristal/metadata/', 'CatalogStore CristalMetadata CristalPlaybackPlan MetadataBridge'),
        (java,'cristal/flujo/', 'MarcaVps ReservaLab'),
        (java,'com/hfrc/ottnavigator/lab/', ' '.join(sorted(p.stem for p in
            (ROOT/'app/src/main/java/com/hfrc/ottnavigator/lab').glob('*.java')))),
        (java,'cristal/voraz/', 'Control Media Segments Serial Wire Store Raw Catalog'),
        (app, PACKAGE+'playback/', 'ContourLab ContourWindow ThermalWindow NativeLiveRouting PlaybackShaderController PlaybackController'),
        (app, PACKAGE+'ui/', 'LabActivity'),
        (shader, PACKAGE+'module/shaders/', 'LiveFrameBudget'),
        (java, 'cristal/krystal/', 'Governor Lab Render Meter CrystalEffect HdrShader Vision')]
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
                    if stem=='IngestController':
                        for prefix in (b'cache',b'cached'):
                            old=prefix+b'$app_baseDebug'
                            new=prefix+b'$app_fullRelease'
                            data=data.replace(b'\x01'+struct.pack('>H',len(old))+old,
                                b'\x01'+struct.pack('>H',len(new))+new)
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
        check(payload(z)==payload(source) | EXTRA,'Changed file list')
        check(digest(z,{})==json.loads(z.read(LAB+'identidad.json'))['payload_sha256'],'Identity mismatch')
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
    sdk=Path(os.environ['ANDROID_HOME']) if 'ANDROID_HOME' in os.environ else Path(os.environ['LOCALAPPDATA'])/'Android/Sdk'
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
        check({'classes4.dex','classes5.dex','classes6.dex','classes7.dex'} <= set(patch),'Missing flow runtime')
        check(not (EXTRA & set(source.namelist())), 'Extra assets exist')
        for name,expected in BUNDLE.items():
            data=(HERE/'lab'/name).read_bytes()
            check(sha(data)==expected, name)
            patch[LAB+name]=data
        ndk=sdk/'ndk/27.3.13750724/toolchains/llvm/prebuilt/windows-x86_64/bin'
        for abi,trip in ABIS.items():
            so=temp/(abi+'.so')
            run(ndk/'clang.exe','--target='+trip,'-std=c11','-Oz','-Wall','-Werror','-fPIC','-shared',
                '-Wl,-z,max-page-size=16384','-Wl,-z,relro,-z,now','-Wl,-soname,libcristalclock.so',
                HERE/'reloj.c','-lEGL','-o',so)
            patch['lib/'+abi+'/libcristalclock.so']=so.read_bytes()
        proof=dict(package=NEW,version_code=90523,base_sha256=SHA,certificate_sha256=CERT,
                   payload_sha256=digest(source,patch))
        patch[LAB+'identidad.json']=(json.dumps(proof,indent=2,sort_keys=True)+'\n').encode()
        unsigned=temp/'aligned.apk'
        with zipfile.ZipFile(unsigned,'w') as dst:
            for name in sorted(NATIVE):
                aligned(dst,zipfile.ZipInfo(name),patch[name])
            for info in source.infolist():
                name=info.filename
                if not SIGN.fullmatch(name):
                    aligned(dst,info,patch[name] if name in patch else source.read(name))
            for name in sorted(EXTRA-NATIVE):
                if name in NATIVE: aligned(dst,zipfile.ZipInfo(name),patch[name])
                else: dst.writestr(zipfile.ZipInfo(name),patch[name],compress_type=zipfile.ZIP_DEFLATED)
        run(lib.parent/'zipalign.exe','-c','-P','16','4',unsigned)
        apk=temp/OUTPUT
        tool=['java','-cp',str(lib/'apksigner.jar'),'com.android.apksigner.ApkSignerTool']
        run(*tool,'sign','--ks',key,'--ks-key-alias','androiddebugkey','--ks-pass','pass:android',
            '--key-pass','pass:android','--v1-signing-enabled','true','--v2-signing-enabled','true',
            '--v3-signing-enabled','true','--v4-signing-enabled','false','--out',apk,unsigned)
        report=subprocess.check_output([*tool,'verify','--verbose','--print-certs',str(apk)],text=True,errors='replace')
        for ver in (1,2,3):
            check(re.search(rf'Verified using v{ver} scheme .*: true',report),'Signature '+str(ver))
        cert=re.search(r'certificate SHA-256 digest: ([0-9a-f]{64})',report.replace('\r',''))
        check(cert and cert[1]==CERT,'Unexpected certificate fingerprint')
        run(lib.parent/'zipalign.exe','-c','-P','16','4',apk)
        stats=validate(apk,source,patch)
        selected=(temp/'classes.txt').read_text(encoding='ascii').splitlines()
        result=dict(applicationId=NEW,versionCode=90523,versionName='923AV',sha256=sha(apk.read_bytes()),
                    baseline=SHA,certificate=cert[1],dex=stats,selected=selected,installed=False,
                    deviceTests='PENDING',signature='local Android debug',baseAssetsUnchanged=True,lab=proof,inputs=BUNDLE)
        apk.replace(OUT/OUTPUT)
        (OUT/'binario.json').write_text(json.dumps(result,indent=2)+'\n',encoding='utf8')
        print('PASS',OUTPUT,result['sha256'],len(selected),'selected',flush=True)


if __name__=='__main__':
    main()
