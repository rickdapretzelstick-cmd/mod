#!/usr/bin/env python3
"""Every one of Yuji's clips, and the King of Curses' (docs/ANIMATION.md, "Yuji"). Run: python3 tools/gen_yuji_anims.py [clip...]

Yuji fights like the strongest kid in the school: bladed and low, the whole body behind every blow, each move with a shape of
its own. The King wearing him hardly bothers: tall, slow to start, long open-handed arcs, chin up.
Names, lengths, contact times, loops and blends belong to the server's timing: they are kept from the clips there already
(NEW holds those of the M1s that were everyone's before). Poses are written with tools/body_kit.py."""
import json
import math
import os
import sys
from multiprocessing import Pool

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from body_kit import ANIMS, Pose, bake, write  # noqa: E402

sin, cos, pi = math.sin, math.cos, math.pi
ONLY = set(sys.argv[1:])
JOBS = {}
WHO = 'tools/gen_yuji_anims.py'

NEW = {
    'yuji_light_1': (450, 40, 150, 'ATTACK'), 'yuji_light_2': (450, 40, 150, 'ATTACK'), 'yuji_light_3': (500, 40, 150, 'ATTACK'),
    'yuji_light_4': (700, 25, 200, 'ATTACK'), 'yuji_air_1': (450, 50, 150, 'ATTACK'), 'yuji_air_2': (450, 50, 150, 'ATTACK'),
    'yuji_air_3': (500, 50, 150, 'ATTACK'), 'yuji_heavy': (800, 25, 250, 'ATTACK'), 'yuji_uppercut': (650, 25, 200, 'ATTACK'),
    'yuji_downslam': (650, 25, 200, 'ATTACK'), 'yuji_sprint': (800, 50, 200, 'MOVEMENT'), 'yuji_stomp': (650, 75, 150, 'ATTACK')}


def meta(name):
    if name in NEW:
        d, i, o, p = NEW[name]
        return {'duration': d, 'blendIn': i, 'blendOut': o, 'priority': p, 'authored': WHO}
    if name == 'yuji_heavy_charge':
        return {'duration': 1350, 'blendIn': 75, 'blendOut': 150, 'priority': 'ATTACK', 'loop': True, 'loopStart': 350, 'loopEnd': 1350, 'authored': WHO}
    d = json.load(open(os.path.join(ANIMS, 'yuji', name + '.json')))
    return {k: v for k, v in d.items() if k not in ('name', 'keys', 'authored')} | {'authored': WHO}


def clip(name, keys, contact=(), live=None, lead=1.0):
    JOBS[name] = keys, contact if isinstance(contact, tuple) else (contact,), live, lead


def bake_one(name):
    keys, contact, live, lead = JOBS[name]
    m = meta(name)
    end = m['duration']
    keys = [(t if t >= 0 else end, p, e) for t, p, e in keys]
    if keys[-1][0] < end:
        keys.append((end, keys[-1][1], 'linear'))
    ts = {0, end} | {t for t, _, _ in keys}
    t, fast = 0, [(c - 110, c + 90) for c in contact]
    while t < end:
        ts.add(t)
        moving = any(a <= t <= b for a, b in fast) or any(t0 <= t < t1 and p is not q for (t0, p, _), (t1, q, _) in zip(keys, keys[1:]))
        t += 17 if any(a <= t <= b for a, b in fast) else 30 if moving else 50
    if m.get('loop'):
        ts |= {m['loopStart'], m['loopEnd']}
    ts = sorted(ts)
    ts = [t for i, t in enumerate(ts) if i == 0 or t - ts[i - 1] >= 6 or t in contact or t in (end, m.get('loopStart'), m.get('loopEnd'))]
    write('yuji', name, m, bake(keys, ts, live(m) if live else None, lead), contact)
    return name


# ---------------------------------------------------------------------------------------------------------------- Yuji
GR, GL = ((.35, -.85, .4), (-.32, .8, .5)), ((-.22, -.5, .85), (.12, .75, .65))
S = Pose(root=(0, -2.6, .2), hips=(8, 24, 0), chest=(11, 10, 0), look=(3, 0, 0), R=GR, L=GL, rf=(3.4, -4.4, 1.4), lf=(-2.6, 4.2))


def breathe(amp=1.0, shake=0.0, cycles=1, **more):
    """What keeps a held pose alive: weight and breath, and the shaking of a body holding something in."""
    def make(m):
        a, b = m.get('loopStart', 0), m.get('loopEnd', m['duration'])

        def f(t):
            k, p = min(1, t / max(1, a)) if a else 1, 2 * pi * cycles * (t - a) / (b - a)
            q = 2 * pi * (t - a) / (b - a)
            j = shake * (sin(11 * q) + .6 * sin(17 * q + 1))
            j2 = shake * (sin(13 * q + 2) + .6 * sin(19 * q))
            d = {'root': (.35 * amp * sin(p), -.45 * amp * (1 - cos(p)) / 2 + j * .06, .2 * amp * sin(p - 1)), 'hips': (0, .8 * amp * sin(p - .3), 0),
                 'chest': (2.0 * amp * sin(p - .5) + j * .5, 1.4 * amp * sin(p - .8) + j2 * .4, 0), 'head': (-1.6 * amp * sin(p - .9) + j2 * .3, 0, .8 * amp * sin(p - .4)),
                 'R': (2.6 * amp * sin(p - 1.1) + j, j2 * .6, 1.2 * amp * sin(p - .7)), 'L': (2.4 * amp * sin(p - 1.5) + j2 * .7, 0, -1.2 * amp * sin(p - .9)),
                 'Rf': (2.5 * amp * sin(p - 1.6) + j,), 'Lf': (2.5 * amp * sin(p - 1.9),)}
            for n, v in more.items():
                d[n] = tuple(x + y * sin(p) for x, y in zip(d.get(n, (0, 0, 0)), v))
            return {n: tuple(x * k for x in v) + (0,) * (3 - len(v)) for n, v in d.items()}
        return f
    return make


