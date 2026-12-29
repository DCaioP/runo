#!/usr/bin/env python3
"""The sounds and the music of the mod: the scores. tools/orchestra.py has the instruments. Writes assets/runo/sounds/*.ogg.

  python3 tools/sound.py                 all of them
  python3 tools/sound.py finish open     only those
  python3 tools/sound.py --wav DIR ...   also leaves WAV files there, to look at or listen to
  JOBS=4 python3 tools/sound.py ...      no more than four at the same time

Everything is in D, and what sounds over something else keeps to five notes that fit any chord used here (D E G A C). The name of the mod has four notes, one
for each letter: A D E A. The order to work plays the first two; the end of it, the whole name, over the three chords that open the sky: B flat, C, D.
While the land is made there is music, in three layers that turn round together: the ground, the pulse and the glory. How far the work is decides which are heard.
There are five of them, the march, the dance, the procession, the chase and the morning, and no work has the one of the last two.

What happens to whoever is playing is heard wide, in both ears (name_wide.ogg). What happens in the world is a single point in it, and the game only knows
how to place a sound with one channel (name.ogg)."""
import os, subprocess, sys, zlib
from concurrent.futures import ProcessPoolExecutor
import numpy as np
import orchestra as O
from orchestra import (A_TIMPANI, D_DIDGERIDOO, D_DRUM, D_GONG, D_TIMPANI, D_TOM, FALL, HILL, SR, STAB, SWELL, Score, band, breath, bump, choir, deep, ease, fir, keys, lean, lift, limit, loud, slide, wind)

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'runo', 'sounds')
NAME = 'A4 D5 E5 A5'  # R U N O
FIVE = 'D4 E4 G4 A4 C5 D5 E5 G5 A5 C6 D6 E6 G6 A6'.split()


def up(a, b): return ' '.join(FIVE[a:b])
def down(a, b): return ' '.join(FIVE[a:b][::-1])


# ---- what the big moments are built from

def blow(s, at, size=1.0, far=.4):
    """The ground is struck: drums, stone, a gong behind, and what is only felt."""
    s.hit('drum', at, .95 * size, D_DRUM, far=far * .5).hit('timpani D', at, .5 * size, D_TIMPANI / 2, far=far).hit('tom low', at + .004, .42 * size, D_TOM, far=far)
    s.hit('slam', at, .34 * size, .7, far=far, high=2600).hit('gong warm', at, .34 * size, D_GONG / 2, 3.5, far=far)
    return s.add(deep(120, 36.7, 1.3, 2, .05), at, .5 * size, far=.1)


def tutti(s, at, sec, low, mid, high, size=1.0, curve=STAB, attack=.03, brass=1.0, release=.4):
    """Everybody. `low` for basses and tuba, `mid` for cellos, trombones and horns, `high` for violas and violins."""
    s.play('bass', low, at, sec, .75 * size, attack, release, curve, far=.35).play('cellos', low.replace('1', '2'), at, sec, .55 * size, attack, release, curve, .25)
    s.play('cellos', mid, at, sec, .6 * size, attack, release, curve, .3, wide=.2).play('violas', mid.replace('3', '4'), at, sec, .4 * size, attack, release, curve, .1, wide=.3)
    s.play('violins', high, at, sec, .62 * size, attack, release, curve, -.35, wide=.25).play('violins trem', high, at, sec, .3 * size, attack, release, curve, -.3, wide=.4)
    if brass:
        s.play('tuba', low, at, sec, .5 * size * brass, attack, release, curve, .3, .4).play('trombones', mid, at, sec, .62 * size * brass, attack, release, curve, .35, .4, wide=.15)
        s.play('horns', mid, at, sec, .55 * size * brass, attack, release, curve, -.3, .6, wide=.15)
    return s


def theme(s, notes, size=1.0, who='horns', pan=-.15, far=.55):
    """A melody: [(note, when, how long)]."""
    for n, at, sec in notes: s.play(who, n, at, sec, size, .035, min(.3, sec * .4), lambda k: .82 + .18 * np.cos(np.pi * k), pan, far, start=.08, loose=.004)
    return s


# ---- the grimoire

def open_():
    """Leather, leaves, and a breath of the whole orchestra, as if it had been waiting inside."""
    s = Score(3.0)
    s.hit('strap', 0, .5, far=.2).hit('latch', .02, .14, .8, far=.3).hit('cover soft', .06, .8, .8, far=.2).hit('book opens', .09, .62, .95, pan=-.15, far=.25).hit('leaves', .22, .3, 1.05, pan=.25)
    s.hit('drum soft', .08, .4, D_DRUM, .9).add(wind(1.0, 300, 1800, .9, .4), .02, .22, far=.6)
    s.run('harp', up(0, 8), .08, .042, .42, 1.8, wide=.6, far=.6, up=.05)
    s.play('violas', 'D4 A4', .05, 2.0, .42, .35, .9, HILL, .3).play('violins', 'E5 A5', .12, 2.1, .36, .4, .9, HILL, -.4, wide=.2).play('violins trem', 'D5', .12, 1.7, .2, .3, .7, HILL, -.2)
    s.play('cellos', 'D3 A3', .03, 2.0, .42, .25, .9, HILL, .2).play('horns', 'D3 A3', .1, 1.6, .3, .3, .8, HILL, -.2, .7)
    s.hit('chimes up', .16, .3, 1, 2.2, .2, .6).play('vibes', 'A5', .2, 2.2, .16, .3, .9, None, .4, .8)
    return s.out(2.6, .6)


def close():
    s, at = Score(2.4), .33
    s.hit('leaves', 0, .55, 1.1, .4).hit('book opens', .02, .3, 1.25, .35, -.2)
    s.run('harp', down(2, 9), 0, .036, .34, .8, wide=-.5, far=.5)
    s.play('violins trem', 'D5 A5', 0, at + .03, .3, .05, .05, SWELL, -.3).play('cellos trem', 'D3', 0, at + .03, .34, .05, .05, SWELL, .3)
    s.hit('cover', at, .95, .72, far=.4).hit('book lies', at + .01, .7, .8, far=.3).hit('drum soft', at, .8, D_DRUM, 1.3).hit('frame', at, .4, .9, 1.0, far=.5).hit('strap', at + .1, .3, .9)
    s.play('cellos short', 'D2 D3', at, .9, .5, .005, .4, start=0).play('bass', 'D2', at, 1.4, .4, .02, .9, FALL).hit('gong soft', at, .22, D_GONG / 2, 1.6, far=.6)
    return s.hush(at, .05, .25).out(2.0, .55)


def float_():
    """It leaves the hand."""
    s = Score(2.8)
    s.hit('cloth', 0, .4, 1.1, far=.3).hit('air', 0, .3, .7, 1.2, -.3, .5, high=6000).add(wind(1.7, 220, 1500, .8, .4), 0, .34, far=.6)
    s.play('violas', 'A3 D4', 0, 2.0, .4, .5, .9, HILL, .3).play('violins', 'A4 E5', .1, 2.2, .4, .5, 1.0, HILL, -.3, wide=.2).play('flute', 'D5', .12, 1.0, .26, .12, .5, HILL, .15, .8).play('flute', 'A5', .62, 1.5, .28, .16, .9, HILL, .25, .8)
    s.run('harp', 'D4 A4 D5 E5 A5 D6', .1, .085, .3, 1.8, wide=.7, far=.7).hit('chimes slowly', .1, .24, 1, 2.0, -.3, .7, start=2.2).hit('drum soft', 0, .3, D_DRUM, 1.2)
    return s.out(2.8, .65)


def rise():
    """A plume takes somebody's weight: two beats of a wing, and strings that go up with them."""
    s, n = Score(2.6), TAKE % 3
    for i, at in enumerate((0, .21)): s.hit('cloth', at, .5 - .14 * i, .8 + .1 * i, pan=.25 - .5 * i, far=.3).add(wind(.34, 240, 900, .8, .35), at, .44 - .1 * i, far=.4)
    s.hit('air', .02, .26, .75, 1.2, -.2, .5, high=6000).add(wind(1.3, 300, 1900, .8, .45), .05, .28, far=.6).hit('drum soft', 0, .4, D_DRUM, 1.0)
    s.run('harp', (up(2, 8), 'D4 A4 D5 E5 A5', 'E4 G4 A4 D5 E5 A5')[n], .06, .055, .34, 1.5, wide=.6, far=.6, up=.05).hit('chimes up', .12, .16, 1, 1.6, .3, .7)
    s.play('violas', 'D4 A4', .04, 1.4, .36, .25, .8, HILL, .3).play('violins', ('E5 A5', 'D5 A5', 'A4 E5')[n], .1, 1.5, .34, .3, .9, HILL, -.3, wide=.2).play('flute', ('A5', 'E5', 'D5')[n], .3, 1.0, .22, .1, .6, HILL, .2, .8)
    return s.out(2.2, .6)


def alight():
    """And the feet are back on the ground."""
    s, at, n = Score(2.2), .16, TAKE % 3
    s.hit('cloth', 0, .4, .9, far=.3).add(wind(.6, 900, 260, .8, .3), 0, .36, far=.5).hit('step', at, .5, .75).hit('drum soft', at, .5, D_DRUM, .9).hit('leaves', at + .02, .15, 1.0, far=.4)
    s.run('harp', (down(2, 6), 'A4 E4 D4', 'C5 A4 G4 D4')[n], .02, .07, .3, 1.2, wide=-.5, far=.6).play('cellos', 'D3 A3', at, 1.2, .34, .06, .8, FALL, .2).play('violas', 'A4', at, 1.1, .24, .08, .8, FALL, -.2)
    return s.out(1.9, .55)


def aloft():
    """The air going by, six seconds that turn round. No note in it: it goes under everything else."""
    s = Score(6, True)
    x = breath(7.2, lambda t, f: (.8 + .2 * np.sin(O.TAU * t / 3)) * bump(f, 380 + 110 * np.sin(O.TAU * t / 6), 1.1))
    return s.add(lift(x, 7.2, 1.2, 1.2), 0, .6, far=.3).out(1.4, .3)


def page():
    s = Score(.8)
    s.hit('leaf', 0, .85, O.R.uniform(.9, 1.12), pan=O.R.uniform(-.2, .2), far=.25).hit('paper', .03, .22, O.R.uniform(.95, 1.2), far=.3).hit('frame tap', .0, .1, .9, .3)
    return s.out(.8, .4)


def leaf(way):
    """The leaf of light on the screen: it passes from one ear to the other, as the eyes see it."""
    s = Score(2.0)
    x = Score(.9).hit('leaves', 0, .8, .95).hit('leaf', .12, .5, .9).add(wind(.6, 700, 3000, .8, .5), 0, .28).out(.6, .2)
    p = .5 + way * .42 * np.cos(np.pi * ease(np.arange(len(x)) / (.6 * SR)))
    s.add(np.stack([x.mean(1) * np.sqrt(1 - p), x.mean(1) * np.sqrt(p)], 1) * 1.4, 0, .8, far=.3)
    s.run('harp', (up if way > 0 else down)(3, 8), .05, .06, .24, 1.2, wide=-.6 * way, far=.7).play('violins trem', 'A5', .02, .9, .1, .2, .5, HILL, -.3 * way, .7)
    s.hit('bell tree', .15, .07, 1, 1.2, .4 * way, .8).hit('drum soft', .0, .16, D_DRUM, .7)
    return s.out(2.0, .6)


def awaken():
    """5.5 s on the screen: light gathers, bursts at 2.09, the book opens until 3.2 and its pages turn until 4.7."""
    s, at = Score(9.0), 2.09
    for i, b in enumerate((0, .16, .72, .88, 1.30, 1.44, 1.72, 1.84)): s.hit('drum soft', b, (.34, .2)[i % 2] * (1 + b * .6), D_DRUM, 1.0, far=.4)  # its heart
    s.play('cellos trem', 'D2 A2', 0, at, .55, .4, .05, SWELL, .25).play('violas', 'D4 F4', .3, at - .3, .4, .4, .05, SWELL, .1).play('violins trem', 'A4 D5 E5', .3, at - .3, .5, .4, .05, SWELL, -.3, wide=.4).play('horns', 'D3 A3', .9, at - .9, .5, .3, .05, SWELL, -.2)
    s.rise('cymbal grows', at, 1.9, .5).rise('drum grows', at, 2.0, .5, D_DRUM).hit('gong scraped', .05, .22, D_GONG, 2.0, .3, .7).hit('cymbal bowed', .1, .16, 1, 2.2, -.4, .7).add(wind(2.05, 200, 2800, .8, .95), 0, .3, far=.5)
    s.hit('timpani roll', .9, .3, D_TIMPANI / 2 * 146.8 / 141.4 * 142.8 / 146.8, 1.3, far=.4)
    s.back(O.held('glasses', 86, 2.0), at, .16, .3, .8)
    blow(s, at, 1.0).hit('crash', at, .42, .9, 4, far=.5).hit('gong', at, .3, D_GONG, 5, far=.5).hit('thunder', at - .7, .3, .8, 4.5, high=900)
    tutti(s, at, 2.7, 'D1 D2', 'A2 D3 A3', 'D5 E5 A5', .85, lambda k: .5 + .5 * np.exp(-k * 5) - .15 * k, release=1.0)
    tutti(s, at + 2.6, 3.6, 'D2', 'A2 D3 F#3', 'A4 D5 F#5', .55, HILL, .8, .6, 1.8)
    theme(s, [('A3', at + .3, .36), ('D4', at + .62, .36), ('E4', at + .94, .5), ('A4', at + 1.42, 2.2)], .85)
    theme(s, [('A4', at + .3, .36), ('D5', at + .62, .36), ('E5', at + .94, .5), ('A5', at + 1.42, 2.6)], .5, 'violins', -.35)
    for n, d in zip(NAME.split(), (.30, .62, .94, 1.42)): s.run('harp', n, at + d, 0, .5, 3, far=.6).hit('timpani A' if n[0] == 'A' else 'timpani D', at + d, .28, (A_TIMPANI if n[0] == 'A' else D_TIMPANI / 1), 1.5, far=.5)
    s.add(choir(keys('D3 A3 D4 A4 E5'), 5.2, .25, 3.0, 'oa'), at, .5, far=.9)
    for i in range(6): s.hit('leaves', at + .25 + .37 * i, .34, O.R.uniform(.9, 1.1), pan=.5 * (-1) ** i, far=.4)
    s.hit('chimes up', at + .08, .3, 1, 4, .3, .7).hit('chimes slowly', at + 1.6, .22, 1, 4, -.3, .7).run('harp', 'D4 F#4 A4 D5 F#5 A5 D6', at + 2.7, .07, .34, 3, far=.7).play('flute', 'F#5', at + 2.9, 2.2, .2, .4, 1.3, HILL, .3, .9)
    return s.hush(at, .10).out(3.8, .62, drive=.35)


TAKE = 0  # which of the recordings of one sound is being made

