"""Rebuild the independent 90524 lab after Gradle unit tests. No device operations.
Run from the project root with JDK 17, Android SDK 36 and the local certificate matching 923AP.
"""
from pathlib import Path
import copy, hashlib, json, os, re, struct, subprocess, tempfile, zipfile, zlib

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
BASE = Path.home()/'Downloads/Cristal-923-Lab/Cristal-923-APE-90523-Lab.apk'
SHA = '576536624109eadbe2cfd42ab1afa3cedc49a8c2505b077d9c48c686b7cd60cd'
OUT = ROOT/'app/build/outputs/cristal924'
OLD = 'com.hfrc.ottnavigator.cristal923'
NEW = 'com.hfrc.ottnavigator.cristal924'
OUTPUT = 'Cristal-924-APE-90524-Lab.apk'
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
CERT = '5ab2c78214460a98358591c64ef6c72320f867d57e65aa593d92a29bc698425e'
BUNDLE = json.loads((HERE/'huellas.json').read_text(encoding='utf8'))['assets']
ABIS={'arm64-v8a':'aarch64-linux-android23','armeabi-v7a':'armv7a-linux-androideabi23','x86_64':'x86_64-linux-android23'}
NATIVE={'lib/'+abi+'/libcristalclock.so' for abi in ABIS}
LANGS={'assets/idiomas924/ajustes-'+lang+'.xml':ROOT/'app/src/main/res'/folder/'ajustes924.xml'
       for lang,folder in [('es','values'),('en','values-en')]}
LUTA = 'assets/krystal/route_lut.bin'
AARDIR = ROOT/'app/libs/aarx'
ENG = {'assets/metadata/catalogo.json','assets/metadata/fluency.json','assets/krystal/engine_routes.json','assets/krystal/shaka/index.html','assets/krystal/shaka/shaka-player.compiled.js',
       'lib/arm64-v8a/libvlc.so','lib/arm64-v8a/libvlcjni.so','lib/arm64-v8a/libc++_shared.so'}
EXTRA = NATIVE | set(LANGS) | {LUTA} | ENG | {'classes8.dex'}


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
    changes += ([(u('923AP'), u('924AP'), 1), (code(90523),code(90524),1)]
                if manifest else [(b'Cristal923-AP', b'Cristal924-AP',1)])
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
        (app, PACKAGE+'playback/', 'ContourLab ContourWindow ThermalWindow NativeLiveRouting PlaybackShaderController PlaybackController ShaderLiveGate MinterpGate'),
        (shader, PACKAGE+'module/shaders/', 'NlmEffect NlmTuning NlmProgram LiveFrameBudget QualityProbe'),
        (app, PACKAGE+'uhd/route/', 'RouteAdvisor RouteLut'),
        (app, PACKAGE+'uhd/engine/', 'EngineRouter VlcEngine ShakaEngine EngineHost'),
        (app, PACKAGE+'uhd/sync/', 'CatalogSync'),
        (app, PACKAGE+'uhd/cadence/', 'CadenceGovernor'),
        (app, PACKAGE, 'MainActivity PlaybackService'),
        (app, PACKAGE+'ui/', 'LabActivity'),
        (java, 'cristal/krystal/', 'Governor Lab Render Meter CrystalEffect HdrShader Vision')]
    # Explicitly include every generated top-level class for reviewed Kotlin
    # files. Keep the singleton Compose lambda owner as its own root.
    inputs=json.loads((HERE/'modulos.json').read_text(encoding='utf8'))
    seen=set()
    bySource={name:False for name in inputs}
    if inputs:
        for cf in sorted((app/PACKAGE).rglob('*.class')):
            if '$' in cf.stem and not cf.stem.startswith('ComposableSingletons$'): continue
            data=cf.read_bytes()
            for name in inputs:
                marker=name.encode('ascii')
                if b'\x01'+struct.pack('>H',len(marker))+marker in data:
                    stem=cf.stem.split('$',2)
                    if stem[0]=='ComposableSingletons' and len(stem)>2: continue
                    bySource[name]=True
                    groups.append((app,cf.parent.relative_to(app).as_posix()+'/',cf.stem))
        check(all(bySource.values()),'No compiled class '+str([k for k,v in bySource.items() if not v]))
    epg=ROOT/'app/src/main/java'/PACKAGE/'epg'
    if epg.exists():
        groups.append((java,PACKAGE+'epg/',' '.join(sorted(p.stem for p in epg.glob('*.java')))))
    pins={v.encode():sha(base.read(k)).encode() for k,v in PIN.items()}
    roots=[]
    with zipfile.ZipFile(tmp/'changes.jar','w') as jar:
        for folder, package, names in groups:
            for stem in names.split():
                if package+stem in seen: continue
                seen.add(package+stem)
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
                          'sameAs923':(data==source.read(n)) if n in source.namelist() else False}
        check(set(stats)-{'classes8.dex'}==set(DEX),'DEX inventory')
        check(all(len(json.loads(z.read(f'assets/lab-{i}.json'))['profiles'])==12 for i in range(4)), 'Profiles')
    return stats


