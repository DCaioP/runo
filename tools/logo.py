#!/usr/bin/env python3
"""Draws the project logo: the grimoire over land in layers, with the contour lines the Plumb lights up.

    python3 tools/logo.py    writes art/logo.png (400 x 400, for the mod sites), src/main/resources/runo.png and art/logo.gif, the one that moves
"""
import math
import random
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

from readme import gif

ROOT = Path(__file__).resolve().parent.parent
N = 50  # the scene is drawn small and enlarged eight times, so that its pixels match the book's

SKY = [(38, 28, 58), (58, 38, 74), (92, 54, 82), (142, 78, 78), (196, 116, 74)]
LAND = [((74, 118, 62), (96, 70, 48)), ((56, 98, 58), (80, 58, 44)), ((40, 76, 54), (62, 46, 40))]
GOLD, PALE = (255, 206, 92), (255, 243, 196)
EDGE = (34, 16, 22)
ROUND = 60  # pictures in the one that moves, 7 hundredths of a second each


def wave(turns): return math.sin(turns * math.tau)


def hill(x, k, u=0.0):
    """`u` is how far through the round it is: the land breathes, and is itself again at the end."""
    s = 1.1 * wave(u + k / 3) - 1.1 * wave(k / 3)
    a = [6 * math.sin(x / 9 + 1.2 + s * .3) + 3 * math.sin(x / 4.1 - s * .5), 5 * math.sin(x / 11 + 3.4 + s * .4) + 2 * math.sin(x / 5.3 + 1 - s * .6), 4 * math.sin(x / 8 + 5 + s * .4) + 2 * math.sin(x / 3.7 - s * .6)][k]
    return round([27, 34, 42][k] - a * 0.7)


def scene(u=0.0, moves=False):
    im = Image.new('RGBA', (N, N))
    px = im.load()
    for y in range(N):
        for x in range(N):
            t = min(len(SKY) - 1.001, y / 30 * (len(SKY) - 1))
            t += 0.25 if (x + y) % 2 else -0.25  # dithered, as a small palette would
            px[x, y] = SKY[max(0, min(len(SKY) - 1, int(round(t))))] + (255,)
    for k, (grass, dirt) in enumerate(LAND):
        for x in range(N):
            top = hill(x, k, u)
            for y in range(max(0, top), N):
                c = grass if y - top < 2 else dirt
                if y - top >= 2 and (x * 7 + y * 13) % 11 == 0: c = tuple(max(0, v - 12) for v in c)
                px[x, y] = c + (255,)
            run = (x / N + (u if k % 2 else -u) + k / 3) % 1  # contour line, and the light that runs along it
            px[x, max(0, top)] = (PALE if moves and run < 0.14 else GOLD) + (255,)
    return im


def main():
    big = scene().resize((400, 400), Image.NEAREST)
    book = Image.open(ROOT / 'art/grimorio.png').convert('RGBA')
    side = 16 * 17
    book = book.resize((side, side), Image.NEAREST)
    at = ((400 - side) // 2, (400 - side) // 2)
    mask = Image.new('L', (400, 400))
    mask.paste(book.getchannel('A'), at)
    for blur, strength in ((34, 0.95), (12, 0.8)):  # its light on the land
        glow = Image.new('RGBA', (400, 400), GOLD + (0,))
        glow.putalpha(mask.filter(ImageFilter.GaussianBlur(blur)).point(lambda v: int(v * strength)))
        big.alpha_composite(glow)
    edge = Image.new('RGBA', (400, 400), (34, 16, 22, 0))
    edge.putalpha(mask.filter(ImageFilter.MaxFilter(13)))
    big.alpha_composite(edge)
    big.alpha_composite(book, at)
    d = ImageDraw.Draw(big)
    d.rectangle((0, 0, 399, 399), outline=(34, 16, 22), width=8)
    big.convert('RGB').save(ROOT / 'art/logo.png', optimize=True)
    big.convert('RGB').resize((200, 200), Image.LANCZOS).save(ROOT / 'src/main/resources/runo.png', optimize=True)



def moving():
    """The same picture, alive: the land breathes, the book floats, its emblem beats, and light rises from it. Nothing flashes."""
    book = Image.open(ROOT / 'art/grimorio.png').convert('RGBA')
    look = np.asarray(book)
    gem = {(x, y) for y in range(16) for x in range(16) if look[y, x, 3] and tuple(look[y, x, :3]) in (GOLD[:1] + (208, 92), (255, 208, 92), PALE)}
    side, frames = 17, []
    r = random.Random(4)
    motes = [(r.randrange(4, N - 4), r.random(), r.random(), 1 + (i % 2)) for i in range(16)]
    y, x = np.mgrid[0:N, 0:N]
    for f in range(ROUND):
        u = f / ROUND
        land = np.asarray(scene(u, True).convert('RGB'), dtype=np.float32)
        far = np.maximum(np.abs(x + .5 - N / 2), np.abs(y + .5 - N / 2 - .5 * wave(u))) - 15 + 2 * np.hypot(x + .5 - N / 2, y + .5 - N / 2) / N
        k = np.clip(1 - far / (9 + 1.4 * wave(u * 2)), 0, 1) ** 1.5 * .8
        k = (np.floor(k * 6 + np.where((x + y) % 2, .35, -.05)) / 6).clip(0, 1)[..., None]  # in steps, as everything else here
        land = land * (1 - k) + np.array(GOLD) * k
        for mx, at, sway, many in motes:
            c = (u * many + at) % 1
            my, sx = int(N - 4 - c * (N + 2)), int(mx + 1.6 * wave(c + sway))
            if 1 <= my < N - 1 and 1 <= sx < N - 1 and c < .95: land[my, sx] = PALE if c < .6 else GOLD
        big = Image.fromarray(land.astype(np.uint8)).resize((400, 400), Image.NEAREST).convert('RGBA')
        lit = book.copy()
        beat = .5 + .5 * wave(u * 2 - .25)
        for gx, gy in gem:
            d = max(abs(gx - 7), abs(gy - 7)) / 4
            q = max(0, 1 - abs(d - beat * 1.3) * 2)
            c = look[gy, gx, :3]
            lit.putpixel((gx, gy), tuple(int(v + (w - v) * q * .8) for v, w in zip(c, (255, 252, 232))) + (255,))
        glint = u * 3.2 - .6  # a light that slides over the leather once a round
        for gy in range(16):
            for gx in range(16):
                if look[gy, gx, 3] and look[gy, gx, :3].sum() > 130 and abs((gx + gy) / 30 - glint) < .05: lit.putpixel((gx, gy), tuple(int(v + (255 - v) * .35) for v in lit.getpixel((gx, gy))[:3]) + (255,))
        large = lit.resize((16 * side, 16 * side), Image.NEAREST)
        at = ((400 - 16 * side) // 2, (400 - 16 * side) // 2 + round(1.5 * wave(u)) * 4)
        mask = Image.new('L', (400, 400))
        mask.paste(large.getchannel('A'), at)
        edge = Image.new('RGBA', (400, 400), EDGE + (0,))
        edge.putalpha(mask.filter(ImageFilter.MaxFilter(13)))
        big.alpha_composite(edge)
        big.alpha_composite(large, at)
        ImageDraw.Draw(big).rectangle((0, 0, 399, 399), outline=EDGE, width=8)
        frames.append(np.asarray(big.convert('RGB')))
    return gif(ROOT / 'art/logo.gif', frames, 7, 95)


if __name__ == '__main__':
    main()
    print(f'logo.gif {moving() / 1024:.0f} KB')
