#!/usr/bin/env python3
"""Makes the moving pictures of the README out of what the robot filmed in the game, and the banner around them.

    tools/play/play.sh studio             films everything (FILMS=plumb,stake only those), into build/studio
    python3 tools/readme.py               writes art/readme/*.gif
    python3 tools/readme.py plumb banner  only those
    python3 tools/readme.py social        art/social.png, the picture of a link to the project

Needs Pillow and numpy. A GIF knows no half transparency, so everything gets a dark edge that sits well on a light page and on a dark one.
"""
import math
import random
import struct
import sys
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

import numpy as np
from PIL import GifImagePlugin, Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parent.parent
STUDIO, OUT = ROOT / 'build/studio', ROOT / 'art/readme'
EDGE = (43, 26, 20)
# How large each is drawn, twice what the README shows it at; the rest of them get ICON.
ICON = 112
SIZE = {'works': 312, 'monolith': 80, 'grimoire': 144, 'tools': 160, 'languages': 104}
LAND = 160  # what a page does, which is wide and low
# Where each begins, from 0 to 1 of its round: the first picture is all that is seen where nothing may move.
FIRST = {'works': .26, 'grimoire': .3, 'apprentice': .3, 'pages': .08, 'teach': .6, 'farm': .6, 'again': .6, 'undo': .55, 'owner': .3, 'matter': .24, 'strength': .55, 'monolith': .4, 'drafts': .12, 'does-': .55, 'does-plain': .2, 'does-wind': .16}


# ---- frames

def film(name, square=True, wide=0):
    """
    One round of something, light premultiplied from 0 to 1, cut to what is ever drawn on, `wide` pixels wide, its end melted into its start; and
    the hundredths of a second for each picture.
    """
    folder = STUDIO / name
    count, lead, delay = map(int, (folder / 'film.txt').read_text().split())
    all_ = [Image.open(folder / f'{i:03d}.png').convert('RGBa') for i in range(count + lead)]
    boxes = [b for b in (im.getchannel('a').point(lambda v: 255 * (v > 100)).getbbox() for im in all_) if b]
    x0, y0, x1, y1 = min(b[0] for b in boxes), min(b[1] for b in boxes), max(b[2] for b in boxes), max(b[3] for b in boxes)
    if square:
        side = max(x1 - x0, y1 - y0)
        x0, y0 = (x0 + x1 - side) // 2, (y0 + y1 - side) // 2
        x1, y1 = x0 + side, y0 + side
    to = (wide, round(wide * (y1 - y0) / (x1 - x0)))
    small = np.stack([np.asarray(im.crop((x0, y0, x1, y1)).resize(to, Image.BOX if x1 - x0 >= 2 * wide else Image.LANCZOS), dtype=np.float32) / 255 for im in all_])
    before, out = small[:lead], small[lead:].copy()
    for i in range(lead):
        k = (i + 1) / (lead + 1)
        out[count - lead + i] = out[count - lead + i] * (1 - k) + before[i] * k
    return out, delay


def solid(a, edge=2):
    """Premultiplied light to pixels that are there or are not, with a dark line around them."""
    out = []
    for f in a:
        rgb = f[..., :3] / np.maximum(f[..., 3:], 1e-3)
        there = f[..., 3] > 0.5
        im = Image.fromarray((there * 255).astype(np.uint8))
        ring = im
        for _ in range(edge): ring = ring.filter(ImageFilter.MaxFilter(3))
        ring = np.asarray(ring) > 0
        px = np.zeros(there.shape + (4,), dtype=np.uint8)
        px[ring] = EDGE + (255,)
        px[there] = np.dstack([np.clip(rgb * 255, 0, 255), np.full(there.shape, 255.0)])[there].astype(np.uint8)
        out.append(px)
    return out