# What each rune is made of, without a note: under every one of its voices.
GRAIN = {
    'plain': lambda s: s.hit('slab', 0, .5, O.R.uniform(.85, 1.05), far=.3).hit('frame', 0, .4, 1, .8),
    'wind': lambda s: s.hit('air', 0, .3, O.R.uniform(.8, 1.1), .7, -.3, .5).add(wind(.8, O.R.uniform(500, 900), 3000, .8, .35), 0, .4, far=.5),
    'slope': lambda s: s.hit('pebbles', 0, .34, .85, far=.3).hit('frame', .02, .2, 1.1, .6),
    'sprout': lambda s: s.hit('tom low soft', 0, .6, D_TOM).hit('stones', .02, .26, .8, .6, high=5000),
    'well': lambda s: s.hit('tom low', 0, .6, D_TOM * .8).hit('drum soft', .05, .5, D_DRUM, 1.0).hit('stones fall', .04, .24, .7, .8, high=3500),
    'moss': lambda s: s.hit('cloth', 0, .4, 1.3, far=.3).hit('leaves', .02, .3, 1.3, .5, .3).hit('log high', .0, .2, 1, .5),
    'river': lambda s: s.hit('sea', 0, .5, 1.3, 1.5, -.2, .5, start=O.R.uniform(1, 4)),
    'mountain': lambda s: s.hit('drum', 0, .8, D_DRUM, 1.4).hit('slam', 0, .3, .75, high=2500).hit('stones fall', .03, .4, .75, 1.0, .2, high=5000),
    'pebble': lambda s: s.hit('pebbles', 0, .42, O.R.uniform(.7, .9), .9, -.15, .3).hit('stones', .16, .2, 1.25, .5, .25, high=6000),
    'chip': lambda s: s.hit('chop', 0, .34, O.R.uniform(1.05, 1.25), .3, -.1, .3).hit('anvil soft', .0, .12, O.R.uniform(1.5, 1.7), .4, .2, .4).hit('stones fall', .06, .36, O.R.uniform(1, 1.2), .8, -.2, .3, high=6500),
    'plate': lambda s: s.hit('slab', 0, .4, O.R.uniform(.9, 1.05), .4, -.1, .3).hit('log high', .01, .2, O.R.uniform(.8, .95), .4, .2, .3).hit('drum soft', 0, .3, D_DRUM, .9, far=.5),
    'compass': lambda s: s.hit('click', 0, .34, O.R.uniform(.9, 1.1), .3).hit('anvil soft', .02, .16, 1.3, .5, .2, .4).hit('slab', .12, .3, O.R.uniform(1, 1.2), .6, -.2, .3),
    'trail': lambda s: s.hit('stones', 0, .3, O.R.uniform(.9, 1.1), .3, -.15, .3).hit('stones', .22, .24, O.R.uniform(1, 1.2), .3, .15, .3),
    'seed': lambda s: s.hit('pebbles', 0, .26, O.R.uniform(1.4, 1.6), .3, -.2, .3).hit('pebbles', .13, .2, O.R.uniform(1.5, 1.8), .3, .2, .3).hit('leaves', .05, .26, 1.3, .5, .2),
    'rain': lambda s: s.add(wind(1.1, 5200, O.R.uniform(3400, 4200), .9, .25), 0, .3, far=.4).hit('pebbles', .02, .14, O.R.uniform(1.8, 2), .4, .2, .5, high=9000).hit('drum soft', 0, .34, D_DRUM * .75, 1.2, far=.6),
    'tide': lambda s: s.hit('sea', 0, .5, O.R.uniform(.75, .9), 1.7, .1, .5, start=O.R.uniform(1, 5)).hit('drum soft', .02, .34, D_DRUM * .75, 1.3, far=.6),
    'reap': lambda s: s.hit('whip', 0, .2, O.R.uniform(.6, .75), .4, -.2, .3).add(wind(.4, 900, O.R.uniform(3200, 4200), .8, .3), 0, .3, far=.4).hit('leaves', .1, .36, O.R.uniform(.95, 1.15), .5, .25),
}
# And who sings over it, from the third recording on: whoever draws for an hour does not hear the same harp for an hour.
SINGERS = [
    lambda s: s.play('glasses', 'A5', .02, 1.2, .24, .1, .8, HILL, .3, .8).play('vibes', 'A4', 0, 1.2, .32, .05, .8, FALL, -.2, .7),
    lambda s: s.run('violins short', 'A4 E5 A5', 0, .075, .46, .5, wide=.4).run('cellos short', 'A3', 0, 0, .5, .5).run('tree', 'A6', .1, 0, .12, .6, far=.8),
    lambda s: s.play('flute', 'A4', 0, .95, .36, .04, .6, FALL, .15, .7).play('violas', 'A3', .02, 1.1, .3, .06, .7, FALL, -.2),
    lambda s: s.play('horns', 'A3', .02, 1.0, .34, .05, .7, FALL, -.2, .7).play('cellos', 'A3', 0, 1.0, .4, .04, .7, FALL, .2).run('harp', 'A3 E4 A4', 0, .06, .3, 1.2, far=.6),
]


def voice(rune):
    if TAKE < 2: return stroke(rune)
    s = GRAIN[rune](Score(1.9))
    return SINGERS[TAKE - 2](s).out(1.8, .5)


def brush(rune):
    """The hand goes on: only what it touches, short and without a note. The game adds the notes, now and then."""
    s, r = Score(.8), O.R
    p, side = r.uniform(.85, 1.15), r.uniform(-.35, .35)
    if rune == 'plain': s.hit('slab', 0, .4, p, .3, side, .3).hit('frame tap', .02, .2, p, .3)
    elif rune == 'wind': s.hit('air', 0, .26, p, .4, side, .5).add(wind(.42, 700 * p, 2400 * p, .8, .4), 0, .4, side, far=.5)
    elif rune == 'moss': s.hit(('cloth', 'leaves')[TAKE % 2], 0, .4, 1.25 * p, .35, side, .3).hit('log high', .03, .1, p, .25)
    elif rune == 'pebble': s.hit(('pebbles', 'stones', 'pebbles')[TAKE % 3], 0, .4, 1.05 * p, .4, side, .3, high=7000).hit('stone', .05, .14, 1.2 * p, .3, -side)
    elif rune == 'plate': s.hit('slab', 0, .3, 1.05 * p, .3, side, .3).hit('leaves', .04, .3, 1.15 * p, .4, -side, .3).hit('log high', .02, .12, .9 * p, .3, side, .4)  # a stamp, and leaves that open
    elif rune == 'chip': s.hit('chop', 0, .34, 1.15 * p, .25, side, .3).hit(('pebbles', 'stones', 'stones fall')[TAKE % 3], .05, .26, 1.2 * p, .4, -side, .3, high=7500).hit('anvil soft', 0, .06, 1.6 * p, .3, side, .5)  # the point, and what it breaks off
    elif rune == 'seed': s.hit('pebbles', 0, .24, 1.6 * p, .22, side, .3).hit('pebbles', .09, .16, 1.8 * p, .2, -side, .3).hit('leaves', .02, .2, 1.3 * p, .3, side, .4)  # a rattle
    elif rune == 'rain': s.add(wind(.6, 5600 * p, 4200 * p, .9, .4), 0, .22, side, far=.4).hit('pebbles', .03, .10, 1.95 * p, .3, -side, .5, high=9000).hit('gem', .12 * p, .05, 1.5 * p, .3, side, .6)  # falling on leaves and stone
    elif rune == 'reap': s.add(wind(.26, 1100 * p, 3800 * p, .8, .35), 0, .26, side, far=.4).hit('leaves', .07, .34, p, .35, -side, .3).hit(('log high', 'whip', 'cloth')[TAKE % 3], .06, .1, 1.1 * p, .25)  # through the stalks
    else: s.hit('paper', 0, .3, .8 * p, .35, side, .3).hit('leaf', .02, .3, 1.1 * p, .35, -side, .4)
    return s.out(.75, .35)


def tones(who):
    """One note, by somebody else each time: for the tune of a hand that goes on, and of the blocks that settle."""
    s = Score(1.6)
    if who == 'glass': s.play('glasses', 'A5', .01, 1.1, .3, .05, .7, FALL, .2, .7).play('vibes', 'A4', 0, 1.0, .22, .03, .7, FALL, -.2, .7).run('tree', 'A6', 0, 0, .1, .5, far=.8)
    elif who == 'pluck': s.run('violins short', 'A4', 0, 0, .6, .4).run('cellos short', 'A3', 0, 0, .5, .4).hit('frame tap', 0, .16, 1.1, .3)
    elif who == 'flute': s.play('flute', 'A4', 0, .8, .5, .025, .5, FALL, .1, .6).run('harp', 'A3', 0, 0, .2, .9, far=.5)
    elif who == 'harp': s.run('harp', 'A4', 0, 0, .6, 1.3, far=.5).run('harp', 'A3', .01, 0, .24, 1.2, far=.5)
    else: s.play('violas', 'A4', 0, .8, .4, .03, .5, FALL, -.2, .5).play('cellos', 'A3', 0, .8, .34, .03, .5, FALL, .2, .5).hit('log high', 0, .16, .94, .4)
    return s.out(1.4, .5)


def stroke(rune=None):
    """A stroke of a rune, and each rune has the voice of what it does. The game plays it higher at each one that follows, so it has to be right at any height."""
    s, r = Score(1.9), O.R
    if rune == 'plain':  # a slab laid level
        s.hit('slab', 0, .55, .9, far=.3).hit('frame', .0, .42, 1, .8).play('cellos short', 'A2 A3', .005, .9, .55, .004, .4, start=0).play('violas', 'A4 D5', .02, 1.2, .3, .05, .8, FALL, -.2)
    elif rune == 'wind':
        s.hit('air', 0, .3, .9, .7, -.3, .5).add(wind(.8, 700, 3200, .8, .35), 0, .4, far=.5).play('flute', 'A4', .02, 1.1, .5, .05, .7, FALL, .1, .8, start=.3).play('violins', 'A5', .06, 1.2, .16, .15, .7, HILL, -.4)
    elif rune == 'slope':
        s.hit('pebbles', 0, .3, .85, far=.3).run('harp', 'D4 E4 A4', 0, .055, .5, 1.4, far=.5, up=.15).play('psaltery', 'A5', .1, 1.2, .22, .12, .7, HILL, .2, .8).play('violas', 'A4', .08, 1.0, .3, .05, .6, FALL, -.2)
    elif rune == 'sprout':  # the ground rises
        s.hit('tom low soft', 0, .6, D_TOM).hit('stones', .02, .26, .8, .6, high=5000).add(lift(slide(O.held('violas', 69, 1.5), lambda t: -9 * np.exp(-t / .09)), 1.0, .02, .6), 0, .4, -.2)
        s.play('cellos', 'A3', .06, 1.1, .5, .05, .7, FALL, .2).play('violins', 'A4 E5', .1, 1.2, .3, .08, .8, FALL, -.3).run('harp', 'A3 A4', .0, .06, .35, 1.4).hit('chimes up', .08, .1, 1, 1.0, .3, .7)
    elif rune == 'well':  # and falls
        s.hit('tom low', 0, .62, D_TOM * .8).hit('drum soft', .05, .5, D_DRUM, 1.0).hit('stones fall', .04, .24, .7, .8, high=3500).run('harp', 'A4 D4 A3', 0, .06, .4, 1.4, far=.6).play('vibes', 'A4', .05, 1.4, .24, .1, .9, FALL, .3, .9).play('bass', 'A2', .08, 1.0, .3, .04, .7, FALL)
    elif rune == 'moss':  # something grows over the stone
        s.hit('cloth', 0, .4, 1.3, far=.3).hit('leaves', .02, .3, 1.3, .5, .3).run('harp', 'A4 E5 A5', .02, .07, .36, 1.3, wide=.6, far=.6).play('flute', 'A5', .1, .9, .12, .1, .6, HILL, -.2, .9).run('violins short', 'A4', .0, .1, .3, .5).hit('log high', .0, .2, 1, .5)
    elif rune == 'river':
        s.hit('sea', 0, .5, 1.3, 1.5, -.2, .5, start=2).run('harp', 'D4 E4 G4 A4 C5 D5', 0, .045, .32, 1.2, wide=.7, far=.7).play('glasses', 'A5', .1, 1.3, .16, .2, .7, HILL, .3, .9).play('violas', 'A4', .05, 1.2, .3, .1, .8, HILL, -.2)
    elif rune == 'mountain':
        s.hit('drum', 0, .8, D_DRUM, 1.4).hit('slam', 0, .3, .75, high=2500).hit('stones fall', .03, .4, .75, 1.0, .2, high=5000).play('horns', 'A3', .01, 1.1, .7, .025, .6, STAB, -.2, .6, start=.05).play('trombones', 'A2', .01, 1.0, .5, .02, .6, STAB, .3)
        s.play('cellos trem', 'A2', .01, 1.0, .4, .03, .6, FALL, .2).run('harp', 'A4', 0, 0, .3, 1.4)
    elif rune == 'pebble':  # one stone turning over another
        s.hit('pebbles', 0, .42, .75, .9, -.15, .3).hit('stones', .16, .2, 1.25, .5, .25, high=6000).run('harp', 'A4 G4 A4 D5', .02, .06, .36, 1.3, wide=.5, far=.6).play('vibes', 'A5', .05, 1.2, .18, .08, .8, FALL, .2, .9).play('cellos', 'D3', .02, 1.1, .3, .06, .8, FALL, -.2)
    elif rune == 'chip':  # three blows of the chisel, and what they broke off comes down
        for i in range(3): s.hit('chop', i * .13, .36 - .04 * i, 1.1 + .08 * i, .3, -.2 + .2 * i, .3).hit('anvil soft', i * .13, .13, 1.5 + .1 * i, .4, .2 - .2 * i, .4)
        s.hit('stones fall', .3, .42, 1.05, 1.1, .2, .3, high=6500).run('violins short', 'D4 A4 G4', 0, .13, .42, .5, wide=.4).run('harp', 'C5 A4 G4 E4 D4', .36, .06, .34, 1.3, wide=-.6, far=.6).play('cellos', 'D3 A3', .3, 1.0, .3, .06, .8, FALL, -.2)
    elif rune == 'plate':  # pressed once, and then again a little farther away: the same tune each time
        for i, (who, far) in enumerate((('harp', .4), ('violins short', .6), ('tree', .9))):
            s.hit('slab', i * .3, .42 - .12 * i, .95 + .06 * i, .4, -.25 + .25 * i, far).hit('log high', i * .3, .2 - .05 * i, .85 + .06 * i, .4, .2, far)
            s.run(who, 'D4 A4 E5' if i < 2 else 'D6 A6 E6', i * .3 + .02, .075, .48 - .14 * i, 1.1, wide=.4, far=far)
        s.play('cellos', 'D3 A3', .02, 1.2, .3, .08, .8, FALL, -.2)
    elif rune == 'compass':  # the needle goes in, and the other leg goes round until it comes home
        s.hit('click', 0, .34, 1, .3).hit('anvil soft', .0, .16, 1.3, .5, .2, .4).run('harp', 'A4 C5 E5 D5 A4', .02, .07, .38, 1.3, wide=.8, far=.5).play('psaltery', 'A5', .04, 1.2, .16, .1, .7, HILL, .3, .8).play('cellos', 'A3', .02, 1.1, .32, .05, .8, FALL, -.2).run('violins short', 'A4', .3, 0, .3, .5)
    elif rune == 'trail':  # four steps on gravel, and a tune to walk to
        for i in range(4): s.hit('stones', i * .19, .3 - .03 * i, 1 + .06 * (i % 2), .3, -.25 + .5 * (i % 2), .3)
        s.run('harp', 'D4 A4 G4 C5', .02, .19, .42, 1.5, wide=.5, far=.45).play('violas', 'D4', .05, 1.2, .3, .06, .8, FALL, -.2).play('flute', 'A5', .59, .9, .18, .05, .6, HILL, .3, .6).hit('chimes', .6, .1, 1.1, .8, .3, .7)
    elif rune == 'seed':  # two shakes of the gourd, and what was sown comes up
        for i in range(2): s.hit('pebbles', i * .13, .28 - .06 * i, 1.5 + .15 * i, .3, -.25 + .5 * i, .3)
        s.hit('leaves', .08, .26, 1.25, .5, .2).run('harp', 'A3 D4 E4 A4 D5', .06, .08, .34, 1.4, wide=.7, far=.5, up=.12).play('flute', 'D5', .3, 1.0, .2, .12, .7, HILL, .2, .7).play('violas', 'D4 A4', .1, 1.2, .26, .14, .8, HILL, -.2).hit('chimes up', .36, .08, 1.1, .8, .3, .7)
    elif rune == 'tide':  # a slow wave that lifts everything that floats on it
        s.hit('sea', 0, .55, .8, 1.8, -.15, .5, start=3).hit('drum soft', .02, .36, D_DRUM * .75, 1.4, far=.6).play('cellos', 'D3 A3', 0, 1.5, .4, .3, .9, HILL, .2).play('violas', 'E4 A4', .12, 1.4, .3, .3, .9, HILL, -.2)
        s.run('harp', 'D4 E4 A4 D5 E5', .04, .1, .3, 1.4, wide=.7, far=.6).play('glasses', 'A5', .3, 1.2, .16, .25, .8, HILL, .3, .9)
    elif rune == 'rain':  # far thunder, and drops that find each other
        s.add(wind(1.5, 5400, 3300, .9, .2), 0, .3, far=.5).hit('drum soft', 0, .4, D_DRUM * .75, 1.5, -.2, .7)
        for at, n, pan in ((.04, 'D6', -.5), (.15, 'A5', .4), (.23, 'C6', -.2), (.37, 'G5', .5), (.45, 'E5', -.4), (.60, 'D5', .1)): s.play('psaltery', n, at, .6, .15, .02, .5, FALL, pan, .7)
        s.run('harp', 'A4 G4 E4 D4', .1, .13, .34, 1.4, wide=.6, far=.6).play('violas', 'D4 A4', .08, 1.3, .26, .12, .9, FALL, -.2).play('cellos', 'D3', .02, 1.3, .28, .1, .9, FALL, .2)
    elif rune == 'reap':  # there and back with the blade, and what stood there lies down
        for i in range(2): s.add(wind(.34, 900, 3900 - 500 * i, .8, .35), i * .3, .34, -.4 + .8 * i, far=.4).hit('leaves', .1 + i * .3, .38 - .06 * i, 1.1 - .1 * i, .5, .3 - .6 * i, .3)
        s.hit('anvil soft', .02, .1, 1.5, .8, .2, .6).run('harp', 'A4 G4 E4 D4 A3', .06, .09, .36, 1.4, wide=-.7, far=.5).play('cellos', 'D3 A3', .1, 1.2, .3, .08, .8, FALL, -.2).play('violins trem', 'A4', .04, .9, .16, .06, .7, FALL, .3, .7)
    else:
        s.hit('whip', 0, .1, .8, .3, far=.4).hit('frame tap', 0, .3, 1, .5).run('harp', 'A4', 0, 0, .5, 1.5, far=.5).run('violins short', 'A4', 0, 0, .34, .6).play('violas', 'A4', .03, 1.1, .26, .06, .8, FALL, -.2).play('vibes', 'A5', .02, 1.2, .1, .08, .8, FALL, .3, .9)
    return s.out(1.8, .5)


