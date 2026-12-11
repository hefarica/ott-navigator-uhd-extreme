from pathlib import Path
from rea_capture_io import ensure_privacy, validate_dump_receipt, write_new, append_manifest_atomic, redacted_command
import argparse,base64,datetime,hashlib,json,os,re,shutil,struct,subprocess,time,xml.etree.ElementTree as ET
ROOT=Path(__file__).resolve().parents[1]
OUT=ROOT/'docs/pages/1761'
ADB=shutil.which('adb') or ''
SERIAL='emulator-5568'
APK_SHA='407d4cbb28325e4980071c17e03810ebdbe90e4331d9ad1e72fba97108f27570'
p=argparse.ArgumentParser()
p.add_argument('section'); p.add_argument('page_id'); p.add_argument('capture_id')
p.add_argument('--repo',type=Path,default=ROOT)
p.add_argument('--adb',default=ADB,required=not bool(ADB))
p.add_argument('--serial',default='emulator-5568')
p.add_argument('--avd',default='ott33')
p.add_argument('--scope',default='settings',choices=['setup','settings'])
p.add_argument('--viewport',default=1,type=int)
p.add_argument('--action',action='append',default=[])
p.add_argument('--actions64',default='')
p.add_argument('--pause',type=float,default=1)
p.add_argument('--launch',action='store_true')
p.add_argument('--tap',nargs=2,type=int)
p.add_argument('--key',nargs='+')
p.add_argument('--text')
p.add_argument('--select-text')
p.add_argument('--select-id')
args=p.parse_args()
ROOT=args.repo.resolve(); OUT=ROOT/'docs/pages/1761'; ADB=args.adb; SERIAL=args.serial
assert SERIAL.startswith('emulator-'),'This collector is restricted to an isolated emulator'
for token in (args.section,args.page_id,args.capture_id):
 if not re.fullmatch(r'[a-zA-Z0-9_-]+',token): raise ValueError('Unsafe path token')
events=[]
def adb(*cmd,timeout=40,binary=False):
 full=[ADB,'-s',SERIAL,*[str(x) for x in cmd]]
 r=subprocess.run(full,stdout=subprocess.PIPE,stderr=subprocess.PIPE,timeout=timeout)
 if not binary: events.append({'command':redacted_command(full),'returncode':r.returncode,'stdout':r.stdout.decode('utf-8','replace').strip(),'stderr':r.stderr.decode('utf-8','replace').strip()})
 if r.returncode: raise RuntimeError(events[-1] if events else r.stderr)
 return r.stdout if binary else r.stdout.decode('utf-8','replace').strip()
assert adb('emu','avd','name').splitlines()[0]==args.avd
assert adb('shell','getprop','sys.boot_completed')=='1','Android boot incomplete'
folder=OUT/args.section; folder.mkdir(parents=True,exist_ok=True)
png=folder/(args.capture_id+'.png'); xml=folder/(args.capture_id+'.xml')
before_file=folder/(args.capture_id+'.before.xml')
if any(path.exists() for path in (png,xml,before_file)): raise FileExistsError('Never overwrite an evidence capture')
if args.launch:
 launch=adb('shell','am','start','-W','-n','studio.scillarium.ottnavigator/.MainActivity')
 assert 'Status: ok' in launch,'Activity launch not confirmed: '+launch
 time.sleep(1)
