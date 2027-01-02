#!/usr/bin/env python3
"""Rika when she isn't hitting anybody: how she arrives and how she waits.
Run: python3 tools/gen_rika_anims.py      (docs/ANIMATION.md, "Rika"; her attacks, and what she does when she is bored of
waiting, are tools/rika_moves.py's)

Everything is a wave that starts in her chest and arrives late in her hands, her crests and the end of her tail. What
depends on the world (who she looks at, how she trails behind her own flight) is added live by client/render/RikaLife."""
import json
import math
import os

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'jjk', 'animations', 'rika')
WHO = 'tools/gen_rika_anims.py'
sin, cos, pi = math.sin, math.cos, math.pi
SIDES = (('right', 1), ('left', -1))
LOOP = 8000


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


def dip(t, at, attack, hold, release):
    """Something sudden in the loop: there in {attack} ms, kept, and let go slowly."""
    t = (t - at) % LOOP
    if t < attack:
        return ease('over', t / attack)
    if t < attack + hold:
        return 1
    return 1 - ease('io', (t - attack - hold) / release)


def breath(u):
    """0 empty, 1 full: in quickly, kept a moment, and out for a long time."""
    u %= 1
    return ease('io', u / .36) if u < .36 else 1 if u < .46 else 1 - ease('io', (u - .46) / .54)


# Where her idle has its sudden moments (ms): finely keyed there.
SNAPS = (2550, 5250)


def alive(t):
    """Her waiting, at ``t`` ms of a loop that never shows its seam: something heavy hung in the air, breathing through its teeth,
    its weight rolling from one side to the other, never quite off its guard."""
    w = 2 * pi * t / LOOP
    u = 2 * t / LOOP
    p = stance()
    # One wave, twice a loop, out of her hips and up through her; each part has it a little after what it stands on. Under it her weight
    # rolls from side to side once, and she drifts round a figure of eight in the air.
    wave = lambda d: sin(2 * w - d) + .28 * sin(4 * w - 2 * d + .7)  # noqa: E731
    roll = lambda d: sin(w - d) + .22 * sin(3 * w - 2.2 * d + .4)  # noqa: E731
    full = lambda d: breath(u - d) - .5  # noqa: E731
    clack, cock = dip(t, SNAPS[0], 90, 60, 520), dip(t, SNAPS[1], 130, 620, 800)
    add(p, 'body', (4.5 * wave(0), 11.0 * roll(0), -8.0 * roll(.15)), (6.5 * roll(-.35), 4.6 * wave(-.9), 3.4 * sin(2 * w + .4) + 2 * sin(w + 1)))
    add(p, 'spine', (6.0 * wave(.55), 5.0 * roll(.35), 6.5 * roll(.5)))
    add(p, 'chest', (7.5 * wave(1.1) - 7.0 * full(0), 5.0 * roll(.6), 6.0 * roll(.85)))
    add(p, 'neck', (-6.0 * wave(1.6) + 5 * full(.04) + 2 * clack, -8.0 * roll(.9), -4.0 * roll(1.15)))
    add(p, 'head', (-8.5 * wave(2.1) + 3 * full(.1) - 6 * clack - 6 * cock, -11.0 * roll(1.25) + 10 * cock, -6.0 * roll(1.5) + 5 * sin(3 * w + 2) - 20 * cock))
    # Out through the teeth; once in a while they shut with a clack.
    add(p, 'jaw', (13 - 15 * full(.12) + 4 * wave(2.7) - 18 * clack + 8 * cock, 0, 2.5 * roll(1.9)))
    for s, m in SIDES:
        # (The two arms never keep time with each other.)
        o = 0 if m > 0 else 1.15
        add(p, s + '_shoulder', (3 * wave(1.3 + o), 4 * m * roll(.8), -m * (11.0 * full(.05) + 5.0 * m * roll(.9))))
        add(p, s + '_upper_arm', (13.0 * wave(1.7 + o) + 8 * roll(1.1 + o), 6 * m * wave(2 + o), -m * (6.0 + 9.0 * full(.08) + 9.0 * wave(2.2 + o))))
        add(p, s + '_forearm', (-7 + 15.0 * wave(2.5 + o), 6 * m * roll(1.6 + o), 0))
        add(p, s + '_hand', (22.0 * wave(3.3 + o), 0, 11 * m * roll(2.1 + o)))
        for i in range(1, 5):
            # The claws open and close one after another, little finger first.
            q = .5 + .5 * sin(2 * w - 3.6 - .55 * (5 - i) - o)
            add(p, '%s_finger_%d' % (s, i), (-14 + 42 * q * q + 14 * cock * (m > 0), 0, 0))
        add(p, s + '_thumb', (-4 + 22 * (.5 + .5 * sin(2 * w - 3.2 - o)) ** 2, 0, 0))
        for i in range(5):
            add(p, '%s_crest_%d' % (s, i), (7.0 * wave(2.4 + .35 * i) + 3 + 9 * cock - 5 * clack, 0, m * (5.0 * roll(1.6 + .4 * i) - 3 * cock * i / 4)))
    for i in range(12):
        # The same wave goes down her tail, and grows.
        k = .5 + i / 11
        add(p, 'tail_%d' % i, (6.0 * k * sin(2 * w - .62 * i - .6), 12.5 * k * sin(w - .5 * i - .4) + 4.5 * k * sin(2 * w - .8 * i), 4 * k * sin(w - .5 * i + 1)))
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