def stake():
    s = Score(1.6)
    s.hit('chop', 0, .5, .9).hit('wood', 0, .75, 1.05, far=.25).hit('anvil soft', .0, .16, 1.1, .5, .2, .5).hit('pebbles', .03, .22, .9, far=.3).hit('tom', .0, .4, D_TOM * 1.1, .7)
    s.play('psaltery', 'D5', .03, 1.0, .2, .03, .7, FALL, -.2, .8).run('harp', 'D4 A4 D5', .02, .045, .36, 1.2, far=.6).play('violins trem', 'A5', .05, .8, .12, .04, .5, FALL, .3, .7)
    return s.out(1.5, .5)


def mirror():
    """A pane of glass is stood up; what is said on one side of it is said on the other."""
    s = Score(2.4)
    s.hit('gem', 0, .3, .85, far=.4).hit('wood', 0, .3, .9, far=.3).hit('drum soft', 0, .34, D_DRUM, 1.0).play('glasses', 'A5', .02, 1.7, .22, .12, .9, HILL, 0, .8)
    for i, side in enumerate((-.75, .75)): s.run('harp', 'D4 A4 E5', .04 + i * .3, .07, .36 - .08 * i, 1.4, wide=0, far=.4 + .25 * i, pan=side).play('psaltery', 'E5', .2 + i * .3, 1.0, .16 - .04 * i, .03, .6, FALL, side, .8)
    s.play('violas', 'D4 A4', .1, 1.6, .26, .2, .9, HILL, 0).hit('chimes', .5, .08, 1.2, 1, .4, .8)
    return s.out(2.2, .55)


def copy():
    """The ground is remembered: it is drawn in from all around, and sealed."""
    s, at = Score(3.0), .62
    s.add(wind(.66, 3600, 420, .8, .85), 0, .34, far=.4).rise('cymbal grows', at, .6, .28, 1.2).play('violins trem', 'C5 E5 G5', 0, at, .42, .05, .03, SWELL, -.3, wide=.5).play('cellos trem', 'C3 G3', 0, at, .4, .05, .03, SWELL, .3).hit('gong scraped', 0, .16, 1.5, .7, .3)
    for i in range(7): s.hit('leaf', .04 + .08 * i, .1 + .03 * i, 1 + .05 * i, pan=(-1) ** i * (.9 - .13 * i), far=.3)
    s.hit('slam', at, .5, .8, high=3000, far=.4).hit('cover', at, .6, .6).hit('drum', at, .75, D_DRUM, 1.8).hit('anvil soft', at, .14, .75, 1, far=.6).run('bells', 'D5', at, 0, .16, 2.4, far=.7)
    s.play('horns', 'D3 A3 D4', at, 1.8, .55, .03, 1.1, STAB, -.2, .6).play('violas', 'D4 A4', at, 2.0, .4, .03, 1.2, FALL, .2).play('violins', 'E5 A5', at + .02, 2.1, .34, .05, 1.2, FALL, -.3).play('bass', 'D2', at, 1.6, .45, .02, 1.0, FALL)
    s.run('harp', 'D3 A3 D4 A4 D5 E5', at, .022, .4, 2.2, far=.6).hit('chimes up', at + .05, .16, 1, 1.8, .3, .7)
    return s.hush(at, .06, .2).out(2.5, .58, drive=.2)


def link():
    """Two rings that meet."""
    s = Score(2.4)
    s.hit('chain', 0, .4, .9, pan=-.5, far=.4).hit('anvil', .13, .3, .84, 1.2, .3, .6).hit('latch', .13, .3, .7, pan=.3).hit('wood', .13, .3, .9).hit('drum soft', .13, .6, D_DRUM, 1.2).hit('temple bell', .14, .2, 1.01, 1.6, -.2, .7)
    s.play('horns', 'D3 A3', .14, 1.6, .5, .05, 1.0, STAB, -.2, .6).play('violas', 'D4 A4', .16, 1.7, .4, .1, 1.0, FALL, .25).play('violins trem', 'D5 A5', .16, 1.5, .24, .08, .9, FALL, -.3).run('harp', 'D4 A4 D5 A5', .14, .05, .36, 1.6, far=.6)
    return s.out(2.2, .55)


def charge():
    """The crystal breaks, and what was in it goes into the book."""
    s, at = Score(2.8), .36
    s.hit('glass breaks', 0, .4, 1.1, far=.5).hit('gem', .0, .45, 1.0, far=.4).add(wind(.8, 350, 2800, .7, .6), .02, .3, far=.5).play('violins trem', 'E5 A5', .03, at, .42, .05, .05, SWELL, -.3, wide=.3).run('harp', up(2, 10), .05, .036, .34, 1.5, wide=.6, far=.6, up=.06)
    s.hit('drum soft', at, .85, D_DRUM, 1.6).hit('timpani D', at, .4, D_TIMPANI, 1.6, far=.5).play('horns', 'D3 A3 F#4', at, 1.7, .55, .04, 1.1, STAB, -.2, .6).play('violas', 'D4 A4', at, 1.9, .4, .05, 1.1, FALL, .2).play('violins', 'F#5 A5', at, 2.0, .36, .06, 1.2, FALL, -.3).play('cellos', 'D3', at, 1.6, .4, .03, 1.0, FALL, .2)
    s.hit('chimes up', at, .3, 1, 2.2, .3, .7).hit('temple bell small', at, .1, 1, 1.5, -.3, .8)
    return s.out(2.5, .58)


def erase():
    """The drawing goes with the wind."""
    s = Score(2.4)
    s.hit('air', 0, .4, .75, 1.6, -.3, .5).add(wind(1.4, 2600, 420, .9, .15), 0, .42, far=.5).hit('paper', .02, .4, .9, far=.4).hit('chimes down', 0, .26, 1, 1.8, .3, .7, start=.3)
    s.run('harp', down(1, 10), .02, .06, .34, 1.1, wide=-.7, far=.7).play('violins trem', 'A5 E5', 0, 1.2, .3, .04, .9, FALL, -.3).play('cellos', 'D3', .0, 1.3, .3, .1, .9, FALL, .2).hit('drum soft', 0, .3, D_DRUM, .9)
    return s.out(2.2, .6)


# ---- the work

def start():
    """The land listens. Two blows, the first two letters of the name, and the drums call the music in at 1.2 s."""
    s = Score(4.6)
    blow(s, 0, 1.0).hit('thunder', 0, .36, .75, 3.6, high=700, start=.75).hit('crash soft', 0, .22, .8, 2.5, far=.5).hit('stones fall', .02, .4, .7, 1.2, .2, .4, high=5000)
    tutti(s, 0, 1.25, 'D1 D2', 'A2 D3', 'D5 A5', .8, STAB, .02, 1.1, .5)
    theme(s, [('A3', .0, .32), ('D4', .30, 1.7)], .95).play('trombones', 'A2', 0, .32, .5, .02, .1, pan=.3).play('trombones', 'D3', .3, 1.5, .55, .02, .8, STAB, .3)
    s.hit('tom low', .6, .6, D_TOM).hit('drum', .6, .5, D_DRUM, 1.2).hit('tom', .75, .4, D_TOM * 1.12).hit('tom low', .9, .6, D_TOM).hit('tom', 1.05, .5, D_TOM * 1.12).hit('tom low', 1.125, .5, D_TOM)
    s.play('violins trem', 'D5 E5 A5', .3, 1.0, .42, .1, .15, SWELL, -.3, wide=.4).rise('cymbal grows', 1.2, .9, .3)
    blow(s, 1.2, .55)
    tutti(s, 1.2, 2.6, 'D2', 'D3 A3', 'A4 D5', .4, FALL, .03, .6, 1.6)
    s.add(choir(keys('D3 A3 D4'), 3.4, .1, 2.4, 'oa'), 0, .36, far=.9)
    return s.out(3.0, .55, drive=.35)


def rewind():
    """What was done comes undone: the orchestra breathes in, and time turns round."""
    s, at = Score(3.8), 1.45
    x = Score(1.6)
    tutti(x, 0, 1.4, 'D2', 'A2 D3 F3', 'D5 A5', .8, STAB, .01, 1.0, .5).hit('crash soft', 0, .4, 1, 1.4).hit('drum', 0, .6, D_DRUM, 1.3).run('harp', up(1, 9), .0, .05, .4, 1.0)
    s.back(x.out(1.4, .5)[:int(1.4 * SR)], at, 1.0, far=.3).rise('cymbal grows', at, 1.3, .3, 1.1).add(wind(1.45, 420, 2600, .8, .95), 0, .3, far=.5)
    for i in range(8): s.hit('pebbles', .1 + .16 * i, .12 + .03 * i, 1.2 - .06 * i, pan=.6 * (-1) ** i)
    s.hit('drum', at, .8, D_DRUM, 2).hit('cover', at, .5, .6).hit('slab', at, .4, .7).play('horns', 'D3 A3', at, 1.5, .5, .03, 1.0, FALL, -.2, .6).play('violas', 'D4', at, 1.6, .4, .04, 1.1, FALL, .2).play('bass', 'D2', at, 1.5, .5, .02, 1.0, FALL).run('harp', down(0, 6), at, .07, .34, 1.4, far=.6)
    return s.hush(at, .07, .15).out(2.5, .55, drive=.25)


def deliver():
    """The Monolith takes the work: something very old says yes."""
    s = Score(6.0)
    blow(s, 0, 1.0).hit('gong', 0, .55, D_GONG / 2, 5.5, far=.5).hit('slab', 0, .5, .5, far=.5).hit('boom', .02, .3, .6, far=.6, high=1500)
    s.hit('didgeridoo', .1, .6, D_DIDGERIDOO, 4.2, far=.4).play('tuba', 'D2', 0, 2.6, .7, .05, 1.4, FALL, .2).play('trombones', 'D3 A2', .02, 2.6, .55, .06, 1.4, FALL, .3).play('bass', 'D1 D2', 0, 3.8, .6, .04, 2.0, FALL).play('cellos', 'D2 A2', 0, 3.8, .5, .05, 2.0, FALL, .2)
    s.add(choir(keys('D2 A2 D3'), 4.4, .4, 2.6, 'ou', 8), .05, .8, far=.7).hit('stones fall', .1, .4, .6, 1.6, .3, .5, high=3000)
    for i in range(4): s.hit('temple bell', .6 + .6 * i, .16 * .62 ** i, .505, 2, .5 * (-1) ** i, .9).hit('frame', .6 + .6 * i, .3 * .7 ** i, .8, 1.2, far=.6)
    s.play('violins trem', 'D5 A5', .6, 3.0, .2, 1.0, 1.6, HILL, -.4, .8)
    return s.out(3.8, .6, 1.3, .35)


