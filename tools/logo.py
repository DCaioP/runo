#!/usr/bin/env python3
"""Draws the project logo: the grimoire over land in layers, with the contour lines the Plumb lights up.

    python3 tools/logo.py    writes art/logo.png (400 x 400, for the mod sites) and src/main/resources/telurica.png
"""
import math
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parent.parent
N = 50  # the scene is drawn small and enlarged eight times, so that its pixels match the book's

SKY = [(38, 28, 58), (58, 38, 74), (92, 54, 82), (142, 78, 78), (196, 116, 74)]
LAND = [((74, 118, 62), (96, 70, 48)), ((56, 98, 58), (80, 58, 44)), ((40, 76, 54), (62, 46, 40))]
GOLD = (255, 206, 92)


def hill(x, k):
    a = [6 * math.sin(x / 9 + 1.2) + 3 * math.sin(x / 4.1), 5 * math.sin(x / 11 + 3.4) + 2 * math.sin(x / 5.3 + 1), 4 * math.sin(x / 8 + 5) + 2 * math.sin(x / 3.7)][k]
    return round([27, 34, 42][k] - a * 0.7)


def scene():
    im = Image.new('RGBA', (N, N))
    px = im.load()
    for y in range(N):
        for x in range(N):
            t = min(len(SKY) - 1.001, y / 30 * (len(SKY) - 1))
            t += 0.25 if (x + y) % 2 else -0.25  # dithered, as a small palette would
            px[x, y] = SKY[max(0, min(len(SKY) - 1, int(round(t))))] + (255,)
    for k, (grass, dirt) in enumerate(LAND):
        for x in range(N):
            top = hill(x, k)
            for y in range(max(0, top), N):
                c = grass if y - top < 2 else dirt
                if y - top >= 2 and (x * 7 + y * 13) % 11 == 0: c = tuple(max(0, v - 12) for v in c)
                px[x, y] = c + (255,)
            px[x, max(0, top)] = GOLD + (255,)  # contour line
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
    big.convert('RGB').resize((200, 200), Image.LANCZOS).save(ROOT / 'src/main/resources/telurica.png', optimize=True)


main()
