import sys
from PIL import Image
im = Image.open(sys.argv[1]).convert("RGB")
out = sys.argv[2]
regions = {
    "crop_rail.png":   ((0, 0, 95, 600), 4),
    "crop_tile.png":   ((690, 360, 940, 620), 4),
    "crop_playing.png":((120, 940, 430, 1060), 4),
}
for name,(box,k) in regions.items():
    c = im.crop(box)
    c = c.resize((c.width*k, c.height*k), Image.NEAREST)
    c.save(out + "\\" + name)
    print(name, c.size)
