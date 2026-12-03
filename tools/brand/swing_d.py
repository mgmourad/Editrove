# SPDX-License-Identifier: AGPL-3.0-only
"""Swing icon, option D (Dec 2026): bolder, brighter ET with a soft glow and a smaller EDITROVE that
fits inside Samsung's icon shape. swing_d.py <scratch dir with orig/brand2 and brand2>; then write_icons.py."""
import sys
S = sys.argv[1]; sys.argv = [sys.argv[0], S]
import os; sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import numpy as np
from PIL import Image, ImageFilter
import icon_pop as P
P.S = f"{S}/orig"            # always build from the original layers
crop, layer, bg = P.compose(63, 9, 0.55, 0.92, 0.45, et_w=0.70)
L = bg.size[0]
a = np.asarray(layer)[..., 3].astype(float)
fg = Image.new("RGBA", (L, L), (0, 0, 0, 0))
# the same glow and lift shadow compose() paints on the tile, but on the foreground layer
halo = Image.fromarray((a * 0.45).astype(np.uint8)).filter(ImageFilter.GaussianBlur(L * 0.03))
light = Image.new("RGBA", (L, L), (255, 235, 255, 0)); light.putalpha(halo); fg.alpha_composite(light)
sh = Image.fromarray((a * 0.30).astype(np.uint8)).filter(ImageFilter.GaussianBlur(L * 0.008))
shadow = Image.new("RGBA", (L, L), (0, 0, 0, 0)); shadow.putalpha(sh)
lifted = Image.new("RGBA", (L, L), (0, 0, 0, 0)); lifted.paste(shadow, (0, int(L * 0.007)), shadow)
fg.alpha_composite(lifted); fg.alpha_composite(layer)
fg.save(f"{S}/brand2/icon63_fg.png")
mono = Image.new("RGBA", (L, L), (255, 255, 255, 0)); mono.putalpha(Image.fromarray(a.astype(np.uint8)))
mono.save(f"{S}/brand2/icon63_mono.png")
# check: tile + new foreground matches the mockup
t = bg.copy(); t.alpha_composite(fg); ox = L // 6
diff = np.abs(np.asarray(t.crop((ox, ox, ox + L * 2 // 3, ox + L * 2 // 3))).astype(int) - np.asarray(crop).astype(int))[..., :3]
print("max diff", diff.max(), "mean", diff.mean())
