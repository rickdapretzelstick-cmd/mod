#!/usr/bin/env python3
"""Rika when she isn't hitting anybody: how she arrives, how she waits, and what she does when she is bored of waiting.
Run: python3 tools/gen_rika_anims.py      (docs/ANIMATION.md, "Rika"; her moves are tools/yuta_anims.py's)

Everything is a wave that starts in her chest and arrives late in her hands, her crests and the end of her tail. What
depends on the world (who she looks at, how she trails behind her own flight) is added live by client/render/RikaLife."""
import json
import math
import os

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'jjk', 'animations', 'rika')
WHO = 'tools/gen_rika_anims.py'
sin, cos, pi = math.sin, math.cos, math.pi
SIDES = (('right', 1), ('left', -1))
LOOP = 6000


def ease(name, u):
    u = max(0.0, min(1.0, u))
    return {'io': u * u * (3 - 2 * u), 'in': u ** 2.4, 'out': 1 - (1 - u) ** 3, 'over': 1 + 2.7 * (u - 1) ** 3 + 1.7 * (u - 1) ** 2, 'linear': u}[name]


def lag(bone):
    """How late (ms) each part gets there."""
    if bone.startswith('tail_'):
        return 40 + 34 * int(bone[5:])
    for k, v in (('crest', 120), ('finger', 150), ('thumb', 150), ('hand', 110), ('forearm', 60), ('upper_arm', 25), ('jaw', 70), ('head', 55), ('neck', 35), ('chest', 20), ('spine', 8)):
        if k in bone:
            return v + (12 * int(bone[-1]) if k == 'crest' else 0)
    return 0


def add(p, bone, rot=None, pos=None):
    b = p.setdefault(bone, {})
    for c, v in (('rot', rot), ('pos', pos)):
        if v is not None:
            o = b.get(c, (0, 0, 0))
            b[c] = tuple(x + y for x, y in zip(o, v))


def alive(t):
    """Her at rest, at ``t`` ms of a loop that never shows its seam."""
    w = 2 * pi * t / LOOP
    p = {}
    br = sin(2 * w)  # one breath every three seconds
    add(p, 'body', (1.6 * sin(w) + 1.0 * br, 2.6 * sin(w - .7), 2.2 * sin(w + .4)), (1.0 * sin(w), 1.9 * sin(2 * w - .4) + .6 * sin(w), .7 * cos(w)))
    add(p, 'spine', (2.0 * sin(2 * w - .3), 2.0 * sin(w - 1.0), 1.4 * sin(w)))
    add(p, 'chest', (-3.4 * br, 1.8 * sin(w - 1.3), 1.2 * sin(w - .4)))
    add(p, 'neck', (2.0 * sin(2 * w - .8), 3.0 * sin(w - 1.8), 0))
    add(p, 'head', (2.6 * sin(2 * w - 1.1) + 1.4 * sin(3 * w), 4.5 * sin(w - 2.1) + 1.5 * sin(3 * w + 1), 4.5 * sin(w - 1.2)))
    add(p, 'jaw', (6.0 + 4.5 * sin(2 * w + .5) + 1.6 * sin(5 * w), 0, 1.2 * sin(3 * w)))
    for s, m in SIDES:
        o = 0 if m > 0 else 1.1
        add(p, s + '_shoulder', (0, 0, -2.6 * m * br))
        add(p, s + '_upper_arm', (5.0 * sin(w - .9 - o) + 2 * br, 0, -m * (3.0 + 3.5 * sin(w - .5 - o))))
        add(p, s + '_forearm', (6.0 * sin(w - 1.5 - o), 3 * m * sin(2 * w - o), 0))
        add(p, s + '_hand', (9.0 * sin(w - 2.1 - o), 0, 4 * m * sin(2 * w - 1.6 - o)))
        for i in range(1, 5):
            # The fingers roll closed one after the other, and open again.
            add(p, '%s_finger_%d' % (s, i), (9 + 13 * sin(2 * w - 1.4 - .55 * i - o) + 4 * sin(5 * w + i), 0, 0))
        add(p, s + '_thumb', (6 + 9 * sin(2 * w - .8 - o), 0, 0))
        for i in range(5):
            add(p, '%s_crest_%d' % (s, i), (3.4 * sin(2 * w - .5 - .5 * i) - 1.5, 0, 2.2 * m * sin(w - .6 * i)))
    for i in range(12):
        k = .5 + i / 12
        add(p, 'tail_%d' % i, (2.6 * k * sin(2 * w - .5 * i), 7.0 * k * sin(w - .48 * i), 2.0 * k * sin(w - .5 * i + 1)))
    return p


