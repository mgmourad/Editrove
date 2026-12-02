# SPDX-License-Identifier: AGPL-3.0-only
import sys
from PIL import Image
import numpy as np
src, out = sys.argv[1], sys.argv[2]
a = np.asarray(Image.open(src).convert("RGB")).astype(float)
m = a.max(axis=2)
# alpha from brightness over the black ground (soft at the edges)
alpha = np.clip((m - 6) / 70.0, 0, 1)
ys, xs = np.where(alpha > 0.05)
pad = 12
y0, y1, x0, x1 = max(ys.min()-pad,0), min(ys.max()+pad,a.shape[0]), max(xs.min()-pad,0), min(xs.max()+pad,a.shape[1])
a, alpha = a[y0:y1, x0:x1], alpha[y0:y1, x0:x1]
# un-mix the black: colour = pixel / alpha (over black)
col = np.clip(a / np.maximum(alpha[..., None], 1e-3), 0, 255)
cream = np.dstack([col, alpha * 255]).astype(np.uint8)
Image.fromarray(cream, "RGBA").save(out + "_cream.png")
# dark ink for light themes: same shape and shading, the tones inverted onto ink
lum = (0.299*col[...,0] + 0.587*col[...,1] + 0.114*col[...,2]) / 255.0
ink = np.array([27, 23, 18], float)          # warm near-black
shade = (1 - lum)                             # cream highlights -> ink, shadow lines -> lighter
inkcol = ink + shade[..., None] * np.array([150, 140, 125])
dark = np.dstack([np.clip(inkcol, 0, 255), alpha * 255]).astype(np.uint8)
Image.fromarray(dark, "RGBA").save(out + "_ink.png")
print(x1-x0, y1-y0)
