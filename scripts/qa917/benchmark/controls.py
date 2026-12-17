"""Fixed scene descriptors for the historical module comparisons. No LLM in the benchmark."""
from pathlib import Path
import json,sys
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from visual import visual
config=json.loads(Path('visual.json').read_text())
def weights(name,mode,ratio,turf=False,values=None,advice=-1):
    row=next(p for p in config['profiles'] if p['id']==name)
    scale=next(i for i,r in enumerate(config['scales']) if ratio<=r+1e-9)
    scene=values if values is not None else ((5,.21,16,65,.04) if turf else (8,.14,3,46,.04))
    return visual(row['intensity'],*row['weights'][scale],*scene,mode,advice)
