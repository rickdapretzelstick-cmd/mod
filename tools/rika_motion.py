"""How Rika gets from pose to pose (used by tools/rika_moves.py and tools/gen_rika_anims.py).

Poses alone make a puppet: everything stops at each of them, and arrives together. Here
  * track():   she goes *through* her poses, on one smooth curve; only a blow is stopped by what it hits;
  * loosen():  what hangs on something else is a weight on a spring: it is left behind when that turns, and swings past when it
               stops (head, jaw, wrists, fingers, the arm she isn't using, hair, tail), link by link out to the tips;
  * stretch(): an arm is drawn long by a fast fist, and all of her gives when it lands."""
import math

import numpy as np

STEP = 10       # ms


def curve(keys, t):
    """keys: [(ms, value, how it gets there)] -> the value at every t. 'in': thrown, and stopped dead by what it hits; 'over': snapped
    to, and a little past; the rest flow through."""
    T = np.array([k[0] for k in keys], float)
    X = np.array([k[1] for k in keys], float)
    how = [k[2] for k in keys]
    n = len(keys)
    # Nobody holds quite still: a pose that is kept goes on a little the way it was going.
    for i in range(2, n - 1):
        if T[i] - T[i - 1] >= 90 and how[i - 1] != 'in' and np.allclose(X[i], X[i - 1]):
            X[i] = X[i] + .07 * (X[i - 1] - X[i - 2])
    d = np.diff(T)[:, None]
    s = np.diff(X, axis=0) / d
    came, goes = np.zeros_like(X), np.zeros_like(X)
    for i in range(1, n - 1):
        m = (s[i - 1] * d[i] + s[i] * d[i - 1]) / (d[i - 1] + d[i])
        came[i] = goes[i] = m
        if how[i] == 'in':
            came[i], goes[i] = 2.3 * s[i - 1], 2.0 * s[i]
        elif how[i] == 'over':
            came[i] = goes[i] = .15 * s[i]
        elif how[i] == 'linear' and i >= 1 and how[i - 1] == 'in':
            came[i] = .3 * s[i - 1]
    out = np.empty((len(t), X.shape[1]))
    j = np.clip(np.searchsorted(T, t, 'right') - 1, 0, n - 2)
    u = np.clip((t - T[j]) / np.diff(T)[j], 0, 1)[:, None]
    a, b, L = X[j], X[j + 1], np.diff(T)[j][:, None]
    out = (2 * u ** 3 - 3 * u ** 2 + 1) * a + (u ** 3 - 2 * u ** 2 + u) * L * goes[j] + (-2 * u ** 3 + 3 * u ** 2) * b + (u ** 3 - u ** 2) * L * came[j + 1]
    snap = np.array([how[k + 1] == 'over' for k in j])
    if snap.any():
        v = u[snap]
        out[snap] = a[snap] + (b[snap] - a[snap]) * (1 + 2.5 * (v - 1) ** 3 + 1.5 * (v - 1) ** 2)
    return out


# bone: how quickly it answers (Hz), how soon it is still (1: at once), how much it feels of what it hangs on, how far it goes (degrees)
def give(b):
    if b.startswith('tail_'):
        i = int(b[5:])
        return 2.6 - .07 * i, .34, .30 + .012 * i, 15 + 1.2 * i
    for k, v in (('neck', (4.2, .5, .22, 12)), ('head', (3.3, .42, .30, 20)), ('jaw', (4.2, .30, .32, 15)), ('crest', (2.4, .28, .42, 30)), ('upper_arm', (2.6, .45, .30, 20)),
                 ('forearm', (2.9, .38, .34, 24)), ('_hand', (3.6, .33, .42, 32)), ('finger', (4.6, .32, .30, 20)), ('thumb', (4.6, .32, .25, 16))):
        if k in b:
            return v
    return None


def loosen(rot, up, t, free, loop=False):
    """rot: {bone: (steps, 3) degrees}; up: what each hangs on; free: {bone or None: (steps,) how loose it is}. Changes rot."""
    names = sorted(rot, key=lambda b: len(line(b, up)))
    dt = (t[1] - t[0]) / 1000
    for b in names:
        g = give(b)
        if not g:
            continue
        hz, damp, feel, far = g
        felt = sum((rot[a] for a in line(b, up) if a in rot), np.zeros_like(rot[b]))
        want = rot[b] + feel * felt
        w = 2 * math.pi * hz
        x, v = want[0].copy(), np.zeros(3)
        off = np.empty_like(want)
        for _ in range(3 if loop else 1):
            for i in range(len(t)):
                for _ in range(2):
                    v += (w * w * (want[i] - x) - 2 * damp * w * v) * dt / 2
                    x += v * dt / 2
                off[i] = x - want[i]
        k = free.get(b, free.get(None, np.ones(len(t))))
        rot[b] = rot[b] + far * np.tanh(off / far) * k[:, None]
    return rot


def line(b, up):
    out = []
    b = up.get(b)
    while b:
        out.append(b)
        b = up.get(b)
    return out


def smooth(a, b, x):
    k = np.clip((x - a) / (b - a), 0, 1)
    return k * k * (3 - 2 * k)