def m1s():
    # 1: the lead hand, thrown off a step in. Short, straight, already coming back.
    a = S(root=(0, -2.8, -1.4), hips=(6, 30, 0), chest=(8, 12, 0), L=((-.45, -.75, .4), (.15, .6, .75)))
    b = S(root=(-.4, -3.0, 3.4), hips=(11, 44, 0), chest=(12, 30, 3), L=((.03, .04, 1), (.05, .05, 1)), R=((.45, -.8, .2), (-.45, .8, .5)), rf=(3.6, -3.4, 2.8), lf=(-2.4, 7.4))
    clip('yuji_light_1', [(0, a, 'linear'), (100, b, 'in'), (165, b(root=(-.4, -3.1, 3.9), chest=(13, 33, 3)), 'out'), (320, S, 'io')], 100)
    # 2: the cross. All of the back leg in it, the heel turned out, the shoulder to his chin.
    a = S(root=(.4, -3.2, -.6), hips=(6, 36, 0), chest=(8, 26, -3), R=((.55, -.5, -.65), (-.05, .35, .95)), L=((-.1, -.3, .95), (.1, .5, .85)), lf=(-2.4, 5.2))
    b = S(root=(-.8, -3.6, 3.4), hips=(13, -30, 0), chest=(13, -36, -4), R=((-.05, .03, 1), (-.03, .03, 1)), L=((-.55, -.75, .25), (.4, .85, .35)), rf=(2.8, -3.0, 3.6), lf=(-3.0, 6.4))
    clip('yuji_light_2', [(0, a, 'linear'), (100, b, 'in'), (175, b(root=(-.9, -3.8, 4.2), chest=(15, -42, -4)), 'out'), (330, S, 'io')], 100)
    # 3: the lead hook, off the cross's coil: the elbow up, the whole trunk swung round behind it.
    a = S(root=(-1.0, -3.4, .8), hips=(8, -20, 0), chest=(10, -32, 5), L=((-.85, -.3, .2), (.1, .1, 1)), rf=(3.2, -3.6, 2.6), lf=(-3.2, 5.4))
    b = S(root=(.8, -3.0, 2.4), hips=(9, 26, 0), chest=(8, 32, -6), L=((-.45, .08, .95), (.92, .1, .35)), R=((.4, -.85, .3), (-.45, .8, .4)), rf=(3.6, -3.8, 1.0), lf=(-2.8, 6.0, 2.4))
    c = b(root=(1.2, -2.8, 2.2), hips=(8, 40, 0), chest=(8, 46, -8), L=((.1, .1, 1), (1, .05, -.1)))
    clip('yuji_light_3', [(0, a, 'linear'), (100, b, 'in'), (170, c, 'out'), (350, S, 'io')], 100)
    # 4: the roundhouse. Knee up and over, hips thrown through, the body laid back away from it.
    a = S(root=(-.6, -2.4, 0), hips=(2, 30, 0), chest=(4, 14, 0), rf=(3.0, -2.6, 3.4), lf=(-2.4, 3.4))
    n = S(root=(-1.0, -.8, .6), hips=(-6, 6, -8), chest=(2, 10, -4), rf=('air', (.75, .1, .65), (.25, -.45, -.85), 40), lf=(-1.4, 1.6, .6), R=((.6, -.7, .1), (.1, .3, .9)))
    b = S(root=(-1.4, -.6, .4), hips=(-16, -50, -22), chest=(-8, 26, -8), look=(0, 0, -8), rf=('air', (.12, .42, .9), (-.12, .3, .95), 45), lf=(-1.2, 1.4, 1.6), R=((.75, -.55, -.35), (.5, -.75, -.1)), L=((-.3, -.45, .8), (.3, .75, .6)))
    c = b(hips=(-10, -78, -18), chest=(0, 26, -4), rf=('air', (-.55, .3, .8), (-.85, .05, .5), 40), R=((.6, -.7, -.5), (.6, -.7, -.3)))
    d = S(root=(0, -3.2, 1.0), hips=(10, -16, 0), chest=(10, -8, 0), rf=(1.2, 6.2), lf=(-1.6, 1.0, 1.0))
    clip('yuji_light_4', [(0, a, 'linear'), (75, n, 'io'), (150, b, 'in'), (235, c, 'out'), (430, d, 'io'), (640, S, 'io')], 150)

    # In the air: the legs answer the arms.
    up = lambda r=(.12, -.55, .8), l=(-.12, -.9, .1), rs=(.05, -.9, -.45), ls=(-.05, -.55, -.85): dict(rf=('air', r, rs, 35), lf=('air', l, ls, 40))  # noqa: E731
    A = S(root=(0, 0, 0), hips=(6, 16, 0), chest=(8, 8, 0), **up())
    a = A(hips=(0, 34, 0), chest=(2, 26, 0), R=((.7, -.1, -.7), (-.1, .5, .85)), **up((.15, -.9, -.2), (-.1, -.4, .9), (.1, -.5, -.85), (0, -.95, -.2)))
    b = A(hips=(14, -24, 0), chest=(18, -36, -4), R=((-.05, -.1, 1), (-.02, -.14, 1)), L=((-.6, -.7, -.2), (.2, .8, .5)), **up((.1, -.55, .8), (-.1, -.8, -.6), (.05, -.95, -.1), (-.1, -.35, -.95)))
    clip('yuji_air_1', [(0, a, 'linear'), (100, b, 'in'), (170, b(chest=(20, -42, -4)), 'out'), (360, A, 'io')], 100)
    a = A(hips=(6, -22, 0), chest=(6, -34, 0), L=((-.75, -.4, -.4), (0, -.1, 1)), **up((.1, -.55, .8), (-.1, -.8, -.6), (.05, -.95, -.1), (-.1, -.35, -.95)))
    b = A(hips=(2, 30, 0), chest=(-4, 38, 6), L=((-.1, .3, .95), (.15, .95, .35)), R=((.5, -.8, .1), (-.3, .85, .4)), **up((.15, -.85, -.45), (-.1, -.25, 1), (.1, -.4, -.9), (0, -.95, .1)))
    clip('yuji_air_2', [(0, a, 'linear'), (100, b, 'in'), (170, b(chest=(-8, 44, 6), L=((-.05, .55, .85), (.2, 1, .1))), 'out'), (360, A, 'io')], 100)
    # (The knee that lifts them to the end of the string.)
    a = A(hips=(14, 20, 0), chest=(14, 8, 0), R=((.4, .1, .95), (-.1, .25, .95)), L=((-.4, .1, .95), (.1, .25, .95)), **up((.15, -.9, -.5), (-.1, -.9, .3), (.1, -.5, -.9), (0, -.9, -.4)))
    b = A(root=(0, 2.2, 1.4), hips=(-14, -20, 0), chest=(6, -4, 0), look=(8, 0, 0), R=((.55, -.75, .3), (.0, -.6, .8)), L=((-.55, -.75, .3), (0, -.6, .8)), **up((.05, .55, .85), (-.1, -.95, -.35), (.02, -.75, -.4), (-.1, -.75, -.7)))
    clip('yuji_air_3', [(0, a, 'linear'), (100, b, 'in'), (185, b(root=(0, 2.8, 1.8), hips=(-20, -26, 0)), 'out'), (400, A, 'io')], 100)

    # The heavy: everything he has, brought over the top from behind his own back.
    W = S(root=(.8, -3.6, -2.2), hips=(2, 42, 4), chest=(0, 38, 8), look=(3, 0, 4), R=((.75, .25, -.75), (.15, .85, .3)), L=((-.05, .02, 1), (.05, .35, .95)), rf=(4.2, -5.6), lf=(-2.6, 4.6, 0))
    clip('yuji_heavy_charge', [(0, S, 'linear'), (260, W(root=(1.0, -3.9, -2.6)), 'out'), (350, W, 'io')], live=breathe(.6, .7))
    m = W(root=(0, -2.0, .6), hips=(4, 20, 2), chest=(-4, 30, 4), R=((.75, .6, -.15), (.2, .9, -.3)), lf=(-2.8, 6.4, 0, 2.2))
    b = S(root=(-1.0, -4.8, 4.8), hips=(20, -34, 0), chest=(22, -40, -8), R=((-.1, .1, 1), (-.1, -.12, 1)), L=((-.65, -.55, -.45), (-.2, -.3, .9)), rf=(3.0, -4.4, 4.0), lf=(-3.0, 8.8))
    c = b(root=(-1.4, -5.8, 5.2), hips=(26, -44, 0), chest=(30, -48, -12), R=((-.45, -.45, .8), (-.55, -.65, .55)))
    clip('yuji_heavy', [(0, W, 'linear'), (90, m, 'io'), (200, b, 'in'), (300, c, 'out'), (400, c, 'linear'), (680, S, 'io')], 200)

    # The uppercut: down under them, then up through them onto his toes.
    a = S(root=(.8, -6.2, .8), hips=(20, 22, 4), chest=(20, 22, 8), look=(-4, 0, 0), R=((.45, -.85, -.3), (.1, -.3, .95)), rf=(3.6, -3.6, 2.0), lf=(-2.8, 5.0))
    b = S(root=(-.4, 1.0, 2.6), hips=(-10, -22, 0), chest=(-16, -26, -6), look=(-32, 0, 0), R=((.02, .72, .7), (-.08, 1, .12)), L=((-.6, -.75, -.2), (-.1, -.2, .95)), rf=(2.8, -.8, 4.4), lf=(-2.6, 4.0, 3.0))
    c = b(root=(-.5, 1.8, 2.8), hips=(-14, -34, 0), chest=(-20, -34, -8), R=((-.05, .95, .3), (-.15, 1, -.1)))
    clip('yuji_uppercut', [(0, a, 'linear'), (60, a(root=(.8, -6.6, 1.0)), 'out'), (150, b, 'in'), (250, c, 'out'), (330, c, 'linear'), (560, S, 'io')], 150)

    # The downslam: both hands locked, hauled back over his head and brought down like an axe.
    a = A(root=(0, 1, -.6), hips=(-14, 0, 0), chest=(-26, 0, 0), look=(12, 0, 0), R=((.3, .9, -.2), (-.35, .25, -.9)), L=((-.3, .9, -.2), (.35, .25, -.9)), **up((.15, -.75, -.5), (-.15, -.75, -.5), (.1, -.25, -1), (-.1, -.25, -1)))
    b = A(root=(0, -.4, 1.6), hips=(26, 0, 0), chest=(38, 0, 0), look=(34, 0, 0), R=((.2, -.35, .95), (-.28, -.6, .75)), L=((-.2, -.35, .95), (.28, -.6, .75)), **up((.15, -.35, .95), (-.15, -.35, .95), (.08, -.9, -.4), (-.08, -.9, -.4)))
    c = b(hips=(32, 0, 0), chest=(46, 0, 0), R=((.2, -.85, .5), (-.28, -.95, .05)), L=((-.2, -.85, .5), (.28, -.95, .05)))
    clip('yuji_downslam', [(0, a, 'linear'), (55, a(chest=(-32, 0, 0)), 'out'), (150, b, 'in'), (230, c, 'out'), (330, c, 'linear'), (560, A, 'io')], 150)

    # The running kick: off one foot, the other through them, the rest of him laid out behind it.
    a = S(root=(0, -3.4, 1.0), hips=(18, 10, 0), chest=(16, -14, 0), R=((.4, -.2, .9), (-.1, .4, .9)), L=((-.6, -.5, -.6), (-.1, -.5, .8)), rf=(2.4, -5.0, 4.0), lf=(-2.0, 4.0))
    b = S(root=(0, 4.0, 3.6), hips=(-34, -34, -10), chest=(-4, 10, -6), look=(2, 0, -6), rf=('air', (.1, .1, 1), (.02, .06, 1), -5), lf=('air', (-.45, -.25, .75), (.2, -.6, -.8), 30), R=((.75, -.4, -.5), (.6, -.7, -.2)), L=((-.35, -.3, .9), (.35, .75, .5)))
    d = S(root=(0, -6.0, 3.0), hips=(20, 6, 0), chest=(20, 4, 0), look=(0, 0, 0), rf=(2.0, 6.0), lf=(-3.0, -3.0, 3.4), R=((.6, -.7, .3), (-.1, -.2, 1)), L=((-.7, -.4, -.5), (-.3, -.8, .3)))
    clip('yuji_sprint', [(0, a, 'linear'), (55, a(root=(0, -1.0, 2.0), rf=('air', (.2, -.2, .95), (.1, -.8, -.5), 10), lf=(-2.0, 3.4, 3.4)), 'io'), (150, b, 'in'), (290, b(root=(0, 4.2, 4.2), chest=(-8, 10, -6)), 'out'), (450, d, 'io'), (720, S, 'io')], 150)

    # The stomp: the knee to his chest, then the heel through them.
    a = S(root=(-.8, -.6, -.4), hips=(-8, 6, -4), chest=(6, 4, 0), look=(26, 0, 0), rf=('air', (.2, .55, .85), (.08, -.85, -.3), -10), lf=(-1.4, 0), R=((.7, -.45, -.3), (.1, .3, .95)), L=((-.7, -.3, .5), (.1, .5, .85)))
    b = S(root=(0, -4.6, 2.2), hips=(16, -10, 0), chest=(24, -8, 0), look=(38, 0, 0), rf=(1.8, 6.6), lf=(-2.6, -2.6, 2.4), R=((.55, -.8, -.4), (.2, -.9, .3)), L=((-.75, -.55, -.35), (-.3, -.7, .6)))
    clip('yuji_stomp', [(0, S, 'linear'), (75, a, 'out'), (150, b, 'in3'), (240, b(root=(0, -5.2, 2.4), chest=(28, -12, 0)), 'out'), (330, b(root=(0, -5.2, 2.4), chest=(28, -12, 0)), 'linear'), (560, S, 'io')], 150)


