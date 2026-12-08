"""Builds the communis logos and their Android assets from the owner's sketch.

Run from the repo root (needs Pillow + numpy on the dev machine; not an app dependency):
    python3 -I design/logo/make_logo.py [preview_dir]

How it works (DECISIONS.md, logo):
 1. Find the strokes in sketch.png (anything brighter than the drawing's #111111 black).
 2. Remove the hand-drawn ring: the neutral grey parts of the two shapes that reach furthest out,
    keeping coloured strokes (the green m touches the ring) and the white letters C, i, S.
 3. Redraw every letter stroke smooth and thick. Each stroke keeps its own path (the sketch is
    the skeleton) and its pen hue (brightened to PEN_MAX), and is grown to STROKE_W px with
    round ends, drawn at 4x and downsampled, so edges are clean instead of pixelated.
 4. Round logo (launcher icon): letters inside a clean white oval 7% wider than tall, tilted 130
    degrees like the sketch's ring, on a #111111 disc.
 5. Wide logo (in-app header): the same strokes with "com" and "munis" on one line, inside a
    white pill. Light mode backs it with the logo black; dark mode with a lifted warm grey so it
    separates from the night background without glowing.
"""
import math
import os
import sys
from collections import deque

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, "..", "..", "app", "src", "main", "res")
BLACK = (17, 17, 17)
NIGHT_FILL = (38, 36, 33)       # dark-mode pill: a step above Night (#141312), warm like the theme
WHITE = (244, 242, 236)
SS = 4                          # supersampling factor for every edge
STROKE_W = 17                   # letter stroke width in sketch pixels (the pen was ~4-5)
PEN_MAX = 236                   # brightest channel of every stroke colour
RING_W = 12                     # white ring width in sketch pixels
GAP, MARGIN = 40, 40            # ring clear of letters; disc beyond ring
RATIO, ANGLE = 1.07, 130        # round logo oval
SPLIT_Y = 630                   # strokes above this belong to "com", below to "munis"


def components(mask, reach=2):
    h, w = mask.shape
    lab = np.zeros((h, w), int)
    n = 0
    for y, x in zip(*np.nonzero(mask)):
        if lab[y, x]:
            continue
        n += 1
        lab[y, x] = n
        q = deque([(y, x)])
        while q:
            cy, cx = q.popleft()
            for dy in range(-reach, reach + 1):
                for dx in range(-reach, reach + 1):
                    yy, xx = cy + dy, cx + dx
                    if 0 <= yy < h and 0 <= xx < w and mask[yy, xx] and not lab[yy, xx]:
                        lab[yy, xx] = n
                        q.append((yy, xx))
    return lab, n


def grow(mask, r):
    out = mask.copy()
    for dy in range(-r, r + 1):
        for dx in range(-r, r + 1):
            out |= np.roll(np.roll(mask, dy, 0), dx, 1)
    return out


def remove_ring(src):
    bright = src.max(2)
    sat = bright - src.min(2)
    lab, n = components(bright > 60)
    h, w = bright.shape
    reach = []
    for i in range(1, n + 1):
        ys, xs = np.nonzero(lab == i)
        reach.append((np.hypot(xs - w / 2, ys - h / 2).max() * len(xs) ** 0.25, i))
    ring_ids = [i for _, i in sorted(reach, reverse=True)[:2]]
    shapes = np.isin(lab, ring_ids)
    keep = grow(shapes & (sat >= 22), 3)
    erase = grow(shapes & ~keep, 3) & ~keep
    out = src.copy()
    out[erase] = BLACK
    return out


