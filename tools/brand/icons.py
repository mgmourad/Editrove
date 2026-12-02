# SPDX-License-Identifier: AGPL-3.0-only
"""Split each icon into a clean background and its lettering (with shading and shadow), then
rebuild it as an Android adaptive icon: the tile fills the visible area, the lettering is
centred (equal space above and below) inside the safe zone."""
import sys
from PIL import Image
import numpy as np

def box(a, r):
    """Box blur (separable, edge-normalised) on a 2D array."""
    def b1(x, axis):
        c = np.cumsum(np.pad(x, [(r + 1, r) if i == axis else (0, 0) for i in range(x.ndim)], mode='edge'), axis=axis)
        n = x.shape[axis]
        sl1 = [slice(None)] * x.ndim; sl0 = [slice(None)] * x.ndim
        sl1[axis] = slice(2 * r + 1, 2 * r + 1 + n); sl0[axis] = slice(0, n)
        return (c[tuple(sl1)] - c[tuple(sl0)]) / (2 * r + 1)
    return b1(b1(a, 0), 1)

def blur(a, r, passes=3):
    for _ in range(passes): a = box(a, r)
    return a

def lum(x): return 0.299 * x[..., 0] + 0.587 * x[..., 1] + 0.114 * x[..., 2]

src, out = sys.argv[1], sys.argv[2]
img = np.asarray(Image.open(src).convert("RGB")).astype(float)
H, W = img.shape[:2]
# 1. the tile: a rounded square; find its edges on the middle row/column (strongest step from outside in)
g = lum(img)
def edge(line):
    d = np.abs(np.diff(blur(line[None, :], 2, 2)[0]))
    k = len(line) // 4
    return int(np.argmax(d[:k])), int(len(d) - k + np.argmax(d[-k:]))
x0, x1, y0, y1 = 199, 1800, 199, 1800  # the tile (same place in every icon; measured)
T = min(x1 - x0, y1 - y0)
cx, cy = (x0 + x1) / 2, (y0 + y1) / 2
x0, x1, y0, y1 = int(cx - T / 2), int(cx + T / 2), int(cy - T / 2), int(cy + T / 2)
R = T * 0.19  # corner radius
yy, xx = np.mgrid[0:H, 0:W]
def inside_tile(inset):
    ax = np.clip(np.maximum(x0 + R - xx, xx - (x1 - R)), 0, None)
    ay = np.clip(np.maximum(y0 + R - yy, yy - (y1 - R)), 0, None)
    return (xx >= x0 + inset) & (xx <= x1 - inset) & (yy >= y0 + inset) & (yy <= y1 - inset) & (np.hypot(ax, ay) <= R - inset)
tile = inside_tile(24)
# 2. smooth background model (cubic in x,y), fitted outside a generous box around the lettering
u = (xx - cx) / T; v = (yy - cy) / T
terms = [np.ones_like(u), u, v, u*u, u*v, v*v, u**3, u*u*v, u*v*v, v**3]
A = np.stack([t.ravel() for t in terms], 1)
rough = (np.abs(u) < 0.36) & (v > -0.30) & (v < 0.43)
fitmask = (tile & ~rough).ravel()
idx = np.where(fitmask)[0][::7]
fit = np.zeros_like(img)
for c in range(3):
    coef, *_ = np.linalg.lstsq(A[idx], img[..., c].ravel()[idx], rcond=None)
    fit[..., c] = (A @ coef).reshape(H, W)
# 3. the lettering: anything clearly off the background, grown to take in its soft shadow
diff = np.abs(lum(img) - lum(fit))
content = (diff > 5) & tile & rough
content = blur(content.astype(float), 22, 2) > 0.01
# 4. background: the original pixels; inside the lettering, the fit plus the surrounding
#    detail (normalised blur of the residual), so local tone carries through
keep = tile & ~content
res = (img - fit) * keep[..., None]
w = blur(keep.astype(float), 40)
fill = np.stack([blur(res[..., c], 40) for c in range(3)], -1) / np.maximum(w, 1e-3)[..., None]
B = np.where(keep[..., None], img, fit + fill * (w[..., None] > 0.05))
# outside the tile (its rounded corners and beyond): the fit, blended in near the edge
edgew = blur(inside_tile(24).astype(float), 30)[..., None]
B = edgew * B + (1 - edgew) * fit
# 5. lettering as colour + alpha over that background
lI, lB = lum(img), lum(B)
bright = lI > lB
lF = np.percentile(lI[content & bright], 99.5) if (content & bright).any() else 255
a_b = np.clip((lI - lB) / np.maximum(lF - lB, 1), 0, 1)
a_d = np.clip((lB - lI) / np.maximum(lB, 1), 0, 1)
alpha = np.where(bright, a_b, a_d)
alpha[np.abs(lI - lB) < 3] = 0
# On a light tile the lettering is the dark ink: lighter-than-paper specks are background, not letters.
if lum(B).mean() >= 128: alpha = np.where(bright, 0, alpha)
alpha *= content
F = np.where(alpha[..., None] > 1e-3, (img - (1 - alpha[..., None]) * B) / np.maximum(alpha[..., None], 1e-3), 0)
F = np.clip(F, 0, 255)
# letters only (for the themed monochrome icon): the solid parts
solid = (alpha > 0.55) & content
# 6. rebuild: layer = 1.5 x tile (the launcher shows the middle 2/3 = the tile)
L = int(T * 1.5)
def crop_layer(arr, fillval):
    outl = np.full((L, L) + arr.shape[2:], fillval, dtype=float)
    sx0, sy0 = int(cx - L / 2), int(cy - L / 2)
    ix0, iy0 = max(sx0, 0), max(sy0, 0); ix1, iy1 = min(sx0 + L, W), min(sy0 + L, H)
    outl[iy0 - sy0:iy1 - sy0, ix0 - sx0:ix1 - sx0] = arr[iy0:iy1, ix0:ix1]
    return outl, sx0, sy0