def main():
    check(sha(BASE.read_bytes())==SHA,'Wrong base APK')
    sdk=Path(os.environ['ANDROID_HOME']) if 'ANDROID_HOME' in os.environ else Path(os.environ['LOCALAPPDATA'])/'Android/Sdk'
    lib=sdk/'build-tools/36.0.0/lib'
    ext=Path('/tmp/p925/jars')
    jars=[]
    for name in ('dexlib2-2.5.2.jar','guava-31.0.1-jre.jar','failureaccess-*.jar','jsr305-*.jar'):
        files=sorted(ext.rglob(name))
        if not files and '*' in name: continue
        check(files,'Missing '+name)
        jars.append(str(files[0]))
    cp=os.pathsep.join(jars)
    key=Path('/home/ubuntu/krystal/keys/krystal913.p12')
    check(key.is_file(),'Missing default Android debug keystore')
    runVerify=['java','-cp',str(lib/'apksigner.jar'),'com.android.apksigner.ApkSignerTool','verify','--print-certs']
    original = subprocess.check_output([*runVerify,str(BASE)],text=True,errors='replace')
    check(len(re.findall(r'certificate SHA-256 digest: ([0-9a-f]{64})',original))>=1,'Source signed')
    env=os.environ.copy()
    env['CRISTAL_LOCAL_STORE']=open('/home/ubuntu/krystal/keys/krystal913.pw').read().strip()
    der=subprocess.check_output(['keytool','-exportcert','-keystore',str(key),'-alias','krystal913','-storepass:env','CRISTAL_LOCAL_STORE'],env=env)
    check(sha(der)==CERT,'Local certificate differs from the original. Signing prohibited.')
    print('CERTIFICATE MATCH 923AP',CERT,flush=True)
    subprocess.run([os.sys.executable,'-I',str(HERE/'migrar.py'),'--check'],check=True)
    OUT.mkdir(parents=True,exist_ok=True)
    def run(*args):
        subprocess.run([str(v) for v in args],check=True,env=env)
    with tempfile.TemporaryDirectory(dir=OUT) as td, zipfile.ZipFile(BASE) as source:
        temp=Path(td)
        edits=temp/'d8'
        edits.mkdir()
        collect(temp,source)
        deps=(ROOT/'app/build/classpath924.txt').read_text(encoding='utf8').splitlines()
        check(deps and all(Path(f).exists() for f in deps),'Gradle classpath')
        args=temp/'classpath.args'
        # One argument per line, independent of the Windows command length limit.
        args.write_text(''.join('--classpath\n'+Path(path).as_posix()+'\n' for path in deps),encoding='utf8')
        run('java','-Xmx1200m','-cp',lib/'d8.jar','com.android.tools.r8.D8','--min-api','23',
            '@'+str(args),'--lib',sdk/'platforms/android-36/android.jar','--output',edits,temp/'changes.jar')
        check([p.name for p in edits.glob('*.dex')]==['classes.dex'],'Expected one D8 output')
        # libvlc (org.videolan.*) no existe en el BASE: va en su propio classes8.dex.
        (temp/'libdex').mkdir()
        run('java','-Xmx1500m','-cp',lib/'d8.jar','com.android.tools.r8.D8','--min-api','23',
            '--lib',sdk/'platforms/android-36/android.jar','--output',temp/'libdex',AARDIR/'classes.jar')
        check([q.name for q in (temp/'libdex').glob('*.dex')]==['classes.dex'],'libvlc dex')
        LIBDEX=(temp/'libdex/classes.dex').read_bytes()
        run('java','-Xmx1800m','-cp',cp,HERE/'Select.java',BASE,edits/'classes.dex',temp,temp/'roots.txt')
        patch={n:ident(n,source.read(n)) for n in ('AndroidManifest.xml','resources.arsc')}
        OLD_CERT=b'1935b44070faa3a59386ebe3c83aeedf5b834d4b0bd4bed0c256439adc08faf2'
        for path in temp.glob('classes*.dex'):
            check(path.name in DEX, 'DEX name')
            data=path.read_bytes()
            if OLD_CERT in data:
                b=bytearray(data.replace(OLD_CERT,CERT.encode()))
                b[12:32]=hashlib.sha1(bytes(b[32:])).digest()
                b[8:12]=struct.pack('<I',zlib.adler32(bytes(b[12:])))
                path.write_bytes(bytes(b))
                print('re-signed LabIdentity CERT in',path.name,flush=True)
            patch[path.name]=path.read_bytes()
        check('classes4.dex' in patch and 'classes7.dex' in patch,'Expected player and visual changes')
        check({'classes.dex','classes4.dex','classes6.dex','classes7.dex'} <= set(patch)&set(DEX),'Expected DEX set')
        check('classes5.dex' not in patch,'Keep 923AP RefreshHost in classes5.dex intact')
        check(not (EXTRA & set(source.namelist())), 'Extra assets exist')
        for name,expected in BUNDLE.items():
            data=(HERE/'lab'/name).read_bytes()
            check(sha(data)==expected, name)
            patch[LAB+name]=data
        ndk=sdk/'ndk/27.3.13750724/toolchains/llvm/prebuilt/linux-x86_64/bin'
        for abi,trip in ABIS.items():
            so=temp/(abi+'.so')
            run(ndk/'clang','--target='+trip,'-std=c11','-Oz','-Wall','-Werror','-fPIC','-shared',
                '-Wl,-z,max-page-size=16384','-Wl,-z,relro,-z,now','-Wl,-soname,libcristalclock.so',
                HERE.parent/'flujo923/reloj.c','-lEGL','-o',so)
            patch['lib/'+abi+'/libcristalclock.so']=so.read_bytes()
        import xml.etree.ElementTree as ET
        ids=None
        for n,p in LANGS.items():
            patch[n]=p.read_bytes()
            entries=ET.fromstring(patch[n]).findall('string')
            keys={e.attrib['name'] for e in entries if e.text and e.text.strip()}
            check(len(keys)==len(entries)==38 and (ids is None or ids==keys),'ES/EN resources')
            ids=keys
        print('I18N ES/EN 38/38',flush=True)
        patch['classes8.dex']=LIBDEX
        patch[LUTA]=(ROOT/'app/src/main/assets/krystal/route_lut.bin').read_bytes()
        for rel in ('assets/metadata/catalogo.json','assets/metadata/fluency.json','assets/krystal/engine_routes.json','assets/krystal/shaka/index.html','assets/krystal/shaka/shaka-player.compiled.js'):
            patch[rel]=(ROOT/'app/src/main'/rel).read_bytes()
        for so in ('libvlc.so','libvlcjni.so','libc++_shared.so'):
            patch['lib/arm64-v8a/'+so]=(AARDIR/'jni/arm64-v8a'/so).read_bytes()
        print('MOTORES assets+so',flush=True)
        check(len(patch[LUTA])==20+15360*2+15360//8,'route_lut.bin shape')
        proof=dict(package=NEW,version_code=90524,base_sha256=SHA,certificate_sha256=CERT,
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
            aligned(dst,zipfile.ZipInfo('classes8.dex'),patch['classes8.dex'])
            aligned(dst,zipfile.ZipInfo(LUTA),patch[LUTA])
            for n in sorted(ENG):
                aligned(dst,zipfile.ZipInfo(n),patch[n])
            for n in sorted(LANGS):
                dst.writestr(zipfile.ZipInfo(n),patch[n],compress_type=zipfile.ZIP_DEFLATED)
        run(lib.parent/'zipalign','-c','-P','16','4',unsigned)
        apk=temp/OUTPUT
        tool=['java','-cp',str(lib/'apksigner.jar'),'com.android.apksigner.ApkSignerTool']
        run(*tool,'sign','--ks',key,'--ks-key-alias','krystal913','--ks-pass','env:CRISTAL_LOCAL_STORE',
            '--key-pass','env:CRISTAL_LOCAL_STORE','--v1-signing-enabled','true','--v2-signing-enabled','true',
            '--v3-signing-enabled','true','--v4-signing-enabled','false','--out',apk,unsigned)
        report=subprocess.check_output([*tool,'verify','--verbose','--print-certs',str(apk)],text=True,errors='replace')
        for ver in (1,2,3):
            check(re.search(rf'Verified using v{ver} scheme .*: true',report),'Signature '+str(ver))
        cert=re.search(r'certificate SHA-256 digest: ([0-9a-f]{64})',report.replace('\r',''))
        check(cert and cert[1]==CERT,'Unexpected certificate fingerprint')
        run(lib.parent/'zipalign','-c','-P','16','4',apk)
        stats=validate(apk,source,patch)
        selected=(temp/'classes.txt').read_text(encoding='ascii').splitlines()
        result=dict(applicationId=NEW,versionCode=90524,versionName='924AP',sha256=sha(apk.read_bytes()),
                    baseline=SHA,certificate=cert[1],dex=stats,selected=selected,installed=False,
                    retired=(temp/'retired.txt').read_text(encoding='ascii').splitlines(),
                    deviceTests='PENDING',signature='local Android debug',baseApkUnchanged=True,lab=proof,inputs=BUNDLE)
        check(sha(BASE.read_bytes())==SHA,'Original modified')
        (OUT/'firma.txt').write_text(report,encoding='utf8')
        apk.replace(OUT/OUTPUT)
        (OUT/'binario.json').write_text(json.dumps(result,indent=2)+'\n',encoding='utf8')
        print('PASS',OUTPUT,result['sha256'],len(selected),'selected',flush=True)


if __name__=='__main__':
    main()