def finish():
    """The whole name, over three chords that climb: the land is done."""
    s, b, c, d = Score(7.4), 0, .45, .95
    s.hit('timpani A', b, .5, A_TIMPANI * 116.5 / 110, 1, far=.4).hit('drum', b, .6, D_DRUM, 1.4).hit('timpani D', c, .5, D_TIMPANI * 130.8 / 146.8, 1, far=.4).hit('drum', c, .6, D_DRUM, 1.4).hit('tom low', .7, .5, D_TOM).hit('tom', .825, .5, D_TOM * 1.12)
    tutti(s, b, .47, 'Bb1', 'Bb2 F3 D4', 'D5 F5', .8, STAB, .02, 1.1, .08)
    tutti(s, c, .52, 'C2', 'C3 G3 E4', 'E5 G5', .85, STAB, .02, 1.1, .08)
    s.rise('cymbal grows', d, .9, .42).add(wind(.95, 500, 2800, .7, .95), 0, .16, far=.5)
    blow(s, d, 1.05).hit('crash', d, .5, .95, 5, far=.45).hit('gong', d, .26, D_GONG, 5, far=.5).hit('timpani roll', d + .1, .3, D_TIMPANI * 142.8 / 141.4, 1.7, far=.4)
    tutti(s, d, 2.5, 'D1 D2', 'A2 D3 F#3 A3', 'D5 F#5 A5', 1.0, lambda k: .6 + .4 * np.exp(-k * 6), .02, 1.05, .5)
    blow(s, d + 1.2, .7).hit('crash soft', d + 1.2, .22, 1, 3, far=.5)
    tutti(s, d + 2.4, 3.6, 'D2', 'D3 A3', 'F#4 A4 D5', .5, FALL, .04, .7, 2.6)
    blow(s, d + 2.4, .5)
    theme(s, [('A3', b, .24), ('D4', .225, .24), ('E4', c, .5), ('A4', d, 2.4)], 1.0).play('horns', 'D5', d + 1.2, 1.2, .5, .05, .5, None, -.2, .6)
    theme(s, [('A4', b, .24), ('D5', .225, .24), ('E5', c, .5), ('A5', d, 2.4)], .62, 'violins', -.4)
    s.run('harp', 'D3 A3 D4 F#4 A4 D5 F#5 A5 D6 F#6 A6', d, .045, .5, 3, wide=.6, far=.6).hit('chimes up', d + .1, .32, 1, 3.6, .3, .7)
    for n, t in zip(NAME.split(), (1.5, 1.8, 2.1, 2.4)): s.run('bells', n, d + t, 0, .1, 3, pan=.4, far=.8)
    s.add(choir(keys('D3 A3 D4 F#4 A4'), 4.6, .12, 2.8, 'oa', 7), d, .62, far=.9)
    return s.hush(d, .06, .3).out(3.4, .56, drive=.4)


def done():
    """The same name, for a small work: the horns say it once, softly."""
    s = Score(3.4)
    s.hit('drum soft', 0, .5, D_DRUM, 1).hit('drum soft', .42, .8, D_DRUM, 1.8).hit('frame', .42, .4, .9, 1).hit('slab', .42, .2, .8)
    theme(s, [('A3', 0, .16), ('D4', .14, .16), ('E4', .28, .16), ('A4', .42, 1.7)], .7)
    s.run('harp', NAME, 0, .14, .55, 2.4, far=.6).run('harp', 'D3 A3 D4 F#4 A4 D5', .42, .035, .36, 2.4, far=.6).play('violas', 'D4 F#4', .42, 2.2, .4, .06, 1.4, FALL, .25).play('violins', 'A4 D5 A5', .42, 2.4, .44, .08, 1.5, FALL, -.3, wide=.2).play('cellos', 'D3 A3', .42, 2.0, .45, .05, 1.2, FALL, .2)
    s.hit('chimes up', .45, .22, 1, 2, .3, .7)
    return s.out(2.6, .58)


def fail():
    """No, and without scolding: the light goes out."""
    s = Score(2.8)
    s.hit('timpani D', 0, .4, D_TIMPANI * 174.6 / 146.8, .4).play('horns', 'F3 A3', 0, .22, .5, .02, .1, None, -.2).play('cellos', 'F2 A2', 0, .22, .5, .02, .1, None, .2)
    s.hit('drum', .2, .8, D_DRUM, 1.6).hit('timpani D', .2, .5, D_TIMPANI / 2, 1.4).hit('slab', .2, .5, .6, far=.4).hit('gong soft', .2, .3, D_GONG / 2, 2, far=.6)
    s.play('horns', 'D3 F3', .2, 1.3, .5, .03, 1.0, FALL, -.2, .6).play('trombones', 'Bb2', .2, 1.2, .4, .03, 1.0, FALL, .3).play('cellos trem', 'D2 A2', .2, 1.5, .5, .02, 1.2, FALL, .2).play('violas', 'D4', .2, 1.4, .3, .04, 1.1, FALL).add(wind(1.3, 1400, 200, .8, .1), .2, .26, far=.5)
    return s.out(2.0, .5, 1.5)


def refuse():
    s = Score(.9)
    s.hit('frame dry', 0, .5, .95, .4).hit('wood', 0, .3, .9).run('cellos short', 'F2', 0, 0, .6, .35).hit('frame dry', .11, .7, .75, .5).hit('wood', .11, .35, .72).run('cellos short', 'D2', .11, 0, .8, .5).hit('drum soft', .11, .3, D_DRUM, .5)
    return s.out(.9, .35, 1.4)


def cut():
    """Real stone and real earth, and a drum under them."""
    s, r = Score(.95), O.R
    s.hit(r.choice(['stones', 'pebbles', 'stones fall']), 0, .6, r.uniform(.68, .86), pan=r.uniform(-.2, .2), far=.25, high=7000).hit('chop', 0, .4, r.uniform(.6, .75)).hit('step', 0, .6, r.uniform(.7, .9)).hit('drum soft', 0, .5, D_DRUM * r.uniform(1.1, 1.3), .6, far=.2)
    s.add(breath(.4, lambda t, f: np.exp(-t / .07) * bump(f, 300, 1.2), 512), 0, .4)
    return s.out(.9, .35, 1.3)


def land():
    s, r = Score(.95), O.R
    s.hit('slam', 0, .55, r.uniform(.72, .9), .5, high=3200, far=.3).hit(r.choice(['slab', 'step', 'book lies']), 0, .55, r.uniform(.62, .8)).hit('stone', .004, .16, r.uniform(.5, .7), pan=r.uniform(-.2, .2), high=6000).hit('tom low soft', 0, .5, D_TOM * r.choice([1, 1, 1.5]), .7, far=.3)
    s.hit('pebbles', .05, .12, r.uniform(.7, .9), .4, high=6000)
    return s.out(.9, .35, 1.4)


def tone():
    """A block that settles, in time with the music: bows, a harp and a hollow log."""
    s = Score(1.2)
    s.run('violins short', 'A4', 0, 0, .5, .5).run('cellos short', 'A3', 0, 0, .45, .5).run('harp', 'A4', 0, 0, .5, 1.0, far=.5).hit('log high', 0, .34, .94, .4)
    return s.out(1.4, .45)


def house_lifts():
    """A house leaves the ground."""
    s = Score(6.0)
    s.hit('thunder', 0, .55, .7, 5.5, high=800, start=.6).hit('drum roll', 0, .45, D_DRUM, 2.8, far=.4).hit('timpani roll', 0, .4, D_TIMPANI / 2, 2.6, far=.4).hit('drum', 0, .8, D_DRUM, 1.5)
    for i in range(9): s.hit(O.R.choice(['stones', 'stones fall', 'plank', 'pebbles']), .03 + .19 * i * O.R.uniform(.8, 1.2), .5 * .86 ** i, O.R.uniform(.6, .85), pan=O.R.uniform(-.6, .6), far=.4, high=6000)
    x = lift(slide(O.held('cellos trem', 50, 4.4), lambda t: -12 * np.exp(-t / .7)), 3.4, .3, 1.2)
    s.add(x, 0, .5, .2, .5).add(lift(slide(O.held('violins trem', 69, 4.4), lambda t: -12 * np.exp(-t / .8)), 3.4, .5, 1.3), .1, .4, -.3, .6)
    s.play('trombones', 'D3 A2', .1, 3.0, .55, .8, 1.4, HILL, .3).play('horns', 'A3 D4', .5, 3.2, .6, .9, 1.4, HILL, -.2, .6).play('horns', 'E4 A4', 1.5, 2.6, .5, .6, 1.6, HILL, -.1, .7).play('violins', 'D5 A5', 1.2, 3.6, .42, 1.0, 2.0, HILL, -.4, .7, wide=.2).play('bass', 'D1 D2', 0, 4.0, .6, .3, 2.2, HILL)
    s.add(choir(keys('D3 A3 D4 E4 A4'), 4.6, 1.0, 2.4, 'oa'), .3, .6, far=.9).run('harp', up(0, 11), .9, .11, .3, 2, wide=.7, far=.7).hit('chimes slowly', .8, .26, 1, 4, .3, .7, start=1.5).add(wind(3.0, 160, 1400, .8, .5), .2, .34, far=.5)
    return s.out(3.4, .55, drive=.35)


def house_lands():
    s = Score(5.0)
    blow(s, 0, 1.15).hit('boom', 0, .6, .7, far=.5, high=1800).hit('gong', 0, .4, D_GONG / 2, 4.5, far=.5).hit('thunder', 0, .55, .7, 3.6, high=900, start=.75).hit('crash soft', 0, .2, .7, 2, far=.5)
    for i in range(8): s.hit(O.R.choice(['stones', 'stones fall', 'plank', 'pebbles']), .02 + .10 * i * O.R.uniform(.7, 1.3), .6 * .8 ** i, O.R.uniform(.6, .85), pan=O.R.uniform(-.7, .7), far=.4, high=6500)
    s.add(wind(2.6, 1100, 170, 1.0, .06), .03, .5, far=.5).play('tuba', 'D2', 0, 1.6, .6, .02, 1.2, FALL, .2).play('trombones', 'D3 A2', 0, 1.5, .55, .02, 1.2, FALL, .3).play('bass', 'D1 D2', 0, 2.6, .6, .02, 1.8, FALL).play('horns', 'D3 A3', .0, 1.6, .5, .02, 1.2, FALL, -.2)
    s.play('violas', 'D4 A4', .5, 2.6, .34, .5, 1.6, HILL, .2, .7).play('violins', 'F#5', .7, 2.6, .24, .5, 1.6, HILL, -.3, .8).run('harp', 'D4 F#4 A4 D5', .6, .12, .3, 2.4, far=.7).hit('chimes up', .7, .14, 1, 2, .3, .7)
    return s.out(3.2, .52, 1.2, .4)


def debt():
    """The end of the story. 10 s on the screen; a march of eight steps, and at 5.6 s the sky opens."""
    s, q, at = Score(14.2), .7, 5.6
    for i in range(8):
        s.hit('drum' if i % 2 == 0 else 'drum soft', i * q, .55 + .05 * i, D_DRUM, 1.4, far=.4)
        if i > 1: s.hit('tom low', i * q + q / 2, .22 + .04 * i, D_TOM, .8)
        if i > 3: s.hit('tom', i * q + q * .75, .16 + .04 * i, D_TOM * 1.12, .7).hit('anvil soft', i * q + q / 2, .06, .75, 1, .4, .8)
    for i, (low, mid, high) in enumerate((('D2', 'A2 D3 F3', 'A4 D5'), ('Bb1', 'Bb2 F3', 'Bb4 D5'), ('G2', 'Bb2 D3 G3', 'Bb4 D5'), ('A2', 'A2 E3 G3', 'C#5 E5'))):
        z = .34 + .14 * i
        s.play('bass', low, i * 2 * q, 2 * q + .15, z * 1.1, .12, .2).play('cellos', mid, i * 2 * q, 2 * q + .15, z, .15, .2, None, .25, wide=.2).play('violas', mid.replace('3', '4').replace('2', '3'), i * 2 * q, 2 * q + .15, z * .7, .2, .2, None, .1, wide=.3)
        if i: s.play('violins trem', high, i * 2 * q, 2 * q + .1, z * .7, .2, .15, lambda k: .6 + .4 * k, -.35, wide=.3)
        if i > 1: s.play('trombones', mid, i * 2 * q, 2 * q + .1, z * .6, .1, .15, lambda k: .6 + .4 * k, .35, wide=.2)
    song = [('D4', 0, 1.5), ('E4', 1.5, .5), ('F4', 2, 1.5), ('E4', 3.5, .5), ('G4', 4, 1), ('A4', 5, 1), ('C#5', 6, 2)]
    theme(s, [(n, t * q, l * q + .06) for n, t, l in song], .6, 'cellos', .15).play('horns', 'G4', 4 * q, q, .5, .05, .1).play('horns', 'A4', 5 * q, q, .55, .05, .1).play('horns', 'C#5', 6 * q, 2 * q, .6, .05, .1, lambda k: .7 + .3 * k)
    s.rise('cymbal grows slowly', at, 2.6, .5).rise('drum grows', at, 2.4, .5, D_DRUM).add(wind(1.8, 250, 3000, .7, .95), at - 1.8, .3, far=.5)
    blow(s, at, 1.1).hit('crash', at, .5, .9, 5, far=.5).hit('gong', at, .34, D_GONG, 6, far=.5).hit('thunder', at - .7, .3, .75, 5, high=700)
    tutti(s, at, 2.15, 'D1 D2', 'A2 D3 F#3 A3', 'D5 F#5 A5', .95, lambda k: .65 + .35 * np.exp(-k * 6), .02, 1.0, .12)
    name = ((.0, .48), (.50, .46), (.95, .66), (1.60, .6))
    theme(s, [(n, at + t, l) for n, (t, l) in zip('A3 D4 E4 A4'.split(), name)], 1.0)
    theme(s, [(n, at + t, l) for n, (t, l) in zip(NAME.split(), name)], .7, 'violins', -.4)
    for n, (t, _) in zip(NAME.split(), name): s.run('bells', n, at + t, 0, .2, 3, pan=.4, far=.7).run('harp', n, at + t, 0, .4, 3).hit('drum', at + t, .4, D_DRUM, 1.2)
    b, c, d = at + 2.1, at + 2.8, at + 3.5
    tutti(s, b, .74, 'Bb1', 'Bb2 F3 D4', 'D5 F5 Bb5', .95, STAB, .02, 1.1, .1).hit('timpani A', b, .5, A_TIMPANI * 116.5 / 110, 1.2, far=.4).hit('drum', b, .7, D_DRUM, 1.4)
    tutti(s, c, .74, 'C2', 'C3 G3 E4', 'E5 G5 C6', 1.0, STAB, .02, 1.1, .1).hit('timpani D', c, .5, D_TIMPANI * 130.8 / 146.8, 1.2, far=.4).hit('drum', c, .7, D_DRUM, 1.4).rise('cymbal grows', d, 1.2, .5)
    for i in range(4): s.hit('tom low' if i % 2 == 0 else 'tom', c + .35 + .0875 * i, .4 + .07 * i, D_TOM * (1 if i % 2 == 0 else 1.12), .7)
    blow(s, d, 1.2).hit('crash', d, .55, .95, 5, far=.5).hit('gong', d, .4, D_GONG, 5, far=.5).hit('timpani roll', d + .1, .35, D_TIMPANI, 2.2, far=.4)
    tutti(s, d, 4.6, 'D1 D2', 'A2 D3 F#3 A3 D4', 'D5 F#5 A5 D6', 1.05, lambda k: .65 * (1 - k) + .35 * np.exp(-k * 9), .02, 1.0, 2.0)
    s.play('horns', 'A4', d, 3.2, .9, .03, 1.8, FALL, -.15, .6).play('horns', 'D5', d, 3.2, .8, .03, 1.8, FALL, -.25, .6)
    s.add(choir(keys('D3 A3 D4 F#4 A4 D5'), 7.6, .12, 3.6, 'oa', 7), at, .7, far=.9).run('harp', 'D3 A3 D4 F#4 A4 D5 F#5 A5 D6 F#6 A6', d, .05, .5, 3.6, far=.6).hit('chimes up', d + .1, .34, 1, 4, .3, .7).hit('chimes slowly', d + 1.4, .2, 1, 3.5, -.3, .7)
    return s.hush(at, .11).hush(d, .09, .2).out(4.0, .56, drive=.4)


