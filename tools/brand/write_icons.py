# SPDX-License-Identifier: AGPL-3.0-only
"""Writes the launcher icons (every density), the in-app icon pictures and ic_brand from the
layers icons.py made: write_icons.py <layers dir> <app/src/main/res>."""
import sys, os
from PIL import Image, ImageDraw
S, R = sys.argv[1], sys.argv[2]
dens = {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}
variants = {"": 63, "_black": 62, "_cream": 61}   # "" = the default (rose-indigo gradient)
for suf, n in variants.items():
    bg = Image.open(f"{S}/icon{n}_bg.png").convert("RGB")
    fg = Image.open(f"{S}/icon{n}_fg.png").convert("RGBA")
    mono = Image.open(f"{S}/icon{n}_mono.png").convert("RGBA")
    full = bg.convert("RGBA"); full.alpha_composite(fg)
    L = bg.size[0]; vis = full.crop((L // 6, L // 6, L - L // 6, L - L // 6))
    for d, k in dens.items():
        o = f"{R}/mipmap-{d}"; os.makedirs(o, exist_ok=True)
        px = int(108 * k)
        bg.resize((px, px), Image.LANCZOS).save(f"{o}/ic_launcher{suf}_background.webp", quality=92)
        fg.resize((px, px), Image.LANCZOS).save(f"{o}/ic_launcher{suf}_foreground.webp", lossless=True)
        mono.resize((px, px), Image.LANCZOS).save(f"{o}/ic_launcher{suf}_monochrome.png")
        lp = int(48 * k); v = vis.resize((lp, lp), Image.LANCZOS)
        m = Image.new("L", (lp, lp), 0); ImageDraw.Draw(m).rounded_rectangle([0, 0, lp - 1, lp - 1], radius=int(lp * 0.22), fill=255)
        sq = Image.new("RGBA", (lp, lp), (0, 0, 0, 0)); sq.paste(v, (0, 0), m); sq.save(f"{o}/ic_launcher{suf}.png")
        m2 = Image.new("L", (lp, lp), 0); ImageDraw.Draw(m2).ellipse([0, 0, lp - 1, lp - 1], fill=255)
        rd = Image.new("RGBA", (lp, lp), (0, 0, 0, 0)); rd.paste(v, (0, 0), m2); rd.save(f"{o}/ic_launcher{suf}_round.png")
    p = vis.resize((256, 256), Image.LANCZOS)
    m = Image.new("L", (256, 256), 0); ImageDraw.Draw(m).rounded_rectangle([0, 0, 255, 255], radius=58, fill=255)
    out = Image.new("RGBA", (256, 256), (0, 0, 0, 0)); out.paste(p, (0, 0), m)
    out.save(f"{R}/drawable-nodpi/app_icon{suf or '_gradient'}.webp", lossless=True)
    if suf == "": vis.resize((256, 256), Image.LANCZOS).convert("RGB").save(f"{R}/drawable-nodpi/ic_brand.png")
print("written")
