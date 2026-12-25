"""Writes the minigames' music: four original loops, every note worked out here (no samples).
Usage: python make.py <outdir>      needs numpy and soundfile (with Vorbis)"""
import sys, os, numpy as np, soundfile as sf
SR = 44100
rng = np.random.default_rng(7)
def hz(m): return 440.0 * 2 ** ((m - 69) / 12)

class Song:
    def __init__(s, bpm, bars):
        s.beat = 60 / bpm; s.n = int(round(bars * 4 * s.beat * SR)); s.buf = np.zeros((s.n, 2))
    def add(s, at, sig, vol=1.0, pan=0.0):
        """Adds a sound at a beat; whatever rings past the end wraps to the start, so the loop has no seam."""
        i = int(at * s.beat * SR) % s.n
        g = np.array([np.cos((pan + 1) * np.pi / 4), np.sin((pan + 1) * np.pi / 4)]) * vol
        idx = (i + np.arange(len(sig))) % s.n
        np.add.at(s.buf, idx, sig[:, None] * g)
    def echo(s, beats, k, times=3):
        d = int(beats * s.beat * SR); src = s.buf.copy()
        for t in range(1, times + 1): s.buf += np.roll(src[:, ::-1] if t % 2 else src, d * t, 0) * k ** t
    def room(s, k=0.16):
        n = int(0.9 * SR); ir = rng.standard_normal((n, 2)) * np.exp(-np.arange(n) / (0.22 * SR))[:, None]
        ir = np.apply_along_axis(lambda c: np.convolve(c, np.ones(6) / 6, 'same'), 0, ir)
        out = np.stack([np.fft.irfft(np.fft.rfft(s.buf[:, c]) * np.fft.rfft(ir[:, c], s.n), s.n) for c in (0, 1)], 1)
        s.buf += out * k * s.buf.std() / max(1e-9, out.std())

def T(d): return np.arange(int(d * SR)) / SR
def env(t, a, d): return np.minimum(1, t / a) * np.exp(-t / d)
def end(x, r=0.012):
    n = min(len(x), int(r * SR)); x = x.copy(); x[-n:] *= np.linspace(1, 0, n); return x
def pluck(m, d=0.9, bright=5.0):
    t = T(d); f = hz(m); x = sum(np.sin(2 * np.pi * f * k * t * (1 + 0.0004 * k * k)) / k ** 1.1 * np.exp(-t * (2.2 + bright * 0.35 * k * k ** 0.4)) for k in range(1, 9) if f * k < 15000)
    return end(x * np.minimum(1, t / 0.002) * 0.5)
def marimba(m, d=0.7):
    t = T(d); f = hz(m)
    return end((np.sin(2 * np.pi * f * t) * np.exp(-t / 0.2) + 0.35 * np.sin(2 * np.pi * f * 3.93 * t) * np.exp(-t / 0.045) + 0.1 * np.sin(2 * np.pi * f * 9.2 * t) * np.exp(-t / 0.015)) * np.minimum(1, t / 0.002) * 0.8)
def saw(f, t, top=6000, cut=1500):
    k = np.arange(1, max(2, int(top / f)) + 1); return (np.sin(2 * np.pi * f * np.outer(k, t)) * (1 / k / (1 + (k * f / cut) ** 2))[:, None]).sum(0)
def bass(m, d, cut=600): t = T(d); return end(saw(hz(m), t, 3000, cut) * np.minimum(1, t / 0.004) * np.exp(-t / (d * 1.1)) * 0.8, 0.02)
def lead(m, d, cut=2200, vib=0.004):
    t = T(d); f = hz(m); ph = 2 * np.pi * f * (t + vib / 34 * np.sin(34 * t) * np.minimum(1, t / 0.25)); x = sum(np.sin(k * ph) / k / (1 + (k * f / cut) ** 2) for k in range(1, 12) if k * f < 14000)
    return end(x * np.minimum(1, t / 0.015) * (0.75 + 0.25 * np.exp(-t / 0.15)), 0.05) * 0.5
def whistle(m, d):
    t = T(d); f = hz(m) * (1 - 0.03 * np.exp(-t / 0.02)); ph = 2 * np.pi * np.cumsum(f * (1 + 0.005 * np.sin(2 * np.pi * 5.6 * t) * np.minimum(1, t / 0.2))) / SR
    return end((np.sin(ph) + 0.12 * np.sin(2 * ph) + 0.05 * np.sin(3 * ph)) * np.minimum(1, t / 0.02), 0.06) * 0.6
def pad(ms, d, cut=900):
    t = T(d); x = sum(saw(hz(m) * k, t, 5000, cut) for m in ms for k in (0.997, 1.003)) / len(ms) / 2
    a = min(0.35, d / 4); return x * np.minimum(1, t / a) * np.minimum(1, (d - t) / a)
