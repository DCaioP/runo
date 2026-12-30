#!/usr/bin/env python3
"""Draws every texture of the mod. Items come from art/*.png, the rest is made here. Needs Pillow and numpy."""
import math, os, random, re
import numpy as np
from PIL import Image, ImageDraw, ImageFilter
ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
OUT = os.path.join(ROOT, 'src', 'main', 'resources', 'assets', 'runo', 'textures')
ART = os.path.join(ROOT, 'art')
C = {k: tuple(int(v[i:i + 2], 16) for i in (0, 2, 4)) + (255,) for k, v in dict(
    k='2b1a14', m='f0a52a', M='ffd05c', W='fff3c4', o='b5661a', O='7a3f12', c='c9683f', C='f09a6b', d='7d3a22', b='7a5232', B='a87a4a', n='4a2f1c',
    s='8b8b93', S='b9b9c2', t='54545e', T='3d3d46', p='efe0bd', P='cdb688', r='8f2f2a', R='c04a3c', q='5c1c1c', A='b893dc', a='8461ad', e='553a78', v='4fb3a0', V='8fe0cd', u='2f7a6d').items()}
PAGES = ['plumb', 'stake', 'plain', 'wind', 'slope', 'sprout', 'well', 'moss', 'plate', 'link', 'river', 'mountain', 'pebble', 'compass', 'trail', 'seed', 'rain', 'tide']


def save(im, path):
    p = os.path.join(OUT, path + '.png')
    os.makedirs(os.path.dirname(p), exist_ok=True)
    im.save(p, optimize=True)


def art(n): return Image.open(os.path.join(ART, n + '.png')).convert('RGBA')


def outline(im, dark):
    a = np.array(im)
    solid = a[..., 3] > 0
    ring = np.zeros_like(solid)
    pad = np.pad(solid, 1)
    for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)): ring |= np.roll(np.roll(pad, dx, 1), dy, 0)[1:-1, 1:-1]
    a[ring & ~solid] = dark
    return Image.fromarray(a)


# ---- items, from the hand drawn icons
NAMES = {'telurite_shard': 'lasca', 'heart_of_the_mountain': 'coracao', 'telurite_hourglass': 'ampulheta', 'telurite_plume': 'pluma', 'telurite_spyglass': 'luneta', 'plumb': 'prumo', 'stake': 'estaca', 'memory_plate': 'placa', 'link': 'elo', 'apprentice_grimoire': 'grimorio_aprendiz', 'grimoire': 'grimorio', 'grimoire_diamond': 'grimorio_diamante',
         'grimoire_netherite': 'grimorio_netherite', 'rune_plain': 'runa_planicie', 'rune_wind': 'runa_vento', 'rune_slope': 'runa_ladeira', 'rune_sprout': 'runa_broto', 'rune_well': 'runa_poco', 'rune_moss': 'runa_musgo',
         'rune_river': 'runa_rio', 'rune_mountain': 'runa_montanha', 'rune_pebble': 'runa_seixo', 'rune_compass': 'runa_compasso', 'rune_trail': 'runa_trilha', 'rune_seed': 'runa_semente', 'rune_rain': 'runa_chuva', 'rune_tide': 'runa_mare'}
for k, v in NAMES.items(): save(art(v), 'item/' + k)


# ---- what the tools and the miniatures on the pages are made of: 8 x 4 tiles of 16 pixels, in the order of runo.client.Kit
def tile(base, spread, seed, *marks):
    """A noisy square of one material; each mark is a function (x, y) -> colour or None, painted over it."""
    r = random.Random(seed)
    im = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16):
            v = r.choice((-1, 0, 0, 1)) * spread
            c = tuple(max(0, min(255, q + v)) for q in base)
            for f in marks:
                got = f(x, y)
                if got: c = tuple(got)
            im.putpixel((x, y), c[:3] + (255,))
    return im


def shade(c, k): return tuple(max(0, min(255, int(v * k))) for v in c[:3])


def rows(every, c, at=0): return lambda x, y: c if (y + at) % every == 0 else None
def cols(every, c, at=0): return lambda x, y: c if (x + at) % every == 0 else None
def spots(points, c): return lambda x, y: c if (x, y) in points else None


def grain(c, seed):
    """Long lines of wood, broken here and there."""
    r = random.Random(seed)
    lines = {x: (r.randrange(16), r.randrange(6, 14)) for x in (1, 4, 6, 9, 12, 14)}
    return lambda x, y: c if x in lines and (y - lines[x][0]) % 16 < lines[x][1] else None


def facets(light, dark): return lambda x, y: light if (x + y) % 8 in (0, 1) and x % 8 < 5 else dark if (x - y) % 8 == 6 else None