# ---- the music of the work: eight bars at a hundred beats a minute, three layers of the same length

BEAT, BARS = .6, 8
CHORDS = [('D2', 'A2 D3 F3', 'D F A E'), ('D2', 'A2 D3 E3', 'D E A F'), ('Bb1', 'Bb2 D3 F3', 'D F Bb C'), ('C2', 'C3 E3 G3', 'E G C D'),
          ('D2', 'A2 D3 F3', 'D F A E'), ('F2', 'A2 C3 F3', 'C F A G'), ('Bb1', 'Bb2 D3 G3', 'D G Bb C'), ('C2', 'C3 E3 G3', 'E G C D')]


def ground():
    """Drums as large as the land, low strings that never stop, and far away somebody breaking stone."""
    s = Score(BARS * 4 * BEAT, True)
    for i, (low, mid, _) in enumerate(CHORDS):
        t = i * 4 * BEAT
        s.play('bass', low, t, 4 * BEAT + .35, .75, .12, .4, far=.3).play('cellos', low.replace('1', '2'), t, 4 * BEAT + .35, .4, .15, .4, None, .25).play('cellos', mid.split()[0], t, 4 * BEAT + .35, .32, .2, .4, None, .35).play('violas', mid.split()[1], t, 4 * BEAT + .35, .26, .25, .4, None, -.2)
        beat = lambda b: t + b * BEAT
        s.hit('drum', beat(0), .95, D_DRUM, 1.6, far=.35).hit('tom low', beat(0), .6, D_TOM, far=.35).hit('drum soft', beat(1.5), .6, D_DRUM, 1.0, far=.35).hit('tom low', beat(1.5), .42, D_TOM, far=.35).hit('tom low soft', beat(2), .3, D_TOM, far=.3)
        s.hit('drum', beat(2.5), .6, D_DRUM, 1.2, far=.35).hit('tom', beat(3), .42, D_TOM * 1.12, far=.35).hit('tom low', beat(3.5), .4, D_TOM, far=.3)
        if i % 4 == 3: s.hit('tom', beat(3.25), .4, D_TOM * 1.12).hit('tom', beat(3.75), .5, D_TOM * 1.12).hit('drum', beat(3.5), .5, D_DRUM, .9)
        for k in range(8): s.hit('frame tap' if k % 2 else 'frame dry', beat(k / 2), (.24, .13)[k % 2] * O.R.uniform(.8, 1.2), 1.0, .4, .4, .25)
        for b in (1, 3): s.hit('anvil soft', beat(b), .1, .75, 1.0, -.45, .8).hit('stones', beat(b), .2, .8, .5, -.35, .5, high=5000)
        if i % 2 == 0: s.hit('didgeridoo', t, .3, D_DIDGERIDOO, 4.2, -.15, .35, start=O.R.uniform(0, 3))
    return s.out(2.2, .42, drive=.3)


def pulse():
    """The bows that run, the hands on the small drums, and the harp above."""
    s, e = Score(BARS * 4 * BEAT, True), BEAT / 4
    for i, (low, _, tones) in enumerate(CHORDS):
        t, a = i * 4 * BEAT, tones.split()
        near = lambda n, o: n + str(o)
        run = [0, 2, 1, 2, 3, 2, 1, 2, 0, 2, 1, 2, 3, 1, 2, 1]
        for k in range(16):
            strong = (1, .5, .62, .5)[k % 4] * (1.15 if k % 8 == 0 else 1)
            s.run('violins short', near(a[run[k]], 4), t + k * e, 0, .30 * strong, .34, -.35, far=.35).run('violins short', near(a[run[k]], 5), t + k * e, 0, .15 * strong * (i % 4 > 1), .3, -.5, far=.45)
            if k % 2 == 0: s.run('cellos short', low.replace('1', '2') if k % 4 == 0 else near(a[2 if a[2] != low[:-1] else 0], 3), t + k * e, 0, .5 * strong, .42, .3, far=.3)
            if k % 16 in (0, 3, 6, 8, 11, 14): s.hit('dum', t + k * e, .24 * strong + .05, 1, .5, .2, .3)
            else: s.hit('tek' if k % 2 else 'ka', t + k * e, .09 + .07 * strong, 1, .3, .45, .3)
            if k % 16 in (2, 5, 7, 10, 13): s.hit('log low' if k % 3 else 'log high', t + k * e, .22, 146.8 / 108.3 if k % 3 else .94, .4, -.5, .4)
        s.run('harp', ' '.join(near(n, 5 if j < 2 else 4) for j, n in enumerate((a[0], a[2], a[2], a[1]))), t + 2 * BEAT, BEAT / 2, .2, 1.4, .3, .4, .7)
    return s.out(1.9, .4, drive=.25)


SONG = [('A3', 0, 1.5), ('D4', 1.5, .5), ('E4', 2, 2), ('A4', 4, 3), ('G4', 7, 1), ('F4', 8, 2), ('E4', 10, 1), ('D4', 11, 1), ('E4', 12, 3), ('C4', 15, 1),
        ('A3', 16, 1.5), ('D4', 17.5, .5), ('E4', 18, 2), ('C5', 20, 3), ('A4', 23, 1), ('D5', 24, 2), ('C5', 26, 1), ('A4', 27, 1), ('G4', 28, 2), ('E4', 30, 2)]


def glory():
    """The horns with the name and where it goes from there, the high strings, and the voices."""
    s = Score(BARS * 4 * BEAT, True)
    for i, (low, mid, tones) in enumerate(CHORDS):
        t, a = i * 4 * BEAT, tones.split()
        s.play('trombones', mid, t, 4 * BEAT + .1, .5, .05, .25, lambda k: .55 + .45 * np.exp(-k * 5) + .12 * k, .35, .5, wide=.15).play('tuba', low, t, 4 * BEAT, .42, .05, .3, STAB, .25)
        s.play('violins trem', f'{a[0]}5 {a[2]}5', t, 4 * BEAT + .15, .36, .15, .25, lambda k: .6 + .4 * np.sin(np.pi * k), -.35, .6, wide=.35).play('violas', f'{a[1]}4 {a[2]}4', t, 4 * BEAT + .15, .32, .15, .25, None, .1, .5, wide=.3)
        s.hit('timpani D' if low[0] in 'DF' else 'timpani A', t, .42, {'D': D_TIMPANI, 'F': D_TIMPANI * 174.6 / 146.8, 'B': A_TIMPANI * 116.5 / 110, 'C': A_TIMPANI * 130.8 / 110}[low[0]], 1.6, far=.5)
        s.add(choir(keys(' '.join(mid.split()[-2:]) + f' {a[2]}4'), 4 * BEAT + .5, .35, .5, 'oa', 5), t - (.0 if i else 0), .34, far=.8)
        if i % 4 == 0: s.hit('crash soft', t, .2, 1, 3, far=.5)
        if i % 4 == 3: s.rise('cymbal grows', t + 4 * BEAT - .02, 1.6, .32)
    theme(s, [(n, b * BEAT, l * BEAT + .07) for n, b, l in SONG], 1.0)
    theme(s, [(n[:-1] + str(int(n[-1]) + 1), b * BEAT, l * BEAT + .07) for n, b, l in SONG], .34, 'violins', -.4)
    return s.out(2.6, .5, drive=.35)


# ---- the other musics of the work. Each has its own measure, its own hands and its own tune, and says who it is in its first bar, with the ground alone:
# most works are over before the first turn is. Their chords keep to D E F G A Bb C, for the blocks sing over all of them (`fits`).

def song(s, notes, unit, who, size=1.0, pan=-.15, far=.55, up=0, over=.05):
    """A tune written as 'D4:6 E4:2 -:8': notes and how many units each lasts; `up` in octaves."""
    at, out = 0, []
    for n, long in (w.split(':') for w in notes.split()):
        if n != '-': out.append((n[:-1] + str(int(n[-1]) + up), at * unit, float(long) * unit + over))
        at += float(long)
    return theme(s, out, size, who, pan, far)


KETTLES = {'D': 146.8, 'F': 174.6, 'G': 196, 'A': 110, 'B': 116.5, 'C': 130.8}


def kettle(s, low, at, gain, sec):
    """The timpani, on the root of the chord."""
    big = low[0] in 'DFG'
    return s.hit('timpani D' if big else 'timpani A', at, gain, KETTLES[low[0]] / (146.8 if big else 110) * (D_TIMPANI if big else A_TIMPANI), sec, far=.45)


def old(late):
    """The didgeridoo on D, taken up where it already sounds."""
    x = O.bend(O.load(O.find(O.NOISES['didgeridoo'])[0]).astype(float), D_DIDGERIDOO)[int(O.R.uniform(.5, late) * SR):]
    return x / np.abs(x[:SR * 3]).max()


def sheet(unit, many): return Score(many * unit[0] * unit[1], True)


def bars(s, unit):
    """For each bar of a measure, (how long its unit is, how many there are): which it is, when it begins, and when each unit of it does."""
    for i in range(int(round(s.n / SR / unit[0] / unit[1]))): yield i, i * unit[0] * unit[1], lambda k, i=i: (i * unit[1] + k) * unit[0]


# The dance, in six eighths: hands on skins, cellos that skip and a fiddle drone that sways.
DANCE = (.16, 6)
DANCED = ['D2 A2 D3 E3', 'D2 A2 D3 F3', 'C2 G2 C3 D3', 'C2 G2 C3 E3', 'F2 C3 F3 G3', 'C2 G2 C3 E3', 'D2 A2 D3 F3', 'D2 A2 D3 E3',
          'F2 C3 F3 A3', 'F2 C3 F3 G3', 'C2 G2 C3 E3', 'C2 G2 C3 D3', 'Bb1 F2 Bb2 D3', 'C2 G2 C3 E3', 'D2 A2 D3 F3', 'D2 A2 D3 E3']
REEL = 'A4:2 G4:1 A4:2 C5:1 D5:3 A4:3 G4:2 E4:1 G4:2 A4:1 C5:3 G4:3 A4:2 C5:1 A4:2 F4:1 G4:2 E4:1 G4:3 A4:2 D5:1 E5:2 D5:1 D5:6 ' \
       'C5:2 D5:1 C5:2 A4:1 C5:3 A4:3 G4:2 C5:1 E5:2 D5:1 C5:3 G4:3 D5:2 E5:1 F5:2 D5:1 E5:2 D5:1 C5:2 G4:1 A4:2 C5:1 D5:2 E5:1 D5:5 -:1'


def dance_ground():
    s = sheet(DANCE, 16)
    for i, t, at in bars(s, DANCE):
        a = DANCED[i].split()
        lifted = [n[:-1] + str(int(n[-1]) + 1) for n in a]
        for k, n, z in ((0, 0, 1), (2, 1, .62), (3, 2, .9), (4, 3, .6), (5, 2, .66)) if i % 2 == 0 else ((0, 0, 1), (2, 2, .66), (3, 1, .85), (5, 3, .7)):
            s.run('cellos short', a[n], at(k), 0, .62 * z, .4, .25, far=.3)
        s.play('bass', a[0], at(0), .40, .8, .02, .14, STAB, far=.3, loose=0).play('bass', a[1] if i % 2 else a[0], at(3), .36, .6, .02, .14, STAB, far=.3, loose=0)
        for k, long, z in ((0, 2, 1), (2, 1, .5), (3, 2, .8), (5, 1, .55)):  # long and short, as a bow that rocks over two strings
            s.play('violas', f'{lifted[1]} {lifted[2]}', at(k), long * .16 + .03, .50 * z, .02, .05, STAB, -.25, .4, start=.1, loose=0)
        s.hit('drum soft', at(0), .75, D_DRUM, 1.0, far=.3).hit('dum', at(0), .55, 1, .6, .1, .3).hit('tom low soft', at(3), .5, D_TOM, .7, far=.3).hit('dum', at(3), .36, 1.12, .5, .1, .3)
        for k, z in ((1, .10), (2, .26), (4, .13), (5, .30)): s.hit('tek' if k in (2, 5) else 'ka', at(k), z * O.R.uniform(.85, 1.15), 1, .35, .4, .3)
        for k, z in ((2, .30), (5, .22)): s.hit('log low', at(k), z, 146.8 / 108.3, .4, -.45, .4)
        s.hit('frame', at(0), .34, .95, .9, -.3, .35).hit('frame small', at(3), .3, 1, .5, -.3, .35)
        if i % 4 == 3:
            for k in (3.5, 4, 4.5, 5, 5.5): s.hit('dum' if k == 4 else 'tek', at(k), .2 + .04 * k, 1, .3, .3, .3)
    for i, tune in ((0, 'A3:1 C4:1 D4:1 E4:2 D4:1 A3:2 C4:1 D4:3'), (4, 'C4:1 D4:1 F4:1 G4:2 F4:1 E4:2 D4:1 C4:3'), (8, 'C4:1 D4:1 F4:1 A4:2 G4:1 F4:2 D4:1 C4:3'), (12, 'D4:1 F4:1 D4:1 C4:2 D4:1 E4:2 D4:1 C4:3')):
        x = ' '.join(f'-:{6}' for _ in range(i)) + ' ' + tune
        song(s, x, .16, 'cellos', .8, .2, .4, over=.02)
        song(s, x, .16, 'violas', .5, -.2, .4, over=.02)
        for k, n in zip(np.cumsum([0] + [int(w[-1]) for w in tune.split()]), tune.split()): s.run('harp', n[:2], (i * 6 + k) * .16, 0, .36, .9, .1, far=.45)
    return s.out(1.7, .36, drive=.3)


def dance_pulse():
    s = sheet(DANCE, 16)
    for i, t, at in bars(s, DANCE):
        a = [n[:-1] for n in DANCED[i].split()]
        for k, n, o, z in ((0, 0, 5, 1), (1, 1, 4, .5), (2, 3, 5, .62), (2.5, 0, 5, .4), (3, 1, 5, .9), (4, 0, 5, .5), (5, 3, 5, .62), (5.5, 1, 4, .4)):
            s.run('violins short', a[n] + str(o), at(k), 0, .36 * z, .34, -.4, far=.4)
        for k, z in ((2, 1), (5, .8)): s.run('harp', f'{a[0]}4 {a[1]}4 {a[3]}5 {a[0]}5', at(k), .009, .30 * z, .7, .35, .3, .5)  # the chord falls where nobody steps
        for k in range(12):
            z = (1, .3, .45, .35, .7, .4)[k % 6]
            s.hit('frame tap' if k % 2 else 'frame small', at(k / 2), .22 * z, 1.1, .3, .5, .3)
        for k, z in ((0, .5), (3, .42)): s.hit('wood', at(k), .16 * z, 1.3, .2, -.5, .5).hit('stones', at(k), .3 * z, 1.5, .25, -.5, .4, high=7000)
        s.play('cellos', a[1] + '3', at(0), .96, .28, .05, .2, STAB, .3)
    return s.out(1.7, .4, drive=.25)


