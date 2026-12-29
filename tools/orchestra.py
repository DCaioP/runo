"""The instruments tools/sound.py plays: real ones, recorded by others and given to everybody (CC0, the public domain).

  Versilian Community Sample Library and VSCO 2 Community Edition, by Versilian Studios: strings, brass, flute, harp, drums, gongs, bells, glasses
  RPG Audio, by Kenney; 80 CC0 RPG SFX, 100 CC0 SFX and its second volume, by rubberduck: books, stones, wood, metal, glass, air

None of it is in this repository. The first run downloads what is used, about 550 MB (1.5 GB once decoded), to ~/.cache/runo-sound (or $RUNO_SOUNDS), always the same version."""
import glob, hashlib, io, json, os, re, subprocess, sys, urllib.parse, urllib.request, zipfile
from concurrent.futures import ThreadPoolExecutor
from functools import lru_cache
import numpy as np

SR = 48000
TAU = 2 * np.pi
HOME = os.environ.get('RUNO_SOUNDS') or os.path.join(os.environ.get('XDG_CACHE_HOME') or os.path.expanduser('~/.cache'), 'runo-sound')
R = np.random.default_rng(0)  # sown again for each sound, so that the same script always writes the same file


def sow(seed):
    global R
    R = np.random.default_rng(seed)
    return R


# ---- what is used, and from where

LIBRARY = {
    'VSCO-2-CE': ('52ceb8232052f43e60090dbdccc6eff7d0252ac2', [
        r'Strings/Violin Section/(susVib|Trem|Spic)/.*_v2', r'Strings/Viola Section/susvib/.*_v2', r'Strings/Cello Section/(susvib/.*_v3|trem/.*_v2|spic/.*_v2)', r'Strings/Solo Contrabass/SusVib/.*_v3',
        r'Brass/F Horn/sus/.*(_v[23]_|[DF]4_v1)', r'Brass/Tenor Trombone/sus/.*_v3', r'Brass/Tuba/sus/.*_v2', r'Woodwinds/Flute/expvib/.*_1\.', r'Percussion/Timpani/.*(Hit_v[34]|Roll_v[45])']),
    'VCSL': ('7f9e4b50cf48d03092cbcb8091c77bc67cd81409', [
        r'Concert Harp/.*_f\d?\.', r'Gong 1/.*(fff|_f|_p|scrape_mf)\.', r'Bass Drum 2/bassdrum_(hit_ff|hit_f|hit_m..|cresc_med|cresc_short|roll_fast_f)\.',
        r'Suspended Cymbal 1/susCymb1_(cresc_(1\.5|2|4)s|bow_\d+|hit_(f1|mp1|fff1))\.', r'Mark Trees/', r'Bell Tree/', r'Hand Bells, Nepalese/', r'Wine Glasses/.*Fast_1_[Mm]ain', r'Ocean Drum/OceanDrum_Sus_2',
        r'Frame Drum/', r'Tubular Bells 1/.*_f+_', r'Vibes_bowed', r'Psaltery.*LongBow', r'Didgeridoo/.*Sus\d', r'Tom [12]/.*Hit[MS]_v[34]', r'Slit Drum/', r'Clash Cymbals 1/.*(ff2|mf1)', r'Anvil/', r'Darbuka/'])}
PACKS = {'RPGsounds_Kenney': 'kenney', '80-CC0-RPG-SFX_0': 'rpg', '100-CC0-SFX_0': 'sfx', 'sfx_100_v2': 'sfx2'}


def ask(url):
    return urllib.request.urlopen(urllib.request.Request(url, headers={'User-Agent': 'Mozilla/5.0 (tools/orchestra.py)'}), timeout=120).read()