HOUSE = {(7, 3), (8, 3), (6, 4), (9, 4), (5, 5), (10, 5), (4, 6), (11, 6), (4, 7), (11, 7)} | {(x, 12) for x in range(4, 12)} | {(4, y) for y in range(7, 13)} | {(11, y) for y in range(7, 13)} | {(7, 10), (8, 10), (7, 11), (8, 11), (7, 9), (8, 9)}
SCREWS = {(1, 1), (14, 1), (1, 14), (14, 14)}
MATERIALS = [
    tile((104, 68, 42), 4, 1, grain((82, 52, 31), 1)),                                                     # wood
    tile((158, 116, 74), 4, 2, grain((134, 95, 58), 2)),                                                   # pale wood
    tile((92, 48, 34), 5, 3, rows(4, (58, 28, 20)), rows(4, (122, 68, 48), 1)),                            # leather, wrapped
    tile((201, 104, 63), 5, 4, rows(16, (240, 154, 107)), spots(SCREWS, (125, 58, 34))),                   # copper
    tile((79, 150, 132), 7, 5, spots({(3, 2), (4, 2), (9, 6), (10, 7), (5, 11), (12, 12), (2, 9)}, (201, 104, 63))),  # copper gone green
    tile((240, 165, 42), 6, 6, facets((255, 243, 196), (199, 120, 28))),                                   # telurite
    tile((255, 226, 140), 5, 7, facets((255, 252, 232), (240, 180, 70))),                                  # its bright heart
    tile((150, 150, 160), 5, 8, rows(16, (205, 205, 214)), cols(16, (112, 112, 124))),                     # iron
    tile((176, 52, 44), 6, 9, cols(4, (143, 38, 34)), rows(8, (205, 84, 68))),                             # cloth
    tile((206, 184, 138), 6, 10, lambda x, y: (160, 134, 90) if (x + y) % 4 == 0 else None),               # rope
    tile((236, 230, 214), 8, 11, cols(3, (196, 188, 168))),                                                # bristles
    tile((228, 208, 166), 5, 12, rows(5, (190, 160, 112)), cols(8, (244, 230, 196))),                      # horn
    tile((126, 126, 134), 7, 13, spots({(2, 3), (3, 3), (9, 8), (10, 8), (10, 9), (5, 12), (13, 4), (13, 5)}, (98, 98, 108))),  # stone
    tile((104, 168, 74), 11, 14, spots({(3, 4), (11, 9), (6, 13), (13, 2)}, (134, 194, 94))),              # grass
    tile((122, 86, 58), 8, 15, lambda x, y: (104, 168, 74) if y < 5 or y == 5 and x % 3 else None),        # its side
    tile((122, 86, 58), 9, 16, spots({(4, 5), (11, 3), (8, 11), (2, 13)}, (92, 64, 44))),                  # earth
    tile((66, 146, 226), 8, 17, lambda x, y: (170, 220, 255) if (x + 2 * y) % 11 == 0 else None),          # water
    tile((238, 246, 252), 5, 18),                                                                          # snow
    tile((66, 128, 62), 14, 19, lambda x, y: (98, 164, 84) if (x * 7 + y * 5) % 9 == 0 else None),         # leaves
    tile((176, 134, 84), 4, 20, rows(4, (132, 96, 58)), spots({(3, 1), (11, 5), (6, 9), (13, 13)}, (132, 96, 58))),   # planks
    tile((164, 66, 52), 6, 21, rows(4, (122, 44, 38)), lambda x, y: (122, 44, 38) if (x + (y // 4 % 2) * 4) % 8 == 0 else None),  # roof
    tile((178, 232, 176), 5, 22, rows(16, (232, 255, 226))),                                               # the glass of the level
    tile((214, 178, 118), 4, 23, lambda x, y: (84, 52, 30) if y < (7 if x % 8 == 0 else 5 if x % 4 == 0 else 3) and x % 2 == 0 else None),   # a ruler
    tile((112, 114, 124), 6, 24, lambda x, y: (84, 86, 96) if (x + 1, y + 1) in HOUSE else None, spots(HOUSE, (178, 180, 190))),             # a carved slab
    tile((120, 206, 150), 7, 25, cols(5, (84, 166, 118)), rows(16, (206, 246, 214))),                      # petals
    tile((86, 122, 56), 10, 26, lambda x, y: (122, 156, 78) if (x * 3 + y * 5) % 7 == 0 else None),        # moss
    tile((250, 250, 250), 2, 27),                                                                          # white, to be tinted
]
sheet = Image.new('RGBA', (128, 64))
for i, m in enumerate(MATERIALS): sheet.paste(m, (i % 8 * 16, i // 8 * 16))
save(sheet, 'entity/tools')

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


def hexes(s): return [np.array([int(v[i:i + 2], 16) for i in (0, 2, 4)], float) for v in s.split()]


def animated(frames, path, ticks):
    """Frames one under the other, and the note that tells the game to melt each into the next."""
    strip = Image.new('RGBA', (16, 16 * len(frames)))
    for i, f in enumerate(frames): strip.paste(f, (0, 16 * i))
    save(strip, path)
    with open(os.path.join(OUT, path + '.png.mcmeta'), 'w') as f: f.write('{"animation": {"frametime": %d, "interpolate": true}}\n' % ticks)


PURPLE = hexes('1e0f36 321c5c 4a2f86 64479e 7a5bb5 9270d2 ab86f0 cfa6f6 f5d4ff')
GOLD = hexes('5a2c10 8a4714 b5661a dc8a22 f0a52a ffc244 ffdc78 fff3c4 fffdf0')
# A cut stone, light from the top left. The digits are steps of GOLD.
HEART = {(x + 3, y + 3): int(ch) for y, row in enumerate((
    '....6....', '...675...', '..67754..', '.6777543.', '677665432', '.5544321.', '..43321..', '...321...', '....2....')) for x, ch in enumerate(row) if ch != '.'}


def nest(t, crystals=8, seed=23):
    """A geode seen from inside: amethyst leaning in, and in the hollow a heart of telurite. t goes from 0 to 1 in one breath.
    Two pictures: the stone, and what shines on top of it even in the dark."""
    r = random.Random(seed)
    turn = lambda q: (q + math.pi) % math.tau - math.pi
    around = [(2.99 + k * math.tau / crystals + r.uniform(-.14, .14), r.uniform(3.7, 5), r.uniform(-.6, .6)) for k in range(crystals)]
    beat = .5 + .5 * math.cos(t * math.tau)
    step = lambda ramp, v: ramp[int(round(max(0, min(len(ramp) - 1, v))))]
    rock, light = np.zeros((16, 16, 4)), np.zeros((16, 16, 4))
    for y in range(16):
        for x in range(16):
            far, angle = math.hypot(x - 7.5, y - 7.5), math.atan2(y - 7.5, x - 7.5)
            i, j = sorted(range(crystals), key=lambda k: abs(turn(angle - around[k][0])))[:2]
            lean, tip, tone = around[i]
            side = turn(angle - lean) * far
            crack = (abs(turn(angle - around[j][0])) * far - abs(side)) / 2 < .5
            tip += abs(side)
            grit = r.choice((-.5, 0, 0, .5))
            if far < tip:  # the hollow, with the heart's glow on its walls
                c = step(PURPLE, 0 if far < tip - 1.1 else 1)
                k = max(0, 1 - far / 6) * .25 * (.6 + .4 * beat)
                c = c + (np.array([190, 96, 20]) - c) * k
            else:
                facet = math.cos(lean + (-.9 if side < 0 else .9) - math.radians(225))
                c = step(PURPLE, 1.6 if crack else 4.1 + facet * 1.9 + tone + grit + (1.7 if abs(side) < .6 else 0))
                k = max(0, 1 - abs(far - 4.6) / 2.6) * (.30 + .22 * beat)
                c = c + (np.array([255, 176, 60]) - c) * k
            rock[y, x] = (*c, 255)
            between = min(i, j) if abs(i - j) == 1 else max(i, j)
            if between in (1, 4, 6) and crack and far > max(tip - .3, 4.6):  # veins: the light runs out along them
                light[y, x] = (*step(GOLD, 1.6 + 3.6 * (.5 + .5 * math.cos((t - (far - 4) / 9) * math.tau)) - (far - 5) * .12), 255)
            if (x, y) in HEART: light[y, x] = (*step(GOLD, HEART[x, y] - .8 + beat * 1.3), 255)
    return [Image.fromarray(np.clip(a, 0, 255).astype(np.uint8)) for a in (rock, light)]


BREATH = [nest(i / 12) for i in range(12)]
animated([f[0] for f in BREATH], 'block/telurite_nest', 8)
animated([f[1] for f in BREATH], 'block/telurite_nest_glow', 8)


def flecks(t):
    """Drops of gold caught inside a full grown amethyst cluster. Drawn over the game's own picture, so every one falls on a crystal of it."""
    im = Image.new('RGBA', (16, 16))
    for x, y, tone, when in ((7, 4, 5, 0), (7, 5, 4, 0), (8, 5, 3, 0), (6, 8, 4, .3), (6, 9, 3, .3), (8, 9, 4, .55), (8, 10, 5, .55), (7, 11, 3, .55), (2, 10, 5, .8), (3, 11, 4, .8), (13, 10, 5, .4), (12, 11, 4, .4), (9, 13, 4, .15), (10, 12, 3, .15), (5, 13, 4, .7)):
        c = GOLD[int(round(tone + math.cos((t - when) * math.tau)))]
        im.putpixel((x, y), tuple(int(v) for v in c) + (255,))
    return im


animated([flecks(i / 8) for i in range(8)], 'block/amethyst_flecks', 9)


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
# A feather, its tip up: thin, bent, brighter along the quill, with the barbs drawn on it and a few of them apart.
along = (cy + 1) / 2
bend = cx - .3 * (along - .5) ** 2 * 4 * np.sign(.5 - along) * .5
vane = .34 * np.sin(np.clip(along / .84, 0, 1) ** .8 * math.pi) ** .55
barbs = .74 + .26 * np.cos(cy * 26 - np.abs(bend) * 20)
apart = (np.abs(along - .36 + np.abs(bend) * .8) < .03) & (bend > .05) | (np.abs(along - .66 + np.abs(bend) * .8) < .03) & (bend < -.05)
soft = np.clip((vane - np.abs(bend)) * 9, 0, 1) * (along < .84)
cell(15, soft * barbs * (.45 + .4 * (1 - np.abs(bend) / np.maximum(vane, .01))) * ~apart + np.exp(-(bend * 17) ** 2) * (along > .06) * .95)
ICON = dict(plumb='prumo', stake='estaca', plain='runa_planicie', wind='runa_vento', slope='runa_ladeira', sprout='runa_broto', well='runa_poco', moss='runa_musgo', plate='placa', link='elo', river='runa_rio', mountain='runa_montanha', pebble='runa_seixo', compass='runa_compasso', trail='runa_trilha', seed='runa_semente', rain='runa_chuva', tide='runa_mare')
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
# The ten digits, for what is measured where it is, and a cross for one point more.
DIGITS = ['.###.#...##...##...##...##...#.###.', '..#...##....#....#....#....#...###.', '.###.#...#....#...#...#...#...#####', '#####...#...#...###.....##...#.###.', '...#...##..#.#.#..#.#####...#....#.',
          '######....####.....#....##...#.###.', '..##..#...#....####.#...##...#.###.', '#####....#...#...#...#....#....#...', '.###.#...##...#.###.#...##...#.###.', '.###.#...##...#.####....#...#..##..', '.......#....#..#####..#....#.......']
for i, d in enumerate(DIGITS):
    big = Image.new('L', (32, 32))
    for n, ch in enumerate(d):
        if ch == '#': ImageDraw.Draw(big).rectangle((6 + n % 5 * 4, 2 + n // 5 * 4, 9 + n % 5 * 4, 5 + n // 5 * 4), fill=255)
    glow = np.array(big.filter(ImageFilter.GaussianBlur(1.6)), dtype=float) / 255
    cell(40 + i, np.maximum(np.array(big, dtype=float) / 255, glow * .6))
save(Image.fromarray((sheet * [255, 255, 255, 255]).round().astype(np.uint8)), 'misc/light')


# ---- how a rune can work, one picture for each way: little cubes seen from a corner, 32 x 32, eight to a row, in the order of runo.client.Modes
STUFF = dict(g=(118, 172, 72), e=(134, 96, 67), s=(139, 139, 147), t=(98, 98, 108), m=(255, 200, 76), r=(226, 78, 58), b=(104, 186, 246), w=(58, 118, 214), n=(240, 246, 252), o=(168, 122, 74), v=(74, 128, 52), p=(214, 160, 214), c=(201, 104, 63), d=(62, 50, 78))


def cubes(at, big=7):
    """{(x, y, z): stuff}, y up, 7 each way at most: each is a cube of 4 x 4 pixels."""
    im = Image.new('RGBA', (32, 32))
    for (x, y, z), k in sorted(at.items(), key=lambda q: sum(q[0])):
        c, sx, sy = STUFF[k], 16 + (x - z) * 2, 15 + (x + z) - y * 2 - (big - 7)
        for j, row in enumerate(((-1, 0), (-2, 1), (-2, 1), (-2, 1), (-1, 0))):
            for i in range(row[0], row[1] + 1):
                px, py = sx + i, sy + j - 1
                if 0 <= px < 32 and 0 <= py < 32: im.putpixel((px, py), shade(c, 1.12 if j < 2 else .84 if i < 0 else .62) + (255,))
    return outline(im, C['k'])


def heights(f, top='g', under='e', side=7): return {(x, y, z): top if y == h - 1 else under for x in range(side) for z in range(side) for h in [max(1, round(f(x - (side - 1) / 2, z - (side - 1) / 2)))] for y in range(h)}
def solid(f, k='s', high=7): return {(x, y, z): k for x in range(7) for y in range(high) for z in range(7) if f(x - 3, y, z - 3)}
def hill(x, z): return max(1, round(6.6 * math.sqrt(max(0, 1 - ((x - 3) ** 2 + (z - 3) ** 2) / 12.5))))
def bump(h, w=9.0): return lambda x, z: 1 + h * math.exp(-(x * x + z * z) / w)


def opened(core):
    """A hill with a quarter of it cut away, to see what there is inside."""
    at = {}
    for x, z, y in ((x, z, y) for x in range(7) for z in range(7) for y in range(hill(x, z)) if y == 0 or x < 4 or z < 4):
        top, cut = y == hill(x, z) - 1, x == 3 and z >= 3 or z == 3 and x >= 3
        skin = top or min(hill(x + a, z + b) for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1))) <= y
        if y == 0: at[x, y, z] = 'g' if top else 'e' if core else 'd'
        elif skin: at[x, y, z] = 'm' if cut else 'g' if top else 'e' if core else 'd'
        elif core: at[x, y, z] = 'e'
    return at


WALL = {(x, y, z): 's' for x in range(7) for y in range(5) for z in (2, 3)}
STONE = solid(lambda x, y, z: abs(x) < 3 and abs(z) < 3 and y < 5)
HOUSE = {**{(x, y, z): 'o' for x in range(1, 6) for z in range(2, 5) for y in range(3)}, **{(x, 3 + i, z): 'c' for x in range(1, 6) for i in range(2) for z in range(2 + i, 5 - i)}, (5, 0, 3): 'n', (5, 1, 3): 'n'}
COTTAGE = {**{(x, y, z): 'o' for x in range(2, 6) for z in range(1, 5) for y in (1, 2)}, **{(x, 3 + i, z): 'c' for x in range(2, 6) for i in range(2) for z in range(1 + i, 5 - i)}}
MODES = {
    'brush': {**WALL, **{(x, y, 3): 'm' for x in (2, 3, 4) for y in (1, 2, 3)}}, 'whole': {**WALL, **{(x, y, 3): 'm' for x in range(7) for y in range(5)}},
    'water': {**heights(lambda x, z: 1 if abs(z) < 1.5 else 3), **{(x, 1, z): 'w' for x in range(7) for z in (2, 3, 4)}}, 'dry': heights(lambda x, z: 1 if abs(z) < 1.5 else 3, 'g'),
    **{f'wind{i + 1}': heights(bump(h, w)) for i, (h, w) in enumerate(((5.2, 5), (4.2, 7), (3.2, 9), (2.0, 12), (.4, 20)))},
    'polish': solid(lambda x, y, z: x * x + z * z + (y - 2.5) ** 2 < 11.5), 'carve': {**STONE, **{(x, 4, z): 'r' for x in range(1, 6) for z in range(1, 6)}}, 'grow': {**STONE, **{(x, 5, z): 'b' for x in range(1, 6) for z in range(1, 6)}},
    **{f'turn{i}': (lambda i: {(a, y, b): k for (x, y, z), k in HOUSE.items() for a, b in [((x, z), (6 - z, x), (6 - x, 6 - z), (z, 6 - x))[i]]})(i) for i in range(4)},
    'line': {(i, round(i * .8), 3): 's' for i in range(7)}, 'wall': {(x, y, 3): 's' for x in range(7) for y in range(4)}, 'floor': {(x, 0, z): 's' for x in range(7) for z in range(7)},
    'box': {(x, y, z): 's' for x in range(7) for y in range(4) for z in range(7) if x in (0, 6) or z in (0, 6)}, 'disc': solid(lambda x, y, z: x * x + z * z < 12 and y < 1),
    'tower': solid(lambda x, y, z: 4 < x * x + z * z < 12 and y < 5), 'dome': solid(lambda x, y, z: x * x + z * z + y * y < 12.5), 'sphere': solid(lambda x, y, z: x * x + z * z + (y - 3) ** 2 < 12.5),
    'cone': solid(lambda x, y, z: math.hypot(x, z) < 3.6 * (1 - y / 6.2)),
    'ground': {**heights(lambda x, z: 2), **{(x, 1, z): 'm' for x in range(7) for z in (2, 3, 4)}},
    'bridge': {**{(x, round(3 - (x - 3) ** 2 / 4.5), z): 's' for x in range(7) for z in (2, 3, 4)}, **{(x, 0, z): 'w' for x in range(1, 6) for z in range(7)}, **{(x, y, z): 'g' for x in (0, 6) for y in (0, 1) for z in range(7) if not (y == 1 and z in (2, 3, 4))}},
    'tunnel': {(x, y, z): 's' for x in range(7) for y in range(6) for z in range(7) if (x - 3) ** 2 + max(0, y - 2) ** 2 >= 4.2},
    **{f'sow{i}': {**heights(lambda x, z: 2), **{(x, 2, z): 'mrv'[(x + z) % 3] for x in range(7) for z in range(7) if (x * 3 + z * 5) % 7 < n and (x + z * 2) % 3 != 1}} for i, n in enumerate((1, 3, 7))},
    'mow': {**heights(lambda x, z: 2), **{(x, 2, z): 'mrv'[(x + z) % 3] for x in range(4, 7) for z in range(7) if (x + z * 2) % 3 != 1}, **{(x, 1, z): 'm' for x in range(4) for z in range(7) if (x * 3 + z) % 4 == 0}},
    'fell': {**heights(lambda x, z: 1), **{(x, 1, 3): 'o' for x in range(3, 6)}, (6, 1, 0): 'o', **{(x, y, z): 'v' for x in (0, 1, 2) for y in (1, 2, 3) for z in (2, 3, 4)}},
    **{f'rain{i}': {**heights(lambda x, z: 1), **{(x, 0, z): 'w' for x in range(7) for z in range(7) if (x + z * 2) % 5 < i}, **{(x, y, z): 'b' for j, (x, z) in enumerate(((3, 5), (5, 3), (4, 4), (2, 5), (5, 1), (3, 3), (1, 5), (5, 5), (1, 3))[:(2, 5, 9)[i]]) for y in (2 + j % 2,)},
        **{(x, 5, z): 'nst'[i] for x in range(7) for z in range(7) if (x - 3) ** 2 + (z - 3) ** 2 < (5, 7, 10)[i]}} for i in range(3)},
    'slide': {**heights(lambda x, z: 5 if x < -1 else max(1, 3.4 - x)), **{(6, 1, 1): 's', (5, 1, 4): 's', (6, 1, 5): 's', (4, 2, 2): 's'}},
    'measure': {(x, y, z): 'bbmr'[min(3, h)] if y == h and (h % 2 == 0) else 'g' for x in range(7) for z in range(7) for h in [int(max(0, 4.2 - math.hypot(x - 3, z - 3) * 1.25))] for y in range(h + 1)},
    'mirror': {**{(x, 0, z): 'g' for x in range(7) for z in range(7)}, **{(3, y, z): 'n' for y in range(1, 3) for z in range(7)}, **{(x, y, z): 'sm'[y == 4] for x in (0, 1, 5, 6) for z in (2, 3, 4) for y in range(1, 2 + (x in (0, 6)) * (1 + 2 * (z == 3)))}},
    'quarters': {**{(x, 0, z): 'g' for x in range(7) for z in range(7)}, **{(3, y, z): 'n' for y in range(1, 3) for z in range(7)}, **{(x, y, 3): 'n' for y in range(1, 3) for x in range(7)}, **{(x, y, z): 's' for x in (0, 1, 5, 6) for z in (0, 1, 5, 6) for y in range(1, 2 + 2 * (x in (0, 6) and z in (0, 6)))}},
    'mix': {(x, y, z): 'gsvm'[(x * 3 + z * 5 + x * z) % 4] if y == h - 1 else 'e' for x in range(7) for z in range(7) for h in [max(1, round(bump(1.6, 9)(x - 3, z - 3)))] for y in range(h)},
    'bands': {(x, y, z): 'vgssnn'[min(5, y)] if y == h - 1 else 'e' for x in range(7) for z in range(7) for h in [max(1, round(bump(5, 6)(x - 3, z - 3)))] for y in range(h)},
    'cliffs': {(x, y, z): 'g' if y == h - 1 else 's' for x in range(7) for z in range(7) for h in [5 if x < 3 else 2 if x < 5 or z > 3 else 1] for y in range(h)},
    'only': {**heights(lambda x, z: 1), **{(x, 0, z): 'm' if x < 4 else 's' for x in range(7) for z in range(7) if (x * 5 + z * 3) % 7 < 3 or 1 < x < 5 and 1 < z < 5}},
    'level': {**heights(lambda x, z: 2), **{(x, y, z): 'r' for x in range(4) for z in range(4) for y in (2, 3) if x + z + (y - 2) * 3 < 5}},
    **{f'step{n}': {(x, y, z): 'g' if y == h - 1 else 'e' for x in range(7) for z in range(7) for h in [min(6, 1 + n * int((12 - x - z) / 12 * 4.4 / n + .5))] for y in range(h)} for n in (2, 3, 4, 6)},
    'peak': {(x, y, z): 'n' if y > 4 else 's' if y > 2 else 'g' if y == h - 1 else 'e' for x in range(7) for z in range(7) for h in [max(1, round(6.6 - 1.75 * math.hypot(x - 3, z - 3)))] for y in range(h)},
    'range': {(x, y, z): 'n' if y > 3 else 's' if y > 1 else 'g' if y == h - 1 else 'e' for x in range(7) for z in range(7) for h in [max(1, round((5.6 if x in (1, 4) else 3.8) - 1.9 * abs(x * .0 + z - 3)))] for y in range(h)},
    'mesa': {(x, y, z): 'c' if y > 1 else 'g' if y == h - 1 else 'e' for x in range(7) for z in range(7) for h in [4 if math.hypot(x - 3, z - 3) < 2.6 else 2 if math.hypot(x - 3, z - 3) < 3.3 else 1] for y in range(h)},
    'dune': {(x, y, z): 'm' if h > 1 else 'g' for x in range(7) for z in range(7) for h in [max(1, round(1 + (x + .4) * .85 * (1 - ((z - 3) / 3.6) ** 2))) if x < 4 + abs(z - 3) * .5 else 1] for y in range(h)},
    'crater': {(x, y, z): 'r' if h == 1 and r < 1.5 else 's' if y > 1 else 'g' if y == h - 1 else 'e' for x in range(7) for z in range(7) for r in [math.hypot(x - 3, z - 3)] for h in [1 if r < 1.5 else 3 if r < 2.9 else 2 if r < 3.7 else 1] for y in range(h)},
    'chip': {(x, y, z): 's' for x in range(1, 6) for z in range(1, 6) for h in [(5, 3, 6, 4, 2, 5, 2, 4, 6, 3, 3, 5, 3, 1, 4, 6, 4, 2, 3, 1, 4, 2, 3, 1, 2)[(x - 1) * 5 + z - 1]] for y in range(h)},
    **{f'grove{i}': {**heights(lambda x, z: 1), **{(x + a, y, z + b): 'o' if y == 1 else 'v' for x, z in at for a in (0, 1) for b in (0, 1) for y in (1, 2, 3) if y > 1 or a + b == 0}} for i, at in enumerate((((0, 0), (0, 3), (3, 1), (2, 5), (5, 4), (5, 0)), ((0, 1), (3, 4), (5, 0)), ((0, 4), (5, 1))))},
    'ramp': heights(lambda x, z: 1 + (3 - x) * .9),
    'steps': {(x, y, z): 's' if 0 < z < 6 else 'g' if y == h - 1 else 'e' for x in range(7) for z in range(7) for h in [1 + (6 - x) // 2 * 2 - (z in (0, 6) and x < 5)] for y in range(h)},
    'pave': {**heights(lambda x, z: 2), **{(x, y, z): 's' if (x + z) % 2 else 't' for x in range(7) for z in (2, 3, 4) for y in range(1, 2 + (x < 5) + (x < 2))}},
    'treads': {**{(x, 1 + x // 2 if x < 4 else 1 + (6 - x) // 2, z): 's' if x % 2 else 't' for x in range(7) for z in (2, 3, 4)}, **{(x, 0, z): 'w' for x in range(1, 6) for z in range(7)}, **{(x, 0, z): 'g' for x in (0, 6) for z in range(7)}},
    'shave': {**heights(lambda x, z: 2 if x > 1 else 1), **{(x, y, z): 'r' for x in range(2, 7) for z in range(7) for y in (2, 3) if abs(x - 4.5) + abs(z - 3) + (y - 2) * 1.5 < 3.6}},
    'fill': {**heights(lambda x, z: 1 if 1 < x < 6 and 0 < z else 3), **{(x, 1, z): 'b' for x in range(2, 6) for z in range(1, 7)}, **{(x, 2, z): 'b' for x in range(2, 6) for z in range(1, 7)}},
    'bent': {**heights(lambda x, z: 1), **{(x, 0, z): 'm' for x in range(7) for z in range(7) if 3 <= math.hypot(x - 6, z - 6) < 5}, (0, 1, 6): 'c', (2, 1, 2): 'c', (6, 1, 1): 'c'},
    'corner': {**heights(lambda x, z: 1), **{(x, 0, z): 'm' for x in range(7) for z in range(7) if x in (1, 2) and z > 0 or z in (1, 2) and x > 0}, (1, 1, 6): 'c', (1, 1, 1): 'c', (6, 1, 1): 'c'},
    'dashed': {**heights(lambda x, z: 1), **{(x, 0, z): 'm' for x in (0, 1, 3, 4, 6) for z in (2, 3, 4)}},
    'unbroken': {**heights(lambda x, z: 1), **{(x, 0, z): 'm' for x in range(7) for z in (2, 3, 4)}},
    'loop': {**heights(lambda x, z: 1), **{(x, 0, z): 'm' for x in range(7) for z in range(7) if 1.6 < math.hypot(x - 3, z - 3) < 3.4}},
    'open': {**heights(lambda x, z: 1), **{(x, 0, z): 'm' for x in range(7) for z in range(7) if 1.6 < math.hypot(x - 3, z - 3) < 3.4 and not (x > 3 and z > 2)}},
    'fade': {(x, y, z): 'egn'[min(2, max(0, int((x + (x * 7 + z * 5 + x * z) % 4 * .7 - 1) * 3 / 7)))] if y == h - 1 else 'e' for x in range(7) for z in range(7) for h in [max(1, round(bump(1.8, 8)(x - 3, z - 3)))] for y in range(h)},
    'blend': {**heights(lambda x, z: 1), **{(x, 0, z): 'esn'[min(2, max(0, int((x + (x * 5 + z * 3) % 3 * .8 - .8) * 3 / 7)))] for x in range(7) for z in (2, 3, 4)}},
    'mixed': {**heights(lambda x, z: 1), **{(x, 0, z): 'esn'[(x * 3 + z * 5 + x * z) % 3] for x in range(7) for z in (2, 3, 4)}},
    'sheet': {(x, round((6 - z) * .8), z): 'm' if z in (0, 6) else 's' for x in range(7) for z in range(7)},
    'hollow': opened(False), 'full': opened(True),
    'mask_auto': {**{(x, 0, z): 'm' for x in range(7) for z in range(7)}, **COTTAGE},
    'mask_floor_only': {(x, y, z): ('m' if y == h - 1 else 's') for x in range(7) for z in range(7) for h in [5 if x < 2 else 3 if x < 4 else 1] for y in range(h)},
    'mask_cliff_only': {(x, y, z): ('g' if y == h - 1 and x not in (1, 2, 3) else 'm') for x in range(7) for z in range(7) for h in [5 if x < 2 else 3 if x < 4 else 1] for y in range(h)},
    'mask_all_of_it': {**{(x, 0, z): 'm' for x in range(7) for z in range(7)}, **{p: 'm' for p in COTTAGE}},
    'pairs': {(x, y, z): ('s' if x < 3 else 'm') for x in (0, 1, 2, 4, 5, 6) for y in range(3) for z in (2, 3, 4)},
    'brim': {**heights(lambda x, z: 4 if min(x, z) < -2 else 2 if max(x, z) > 2 else 1), **{(x, 1, z): 'w' for x in range(1, 6) for z in range(1, 6)}},
    'dam': {**heights(lambda x, z: 4 if min(x, z) < -2 else 2 if max(x, z) > 2 else 1), **{(x, y, z): 'w' for x in range(1, 6) for z in range(1, 6) for y in (1, 2, 3)}, **{(x, y, z): 'c' for x in range(1, 7) for z in range(1, 7) for y in (2, 3) if max(x, z) == 6}},
}
known = re.findall(r'"(\w+)"', re.search(r'PICTURES = List.of\((.*?)\);', open(os.path.join(ROOT, 'src/main/java/runo/client/Modes.java')).read(), re.S)[1])
assert known == list(MODES), f'Modes.PICTURES must be {list(MODES)}'
sheet = Image.new('RGBA', (256, 384))
for i, at in enumerate(MODES.values()): sheet.paste(cubes(at), (i % 8 * 32, i // 8 * 32))
save(sheet, 'gui/modes')


# ---- the book as it is seen in the world: 128 x 64
def speck(im, box, amount, seed):
    r = random.Random(seed)
    for x in range(box[0], box[2]):
        for y in range(box[1], box[3]):
            p = im.getpixel((x, y))
            k = 1 + r.uniform(-amount, amount)
            im.putpixel((x, y), tuple(min(255, int(c * k)) for c in p[:3]) + (p[3],))


def book(name, leather, dark, trim, shine, gem='Mm'):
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
        d.ellipse([x0 + 5, 8, x0 + 14, 17], outline=C[gem[0]]); d.ellipse([x0 + 7, 10, x0 + 12, 15], fill=C[gem[1]]); d.rectangle([x0 + 9, 12, x0 + 10, 13], fill=C['k'])
        for px, py in ((x0 + 9, 6), (x0 + 10, 6), (x0 + 9, 19), (x0 + 10, 19), (x0 + 3, 12), (x0 + 3, 13), (x0 + 16, 12), (x0 + 16, 13)): im.putpixel((px, py), C[gem[0]])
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
book('apprentice_grimoire', 'b', C['n'], C['B'], C['B'], 'Aa')
book('grimoire_diamond', 'r', C['q'], C['v'], C['R'])
book('grimoire_netherite', (62, 50, 78, 255), (36, 28, 48, 255), (110, 100, 118, 255), (92, 76, 112, 255))
# What lights up in it, whatever the cover: the emblem, and the ink.
for name, gem in (('grimoire', 'Mm'), ('apprentice_grimoire', 'Aa')):
    lit = Image.new('RGBA', (128, 64))
    seen = Image.open(os.path.join(OUT, 'entity', name + '.png')).convert('RGBA')
    for x in range(98):
        for y in range(26):
            c = seen.getpixel((x, y))
            if x < 44 and c in (C[gem[0]], C[gem[1]]) or x >= 44 and c == (150, 112, 78, 255): lit.putpixel((x, y), C[gem[0]] if x < 44 else C[gem[1]])
    save(lit, 'entity/' + name + '_glow')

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
# the bookmark of the languages, 16 x 16: a small world
x, y = 430, 112
d.ellipse([x + 1, y + 1, x + 14, y + 14], fill=C['v'], outline=C['k'])
d.ellipse([x + 5, y + 1, x + 10, y + 14], outline=C['u']); d.line([(x + 2, y + 7), (x + 13, y + 7)], fill=C['u']); d.line([(x + 3, y + 4), (x + 12, y + 4)], fill=C['u']); d.line([(x + 3, y + 11), (x + 12, y + 11)], fill=C['u'])
d.ellipse([x + 1, y + 1, x + 14, y + 14], outline=C['k'])
for px, py in ((4, 3), (5, 3), (4, 4)): gui.putpixel((x + px, y + py), C['W'])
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
# ---- what the hands do, for the lines beside the view: 128 x 32. The mouse is 11 x 12, whole and then one lit button at a time, resting and pressed
MOUSE = '..#######..,.#lll#rrr#.,#lll###rrr#,#lll#w#rrr#,#lll#w#rrr#,#lll###rrr#,###########,#bbbbbbbbb#,#bbbbbbbbb#,#bbbbbbbbb#,.#bbbbbbb#.,..#######..'.split(',')
# held, dragged, pulled up, pushed down, and the wheel: up and down. White, for the game gives them their colour
SIGNS = ['..###..,.#.#.#.,#..#..#,#..##.#,#.....#,.#...#.,..###..', '.......,....#..,....##.,#######,....##.,....#..,.......', '...#...,..###..,.#####.,...#...,...#...,...#...,...#...',
         '...#...,...#...,...#...,...#...,.#####.,..###..,...#...', '...#...,..###..,.#####.,.......,.......,.......,.......', '.......,.......,.......,.......,.#####.,..###..,...#...']
# where: on a point, on the line, on its last point, on the first one, beside them all, on what is drawn. 9 x 9
SPOTS = ['....o....,...oMo...,..oMWMo..,...oMo...,....o....,....P....,....P....,...PPP...,.........', '.........,....o....,...oMo...,PPoMWMoPP,...oMo...,....o....,.........,.........,.........',
         '....o....,...oMo...,..oMWMo..,...oMo...,....o....,.MMM.MMM.,M.......M,M.......M,.MMMMMMM.', '..PPPPP..,.P.....P.,P...o...P,P..oMo..P,P.oMWMo..,P..oMo...,....o..P.,......PPP,.......P.',
         '.PP.PP.PP,P.......P,P.......P,....P....,P..PPP..P,P...P...P,.........,P.......P,PP.PP.PP.', 'vvvvvvvvv,v.......v,v.VVVVV.v,v.VVVVV.v,v.VVVVV.v,v.VVVVV.v,v.VVVVV.v,v.......v,vvvvvvvvv']


def dots(im, x, y, rows, ink):
    for j, row in enumerate(rows):
        for i, ch in enumerate(row):
            if ink.get(ch): im.putpixel((x + i, y + j), ink[ch])


keys = Image.new('RGBA', (128, 32))
dots(keys, 0, 0, MOUSE, {'#': C['P'], 'l': C['n'], 'r': C['n'], 'b': C['n'], 'w': C['B']})
for i, lit in enumerate('lrw'):
    for k, warm in enumerate((C['m'], C['W'])):
        if lit == 'w':
            for px in range(3):
                for py in range(4): keys.putpixel((12 * (3 + 3 * k) + 4 + px, 2 + py), warm)
        else: dots(keys, 12 * (1 + i + 3 * k), 0, MOUSE, {lit: warm})
for i, sign in enumerate(SIGNS): dots(keys, i * 8, 14, sign.split(','), {'#': (255, 255, 255, 255)})
for i, spot in enumerate(SPOTS): dots(keys, i * 10, 22, spot.split(','), C)
save(keys, 'gui/keys')
bg = ramp(noise(16, 16, 4, 41) * .5 + noise(16, 16, 8, 42) * .5, ['q', 'q', 'r', 'r', 'r'])
save(bg, 'gui/advancements')
print('ok')