def strokes(letters):
    """Each stroke as (smooth thick mask at SS scale over the sketch, pen colour, centroid y)."""
    bright = letters.max(2).astype(float)
    sat = bright - letters.min(2)
    on = bright > 45                        # the green m is drawn dim; dots in the grid stay below
    # Split white strokes from coloured ones where they touch (the n and the S's tail).
    cls = (sat >= 0.25 * np.maximum(bright, 1)).astype(int)
    out = []
    h, w = bright.shape
    for c in np.unique(cls[on]):
        lab, n = components(on & (cls == c), reach=3)
        for i in range(1, n + 1):
            m = lab == i
            if m.sum() < 120:
                continue
            px = letters[m].astype(float)
            top = px[px.max(1) >= np.percentile(px.max(1), 92)]
            colour = top.mean(0)
            # same hue as the pen, lifted so the brightest channel reaches PEN_MAX: the sketch's
            # strokes are dim and thin; thick and bright reads at icon size
            colour = tuple(int(v) for v in np.clip(colour * (PEN_MAX / colour.max()), 0, 255))
            big = Image.fromarray((m * 255).astype(np.uint8)).resize((w * SS, h * SS), Image.BICUBIC)
            big = big.filter(ImageFilter.GaussianBlur(SS * 1.2)).point(lambda v: 255 if v > 110 else 0)
            # grow to the target width with round ends: dilate, then soften and re-threshold
            r = int((STROKE_W - 4) / 2 * SS)
            big = big.filter(ImageFilter.MaxFilter(2 * r + 1 if 2 * r + 1 <= 61 else 61))
            big = big.filter(ImageFilter.GaussianBlur(r * 0.6)).point(lambda v: 255 if v > 127 else 0)
            ys, xs = np.nonzero(m)
            out.append((big, colour, ys.mean()))
    return out


def bbox_of(masks):
    boxes = [m.getbbox() for m in masks]
    return (min(b[0] for b in boxes), min(b[1] for b in boxes), max(b[2] for b in boxes), max(b[3] for b in boxes))


def paint(canvas, items, dx, dy):
    for mask, colour, _ in items:
        layer = Image.new("RGBA", mask.size, colour + (255,))
        canvas.paste(layer, (dx, dy), mask)


def ellipse_points(cx, cy, a, b, angle_deg, steps=720):
    t = math.radians(angle_deg)
    pts = []
    for i in range(steps + 1):
        u = 2 * math.pi * i / steps
        ex, ey = a * math.cos(u), b * math.sin(u)
        pts.append((cx + ex * math.cos(t) - ey * math.sin(t), cy + ex * math.sin(t) + ey * math.cos(t)))
    return pts


