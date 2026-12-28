#!/usr/bin/env python3
"""Draws every texture of the mod. Items come from art/*.png, the rest is made here. Needs Pillow and numpy."""
import math, os, random
import numpy as np
from PIL import Image, ImageDraw, ImageFilter
ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
OUT = os.path.join(ROOT, 'src', 'main', 'resources', 'assets', 'telurica', 'textures')
ART = os.path.join(ROOT, 'art')
C = {k: tuple(int(v[i:i + 2], 16) for i in (0, 2, 4)) + (255,) for k, v in dict(
    k='2b1a14', m='f0a52a', M='ffd05c', W='fff3c4', o='b5661a', O='7a3f12', c='c9683f', C='f09a6b', d='7d3a22', b='7a5232', B='a87a4a', n='4a2f1c',
    s='8b8b93', S='b9b9c2', t='54545e', T='3d3d46', p='efe0bd', P='cdb688', r='8f2f2a', R='c04a3c', q='5c1c1c', A='b893dc', a='8461ad', e='553a78', v='4fb3a0', V='8fe0cd', u='2f7a6d').items()}
PAGES = ['plumb', 'stake', 'plain', 'wind', 'slope', 'sprout', 'well', 'moss', 'plate', 'link', 'river', 'mountain']


def save(im, path):
    p = os.path.join(OUT, path + '.png')
    os.makedirs(os.path.dirname(p), exist_ok=True)
    im.save(p, optimize=True)


def art(n): return Image.open(os.path.join(ART, n + '.png')).convert('RGBA')


# ---- items, from the hand drawn icons
NAMES = {'telurite_shard': 'lasca', 'heart_of_the_mountain': 'coracao', 'plumb': 'prumo', 'stake': 'estaca', 'memory_plate': 'placa', 'link': 'elo', 'grimoire': 'grimorio', 'grimoire_diamond': 'grimorio_diamante',
         'grimoire_netherite': 'grimorio_netherite', 'rune_plain': 'runa_planicie', 'rune_wind': 'runa_vento', 'rune_slope': 'runa_ladeira', 'rune_sprout': 'runa_broto', 'rune_well': 'runa_poco', 'rune_moss': 'runa_musgo',
         'rune_river': 'runa_rio', 'rune_mountain': 'runa_montanha'}
for k, v in NAMES.items(): save(art(v), 'item/' + k)


# ---- tools made of light
def outline(im, dark):
    a = np.array(im)
    solid = a[..., 3] > 0
    ring = np.zeros_like(solid)
    pad = np.pad(solid, 1)
    for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)): ring |= np.roll(np.roll(pad, dx, 1), dy, 0)[1:-1, 1:-1]
    a[ring & ~solid] = dark
    return Image.fromarray(a)


def light(name, draw):
    im = Image.new('RGBA', (16, 16))
    d = ImageDraw.Draw(im)
    draw(d)
    save(outline(im, C['o']), 'item/light/' + name)


def handle(d, a=(2, 13), b=(9, 6)):
    d.line([a, b], fill=C['m'])
    d.point([(a[0] + 2, a[1] - 2), (a[0] + 5, a[1] - 5)], fill=C['M'])


def poly(d, pts, f='M', w='W'):
    d.polygon(pts, fill=C[f])
    d.line(pts[:2], fill=C[w])