def track(keys, bone, ch, t):
    t = max(keys[0][0], t - lag(bone))
    zero = (0, 0, 0) if ch != 'scale' else (1, 1, 1)
    g = lambda p: tuple(p.get(bone, {}).get(ch, zero))  # noqa: E731
    for (t0, a, _), (t1, b, e) in zip(keys, keys[1:]):
        if t <= t1:
            u = ease(e, (t - t0) / (t1 - t0))
            return tuple(x + (y - x) * u for x, y in zip(g(a), g(b)))
    return g(keys[-1][1])


def write(name, duration, frames, markers=None, **meta):
    d = {'name': name, 'rig': 'rika', 'duration': duration, **meta, 'authored': WHO, 'keys': []}
    for t, p in frames:
        k = {'t': int(t)}
        if markers and t in markers:
            k['marker'] = markers[t]
        k['bones'] = {b: {**{c: [round(x, 2) for x in v] for c, v in ch.items()}, 'ease': 'LINEAR'} for b, ch in p.items()}
        d['keys'].append(k)
    with open(os.path.join(ROOT, name + '.json'), 'w') as f:
        json.dump(d, f, separators=(',', ':'))
        f.write('\n')
    print(name, len(frames), 'keys')


def P(**k):
    """A pose: bone=(x,y,z), or both arms/all fingers/tail/crests at once."""
    p = {}
    for n, v in k.items():
        if n == 'arms':
            for s, m in SIDES:
                add(p, s + '_upper_arm', (v[0], v[1] * m, v[2] * m))
        elif n == 'fores':
            for s, m in SIDES:
                add(p, s + '_forearm', (v[0], v[1] * m, v[2] * m))
        elif n == 'hands':
            for s, m in SIDES:
                add(p, s + '_hand', (v[0], v[1] * m, v[2] * m))
        elif n in ('claws', 'right_claw', 'left_claw'):
            for s, m in SIDES:
                if n == 'claws' or n.startswith(s):
                    for i in range(1, 5):
                        add(p, '%s_finger_%d' % (s, i), (v, 0, (i - 2.5) * -3 * m if v < 0 else 0))
                    add(p, s + '_thumb', (v * .7, 0, 0))
        elif n == 'crests':
            for s, m in SIDES:
                for i in range(5):
                    add(p, '%s_crest_%d' % (s, i), (v * (1 - .12 * i), 0, -m * abs(v) * .18 * i))
        elif n == 'tail':
            for i in range(12):
                add(p, 'tail_%d' % i, v)
        elif n == 'at':
            add(p, 'body', pos=v)
        elif n == 'size':
            p.setdefault('body', {})['scale'] = (v, v, v)
        else:
            add(p, n, v)
    return p


def shaken(t, a, b, amount):
    """The shudder of a roar, between two times."""
    if not a < t < b:
        return 0
    return amount * sin(pi * (t - a) / (b - a)) ** .5


