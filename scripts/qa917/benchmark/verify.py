"""Re-extract directly from the final signed candidate. Validate the measured programs and inputs."""
from pathlib import Path
import zipfile,re,json,os,sys,ast,hashlib,subprocess,gzip
base=Path(os.environ['AND'])
apk=Path(sys.argv[1]).resolve()
inputs=Path(sys.argv[2]).resolve()
cp=os.environ['CP']
sha=lambda a:hashlib.sha256(a).hexdigest()
def disasm(z,code,i):
    root=Path('disasm')/code;root.mkdir(parents=True,exist_ok=True)
    f=root/f'classes{i}.dex'
    f.write_bytes(z.read(f.name))
    out=root/f's{i}'
    subprocess.run(['java','-Xmx1024m','-cp',cp,'org.jf.baksmali.Main','d','-j','3',str(f),'-o',str(out)],check=True)
    return out
def glsl(c):
    p=next(c.rglob('EasuProgram.smali')).read_text()
    ctor=re.search(r'^\.method [^\n]+ <init>\(.*?^\.end method',p,re.M|re.S)[0]
    return [ast.literal_eval(v).encode() for v in re.findall(r'const-string(?:/jumbo)? [vp]\d+, (".*")$',ctor,re.M) if 'aPosition;' in v or 'gl_FragColor' in v]
def files(folder):
    return {str(p.relative_to(folder)):sha(p.read_bytes()) for p in folder.rglob('*.smali')}
with zipfile.ZipFile(apk) as z, zipfile.ZipFile(base) as source,zipfile.ZipFile(os.environ['A']) as original:
    assert sha(Path(os.environ['A']).read_bytes())=='831b7bba473be7945d22d3e7e04cd1d8f839a0cd17acadec5387f5a8ad635fda'
    assert sha(base.read_bytes())=='426ff3a2978f87aaddb91061035a91084eff1cdb880bcf9c49e5097935296539'
    root=disasm(z,'90521',4)
    before=disasm(source,'90512',4)
    legacy=disasm(original,'90511',4)
    old=files(before);new=files(root);assert set(old)==set(new)
    delta=sorted(Path(k).stem for k in old if old[k]!=new[k])
    print('Delta from 90512',delta)
    assert delta==sorted(['LabActivity','EasuProgram','PlaybackShaderController','ContourLab'])
    for name in ['LiveFrameBudget','LiveReserve','ResilientDataSource']:
        assert next(root.rglob(name+'.smali')).read_bytes()==next(before.rglob(name+'.smali')).read_bytes()
    for name in ['LiveFrameBudget','LiveReserve']:
        assert next(root.rglob(name+'.smali')).read_bytes()==next(legacy.rglob(name+'.smali')).read_bytes()
    g=glsl(root);assert len(g)==2 and g==glsl(before)==glsl(legacy)
    for f,data in zip(['vert','frag'],g):
        assert data==(inputs/('90521.'+f)).read_bytes()==(inputs/('90511.'+f)).read_bytes()
    for f,target in [('base.vert','adapt.vert'),('adapt.frag','adapt.frag'),('policy.lut','policy.lut')]:
        assert z.read('assets/qa917/'+f)==(inputs/target).read_bytes()
    d7=disasm(z,'90521',7)
    assert len(list(d7.rglob('KrystalProbe.smali')))==1
    assert '->run()Ljava/lang/String;' in next(d7.rglob('Lab.smali')).read_text()
    assert z.read('classes6.dex')==source.read('classes6.dex')
    raw=z.read('assets/lab-3.json');assert raw==gzip.decompress(z.read('assets/toma-backup.gz'))
    profiles=json.loads(raw)['profiles'];assert len(profiles)==12
    expected=json.loads((inputs/'90511-perfiles.json').read_text())
    current=json.loads(z.read('assets/contours.json'))
    assert expected['profiles']==current['profiles'] and expected['grainX']==current['grainX']
    records=dict(sha=sha(apk.read_bytes()),reserve={k:r['buffer_policy']['effective']['target_s'] for k,r in profiles.items()},
        resume=list(set(r['buffer_policy']['policy']['resume_ms'] for r in profiles.values())),
        startup=list(set(r['buffer_policy']['policy']['startup_ms'] for r in profiles.values())),
        originalFragment=sha(g[1]),newFragment=sha(z.read('assets/qa917/adapt.frag')),lut=sha(z.read('assets/qa917/policy.lut')),transport=sha(z.read('classes6.dex')),delta=delta)
    Path('integridad.json').write_text(json.dumps({'90521':records},indent=2))
    print('PASS SHA for Normal vs 90511, GLSL vs bench, policy, profiles, byte-identical Voraz, thermal and reserve routines')
decoded=Path('decoded')
subprocess.run(['java','-jar',os.environ['APKTOOL'],'d','-s','-p','framework','-o',str(decoded),str(apk)],check=True)
manifest=(decoded/'AndroidManifest.xml').read_text()
assert 'package="com.hfrc.ottnavigator.cristal921"' in manifest and 'voraz90512' not in manifest
assert 'com.hfrc.ottnavigator.cristal921.androidx-startup' in manifest
assert 'versionCode: 90521' in (decoded/'apktool.yml').read_text() and 'versionName: 921AP' in (decoded/'apktool.yml').read_text()
assert 'Cristal921-AP' in (decoded/'res/values/strings.xml').read_text()
print('PASS identity, code, authorities, label')
