# SPDX-License-Identifier: AGPL-3.0-only
"""Thicken a TrueType font's outlines (FreeType's emboldening: every point moves out along
the bisector of its edges' normals), widen advances to match, and rename the family."""
import sys, math
from fontTools.ttLib import TTFont

src, dst, s, suffix = sys.argv[1], sys.argv[2], float(sys.argv[3]), sys.argv[4]
f = TTFont(src)
glyf, hmtx = f['glyf'], f['hmtx']

def unit(x, y):
    l = math.hypot(x, y)
    return (x / l, y / l) if l > 1e-9 else (0.0, 0.0)

for name in f.getGlyphOrder():
    g = glyf[name]
    if g.isComposite() or g.numberOfContours <= 0:
        continue
    coords = g.coordinates
    ends = g.endPtsOfContours
    start = 0
    new = list(coords)
    for end in ends:
        pts = [coords[i] for i in range(start, end + 1)]
        n = len(pts)
        for i in range(n):
            px, py = pts[i]
            # nearest distinct neighbours
            j = (i - 1) % n
            while pts[j] == pts[i] and j != i: j = (j - 1) % n
            k = (i + 1) % n
            while pts[k] == pts[i] and k != i: k = (k + 1) % n
            ix, iy = unit(px - pts[j][0], py - pts[j][1])
            ox, oy = unit(pts[k][0] - px, pts[k][1] - py)
            n1 = (-iy, ix); n2 = (-oy, ox)  # outward for clockwise (TrueType) outer contours
            dot = n1[0] * n2[0] + n1[1] * n2[1]
            if 1 + dot < 0.2:
                dx, dy = n1[0] * s, n1[1] * s
            else:
                f_ = s / (1 + dot)
                dx, dy = (n1[0] + n2[0]) * f_, (n1[1] + n2[1]) * f_
            new[start + i] = (px + dx + s, py + dy)  # +s: keep the left side bearing
        start = end + 1
    g.coordinates = type(coords)(new) if hasattr(type(coords), '__call__') else new
    adv, lsb = hmtx[name]
for name in f.getGlyphOrder():
    adv, lsb = hmtx[name]
    hmtx[name] = (adv + int(round(2 * s)) if adv > 0 else adv, lsb)
    g = glyf[name]
    if g.isComposite():
        for c in g.components:
            pass
# names
nm = f['name']
fam = nm.getDebugName(1) + " " + suffix
for rec in nm.names:
    if rec.nameID in (1, 16):
        rec.string = fam
    elif rec.nameID in (3, 4, 6):
        rec.string = (fam if rec.nameID != 6 else fam.replace(' ', '')) + ("" if rec.nameID == 1 else "")
f.save(dst)
print(dst)
