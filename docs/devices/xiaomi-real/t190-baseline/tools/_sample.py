import numpy as np, sys
from collections import Counter
from PIL import Image
a = np.asarray(Image.open(sys.argv[1]).convert("RGB")).astype(int)
reg = a[380:610, 700:930]
lum = reg.sum(axis=2)
ys,xs = np.nonzero(lum > 330)   # ~>110 avg per channel
print("bright px in tile region:", len(xs))
c = Counter(tuple(reg[y,x]) for y,x in zip(ys,xs))
for col,n in c.most_common(12):
    print("  #%02X%02X%02X  n=%d" % (col[0],col[1],col[2],n))
print("bbox of bright:", xs.min()+700, ys.min()+380, xs.max()+700, ys.max()+380)
print("--- horizontal scan y=430 x=750..790 ---")
for x in range(750, 790): print(x, "#%02X%02X%02X" % tuple(a[430,x]))
