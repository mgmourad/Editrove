# SPDX-License-Identifier: AGPL-3.0-only
"""Icon lettering helpers: split the ET mark from the EDITROVE word, thicken/brighten, recompose."""
import sys
import numpy as np
from PIL import Image, ImageDraw, ImageFilter
S = sys.argv[1]

def split(fg):
    """The lettering layer split into the ET mark and the EDITROVE word (at the widest empty band between them)."""
    a = np.asarray(fg)[..., 3]
    # solid lettering only (the soft shadow under it would bridge the gap)
    rows = np.where(a.max(axis=1) > 150)[0]
    y0, y1 = rows.min(), rows.max()
    filled = a[y0:y1 + 1].max(axis=1) > 150
    # the longest run of empty rows in the lower half is the gap
    best, cur, start, gap = 0, 0, 0, None
    for i, f in enumerate(filled):
        if not f:
            if cur == 0: start = i
            cur += 1
            if cur > best and i > len(filled) * 0.5: best, gap = cur, (start, i)
        else: cur = 0
    g0, g1 = y0 + gap[0], y0 + gap[1]
    W = fg.size[0]
    arr = np.asarray(fg).copy(); arr[..., 3] = np.where(arr[..., 3] < 60, 0, arr[..., 3])
    clean = Image.fromarray(arr)
    et = clean.crop((0, y0, W, g0)); word = clean.crop((0, g1, W, y1 + 1))
    return et.crop(et.getbbox()), word.crop(word.getbbox())

def pop(img, dark_letters, thick, bright):
    """Thicker (spread the outline) and brighter (toward white, or toward ink on a light tile)."""
    r, g, b, a = img.split()
    if thick:
        a = a.filter(ImageFilter.MaxFilter(thick))
        rgb = Image.merge("RGB", (r, g, b)).filter(ImageFilter.MinFilter(thick) if dark_letters else ImageFilter.MaxFilter(thick))
        r, g, b = rgb.split()
    arr = np.asarray(Image.merge("RGB", (r, g, b))).astype(float)
    if dark_letters: arr = arr * (1 - bright)
    else:
        # lift toward white but keep the shading (a pearl sheen rather than flat white)
        arr = 255 - (255 - arr) * (1 - bright)
    return Image.fromarray(np.dstack([np.clip(arr, 0, 255), np.asarray(a)]).astype(np.uint8), "RGBA")

def compose(n, thick, bright, word_scale, glow, et_w=0.60, word_y=0.80):
    bg = Image.open(f"{S}/brand2/icon{n}_bg.png").convert("RGBA")
    fg = Image.open(f"{S}/brand2/icon{n}_fg.png").convert("RGBA")
    L = bg.size[0]; V = L * 2 // 3; ox = L // 6
    dark = np.asarray(bg.convert("L")).mean() > 128
    et, word = split(fg)
    # the drop shadows that came with the lettering are rebuilt below
    et = pop(et, dark, thick, bright); word = pop(word, dark, max(thick - 2, 0), bright)
    ew = int(V * et_w); et = et.resize((ew, int(et.size[1] * ew / et.size[0])), Image.LANCZOS)
    ww = int(ew * word_scale); word = word.resize((ww, int(word.size[1] * ww / word.size[0])), Image.LANCZOS)
    gap = int(V * 0.035)
    total = et.size[1] + gap + word.size[1]
    top = ox + int(V * word_y) - total + word.size[1] // 2 - word.size[1] // 2
    top = ox + (V - total) // 2 - int(V * 0.01)
    layer = Image.new("RGBA", (L, L), (0, 0, 0, 0))
    layer.paste(et, ((L - et.size[0]) // 2, top), et)
    layer.paste(word, ((L - word.size[0]) // 2, top + et.size[1] + gap), word)
    out = bg.copy()
    a = np.asarray(layer)[..., 3].astype(float)
    if glow and not dark:
        # a soft light behind the letters, in the tile's own colours lifted
        halo = Image.fromarray((a * glow).astype(np.uint8)).filter(ImageFilter.GaussianBlur(L * 0.03))
        light = Image.new("RGBA", (L, L), (255, 235, 255, 0)); light.putalpha(halo)
        out.alpha_composite(light)
    sh = Image.fromarray((a * (0.30 if dark else 0.65)).astype(np.uint8)).filter(ImageFilter.GaussianBlur(L * 0.008))
    shadow = Image.new("RGBA", (L, L), (0, 0, 0, 0)); shadow.putalpha(sh)
    lifted = Image.new("RGBA", (L, L), (0, 0, 0, 0)); lifted.paste(shadow, (0, int(L * 0.007)), shadow)
    out.alpha_composite(lifted); out.alpha_composite(layer)
    return out.crop((ox, ox, ox + V, ox + V)), layer, bg

def squircle(size, n=4.0):
    m = Image.new("L", (size, size), 0); px = m.load(); r = size / 2
    for y in range(size):
        for x in range(size):
            if abs((x - r + 0.5) / r) ** n + abs((y - r + 0.5) / r) ** n <= 1: px[x, y] = 255
    return m
