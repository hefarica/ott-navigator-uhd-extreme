#!/usr/bin/env python3
"""Genera assets/metadata/catalogo.json: el catalogo JSON que la APK carga como
fuente de ajustes (objetos y arrays) cuando no hay uno importado. Esquema
cerrado cristal.metadata/2 (ver CristalMetadata.java): sin booleanos/null,
arrays de 5 pesos x 4 componentes, strings ASCII. Determinista."""
import hashlib, json, os, sys

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
LAB4 = os.path.join(ROOT, 'scripts/flujo924/lab/lab-4.json')
VISUAL = os.path.join(ROOT, 'app/src/main/assets/qa917/visual.json')
OUT = os.path.join(ROOT, 'app/src/main/assets/metadata/catalogo.json')

TOMA = '6a9d08dc7e090d8ce8ce2b18730df7e4760a5c18a3aec00500c7797451df4f1f'   # lab-4.json
CONTOURS = '1360431125442e3caa7c04f4ff97e63bb114f68fab4c6ec9d66eaa1a5b079f68'  # contours-4.json
VISUAL_SHA = '6532c50fccdaa915277723264b959b13f48bd8681a761939947bfe270a6202ac'
IDS = ['P0','P0.5','P1','P1.5','P2','P2.5','P3','P3.5','P4','P4.5','P5','P5.5']
MIN_S = [9,12,15,12,15,12,17,12,19,12,11,12]
SRC_MBPS = 13.01     # objetivo de la APK (log en vivo)
RESERVE = 15.0       # reserva medida en el Stick (md Ziggo)
AVAIL = 26.0         # Mbps Wi-Fi medidos en la TV

def main():
    sha = lambda p: hashlib.sha256(open(p,'rb').read()).hexdigest()
    assert sha(LAB4) == TOMA, 'lab-4.json no coincide con el pin'
    doc = {
        'schema': 'cristal.metadata/2',
        'base': {'build': 90524, 'toma': TOMA, 'contours': CONTOURS, 'visual': VISUAL_SHA},
        'viewer': {'program': 'general', 'taste': 'detail', 'mode': 'auto', 'effective_mode': 5,
                   'profile': 'AUTO', 'transport': 'auto', 'reserve': 'continuity'},
        'headers': {
            'h1': {'timeout_ms': 8000, 'retries': 3, 'encoding': 'identity'},
            'h2': {'timeout_ms': 8000, 'retries': 3, 'encoding': 'identity'},
            'h3': {'timeout_ms': 8000, 'retries': 3, 'encoding': 'identity'}},
        'profiles': {},
    }
    for i, pid in enumerate(IDS):
        target = max(12, MIN_S[i])
        # perfil mas alto = mas detalle, menos denoise (valores deterministicos)
        t = i / (len(IDS)-1)
        dn = round(450 - 280 * t)
        de = round(40 + 200 * t)
        inten = round(0.55 + 0.40 * t, 3)
        # rangos cerrados del esquema: denoise 0..0.5, sharpen 0..0.6, vibrance 0..0.15, microcontrast 0..0.2
        dn_w = round(0.50 - 0.35*t, 3); sh = round(0.15 + 0.40*t, 3)
        vb = round(0.05 + 0.10*t, 3); mc = round(0.05 + 0.14*t, 3)
        w = [[dn_w, sh, vb, mc] for _ in range(5)]
        doc['profiles'][pid] = {
            'target_s': target, 'max_s': max(target + 6, 18),
            'startup_ms': 800, 'resume_ms': 1200, 'prefetch_segments': 6,
            'denoiseMilli': dn, 'detailMilli': de, 'intensity': inten,
            'weights': w,
            'network': {'resolution': '1080p', 'fps': 60, 'source_mbps': SRC_MBPS,
                        'reserve_s': RESERVE, 'refill_s': 1, 'margin': 0.7, 'available_mbps': AVAIL},
        }
    txt = json.dumps(doc, separators=(',', ':'), sort_keys=False)
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    open(OUT, 'w').write(txt)
    print('catalogo', len(txt), 'bytes', hashlib.sha256(txt.encode()).hexdigest()[:16])

if __name__ == '__main__':
    main()