def noise(d, lo, hi):
    n = int(d * SR); X = np.fft.rfft(rng.standard_normal(n)); f = np.fft.rfftfreq(n, 1 / SR); X[(f < lo) | (f > hi)] = 0; x = np.fft.irfft(X, n); return x / np.abs(x).max()
def kick(): t = T(0.28); return end(np.sin(2 * np.pi * (48 * t + 5.2 * (1 - np.exp(-t / 0.03)))) * np.exp(-t / 0.1))
def snare(): t = T(0.2); return end(noise(0.2, 900, 9000) * np.exp(-t / 0.05) * 0.8 + np.sin(2 * np.pi * 190 * t) * np.exp(-t / 0.04) * 0.6)
def brush(): t = T(0.12); return end(noise(0.12, 2500, 9000) * np.exp(-t / 0.03))
def hat(o=False): d = 0.22 if o else 0.05; t = T(d); return end(noise(d, 7000, 15000) * np.exp(-t / (0.08 if o else 0.014)))
def clap():
    t = T(0.18); e = sum(np.where(t > d, np.exp(-(t - d) / (0.008 if d < 0.02 else 0.05)), 0) for d in (0, 0.01, 0.021)); return end(noise(0.18, 900, 6000) * e * 0.7)

MAJ, MIN = (0, 4, 7), (0, 3, 7)
def line(s, start, notes, voice, vol, pan=0.0):
    b = start
    for m, d in notes:
        if m: s.add(b, voice(m, d * s.beat * 0.95), vol, pan)
        b += d

def sprint():
    """Rail Run: a galloping train beat, picked strings and a whistled tune."""
    s = Song(150, 32)
    ch = [(50, MAJ), (45, MAJ), (47, MIN), (43, MAJ)] * 4 + [(43, MAJ), (45, MAJ), (42, MIN), (47, MIN), (43, MAJ), (45, MAJ), (50, MAJ), (50, MAJ)] + [(50, MAJ), (45, MAJ), (47, MIN), (43, MAJ), (43, MAJ), (45, MAJ), (50, MAJ), (45, MAJ)]
    for b, (r, q) in enumerate(ch):
        p = b * 4; up = [r + 12 + i for i in q] + [r + 24]
        for i, k in enumerate((0, 2, 1, 3, 2, 1, 3, 1)): s.add(p + i / 2, pluck(up[k] + 12, 0.6, 6), 0.20 if i % 4 else 0.27, -0.35 + 0.1 * (i % 3))
        for i in range(4): s.add(p + i, bass((r if i % 2 == 0 else r - 5) - 12 + (12 if r < 45 else 0), 0.33), 0.42)
        for i in (0, 2): s.add(p + i, kick(), 0.62)
        for i in range(16): s.add(p + i / 4, brush(), (0.26 if i % 8 == 4 else 0.13 if i % 2 == 0 else 0.07), 0.3)
        for i in (1, 3): s.add(p + i, snare(), 0.17)
        if b % 8 == 7: [s.add(p + 2 + i / 4, snare(), 0.07 + 0.02 * i) for i in range(8)]
    A = [(74, 1), (78, .5), (81, 1.5), (78, 1), (76, 1), (73, .5), (76, 1.5), (0, 1), (74, 1), (71, .5), (74, 1.5), (78, 1), (76, .5), (74, .5), (71, 1), (69, 2)]
    A2 = [(74, 1), (78, .5), (81, 1.5), (83, 1), (81, 1), (76, .5), (73, 1.5), (76, 1), (78, 1), (74, .5), (71, 1.5), (74, 1), (76, .5), (78, .5), (76, 1), (74, 2)]
    B = [(79, 1.5), (78, .5), (74, 2), (76, 1.5), (74, .5), (73, 2), (73, 1.5), (76, .5), (78, 2), (74, 3), (0, 1), (79, 1.5), (83, .5), (81, 2), (81, 1), (79, .5), (76, .5), (73, 2), (74, 5), (0, 3)]
    line(s, 16, A2 if False else A, whistle, 0.27, 0.15); line(s, 32, A, lambda m, d: pluck(m, 0.8, 3), 0.30, 0.3); line(s, 48, A2, whistle, 0.27, 0.15)
    line(s, 64, B, whistle, 0.27, 0.1); line(s, 64, [(m and m - 12, d) for m, d in B], lambda m, d: lead(m, d, 1200), 0.12, -0.3)
    s.room(0.14); return s