def over(name, duration, keys, shake=None, markers=None, start=0, **meta):
    """An act played over the idle she never stops: the idle's own waves carry on under it."""
    out = []
    step = 33
    for t in sorted(set(range(0, duration, step)) | {duration} | set(markers or {})):
        base = alive(start + t) if meta.get('priority') == 'IDLE' or name == 'rika_summon' else {}
        k = 1 if meta.get('priority') == 'IDLE' else ease('io', (t - 900) / 450)
        p = {b: {c: tuple(x * k for x in v) for c, v in ch.items()} for b, ch in base.items()}
        bones = {b for _, q, _ in keys for b in q}
        for b in bones:
            for c in ('rot', 'pos', 'scale'):
                if any(c in q.get(b, {}) for _, q, _ in keys):
                    v = track(keys, b, c, t)
                    if c == 'scale':
                        p.setdefault(b, {})[c] = v
                    else:
                        add(p, b, **{c: v})
        for a, z, amount in shake or ():
            s = shaken(t, a, z, amount)
            if s:
                add(p, 'head', (s * sin(t * .19), s * .8 * sin(t * .13), s * .7 * sin(t * .17)))
                add(p, 'jaw', (s * .8 * sin(t * .23), 0, 0))
                add(p, 'chest', (s * .4 * sin(t * .15), 0, 0))
                for q, m in SIDES:
                    add(p, q + '_upper_arm', (s * .5 * sin(t * .16 + m), 0, 0))
        out.append((t, p))
    write(name, duration, out, markers, **meta)