actions=[json.loads(a) for a in args.action]
if args.actions64: actions.extend(json.loads(base64.b64decode(args.actions64)))
if args.key: actions.append(['key',*args.key])
if args.tap: actions.append(['tap',*args.tap])
if args.text is not None: actions.append(['text',args.text])
selection=None
if args.select_text or args.select_id:
 before_path='/sdcard/rea-'+str(time.time_ns())+'.xml'
 before_out=adb('shell','uiautomator','dump',before_path,timeout=45)
 validate_dump_receipt(before_path,before_out)
 before_xml=adb('exec-out','cat',before_path,binary=True); adb('shell','rm',before_path)
 before_tree=ET.fromstring(before_xml)
 ensure_privacy(before_tree)
 matches=[n for n in before_tree.iter('node') if n.get('package')=='studio.scillarium.ottnavigator' and ((args.select_text and n.get('text')==args.select_text) or (args.select_id and n.get('resource-id')==args.select_id))]
 assert len(matches)==1,'Expected one exact selector match, found '+str(len(matches))
 target=matches[0]; bounds=list(map(int,re.findall(r'-?\d+',target.get('bounds',''))))
 assert len(bounds)==4 and bounds[2]>bounds[0] and bounds[3]>bounds[1]
 write_new(before_file,before_xml)
 selection={'text':target.get('text'),'resource_id':target.get('resource-id'),'bounds':target.get('bounds'),'before_xml':before_file.relative_to(OUT).as_posix(),'before_sha256':hashlib.sha256(before_xml).hexdigest(),'device_path':before_path,'xml_capture':{'device_path':before_path,'dump_stdout':before_out,'dump_returncode':0,'unique_path':True}}
 actions.insert(0,['tap',(bounds[0]+bounds[2])//2,(bounds[1]+bounds[3])//2])
for a in actions:
 if a[0]=='key': adb('shell','input','keyevent',*a[1:])
 elif a[0]=='tap': adb('shell','input','tap',*a[1:])
 elif a[0]=='swipe': adb('shell','input','swipe',*a[1:])
 elif a[0]=='text': adb('shell','input','text',a[1])
 else: raise ValueError('Unsupported input action')
 time.sleep(.35)
time.sleep(args.pause)
remote_xml='/sdcard/rea-'+str(time.time_ns())+'.xml'
dump_output=adb('shell','uiautomator','dump',remote_xml,timeout=45)
validate_dump_receipt(remote_xml,dump_output)
xml_bytes=adb('exec-out','cat',remote_xml,binary=True)
xml_read_at=datetime.datetime.now(datetime.timezone.utc).isoformat()
adb('shell','rm',remote_xml)
tree=ET.fromstring(xml_bytes)
ensure_privacy(tree)
payload=adb('exec-out','screencap','-p',binary=True)
assert payload[:8]==b'\x89PNG\r\n\x1a\n', 'Invalid PNG'
width,height=struct.unpack('>II',payload[16:24])
png_read_at=datetime.datetime.now(datetime.timezone.utc).isoformat()
write_new(png,payload); write_new(xml,xml_bytes)
entry={'ev_id':'REA1761-'+args.section+'-'+args.capture_id,'section':args.section,'page_id':args.page_id,'viewport':args.viewport,'xml':xml.relative_to(OUT).as_posix(),'png':png.relative_to(OUT).as_posix(),'xml_sha256':hashlib.sha256(xml_bytes).hexdigest(),'png_sha256':hashlib.sha256(payload).hexdigest(),'screen':{'width':width,'height':height},'captured_at':datetime.datetime.now(datetime.timezone.utc).isoformat(),'scope':args.scope,'events':events}
entry['selection']=selection
entry['capture_pairing']={'method':'fresh_xml_then_screenshot_non_atomic','xml_read_at':xml_read_at,'png_read_at':png_read_at}
entry['collector_sha256']=hashlib.sha256(Path(__file__).read_bytes()).hexdigest()
entry['collector_helpers_sha256']={'rea_capture_io.py':hashlib.sha256(Path(__file__).with_name('rea_capture_io.py').read_bytes()).hexdigest()}
entry['xml_capture']={'device_path':remote_xml,'dump_stdout':dump_output,'dump_returncode':0,'unique_path':True}
entry['observed_packages']=sorted({n.get('package','') for n in tree.iter('node') if n.get('package')})
entry['target_present']='studio.scillarium.ottnavigator' in entry['observed_packages']
if args.scope=='settings' and not entry['target_present']:
 entry['scope']='setup'; entry['error']='TARGET_PACKAGE_NOT_VISIBLE'
manifest_path=OUT/'manifest.json'
initial={'schema_version':1,'apk':{'package':'studio.scillarium.ottnavigator','version_name':'1.7.6.1','sha256':APK_SHA},'session_id':'rea0-20261211-ott33-1761','captures':[]}
append_manifest_atomic(manifest_path,entry,initial)
print(json.dumps({k:v for k,v in entry.items() if k!='events'},ensure_ascii=False),flush=True)
for i,node in enumerate(tree.iter('node')):
 a=node.attrib
 if a.get('text') or a.get('content-desc') or a.get('checkable')=='true' or a.get('class')=='android.widget.EditText':
  print(json.dumps({'node':i,'text':a.get('text'),'desc':a.get('content-desc'),'id':a.get('resource-id'),'class':a.get('class'),'bounds':a.get('bounds'),'clickable':a.get('clickable'),'checkable':a.get('checkable'),'checked':a.get('checked'),'enabled':a.get('enabled')},ensure_ascii=False),flush=True)