def flappy():
    """Feather Bounce: marimba, plucked bass and hand claps."""
    s = Song(116, 24)
    ch = [(48, MAJ), (45, MIN), (41, MAJ), (43, MAJ)] * 2 + [(41, MAJ), (43, MAJ), (40, MIN), (45, MIN), (41, MAJ), (43, MAJ), (48, MAJ), (48, MAJ)] + [(48, MAJ), (45, MIN), (41, MAJ), (43, MAJ)] * 2
    for b, (r, q) in enumerate(ch):
        p = b * 4
        for i, o in ((0, 0), (1.5, 0), (2, 7), (3, 12), (3.5, 7)): s.add(p + i, bass(r + o - 12, 0.28, 450), 0.45)
        for i in (0.5, 1.5, 2.5, 3.5): [s.add(p + i, marimba(r + 12 + k), 0.13, 0.35) for k in q]
        for i in (0, 2.5): s.add(p + i, kick(), 0.5)
        for i in (1, 3): s.add(p + i, clap(), 0.2)
        for i in range(8): s.add(p + i / 2 + (0.04 if i % 2 else 0), hat(), 0.07 if i % 2 else 0.04, -0.3)
    A = [(76, .5), (79, .5), (84, 1), (79, .5), (76, .5), (0, 1), (72, .5), (76, .5), (81, 1), (76, .5), (72, .5), (0, 1), (77, .5), (81, .5), (84, 1), (81, .5), (77, .5), (0, .5), (81, .5), (83, 1), (79, .5), (74, .5), (79, 2)]
    B = [(81, 1.5), (79, .5), (77, 1), (72, 1), (79, 1.5), (77, .5), (74, 1), (71, 1), (76, 1), (79, 1), (83, 2), (81, 3), (0, 1), (77, .5), (81, .5), (84, 1), (81, 1), (77, 1), (79, .5), (83, .5), (86, 1), (83, 1), (79, 1), (84, 1), (79, 1), (76, 1), (79, 1), (84, 2), (0, 2)]
    for at, n in ((0, A), (16, A), (32, B), (64, A), (80, A)): line(s, at, n, lambda m, d: marimba(m, 0.8), 0.36, -0.1)
    line(s, 64, [(m and m + 12, d) for m, d in A], lambda m, d: pluck(m, 0.5, 3), 0.09, 0.4); line(s, 80, [(m and m - 5 if False else m and m - 12, d) for m, d in A], whistle, 0.12, 0.3)
    s.echo(0.75, 0.2, 2); s.room(0.12); return s

def glide():
    """Night Glide: rolling synth arpeggios over warm chords."""
    s = Song(126, 32)
    ch = [(45, MIN), (41, MAJ), (48, MAJ), (43, MAJ)] * 4 + [(41, MAJ), (43, MAJ), (45, MIN), (45, MIN), (41, MAJ), (43, MAJ), (48, MAJ), (40, MIN)] + [(45, MIN), (41, MAJ), (48, MAJ), (43, MAJ)] * 2
    M = [(76, 1.5), (74, .5), (72, 1), (69, 1), (72, 3), (0, 1), (79, 1.5), (76, .5), (74, 1), (72, 1), (74, 3), (0, 1)]
    N = [(81, 1.5), (79, .5), (77, 2), (79, 1.5), (77, .5), (74, 2), (76, 3), (72, 1), (69, 4), (81, 1.5), (84, .5), (81, 2), (79, 1.5), (83, .5), (86, 2), (84, 3), (79, 1), (76, 4)]
    for b, (r, q) in enumerate(ch):
        p = b * 4; ar = [r + 12 + q[0], r + 12 + q[2], r + 24, r + 24 + q[1], r + 24 + q[2], r + 24 + q[1], r + 24, r + 12 + q[2]]
        for i in range(16): s.add(p + i / 4, lead(ar[i % 8], 0.13, 1000 + 1400 * (0.5 - 0.5 * np.cos(2 * np.pi * b / 16)), 0), 0.13, 0.5 * np.sin(i))
        s.add(p, pad([r + 12 + k for k in q], 4.2 * s.beat, 700), 0.15)
        for i in range(8): s.add(p + i / 2, bass(r - 12 + (12 if i % 4 == 3 else 0), 0.2, 500), 0.36)
        if b >= 4:
            for i in range(4): s.add(p + i, kick(), 0.55); s.add(p + i + 0.5, hat(True), 0.07, 0.2)
            for i in (1, 3): s.add(p + i, clap(), 0.14)
    for at in (32, 48): line(s, at, M, lead, 0.22, 0.05)
    line(s, 64, N, lead, 0.23, 0.05); line(s, 96, M, lead, 0.2, 0.05); line(s, 112, [(m and m + 12, d) for m, d in M], lambda m, d: pluck(m, 0.7, 3), 0.13, -0.2)
    s.echo(0.75, 0.28, 3); s.room(0.18); return s