def round_logo(items):
    x0, y0, x1, y1 = bbox_of([m for m, _, _ in items])
    # enclosing circle of the thick strokes (at SS scale), via the stroke pixels
    allm = np.zeros((items[0][0].size[1], items[0][0].size[0]), bool)
    for m, _, _ in items:
        allm |= np.array(m) > 0
    ys, xs = np.nonzero(allm[::4, ::4])
    pts = np.stack([xs * 4, ys * 4], 1).astype(float)
    cx, cy = (x0 + x1) / 2, (y0 + y1) / 2
    far = lambda x, y: np.hypot(pts[:, 0] - x, pts[:, 1] - y).max()
    for step in (64, 32, 16, 8, 4, 2):
        moved = True
        while moved:
            moved = False
            for ddx, ddy in ((step, 0), (-step, 0), (0, step), (0, -step)):
                if far(cx + ddx, cy + ddy) < far(cx, cy):
                    cx, cy, moved = cx + ddx, cy + ddy, True
                    break
    rmin = far(cx, cy) + GAP * SS
    rmaj = rmin * RATIO
    disc = int(rmaj + RING_W * SS / 2 + MARGIN * SS)
    size = 2 * disc
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    ImageDraw.Draw(img).ellipse((0, 0, size - 1, size - 1), fill=BLACK + (255,))
    paint(img, items, int(disc - cx), int(disc - cy))
    ImageDraw.Draw(img).line(ellipse_points(disc, disc, rmaj, rmin, ANGLE), fill=WHITE + (255,),
                             width=RING_W * SS, joint="curve")
    return img.resize((size // SS, size // SS), Image.LANCZOS)


def wide_logo(items, fill):
    top = [it for it in items if it[2] < SPLIT_Y]
    bottom = [it for it in items if it[2] >= SPLIT_Y]
    tb, bb = bbox_of([m for m, _, _ in top]), bbox_of([m for m, _, _ in bottom])
    gap = 34 * SS
    # "munis" sits after "com", bottoms aligned on the C's baseline
    shift_x = tb[2] + gap - bb[0]
    shift_y = tb[3] - bb[3]
    x0, y0 = tb[0], min(tb[1], bb[1] + shift_y)
    x1, y1 = bb[2] + shift_x, max(tb[3], bb[3] + shift_y)
    pad_x, pad_y = 120 * SS, 52 * SS
    w, h = x1 - x0 + 2 * pad_x, y1 - y0 + 2 * pad_y
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    rw = RING_W * SS
    d.rounded_rectangle((0, 0, w - 1, h - 1), radius=h // 2, fill=fill + (255,))
    inset = int(14 * SS + rw / 2)
    d.rounded_rectangle((inset, inset, w - 1 - inset, h - 1 - inset), radius=h // 2 - inset,
                        outline=WHITE + (255,), width=rw)
    paint(img, top, pad_x - x0, pad_y - y0)
    paint(img, bottom, pad_x - x0 + shift_x, pad_y - y0 + shift_y)
    return img.resize((w // SS, h // SS), Image.LANCZOS)


def main():
    preview = sys.argv[1] if len(sys.argv) > 1 else None
    src = np.array(Image.open(os.path.join(HERE, "sketch.png")).convert("RGB")).astype(int)
    items = strokes(remove_ring(src).astype(np.uint8))
    rnd = round_logo(items)
    wide_day = wide_logo(items, BLACK)
    wide_night = wide_logo(items, NIGHT_FILL)
    rnd.save(os.path.join(HERE, "logo_round.png"))
    wide_day.save(os.path.join(HERE, "logo_wide.png"))
    wide_night.save(os.path.join(HERE, "logo_wide_night.png"))
    if preview:
        return
    # In-app header: drawable-nodpi (light) and drawable-night-nodpi (dark), ~3x the largest
    # on-screen size so it stays sharp on xxxhdpi.
    for folder, img in (("drawable-nodpi", wide_day), ("drawable-night-nodpi", wide_night)):
        os.makedirs(os.path.join(RES, folder), exist_ok=True)
        tw = 960
        img.resize((tw, round(img.size[1] * tw / img.size[0])), Image.LANCZOS).save(
            os.path.join(RES, folder, "communis_logo.webp"), lossless=True)
    # Launcher: background is the disc black; the disc is 72/108 of the layer so the ring stays
    # inside the 66 dp safe zone. Monochrome = stroke brightness as alpha.
    lum = np.array(rnd.convert("RGB")).max(2).astype(float)
    mono = Image.new("RGBA", rnd.size, (255, 255, 255, 0))
    mono.putalpha(Image.fromarray(np.clip((lum - 40) * 255 / 160, 0, 255).astype(np.uint8)))
    for density, px in (("mdpi", 108), ("hdpi", 162), ("xhdpi", 216), ("xxhdpi", 324), ("xxxhdpi", 432)):
        folder = os.path.join(RES, "mipmap-" + density)
        os.makedirs(folder, exist_ok=True)
        inner = round(px * 72 / 108)
        off = (px - inner) // 2
        for name, layer in (("ic_launcher_foreground", rnd), ("ic_launcher_monochrome", mono)):
            canvas = Image.new("RGBA", (px, px), (0, 0, 0, 0))
            small = layer.resize((inner, inner), Image.LANCZOS)
            canvas.paste(small, (off, off), small)
            canvas.save(os.path.join(folder, name + ".webp"), lossless=True)


if __name__ == "__main__":
    main()