light('ruler', lambda d: (d.polygon([(2, 11), (11, 2), (13, 4), (4, 13)], fill=C['M']), d.line([(2, 11), (11, 2)], fill=C['W']), d.point([(5, 10), (7, 8), (9, 6), (11, 4)], fill=C['o'])))
light('rake', lambda d: (handle(d), d.line([(6, 3), (12, 9)], fill=C['M']), d.point([(8, 2), (10, 4), (12, 6), (14, 8), (7, 3), (9, 5), (11, 7), (13, 9)], fill=C['W'])))
light('wedge', lambda d: (poly(d, [(3, 12), (13, 2), (13, 12)]), d.polygon([(8, 10), (11, 7), (11, 10)], fill=C['m'])))
light('sprout', lambda d: (handle(d, (2, 13), (8, 7)), d.ellipse([7, 2, 11, 6], fill=C['M']), d.ellipse([9, 6, 13, 10], fill=C['W']), d.point([(9, 6), (8, 7)], fill=C['M'])))
light('pick', lambda d: (handle(d), d.line([(5, 3), (8, 3), (12, 7), (12, 10)], fill=C['M']), d.line([(6, 2), (9, 3), (13, 7)], fill=C['W'])))
light('brush', lambda d: (handle(d, (2, 13), (8, 7)), d.polygon([(8, 5), (10, 7), (13, 4), (12, 2)], fill=C['W']), d.line([(8, 5), (10, 7)], fill=C['m'])))
light('lantern', lambda d: (d.rectangle([5, 5, 10, 12], fill=C['m']), d.rectangle([6, 6, 9, 11], fill=C['W']), d.line([(6, 3), (9, 3)], fill=C['M']), d.point([(5, 4), (10, 4)], fill=C['M']), d.line([(4, 13), (11, 13)], fill=C['M'])))
light('plumb', lambda d: (d.line([(8, 1), (8, 7)], fill=C['W']), d.polygon([(5, 8), (11, 8), (8, 14)], fill=C['M']), d.line([(6, 8), (8, 13)], fill=C['W'])))
light('frame', lambda d: (d.rectangle([3, 3, 12, 12], outline=C['M']), d.line([(3, 3), (12, 3)], fill=C['W']), d.polygon([(5, 8), (7, 5), (8, 5), (10, 8)], fill=C['W']), d.rectangle([6, 8, 9, 10], fill=C['m'])))
light('chain', lambda d: (d.ellipse([2, 8, 8, 14], outline=C['M']), d.ellipse([7, 2, 13, 8], outline=C['W']), d.line([(6, 9), (9, 6)], fill=C['m'])))
light('oar', lambda d: (handle(d), d.polygon([(8, 5), (10, 7), (14, 4), (14, 2), (11, 2)], fill=C['M']), d.line([(9, 5), (13, 2)], fill=C['W'])))
light('horn', lambda d: (d.line([(3, 12), (6, 12), (9, 9)], fill=C['m'], width=2), d.polygon([(8, 9), (10, 11), (14, 5), (11, 2)], fill=C['M']), d.line([(11, 2), (14, 5)], fill=C['W'])))

# ---- blocks
random.seed(7)


def noise(w, h, cells, seed):
    r = np.random.RandomState(seed)
    g = r.rand(cells, cells)
    y, x = np.mgrid[0:h, 0:w]
    fx, fy = x / w * cells, y / h * cells
    x0, y0 = fx.astype(int) % cells, fy.astype(int) % cells
    tx, ty = fx - fx.astype(int), fy - fy.astype(int)
    x1, y1 = (x0 + 1) % cells, (y0 + 1) % cells
    return (g[y0, x0] * (1 - tx) + g[y0, x1] * tx) * (1 - ty) + (g[y1, x0] * (1 - tx) + g[y1, x1] * tx) * ty


def ramp(v, keys):
    """Values 0..1 to a pixel art ramp of palette colours."""
    idx = np.clip((v * len(keys)).astype(int), 0, len(keys) - 1)
    return Image.fromarray(np.array([C[k] for k in keys], dtype=np.uint8)[idx])


def telurite():
    v = noise(16, 16, 4, 3) * .6 + noise(16, 16, 8, 4) * .4
    im = ramp((v - v.min()) / (np.ptp(v) + 1e-6), ['o', 'm', 'm', 'M', 'M', 'W'])
    d = ImageDraw.Draw(im)
    for a, b in (((0, 5), (6, 0)), ((3, 15), (15, 4)), ((8, 8), (12, 15)), ((0, 11), (4, 13))): d.line([a, b], fill=C['o'])
    for p in ((5, 5), (11, 3), (13, 12), (4, 9)): d.point(p, fill=C['W'])
    return im


