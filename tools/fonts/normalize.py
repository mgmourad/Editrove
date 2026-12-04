# SPDX-License-Identifier: AGPL-3.0-only
"""Make fonts the same optical size, so a headline at 20sp looks 20sp in any of them.

The usual UI rule (CSS calls it font-size-adjust) is to match the x-height, the height of a
lowercase letter's body, not the em box: one font's 12 can look like another's 20 when their
x-heights differ. Arabic has no x-height, so its body zone is used instead: the median height of
letters with no ascender or upper dots (ب ح د ر س ص ع م ه و ى, isolated forms).

Each font is scaled by rewriting its units-per-em (outlines, metrics and kerning all scale with
it, so line spacing stays in proportion), and renamed with " Editrove" as the OFL asks of
modified fonts. Run it on fonts as published (it scales relative to the reference's current size).

  python3 tools/fonts/normalize.py measure FILE...
  python3 tools/fonts/normalize.py apply TARGET REF FILE... (TARGET: body height / em, e.g. 0.42;
                                                          REF: the family's Regular cut, so every
                                                          weight of it moves by the same factor)
  python3 tools/fonts/normalize.py subset-arabic SRC DST    (keep Arabic, digits and punctuation)
"""
import statistics
import sys

from fontTools.pens.boundsPen import BoundsPen
from fontTools.ttLib import TTFont

ARABIC_BODY = "بحدرسصعمهوى"
# Arabic letters, presentation forms, marks, digits, joiners and the punctuation Arabic text uses.
ARABIC_RANGES = "U+0600-06FF,U+0750-077F,U+0870-089F,U+08A0-08FF,U+FB50-FDFF,U+FE70-FEFF,U+200C-200F,U+0660-0669,U+06F0-06F9,U+00AB,U+00BB,U+2010-2027,U+0020,U+00A0,U+0030-0039,U+0025,U+002E,U+002C,U+003A,U+0021,U+003F,U+0028,U+0029,U+0022,U+0027,U+002D"
CLAMP = (0.75, 1.45)


def height(font, chars):
    cmap = font.getBestCmap()
    gs = font.getGlyphSet()
    hs = []
    for ch in chars:
        g = cmap.get(ord(ch))
        if g is None:
            continue
        pen = BoundsPen(gs)
        gs[g].draw(pen)
        if pen.bounds:
            hs.append(pen.bounds[3])
    return statistics.median(hs) if hs else None


def body(font):
    """(script, body height in font units): the x-height for Latin fonts, the Arabic body zone otherwise."""
    cmap = font.getBestCmap()
    if ord("x") in cmap and ord("ب") not in cmap:
        return "latin", height(font, "xvwz")
    return "arabic", height(font, ARABIC_BODY)


def measure(path):
    f = TTFont(path)
    script, h = body(f)
    upem = f["head"].unitsPerEm
    return script, h, upem, h / upem


def rename(f, suffix=" Editrove"):
    names = f["name"]
    for rec in names.names:
        if rec.nameID in (1, 3, 4, 16, 21):
            s = rec.toUnicode()
            if suffix.strip() not in s:
                rec.string = s + suffix if rec.nameID != 3 else s + suffix.replace(" ", "-")
        elif rec.nameID == 6:
            s = rec.toUnicode()
            if "Editrove" not in s:
                fam, _, style = s.partition("-")
                rec.string = fam + "Editrove" + ("-" + style if style else "")


def apply(target, ref, path):
    """Scales [path] by the factor that brings [ref] (its family's Regular) to [target]."""
    script, h, old_ref, ratio = measure(ref)
    factor = min(max(target / ratio, CLAMP[0]), CLAMP[1])
    f = TTFont(path)
    old = f["head"].unitsPerEm
    new = round(old / factor)
    if abs(new - old) <= 1:
        print(f"{path}: {ratio:.3f} already on target, unchanged")
        return
    f["head"].unitsPerEm = new
    rename(f)
    f.save(path)
    print(f"{path}: {script} x{factor:.2f} (upem {old} -> {new}; {ratio:.3f} -> {ratio * factor:.3f})")


def subset_arabic(src, dst):
    from fontTools import subset
    opts = subset.Options()
    opts.layout_features = ["*"]
    opts.hinting = False
    opts.name_IDs = ["*"]
    opts.name_languages = ["*"]
    opts.notdef_outline = True
    f = TTFont(src)
    s = subset.Subsetter(opts)
    unicodes = []
    for part in ARABIC_RANGES.split(","):
        a, _, b = part.removeprefix("U+").partition("-")
        unicodes.extend(range(int(a, 16), int(b or a, 16) + 1))
    s.populate(unicodes=unicodes)
    s.subset(f)
    rename(f)
    f.save(dst)


if __name__ == "__main__":
    cmd, *args = sys.argv[1:]
    if cmd == "measure":
        for p in args:
            script, h, upem, r = measure(p)
            print(f"{r:.3f}  {script:6}  {h:6.0f}/{upem:<5}  {p}")
    elif cmd == "apply":
        t, ref = float(args[0]), args[1]
        for p in args[2:]:
            apply(t, ref, p)
    elif cmd == "subset-arabic":
        subset_arabic(args[0], args[1])