def dance_glory():
    s = sheet(DANCE, 16)
    for i, t, at in bars(s, DANCE):
        a = DANCED[i].split()
        lifted = [n[:-1] + str(int(n[-1]) + 1) for n in a]
        for k, z in ((0, 1), (3, .7), (5, .5)): s.play('trombones', f'{a[1]} {a[2]}', at(k), .30 if k < 5 else .16, .55 * z, .02, .08, STAB, .35, .45, loose=0).play('horns', f'{lifted[0]} {a[3]}', at(k), .30 if k < 5 else .16, .46 * z, .02, .08, STAB, -.35, .6, loose=0)
        s.play('tuba', a[0], at(0), .7, .5, .03, .2, STAB, .2, loose=0)
        kettle(s, a[0], t, .42, 1.2)
        if i % 2 == 0: s.add(choir(keys(f'{lifted[0]} {lifted[1]} {a[3][:-1]}4'), 12 * .16 + .3, .2, .4, 'oa', 5), t, .32, far=.8)
        if i % 8 == 0: s.hit('crash soft', t, .24, 1, 2.6, far=.5)
        if i % 8 == 7: s.rise('cymbal grows', at(6) - .02, 1.0, .3)
    song(s, REEL, .16, 'violins', .85, -.35, .5)
    song(s, REEL, .16, 'violins', .4, -.3, .6, up=1)
    song(s, REEL, .16, 'flute', .5, .2, .6, up=1)
    song(s, REEL, .16, 'horns', .62, .1, .55, up=-1)
    return s.out(2.0, .44, drive=.35)


# The procession, in a slow three: one step of a giant for each beat, and a chant in fifths, as old as the stone.
MARCHED = (.9, 3)
STATIONS = [('D2', 'D3 A3'), ('D2', 'D3 A3'), ('C2', 'C3 G3'), ('D2', 'D3 A3'), ('Bb1', 'Bb2 F3'), ('F2', 'C3 F3'), ('G2', 'G2 D3'), ('A2', 'A2 E3')]
CHANT = 'D3:2 E3:1 F3:2 E3:1 G3:2 E3:1 D3:3 F3:2 D3:1 C4:2 A3:1 G3:2 A3:1 E3:3'
ABOVE = 'A3:2 A3:1 C4:2 A3:1 D4:2 G3:1 A3:3 C4:2 A3:1 F4:2 C4:1 D4:2 D4:1 A3:3'
HYMN = 'A4:3 C5:2 A4:1 G4:2 E4:1 A4:3 D5:2 C5:1 A4:2 C5:1 D5:2 E5:1 E5:1.5 D5:.5 C5:1'


def procession_ground():
    s, b = sheet(MARCHED, 8), .9
    for i, t, at in bars(s, MARCHED):
        low, mid = STATIONS[i]
        s.play('bass', low, t, 3 * b + .4, .85, .1, .4, far=.35).play('tuba', low, t, 3 * b + .2, .42, .12, .5, lambda k: 1 - .5 * k, .2, .45).play('cellos', mid.split()[0], t, 3 * b + .3, .3, .2, .4, None, .3)
        s.hit('drum', at(0), 1.5, D_DRUM, 2.2, far=.5).hit('timpani D', at(0), .3, D_TIMPANI / 2, 2.0, far=.5).hit('slab', at(0), .4, .5, .9, far=.6, high=3000).hit('gong warm' if i % 2 == 0 else 'gong soft', at(0), .5 if i % 4 == 0 else .3, D_GONG / 2, 5.2, far=.5)
        for k, z in ((1, .42), (2, .55)): s.hit('drum soft', at(k), z * 1.7, D_DRUM, 1.4, far=.5).hit('slab', at(k), .32, .55 + .05 * k, .7, -.3 + .3 * k, .6, high=2500).hit('chain', at(k) + .03, .10, .7, .7, .45 - .3 * k, .6)
        s.hit('tom low', at(2 + 2 / 3), .62, D_TOM, .9, far=.4)
        if i % 2 == 0: s.add(lift(old(3.5), 4.8, .15, 1.0), t, .42, -.15, .35)
        else: s.hit('temple bell', at(1), .15, .505, 2.8, .5, .9)
        s.run('bells', 'D4' if i in (0, 1, 3, 4) else 'A4' if i in (5, 7) else 'G4', at(0), 0, .70, 5, -.3, far=.8)
    for tune, z in ((CHANT, 1), (ABOVE, .8)):
        song(s, tune, b, 'trombones', .80 * z, .3, .55, over=.18)
        song(s, tune, b, 'cellos', .62 * z, .1, .5, over=.18)
        song(s, tune, b, 'horns', .56 * z, -.35, .7, over=.18)
        k = 0
        for n, long in (w.split(':') for w in tune.split()):  # and behind them, who walks
            s.add(choir(keys(n), float(long) * b + .5, .18, .5, 'ou', 9), k * b, .34 * z, far=.8)
            k += float(long)
    return s.out(3.2, .5, 1.2, drive=.35)


def procession_pulse():
    s, e = sheet(MARCHED, 8), .3
    for i, t, at in bars(s, MARCHED):
        low, mid = STATIONS[i]
        root, five = mid.split()[0][:-1], mid.split()[1][:-1]
        if root == 'C' and five == 'F': root, five = 'F', 'C'
        for k in range(9):
            z = (1, .5, .62)[k % 3] * (1.15 if k == 0 else 1)
            s.run('cellos short', (low, five + ('2' if five not in 'CDE' else '3'), root + '3')[k % 3], t + k * e, 0, .66 * z, .6, .3, far=.4)
            s.run('harp', (root + '3', five + '4', root + '4', five + '4', root + '5', five + '5', root + '5', five + '4', root + '4')[k], t + k * e, 0, .34 * z, 1.8, -.3, far=.6)
            if k in (0, 2, 3, 5, 6, 8): s.hit('tom low soft' if k % 3 == 0 else 'tom soft', t + k * e, .62 * z, D_TOM * (1 if k % 3 == 0 else 1.12), .8, .15, .45)
            s.hit('frame tap', t + k * e, .12 * z, .8, .4, .5, .4)
        s.play('violins trem', f'{root}5 {five}5', t, 2.7 + .2, .36, .5, .4, lambda k: .5 + .5 * np.sin(np.pi * k), -.3, .7, wide=.4).play('violas', f'{root}4 {five}4', t, 2.7 + .2, .30, .4, .4, None, .1, .6, wide=.3)
        s.hit('temple bell small', at(1.5 + i % 2), .07, D_GONG, 1.5, .55, .9)
        if i % 2 == 1: s.hit('cymbal bowed', at(1), .10, 1, 2.2, -.4, .8)
        if i % 4 == 3: s.hit('drum roll', at(1), .3, D_DRUM, 1.75, far=.5)
    return s.out(2.8, .48, drive=.25)


def procession_glory():
    s, b = sheet(MARCHED, 8), .9
    for i, t, at in bars(s, MARCHED):
        low, mid = STATIONS[i]
        s.play('trombones', mid, t, 3 * b + .1, .6, .05, .3, lambda k: .6 + .4 * np.exp(-k * 4) + .1 * k, .35, .5, wide=.15).play('tuba', low, t, 3 * b, .5, .05, .3, STAB, .25)
        kettle(s, low, t, .5, 2.0)
        s.add(choir([k + 12 for k in keys(mid)] + keys(mid)[1:], 3 * b + .5, .25, .5, 'oa', 6), t, .42, far=.8)
        if i % 4 == 0: s.hit('crash', t, .22, .9, 4, far=.55)
        if i % 4 == 3: s.rise('cymbal grows slowly', at(3) - .02, 2.4, .36).rise('drum grows', at(3), 1.6, .3, D_DRUM)
    song(s, HYMN, b, 'horns', 1.0, -.15, .55, over=.08)
    song(s, HYMN, b, 'violins', .62, -.4, .6, over=.1)
    song(s, HYMN, b, 'violins', .34, -.3, .6, up=1, over=.1)
    song(s, HYMN, b, 'violas', .5, .15, .5, over=.1)
    for i, n in enumerate((NAME + ' ' + NAME).split()): s.run('bells', n, i * 3 * b, 0, .26, 4, .4, far=.8).run('tree', n[0] + '6', i * 3 * b, 0, .10, 2, .4, far=.9)  # it carries the name, a letter for each station
    return s.out(3.0, .5, drive=.35)


# The chase: sixteen quick steps to the bar, leaning on three, three, three, three, two and two, and brass that answers.
CHASE = (.1, 16)
CHASED = ['D2 D3 E3 F3 E3 G3 A3', 'D2 D3 E3 F3 E3 A3 G3', 'C2 C3 D3 E3 D3 G3 E3', 'C2 C3 D3 E3 G3 E3 D3', 'Bb1 Bb2 C3 D3 C3 F3 D3', 'Bb1 Bb2 D3 F3 D3 F3 A3', 'F2 F3 G3 A3 G3 C4 A3', 'C2 C3 E3 G3 E3 G3 E3',
          'D2 D3 E3 F3 E3 G3 A3', 'D2 D3 F3 A3 F3 D4 A3', 'G2 G3 A3 D4 A3 G3 A3', 'A2 A3 D4 E4 D4 E4 A3']
LEAN = (0, 3, 6, 9, 12, 14)
FLIGHT = 'D4:6 F4:6 E4:4 A4:10 G4:6 E4:6 G4:6 C5:4 D5:12 C5:4 D5:6 A4:6 F4:4 D4:10 F4:6 A4:6 G4:6 F4:4 G4:12 E4:4 D4:6 F4:6 A4:4 D5:10 C5:6 A4:6 D5:6 C5:4 D5:8 E5:8'


def chase_ground():
    s = sheet(CHASE, 12)
    for i, t, at in bars(s, CHASE):
        low, *run = CHASED[i].split()
        root = low.replace('1', '2')
        for k in range(16):
            if k in LEAN:
                n, z = run[LEAN.index(k)], 1.12 if k == 0 else .95
                s.run('cellos short', n, at(k), 0, .72 * z, .34, .25, far=.3).run('violins short', n[:-1] + str(int(n[-1]) + 1), at(k), 0, .46 * z, .3, -.4, far=.4)
            else: s.run('cellos short', root.replace('2', '3') if root[0] in 'DC' else root, at(k), 0, .32 * (1, .85)[k % 2], .24, .3, far=.25)
            s.hit('frame dry' if k % 2 == 0 else 'frame tap', at(k), (.22, .12, .16, .12)[k % 4], 1.15, .22, .5, .25)
        s.play('bass', low, t, 1.6 + .1, .62, .03, .12, lambda k: .6 + .4 * np.exp(-k * 6), far=.3).play('cellos trem', root, t, 1.6 + .1, .42, .05, .12, lambda k: .6 + .4 * k, .15, .4)
        for k, w, z, p in ((0, 'tom low', .85, 1), (3, 'tom low', .55, 1), (6, 'tom', .6, 1.12), (9, 'tom low', .55, 1), (12, 'tom', .66, 1.12), (14, 'tom', .72, 1.26)): s.hit(w, at(k), z, D_TOM * p, .5, -.1 + .05 * k, .3)
        s.hit('drum', at(0), .75, D_DRUM, .9, far=.3).hit('drum soft', at(9), .5, D_DRUM, .7, far=.3)
        if i % 4 == 3:
            for k in (8, 10, 11, 13, 15): s.hit('tom' if k % 2 else 'tom low', at(k), .35 + .03 * k, D_TOM * (1.12 if k % 2 else 1), .4, far=.3)
        # the brass: a blow with the first step, and an answer at the end of every other bar
        if i % 4 == 0: s.play('trombones', f'{run[0]} {run[0][:-1]}2', t, .5, 1.05, .015, .2, STAB, .35, .45, loose=0).play('horns', run[0], t, .5, .5, .015, .2, STAB, -.3, .6, loose=0)
        if i % 2 == 1:
            for k, n, z in ((10, run[4], .8), (12, run[4], .95), (14, run[5], 1.1)): s.play('trombones', n, at(k), .19, 1.15 * z, .012, .05, STAB, .35, .45, loose=0).play('horns', n, at(k), .19, .85 * z, .012, .05, STAB, -.3, .55, loose=0)
            s.play('tuba', low, at(12), .36, .6, .02, .1, STAB, .2, loose=0)
    return s.out(1.5, .34, drive=.35)


def chase_pulse():
    s = sheet(CHASE, 12)
    for i, t, at in bars(s, CHASE):
        low, *run = CHASED[i].split()
        a = [n[:-1] for n in run]
        high = [a[0] + '5', a[2] + '5', a[4] + '5', a[2] + '5']
        for k in range(16):
            z = 1 if k in LEAN else .45
            s.run('violins short', high[k % 4] if k % 8 < 6 else a[1] + '5', at(k), 0, .34 * z, .26, -.4, far=.4)
            if k % 2 == 0: s.run('violins short', a[0] + '4', at(k), 0, .22 * z, .26, -.2, far=.35)
            if k in LEAN: s.hit('dum', at(k), .34, 1.1, .4, .35, .3)
            else: s.hit('ka' if k % 2 else 'tek', at(k), .13, 1.05, .25, .45, .3)
        for k in (4, 12): s.hit('frame small', at(k), .42, 1.05, .5, -.45, .4).hit('anvil soft', at(k), .09, 1.5, .5, -.4, .6)
        if i % 2 == 0:  # the horns call over the hill
            for k, long, n in ((0, 3, a[0] + '4'), (3, 3, a[2] + '4'), (6, 8, a[4] + '4')): s.play('horns', n, at(k), long * .1 + .04, .62, .02, .1, STAB if long < 8 else FALL, -.2, .65, loose=0)
        s.play('violas', f'{a[0]}4 {a[4]}4', t, 1.7, .34, .05, .15, lambda k: .6 + .4 * k, .1, .5, wide=.3)
    return s.out(1.6, .4, drive=.25)


def chase_glory():
    s = sheet(CHASE, 12)
    for i, t, at in bars(s, CHASE):
        low, *run = CHASED[i].split()
        a = [n[:-1] for n in run]
        mid = {'D': 'A2 D3 F3', 'C': 'G2 C3 E3', 'B': 'Bb2 D3 F3', 'F': 'A2 C3 F3', 'G': 'G2 D3 A3', 'A': 'A2 D3 E3'}[low[0]]
        for k, long in ((0, 6), (6, 6), (12, 4)): s.play('trombones', mid, at(k), long * .1 + .02, .58, .015, .08, STAB, .35, .5, wide=.15, loose=0)
        s.play('tuba', low, t, 1.6, .5, .03, .2, STAB, .25)
        for k in (0, 6, 12): kettle(s, low, at(k), .42 if k == 0 else .3, .8)
        s.play('violins trem', f'{a[0]}5 {a[4]}5', t, 1.7, .34, .05, .15, lambda k: .6 + .4 * k, -.35, .6, wide=.35)
        s.add(choir(keys(mid)[1:] + keys(a[4] + '4'), 1.6 + .4, .12, .4, 'oa', 5), t, .34, far=.8)
        if i % 4 == 0: s.hit('crash soft', t, .3, 1, 2.6, far=.5)
        if i % 4 == 3: s.rise('cymbal grows', at(16) - .02, 1.4, .34)
    song(s, FLIGHT, .1, 'horns', 1.0, -.15, .55, over=.03)
    song(s, FLIGHT, .1, 'violins', .6, -.4, .5, over=.04)
    song(s, FLIGHT, .1, 'violins', .36, -.3, .5, up=1, over=.04)
    return s.out(2.1, .44, drive=.4)