save(telurite(), 'block/telurite_block')


def nest():
    v = noise(16, 16, 4, 11) * .55 + noise(16, 16, 8, 12) * .45
    im = ramp((v - v.min()) / (np.ptp(v) + 1e-6), ['e', 'e', 'a', 'a', 'A'])
    d = ImageDraw.Draw(im)
    for cx, cy, r in ((8, 8, 4),):
        for k in range(8):
            g = k * math.pi / 4
            d.line([(cx, cy), (cx + math.cos(g) * r, cy + math.sin(g) * r)], fill=C['o'])
        d.ellipse([cx - 2, cy - 2, cx + 1, cy + 1], fill=C['m'])
        d.rectangle([cx - 1, cy - 1, cx, cy], fill=C['W'])
    for p in ((2, 3), (13, 2), (3, 13), (13, 12)): d.point(p, fill=C['M'])
    return im


save(nest(), 'block/telurite_nest')


def crystal(spikes):
    im = Image.new('RGBA', (16, 16))
    d = ImageDraw.Draw(im)
    for x, h, w in spikes:
        top = 15 - h
        for y in range(top, 16):
            half = min(w, (y - top) // 2 + (1 if w > 1 else 0)) if w else 0
            for k in range(-half, half + 1):
                if 0 <= x + k < 16: im.putpixel((x + k, y), C['W'] if k == -half and y < 13 else C['m'] if k == half and half else C['M'])
        im.putpixel((x, top), C['W'])
    return outline(im, C['o'])


save(crystal([(4, 2, 0), (8, 3, 0), (11, 2, 0)]), 'block/small_telurite_bud')
save(crystal([(4, 4, 1), (8, 5, 1), (12, 3, 0)]), 'block/medium_telurite_bud')
save(crystal([(3, 5, 1), (7, 8, 1), (12, 6, 1)]), 'block/large_telurite_bud')
save(crystal([(2, 6, 1), (5, 10, 1), (9, 14, 2), (13, 8, 1)]), 'block/telurite_cluster')


def stone(seed, lines=True):
    v = noise(16, 16, 4, seed) * .5 + noise(16, 16, 16, seed + 1) * .5
    im = ramp((v - v.min()) / (np.ptp(v) + 1e-6), ['T', 't', 't', 'T', 't'])
    if lines:
        d = ImageDraw.Draw(im)
        d.line([(0, 0), (15, 0)], fill=C['s'])
        d.line([(0, 15), (15, 15)], fill=C['T'])
    return im


save(stone(21), 'block/monolith_stone')
rune = stone(23, False)
d = ImageDraw.Draw(rune)
for y0, glyph in ((1, '.WW.,W..W,.WW.'), (6, 'W..W,.WW.,W..W'), (11, 'WWWW,.W..,..W.')):
    for y, row in enumerate(glyph.split(',')):
        for x, ch in enumerate(row):
            if ch == 'W': rune.putpixel((6 + x, y0 + y), C['M'])
d.line([(4, 0), (4, 15)], fill=C['T']); d.line([(11, 0), (11, 15)], fill=C['T']); d.line([(3, 0), (3, 15)], fill=C['s'])
save(rune, 'block/monolith_rune')
top = stone(25)
d = ImageDraw.Draw(top)
d.ellipse([3, 3, 12, 12], outline=C['m']); d.ellipse([6, 6, 9, 9], fill=C['M']); d.rectangle([7, 7, 8, 8], fill=C['W'])
save(top, 'block/monolith_top')
v = noise(16, 16, 8, 31)
cu = ramp((v - v.min()) / np.ptp(v), ['d', 'c', 'c', 'C'])
d = ImageDraw.Draw(cu); d.line([(0, 0), (15, 0)], fill=C['C']); d.line([(0, 15), (15, 15)], fill=C['d'])
save(cu, 'block/monolith_copper')

# ---- particles
for i in range(4):
    im = Image.new('RGBA', (8, 8))
    r = 3 - i
    for y in range(8):
        for x in range(8):
            dx, dy = abs(x - 3.5), abs(y - 3.5)
            if min(dx, dy) < 1 and dx + dy < r + 1.2: im.putpixel((x, y), C['W'] if dx + dy < r * .6 + .8 else C['M'])
    save(im, f'particle/spark_{i}')

GLYPHS = ['.WWW.,W...W,..W..,.....,WWWWW', 'W...W,.W.W.,..W..,.W.W.,W...W', '..W..,.WWW.,W.W.W,..W..,..W..', 'WWWWW,....W,WWW.W,W...W,WWWWW',
          'W.W.W,.....,WWWWW,.....,W.W.W', '..W..,.W.W.,W...W,.W.W.,..W..', 'W....,WW...,W.W..,W..W.,WWWWW', '.WW..,W..W.,..W..,.W..W,..WW.']


def small(text, c='W', size=8):
    im = Image.new('RGBA', (size, size))
    rows = text.split(',')
    ox, oy = (size - len(rows[0])) // 2, (size - len(rows)) // 2
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != '.': im.putpixel((ox + x, oy + y), C[c])
    return im


for i, g in enumerate(GLYPHS): save(small(g, 'M' if i % 2 else 'W'), f'particle/glyph_{i}')


# ---- the sheet of light: 8 x 8 cells of 32 pixels, white, tinted in the game
CELL = 32
sheet = np.zeros((256, 256, 4), dtype=np.float64)
sheet[..., :3] = 1
Y, X = np.mgrid[0:CELL, 0:CELL]
cx, cy = (X + .5) / CELL * 2 - 1, (Y + .5) / CELL * 2 - 1
R_ = np.hypot(cx, cy)


def cell(i, a, rgb=None):
    y, x = i // 8 * CELL, i % 8 * CELL
    sheet[y:y + CELL, x:x + CELL, 3] = np.clip(a, 0, 1)
    if rgb is not None: sheet[y:y + CELL, x:x + CELL, :3] = rgb


cell(0, np.ones((CELL, CELL)))
core = np.exp(-(cy * 3.2) ** 2) * .55 + np.exp(-(cy * 9) ** 2) * .9
cell(1, core * (1 - np.abs(cy) ** 6))
cell(2, np.clip(1 - R_, 0, 1) ** 2 + np.exp(-(R_ * 6) ** 2) * .8)
cell(3, np.exp(-((R_ - .82) * 14) ** 2) + np.exp(-((R_ - .82) * 5) ** 2) * .3 * (R_ < 1))
edge = np.maximum(np.abs(cx), np.abs(cy))
hatch = ((X + Y) % 8 < 2) * .5
cell(4, np.where(edge > .88, .95, .3 + hatch * .6))                     # a block that goes away
cell(5, np.where(edge > .9, .9, .22 + np.exp(-((edge - .9) * 6) ** 2) * .35))  # a block that comes in
rnd = random.Random(5)
crack = Image.new('L', (CELL, CELL))
dr = ImageDraw.Draw(crack)
branches = []
for k in range(7):
    g, x, y, pts = k * math.tau / 7 + rnd.random() * .5, 16.0, 16.0, [(16, 16)]
    for _ in range(7):
        g += rnd.uniform(-.6, .6)
        x += math.cos(g) * 3; y += math.sin(g) * 3
        pts.append((x, y))
    branches.append(pts)
for f in range(4):
    for pts in branches[:2 + f * 2]: dr.line(pts[:3 + f * 2], fill=255)
    a = np.array(crack.filter(ImageFilter.GaussianBlur(1.1)), dtype=float) / 255 * 1.2 + np.array(crack, dtype=float) / 255
    cell(6 + f, a)
cell(10, np.where(edge > .93, 1, .16))                                  # a face that can be grabbed
cell(11, np.exp(-((np.abs(cx) + np.abs(cy) - .8) * 9) ** 2) + (np.abs(cx) + np.abs(cy) < .3) * .9)
puff = np.clip(1 - R_, 0, 1) ** .7 * (.6 + .4 * noise(CELL, CELL, 6, 77))
cell(12, puff * .8)
cell(13, np.clip(1 - np.abs(cx), 0, 1) ** 1.6 * np.clip((1 - cy) / 2, 0, 1) ** .8)   # a curtain of light, strong at the foot
arrow = Image.new('L', (CELL, CELL)); da = ImageDraw.Draw(arrow); da.polygon([(16, 3), (27, 16), (20, 16), (20, 28), (12, 28), (12, 16), (5, 16)], fill=255)
cell(14, np.array(arrow, dtype=float) / 255)
ICON = dict(plumb='prumo', stake='estaca', plain='runa_planicie', wind='runa_vento', slope='runa_ladeira', sprout='runa_broto', well='runa_poco', moss='runa_musgo', plate='placa', link='elo', river='runa_rio', mountain='runa_montanha')
gold = [np.array(C[k][:3]) for k in 'MWm']
for i, p in enumerate(PAGES):
    a = np.array(art(ICON[p]))
    if ICON[p].startswith('runa') or p == 'plate': m = (np.stack([np.abs(a[..., :3].astype(int) - g).sum(-1) < 12 for g in gold]).any(0)) & (a[..., 3] > 0)
    else: m = (a[..., 3] > 0) & (a[..., :3].astype(int).sum(-1) > 200)
    ys, xs = np.where(m)
    cut = Image.fromarray((m * 255).astype(np.uint8)).crop((xs.min(), ys.min(), xs.max() + 1, ys.max() + 1))
    k = max(1, 26 // max(cut.size))
    big = Image.new('L', (32, 32))
    big.paste(cut.resize((cut.width * k, cut.height * k), 0), ((32 - cut.width * k) // 2, (32 - cut.height * k) // 2))
    glow = np.array(big.filter(ImageFilter.GaussianBlur(2)), dtype=float) / 255
    cell(16 + i, np.maximum(np.array(big, dtype=float) / 255, glow * .7))
save(Image.fromarray((sheet * [255, 255, 255, 255]).round().astype(np.uint8)), 'misc/light')


# ---- the book as it is seen in the world: 128 x 64
def speck(im, box, amount, seed):
    r = random.Random(seed)
    for x in range(box[0], box[2]):
        for y in range(box[1], box[3]):
            p = im.getpixel((x, y))
            k = 1 + r.uniform(-amount, amount)
            im.putpixel((x, y), tuple(min(255, int(c * k)) for c in p[:3]) + (p[3],))


def book(name, leather, dark, trim, shine):
    im = Image.new('RGBA', (128, 64))
    d = ImageDraw.Draw(im)
    for x0 in (0, 24):  # back and front cover, 20 x 26
        d.rectangle([x0, 0, x0 + 19, 25], fill=C[leather] if isinstance(leather, str) else leather)
        speck(im, (x0, 0, x0 + 20, 26), .07, x0 + 3)
        d.rectangle([x0, 0, x0 + 19, 25], outline=dark)
        d.rectangle([x0 + 2, 2, x0 + 17, 23], outline=shine)
        for a, b, sx, sy in ((x0, 0, 1, 1), (x0 + 19, 0, -1, 1), (x0, 25, 1, -1), (x0 + 19, 25, -1, -1)):
            for k in range(5):
                for j in range(5 - k): im.putpixel((a + sx * k, b + sy * j), trim if (k + j) % 4 else C['W'])
        d.ellipse([x0 + 5, 8, x0 + 14, 17], outline=C['M']); d.ellipse([x0 + 7, 10, x0 + 12, 15], fill=C['m']); d.rectangle([x0 + 9, 12, x0 + 10, 13], fill=C['k'])
        for px, py in ((x0 + 9, 6), (x0 + 10, 6), (x0 + 9, 19), (x0 + 10, 19), (x0 + 3, 12), (x0 + 3, 13), (x0 + 16, 12), (x0 + 16, 13)): im.putpixel((px, py), C['M'])
    d.rectangle([20, 0, 23, 25], fill=dark)
    for y in (3, 4, 12, 13, 21, 22): d.line([(20, y), (23, y)], fill=trim)
    # pages, 18 x 24 each: left with writing, right with a drawing, a turning one with lines
    for x0, kind in ((44, 0), (62, 1), (80, 2)):
        d.rectangle([x0, 0, x0 + 17, 23], fill=C['p'])
        speck(im, (x0, 0, x0 + 18, 24), .035, x0)
        d.rectangle([x0, 0, x0 + 17, 23], outline=C['P'])
        r = random.Random(x0)
        for y in range(3, 21, 2):
            if kind == 1 and 5 < y < 18: continue
            x = x0 + 2
            while x < x0 + 15:
                n = r.randint(1, 4)
                d.line([(x, y), (min(x + n, x0 + 15), y)], fill=(150, 112, 78, 255))
                x += n + 2
    d.rectangle([98, 0, 101, 23], fill=C['p'])
    for y in range(0, 24, 2): d.line([(98, y), (101, y)], fill=C['P'])
    d.rectangle([104, 0, 107, 11], fill=C['R'])  # ribbon
    save(im, 'entity/' + name)


book('grimoire', 'r', C['q'], C['c'], C['R'])
book('grimoire_diamond', 'r', C['q'], C['v'], C['R'])
book('grimoire_netherite', (62, 50, 78, 255), (36, 28, 48, 255), (110, 100, 118, 255), (92, 76, 112, 255))

# ---- screens
def parchment(w, h, seed):
    v = noise(w, h, 7, seed) * .6 + noise(w, h, 29, seed + 1) * .4
    base = np.array([239, 224, 189]) * (0.93 + v[..., None] * .1)
    y, x = np.mgrid[0:h, 0:w]
    rim = np.minimum(np.minimum(x, w - 1 - x), np.minimum(y, h - 1 - y))
    base = base * (1 - np.clip(1 - rim / 14, 0, 1)[..., None] * .16)
    a = np.full((h, w, 4), 255, dtype=np.uint8)
    a[..., :3] = np.clip(base, 0, 255)
    return Image.fromarray(a)


def spread(h):
    w = 288
    im = Image.new('RGBA', (w, h))
    d = ImageDraw.Draw(im)
    d.rounded_rectangle([0, 0, w - 1, h - 1], 5, fill=C['q'])
    d.rounded_rectangle([1, 1, w - 2, h - 2], 5, fill=C['r'])
    d.rounded_rectangle([3, 3, w - 4, h - 4], 4, outline=C['R'])
    for a, b, sx, sy in ((1, 1, 1, 1), (w - 2, 1, -1, 1), (1, h - 2, 1, -1), (w - 2, h - 2, -1, -1)):
        for k in range(12):
            for j in range(12 - k):
                if k + j > 1: im.putpixel((a + sx * k, b + sy * j), C['C'] if (k + j) in (2, 11) else C['c'])
    for k in range(3): d.rectangle([7 - k, 7 - k + 1, w - 8 + k, h - 8 + k], outline=C['P'] if k % 2 else C['p'])
    im.paste(parchment(136, h - 14, 5), (8, 7))
    im.paste(parchment(136, h - 14, 9), (144, 7))
    a = np.array(im).astype(float)
    for x in range(126, 162):
        k = 1 - .34 * math.exp(-((x + .5 - 144) / 6.5) ** 2)
        a[7:h - 7, x, :3] *= k
    im = Image.fromarray(a.astype(np.uint8))
    ImageDraw.Draw(im).line([(144, 7), (144, h - 8)], fill=C['B'])
    return im


gui = Image.new('RGBA', (512, 512))
gui.paste(spread(148), (0, 0))
gui.paste(spread(226), (0, 150))


def slot(im, x, y, c=('B', 'P')):
    d = ImageDraw.Draw(im)
    d.rectangle([x, y, x + 17, y + 17], fill=C['P'], outline=C['B'])
    d.line([(x + 1, y + 17), (x + 17, y + 17)], fill=C['p']); d.line([(x + 17, y + 1), (x + 17, y + 17)], fill=C['p'])


slot(gui, 300, 0)
d = ImageDraw.Draw(gui)
# inventory sheet under the book: 176 x 88
d.rounded_rectangle([300, 20, 475, 107], 3, fill=C['n']); d.rounded_rectangle([301, 21, 474, 106], 3, fill=C['b']); d.rectangle([302, 22, 473, 22], fill=C['B'])
for y in range(4):
    for x in range(9):
        px, py = 307 + x * 18, 24 + y * 18 + (4 if y == 3 else 0)
        d.rectangle([px, py, px + 17, py + 17], fill=C['n']); d.line([(px + 1, py + 17), (px + 17, py + 17)], fill=C['B']); d.line([(px + 17, py + 1), (px + 17, py + 17)], fill=C['B'])
        d.rectangle([px + 1, py + 1, px + 16, py + 16], fill=(98, 66, 40, 255))
# bookmarks: closed and open, 24 x 20
for k, (f, o) in enumerate((('r', 'q'), ('m', 'o'))):
    x, y = 300 + k * 28, 112
    d.polygon([(x + 23, y), (x + 4, y), (x, y + 4), (x, y + 15), (x + 4, y + 19), (x + 23, y + 19)], fill=C[f], outline=C[o])
# lock, open and closed, 9 x 11
for k in range(2):
    x, y = 360 + k * 12, 112
    d.rectangle([x + 1, y + 5, x + 7, y + 10], fill=C['m' if k else 'P'], outline=C['o' if k else 'B'])
    d.line([(x + 2, y + 4), (x + 2, y + 2), (x + 3, y + 1), (x + 5, y + 1), (x + 6, y + 2)] + ([(x + 6, y + 4)] if k else []), fill=C['o' if k else 'B'])
# arrows, 12 x 10: left, right
for k in range(2):
    x, y = 390 + k * 14, 112
    p = [(x + 11, y + 1), (x + 11, y + 8), (x + 1, y + 4), (x + 1, y + 5)] if k == 0 else [(x, y + 1), (x, y + 8), (x + 10, y + 4), (x + 10, y + 5)]
    d.polygon(p if k else [(x + 11, y), (x + 11, y + 9), (x + 1, y + 5)], fill=C['r'])
# monolith panel, 176 x 100
d.rounded_rectangle([300, 140, 475, 239], 4, fill=C['T']); d.rounded_rectangle([301, 141, 474, 238], 4, fill=C['t']); d.rectangle([303, 143, 472, 143], fill=C['s'])
d.rectangle([304, 156, 471, 232], fill=C['T'])
save(gui, 'gui/grimoire')

hud = Image.new('RGBA', (128, 64))
d = ImageDraw.Draw(hud)
# a page of the bar, 22 x 22: resting and chosen
for k in range(2):
    x = k * 24
    d.rounded_rectangle([x, 0, x + 21, 21], 2, fill=C['q'] if not k else C['o'])
    d.rectangle([x + 1, 1, x + 20, 20], fill=C['r'] if not k else C['M'])
    hud.paste(parchment(18, 18, 13 + k).point(lambda v: int(v * (.86 if not k else 1))).convert('RGB'), (x + 2, 2))
    d.rectangle([x + 2, 2, x + 19, 19], outline=C['B'] if not k else C['W'])
# spine ends, 6 x 22
for x, s in ((50, 1), (58, -1)):
    d.rectangle([x, 0, x + 5, 21], fill=C['c']); d.rectangle([x, 0, x + 5, 21], outline=C['d']); d.line([(x + (1 if s > 0 else 4), 2), (x + (1 if s > 0 else 4), 19)], fill=C['C'])
save(hud, 'gui/hud')
bg = ramp(noise(16, 16, 4, 41) * .5 + noise(16, 16, 8, 42) * .5, ['q', 'q', 'r', 'r', 'r'])
save(bg, 'gui/advancements')
print('ok')
