# SPDX-License-Identifier: AGPL-3.0-only
"""The Swing icon's background (shipped: angle 35, depth 1.0, pop 1.5): magenta at one end, indigo at the other, purple between —
both sides of the aisle, and the purple middle where they meet.
swing_bg.py <size> <out.png> <angle_deg> [flip|-] [depth 0..1] [magenta pop 0..1]"""
import sys, math
import numpy as np
from PIL import Image
L, out, ang = int(sys.argv[1]), sys.argv[2], float(sys.argv[3])
flip = len(sys.argv) > 4 and sys.argv[4] == "flip"
depth = float(sys.argv[5]) if len(sys.argv) > 5 else 0.0  # 0 = bright; 1 = as deep as the original icon
pop = float(sys.argv[6]) if len(sys.argv) > 6 else 0.0    # how much the magenta end is spared the darkening
MAGENTA = np.array([214, 38, 116.0])   # Editrove's rose, pushed toward magenta
PURPLE = np.array([118, 42, 176.0])
INDIGO = np.array([58, 52, 196.0])     # Editrove's indigo, deepened
if flip: MAGENTA, INDIGO = INDIGO, MAGENTA
yy, xx = np.mgrid[0:L, 0:L] / (L - 1)
a = math.radians(ang)
t = ((xx - 0.5) * math.cos(a) + (yy - 0.5) * math.sin(a)) / (abs(math.cos(a)) * 0.5 + abs(math.sin(a)) * 0.5) * 0.5 + 0.5
t = np.clip(t, 0, 1)
# smooth three-stop blend
c = np.where(t[..., None] < 0.5,
             MAGENTA + (PURPLE - MAGENTA) * (t[..., None] / 0.5) ** 1.0,
             PURPLE + (INDIGO - PURPLE) * ((t[..., None] - 0.5) / 0.5))
# depth: a soft dark vignette so light lettering stands out, and a faint top highlight
r = np.hypot(xx - 0.5, yy - 0.42)
# deeper overall (the colours stay saturated: no black or charcoal corners), then the vignette;
# [pop] keeps the magenta end bright and vivid while the rest goes deep
mag = np.clip(1 - t / 0.6, 0, 1)[..., None] ** 1.1           # 1 at the magenta corner, 0 by the middle
c = c * (1 - 0.42 * depth * (1 - 0.85 * min(pop, 1) * mag))
c = c + min(pop, 1) * mag * (np.array([236, 22, 110.0]) - c) * (0.30 + 0.45 * max(pop - 1, 0))  # toward a vivid magenta
c *= (1 - (0.38 + 0.12 * depth) * np.clip(r / 0.75, 0, 1) ** 1.6 * (1 - 0.5 * max(pop - 1, 0) * mag[..., 0]))[..., None]
c += (np.clip(1 - np.hypot(xx - 0.35, yy - 0.15) / 0.45, 0, 1) ** 2 * 22 * (1 - 0.5 * depth))[..., None]
# a little grain so the gradient never bands
c += np.random.default_rng(7).normal(0, 1.2, c.shape)
Image.fromarray(np.clip(c, 0, 255).astype(np.uint8)).save(out)
