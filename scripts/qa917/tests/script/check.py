"""Run on a trusted checkout. Test offline Python vs the Java 8 device evaluator."""
import hashlib
import json
import random
import struct
import subprocess
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT))
from visual import visual
from visualcompile import compile_visual


def test_sources(tmp):
    sig = "def visual(intensity,clean,detail,vibrance,micro,grain,edges,motion,chroma,text,mode,advice):"
    body = sig + "\n    {}\n    return x, 0, 0, 0\n"
    path = tmp / 'invalid.py'
    invalid = [body.format(a) for a in (
        'x = intensity.real', 'x = eval("0")', 'x = 1e999', 'x = clean / 0',
        'x = True', 'x = unknown', 'import os', 'x = int(1)', 'x = [1][0]',
        'x = 1 if True else 0', 'while 1: pass', 'x = 4 ** 2', 'x = 4097',
        'x = min(1,2,3)', 'x = 0\n    x = 1', 'clean = 1', 'max = 0',
        'x = 1\n    return x, x, x', 'x = (lambda: 1)()', 'x = __import__("os")',
        'x = "' + "Z" * 16400 + '"',
        'x = ' + ' + '.join(['1']*24),
        '\n    '.join('x%d = 0'%i for i in range(54)),
        '\n    '.join('x%d = '%i + ' + '.join(['1']*14) for i in range(28))
    )]
    invalid.extend(['@decorator\n'+body.format('x = 0'), 'pass\n'+body.format('x = 0'),
                    sig+'\n    return 0,0,0', sig+'\n    return 0,0,0,0,0'])
    for text in invalid:
        path.write_text(text, encoding='utf-8')
        try:
            compile_visual(path)
        except ValueError:
            continue
        raise AssertionError('invalid source accepted')
    print('PASS',len(invalid),'invalid Python policies rejected.',flush=True)


def vectors(out):
    rng = random.Random(921)
    tests = [(0.,)*10,(1.,.50,.60,.15,.20,100.,1.,255.,255.,1.),
             (.62,.28,.40,.07,.08,4.,.10,12.,16.,.025)]
    limits = (1.,.5,.6,.15,.2,100.,1.,255.,255.,1.)
    config = json.loads((ROOT/'visual.json').read_text(encoding='utf-8'))
    profiles = config['profiles']
    if len(profiles) != 12 or len(config['scales']) != 5:
        raise AssertionError("profile count")
    scenes = (
        (0,0,0,0,0),          # flat
        (8,.14,3,46,.04),     # fixed HD reference
        (5,.21,16,65,.04),    # fixed sports reference
        (4,.10,12,16,.025),   # classifier boundaries
        (25,.08,1,18,.012),   # visible grain
        (4,.8,0,4,.66),       # static high-contrast lettering
        (480,.23,125,160,.04) # abrupt high-saturation scene change
    )
    for i, profile in enumerate(profiles):
        if profile['id'] != 'P'+str(i//2)+('.5' if i%2 else '') or len(profile['weights'])!=5:
            raise AssertionError('profile table')
        for curve in profile['weights']:
            for scene in scenes:
                tests.append((profile['intensity'], *curve, *scene))
    tests += [tuple(x*rng.random() for x in limits) for i in range(92)]
    print('Vectors include 12 profiles, 5 scales, 7 scenes, 6 modes and 5 advice states.',flush=True)
    with out.open('wb') as stream:
        stream.write(struct.pack('>I',len(tests)*6*5))
        for row in tests:
            for mode in range(6):
                for advice in range(-1,4):
                    data=struct.pack('>12f',*row,mode,advice)
                    stream.write(data)
                    stream.write(struct.pack('>4f',*visual(*struct.unpack('>12f',data))))


def run():
    with tempfile.TemporaryDirectory() as temp:
        tmp=Path(temp)
        test_sources(tmp)
        blob = compile_visual(ROOT/'visual.py')
        if blob!=compile_visual(ROOT/'visual.py'):
            raise AssertionError('compiler is not deterministic')
        if len(sys.argv)>1 and blob!=Path(sys.argv[1]).read_bytes():
            raise AssertionError('packaged program differs')
        print('Program', len(blob),'bytes, SHA256',hashlib.sha256(blob).hexdigest(),flush=True)
        (tmp/'vision.bin').write_bytes(blob)
        vectors(tmp/'samples.bin')
        subprocess.run(['java','-m','jdk.compiler/com.sun.tools.javac.Main','-source','8','-target','8',
                        '-Xlint:-options','-d',str(tmp),str(ROOT/'src/VisualScript.java'),
                        str(ROOT/'tests/script/VisualCheck.java')],check=True)
        subprocess.run(['java','-cp',str(tmp),'cristal.krystal.VisualCheck',
                        str(tmp/'vision.bin'),str(tmp/'samples.bin')],check=True)


if __name__ == '__main__':
    run()