def divergent():
    W = S(root=(1.0, -4.6, -2.0), hips=(6, 44, 4), chest=(6, 34, 6), look=(2, 0, 3), R=((.5, -.3, -.85), (.1, -.05, 1)), L=((-.05, .02, 1), (.02, .25, 1)), lh=(-50, 0, 0), rf=(4.2, -6.0), lf=(-2.8, 5.4))
    clip('divergent_windup', [(0, S, 'linear'), (170, S(root=(-.3, -2.8, 1.0), hips=(9, 10, 0), chest=(10, 0, 0)), 'io'), (450, W, 'io')], live=breathe(.7, .55))
    b = S(root=(-1.0, -5.2, 5.4), hips=(16, -34, 0), chest=(14, -40, -5), R=((-.03, .04, 1), (-.02, .02, 1)), L=((-.6, -.4, -.7), (-.1, -.2, 1)), rf=(3.0, -6.6, 4.4), lf=(-3.0, 9.2))
    c = b(root=(-1.2, -5.6, 6.2), hips=(18, -40, 0), chest=(16, -46, -6))
    clip('divergent_punch', [(0, W, 'linear'), (100, b, 'in'), (170, c, 'out'), (330, c(root=(-1.1, -5.4, 6.0)), 'linear'), (640, S, 'io')], 100)
    # Black Flash: the same fist, all of him wrung out behind it; the back foot leaves the ground.
    b = b(root=(-1.2, -4.4, 6.6), hips=(24, -46, 0), chest=(20, -44, -10), look=(0, 0, -6), L=((-.75, .15, -.65), (-.4, .5, -.75)), rf=('air', (.3, -.65, -.75), (.25, -.25, -1), 50), lf=(-3.0, 9.6))
    c = b(root=(-1.4, -5.0, 7.4), hips=(28, -52, 0), chest=(22, -50, -12), rf=('air', (.3, -.45, -.9), (.25, .05, -1), 50))
    r = S(root=(0, -5.4, 3.4), hips=(16, -8, 0), chest=(16, -10, 0), rf=(3.4, -2.6, 3.2), lf=(-3.0, 7.6), R=((.2, -.4, .9), (-.1, -.1, 1)))
    clip('black_flash_punch', [(0, W, 'linear'), (100, b, 'in3'), (180, c, 'out'), (360, c(root=(-1.4, -5.2, 7.6)), 'linear'), (520, r, 'io'), (730, S, 'io')], 100)
    a = S(root=(0, -3.2, .6), hips=(8, 10, 0), chest=(10, 6, 0))
    k = W(root=(1.4, -5.6, -3.4), hips=(8, 56, 6), chest=(4, 44, 10), R=((.55, .05, -.9), (.25, .55, .6)), L=((.1, .1, 1), (.5, .35, .8)))
    clip('black_flash', [(0, a, 'linear'), (170, k, 'out'), (190, k, 'linear'), (260, b, 'in3'), (340, c, 'out'), (500, c(root=(-1.4, -5.2, 7.6)), 'linear'), (640, r, 'io'), (790, S, 'io')], 260)
    b = S(root=(-.6, 3.6, 3.6), hips=(-12, -34, 0), chest=(-22, -34, -8), look=(-38, 0, 0), R=((.0, .85, .55), (-.08, 1, .05)), L=((-.6, -.8, -.3), (-.3, -.9, .2)), rf=('air', (.12, -.05, 1), (.05, -.85, -.5), 35), lf=('air', (-.1, -1, -.15), (-.05, -.95, -.3), 60))
    clip('black_flash_uppercut', [(0, W(root=(1.0, -7.0, .4), hips=(22, 34, 4), chest=(20, 26, 6), R=((.45, -.85, -.4), (.1, -.2, 1))), 'linear'), (100, b, 'in'), (230, b(root=(-.6, 5.2, 3.8), hips=(-16, -48, 0), R=((-.1, .98, .2), (-.15, 1, -.1))), 'out'), (330, b(root=(-.6, 4.6, 3.8), hips=(-16, -50, 0), R=((-.1, .98, .2), (-.15, 1, -.1))), 'io'),
                                 (500, S(root=(0, -5.0, 2.0), hips=(18, 0, 0), chest=(16, -4, 0), rf=(3.4, -2.0, 2.0), lf=(-3.0, 5.0)), 'in'), (710, S, 'io')], 100)
    b = S(root=(0, 8.0, 4.0), hips=(-58, 0, 0), chest=(-14, 0, 0), look=(-14, 0, 0), rf=('air', (.16, .04, 1), (.1, .06, 1), -8), lf=('air', (-.16, .04, 1), (-.1, .06, 1), -8), R=((.85, -.1, -.4), (.7, .4, -.4)), L=((-.85, -.1, -.4), (-.7, .4, -.4)))
    d = S(root=(0, -7.6, 0), hips=(30, 4, 0), chest=(26, 0, 0), look=(-6, 0, 0), rf=(3.6, -2.4, 3.6), lf=(-3.4, 4.0), R=((.35, -.85, .55), (.1, -.95, .2)), L=((-.75, -.4, -.4), (-.3, -.8, .2)))
    clip('black_flash_dropkick', [(0, S(root=(0, -4.6, 0), hips=(16, 6, 0), chest=(18, 0, 0), R=((.6, -.5, -.6), (.3, -.6, .5)), L=((-.6, -.5, -.6), (-.3, -.6, .5))), 'linear'), (50, b(root=(0, 4.5, 1.0), hips=(-30, 0, 0), rf=('air', (.16, .35, .9), (.1, -.75, -.4), 0), lf=('air', (-.16, .35, .9), (-.1, -.75, -.4), 0)), 'io'),
                                 (100, b, 'in'), (230, b(root=(0, 7.0, 5.0), hips=(-62, 0, 0)), 'out'), (400, d(root=(0, -5.0, 1.0)), 'io'), (460, d, 'out'), (520, d, 'linear'), (720, S, 'io')], 100)