def main():
    write('rika_idle', LOOP, [(t, alive(t)) for t in range(0, LOOP + 1, 100)], priority='IDLE', blendIn=350, blendOut=300, loop=True)

    # She arrives. Two claws out of the black, a grip on the edge of the world, and all of her hauled up through it.
    under = P(at=(0, -46, 6), body=(62, -30, 0), spine=(22, 0, 0), chest=(18, 0, 0), neck=(16, 0, 0), head=(26, 0, 20), arms=(20, 0, 10), fores=(-20, 0, 0), claws=34, tail=(14, 20, 0), crests=-26, size=.72)
    claws = P(at=(0, -27, 4), body=(16, -22, 0), spine=(14, 0, 0), chest=(10, 0, 0), neck=(20, 0, 0), head=(24, 0, 14), arms=(-128, 0, -10), fores=(-14, 0, 0), hands=(-28, 0, 0), claws=-22, tail=(14, 20, 0), crests=-26, size=.8)
    grip = P(at=(0, -17, 2), body=(44, -10, 0), spine=(20, 0, 0), chest=(16, 0, 0), neck=(6, 0, 0), head=(-8, 0, 6), jaw=(6, 0, 0), arms=(-46, 0, -34), fores=(-6, 0, 0), hands=(20, 0, 0), claws=30, tail=(12, 18, 0), crests=-14, size=.86)
    rise = P(at=(0, 5, 0), body=(-10, 8, 0), spine=(-14, 0, 0), chest=(-20, 0, 0), neck=(-14, 0, 0), head=(-26, 0, -6), jaw=(40, 0, 0), arms=(-34, 0, -58), fores=(20, 0, 0), hands=(-30, 0, 0), claws=-26, tail=(-3, 0, 0), crests=34, size=1.1)
    roar = P(at=(0, 3, -5), body=(8, -4, 0), spine=(4, 0, 0), chest=(4, 0, 0), neck=(-4, 0, 0), head=(-14, 0, 8), jaw=(46, 0, 0), arms=(-30, 0, -66), fores=(8, 0, 0), hands=(-16, 0, 0), claws=16, tail=(5, 8, 0), crests=40, size=1.06)
    rest = P(size=1.0)
    over('rika_summon', 1400, [(0, under, 'linear'), (170, claws, 'out'), (330, grip, 'in'), (420, grip, 'linear'), (640, rise, 'out'), (760, roar, 'io'), (1000, roar, 'linear'), (1330, rest, 'io')],
         shake=[(560, 1080, 6.5)], markers={700: 'manifested'}, start=LOOP - 1400, blendIn=0, blendOut=250, priority='SPECIAL', motion='transition')

    idle = dict(priority='IDLE', blendIn=350, blendOut=400)
    o = P()
    # Leaning right in to see, head on one side, one hand almost touching.
    peer = P(at=(0, -5, -9), body=(16, 0, 0), spine=(8, 0, 0), chest=(4, 0, 0), neck=(6, 0, 0), head=(-16, 0, 26), jaw=(-3, 0, 0), right_upper_arm=(-34, 0, 6), right_forearm=(-18, 0, 0), right_hand=(24, 0, 0), right_claw=-8, crests=8)
    peer2 = P(at=(1.5, -6, -10), body=(18, 6, 0), spine=(8, 4, 0), chest=(4, 0, 0), neck=(6, 0, 0), head=(-18, 0, -24), jaw=(6, 0, 0), right_upper_arm=(-44, 0, 10), right_forearm=(-10, 0, 0), right_hand=(8, 0, 0), right_claw=14, crests=14)
    over('rika_idle_peer', 3600, [(0, o, 'linear'), (650, peer, 'io'), (1500, peer, 'linear'), (1850, peer2, 'over'), (2700, peer2, 'linear'), (3500, o, 'io')], **idle)
    # Her own claws, held up and closed one at a time.
    look = P(body=(4, -6, 0), chest=(4, -6, 0), neck=(6, 0, 0), head=(12, -24, -10), right_upper_arm=(-40, 0, 4), right_forearm=(-26, 0, 0), right_hand=(-10, 0, 0), right_claw=-22)
    fist = P(body=(4, -8, 0), chest=(6, -6, 0), neck=(8, 0, 0), head=(16, -26, -12), jaw=(8, 0, 0), right_upper_arm=(-44, 0, 6), right_forearm=(-34, 0, 0), right_hand=(6, 0, 0), right_claw=48, crests=10)
    over('rika_idle_claws', 3400, [(0, o, 'linear'), (600, look, 'io'), (1000, look, 'linear'), (1500, fist, 'io'), (1750, fist, 'linear'), (1950, look, 'over'), (2350, fist, 'io'), (2600, fist, 'linear'), (3300, o, 'io')], **idle)
    # Something moved. Her head is there before the rest of her knows.
    snap = P(body=(6, 16, 0), spine=(4, 10, 0), chest=(4, 10, 0), neck=(-4, 14, 0), head=(-8, 34, -8), jaw=(-4, 0, 0), arms=(-14, 0, -16), claws=22, crests=30)
    snarl = P(at=(0, 0, -4), body=(12, 10, 0), spine=(6, 6, 0), chest=(6, 6, 0), neck=(-6, 8, 0), head=(-10, 24, 6), jaw=(30, 0, 0), arms=(-24, 0, -26), fores=(-10, 0, 0), claws=30, crests=40, tail=(3, 6, 0))
    over('rika_idle_snarl', 2900, [(0, o, 'linear'), (180, snap, 'over'), (800, snap, 'linear'), (1050, snarl, 'io'), (1700, snarl, 'linear'), (2800, o, 'io')], shake=[(980, 1850, 3.5)], **idle)
    # Drawn up to her whole height, every bone of her cracking, and let back down.
    tall = P(at=(0, 7, 2), body=(-12, 0, 0), spine=(-12, 0, 0), chest=(-16, 0, 0), neck=(-10, 0, 0), head=(-20, 0, 12), jaw=(26, 0, 0), arms=(-20, 0, -52), fores=(16, 0, 0), hands=(-26, 0, 0), claws=-24, tail=(5, 0, 0), crests=26)
    sag = P(at=(0, -4, -2), body=(12, 0, 0), spine=(8, 0, 0), chest=(8, 0, 0), neck=(8, 0, 0), head=(12, 0, -8), jaw=(12, 0, 0), arms=(8, 0, 4), claws=10, crests=-10)
    over('rika_idle_stretch', 4200, [(0, o, 'linear'), (1100, tall, 'io'), (1700, P(**{}) | {b: dict(c) for b, c in tall.items()}, 'linear'), (2500, sag, 'io'), (2900, sag, 'linear'), (4100, o, 'io')], shake=[(1000, 1750, 1.6)], **idle)


if __name__ == '__main__':
    main()