# The morning: a harp that never stops, wide strings and a flute, with hardly a drum. All its chords are bright or open.
MORNING = (.165, 16)
SKY = [('D2', 'D3 A3 D4 E4 A4 D5 E5 A5'), ('F2', 'F3 C4 F4 G4 A4 C5 F5 A5'), ('C2', 'C3 G3 C4 E4 G4 C5 E5 G5'), ('G2', 'G3 D4 G4 A4 D5 G5 A5 D6'),
       ('D2', 'D3 A3 D4 E4 A4 D5 E5 A5'), ('Bb1', 'Bb2 F3 Bb3 D4 F4 A4 D5 F5'), ('C2', 'C3 G3 C4 E4 G4 C5 E5 G5'), ('A2', 'A2 E3 A3 D4 E4 G4 A4 D5')]
LIGHT = 'E4:6 D4:2 A4:8 G4:4 A4:4 C5:8 G4:6 E4:2 D4:4 E4:4 D4:6 G4:2 A4:8 D5:6 C5:2 A4:8 D5:6 C5:2 A4:4 F4:4 G4:4 E4:4 G4:4 C5:4 D5:8 A4:8'


def morning_ground():
    s, e = sheet(MORNING, 8), MORNING[0]
    for i, t, at in bars(s, MORNING):
        low, tones = SKY[i]
        a, bar = tones.split(), 16 * e
        way = (0, 1, 2, 3, 4, 5, 6, 7, 6, 4, 5, 3, 4, 2, 3, 1)
        for k, n in enumerate(way):
            z = (1, .72, .8, .72)[k % 4]
            s.run('harp', a[n], at(k), 0, 1.0 * z, 1.5, -.35 + .1 * n, far=.4)
            if k % 2 == 0: s.run('harp', [q + 12 for q in keys(a[(n + 3) % 8])], at(k), 0, .55 * z, 1.4, .5 - .1 * n, far=.5).run('violins short', a[n], at(k), 0, .30 * z, .3, -.4, far=.6)
        s.run('harp', low, at(0), 0, .9, 2.6, 0, far=.4).play('bass', low, t, bar + .5, .75, .12, .5, far=.35).play('cellos', f'{a[0]} {a[1]}', t, bar + .5, .6, .15, .5, lambda k: .75 + .25 * np.sin(np.pi * k), .25, .5, wide=.2)
        s.play('violas', f'{a[3]} {a[4]}', t, bar + .5, .42, .3, .5, HILL, -.1, .55, wide=.3).play('violins', f'{a[5]} {a[7]}', t, bar + .5, .44, .3, .5, HILL, -.35, .6, wide=.3)
        s.hit('drum soft', at(0), .62, D_DRUM, 1.8, far=.45).hit('drum soft', at(10), .24, D_DRUM, 1.2, far=.45)
        for k, n in ((0, 4), (6, 5), (12, 7)): s.run('tree', a[n][:-1] + '6', at(k), 0, .28, 1.2, .45 - .06 * k, far=.8)  # dew
        if i % 4 == 0: s.hit('chimes up', at(0), .24, 1, 3, .35, .7).hit('timpani D', at(0), .26, D_TIMPANI, 1.8, far=.55)
        if i % 4 == 3: s.rise('cymbal grows', at(16), 1.3, .13)
    for i, tune in ((0, 'A5:6 G5:2 E5:8 -:4 D5:2 E5:2 G5:4 A5:4'), (2, 'G5:8 E5:4 D5:4 A4:12'), (4, 'A5:6 G5:2 E5:8 -:4 D5:2 E5:2 F5:4 A5:4'), (6, 'G5:6 E5:2 C5:4 D5:4 E5:12')):
        song(s, f'-:{i * 16} ' + tune, e, 'flute', 1.0, .2, .6, over=.06)
        song(s, f'-:{i * 16} ' + tune, e, 'violins', .26, -.2, .6, over=.06)
    return s.out(2.6, .5, .9, drive=.25)