def strikes():
    # Cursed Strikes. The hand out, down over the front knee; then gone, sliding under everything; then the rain.
    R = S(root=(0, -7.0, -.6), hips=(22, 30, 0), chest=(20, 14, 0), look=(-4, 0, 0), R=((.55, -.1, -.85), (.25, .1, .95)), L=((-.05, .02, 1), (0, -.1, 1)), lh=(-40, 0, 0), rf=(4.0, -6.4, 2.6), lf=(-3.2, 5.4))
    clip('cursed_strikes_ready', [(0, S, 'linear'), (160, S(root=(0, -1.6, -.8), hips=(2, 30, 0), chest=(0, 16, 0), L=((-.15, .2, 1), (.05, .4, .9))), 'io'), (450, R, 'io')], live=breathe(.7, .3))
    D = S(root=(0, -8.0, 1.6), hips=(38, 16, 0), chest=(22, 6, 0), look=(-6, 0, 0), R=((.55, .05, -.85), (.4, .1, -.9)), L=((-.6, -.05, -.8), (-.45, .1, -.9)), rf=(2.8, -8.6, 3.2), lf=(-2.6, 7.0))
    clip('cursed_strikes_slide', [(0, R, 'linear'), (120, D, 'out')], live=breathe(.8, .35, 4))
    # The rain: right, left, up top, to the body; each one thrown from the floor, the weight dropping onto the other foot.
    ks = [(0, S(root=(-.6, -4.0, 3.0), hips=(16, -20, 0), chest=(12, -34, -4), R=((-.05, .06, 1), (-.02, .06, 1)), L=((-.5, -.7, -.35), (.1, .4, .9)), rf=(3.0, -4.0, 3.0), lf=(-3.0, 6.0)), 'linear')]
    shots = [('L', .12, 'line'), ('R', -.45, 'body'), ('L', .1, 'hook'), ('R', .2, 'line'), ('L', -.45, 'body'), ('R', .1, 'hook')]
    for i, (s, h, kind) in enumerate(shots):
        m, t = 1 if s == 'R' else -1, 250 * (i + 1)
        low = -1.6 if kind == 'body' else 0
        reach = {'line': ((-.05 * m, h, 1), (-.02 * m, h, 1)), 'body': ((.15 * m, h, .95), (-.2 * m, h * .6, 1)), 'hook': ((.5 * m, h, .9), (-.9 * m, h, .4))}[kind]
        side, other = ('R', 'L') if s == 'R' else ('L', 'R')
        load = Pose(root=(.6 * m, -3.8 + low, 1.4), hips=(12 - low * 4, 14 * m, 0), chest=(8 - low * 5, 24 * m, 5 * m), look=(4, 0, 0), rf=(3.2, -4.0, 1.4 if m > 0 else 2.6), lf=(-3.0, 5.6 + .3 * i),
                    **{side: ((.6 * m, -.45, -.65), (-.05 * m, .3, .95)), other: ((-.2 * m, -.1, 1), (.3 * m, .3, .9))})
        hit = Pose(root=(-.7 * m, -4.2 + low, 3.4), hips=(15 - low * 4, -20 * m, 0), chest=(12 - low * 6, -36 * m, -5 * m), look=(4, 0, 0), rf=(3.0, -3.6, 3.2 if m > 0 else 1.0), lf=(-3.0, 6.0 + .3 * i, 0 if m > 0 else 1.4),
                   **{side: reach, other: ((-.5 * m, -.75, -.25), (.2 * m, .55, .8))})
        ks += [(t - 110, load, 'io'), (t, hit, 'in'), (t + 45, hit(chest=(13 - low * 6, -41 * m, -5 * m), root=(-.8 * m, -4.4 + low, 3.9)), 'out')]
    last = ks[-1][1]
    ks.append((-1, last, 'linear'))
    clip('cursed_strikes_flurry', ks, (750,))
    # The last one, wound back until his shoulder faces away.
    k = S(root=(1.4, -6.0, -3.0), hips=(8, 52, 6), chest=(6, 42, 10), R=((.6, -.1, -.9), (.15, .25, .9)), L=((.1, .02, 1), (.4, .3, .9)), rf=(4.4, -6.0), lf=(-2.8, 6.0))
    b = S(root=(-1.2, -6.4, 6.6), hips=(24, -42, 0), chest=(18, -42, -8), R=((-.05, -.02, 1), (-.02, .05, 1)), L=((-.75, -.05, -.7), (-.3, -.1, -.95)), rf=(3.0, -8.0, 4.4), lf=(-3.2, 9.8))
    clip('cursed_strikes_final', [(0, last, 'linear'), (110, k, 'out'), (135, k, 'linear'), (200, b, 'in'), (290, b(root=(-1.4, -6.8, 7.4), chest=(20, -48, -9)), 'out'), (380, b(root=(-1.4, -6.8, 7.4), chest=(20, -48, -9)), 'linear'), (630, S, 'io')], 200)
    # The finisher: heel, floor, wheel.
    c = S(root=(-.8, -1.4, -.4), hips=(-8, 10, 0), chest=(6, 0, 0), rf=('air', (.15, .5, .85), (.05, -.6, -.55), 0), lf=(-1.8, 1.0))
    b = S(root=(-1.0, -1.2, 1.8), hips=(-28, -18, 0), chest=(-8, 4, 0), rf=('air', (.03, .3, 1), (0, .24, 1), -20), lf=(-1.6, .6, 1.2), R=((.7, -.55, -.35), (.3, -.5, .8)), L=((-.5, -.55, .5), (.2, .6, .75)))
    clip('cursed_strikes_kick', [(0, last, 'linear'), (45, c, 'io'), (100, b, 'in'), (180, b(root=(-1.0, -1.2, 2.4), hips=(-32, -20, 0)), 'out'), (360, S(root=(0, -4.0, 2.0), hips=(14, -8, 0), chest=(12, 0, 0), rf=(1.8, 6.0), lf=(-2.6, -1.0, 1.4)), 'io'), (510, S, 'io')], 100)
    b2 = S(root=(0, -9.0, 3.0), hips=(44, 6, 0), chest=(40, 30, 0), look=(24, 0, 0), L=((.12, -.95, .4), (.1, -1, .1)), R=((.7, .15, -.7), (.3, .8, -.3)), rf=(3.6, -5.0, 3.6), lf=(-3.6, 5.0))
    clip('cursed_strikes_floor', [(0, S(root=(0, -2.0, 1.6), hips=(4, -8, 0), chest=(-4, -26, 0), L=((-.4, .75, .1), (.1, .9, -.3)), rf=(2.2, 4.0, 1.0), lf=(-2.6, 2.0)), 'linear'), (100, b2, 'in'), (170, b2(root=(0, -9.6, 3.2)), 'out'), (380, b2(root=(0, -8.2, 2.0), chest=(30, 10, 0)), 'io')], 100)
    spin(b2)
    # Stopped on a guard: the slide knocked out from under him, up on his heels.
    clip('cursed_strikes_blocked', [(0, D(root=(0, -6.0, 2.0)), 'linear'), (70, S(root=(0, -1.6, -2.8), hips=(-10, 8, 0), chest=(-18, 0, 4), look=(2, 0, 0), R=((.75, .1, .6), (.3, .85, .5)), L=((-.75, .15, .6), (-.3, .85, .45)), rf=(3.8, -6.0), lf=(-2.8, 3.0, 0, .6)), 'out'),
                                    (170, S(root=(0, -4.4, -2.4), hips=(8, 16, 0), chest=(10, 4, 0), rf=(3.8, -6.6), lf=(-2.8, 2.4)), 'io'), (360, S, 'io')])
    # In the air: the hop, tucked and coiled, then both heels thrown at the ground in front.
    T = S(root=(0, 4.0, 0), hips=(20, 12, 0), chest=(26, 4, 0), look=(14, 0, 0), rf=('air', (.18, .35, .9), (.08, -.85, -.35), 15), lf=('air', (-.18, .1, .95), (-.08, -.8, -.6), 25), R=((.6, -.5, -.55), (.3, -.2, .9)), L=((-.6, -.5, -.55), (-.3, -.2, .9)))
    clip('cursed_strikes_hop', [(0, S(root=(0, -5, 0), hips=(16, 14, 0), chest=(16, 0, 0)), 'linear'), (140, T(root=(0, 3.0, 0), hips=(0, 10, 0), chest=(-6, 0, 0), R=((.4, .85, .2), (.1, .9, .2)), L=((-.4, .85, .2), (-.1, .9, .2)), rf=('air', (.12, -.5, .85), (.05, -.95, -.2), 40), lf=('air', (-.1, -1, 0), (-.05, -1, -.2), 60)), 'out'), (300, T, 'io')], live=breathe(1.0, .2))
    K = S(root=(0, 6.0, 1.0), hips=(-34, -14, 0), chest=(-4, 0, 0), look=(22, 0, 0), rf=('air', (.1, -.38, .92), (.03, -.42, .9), -15), lf=('air', (-.2, .1, 1), (-.05, -.75, .3), 10), R=((.85, .25, -.4), (.6, .75, -.1)), L=((-.85, .2, -.4), (-.7, .6, -.3)))
    clip('cursed_strikes_dropkick', [(0, T, 'linear'), (110, K, 'out'), (200, K, 'linear')], live=breathe(.9, .5, 3))
    d = S(root=(0, -8.4, 1.0), hips=(34, 0, 0), chest=(30, -14, 0), look=(2, 0, 0), rf=(2.6, 5.4), lf=(-3.6, -4.0, 3.6), R=((.3, -.85, .5), (.15, -.98, .15)), L=((-.75, .3, -.6), (-.5, .75, -.4)))
    clip('cursed_strikes_land', [(0, K, 'linear'), (80, d, 'in'), (150, d(root=(0, -9.2, 1.2), chest=(34, -14, 0)), 'out'), (290, d, 'io'), (560, S, 'io')], 80)


def spin(b2):
    # Up off the floor with his back turned, the heel coming all the way round.
    w = Pose(b2)(rr=(0, 0, 0))
    b = S(root=(0, .6, .6), hips=(26, 0, 0), chest=(14, 0, 0), head=(-20, -50, 0), rr=(0, -172, 0), rf=('air', (.1, .22, -1), (.06, .3, -.95), -10), lf=(-1.0, 1.4, 1.4), R=((.6, -.5, .5), (-.3, .3, .8)), L=((-.75, -.1, .5), (-.1, .2, 1)))
    c = b(rr=(0, -250, 0), hips=(16, 0, 0), rf=('air', (.75, .15, -.5), (.8, 0, -.4), 0), head=(-10, -40, 0))
    e = S(root=(0, -4.6, .4), rr=(0, -360, 0), hips=(14, 20, 0), chest=(14, 8, 0))
    clip('cursed_strikes_spin', [(0, w, 'linear'), (100, b, 'in'), (190, c, 'linear'), (360, e, 'out'), (560, S(rr=(0, -360, 0)), 'io')], 100, lead=.5)


def crushing():
    # Crushing Blow. The hand held up and shaking with it, the other already picking the spot.
    W = S(root=(.8, -5.4, -1.6), hips=(4, 36, 4), chest=(-2, 26, 10), look=(8, 0, 4), R=((.75, .45, -.5), (.25, .95, .1)), rh=(-20, 0, 0), L=((-.1, -.25, 1), (.05, -.3, 1)), lh=(-45, 0, 0), rf=(4.6, -5.2), lf=(-3.4, 5.6))
    clip('crushing_blow_charge', [(0, S, 'linear'), (150, S(root=(0, -4.4, .8), hips=(14, 14, 0), chest=(16, -10, 0), R=((.4, -.9, .3), (.1, -.9, .5))), 'io'), (350, W, 'over')], live=breathe(.6, 1.0))
    b = S(root=(-.4, -9.4, 4.4), hips=(42, -16, 0), chest=(42, -22, 0), look=(30, 0, 0), R=((.0, -.85, .6), (.0, -1, .15)), L=((-.75, .25, -.7), (-.55, .65, -.6)), rf=(3.8, -5.4, 4.0), lf=(-3.6, 6.4))
    clip('crushing_blow_whiff', [(0, W, 'linear'), (100, b, 'in3'), (160, b(root=(-.4, -10.0, 4.6)), 'out'), (290, b(root=(-.4, -9.8, 4.4)), 'linear'), (580, S, 'io')], 100)
    # Hold of them: down, and again.
    g = S(root=(0, -3.6, 3.0), hips=(18, 4, 0), chest=(10, -8, 0), look=(4, 0, 0), R=((.3, .05, .95), (-.2, .05, 1)), L=((-.3, -.1, .95), (.2, -.1, 1)), rf=(3.6, -4.8, 2.2), lf=(-3.4, 5.6))
    s1 = S(root=(0, -9.4, 3.6), hips=(42, -4, 0), chest=(38, -14, 0), look=(30, 0, 0), R=((.2, -.7, .75), (-.12, -.9, .45)), L=((-.25, -.65, .75), (.1, -.9, .45)), rf=(3.8, -5.0, 3.8), lf=(-3.6, 6.0))
    up = S(root=(0, .6, -1.6), hips=(-12, 4, 0), chest=(-22, 8, 0), look=(-10, 0, 0), R=((.3, .8, .55), (-.15, .95, .1)), L=((-.3, .8, .55), (.15, .95, .1)), rf=(3.8, -4.6, .6), lf=(-3.4, 4.4, 1.0))
    s2 = s1(root=(0, -10.4, 4.2), hips=(48, -6, 0), chest=(44, -10, 0))
    low = S(root=(0, -9.0, 1.4), hips=(34, 0, 0), chest=(24, 0, 0), look=(6, 0, 0), R=((.3, -.85, .5), (-.1, -.35, .95)), L=((-.3, -.85, .5), (.1, -.35, .95)), rf=(4.2, -2.6, 1.6), lf=(-4.0, 3.6))
    clip('crushing_blow_slam', [(0, g, 'linear'), (60, g(root=(0, -1.0, 1.0), hips=(4, 4, 0), chest=(-6, -4, 0), R=((.3, .6, .75), (-.2, .7, .7)), L=((-.3, .55, .75), (.2, .7, .7))), 'io'), (150, s1, 'in'), (230, s1(root=(0, -10.0, 3.8)), 'out'), (500, up, 'io'), (545, up(chest=(-26, 8, 0)), 'linear'), (650, s2, 'in3'), (740, s2(root=(0, -10.8, 4.4)), 'out'),
                                (850, s2, 'linear'), (1080, low, 'io')], (150,))
    th = S(root=(0, 2.0, 1.0), hips=(-14, 0, 0), chest=(-20, 0, 0), look=(-46, 0, 0), R=((.28, .92, .3), (.1, 1, 0)), L=((-.28, .92, .3), (-.1, 1, 0)), rf=(3.6, -2.0, 4.0), lf=(-3.4, 3.0, 3.6))
    clip('crushing_blow_release', [(0, low, 'linear'), (100, th, 'in'), (220, th(root=(0, 2.4, .8), chest=(-24, 0, 0)), 'out'), (430, S, 'io')], 100)
    hug = S(root=(0, -7.0, 2.0), hips=(18, 0, 0), chest=(6, 0, 0), look=(2, -14, 6), R=((.55, -.35, .9), (-.95, -.05, .5)), L=((-.55, -.3, .9), (.95, -.1, .45)), rf=(4.2, -.6), lf=(-4.2, 2.4))
    clip('crushing_blow_suplex', [(0, g, 'linear'), (60, g(root=(0, -1.0, 1.0), hips=(4, 4, 0), chest=(-6, -4, 0), R=((.3, .6, .75), (-.2, .7, .7)), L=((-.3, .55, .75), (.2, .7, .7))), 'io'), (150, s1, 'in'), (240, s1(root=(0, -10.0, 3.8)), 'out'), (420, s1, 'linear'), (680, hug, 'io'), (900, hug(root=(0, -8.4, 1.6)), 'io')], 150)
    br = S(root=(0, -2.6, 6.0), hips=(-62, 0, 0), chest=(-52, 0, 0), head=(-34, 0, 0), R=((.4, -.25, -.95), (-.75, -.55, -.6)), L=((-.4, -.25, -.95), (.75, -.55, -.6)), rf=(4.0, 1.0, 3.4), lf=(-4.0, 1.4, 3.4))
    clip('crushing_blow_suplex_throw', [(0, hug(root=(0, -8.4, 1.6)), 'linear'), (45, hug(root=(0, -1.0, 2.6), hips=(-14, 0, 0), chest=(-12, 0, 0)), 'io'), (100, br, 'in'), (170, br(root=(0, -3.4, 6.4)), 'out'), (270, br, 'linear'), (480, S(root=(0, -4.0, 0)), 'io')], 100)
    A = S(root=(0, 3.0, 0), hips=(2, 32, 0), chest=(-6, 26, 6), look=(16, 0, 0), R=((.75, .5, -.5), (.2, .95, 0)), L=((-.1, -.2, 1), (.05, -.2, 1)), lh=(-40, 0, 0), rf=('air', (.18, -.7, -.35), (.1, -.35, -.95), 45), lf=('air', (-.12, .15, .95), (-.05, -.85, -.3), 10))
    clip('crushing_blow_air', [(0, S(root=(0, -3, 0)), 'linear'), (220, A(root=(0, 4.2, 0)), 'out'), (350, A, 'io')], live=breathe(1.0, .7))
    F = S(root=(0, 4.0, 2.0), hips=(58, 0, 0), chest=(10, 0, 0), look=(-2, 0, 0), R=((.18, .02, 1), (-.02, -.05, 1)), L=((-.2, -.06, 1), (.02, -.12, 1)), rh=(-30, 0, 0), lh=(-30, 0, 0), rf=('air', (.15, -.1, -.98), (.12, .12, -1), 60), lf=('air', (-.15, -.55, -.6), (-.1, -.02, -1), 60))
    clip('crushing_blow_dash', [(0, A, 'linear'), (130, F(hips=(62, 0, 0)), 'out'), (200, F, 'io')], live=breathe(.9, .3, 3))