def stance():
    """How she holds herself when nothing is happening: hunched over it all, arms out from her sides, claws half open."""
    return P(at=(0, -1.5, -1), body=(7, 0, 0), spine=(6, 0, 0), chest=(6, 0, 0), neck=(-8, 0, 0), head=(-9, 0, 0), arms=(5, 0, -11), fores=(-7, 0, 0), claws=9, crests=3)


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
    fine = {t for q in SNAPS for t in range(q, q + 260, 30)}
    write('rika_idle', LOOP, [(t, alive(t)) for t in sorted(set(range(0, LOOP + 1, 80)) | fine)], priority='IDLE', blendIn=350, blendOut=300, loop=True)

    # She arrives. Two claws out of the black, a grip on the edge of the world, and all of her hauled up through it.
    under = P(at=(0, -46, 6), body=(62, -30, 0), spine=(22, 0, 0), chest=(18, 0, 0), neck=(16, 0, 0), head=(26, 0, 20), arms=(20, 0, 10), fores=(-20, 0, 0), claws=34, tail=(14, 20, 0), crests=-26, size=.72)
    claws = P(at=(0, -27, 4), body=(16, -22, 0), spine=(14, 0, 0), chest=(10, 0, 0), neck=(20, 0, 0), head=(24, 0, 14), arms=(-128, 0, -10), fores=(-14, 0, 0), hands=(-28, 0, 0), claws=-22, tail=(14, 20, 0), crests=-26, size=.8)
    grip = P(at=(0, -17, 2), body=(44, -10, 0), spine=(20, 0, 0), chest=(16, 0, 0), neck=(6, 0, 0), head=(-8, 0, 6), jaw=(6, 0, 0), arms=(-46, 0, -34), fores=(-6, 0, 0), hands=(20, 0, 0), claws=30, tail=(12, 18, 0), crests=-14, size=.86)
    rise = P(at=(0, 5, 0), body=(-10, 8, 0), spine=(-14, 0, 0), chest=(-20, 0, 0), neck=(-14, 0, 0), head=(-26, 0, -6), jaw=(40, 0, 0), arms=(-34, 0, -58), fores=(20, 0, 0), hands=(-30, 0, 0), claws=-26, tail=(-3, 0, 0), crests=34, size=1.1)
    roar = P(at=(0, 3, -5), body=(8, -4, 0), spine=(4, 0, 0), chest=(4, 0, 0), neck=(-4, 0, 0), head=(-14, 0, 8), jaw=(46, 0, 0), arms=(-30, 0, -66), fores=(8, 0, 0), hands=(-16, 0, 0), claws=16, tail=(5, 8, 0), crests=40, size=1.06)
    rest = P(size=1.0)
    over('rika_summon', 1400, [(0, under, 'linear'), (170, claws, 'out'), (330, grip, 'in'), (420, grip, 'linear'), (640, rise, 'out'), (760, roar, 'io'), (1000, roar, 'linear'), (1330, rest, 'io')],
         shake=[(560, 1080, 6.5)], markers={700: 'manifested'}, start=LOOP - 1400, blendIn=0, blendOut=250, priority='SPECIAL', motion='transition')


if __name__ == '__main__':
    main()