def fetch():
    """Brings what is missing."""
    want = []
    for repo, (at, which) in LIBRARY.items():
        told = os.path.join(HOME, repo + '-' + at[:8] + '.json')
        if not os.path.exists(told):
            os.makedirs(HOME, exist_ok=True)
            tree = json.loads(ask(f'https://api.github.com/repos/sgossner/{repo}/git/trees/{at}?recursive=1'))['tree']
            some = [t['path'] for t in tree if t['path'].endswith('.wav') and any(re.search(w, t['path']) for w in which) and not re.search('Miscellania|/temp/|Legacy (Snares|Toms)', t['path'])]
            with open(told, 'w') as f: json.dump(sorted(some), f)
        with open(told) as f: paths = json.load(f)
        want += [(f'https://raw.githubusercontent.com/sgossner/{repo}/{at}/{urllib.parse.quote(p)}', os.path.join(HOME, repo, p)) for p in paths if not os.path.exists(os.path.join(HOME, repo, p))]

    def one(job):
        url, to = job
        os.makedirs(os.path.dirname(to), exist_ok=True)
        data = ask(url)
        with open(to + '.part', 'wb') as f: f.write(data)
        os.replace(to + '.part', to)

    if want:
        print(f'downloading {len(want)} recordings to {HOME}', file=sys.stderr)
        with ThreadPoolExecutor(12) as ex: list(ex.map(one, want))
    for pack, short in PACKS.items():
        to = os.path.join(HOME, short)
        if os.path.isdir(to): continue
        with zipfile.ZipFile(io.BytesIO(ask(f'https://opengameart.org/sites/default/files/{pack}.zip'))) as z:
            os.makedirs(to + '.part', exist_ok=True)
            for n in z.namelist():
                if not n.endswith('.ogg'): continue
                with open(os.path.join(to + '.part', os.path.basename(n)), 'wb') as f: f.write(z.read(n))
        os.replace(to + '.part', to)
    told = os.path.join(HOME, 'tuning.json')
    if not os.path.exists(told):  # once, before many work at the same time
        for who in VOICES:
            for midi, path in voices(who): tuned(path, midi)
        with open(told, 'w') as f: json.dump(SHARP, f)


# ---- recordings

@lru_cache(None)
def find(pattern):
    got = sorted(glob.glob(os.path.join(HOME, pattern), recursive=True))
    if not got: raise FileNotFoundError(pattern)
    return got


@lru_cache(160)
def load(path):
    """Two channels, from the moment it begins to sound. Decoded once; kept beside the recordings."""
    kept = os.path.join(HOME, 'read', hashlib.md5(os.path.relpath(path, HOME).encode()).hexdigest() + '.npy')
    if os.path.exists(kept): return np.load(kept)
    raw = subprocess.run(['ffmpeg', '-v', 'error', '-i', path, '-f', 'f32le', '-ac', '2', '-ar', str(SR), '-'], capture_output=True, check=True).stdout
    x = np.frombuffer(raw, '<f4').reshape(-1, 2).copy()
    e = np.abs(x).max(1)
    x = x[max(0, int(np.argmax(e > e.max() * .04)) - 40):]
    x[:40] *= np.linspace(0, 1, 40, dtype='f4')[:, None]
    os.makedirs(os.path.dirname(kept), exist_ok=True)
    np.save(f'{kept}.{os.getpid()}.npy', x)
    os.replace(f'{kept}.{os.getpid()}.npy', kept)
    return x