def manji():
    # Manji Kick. On one leg, a hand high and a hand low, giving nothing away.
    M = S(root=(-1.2, -1.2, 0), hips=(-4, 12, -5), chest=(4, 14, 5), look=(2, 0, 0), L=((-.45, .8, .35), (.25, .9, .4)), lh=(-35, 0, 0), R=((.7, -.5, .35), (.25, -.5, .85)), rh=(-35, 0, 0), rf=('air', (.45, .22, .85), (.05, -.95, -.15), 20), lf=(-1.5, 0))
    clip('manji_stance', [(0, S, 'linear'), (110, M(root=(-1.2, -.7, 0)), 'out'), (150, M, 'io')], live=breathe(.9, .1, 1, rf=(3, 0, 0), chest=(0, 0, 2.0), root=(.3, 0, 0)))
    # The answer: he drops away sideways onto his hand and the leg comes up through them.
    b = S(root=(-3.0, -7.0, .4), hips=(4, -34, -52), chest=(4, -10, -26), look=(-4, 0, -30), rf=('air', (.45, .72, .75), (.3, .85, .65), 10), lf=(-1.6, 1.0, 2.0), L=((-.45, -.95, .1), (-.2, -1, .05)), R=((.6, .5, .4), (.1, .8, .6)))
    c = b(hips=(4, -56, -56), rf=('air', (-.2, .85, .7), (-.45, .85, .5), 20))
    clip('manji_kick', [(0, M, 'linear'), (100, b, 'in'), (190, c, 'out'), (380, S(root=(-.6, -6.0, .6), hips=(16, -14, 0), chest=(14, -6, 0), rf=(3.6, 2.8), lf=(-2.8, -1.6, 1.6)), 'io'), (580, S, 'io')], 100)
    clip('manji_recover', [(0, M, 'linear'), (150, S(root=(0, -4.0, .6), hips=(12, 18, 0), chest=(12, 4, 0), rf=(3.4, -3.4, 1.6), L=((-.3, .1, .95), (.1, .7, .7))), 'in'), (380, S, 'io')])
    # Under a bullet: bent back flat at the knees.
    clip('manji_dodge', [(0, M, 'linear'), (90, S(root=(0, -5.6, 5.0), hips=(-50, 0, 4), chest=(-34, 10, 4), head=(24, 0, 0), R=((.85, -.4, .1), (.7, -.4, .6)), L=((-.85, -.4, .1), (-.7, -.4, .6)), rf=(3.8, .4, 2.6), lf=(-3.6, 1.4, 2.0)), 'out'), (290, S(root=(0, -6.0, 5.2), hips=(-52, 0, 6), chest=(-36, 14, 6), head=(24, 0, 0), R=((.85, -.3, .1), (.7, -.2, .6)), L=((-.85, -.5, .1), (-.7, -.5, .6)), rf=(3.8, .4, 2.6), lf=(-3.6, 1.4, 2.0)), 'io')])
    # Swooping in on whoever fired, turning over and over along his own length.
    W = Pose(root=(0, 6.0, 0), rr=(64, 0, 0), pivot=14.0, hips=(4, 0, 0), chest=(8, 0, 0), head=(-46, 0, 0), look=(0, 0, 0), R=((.75, -.55, .3), (-.5, -.2, .8)), L=((-.75, -.55, .3), (.5, -.2, .8)), rf=('air', (.15, -.95, .2), (.08, -.7, -.65), 50), lf=('air', (-.12, -1, -.1), (-.06, -.95, -.3), 50))

    def roll(m):
        a, z = m['loopStart'], m['loopEnd']
        return lambda t: {'hips': (0, -720 * (t - a) / (z - a) if t > a else 0, 0), 'root': (.6 * sin(4 * pi * (t - a) / (z - a)), .4 * sin(2 * pi * (t - a) / (z - a)), 0)}
    clip('manji_swoop', [(0, M, 'linear'), (250, W(root=(0, 7, 0)), 'io'), (400, W, 'io')], live=roll, lead=0)
    # The finisher: a kick to the face, the legs locked round, the turn, and down.
    b = S(root=(-.6, 5.6, 2.6), hips=(-30, -44, -16), chest=(-2, 18, -8), look=(0, 0, -6), rf=('air', (.1, .45, .9), (-.05, .4, .95), 0), lf=('air', (-.25, -.5, .55), (0, -.7, -.7), 40), R=((.8, -.3, -.4), (.6, -.6, .2)), L=((-.45, -.3, .8), (.3, .7, .6)))
    lock = S(root=(0, 9.0, 3.0), hips=(-26, 0, 0), chest=(8, 0, 0), look=(16, 0, 0), rf=('air', (.35, .1, .95), (-.65, -.35, .8), 20), lf=('air', (-.35, .1, .95), (.65, -.45, .75), 20), R=((.75, .1, .5), (.35, .8, .5)), L=((-.75, .1, .5), (-.35, .8, .5)))
    clip('manji_face_kick', [(0, M, 'linear'), (45, M(root=(-1, 1, 1), rf=('air', (.45, .5, .7), (.1, -.5, -.6), 0), lf=(-1.4, .6, 3.4)), 'io'), (100, b, 'in'), (180, b(hips=(-34, -58, -16)), 'out'), (330, lock, 'io')], 100)
    clip('manji_grapple_spin', [(0, lock, 'linear'), (90, lock(chest=(14, 24, 0), rr=(0, 20, 0)), 'io'), (520, lock(rr=(0, -330, 0), chest=(-10, -20, 0), R=((.9, .3, 0), (.8, .5, .2)), L=((-.9, .3, 0), (-.8, .5, .2)), root=(0, 11, 3)), 'io'), (600, lock(rr=(0, -360, 0), root=(0, 11.5, 2.0), hips=(-38, 0, 0), chest=(-18, 0, 0), R=((.4, .9, -.1), (.1, .8, -.5)), L=((-.4, .9, -.1), (-.1, .8, -.5))), 'out')], lead=.4)
    d = S(root=(0, -10.0, 1.6), hips=(38, -6, 0), chest=(34, -10, 0), look=(22, 0, 0), rf=(3.0, 4.6), lf=(-3.8, -4.6, 4.0), R=((.12, -.9, .5), (0, -1, .05)), L=((-.3, -.8, .6), (.15, -.95, .3)))
    clip('manji_slam', [(0, lock(root=(0, 11.5, 2.0), hips=(-38, 0, 0), chest=(-18, 0, 0), R=((.4, .9, -.1), (.1, .8, -.5)), L=((-.4, .9, -.1), (-.1, .8, -.5))), 'linear'), (100, d, 'in'), (180, d(root=(0, -10.8, 1.8)), 'out'), (340, d, 'linear'), (640, S, 'io')], 100)


