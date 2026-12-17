"""Run JVM checks against classes from Gradle and the signed 924 zip. No ADB."""
from pathlib import Path
import hashlib,os,sys,subprocess,xml.etree.ElementTree as ET
root=Path(__file__).resolve().parents[2]
os.chdir(root)
out=Path('app/build/outputs/cristal924')
apk=out/'Cristal-924-APE-90524-Lab.apk'
sdk=Path(os.environ['ANDROID_HOME'])
jar=Path(sys.argv[1])
if hashlib.sha256(jar.read_bytes()).hexdigest()!='3cf6cd6892e32e2b4c1c39e0f52f5248a2f5b37646fdfbb79a66b46b618414ed':
    raise ValueError('org.json hash mismatch')
for folder,task in [('app','testBaseDebugUnitTest'),('core/net','testDebugUnitTest')]:
    results=[ET.parse(f).getroot() for f in Path(folder,'build/test-results',task).glob('TEST-*.xml')]
    summary={k:sum(int(r.get(k,0)) for r in results) for k in ('tests','failures','errors','skipped')}
    print('Gradle',folder,summary,flush=True)
    if not results or sum(v for k,v in summary.items() if k!='tests')!=0: raise RuntimeError(folder)
jvm=Path('build/pruebas924/boot')
jvm.mkdir(exist_ok=True,parents=True)
stdlib=next((Path.home()/'.gradle/caches/modules-2/files-2.1/org.jetbrains.kotlin/kotlin-stdlib/2.2.10').rglob('kotlin-stdlib-2.2.10.jar'))
cp=[jvm,jar,stdlib]
for mod,variant in [('app','baseDebug'),('core/net','debug'),('core/player','debug'),('core/common','debug'),('module/shaders','debug')]:
    folder=Path(mod)/'build'
    cp.append(folder/'tmp/kotlin-classes'/variant)
    cp.extend((folder/'intermediates/javac'/variant).glob('*/classes'))
cp=os.pathsep.join(str(x) for x in [*cp,sdk/'platforms/android-36/android.jar'] if x.exists())
here=Path('scripts/flujo924')
def call(*a):subprocess.run([str(x) for x in a],check=True)
call('javac','-encoding','UTF-8','-d',jvm,'-classpath',cp,here/'PruebaLectura.java',*sorted((here/'prueba').rglob('*.java')))
for t in ['PruebaLectura','com.hfrc.ottnavigator.lab.PruebaIdentidad']:
    call('java','-Dfile.encoding=UTF-8','-cp',cp,t,apk)