def bend(x, k):
    """The same recording k times as high (and as short)."""
    if abs(k - 1) < 1e-4: return x
    pad = 256
    y = np.concatenate([x, np.zeros((pad, x.shape[1]), x.dtype)])
    n, m = len(y), int(round(len(y) / k))
    f = np.fft.rfft(y, axis=0)
    g = np.zeros((m // 2 + 1, x.shape[1]), complex)
    c = min(len(f), len(g))
    g[:c] = f[:c]
    return np.fft.irfft(g, m, axis=0)[:int(len(x) / k)] * (m / n)


def slide(x, semitones):
    """Bent more and more: semitones(t)."""
    out = clock(len(x) / SR * 2)
    at = np.cumsum(2 ** (semitones(out) / 12))
    at = at[at < len(x) - 2]
    return np.stack([np.interp(at, np.arange(len(x)), x[:, c]) for c in range(2)], 1)


def clock(sec): return np.arange(int(sec * SR)) / SR


def ease(x):
    x = np.clip(x, 0, 1)
    return x * x * (3 - 2 * x)


STEP = {'C': 0, 'D': 2, 'E': 4, 'F': 5, 'G': 7, 'A': 9, 'B': 11}


def key(name):
    """'D3' -> 50; 'Bb1' and 'F#4' too."""
    return STEP[name[0]] + name.count('#') - name.count('b') + 12 * (int(name[-1]) + 1)


def keys(names): return [key(n) for n in names.split()]


def hz(name): return 440 * 2 ** ((key(name) - 69) / 12)


# Where each instrument is, how far the names of its files are from what they play, and what it may be asked to play.
VOICES = {
    'violins': ('VSCO-2-CE/Strings/Violin Section/susVib/*', 12), 'violins trem': ('VSCO-2-CE/Strings/Violin Section/Trem/*', 12), 'violins short': ('VSCO-2-CE/Strings/Violin Section/Spic/*', 12),
    'violas': ('VSCO-2-CE/Strings/Viola Section/susvib/*', 12), 'cellos': ('VSCO-2-CE/Strings/Cello Section/susvib/*', 12), 'cellos trem': ('VSCO-2-CE/Strings/Cello Section/trem/*', 12),
    'cellos short': ('VSCO-2-CE/Strings/Cello Section/spic/*', 12), 'bass': ('VSCO-2-CE/Strings/Solo Contrabass/SusVib/*', 12), 'horns': ('VSCO-2-CE/Brass/F Horn/sus/*', 12),
    'trombones': ('VSCO-2-CE/Brass/Tenor Trombone/sus/*', 12), 'tuba': ('VSCO-2-CE/Brass/Tuba/sus/*', 12), 'flute': ('VSCO-2-CE/Woodwinds/Flute/expvib/*', 12),
    'harp': ('VCSL/**/Concert Harp/*', 0), 'psaltery': ('VCSL/**/LongBow/*', 12), 'vibes': ('VCSL/**/Vibes_bowed*', 12), 'glasses': ('VCSL/**/Wine Glasses/**/*.wav', 12),
    'bells': ('VCSL/**/Tubular Bells 1/*', 12), 'tree': ('VCSL/**/Bell Tree/Individual/*', 12)}
SHARP = {}
SUNG = set()  # the keys that were asked for, for `fits` in sound.py


def tuned(path, midi):
    """How far from that note the recording is, in semitones: measured, not believed."""
    if not SHARP:
        at = os.path.join(HOME, 'tuning.json')
        if os.path.exists(at):
            with open(at) as f: SHARP.update(json.load(f))
    k = os.path.relpath(path, HOME)
    if k not in SHARP:
        x = load(path).mean(1)[int(.12 * SR):][:int(1.6 * SR)]
        n = 1 << 19
        s, best = np.abs(np.fft.rfft(x * np.hanning(len(x)), n)), (0, 0)
        for c in np.arange(-.6, .61, .02):
            f = 440 * 2 ** ((midi - 69 + c) / 12)
            v = sum(s[int(round(f * h * n / SR))] * .8 ** h for h in range(1, 7) if f * h < 16000)
            if v > best[0]: best = (v, float(round(c, 2)))
        SHARP[k] = best[1]
    return SHARP[k]


@lru_cache(None)
def voices(name):
    pattern, off = VOICES[name]
    out = []
    for p in find(pattern):
        m = re.findall(r'_([A-G]#?)(\d)(?=_|\.)', os.path.basename(p))
        if m: out.append((key(m[-1][0] + m[-1][1]) + off, p))
    return out


@lru_cache(700)
def pitched(path, k, start, sec):
    x = load(path)[int(start * SR):]
    x = x[:int((sec + .02) * SR * k) + 8].astype(float)
    return bend(x, k)


def held(name, midi, sec, start=.0, turn=None):
    """That instrument on that note, evened out so that one recording is as loud as the next."""
    SUNG.add(midi)
    near = sorted(voices(name), key=lambda v: abs(v[0] - midi))
    near = [v for v in near if abs(v[0] - midi) <= abs(near[0][0] - midi)]
    at, path = near[(int(R.integers(len(near))) if turn is None else turn) % len(near)]
    x = pitched(path, 2 ** ((midi - at - tuned(path, at)) / 12), start, sec)
    return x / (np.sqrt((x[:int(1.2 * SR)] ** 2).mean()) * 2 + 1e-9) * .32


def lift(x, sec, attack, release, curve=None, dark=0.0):
    """Gives a note its shape. Softer is also darker, as when somebody really plays softer."""
    n = min(len(x), int(sec * SR))
    x, t = x[:n], np.arange(n) / SR
    e = ease(t / attack) * ease((n / SR - t) / release)
    if curve is not None:
        c = np.clip(curve(t / sec), 0, None)
        if dark:
            low = fir(x, band(20, 900, 1))
            b = np.clip(c, 0, 1)[:, None] ** dark
            x = x * b + low * (1 - b)
        e = e * c
    return x * e[:, None]


SWELL = lambda k: .04 + .96 * k ** 2.2
STAB = lambda k: .38 + .62 * np.exp(-k * 7)
FALL = lambda k: (1 - k) ** 1.3
HILL = lambda k: np.sin(np.pi * np.clip(k, 0, 1)) ** .8


# ---- shaping

def fir(x, gain):
    """Filters by drawing the response: gain(f) -> how much of that frequency is left."""
    n = len(x) + 4096
    n += n % 2
    f = np.fft.rfftfreq(n, 1 / SR)
    g = gain(f)
    return np.fft.irfft(np.fft.rfft(x, n, axis=0) * (g[:, None] if x.ndim > 1 else g), n, axis=0)[:len(x)]


def band(lo, hi, soft=2):
    return lambda f: 1 / np.sqrt(1 + (lo / np.maximum(f, 1e-3)) ** (2 * soft)) / np.sqrt(1 + (f / hi) ** (2 * soft))


def bump(f, at, wide):
    """A hill around a frequency; `wide` in octaves."""
    return np.exp(-(np.log2(np.maximum(f, 20) / at) / wide) ** 2)


def breath(sec, gain, size=1024):
    """Noise whose colour changes with time: gain(t, f) for a grid of moments and frequencies. Two channels that are not the same."""
    hop, n = size // 4, int(sec * SR)
    frames = n // hop + 5
    win = np.hanning(size + 1)[:-1]
    f, t = np.fft.rfftfreq(size, 1 / SR)[None, :], (np.arange(frames)[:, None] * hop - size / 2) / SR
    g = gain(np.maximum(t, 0), f)
    out = np.zeros((frames * hop + size, 2))
    for c in range(2):
        parts = np.fft.irfft((R.normal(size=(frames, size // 2 + 1)) + 1j * R.normal(size=(frames, size // 2 + 1))) * g, size, axis=1) * win
        for i in range(frames): out[i * hop:i * hop + size, c] += parts[i]
    return out[size // 2:size // 2 + n] * np.sqrt(size) / 6


def wind(sec, f0, f1, wide=.8, peak=.5):
    """Air on the move, from one colour to another."""
    return breath(sec, lambda t, f: np.where(t < sec * peak, ease(t / (sec * peak)), ease((sec - t) / (sec * (1 - peak)))) ** 1.4 * bump(f, f0 * (f1 / f0) ** np.clip(t / sec, 0, 1), wide))


def deep(f0, f1, sec, drive=1.6, fall=.045):
    """What is felt more than heard, under a drum. The drive gives it overtones, or small speakers would play nothing at all."""
    t = clock(sec)
    x = np.sin(TAU * np.cumsum(f1 + (f0 - f1) * np.exp(-t / fall)) / SR) * np.exp(-5.5 * t / sec) * ease(t / .003) * ease((sec - t) / (.25 * sec))
    x = np.tanh(x * drive) / np.tanh(drive)
    return np.stack([x, x], 1)


def lean():
    """Takes away part of what only the largest speakers play, and that would leave no room for the rest."""
    return lambda f: 1 - .55 / (1 + (f / 46) ** 6)


def warm(x, drive):
    """Tape, or something like it: what is loud leans on itself and gets thicker."""
    return np.tanh(x * drive) / drive


VOWEL = {'a': [(700, 1, 120), (1150, .5, 130), (2600, .16, 200), (3300, .08, 240)], 'o': [(430, 1, 90), (800, .42, 110), (2500, .05, 200)], 'u': [(320, 1, 80), (680, .14, 100), (2300, .02, 200)]}


def throat(f, vowel): return sum(g / (1 + ((f - c) / w) ** 2) for c, g, w in VOWEL[vowel]) + .02


def choir(notes, sec, rise=.5, fall=.8, say='oa', each=6):
    """The only instrument here that nobody recorded: voices behind the others, never alone."""
    t = clock(sec)
    out, turn = np.zeros((len(t), 2)), ease(t / (sec * .55))
    SUNG.update(notes)
    for midi in notes:
        f0 = 440 * 2 ** ((midi - 69) / 12)
        for v in range(each):
            drift = np.interp(t, np.arange(0, sec + 1, .25), R.normal(0, 9, int(sec / .25) + 5)[:len(np.arange(0, sec + 1, .25))])
            cents = R.uniform(-12, 12) + drift + 15 * np.sin(TAU * R.uniform(4.6, 5.8) * t + R.random() * 6) * ease((t - .3) / .8)
            th = TAU * np.cumsum(f0 * 2 ** (cents / 1200)) / SR + R.random() * 6
            c2, a, b, x = 2 * np.cos(th), np.zeros(len(t)), np.sin(th), np.zeros(len(t))
            for n in range(1, min(40, int(5000 / f0)) + 1):
                x += b * n ** -.8 * ((1 - turn) * throat(f0 * n, say[0]) + turn * throat(f0 * n, say[-1]))
                a, b = b, c2 * b - a
            x *= ease((t - R.uniform(0, .09)) / rise) * ease((sec - t) / fall)
            p = .5 + .42 * (v / max(each - 1, 1) * 2 - 1) * R.uniform(.7, 1)
            out += np.stack([x * np.sqrt(1 - p), x * np.sqrt(p)], 1)
    air = breath(sec, lambda t, f: ease(t / rise) * ease((sec - t) / fall) * sum(g * bump(f, c, .25) for c, g, _ in VOWEL[say[-1]]))
    return (out / (len(notes) * each) ** .5 * .9 + air * .05) * .6


# ---- the place where it all sounds

ROOMS = {}


def room(rt, dark=1.0):
    """The echo of a great cave: first the nearest walls, then all of them, and the high colours fade before the low ones."""
    if (rt, dark) in ROOMS: return ROOMS[rt, dark]
    g = np.random.default_rng(int(rt * 1000))
    n = int(rt * 1.15 * SR)
    t, out = np.arange(n) / SR, np.zeros((n, 2))
    edges = [110, 260, 520, 1040, 2100, 4200, 8000, 14000]
    for i in range(7):
        x = fir(g.normal(size=(n, 2)), band(edges[i], edges[i + 1], 3))
        out += x * np.exp(-6.9 * t / (rt * [1.0, 1.05, 1, .88, .68, .45, .25][i]))[:, None] * [.6, .85, 1, .9, .65 / dark, .4 / dark, .16 / dark][i]
    out *= (ease(t / .035) * ease((t[-1] - t) / (.2 * rt)))[:, None]
    out /= np.sqrt((out ** 2).sum() / 2)
    for _ in range(14):
        i = int(g.uniform(.009, .075) * SR)
        out[i, int(g.integers(2))] += .16 * g.choice([1, -1]) * np.exp(-i / (.05 * SR))
    ROOMS[rt, dark] = out
    return out


def convolve(x, ir):
    n = len(x) + len(ir)
    m = 1 << (n - 1).bit_length()
    return np.fft.irfft(np.fft.rfft(x, m, axis=0) * np.fft.rfft(ir, m, axis=0), m, axis=0)[:n]


class Score:
    """A sheet of time to put sounds on. `at` is when, `pan` from -1 to 1, `far` how much goes to the echo."""

    def __init__(self, sec, turns=False):
        self.n, self.turns = int(round(sec * SR)), turns  # one that turns round goes on from its end to its beginning
        long = self.n + (6 * SR if turns else 0)
        self.dry, self.sent, self.quiet = np.zeros((long, 2)), np.zeros((long, 2)), []

    def hush(self, at, sec=.08, to=.12):
        """Everybody holds their breath just before that moment. It is the silence that makes the blow."""
        self.quiet.append((at, sec, to))
        return self

    def add(self, x, at=0, gain=1.0, pan=0, far=.35):
        i = int(at * SR)
        if i < 0: x, i = x[-i:], 0
        x = x[:max(0, len(self.dry) - i)]
        if pan: x = x * np.array([np.sqrt(1 - pan), np.sqrt(1 + pan)])
        self.dry[i:i + len(x)] += x * gain
        self.sent[i:i + len(x)] += x * gain * far
        return self

    def back(self, x, end, gain=1.0, pan=0, far=.35):
        """The same, backwards, so that it grows until it arrives at that moment."""
        x = x[:int(end * SR)][::-1]
        return self.add(x, end - len(x) / SR, gain, pan, far)

    # -- instruments

    def play(self, who, notes, at, sec, gain=1.0, attack=.06, release=.35, curve=None, pan=0, far=.45, start=.12, dark=.7, loose=.012, wide=.0):
        """Holds those notes. `loose` is how far from each other people come in."""
        ks = keys(notes) if isinstance(notes, str) else notes
        for i, k in enumerate(ks):
            x = held(who, k, sec + .05, start)
            p = np.clip(pan + wide * (i / max(len(ks) - 1, 1) * 2 - 1), -.95, .95)
            self.add(lift(x, sec, attack, release, curve, dark if curve is not None else 0), at + R.uniform(0, loose), gain / len(ks) ** .5, p, far)
        return self

    def run(self, who, notes, at, step, gain=1.0, ring=1.4, pan=0, wide=.5, far=.45, up=0.0):
        """One after the other. `up` makes each a little louder than the one before."""
        ks = keys(notes) if isinstance(notes, str) else notes
        for i, k in enumerate(ks):
            x = load_plucked(who, k, ring)
            self.add(x, at + i * step * R.uniform(.93, 1.07), gain * (1 + up * i) * R.uniform(.85, 1.1), np.clip(pan + wide * (i / max(len(ks) - 1, 1) * 2 - 1), -.95, .95), far)
        return self

    def hit(self, what, at, gain=1.0, pitch=1.0, sec=None, pan=0, far=.3, start=0.0, low=None, high=None):
        """One of the recordings of that name, at its own height or another."""
        ps = find(NOISES.get(what, what))
        x = load(ps[int(R.integers(len(ps)))])[int(start * SR):].astype(float)
        if sec: x = x[:int(sec * pitch * SR)]
        x = bend(x / (np.abs(x[:SR * 3]).max() + 1e-9), pitch)
        if low or high: x = fir(x, band(low or 15, high or 23000))
        if sec and what.split()[0] in SKINS: x = x * 10 ** (-np.arange(len(x)) / (sec * SR))[:, None]  # a hand laid on it, so that the next one is heard
        m = min(len(x), int((.25 * sec if sec else .02) * SR))
        x = x.copy()
        x[-m:] *= ease(np.arange(m)[::-1] / m)[:, None]
        return self.add(x, at, gain, pan, far)

    def rise(self, what, peak, sec, gain=1.0, pitch=1.0, pan=0, far=.35, after=.12, low=None):
        """A recording that grows, put so that its loudest moment falls there."""
        ps = find(NOISES.get(what, what))
        x = bend(load(ps[int(R.integers(len(ps)))]).astype(float), pitch)
        e = np.convolve(np.abs(x).max(1), np.ones(960) / 960, 'same')
        top = int(e.argmax())
        a = max(0, top - int(sec * SR))
        x = x[a:top + int(after * 1.0 * SR)] / (np.abs(x).max() + 1e-9)
        n = len(x)
        x = x * (ease(np.arange(n) / (.3 * sec * SR)) * ease(np.arange(n)[::-1] / (after * SR)))[:, None]
        if low: x = fir(x, band(low, 23000))
        return self.add(x, peak - (top - a) / SR, gain, pan, far)

    def out(self, rt=2.4, wet=.6, dark=1.0, drive=0.0):
        x = self.dry + convolve(self.sent, room(rt, dark))[:len(self.dry)] * wet
        if self.turns:
            y = x[:self.n].copy()
            y[:len(x) - self.n] += x[self.n:]
            return warm(y, drive) if drive else y
        for at, sec, to in self.quiet:
            t = (np.arange(len(x)) / SR - at) / sec
            x = x * np.where((t > -1) & (t < 0), 1 - (1 - to) * ease((t + 1) / .35), 1)[:, None]
        if drive: x = warm(x, drive)
        return x * ease((self.n - np.arange(self.n)) / (.22 * self.n))[:, None]


@lru_cache(300)
def struck(who, midi, turn):
    """A note that was plucked or struck, or is so short that it may as well have been."""
    near = sorted(voices(who), key=lambda v: abs(v[0] - midi))
    near = [v for v in near if abs(v[0] - midi) <= abs(near[0][0] - midi)]
    at, path = near[turn % len(near)]
    x = bend(load(path)[:int(5 * SR)].astype(float), 2 ** ((midi - at - tuned(path, at)) / 12))
    # A bow takes a moment to bite, up to an eighth of a second. In a score it has to be there with the drums.
    e = np.convolve(np.abs(x[:SR // 2]).max(1), np.ones(240) / 240, 'same')
    late = int(np.argmax(e > .5 * e.max())) - int(.02 * SR)
    if late > 0:
        x = x[late:].copy()
        x[:300] *= ease(np.arange(300) / 300)[:, None]
    return x / (np.abs(x[:SR]).max() + 1e-9) * .6


def load_plucked(who, midi, sec):
    SUNG.add(midi)
    x = struck(who, midi, int(R.integers(4)))[:int(sec * SR)]
    m = int(min(.6 * sec, .5) * SR)
    x = x.copy()
    x[-m:] *= ease(np.arange(len(x[-m:]))[::-1] / m)[:, None]
    return x


# The names used in the scores, and which recordings they are.
P = 'VCSL/Membranophones/Struck Membranophones/'
I = 'VCSL/Idiophones/Struck Idiophones/'
NOISES = {
    'drum': P + 'Bass Drum 2/bassdrum_hit_f*', 'drum soft': P + 'Bass Drum 2/bassdrum_hit_m*', 'drum grows': P + 'Bass Drum 2/bassdrum_cresc_short*', 'drum roll': P + 'Bass Drum 2/bassdrum_roll_fast_f.wav',
    'tom low': P + 'Tom 2/Mallet/*_v4_*', 'tom low soft': P + 'Tom 2/Mallet/*_v3_*', 'tom': P + 'Tom 1/Mallet/*_v4_*', 'tom soft': P + 'Tom 1/Mallet/*_v3_*', 'tom stick': P + 'Tom [12]/Stick/*_v4_*',
    'frame': P + 'Frame Drum/HDrumL_Hit_v3*', 'frame dry': P + 'Frame Drum/HDrumL_HitMuted_v3*', 'frame small': P + 'Frame Drum/HDrumS_Hit_v3*', 'frame tap': P + 'Frame Drum/HDrumS_HitMuted_v3*',
    'dum': P + 'Darbuka/Darbuka_1_hit_vl2*', 'tek': P + 'Darbuka/Darbuka_2_hit_vl*', 'ka': P + 'Darbuka/Darbuka_[34]_hit_vl*',
    'timpani D': 'VSCO-2-CE/Percussion/Timpani/Timpani3_Hit_v4*', 'timpani A': 'VSCO-2-CE/Percussion/Timpani/Timpani2_Hit_v4*', 'timpani roll': 'VSCO-2-CE/Percussion/Timpani/Rolls/Timpani3_Roll*',
    'gong': I + 'Gong 1/gong_fff*', 'gong warm': I + 'Gong 1/gong_f.wav', 'gong soft': I + 'Gong 1/gong_p*', 'gong scraped': I + 'Gong 1/gong_scrape*',
    'crash': I + 'Clash Cymbals 1/cymbal_crash1_ff2*', 'crash soft': I + 'Clash Cymbals 1/cymbal_crash1_mf1*', 'cymbal grows': I + 'Suspended Cymbal 1/susCymb1_cresc_2s*', 'cymbal grows slowly': I + 'Suspended Cymbal 1/susCymb1_cresc_4s*',
    'cymbal': I + 'Suspended Cymbal 1/susCymb1_hit_f1*', 'cymbal bowed': I + 'Suspended Cymbal 1/susCymb1_bow_*', 'chimes up': I + 'Mark Trees/Legacy/windchimes_fastAsc1*', 'chimes slowly': I + 'Mark Trees/Legacy/windchimes_slowAsc1*',
    'chimes down': I + 'Mark Trees/Legacy/windchimes_desc1*', 'chimes': I + 'Mark Trees/Legacy/windchimes_random*', 'bell tree': I + 'Bell Tree/Stroke/*', 'temple bell': I + 'Hand Bells, Nepalese/HB_1*', 'temple bell small': I + 'Hand Bells, Nepalese/HB_[23]*',
    'anvil': I + 'Anvil/*_v3_*', 'anvil soft': I + 'Anvil/*_v2_*', 'log low': I + 'Slit Drum/LogDrumLo*_v[23]*', 'log high': I + 'Slit Drum/LogDrumHi*_v[23]*', 'sea': 'VCSL/Membranophones/Other Membranophones/Ocean Drum/*',
    'didgeridoo': 'VCSL/Aerophones/Lip Aerophones/Didgeridoo/Didgeridoo1_Sus3*',
    'book opens': 'rpg/book_04.ogg', 'leaves': 'rpg/book_0[123].ogg', 'leaf': 'kenney/bookFlip[23].ogg', 'cover': 'kenney/bookClose.ogg', 'cover soft': 'kenney/bookOpen.ogg', 'book lies': 'kenney/bookPlace*.ogg',
    'leather': 'kenney/clothBelt*.ogg', 'strap': 'kenney/handleSmallLeather*.ogg', 'cloth': 'kenney/cloth[12].ogg', 'latch': 'kenney/metalLatch.ogg', 'paper': 'sfx/paper_0*.ogg', 'chain': 'rpg/chain_0*.ogg', 'chop': 'kenney/chop.ogg',
    'stones': 'rpg/stones_0*.ogg', 'stones fall': 'rpg/stones_0[23].ogg', 'pebbles': 'sfx2/sfx100v2_stones_0*.ogg', 'stone': 'rpg/item_stone_0[234].ogg', 'slab': 'rpg/item_stone_01.ogg', 'step': 'kenney/footstep0*.ogg',
    'slam': 'sfx/slam_0[2346].ogg', 'boom': 'sfx/metal_0[89].ogg', 'wood': 'sfx2/sfx100v2_wood_hit_0*.ogg', 'plank': 'sfx/wooden_0[12].ogg', 'click': 'rpg/item_wood_0[13].ogg', 'thunder': 'sfx2/sfx100v2_thunder_01.ogg',
    'glass breaks': 'sfx2/sfx100v2_glass_0[2356].ogg', 'gem': 'rpg/item_gem_0[14].ogg', 'air': 'sfx2/sfx100v2_air_0[12].ogg', 'whip': 'kenney/knifeSlice*.ogg', 'fire': 'rpg/spell_fire_0[36].ogg'}
SKINS = {'drum', 'tom', 'timpani', 'frame'}
D_DRUM, D_TOM, D_TIMPANI, A_TIMPANI, D_GONG, D_DIDGERIDOO = 36.71 / 42.4, 73.42 / 88.6, 146.83 / 142.8, 110 / 122.2, 146.83 / 143.4, 73.42 / 69.3  # what tunes them to the key


# ---- to the file

def loud(x):
    """How loud its loudest 0.4 s is, as ears weigh it (ITU-R BS.1770)."""
    y = fir(x, lambda f: (f / 38) ** 2 / (1 + (f / 38) ** 2) * (1 + .585 / (1 + (1500 / np.maximum(f, 1)) ** 4)))
    p = (y ** 2).sum(1) if y.ndim > 1 else y ** 2 * 2
    w = int(.4 * SR)
    c = np.concatenate([[0], np.cumsum(np.concatenate([p, np.zeros(w)]))])
    return -.691 + 10 * np.log10((c[w:] - c[:-w]).max() / w + 1e-12)


def limit(x, top):
    """Holds the peaks down gently, a little before they come."""
    a = np.abs(x).max(1) if x.ndim > 1 else np.abs(x)
    if a.max() <= top: return x
    w = 240
    need = np.minimum(1, top / np.maximum(a, 1e-9))
    held = np.lib.stride_tricks.sliding_window_view(np.pad(need, w, constant_values=1), 2 * w + 1).min(1)
    k = np.hanning(2 * w + 1)
    g = np.convolve(np.pad(held, w, mode='edge'), k / k.sum(), 'valid')
    return x * (g[:, None] if x.ndim > 1 else g)