def instincts():
    # The feint: a whole punch in the shoulders, taken back before it leaves them.
    a = S(root=(0, -3.4, 1.4), hips=(10, -2, 0), chest=(12, -12, 4), look=(3, 0, -4), R=((.3, -.35, .9), (-.15, .3, .95)))
    clip('instincts_feint', [(0, a, 'linear'), (60, a(root=(-.2, -3.6, 2.0), chest=(13, -18, 5)), 'out'), (190, S(root=(.6, -3.4, -2.0), hips=(4, 36, 0), chest=(4, 20, -6), look=(3, 0, 5), rf=(3.8, -5.6), lf=(-2.6, 3.4, 1.4)), 'io'), (380, S, 'io')])
    b = S(root=(-1.0, -4.6, 4.8), hips=(12, -36, 0), chest=(6, -38, -6), R=((-.05, .12, 1), (0, .16, 1)), rh=(-60, 0, 0), L=((-.65, -.6, -.4), (0, .1, 1)), rf=(3.0, -5.2, 4.0), lf=(-3.0, 8.0))
    clip('instincts_throw', [(0, S(root=(.8, -5.4, -1.8), hips=(12, 40, 0), chest=(14, 30, 4), R=((.5, -.8, -.45), (.1, -.05, 1)), rh=(-40, 0, 0)), 'linear'), (100, b, 'in'), (180, b(root=(-1.2, -4.8, 5.4), chest=(8, -44, -6)), 'out'), (260, b(root=(-1.2, -4.8, 5.4), chest=(8, -44, -6)), 'linear'), (560, S, 'io')], 100)


# ------------------------------------------------------------------------------------------------------- the King of Curses
KR, KL = ((.3, -.95, .05), (.02, -.75, .7)), ((-.28, -.95, .1), (-.1, -.95, .3))
K = Pose(root=(0, -.8, 0), hips=(-3, 14, 0), chest=(-5, 8, 2), look=(6, 0, 6), R=KR, L=KL, rf=(3.2, -2.2, .4), lf=(-2.8, 2.2))
CLAW = (-28, 0, 0)


def king_m1s():
    air = dict(rf=('air', (.15, -.85, .35), (.1, -.85, -.5), 40), lf=('air', (-.1, -.98, -.2), (-.05, -.85, -.5), 45))
    kick = dict(rf=('air', (.2, -.8, -.5), (.1, -.5, -.85), 45), lf=('air', (-.12, -.45, .85), (-.05, -.9, -.3), 30))
    # 1: the back of the hand, as at a fly: across and away.
    a = K(root=(0, -1.8, -.4), hips=(4, -22, 0), chest=(8, -30, 4), look=(6, 0, 4), R=((-.35, -.05, .9), (-.95, .3, .1)), rh=CLAW, lf=(-2.8, 3.4))
    b = K(root=(0, -2.0, 1.8), hips=(4, 6, 0), chest=(2, 0, -2), look=(4, 0, 4), R=((.12, .1, 1), (.05, .1, 1)), rh=(20, 0, 0), L=((-.45, -.85, -.3), (-.25, -.95, .1)), rf=(3.2, -2.8, 2.0), lf=(-2.8, 5.0))
    c = b(hips=(0, 28, 0), chest=(-4, 26, -4), R=((.85, .3, .3), (.95, .3, .15)), rh=(30, 0, 0))
    # 2: the other hand, up from his side, fingers spread.
    a2 = K(root=(.2, -2.6, .4), hips=(6, 26, 0), chest=(8, 24, -6), look=(6, 0, -4), L=((-.6, -.8, -.35), (-.4, -.8, .4)), lh=CLAW, R=((.6, -.7, -.1), (.3, -.4, .8)), lf=(-2.8, 4.0))
    b2 = K(root=(0, -1.4, 2.0), hips=(2, 24, 0), chest=(-4, 22, 4), look=(2, 0, -4), L=((-.05, .12, 1), (.1, .3, .95)), lh=(10, 0, 0), R=((.55, -.75, -.4), (.35, -.9, 0)), rf=(3.4, -2.8, 2.2), lf=(-2.6, 5.4))
    c2 = b2(root=(0, -.8, 2.0), hips=(-4, 38, 0), chest=(-10, 34, 8), L=((.35, .75, .6), (.5, .85, .1)))
    # 3: raked straight down.
    a3 = K(root=(0, .2, -.6), hips=(-8, 18, 0), chest=(-14, 18, 4), look=(12, 0, 6), R=((.35, .9, .1), (.05, .9, -.45)), rh=(-40, 0, 0), L=((-.45, -.8, .35), (-.1, -.5, .85)), lf=(-2.8, 3.4, 0, .8))
    b3 = K(root=(-.2, -3.4, 3.0), hips=(18, -16, 0), chest=(20, -20, -4), look=(16, 0, 4), R=((.0, .02, 1), (-.02, -.25, .97)), rh=(24, 0, 0), L=((-.6, -.6, -.55), (-.4, -.75, -.4)), rf=(3.2, -3.4, 3.0), lf=(-2.8, 6.2))
    c3 = b3(root=(-.4, -4.4, 3.2), hips=(24, -24, 0), chest=(28, -28, -6), R=((-.2, -.75, .65), (-.3, -.9, .25)))
    for i, (x, y, z, back) in enumerate(((a, b, c, 330), (a2, b2, c2, 340), (a3, b3, c3, 380))):
        clip('shrine_light_%d' % (i + 1), [(0, x, 'linear'), (100, y, 'in'), (180, z, 'out'), (back, K, 'io')], 100)
        q = kick if i != 1 else dict(rf=air['rf'], lf=('air', (-.12, -.7, .6), (-.05, -.8, -.6), 35))
        clip('shrine_air_%d' % (i + 1), [(0, x(root=(0, .5, 0), **air), 'linear'), (100, y(root=(0, .5, 1), **q), 'in'), (180, z(root=(0, .5, 1), **q), 'out'), (back, K(root=(0, 0, 0), **air), 'io')], 100)
    # 4: both hands in and torn open.
    a = K(root=(0, -4.0, -.4), hips=(16, 0, 0), chest=(24, 0, 0), look=(4, 0, 6), R=((-.05, -.2, .95), (-.9, .35, .3)), L=((.05, -.3, .95), (.9, .2, .3)), rh=CLAW, lh=CLAW, rf=(3.4, -3.6, 2.0), lf=(-3.0, 3.0))
    b = K(root=(0, -2.6, 3.6), hips=(0, 4, 0), chest=(-8, 0, 0), look=(4, 0, 6), R=((.55, .1, .85), (.6, .1, .8)), L=((-.55, .0, .85), (-.6, .0, .8)), rh=(20, 0, 0), lh=(20, 0, 0), rf=(3.4, -3.8, 3.2), lf=(-3.2, 7.4))
    c = b(root=(0, -2.0, 3.8), hips=(-8, 4, 0), chest=(-20, 0, 0), look=(8, 0, 8), R=((.95, .25, -.1), (.95, .3, -.1)), L=((-.95, .15, -.1), (-.95, .2, -.1)))
    clip('shrine_light_4', [(0, a, 'linear'), (60, a(root=(0, -4.6, -.6)), 'out'), (150, b, 'in'), (250, c, 'out'), (380, c, 'linear'), (640, K, 'io')], 150)
    # The heavy: one arm lifted without hurry, and the whole street under it.
    W = K(root=(.4, -1.6, -1.4), hips=(-2, 34, 2), chest=(-6, 36, 6), look=(6, 0, 8), R=((.7, .55, -.45), (.15, .95, -.2)), rh=(-30, 0, 0), L=((-.25, -.95, .2), (-.05, -.75, .65)), rf=(4.0, -4.0), lf=(-2.8, 3.2))
    clip('shrine_heavy_charge', [(0, K, 'linear'), (300, W, 'io')], live=breathe(.9, .15))
    b = K(root=(-.6, -4.0, 4.0), hips=(12, -34, 0), chest=(10, -34, -8), look=(6, 0, 4), R=((.05, .0, 1), (-.1, -.05, 1)), rh=(26, 0, 0), L=((-.65, -.5, -.55), (-.5, -.7, -.4)), rf=(3.2, -4.8, 3.6), lf=(-3.0, 7.6))
    c = b(root=(-1.0, -4.8, 4.4), hips=(14, -52, 0), chest=(14, -50, -12), R=((-.75, -.2, .55), (-.95, -.3, .1)))
    clip('shrine_heavy', [(0, W, 'linear'), (110, W(root=(.6, -2.2, -1.8), chest=(-10, 42, 8)), 'io'), (200, b, 'in'), (310, c, 'out'), (420, c, 'linear'), (700, K, 'io')], 200)
    # Out of a run: he leaves the ground and comes down claws first.
    a = K(root=(0, -2.6, 1.0), hips=(16, 14, 0), chest=(0, 20, 6), look=(4, 0, 4), R=((.55, .75, -.3), (.1, .9, -.4)), rh=(-30, 0, 0), L=((-.2, .1, .95), (0, .4, .9)), rf=(3.0, -4.0, 4.0), lf=(-2.6, 4.0))
    b = K(root=(0, 3.4, 4.0), hips=(44, -18, 0), chest=(14, -26, -6), look=(8, 0, 4), R=((.02, .0, 1), (-.05, -.12, 1)), rh=(20, 0, 0), L=((-.7, -.1, -.7), (-.6, .15, -.75)), rf=('air', (.2, -.35, -.9), (.15, .1, -1), 55), lf=('air', (-.15, -.55, .7), (-.05, -.55, -.8), 40))
    d = K(root=(-.4, -6.4, 3.4), hips=(30, -26, 0), chest=(26, -26, -6), look=(4, 0, 6), R=((-.35, -.7, .65), (-.45, -.8, .3)), L=((-.75, .1, -.65), (-.65, .4, -.6)), rf=(3.4, -4.4, 3.8), lf=(-3.2, 6.0))
    clip('shrine_sprint', [(0, a, 'linear'), (60, a(root=(0, .6, 2.0)), 'io'), (150, b, 'in'), (240, b(root=(0, 2.4, 4.6), chest=(22, -34, -8), R=((-.2, -.4, .9), (-.3, -.5, .8))), 'out'), (390, d, 'io'), (670, K, 'io')], 150)
    # Trodden on, without a glance until it lands.
    a = K(root=(-.8, 0, -.4), hips=(-12, 6, -3), chest=(2, 4, 0), look=(24, 0, 10), rf=('air', (.2, .5, .85), (.08, -.9, -.2), -10), lf=(-1.4, .2))
    b = K(root=(0, -2.6, 2.0), hips=(4, -8, 0), chest=(14, -8, 0), look=(34, 0, 10), rf=(1.8, 6.2), lf=(-2.6, -2.0, 1.6), R=((.4, -.9, .05), (.15, -.95, .3)), L=((-.4, -.9, -.1), (-.25, -.95, .1)))
    clip('shrine_stomp', [(0, a(root=(-.6, -.8, 0), rf=('air', (.2, .1, .95), (.08, -.9, -.3), 0)), 'linear'), (70, a, 'out'), (150, b, 'in3'), (300, b(chest=(16, -10, 0), root=(0, -3.0, 2.2)), 'out'), (470, K, 'io')], 150)