# background beyond the tile: its own edge colours spread outward (normalised blur, coarse to fine)
Bl, sx0, sy0 = crop_layer(B, 0)
Ml, _, _ = crop_layer(inside_tile(24).astype(float)[..., None], 0)
Ml = Ml[..., 0]
spread = Bl.copy(); have = Ml > 0.5
# grow outward ring by ring until the whole layer is filled
for _ in range(40):
    if have.all(): break
    w = blur(have.astype(float), 30, 2)
    acc = np.stack([blur(spread[..., c] * have, 30, 2) for c in range(3)], -1) / np.maximum(w, 1e-6)[..., None]
    grow = (~have) & (w > 0.02)
    spread = np.where(grow[..., None], acc, spread)
    have = have | grow
spread = np.stack([blur(spread[..., c], 25, 2) for c in range(3)], -1) * (1 - Ml[..., None]) + spread * Ml[..., None]
hw = blur(Ml, 12, 2)[..., None]
bg_layer = hw * Bl + (1 - hw) * spread
# lettering: crop to its box, centre it in the layer, scaled into the safe zone if needed
ys, xs = np.where(alpha > 0.02)
by0, by1, bx0, bx1 = ys.min(), ys.max() + 1, xs.min(), xs.max() + 1
cw, ch = bx1 - bx0, by1 - by0
# size: the lettering's longer side fills 60/108 of the layer (83% of the 72dp the launcher
# shows); its box corners are empty space, so the mark itself stays inside the shapes launchers use.
FILL = float(sys.argv[3]) if len(sys.argv) > 3 else 60 / 108
s = L * FILL / max(cw, ch)
fg = np.zeros((L, L, 4))
crop_rgba = np.dstack([F[by0:by1, bx0:bx1], alpha[by0:by1, bx0:bx1] * 255]).astype(np.uint8)
mono = np.dstack([np.full((ch, cw, 3), 255), (solid[by0:by1, bx0:bx1] * alpha[by0:by1, bx0:bx1] * 255)]).astype(np.uint8)
def place(rgba):
    im = Image.fromarray(rgba)
    nw, nh = max(1, int(cw * s)), max(1, int(ch * s))
    im = im.resize((nw, nh), Image.LANCZOS)
    canvas = Image.new("RGBA", (L, L), (0, 0, 0, 0))
    canvas.paste(im, ((L - nw) // 2, (L - nh) // 2), im)
    return canvas
# pop: letters pushed further from the background (lighter on dark tiles, darker on light), and
# a soft shadow under them so they lift off the tile.
lightL = lum(F[by0:by1, bx0:bx1]); a_c = alpha[by0:by1, bx0:bx1]
on_dark = lum(B).mean() < 128
Fc = F[by0:by1, bx0:bx1].astype(float)
if on_dark: Fc = 255 - (255 - Fc) * 0.72          # brighter, keeps the shading
else: Fc = Fc * 0.80                               # deeper ink
crop_rgba = np.dstack([np.clip(Fc, 0, 255), a_c * 255]).astype(np.uint8)
fg_img = place(crop_rgba); mono_img = place(mono)
from PIL import ImageFilter
sh_alpha = np.asarray(fg_img)[..., 3].astype(float) * (0.55 if on_dark else 0.32)
shadow = Image.fromarray(np.dstack([np.zeros((L, L, 3)), sh_alpha]).astype(np.uint8))
shadow = shadow.filter(ImageFilter.GaussianBlur(L * 0.012))
lifted = Image.new("RGBA", (L, L), (0, 0, 0, 0)); lifted.paste(shadow, (0, int(L * 0.008)), shadow)
lifted.alpha_composite(fg_img); fg_img = lifted
bg_img = Image.fromarray(np.clip(bg_layer, 0, 255).astype(np.uint8))
bg_img.save(out + "_bg.png"); fg_img.save(out + "_fg.png"); mono_img.save(out + "_mono.png")
# a preview of the whole icon (squircle-ish mask on the visible middle)
full = bg_img.convert("RGBA"); full.alpha_composite(fg_img)
vis = full.crop((L // 6, L // 6, L - L // 6, L - L // 6))
vis.save(out + "_full.png")
print(out, "tile", x0, y0, T, "content", bx0, by0, cw, ch, "scale %.3f" % s)
