"""Extract only bounded scalar visual controls. Never run code from the source tree."""
import sys,re,json,hashlib,subprocess,math
from pathlib import Path
REV='70e3d74a690769658ee11bdf65b80b3bd305c3a2'
def extract(root):
    files={}
    def source(key,path):
        p=root/path
        data=p.read_bytes()
        assert (p.resolve().is_relative_to(root.resolve()) and len(data)<8000000)
        files[key]=hashlib.sha256(data).hexdigest()
        return data.decode('utf-8-sig')
    def doc(k,p):return json.loads(source(k,p))
    assert subprocess.check_output(['git','-C',str(root),'rev-parse','HEAD'],text=True).strip()==REV
    v='IPTV_v5.4_MAX_AGGRESSION/'
    agent=v+'android/ape-crystal-agent/app/src/main/'
    java=agent+'java/com/ape/crystalagent/'
    j=source('prisma','vps/ape-jit/server.js').split('const PRISMA_UPSCALE_RECIPE = [',1)[1].split('];',1)[0]
    ratios=[list(map(float,re.findall(r'(?:maxRatio|sharpen|denoise|microcontrast):\s*([0-9.]+)',r))) for r in j.splitlines() if 'maxRatio:' in r]
    assert [r[0] for r in ratios]==[1,1.4,2.1,3.2,99] and all(len(r)==4 for r in ratios)
    palette=doc('visual',v+'vps/ape-uhdx/visual_profiles.json')
    intensities={k.split('_')[0]:a['china_box_inheritance']['intensity'] for k,a in palette.items() if re.match('^P[0-5]_',k) and 'china_box_inheritance' in a}
    assert len(intensities)==6
    recipe=doc('recetas','tools/ape-image-recipes/recipes.json')['profiles']
    profiles=doc('perfiles','contracts/ape_profiles_12.json')['profiles']
    canary=doc('canary','contracts/canary_jit_contract_v1.json')['chain']
    assert hashlib.sha256(canary['canonical_filtergraph'].encode()).hexdigest()==canary['canonical_filtergraph_sha256']
    cap=source('controles',java+'MetaMapper.kt')
    defaults=source('ajustes',java+'PlayerHub.kt')
    for key in ['crystal_uhd_fragment','rea_adaptive','ape_enhance_fragment']:
        source(key,agent+'assets/shaders/'+key+'.glsl')
    keys=['denoise','sharpen','vibrance','microcontrast']
    limits=[int(re.search('"'+k+r'_percent" to 0\.\.(\d+)',cap)[1])/100 for k in keys]
    bases=[int(re.findall('"'+k+r'_percent", (\d+)',defaults)[-1])/100 for k in keys]
    assert limits==[.50,.60,.15,.20] and bases==[.16,.40,.07,.08]
    out=[]
    for p in profiles:
        name=p['id'];base=p.get('base_profile') or name
        assert name in (base,base+'.5') and re.fullmatch('P[0-5]',base)
        chain={x['id']:x['ffmpeg'] for x in recipe[base]['stages']}
        d=next(c for c in chain.values() if c.startswith('hqdn3d='))
        g=next(c for c in chain.values() if c.startswith('gradfun='))
        a=next(c for c in chain.values() if c.startswith('unsharp='))
        sp=float(d.split('=')[1].split(':')[0])
        rad=int(re.search(r'radius=(\d+)',g)[1]); band=float(re.search(r'strength=([\d.]+)',g)[1])
        sharp=float(re.search(r'la=([\d.]+)',a)[1])
        strength=intensities[base]
        assert .1<=strength<=1 and 0<sp<=2 and .1<=sharp<=.8 and band<=2 and 8<=rad<=14
        rows=[]
        # Same visual family on half-steps. The original GrainX coefficients remain per-profile.
        for ratio,edge,clean,micro in ratios:
            values=[.45*clean+.4*bases[0]+.035*sp+.04*strength,
                    .37*edge+.33*sharp+.30*bases[1],
                    bases[2]*(.75+.5*strength),
                    .55*micro+.35*bases[3]+.01*band]
            rows.append([round(min(a,b),5) for a,b in zip(values,limits)])
        out.append(dict(id=name,base=base,intensity=strength,spatial=sp,unsharp=sharp,
            gradRadius=rad,gradStrength=band,weights=rows))
    assert [r['id'] for r in out]==[f'P{i//2}'+('.5' if i%2 else '') for i in range(12)]
    return dict(schema=1,revision=REV,sources=files,keys=keys,limits=limits,
                scales=[r[0] for r in ratios],profiles=out)
if __name__=='__main__':
    d=extract(Path(sys.argv[1]))
    Path(sys.argv[2]).write_text(json.dumps(d,indent=2,ensure_ascii=True)+'\n')
    print('12 profiles x 5 ratios, visual sources:',len(d['sources']))