def king_moves():
    # Dismantle: two fingers by his face, and a cut the width of the road.
    W = K(root=(.4, -1.6, -.6), hips=(0, 26, 0), chest=(-4, 34, 4), look=(6, 0, 8), R=((.45, .1, .75), (-.55, .85, -.1)), rh=(-12, 0, 0), L=((-.25, -.95, .15), (.0, -.7, .7)), rf=(3.8, -3.4), lf=(-2.8, 3.2))
    clip('dismantle_windup', [(0, K, 'linear'), (330, W(root=(.5, -1.9, -.8), chest=(-6, 38, 5)), 'io'), (400, W, 'io')], live=breathe(.9, .1))
    a = W(R=((.85, .2, -.3), (.5, .75, -.4)), chest=(-4, 40, 6))
    b = K(root=(-.4, -3.0, 2.8), hips=(6, -26, 0), chest=(4, -34, -6), look=(4, 0, 4), R=((.05, .02, 1), (-.02, .02, 1)), rh=(24, 0, 0), L=((-.6, -.7, -.4), (-.45, -.85, -.2)), rf=(3.2, -4.0, 3.0), lf=(-3.0, 6.0))
    c = b(root=(-.6, -3.4, 3.0), hips=(6, -44, 0), chest=(4, -52, -10), R=((-.85, .05, .45), (-.98, .1, .0)))
    clip('dismantle_swing', [(0, a, 'linear'), (100, b, 'in'), (190, c, 'out'), (340, c(R=((-.88, .02, .4), (-.98, .05, 0))), 'linear'), (640, K, 'io')], 100)
    legs = dict(rf=('air', (.2, -.6, .65), (.1, -.8, -.6), 35), lf=('air', (-.12, -.9, -.35), (-.06, -.6, -.8), 45))
    tuck = dict(rf=('air', (.2, .5, .85), (.08, -.75, -.4), 25), lf=('air', (-.2, .5, .85), (-.08, -.75, -.4), 25))
    A = K(root=(0, 5.0, 0), hips=(4, 28, 0), chest=(-8, 32, 6), look=(16, 0, 6), R=((.65, .7, -.3), (.1, .95, -.25)), rh=(-20, 0, 0), L=((-.55, -.35, .75), (-.4, -.1, .9)), **legs)
    clip('dismantle_air', [(0, K(root=(0, -5.0, 0), hips=(20, 10, 0), chest=(20, 0, 0)), 'linear'), (200, A(root=(0, 4.0, 0), hips=(-4, 10, 0), chest=(-10, 0, 0), R=((.6, -.7, -.2), (.4, -.8, .1)), L=((-.6, -.7, -.2), (-.4, -.8, .1)), pivot=15), 'out'),
                           (400, A(root=(0, 6.0, 0), hips=(8, 10, 0), chest=(16, 0, 0), look=(20, 0, 0), pivot=15, R=((.5, -.6, .5), (-.3, -.2, .9)), L=((-.5, -.6, .5), (.3, -.2, .9)), **tuck), 'io'),
                           (780, A(root=(0, 7.0, 0), rr=(360, 0, 0), hips=(8, 16, 0), chest=(12, 6, 0), pivot=15, R=((.6, -.1, .4), (.1, .6, .75)), L=((-.5, -.6, .5), (.3, -.2, .9)), **tuck), 'io'), (1000, A(rr=(360, 0, 0), pivot=15), 'out')], live=breathe(1.0, .1))
    b = K(root=(0, 2.6, 2.0), hips=(26, -22, 0), chest=(24, -28, -6), look=(24, 0, 4), R=((-.02, -.1, 1), (-.08, -.35, .95)), rh=(24, 0, 0), L=((-.75, -.1, -.6), (-.7, .1, -.6)), rf=('air', (.18, -.55, -.75), (.12, -.1, -1), 50), lf=('air', (-.15, -.45, .8), (-.06, -.8, -.5), 35))
    c = b(hips=(34, -34, 0), chest=(34, -36, -8), R=((-.35, -.85, .4), (-.45, -.88, .0)))
    clip('dismantle_air_swing', [(0, A, 'linear'), (100, b, 'in'), (200, c, 'out'), (330, c, 'linear'), (570, K(root=(0, 0, 0), **legs), 'io')], 100)
    # The World Cutting Slash: three lines, three shapes, then the sky.
    # (The chants keep their hands; they are stood and given breath below.) The swing itself:
    a = K(root=(1.0, -4.0, -2.4), hips=(4, 44, 0), chest=(0, 46, 6), look=(4, 0, 6), R=((.75, .1, -.75), (.75, .3, -.6)), L=((.1, .05, 1), (.5, .1, .85)), rf=(4.6, -5.4), lf=(-3.0, 4.8))
    b = K(root=(-.6, -5.0, 4.6), hips=(10, -34, 0), chest=(6, -34, -8), look=(2, 0, 4), R=((.08, .04, 1), (0, .04, 1)), rh=(20, 0, 0), L=((-.8, -.1, -.6), (-.75, .1, -.65)), rf=(3.4, -6.4, 4.0), lf=(-3.2, 9.0))
    c = b(root=(-1.2, -5.8, 5.0), hips=(12, -58, 0), chest=(8, -58, -14), look=(4, 0, 8), R=((-.95, .2, .1), (-.9, .3, -.35)), L=((-.55, -.5, -.7), (-.3, -.3, -.9)))
    clip('wcs_swing', [(0, a, 'linear'), (100, b, 'in3'), (210, c, 'out'), (520, c(root=(-1.2, -6.0, 5.0)), 'linear'), (860, K, 'io')], 100)
    # Cleave: a hand laid on them. The pause is the cruel part.
    r0 = K(root=(.6, -2.4, -1.4), hips=(4, 32, 0), chest=(2, 34, 0), look=(4, 0, 6), R=((.6, -.4, -.7), (.2, .1, .95)), rh=(-40, 0, 0), rf=(3.8, -4.0), lf=(-2.8, 3.0))
    H = K(root=(-.4, -2.8, 4.0), hips=(8, -24, 0), chest=(4, -26, 0), look=(2, 0, 8), R=((.0, .08, 1), (-.02, .16, 1)), rh=(-46, 0, 0), L=((-.4, -.9, -.2), (-.2, -.95, .1)), rf=(3.2, -3.4, 2.8), lf=(-3.0, 6.8))
    clip('cleave_reach', [(0, K, 'linear'), (140, r0, 'io'), (270, H(root=(-.5, -3.0, 4.6)), 'in'), (300, H, 'out')], live=breathe(.5, .1))
    G = H(root=(-.2, -1.8, 3.6), hips=(2, -20, 0), chest=(-4, -26, 2), look=(4, 0, 14), R=((.02, .16, 1), (0, .3, .95)), rh=(-30, 0, 0))
    clip('cleave_hold', [(0, H, 'linear'), (200, G, 'io')], live=breathe(.8, .35))
    b = K(root=(0, -1.6, 2.4), hips=(-4, 16, 0), chest=(-12, 22, 6), look=(2, 0, 10), R=((.75, .5, .45), (.7, .7, .1)), rh=(30, 0, 0), L=((-.45, -.88, -.1), (-.2, -.95, .2)), rf=(3.4, -3.2, 1.2), lf=(-2.8, 5.2))
    clip('cleave_release', [(0, G, 'linear'), (55, G(rh=(-60, 0, 0), chest=(2, -32, 0)), 'io'), (100, b, 'in'), (190, b(hips=(-6, 24, 0), chest=(-14, 32, 8), R=((.92, .4, .1), (.85, .5, -.2))), 'out'), (500, K, 'io')], 100)
    clip('cleave_whiff', [(0, H, 'linear'), (120, H(root=(-.4, -2.6, 3.4), chest=(6, -20, 0), R=((.3, .2, .95), (-.1, .8, .6)), look=(4, 0, 0)), 'io'), (220, H(root=(-.2, -2.4, 3.0), hips=(4, 4, 0), chest=(2, 10, 4), R=((.75, -.3, .55), (.7, -.4, .5)), rh=(20, 0, 0), look=(2, 0, 12)), 'in'), (490, K, 'io')], 220)
    # Rush: he runs like something that has never been stopped.
    sprint('rush_run', K, dict(hips=(34, 0, 0), chest=(10, 0, 0), look=(-2, 0, 0), R=((.4, -.15, -.95), (.25, -.05, -1)), L=((-.4, -.2, -.95), (-.25, -.05, -1))), 4)
    chase = dict(hips=(26, 10, 0), chest=(6, 16, 4), look=(-8, 0, 4), R=((.75, .1, -.7), (.3, .2, -.9)), L=((-.1, .05, 1), (0, .2, 1)))
    sprint('rush_chase', K, chase, 4)
    k = K(root=(0, 2.0, 3.4), hips=(-16, -18, 0), chest=(-4, -8, 0), look=(-14, 0, 4), rf=('air', (.05, .7, .75), (.02, -.65, -.35), 30), lf=('air', (-.1, -1, -.05), (-.05, -.95, -.25), 60), R=((.7, -.55, -.5), (.5, -.75, .2)), L=((-.4, .0, .9), (.1, .6, .8)))
    clip('rush_knee', [(0, K(root=(0, -4.6, 2.0), hips=(24, 10, 0), chest=(14, 12, 0), rf=(3.0, -5.0, 3.8), lf=(-2.4, 5.0)), 'linear'), (80, k, 'in'), (170, k(root=(0, 4.4, 3.8), hips=(-22, -24, 0)), 'out'), (290, k(root=(0, 3.6, 3.4)), 'io'), (460, K(root=(0, -2.4, 1)), 'io')], 80)
    L = K(root=(0, 5.0, 0), hips=(-12, 0, 0), chest=(-26, 0, 0), look=(14, 0, 4), R=((.35, .9, -.2), (-.3, .35, -.9)), L=((-.35, .9, -.2), (.3, .35, -.9)), rf=('air', (.18, -.8, -.4), (.1, -.25, -.95), 50), lf=('air', (-.15, -.2, .95), (-.06, -.85, -.5), 25))
    clip('rush_leap', [(0, K(root=(0, -5.0, 0), hips=(22, 0, 0), chest=(18, 0, 0)), 'linear'), (170, L(root=(0, 6.2, 0), chest=(-8, 0, 0), R=((.4, .85, .4), (.05, .95, .3)), L=((-.4, .85, .4), (-.05, .95, .3))), 'out'), (300, L, 'io')], live=breathe(1.0, .2))
    b = K(root=(0, 1.0, 2.0), hips=(34, 0, 0), chest=(38, 0, 0), look=(36, 0, 4), R=((.2, -.4, .95), (-.28, -.7, .65)), L=((-.2, -.4, .95), (.28, -.7, .65)), rf=('air', (.18, -.3, .9), (.08, -.75, -.6), 30), lf=('air', (-.18, -.7, .4), (-.06, -.4, -.9), 45))
    clip('rush_slam', [(0, L, 'linear'), (80, b, 'in'), (170, b(root=(0, -1.0, 2.2), hips=(42, 0, 0), chest=(44, 0, 0), R=((.2, -.85, .5), (-.28, -.95, .0)), L=((-.2, -.85, .5), (.28, -.95, .0))), 'out'), (290, K(root=(0, -6.4, 1.0), hips=(26, 0, 0), chest=(26, 0, 0), look=(8, 0, 4), rf=(3.6, -3.0, 2.4), lf=(-3.2, 3.6)), 'io'), (560, K, 'io')], 80)
    # Fuga, loosed: the string hand flung back, the bow arm not moving at all.
    a = K(root=(0, -2.4, -.8), hips=(0, 46, 0), chest=(-2, 34, 0), look=(0, 0, 4), L=((-.02, .06, 1), (-.02, .06, 1)), R=((.75, .1, -.4), (-.35, .1, .95)), rf=(4.0, -4.6), lf=(-2.8, 4.8))
    b = a(root=(0, -2.0, -1.8), chest=(-8, 40, 0), R=((.75, .2, -.75), (.85, .3, -.55)), L=((-.02, .16, 1), (-.02, .2, 1)))
    clip('open_release', [(0, a, 'linear'), (100, b, 'in'), (330, b(chest=(-6, 40, 0), root=(0, -2.2, -1.6)), 'out'), (660, K, 'io')], 100)
    # Taking him over: the body gone slack, then lifted by the chest like a coat, and someone else straightens up in it.
    N = Pose(root=(0, -2.6, -.4), hips=(12, 0, 2), chest=(26, 0, -3), head=(34, 6, -8), R=((.12, -1, .2), (.05, -1, .25)), L=((-.12, -1, .15), (-.05, -1, .2)), rf=(2.8, -1.4), lf=(-2.6, 1.2))
    clip('sukuna_faint', [(0, S(root=(0, -1, 0), look=(6, 0, 0)), 'linear'), (160, N(root=(.6, -4.2, .6), hips=(16, 0, 5), chest=(20, 0, 6), head=(10, 0, 16)), 'in'), (400, N, 'io')], live=breathe(1.1, 0, 1, root=(.5, 0, .2), chest=(0, 0, 2.5)))
    lift = N(root=(0, 1.4, .6), hips=(-14, 0, 0), chest=(-34, 0, 0), head=(-34, 0, 10), R=((.65, -.7, -.45), (.55, -.8, -.1)), L=((-.65, -.7, -.45), (-.55, -.8, -.1)), rf=(2.8, -.6, 4.4), lf=(-2.8, .8, 4.0))
    face = K(root=(0, -1.6, 0), hips=(4, 0, 0), chest=(14, -10, 0), head=(22, 0, 8), R=((.35, -.25, .8), (-.55, .95, .1)), rh=(-30, 0, 0))
    laugh = K(root=(0, -.6, -.6), hips=(-10, 6, 0), chest=(-20, 10, 0), head=(-24, 0, 12), R=((.35, .45, .8), (-.4, .95, -.25)), rh=(-30, 0, 0), L=((-.7, -.65, -.1), (-.5, -.4, .75)), lh=(-40, 0, 0))
    clip('sukuna_takeover', [(0, N, 'linear'), (330, lift, 'io'), (520, lift(root=(0, 2.0, .6), chest=(-38, 0, 0), head=(-38, 0, 14)), 'out'), (780, face, 'io'), (980, face(chest=(12, -12, 0)), 'linear'), (1230, laugh, 'over'), (1480, laugh(chest=(-24, 12, 0), head=(-28, 0, 14)), 'io'), (1780, K, 'io')])