def gif(path, frames, delay, colours=255):
    """
    One palette for all of it, and in each picture only what is not on the canvas already. A canvas can only be painted, or wiped where the last
    picture lay: when something has to vanish, the picture before is stretched over it, with nothing, and wiped.
    """
    see = frames[0].shape[2] == 4
    some = np.concatenate([f[f[..., 3] > 0][:, :3] if see else f[::3, ::3].reshape(-1, 3) for f in frames[::3]])
    some = np.resize(some, (len(some) // 512 + 1, 512, 3))
    table = Image.fromarray(some).quantize(colours, Image.MEDIANCUT, kmeans=2)
    nothing, wide = colours, 1 << max(1, math.ceil(math.log2(colours + 1)))
    rgb = (table.getpalette() + [0] * 768)[:wide * 3]
    now = []
    for f in frames:
        q = np.asarray(Image.fromarray(f[..., :3].copy()).quantize(palette=table, dither=Image.NONE)).copy()
        if see: q[f[..., 3] == 0] = nothing
        now.append(q)
    h, w = now[0].shape
    canvas, last, parts = np.full((h, w), nothing, np.uint8), None, []
    for q in now:
        gone = (canvas != nothing) & (q == nothing)
        if gone.any() and last:
            y0, y1, x0, x1 = around(gone | last['at'])
            last.update(box=(y0, y1, x0, x1), wipe=True)
            canvas[y0:y1, x0:x1] = nothing
        new = q != canvas
        if not new.any() and last and not last['wipe']:
            last['time'] += delay
            continue
        if not new.any(): new[0, 0] = True
        paint = np.where(new, q, nothing).astype(np.uint8)
        at = np.zeros_like(new)
        y0, y1, x0, x1 = around(new)
        at[y0:y1, x0:x1] = True
        last = dict(px=paint, box=(y0, y1, x0, x1), at=at, wipe=False, time=delay)
        parts.append(last)
        canvas = q.copy()
    if see: parts[-1]['wipe'], parts[-1]['box'] = True, (0, h, 0, w)  # and the round begins on a clean one
    path.parent.mkdir(parents=True, exist_ok=True)
    with open(path, 'wb') as out:
        out.write(b'GIF89a' + struct.pack('<HHBBB', w, h, 0xF0 | int(math.log2(wide)) - 1, 0, 0) + bytes(rgb))
        out.write(b'\x21\xff\x0bNETSCAPE2.0\x03\x01\x00\x00\x00')
        for p in parts:
            y0, y1, x0, x1 = p['box']
            im = Image.fromarray(p['px'][y0:y1, x0:x1].copy(), 'P')
            out.write(b'\x21\xf9\x04' + struct.pack('<BHB', (2 if p['wipe'] else 1) << 2 | 1, p['time'], nothing) + b'\0')
            for piece in GifImagePlugin.getdata(im, (x0, y0)): out.write(piece)
        out.write(b';')
    return path.stat().st_size


def around(mask):
    ys, xs = np.where(mask.any(1))[0], np.where(mask.any(0))[0]
    return int(ys[0]), int(ys[-1]) + 1, int(xs[0]), int(xs[-1]) + 1


def icon(name):
    wide = name.startswith('does-')
    a, delay = film(name, not wide and name not in ('works', 'monolith'), (LAND if wide else SIZE.get(name, ICON)) - 6)
    a = np.roll(a, -int(FIRST.get(name, FIRST['does-'] if wide else 0) * len(a)), 0)
    a = np.pad(a, ((0, 0), (3, 3), (3, 3), (0, 0)))
    return name, gif(OUT / f'{name}.gif', solid(a), delay, 63 if wide else 79 if name in SIZE else 127)


# ---- the banner

PX = 4  # one pixel of its landscape
W, H = 320, 100
SKY = [(24, 18, 42), (38, 28, 58), (58, 38, 74), (92, 54, 82), (142, 78, 78), (196, 116, 74), (232, 160, 92)]
GOLD, PALE, BLUE = (255, 206, 92), (255, 243, 196), (111, 195, 255)
HILLS = [((96, 84, 104), (70, 58, 84), 58), ((74, 118, 62), (96, 70, 48), 70), ((52, 92, 56), (74, 54, 42), 86)]
LETTERS = {'R': ('####.', '#...#', '#...#', '####.', '#.#..', '#..#.', '#...#'), 'U': ('#...#', '#...#', '#...#', '#...#', '#...#', '#...#', '.###.'),
           'N': ('#...#', '##..#', '##..#', '#.#.#', '#..##', '#..##', '#...#'), 'O': ('.###.', '#...#', '#...#', '#...#', '#...#', '#...#', '.###.')}
RUNES = [('..#..', '.###.', '#.#.#', '..#..', '#.#.#', '.###.', '..#..'), ('#...#', '.#.#.', '..#..', '#####', '..#..', '.#.#.', '#...#'),
         ('#.#.#', '#.#.#', '.###.', '..#..', '.###.', '#.#.#', '#.#.#'), ('..#..', '.#.#.', '#...#', '#.#.#', '#...#', '.#.#.', '..#..')]


def ease(t):
    t = min(1, max(0, t))
    return t * t * (3 - 2 * t)


def wave(turns): return math.sin(turns * math.tau)


def shape(x, k):
    """The land in front, in blocks of four pixels: k 0 is as it was found, 1 as somebody wanted it."""
    rough = 4.2 * math.sin(x * 0.9 + 1) + 3 * math.sin(x * 2.3) + 1.5 * math.sin(x * 4.1)
    wanted = 9 * math.exp(-((x - 60) / 7.5) ** 2) - 3 * math.exp(-((x - 44) / 4) ** 2) - 1
    return rough * (1 - k) + wanted * k


def landscape(u, more=0):
    """The sky of the logo, `more` pixels taller, and three rows of hills; the last is redrawn in light and then made, and goes back at the end."""
    high_ = H + more
    px = np.zeros((high_, W, 3), dtype=np.uint8)
    y, x = np.mgrid[0:high_, 0:W]
    t = np.clip(y / (74 + more) * (len(SKY) - 1) + np.where((x + y) % 2, .25, -.25), 0, len(SKY) - 1)
    px[:] = np.array(SKY, dtype=np.uint8)[np.rint(t).astype(int)]
    r = random.Random(3)
    for _ in range(46):
        sx, sy, at = r.randrange(W), r.randrange(38 + more), r.random()
        lit = 0.5 + 0.5 * wave(u + at)
        if lit > 0.3: px[sy, sx] = PALE if lit > 0.8 else (150, 122, 150)
    for k, (top, body, base) in enumerate(HILLS[:2]):
        for cx in range(W):
            high = base + more - round([5 * math.sin(cx / 21 + 1.2) + 3 * math.sin(cx / 9.1), 6 * math.sin(cx / 27 + 3.6) + 2.4 * math.sin(cx / 8.3 + 1)][k])
            px[high:, cx] = body
            px[high:high + 2, cx] = top
            for yy in range(high + 3, high_):
                if (cx * 7 + yy * 13) % 11 == 0: px[yy, cx] = [max(0, v - 10) for v in body]
            run = (cx / W - u * (1 if k else -1)) % 1  # light runs along the contour lines
            px[high, cx] = PALE if run < 0.05 else GOLD if k or run < 0.12 else (188, 150, 110)
    top, body, base = HILLS[2]
    wide = W // 4
    done = lambda c: ease((u * 1.0 - 0.30 - 0.0032 * c) / 0.10) - ease((u - 0.80 - 0.0010 * c) / 0.09)
    plan = lambda c: 0.06 + 0.0022 * c < u < 0.40 + 0.0032 * c
    last = None
    for c in range(wide):
        now = base + more - round(shape(c, done(c)))
        want = base + more - round(shape(c, 1))
        x0 = c * 4
        px[now:, x0:x0 + 4] = body
        px[now:now + 3, x0:x0 + 4] = top
        px[now, x0:x0 + 4] = [min(255, v + 26) for v in top]
        px[now + 3, x0 + 1:x0 + 3] = top
        for yy in range(now + 4, high_):
            for xx in range(x0, x0 + 4):
                if (xx * 5 + yy * 11) % 13 == 0: px[yy, xx] = [max(0, v - 12) for v in body]
        if plan(c) and want != now:  # red leaves, blue comes in
            lo, hi = min(want, now), max(want, now)
            colour = np.array(BLUE if want < now else (255, 96, 78))
            block = px[lo:hi, x0:x0 + 4].astype(float)
            px[lo:hi, x0:x0 + 4] = block * .55 + colour * .45
            px[want, x0:x0 + 4] = colour
        if last is not None and 0.42 + 0.003 * c < u < 0.62 + 0.003 * c: px[now, x0:x0 + 4] = PALE if u < 0.47 + 0.003 * c else GOLD
        last = now
    return px


def title(draw, u, left, top, dot):
    """The name: each letter comes out of a rune, as everything written in the book does."""
    for i, ch in enumerate('RUNO'):
        x0 = left + i * 6.6 * dot
        turn = ease((u - 0.04 - 0.05 * i) / 0.10) - ease((u - 0.90 - 0.02 * i) / 0.05)
        lift = -2 * math.sin(math.pi * min(1, max(0, turn))) * dot * 0.4 + 2 * wave(u * 2 + i * 0.12)
        cells = []
        for y in range(7):
            for x in range(5):
                a, b = RUNES[i][y][x] == '#', LETTERS[ch][y][x] == '#'
                grow = (1 - turn if a and not b else turn if b and not a else 1 if a else 0)
                if grow > 0.05: cells.append((x, y, grow))
        glow = 1 - turn
        for layer in range(3):
            for x, y, grow in cells:
                half = dot / 2 * grow
                cx, cy = x0 + (x + .5) * dot, top + (y + .5) * dot + lift
                if layer == 0: draw.rectangle((cx - half - 6, cy - half - 6, cx + half + 5, cy + half + 11), fill=(34, 16, 22))
                elif layer == 1: draw.rectangle((cx - half, cy - half, cx + half - 1, cy + half + 5), fill=(181, 102, 26))
                else:
                    shine = abs(((x + y * 0.6) / 9 + i) / 4.6 - (u * 2.4 - 0.55)) < 0.05
                    base = PALE if shine or y == 0 or glow > 0.5 else (255, 208, 92) if y < 4 else (240, 165, 42)
                    draw.rectangle((cx - half, cy - half, cx + half - 1, cy + half - 1), fill=base)


def paste(under, a, x, y):
    """Lays a premultiplied picture over the banner, with a dark edge and a glow behind it."""
    h, w = a.shape[:2]
    y0, x0 = max(0, y), max(0, x)
    y1, x1 = min(under.shape[0], y + h), min(under.shape[1], x + w)
    cut = a[y0 - y:y1 - y, x0 - x:x1 - x]
    under[y0:y1, x0:x1] = under[y0:y1, x0:x1] * (1 - cut[..., 3:]) + cut[..., :3] * 255


def edged(a, n):
    mask = Image.fromarray((np.clip(a[..., 3], 0, 1) * 255).astype(np.uint8)).filter(ImageFilter.MaxFilter(2 * n + 1))
    m = np.asarray(mask, dtype=np.float32)[..., None] / 255
    rim = np.dstack([np.array([34, 16, 22], dtype=np.float32) / 255 * m, m])
    return a + rim * (1 - a[..., 3:])


def aura(shape_, cx, cy, wide, high, k):
    """A glow in steps, as large as the pixels of the landscape."""
    y, x = np.mgrid[0:shape_[0] // PX, 0:W]
    r = np.hypot((x + .5 - cx / PX) / (wide / PX), (y + .5 - cy / PX) / (high / PX))
    v = np.clip(1 - r, 0, 1) * k
    v = np.floor(v * 7 + np.where((x + y) % 2, .3, -.0)) / 7
    return np.clip(v, 0, 1).repeat(PX, 0).repeat(PX, 1)[..., None]


def banner():
    frames, delay, high = 84, 7, H * PX
    book, bud = film('tools', False, 400)[0], film('sprout', False, 74)[0]
    out = []
    r = random.Random(11)
    motes = [(r.random(), r.random(), r.choice((PALE, GOLD, GOLD)), r.randint(1, 2)) for _ in range(34)]
    for f in range(frames):
        u = (f / frames + .7) % 1  # it begins with the name written and the land done
        g = int(u * frames)
        px = landscape(u).repeat(PX, 0).repeat(PX, 1).astype(np.float32)
        bx, by = 262, 196
        lit = aura(px.shape, bx, by, 330, 250, .5 + .06 * wave(u * 2))
        px = px * (1 - lit) + np.array(GOLD, dtype=np.float32) * lit
        for i, (mx, at, colour, big) in enumerate(motes):  # light that rises from the pages
            c = (u * 1.0 + at) % 1 if i % 2 else (u * 2 + at) % 1
            x = int((bx + (mx - .5) * 360 * (0.6 + 0.5 * c) + 14 * wave(c + mx)) // PX * PX)
            y = int((by + 60 - c * 250) // PX * PX)
            if 0 <= y < high - 8 and 0 <= x < W * PX - 8 and c < .92: px[y:y + big * PX, x:x + big * PX] = colour
        im = Image.fromarray(px.astype(np.uint8))
        title(ImageDraw.Draw(im), u, 520, 76, 21)
        px = np.asarray(im, dtype=np.float32).copy()
        b = edged(np.pad(book[g * len(book) // frames], ((4, 4), (4, 4), (0, 0))), 3)
        paste(px, b, bx - b.shape[1] // 2, by - b.shape[0] // 2 + 4)
        t = edged(np.pad(bud[g * len(bud) // frames], ((3, 3), (3, 3), (0, 0))), 3)  # the branch opens while the hill under it goes up
        paste(px, t, 1130, round(70 + 6 * wave(u)))
        out.append(px.clip(0, 255).astype(np.uint8))
    return 'banner', gif(OUT / 'banner.gif', out, delay, 127)


def social():
    """What is seen where somebody pastes the address of the project: 1280 x 640, still, with a draft over the land. GitHub takes it by hand, in Settings."""
    u, more = .37, 60
    px = landscape(u, more).repeat(PX, 0).repeat(PX, 1).astype(np.float32)
    book = film('tools', False, 560)[0]
    bx, by = 330, 330
    lit = aura(px.shape, bx, by, 440, 340, .56)
    px = px * (1 - lit) + np.array(GOLD, dtype=np.float32) * lit
    r = random.Random(11)
    for _ in range(34):
        x, y, colour, big = bx + (r.random() - .5) * 560, by + 60 - r.random() * 330, r.choice((PALE, GOLD, GOLD)), r.randint(1, 2) * PX
        x, y = int(x // PX * PX), int(y // PX * PX)
        px[max(0, y):y + big, x:x + big] = colour
    im = Image.fromarray(px.astype(np.uint8))
    title(ImageDraw.Draw(im), .7, 640, 190, 22)
    px = np.asarray(im, dtype=np.float32).copy()
    b = edged(np.pad(book[len(book) * 7 // 10], ((4, 4), (4, 4), (0, 0))), 3)
    paste(px, b, bx - b.shape[1] // 2, by - b.shape[0] // 2)
    path = ROOT / 'art/social.png'
    Image.fromarray(px.clip(0, 255).astype(np.uint8)).save(path, optimize=True)
    return 'social', path.stat().st_size


def make(name): return {'banner': banner, 'social': social}[name]() if name in ('banner', 'social') else icon(name)


if __name__ == '__main__':
    names = sys.argv[1:] or sorted(p.parent.name for p in STUDIO.glob('*/film.txt')) + ['banner', 'social']
    with ProcessPoolExecutor(3) as pool:
        total = 0
        for name, size in pool.map(make, names):
            total += size
            print(f'{name:16} {size / 1024:7.0f} KB')
    print(f'{"":16} {total / 1024:7.0f} KB')