def morning_pulse():
    s, e = sheet(MORNING, 8), MORNING[0]
    for i, t, at in bars(s, MORNING):
        low, tones = SKY[i]
        a = tones.split()
        for k in range(16):
            z = (1, .4, .6, .45)[k % 4] * (1.1 if k in (0, 6, 12) else 1)
            s.run('violins short', a[(4, 5, 6, 5, 7, 5, 6, 5)[k % 8]], at(k), 0, .30 * z, .36, -.4, far=.45)
            if k % 2 == 0: s.run('cellos short', a[(0, 1, 2, 1)[k // 2 % 4]], at(k), 0, .46 * z, .45, .3, far=.35)
            s.hit('pebbles', at(k), .10 * z, 1.9, .16, .55, .3)
        for k, z in ((0, 1), (6, .7), (10, .55), (12, .8)): s.hit('frame', at(k), .42 * z, .95, .9, .2, .4).hit('dum', at(k), .22 * z, 1, .5, .2, .35)
        for k in (4, 12): s.hit('frame small', at(k), .26, 1, .4, -.35, .4).hit('log high', at(k), .16, .94, .4, -.5, .5)
        s.play('horns', [k - (12 if k > 62 else 0) for k in keys(f'{a[2]} {a[4]}')], t, 16 * e + .2, .34, .25, .5, lambda k: .6 + .4 * np.sin(np.pi * k), -.3, .7, wide=.2).play('vibes', a[5], t, 2.6, .12, .3, 1.0, HILL, .4, .8)
    return s.out(2.2, .45, drive=.2)


def morning_glory():
    s, e = sheet(MORNING, 8), MORNING[0]
    for i, t, at in bars(s, MORNING):
        low, tones = SKY[i]
        a, bar = tones.split(), 16 * e
        mid = [k - (12 if k > 60 else 0) for k in keys(' '.join(a[1:4]))]
        s.play('trombones', mid, t, bar + .15, .5, .08, .3, lambda k: .65 + .35 * np.exp(-k * 4) + .1 * k, .35, .5, wide=.15).play('tuba', low, t, bar + .1, .44, .06, .3, STAB, .25)
        s.play('violins trem', f'{a[5]} {a[6]}', t, bar + .2, .34, .15, .3, lambda k: .6 + .4 * np.sin(np.pi * k), -.35, .6, wide=.35)
        kettle(s, low, t, .4, 1.8)
        s.add(choir(keys(' '.join(a[2:5])), bar + .5, .3, .5, 'aa', 5), t, .34, far=.8)
        if i % 4 == 0: s.hit('crash soft', t, .26, 1, 3.4, far=.55)
        if i % 4 == 3: s.rise('cymbal grows slowly', at(16) - .02, 2.2, .32).run('harp', up(0, 10), at(16) - 10 * .06, .06, .34, 1.8, .2, .6, .6, .06)
    song(s, LIGHT, e, 'horns', 1.0, -.15, .55, over=.06)
    song(s, LIGHT, e, 'violins', .72, -.4, .55, up=1, over=.08)
    song(s, LIGHT, e, 'cellos', .4, .25, .5, over=.08)
    return s.out(2.6, .5, drive=.3)


# ---- and how each of them is called: the two blows and the two letters of `start`, but the hands of the music that comes, which is there at 1.2 s

def letters(s, size=.95, second=.30, long=.85): return theme(s, [('A3', 0, second + .02), ('D4', second, long)], size)


def start_dance():
    s, e, at = Score(3.4), .16, 1.2
    letters(blow(s, 0, .95)).hit('stones fall', .02, .4, .7, 1.0, .2, .4, high=5000)
    tutti(s, 0, .5, 'D1 D2', 'A2 D3', 'D5 A5', .75, STAB, .02, 1.1, .2)
    for k, (n, z) in enumerate((('D3', .6), ('E3', .5), ('F3', .7), ('G3', .6), ('A3', .8))):  # five eighths, and the sixth is the first of the dance
        t = at - (5 - k) * e
        s.run('cellos short', n, t, 0, .8 * z, .4, .25).run('violins short', n[0] + '4', t, 0, .5 * z, .35, -.35).hit('dum', t, .6 * z, 1 + .12 * (k % 2), .5, .1, .3).hit('tek', t + e / 2, .3 * z, 1, .3, .35, .3)
        if k % 2 == 0: s.hit('tom low', t, .5 * z, D_TOM, .6).hit('log low', t, .4 * z, 146.8 / 108.3, .4, -.4, .4)
    s.rise('cymbal grows', at, .6, .18).hit('dum', at, .5, 1, .6).hit('drum', at, .6, D_DRUM, 1.0).hit('frame', at, .4, .95, .9, -.3).run('cellos short', 'D2 D3', at, 0, .6, .5).play('violas', 'A3 D4', at, .8, .3, .02, .5, FALL, -.2)
    return s.out(2.0, .5, drive=.35)


def start_procession():
    s, at = Score(5.0), 1.2
    letters(blow(s, 0, 1.2, .5), 1.0, .6, 1.5).hit('gong', 0, .5, D_GONG / 2, 4.5, far=.5).hit('thunder', 0, .45, .7, 3.6, high=700, start=.75).hit('stones fall', .02, .4, .6, 1.4, .2, .5, high=4000)
    tutti(s, 0, 1.0, 'D1 D2', 'A2 D3', 'D4 A4', .75, STAB, .02, 1.2, .4)
    s.hit('drum', .6, 1.0, D_DRUM, 1.6, far=.5).hit('slab', .6, .5, .55, .8, far=.6, high=3000).hit('chain', .63, .2, .7, .7, .3, .6).play('trombones', 'D3 A2', .6, 1.2, .55, .03, .6, STAB, .3)
    s.back(O.bend(O.load(O.find(O.NOISES['gong warm'])[0])[:int(2 * SR)].astype(float), D_GONG / 2), at, .6, far=.5).run('bells', 'D4', at, 0, .3, 3.5, far=.8).hit('drum', at, .8, D_DRUM, 2, far=.5)
    s.add(choir(keys('D2 A2 D3'), 3.4, .3, 2.0, 'ou', 8), .1, .5, far=.8).play('tuba', 'D2', .02, 2.2, .5, .1, 1.2, FALL, .2)
    return s.out(3.4, .58, 1.2, .35)


def start_chase():
    s, e, at = Score(3.2), .1, 1.2
    letters(blow(s, 0, 1.0), .95, .25, .6).hit('crash soft', 0, .22, .9, 1.6, far=.5)
    tutti(s, 0, .4, 'D1 D2', 'A2 D3', 'D5 A5', .8, STAB, .02, 1.2, .12)
    for k, n in enumerate('D3 D3 E3 F3 G3 A3 C4 E4'.split()):  # eight quick steps that climb
        t, z = at - (8 - k) * e, .5 + .07 * k
        s.run('cellos short', n, t, 0, .9 * z, .3, .25).run('violins short', n[0] + str(int(n[1]) + 1), t, 0, .75 * z, .28, -.35).hit('tom' if k % 2 else 'tom low', t, .75 * z, D_TOM * (1.12 if k % 2 else 1), .4).hit('frame dry', t, .3 * z, 1.1, .2, .4)
    for k, n in ((4, 'D3'), (6, 'E3')): s.play('trombones', n, at - (8 - k) * e, .18, .9, .012, .05, STAB, .35, .45, loose=0).play('horns', n, at - (8 - k) * e, .18, .7, .012, .05, STAB, -.3, .5, loose=0)
    s.rise('cymbal grows', at, .8, .32).hit('drum', at, .8, D_DRUM, .9).hit('tom low', at, .6, D_TOM, .6).play('trombones', 'D3 D2', at, .5, .8, .015, .3, STAB, .3).run('cellos short', 'D2 D3', at, 0, .6, .4)
    return s.out(1.8, .45, drive=.4)


def start_morning():
    s, at = Score(4.2), 1.2
    letters(blow(s, 0, .7), .85)
    tutti(s, 0, .9, 'D2', 'A2 D3', 'D5 E5 A5', .7, STAB, .02, .8, .5)
    s.run('harp', 'D3 A3 D4 E4 G4 A4 C5 D5 E5 G5 A5 D6', .3, .075, .6, 2.0, wide=.7, far=.55, up=.06).run('harp', 'A3 D4 E4 A4 D5 E5 A5', .62, .08, .4, 1.8, wide=-.6, far=.6, up=.06)
    s.play('violins trem', 'D5 E5 A5', .25, at - .2, .5, .3, .06, SWELL, -.3, wide=.4).play('violas', 'D4 A4', .25, at - .15, .4, .3, .1, SWELL, .15).rise('cymbal grows', at, 1.0, .3).hit('chimes up', at - .35, .36, 1, 2.6, .35, .7)
    s.hit('drum soft', at, .8, D_DRUM, 1.6).hit('timpani D', at, .4, D_TIMPANI, 1.4, far=.5).run('harp', 'D3 A3 D4 A4 E5', at, .012, .5, 2.0, far=.5).play('cellos', 'D3 A3', at, 1.6, .4, .05, 1.0, FALL, .2).play('violins', 'E5 A5', at, 1.7, .4, .08, 1.1, FALL, -.3).hit('crash soft', at, .14, 1, 2, far=.6)
    return s.out(2.8, .58, drive=.25)


def turn():
    """In a long work one music gives way to another: the hall breathes in for 1.2 s, and the other one is there."""
    s, at = Score(3.6), 1.2
    s.rise('cymbal grows', at, 1.15, .5).rise('drum grows', at, 1.15, .55, D_DRUM).hit('timpani roll', 0, .34, D_TIMPANI * 142.8 / 141.4, 1.25, far=.4).back(O.bend(O.load(O.find(O.NOISES['gong warm'])[0])[:int(1.6 * SR)].astype(float), D_GONG), at, .5, far=.5)
    s.play('violins trem', 'A4 D5 E5', 0, at + .02, .6, .3, .04, SWELL, -.3, wide=.4).play('cellos trem', 'D3 A3', 0, at + .02, .6, .3, .04, SWELL, .3).play('horns', 'D3 A3', .1, at - .08, .5, .3, .05, SWELL, -.2)
    s.run('harp', 'D4 E4 G4 A4 C5 D5 E5 G5 A5 C6 D6 E6', .2, .082, .4, 1.6, wide=.7, far=.6, up=.07)
    for k in range(4): s.hit('tom' if k % 2 else 'tom low', at - .4 + .1 * k, .4 + .08 * k, D_TOM * (1.12 if k % 2 else 1), .5)
    blow(s, at, .8).hit('crash soft', at, .26, .95, 2.2, far=.5)
    tutti(s, at, 1.1, 'D2', 'A2 D3', 'A4 D5', .5, FALL, .02, .8, .8)
    return s.hush(at, .05, .4).out(2.4, .52, drive=.35)


# ---- what is always there

def hum():
    """The Monolith at work, eight seconds that turn round: a breath as old as the stone, and its heart."""
    s = Score(8, True)
    x = O.load(O.find(O.NOISES['didgeridoo'])[0]).astype(float)
    x = O.bend(x / np.abs(x).max(), D_DIDGERIDOO)
    s.add(lift(x, min(9.2, len(x) / SR), 1.2, 1.2), 0, .55, far=.35)
    s.play('bass', 'D2', 0, 9.2, .5, 1.2, 1.2, far=.4).play('cellos', 'A2', 0, 9.2, .3, 1.2, 1.2, None, .2, .5).play('cellos', 'D3', 4, 9.2, .24, 2, 2, HILL, -.2, .6)
    s.add(choir(keys('D2 A2 D3'), 9.2, 1.2, 1.2, 'uo', 6), 0, .4, far=.7).hit('cymbal bowed', 3.2, .05, .75, 5, .3, .8)
    for b in (0, 2, 4, 6): s.hit('drum soft', b, .5, D_DRUM, 1.4, far=.4).hit('drum soft', b + .3, .26, D_DRUM, 1.0, far=.4).hit('slab', b + 1, .1, .6, far=.6)
    return s.out(2.8, .45, 1.4)


def geode():
    """Crystal singing by itself, as a wet finger on the rim of a glass."""
    s, r = Score(4.8), O.R
    a = r.permutation(['A5', 'D6', 'E5', 'G5'])[:3]
    s.play('vibes', a[0], 0, 3.0, .3, .5, 1.6, HILL, -.4, .9).play('glasses', a[1], .5, 3.2, .4, .7, 1.7, HILL, .3, .9).play('psaltery', a[2], 1.2, 2.4, .14, .6, 1.4, HILL, .1, 1)
    s.hit('bell tree', r.uniform(.2, 1), .08, 1, 2, r.uniform(-.5, .5), .9).run('tree', r.choice(['D6', 'E6', 'C6']), r.uniform(.8, 1.6), 0, .1, 2, .3, far=1)
    return s.out(3.4, .85)


# ---- the small ones

def queued():
    """One more on the list, while the music plays: the pen, and two fingers on the table. It is not a beginning, so it calls nobody."""
    s, n = Score(1.5), TAKE % 4
    s.hit('paper', 0, .5, O.R.uniform(1.0, 1.25), .22, far=.25).hit('leaf', .05, .2, O.R.uniform(1.0, 1.2), pan=.2, far=.3)
    s.hit('frame tap', .17, .42, (1, .95, 1.05, .9)[n], .5).hit('wood', .17, .2, .95, .3, far=.3).hit('drum soft', .32, .42, D_DRUM, .8).hit('frame tap', .32, .3, .85, .5)
    s.run('cellos short', ('D3', 'A2', 'D3', 'A3')[n], .17, 0, .42, .5).run('cellos short', ('A3', 'D3', 'E3', 'D3')[n], .32, 0, .5, .6).run('harp', ('D4 A4', 'A4 D5', 'D4 E4', 'A4 D4')[n], .17, .15, .34, 1.1, far=.5)
    return s.out(1.3, .4)


def note():
    """A page of the bar: a harp, bows, and skin under them."""
    s = Score(1.8)
    s.run('harp', 'A4', 0, 0, .55, 1.5, far=.5).run('violins short', 'A4', 0, 0, .3, .5).run('cellos short', 'A3', 0, 0, .34, .5).hit('frame tap', 0, .34, 1, .5).play('vibes', 'A5', 0, 1.4, .08, .1, .9, FALL, .3, .9).play('violas', 'A4', .02, 1.1, .2, .06, .8, FALL, -.2, .7)
    return s.out(1.8, .5)


def write():
    s = Score(.7)
    s.hit('paper', 0, .5, O.R.uniform(1.2, 1.6), .16, far=.3).run('tree', 'A6', .01, 0, .22, .5, far=.8)
    return s.out(.9, .5)


def touch():
    s = Score(.7)
    s.hit('click', 0, .5, .9, .3).hit('frame tap', 0, .5, 1, .4).run('harp', 'A5', .004, 0, .2, .4, far=.5).hit('strap', .0, .2, 1.1, .3)
    return s.out(.7, .35)


def far():
    """A block leaves for far away: a string let go, a short breath, and wood that answers from the other side. It comes many times in a row, so it is small, and every one of them is another. Only re and la, for the game moves it along the scale."""
    s, n = Score(1.3), TAKE % 5
    s.run('harp', ('D5 A5', 'A4 D5', 'A5 D6', 'A4 A5', 'D5 D6')[n], 0, (.05, .06, .045, .055, .05)[n], .34, .8, wide=.3, far=.4, up=.1).hit('strap', 0, .2, O.R.uniform(1.1, 1.3), .3, pan=-.1)
    s.add(wind(.3, 500, 2400, .55, .5), .01, .17, far=.5).hit(('log high', 'frame small', 'log high', 'tek', 'frame small')[n], .13, .3, (.94, 1.0, 1.06, .8, .9)[n], .4, pan=O.R.uniform(-.2, .2), far=.6)
    s.hit('chimes', .12, .05, O.R.uniform(1.1, 1.3), .6, .3, .8)
    if n in (1, 3): s.play('psaltery', 'A5', .06, .5, .1, .03, .4, FALL, .2, .8)
    return s.out(1.2, .42)


def far_back():
    """And comes back: the same string from the top, and the hand that catches it."""
    s, n = Score(1.2), TAKE % 3
    s.add(wind(.3, 2200, 450, .5, .3), 0, .17, far=.5).run('harp', ('A5 D5', 'D5 A4', 'D6 A5')[n], .02, .06, .3, .8, wide=-.3, far=.5).hit('cloth', .12, .34, O.R.uniform(1.0, 1.15), .4).hit('frame tap', .13, .34, (.9, 1, .95)[n], .4, far=.3)
    return s.out(1.1, .4)


def learnt():
    """A lesson done: the name, among friends."""
    s = Score(4.2)
    s.hit('frame', 0, .4, 1, .8).hit('tom soft', .24, .3, D_TOM * 1.12, .6).hit('drum soft', .48, .85, D_DRUM, 1.8).hit('timpani D', .48, .3, D_TIMPANI, 1.6, far=.5).hit('frame', .48, .5, .9, 1)
    theme(s, [('A3', 0, .2), ('D4', .16, .2), ('E4', .32, .2), ('A4', .48, 1.9)], .75)
    theme(s, [('A4', 0, .2), ('D5', .16, .2), ('E5', .32, .2), ('A5', .48, 2.0)], .4, 'flute', .2, .7)
    s.run('harp', NAME, 0, .16, .5, 2.6, far=.6).run('harp', 'D3 A3 D4 F#4 A4 D5 F#5 A5', .48, .05, .42, 2.8, far=.6).play('cellos', 'D3 A3', .48, 2.6, .5, .05, 1.6, FALL, .2).play('violas', 'D4 F#4', .48, 2.7, .42, .06, 1.6, FALL, .2).play('violins', 'A4 D5 F#5', .48, 2.8, .46, .08, 1.7, FALL, -.3, wide=.2)
    s.hit('chimes up', .5, .3, 1, 2.8, .3, .7).hit('crash soft', .48, .1, 1, 2, far=.6).add(choir(keys('D4 F#4 A4'), 2.8, .3, 1.8, 'oa'), .48, .24, far=.9)
    return s.out(2.8, .6, drive=.2)


# name: (how it is made, how loud its loudest moment is, how many there are, for one ear / both)
BOTH, ONE, WIDE = 'both', 'one', 'wide'
RUNES = ('plate', 'plain', 'wind', 'slope', 'sprout', 'well', 'moss', 'river', 'mountain', 'pebble', 'chip', 'compass', 'trail', 'seed', 'reap', 'rain', 'tide')
HELD = ('plate', 'plain', 'wind', 'moss', 'pebble', 'chip', 'seed', 'reap', 'rain', 'rub')  # what goes on for as long as the button is down; the last one is the eraser
TONES = ('harp', 'glass', 'pluck', 'flute', 'bow')
ALL = {
    'grimoire/open': (open_, -18, 1, BOTH), 'grimoire/close': (close, -18, 1, BOTH), 'grimoire/float': (float_, -20, 1, BOTH), 'grimoire/rise': (rise, -20, 3, BOTH), 'grimoire/alight': (alight, -22, 3, BOTH), 'grimoire/aloft': (aloft, -26, 1, WIDE), 'grimoire/page': (page, -23, 4, ONE),
    'grimoire/leaf_next': (lambda: leaf(1), -20, 2, WIDE), 'grimoire/leaf_back': (lambda: leaf(-1), -20, 2, WIDE), 'grimoire/awaken': (awaken, -12, 1, BOTH),
    'grimoire/draw': (stroke, -19, 2, BOTH), **{f'grimoire/draw_{r}': (lambda r=r: voice(r), -18.5, 2 + len(SINGERS), WIDE) for r in RUNES},
    **{f'grimoire/brush_{r}': (lambda r=r: brush(r), -24, 6, WIDE) for r in HELD}, **{f'grimoire/tone_{w}': (lambda w=w: tones(w), -21, 2, BOTH) for w in TONES},
    'grimoire/stake': (stake, -18.5, 3, BOTH), 'grimoire/mirror': (mirror, -18, 2, WIDE), 'grimoire/copy': (copy, -15.5, 1, BOTH), 'grimoire/link': (link, -17, 1, BOTH),
    'grimoire/charge': (charge, -16.5, 1, BOTH), 'grimoire/erase': (erase, -19, 1, BOTH), 'grimoire/note': (note, -20, 2, WIDE), 'grimoire/write': (write, -25, 3, WIDE),
    'grimoire/far': (far, -23, 5, BOTH), 'grimoire/far_back': (far_back, -23, 3, BOTH),
    'grimoire/queued': (queued, -20.5, 4, WIDE),
    'grimoire/touch': (touch, -22, 3, WIDE), 'grimoire/refuse': (refuse, -19, 1, WIDE),
    'work/start': (start, -13, 1, BOTH), 'work/rewind': (rewind, -15.5, 1, BOTH), 'work/deliver': (deliver, -13, 1, BOTH), 'work/finish': (finish, -11.5, 1, BOTH), 'work/done': (done, -16, 1, WIDE), 'work/fail': (fail, -16.5, 1, BOTH),
    'work/cut': (cut, -21, 9, ONE), 'work/land': (land, -20.5, 9, ONE), 'work/note': (tone, -20, 3, ONE), 'work/lift': (house_lifts, -14, 1, ONE), 'work/let_down': (house_lands, -12, 1, ONE),
    'work/ground': (ground, -20, 1, WIDE), 'work/pulse': (pulse, -21.5, 1, WIDE), 'work/glory': (glory, -18, 1, WIDE),
    # The other musics of the work, how each is called, and how one gives way to another. client/Music.java knows how long a turn of each is, and its step.
    'work/dance_ground': (dance_ground, -19.5, 1, WIDE), 'work/dance_pulse': (dance_pulse, -21.5, 1, WIDE), 'work/dance_glory': (dance_glory, -18, 1, WIDE),
    'work/procession_ground': (procession_ground, -19, 1, WIDE), 'work/procession_pulse': (procession_pulse, -21, 1, WIDE), 'work/procession_glory': (procession_glory, -17, 1, WIDE),
    'work/chase_ground': (chase_ground, -19, 1, WIDE), 'work/chase_pulse': (chase_pulse, -22, 1, WIDE), 'work/chase_glory': (chase_glory, -18, 1, WIDE),
    'work/morning_ground': (morning_ground, -18, 1, WIDE), 'work/morning_pulse': (morning_pulse, -21.5, 1, WIDE), 'work/morning_glory': (morning_glory, -17.5, 1, WIDE),
    'work/start_dance': (start_dance, -13, 1, WIDE), 'work/start_procession': (start_procession, -13, 1, WIDE), 'work/start_chase': (start_chase, -13, 1, WIDE), 'work/start_morning': (start_morning, -13.5, 1, WIDE),
    'work/turn': (turn, -17.5, 1, WIDE),
    'monolith/hum': (hum, -21, 1, ONE), 'geode/hum': (geode, -23, 3, ONE), 'story/debt_settled': (debt, -11, 1, BOTH), 'lesson/done': (learnt, -15.5, 1, WIDE),
}
MUSIC = {f'work/{who}{kind}' for who in ('', 'dance_', 'procession_', 'chase_', 'morning_') for kind in ('ground', 'pulse', 'glory')}
ROUND = MUSIC | {'monolith/hum', 'grimoire/aloft'}  # they turn round, so nothing may be added at their ends


def fits(name):
    """The blocks sing D E G A C over all of the music: nothing in it may lie half a tone under one of those. Half a tone over is a seventh with it, and does no harm."""
    wrong = sorted(k for k in O.SUNG if (k + 1) % 12 in {2, 4, 7, 9, 0})
    if wrong: raise ValueError(f'{name}: these keys clash with the five notes: {wrong}')


# ---- to the file

def polish(x, goal, turns):
    if turns:  # filtered as the circle it is
        f = np.fft.rfftfreq(len(x), 1 / SR)
        g = band(27, 16500, 3)(f) * lean()(f)
        x = np.fft.irfft(np.fft.rfft(x, axis=0) * (g[:, None] if x.ndim > 1 else g), len(x), axis=0)
    else:
        x = fir(x, lambda f: band(27, 16500, 3)(f) * lean()(f))
        x = (x.T * ease(np.arange(len(x)) / 40)).T
    for _ in range(3): x = limit(x * 10 ** ((goal - loud(x)) / 20), .84)
    return x


def save(path, x, wav):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    many = x.shape[1] if x.ndim > 1 else 1
    raw = x.astype('<f4').tobytes()
    base = ['ffmpeg', '-v', 'error', '-y', '-f', 'f32le', '-ar', str(SR), '-ac', str(many), '-i', '-']
    subprocess.run(base + ['-c:a', 'libvorbis', '-q:a', '4', '-map_metadata', '-1', '-fflags', '+bitexact', '-flags:a', '+bitexact', path], input=raw, check=True)
    if wav:
        to = os.path.join(wav, os.path.basename(os.path.dirname(path)) + '_' + os.path.basename(path)[:-3] + 'wav')
        subprocess.run(base + [to], input=raw, check=True)


def make(job):
    global TAKE
    name, i, wav = job
    TAKE = i
    how, goal, many, ears = ALL[name]
    O.sow(zlib.crc32(f'{name} {i}'.encode()))
    O.SUNG.clear()
    x, tail, told = how(), str(i + 1) if many > 1 else '', []
    if name in MUSIC: fits(name)
    for wide in ([False, True] if ears == BOTH else [ears == WIDE]):
        path = os.path.join(OUT, name + tail + ('_wide' if wide and ears == BOTH else '') + '.ogg')
        y = polish(x if wide else x.mean(1), goal, name in ROUND)
        save(path, y, wav)
        told.append(f'{os.path.relpath(path, OUT):32s} {len(y) / SR:5.2f} s  {loud(y):6.1f} LUFS  peak {20 * np.log10(np.abs(y).max()):5.1f} dB  {os.path.getsize(path) / 1024:5.0f} KB')
    return '\n'.join(told)


if __name__ == '__main__':
    args = sys.argv[1:]
    wav = args[(i := args.index('--wav')) + 1] if '--wav' in args else None
    if wav: del args[i:i + 2]
    if wav: os.makedirs(wav, exist_ok=True)
    O.fetch()
    jobs = [(n, i, wav) for n, (_, _, many, _) in ALL.items() for i in range(many) if not args or n in args or n.split('/')[1] in args]
    if not jobs: sys.exit('none of that name; there are: ' + ' '.join(ALL))
    with ProcessPoolExecutor(int(os.environ.get('JOBS', min(8, os.cpu_count() or 1)))) as ex:
        for told in ex.map(make, jobs): print(told, flush=True)
