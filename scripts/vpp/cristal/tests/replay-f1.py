"""Pass the measured source decisions and observed modes to the offline Java selector."""
from pathlib import Path
import json

path = Path(__file__).resolve().parents[4] / "docs/vpp/cristal-f1-medicion.json"
for sample in json.loads(path.read_bytes())["samples"]:
    print(sample["sampledNs"] // 1_000_000, sample["fps"], sample["mode"], sample["hz"], sep=",")