def prism():
    """Prism Floor: disco, four to the floor, octave bass and stabs."""
    s = Song(122, 32)
    m7, d7, M7 = (0, 3, 7, 10), (0, 4, 7, 10), (0, 4, 7, 11)
    ch = [(52, m7), (45, d7), (50, M7), (47, m7)] * 4 + [(43, M7), (45, d7), (42, m7), (47, m7), (43, M7), (45, d7), (52, m7), (47, d7)] + [(52, m7), (45, d7), (50, M7), (47, m7)] * 2
    for b, (r, q) in enumerate(ch):
        p = b * 4
        for i, o in ((0, 0), (.5, 12), (1, 0), (1.5, 12), (2, 0), (2.5, 12), (2.75, 10), (3, 7), (3.5, 12)): s.add(p + i, bass(r + o - 12, 0.2, 800), 0.4)
        for i in range(4): s.add(p + i, kick(), 0.62); s.add(p + i + 0.5, hat(True), 0.1, 0.25)
        for i in range(16): s.add(p + i / 4, hat(), 0.05, 0.25)
        for i in (1, 3): s.add(p + i, clap(), 0.24)
        for i in (0.75, 1.5, 2.75, 3.25): [s.add(p + i, pluck(r + 12 + k, 0.22, 2), 0.13, -0.4) for k in q]
        s.add(p, pad([r + 24 + k for k in q[1:]], 4.1 * s.beat, 1500), 0.055, 0.3)
    A = [(83, .75), (81, .75), (79, .5), (76, 1), (0, 1), (79, .75), (81, .75), (79, .5), (73, 1), (0, 1), (78, .75), (76, .75), (74, .5), (78, 1), (81, 1), (83, 1.5), (81, .5), (78, 1), (0, 1)]
    B = [(86, 1.5), (83, .5), (79, 1), (83, 1), (85, 1.5), (81, .5), (76, 2), (81, 1.5), (80, .5), (78, 1), (76, 1), (78, 3), (0, 1), (86, 1.5), (88, .5), (86, 1), (83, 1), (85, 1), (83, 1), (81, 2), (79, 1), (78, 1), (76, 2), (75, 1), (78, 1), (81, 1), (83, 1)]
    for at in (16, 48, 96, 112): line(s, at, A, lambda m, d: lead(m, d, 2600), 0.2, 0.05)
    line(s, 64, B, lambda m, d: lead(m, d, 2000), 0.2, 0.05); line(s, 112, [(m and m - 12, d) for m, d in A], lambda m, d: pluck(m, 0.5, 3), 0.14, -0.2)
    s.echo(0.75, 0.16, 2); s.room(0.12); return s

def master(x):
    """Less mud, more air, then an even loudness."""
    X = np.fft.rfft(x, axis=0); f = np.fft.rfftfreq(len(x), 1 / SR)
    db = np.interp(np.log2(np.maximum(f, 20)), np.log2([20, 40, 90, 250, 900, 2500, 6000, 16000]), [-24, -7, -6, -4, 2, 7, 10, 9])
    x = np.fft.irfft(X * (10 ** (db / 20))[:, None], len(x), axis=0); x -= x.mean(0)
    x *= 0.12 / np.sqrt((x ** 2).mean()); x = np.tanh(x * 1.25) / 1.25
    return x * min(1, 0.82 / np.abs(x).max())

SONGS = {'run': sprint, 'flap': flappy, 'glide': glide, 'prism': prism}

def write(a):
    out, name = a; x = master(SONGS[name]().buf); path = os.path.join(out, name + '.ogg')
    with sf.SoundFile(path, 'w', SR, 2, format='OGG', subtype='VORBIS', compression_level=0.75) as f:
        for i in range(0, len(x), SR): f.write(x[i:i + SR])
    y, _ = sf.read(path); band = np.abs(np.fft.rfft(y.mean(1))) ** 2; fr = np.fft.rfftfreq(len(y), 1 / SR); sh = lambda a, b: 100 * band[(fr >= a) & (fr < b)].sum() / band.sum()
    return '%-6s %.1f s  %d KB  peak %.2f rms %.3f  low/mid/high %.0f/%.0f/%.0f%%  seam %.3f, biggest step inside %.3f' % (name, len(y) / SR, os.path.getsize(path) // 1024,
        np.abs(y).max(), np.sqrt((y ** 2).mean()), sh(20, 250), sh(250, 2000), sh(2000, 16000), np.abs(y[0] - y[-1]).max(), np.abs(np.diff(y, axis=0)).max())

if __name__ == '__main__':
    from multiprocessing import Pool
    os.makedirs(sys.argv[1], exist_ok=True)
    with Pool(4) as p:
        for l in p.imap(write, [(sys.argv[1], n) for n in SONGS]): print(l)