def sprint(name, base, up, steps):
    """A sprint: the drive off the back foot, the knee through high, the body rising and falling twice a stride."""
    m = meta(name)
    a, z = m['loopStart'], m['loopEnd']
    ks, n = [(0, base, 'linear')], 8 * steps

    def leg(p, s):
        # Reach out, strike under the hips, drive behind, heel up, knee through.
        cyc = [((.1, -.35, .95), (.04, -.95, .1), 0), ((.1, -.8, .55), (.05, -.98, -.2), 5), ((.1, -1, 0), (.05, -.95, -.3), 0), ((.1, -.8, -.6), (.06, -.7, -.7), 25),
               ((.12, -.6, -.8), (.08, .05, -1), 55), ((.12, -.9, -.2), (.08, .1, -1), 50), ((.12, -.55, .8), (.05, -.3, -.95), 30), ((.1, .15, 1), (.04, -.75, -.6), 10)]
        t, sh, f = cyc[p % 8]
        return 'air', (t[0] * s, t[1], t[2]), (sh[0] * s, sh[1], sh[2]), f
    for i in range(n + 1):
        t = a + (z - a) * i / n
        ph = i % 8
        w = 2 * pi * ph / 8
        bob = [-3.4, -4.4, -3.6, -1.8, -3.4, -4.4, -3.6, -1.8][ph]
        ks.append((t, Pose(root=(0, bob, 1.0), rf=leg(ph, 1), lf=leg(ph + 4, -1), rh=(-20, 0, 0), lh=(-20, 0, 0), **{**up, 'hips': (up['hips'][0], up['hips'][1] - 12 * cos(w), 3 * sin(w)), 'chest': (up['chest'][0] + 2 * cos(2 * w), up['chest'][1] + 16 * cos(w), 0)}), 'linear' if i else 'out'))
    clip(name, ks, lead=0)


def restage():
    """The signs, the bow and the chants: their hands are right already. Give them a stance, weight and breath."""
    from clip_sheet import load, sample
    from body_kit import leg_solve
    import numpy as np
    wide, bow = [(4.0, -1.4, 0, 0), (-4.0, 1.4, 0, 0)], [(4.2, -5.0, .6, 0), (-3.0, 5.4, 0, 0)]
    todo = {'shrine_sign': (wide, -1.5, 1), 'open_flames': (wide, -1.1, 1), 'open_clap': (wide, -1.7, 1), 'open_draw': (bow, -1.9, 1), 'open_aim': (bow, -2.2, .6),
            'wcs_chant_1': (wide, -1.0, 1.3), 'wcs_chant_2': ([(3.0, -3.0, .6, 0), (-3.0, 3.0, 0, 0)], -1.2, 1.3), 'wcs_chant_3': (bow, -2.1, 1.3)}
    for name, (feet, drop, amp) in todo.items():
        if ONLY and name not in ONLY:
            continue
        d, tracks = load('yuji/' + name)
        if d.get('restaged'):
            continue
        a, z = d['loopStart'], d['loopEnd']
        out, prior = [], [np.array([-15, 3, 30, -15.0]), np.array([-15, -3, 30, -15.0])]
        for t in sorted({0, a, z} | set(range(0, a, 25)) | set(range(a, z, 50))):
            p = {b: {c: list(v) for c, v in ch.items()} for b, ch in sample(tracks, t if t <= a else a).items()}
            for b in ('root', 'hips', 'chest', 'head'):
                p.setdefault(b, {}).setdefault('rot' if b != 'root' else 'pos', [0, 0, 0])
            k = min(1, t / a)
            k, q = k * k * (3 - 2 * k), 2 * pi * (t - a) / (z - a)
            p['root']['pos'] = [.3 * amp * sin(q) * k, drop * k - .5 * amp * (1 - cos(q)) / 2 * k, 0]
            p['chest']['rot'][0] += 2.2 * amp * sin(q - .5) * k
            p['chest']['rot'][1] += 1.2 * amp * sin(q - .9) * k
            p['head']['rot'][0] += -1.8 * amp * sin(q - .9) * k
            p['head']['rot'][2] += 1.6 * amp * sin(q - .4) * k
            for i, s in enumerate(('right', 'left')):
                prior[i] = r = leg_solve(p, s, np.array(feet[i], float), prior[i])
                p[s + 'Thigh'], p[s + 'Shin'], p[s + 'Foot'] = {'rot': [r[0], 0, r[1]]}, {'rot': [r[2], 0, 0]}, {'rot': [r[3], 0, 0]}
            out.append((t, p))
        write('yuji', name, meta(name) | {'restaged': True}, out)
        print(name, 'restaged')


def main():
    for f in (m1s, divergent, strikes, crushing, manji, instincts, king_m1s, king_moves):
        f()
    names = [n for n in JOBS if not ONLY or n in ONLY]
    with Pool() as pool:  # (forked after the jobs are written down)
        print(len(list(pool.imap_unordered(bake_one, names))), 'clips')
    restage()


if __name__ == '__main__':
    main()
