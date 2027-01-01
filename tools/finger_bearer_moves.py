#!/usr/bin/env python3
"""How the Finger Bearer stands, walks and carries on: tall, loose and pleased with itself, and then suddenly not.

    python3 -B tools/finger_bearer_moves.py      # writes animations/finger_bearer_voxel/*.json

A move is a few whole poses with a time each. What is between them is worked out here, twenty times a second: every joint hears of
it a little after the one above, its feet stay where they are put, its hips are where its legs can reach, and the cloth hangs.
Angles are the clips' own: an arm or leg goes forward with a negative x, and a left arm outward with a positive z.
"""
import math
import os
import sys

import numpy as np
from scipy.interpolate import PchipInterpolator
from scipy.optimize import least_squares

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import voxel_rika as R  # noqa: E402
import voxel_finger_bearer as fb  # noqa: E402
from gen_curse_models import write_clips  # noqa: E402

BONES, _ = fb.sculpt()
STEP = 50
SIDES = ('left', 'right')
# How long after its hips each part hears of a move (ms).
LATE = {'body': 0, 'torso': 25, 'head': 60, 'jaw': 30, 'arm': 40, 'forearm': 75, 'hand': 110, 'curl': 130, 'spread': 110, 'twist': 90, 'foot': 0}
REST = {'body': (0, 0, 0), 'at': (0, 0, 0), 'torso': (0, 0, 0), 'head': (0, 0, 0), 'jaw': (0,), 'eyes': (0, 0)}
for _s in SIDES:
    REST |= {'arm_' + _s: (0, 0, 0), 'forearm_' + _s: (0, 0, 0), 'hand_' + _s: (0, 0, 0), 'curl_' + _s: (14,), 'spread_' + _s: (0,), 'twist_' + _s: (0,), 'foot_' + _s: (0, 0, 0, 0, 0)}
WIDTH = {k: len(v) for k, v in REST.items()}


def M(b, r=(0, 0, 0)):
    q = BONES[b][1]
    return R.turn((q[0] - r[0], q[1] - r[1], q[2] + r[2]))


def at(b):
    return np.array(BONES[b][0])


def pose(**k):
    """Both arms with arm=, forearm=, hand=, curl=, spread=, twist= (palms to the front with a
    negative one); or one of them with its side. foot_x = (out, up, back, pitch, turned out)."""
    out = {n: list(v) for n, v in REST.items()}
    for n in ('arm', 'forearm', 'hand', 'curl', 'spread', 'twist', 'foot'):
        if n in k:
            v = np.atleast_1d(k.pop(n)).astype(float)
            out[n + '_left'] = list(v)
            out[n + '_right'] = list(v * (1, -1, -1)) if len(v) == 3 else list(v)
    for n, v in k.items():
        v = list(np.atleast_1d(v).astype(float))
        out[n] = v + [0] * (WIDTH[n] - len(v))
    return out


HOME = {}
for _s in SIDES:
    _a = at('foot_' + _s) - at('shin_' + _s)
    HOME[_s] = at('leg_' + _s) + M('leg_' + _s) @ (at('shin_' + _s) - at('leg_' + _s) + M('shin_' + _s) @ _a)
DROP = -min(HOME[_s][1] - 1.2 for _s in SIDES)      # (the sole is 1.2 under the ankle)


def legs(p, seed):
    """Where its hips can be, and what its legs do about it: {bone: channels}."""
    T, c = M('body', p['body']), at('body')
    shift = np.array(p['at'], float)
    out = {}
    goal = {}
    for s, m in (('left', 1), ('right', -1)):
        x, y, z, pitch, turn = p['foot_' + s]
        # (Up on its toes the ankle is higher, and further on.)
        a = math.radians(max(pitch, 0))
        goal[s] = np.array([HOME[s][0] + m * x, 1.2 + y + 2.6 * math.sin(a), HOME[s][2] + z - 2.6 * (1 - math.cos(a))])
    hips = {s: c + T @ (at('leg_' + s) - c) + shift * (-1, 1, 1) * (-1, 1, 1) for s in SIDES}
    most = 16.3
    low = 0.0
    for s in SIDES:
        d = goal[s] - hips[s]
        flat = d[0] ** 2 + d[2] ** 2
        reach = math.sqrt(max(most ** 2 - flat, 4))
        if -d[1] > reach:
            low = max(low, -d[1] - reach)
    shift[1] -= low
    out['body'] = {'rot': list(p['body']), 'pos': [-shift[0], shift[1], shift[2]]}
    for s, m in (('left', 1), ('right', -1)):
        L, S, F = 'leg_' + s, 'shin_' + s, 'foot_' + s
        want = T.T @ (goal[s] - c - shift) + c - at(L)
        k, a = at(S) - at(L), at(F) - at(S)
        turn = p['foot_' + s][4] * m

        def miss(v):
            return np.concatenate([M(L, (v[0], turn * .6, v[1])) @ (k + M(S, (v[2], 0, 0)) @ a) - want, [.02 * max(0, -v[2]), .0]])
        v = least_squares(miss, seed.get(s, (-15, 0, 25)), bounds=((-125, -60, 1), (90, 60, 150)), max_nfev=40).x
        seed[s] = v
        out[L], out[S] = {'rot': [v[0], turn * .6, v[1]]}, {'rot': [v[2], 0, 0]}
        above = T @ M(L, (v[0], turn * .6, v[1])) @ M(S, (v[2], 0, 0))
        # (Heel up is toes down.)
        x, y, z = R.angles(above.T @ R.turn((-p['foot_' + s][3], -turn, 0)))
        out[F] = {'rot': [-x, -y, z]}
    return out


def clip(name, ms, keys, loop=False, breath=1.0, drum=0.0, shake=(), blend=120, travel=0.0):
    """keys: [(time, pose)]. shake: [(from, to, how much)]. travel: how fast the ground goes by under it (units a second,
    for the cloth). drum: how much its fingers fidget, degrees."""
    keys = sorted(keys, key=lambda k: k[0])
    if loop:
        keys = [(t - ms, p) for t, p in keys] + keys + [(t + ms, p) for t, p in keys]
    times = [t for t, _ in keys]
    line = {n: PchipInterpolator(times, np.array([p[n] for _, p in keys], float), extrapolate=False) for n in REST}

    def value(n, t):
        t = t - LATE.get(n.split('_')[0], 0)
        return line[n](t if loop else min(max(t, times[0]), times[-1]))
    seed, out, swing, speed, was = {}, [], [0.0, 0.0], [0.0, 0.0], None
    around = list(range(0, ms + 1, STEP))
    wrist = {s: np.zeros((2, 2)) for s in SIDES}        # (how far its hand is behind its arm, and how fast that is changing)
    arm_was = {}
    for lap in range(2 if loop else 1):     # (The cloth has to have been swinging already.)
        out = []
        for t in around:
            p = {n: np.array(value(n, t), float) for n in REST}
            b = math.sin(2 * math.pi * t / (ms / max(1, round(ms / 2600)) if loop else 2600)) * breath
            p['torso'] = p['torso'] + (1.1 * b, 0, 0)
            p['head'] = p['head'] + (-1.3 * b, 0, 0)
            for s, m in (('left', 1), ('right', -1)):
                p['arm_' + s] = p['arm_' + s] + (.6 * b, 0, m * 1.3 * b)
            for a, z, k in shake:
                if a <= t <= z:
                    e = k * min(1, (t - a) / 120, (z - t) / 120)
                    p['torso'] = p['torso'] + np.array([math.sin(t * .11), math.sin(t * .083 + 1), math.sin(t * .097 + 2)]) * e
                    p['head'] = p['head'] + np.array([math.sin(t * .13 + 3), math.sin(t * .101), math.sin(t * .117 + 1)]) * 1.6 * e
                    for i, s in enumerate(SIDES):
                        p['arm_' + s] = p['arm_' + s] + np.array([math.sin(t * .12 + i), 0, math.sin(t * .09 + 2 * i)]) * 1.5 * e
            got = legs(p, seed)
            got |= {'torso': {'rot': p['torso']}, 'head': {'rot': p['head'] * .6}, 'neck': {'rot': p['head'] * .4}, 'jaw': {'rot': [p['jaw'][0], 0, 0]}}
            # Its eyes don't agree about much.
            for i in range(4):
                n, w = 'eye' if i == 0 else 'eye_%d' % (i + 1), (1, 1, .5, .5)[i]
                flick = round(math.sin(2 * math.pi * (round(t / ms * 6) / 6 if loop else t / 900) * (i % 2 + 1) + i * 1.7) * 1.4) * 5 * breath
                got[n] = {'rot': [-p['eyes'][1] * w, -p['eyes'][0] * w + flick, 0]}
            for s, m in (('left', 1), ('right', -1)):
                arm, fore, hand = [np.array(p[n + s], float) for n in ('arm_', 'forearm_', 'hand_')]
                # A hand is loose on the end of its arm: left behind when the arm goes, and thrown on past it when the arm stops.
                now = np.array([arm[0] + fore[0], arm[2] + fore[2]])
                v = (now - arm_was.get(s, now)) / (STEP / 1000)
                arm_was[s] = now
                for _ in range(5):
                    h = STEP / 5000
                    wrist[s][1] += ((np.clip(-v * .075, -38, 38) - wrist[s][0]) * 190 - wrist[s][1] * 15) * h
                    wrist[s][0] += wrist[s][1] * h
                late = np.clip(wrist[s][0], -42, 42)
                got['arm_' + s], got['forearm_' + s] = {'rot': arm}, {'rot': fore}
                got['wrist_' + s] = {'rot': hand + (late[0], 0, late[1] * .7)}
                got['hand_' + s] = {'rot': [0, -m * p['twist_' + s][0], 0]}
                for i in range(1, 6):
                    # They close from the little one in, and open the same way; the ends of them last.
                    wait = {5: 190, 4: 0, 3: 50, 2: 100, 1: 150}[i]
                    near, far = value('curl_' + s, t - wait)[0], value('curl_' + s, t - wait - 60)[0]
                    sp = value('spread_' + s, t - wait * .5)[0]
                    beat = 2 * math.pi * (t / ms * round(ms / 1300) if loop else t / 1300) - i * .75 + (0 if s == 'left' else 2.1)
                    fid = drum * max(0, math.sin(beat)) ** 3
                    k = np.clip(near * (1 + .10 * (i - 2.5) if i < 5 else .6) + fid - late[0] * .35, -12, 88)
                    e = np.clip(far * (1.15 if i < 5 else 1) + fid * .6 - late[0] * .5, -6, 95)
                    got['finger_%s_%d' % (s, i)] = {'rot': [-k, 0, m * sp * ((2.5 - i) * .55 if i < 5 else 1.0)]}
                    got['claw_%s_%d' % (s, i)] = {'rot': [-e, 0, 0]}
            # The cloth: down is down, whatever its hips do; it trails; and a knee lifts it.
            here = np.array(got['body']['pos'])[2]
            v = (0 if was is None else (here - was) / (STEP / 1000)) - travel
            was = here
            for i in range(2):
                aim = -v * .42 - p['body'][0]
                knees = [got['leg_' + s]['rot'][0] - 3 for s in SIDES]
                speed[i] += ((aim - swing[i]) * 60 - speed[i] * 8) * STEP / 1000
                swing[i] += speed[i] * STEP / 1000
                edge = min(knees) * .85 if i == 0 else max(knees) * .8
                if i == 0 and swing[i] > edge or i == 1 and swing[i] < edge:
                    swing[i], speed[i] = edge, 0
            got['cloth'], got['cloth_back'] = {'rot': [swing[0], 0, 0]}, {'rot': [swing[1], 0, 0]}
            hang = lambda a, k: {'rot': [float(np.clip(-a * .55 - k * .04, -50, 50)), 0, 0]}  # noqa: E731
            got['cloth_tip'], got['cloth_back_tip'] = hang(swing[0], speed[0]), hang(swing[1], speed[1])
            out.append((t, {n: {c: [float(x) for x in v] for c, v in ch.items()} for n, ch in got.items()}))
    if loop:
        out[-1] = (ms, out[0][1])
    return dict(duration=ms, priority='SPECIAL', loop=loop, hold=not loop, blendIn=blend, blendOut=150, keys=out)


# ---------------------------------------------------------------- the poses

LOOSE = dict(arm=(4, 0, 5), forearm=(-14, 0, 0), hand=(6, 0, 0), curl=16, foot=(.7, 0, 0, 0, 12))


def idle():
    """Its weight on one leg and then the other; its head over to one side to have a look at you, and its fingers never still."""
    a = pose(**LOOSE | dict(at=(.9, -.15, 0), body=(0, 4, -3), torso=(6, 5, 5), head=(-2, -10, -15), eyes=(6, 0), jaw=2, curl_left=10, curl_right=34, foot_right=(1.3, 0, -1.4, 6, 20)))
    b = pose(**LOOSE | dict(at=(.5, -.1, 0), body=(0, 2, -2), torso=(8, 2, 3), head=(4, -4, -20), eyes=(-5, 3), jaw=7, curl_left=34, curl_right=12, foot_right=(1.3, 0, -1.4, 0, 20)))
    c = pose(**LOOSE | dict(at=(-.9, -.15, 0), body=(0, -5, 3), torso=(5, -6, -5), head=(-3, 12, 14), eyes=(-6, 0), jaw=3, curl_left=14, curl_right=30, arm_left=(-6, 0, 8), forearm_left=(-34, 0, 0), foot_right=(1.3, 0, -1.4, 0, 20)))
    d = pose(**LOOSE | dict(at=(-.6, -.2, 0), body=(0, -4, 2), torso=(9, -3, -3), head=(6, 6, 19), eyes=(5, -4), jaw=9, curl_left=44, curl_right=14, arm_left=(-10, 0, 9), forearm_left=(-46, 0, 0), foot_right=(1.3, 0, -1.4, 0, 20)))
    return clip('idle', 5200, [(0, a), (1300, b), (2600, c), (3900, d)], loop=True, blend=300, drum=26)


def taunt():
    """Arms thrown wide, chest out, head right over on one side: go on, then. It laughs with its shoulders, and lets them drop."""
    wide = dict(body=(-4, 0, 2), at=(.3, -.5, .3), torso=(-12, 4, 4), head=(8, -6, -26), jaw=7, eyes=(0, -4), foot=(1.6, 0, 0, 0, 20))
    out = [(0, pose(**LOOSE)), (260, pose(**LOOSE | dict(at=(0, -1.6, 0), torso=(14, 0, 0), head=(10, 0, 0), arm=(-16, 0, 2), forearm=(-46, 0, 0), curl=56, foot=(1.6, 0, 0, 0, 20))))]
    for i in range(7):
        k = (i % 2) * (1 - i / 9)
        out.append((720 + 150 * i, pose(**wide | dict(torso=(-12 + 5 * k, 4, 4), head=(8 - 7 * k, -6, -26 + 2 * k), jaw=7 + 12 * k, arm=(4, 0, 84 - 5 * k), forearm=(-6, 0, 8 + 6 * k), hand=(-6, 0, 14 * k), curl=12 + 14 * k, spread=15, twist=-80))))
    out += [(2100, pose(**wide | dict(head=(4, 10, 22), torso=(-10, -5, -4), jaw=3, arm=(4, 0, 82), forearm=(-8, 0, 6), curl=8, spread=16, twist=-84))), (2900, pose(**LOOSE | dict(at=(.2, -.3, 0), torso=(8, 0, 0), head=(4, 4, 12), foot=(1.2, 0, 0, 0, 16))))]
    return clip('taunt', 2900, out, breath=.3, drum=10, blend=180)


def blast():
    """One hand, in no hurry, palm out; its fingers spread as what it has gathers there; and it lets go. It lets go at 900."""
    R_ = dict(arm_left=(6, 0, 7), forearm_left=(-20, 0, 0), curl_left=26, foot_left=(1.0, 0, 1.2, 0, 24), foot_right=(.9, 0, -2.4, 0, 8))
    draw = pose(**LOOSE | R_ | dict(at=(-.4, -.7, .5), body=(-2, 10, 0), torso=(-3, 14, 2), head=(4, -22, 6), arm_right=(-38, 0, -10), forearm_right=(-78, 0, 0), hand_right=(10, 0, 0), curl_right=58, twist_right=40))
    out = pose(**LOOSE | R_ | dict(at=(-.2, -.9, -.5), body=(2, -8, 0), torso=(3, -14, -2), head=(3, 20, 15), arm_right=(-84, 0, 6), forearm_right=(-8, 0, 0), hand_right=(-66, 0, 0), curl_right=20, spread_right=6, twist_right=86, jaw=4))
    full = pose(**LOOSE | R_ | dict(at=(-.2, -1.1, -.6), body=(3, -9, 0), torso=(4, -17, -2), head=(1, 23, 24), arm_right=(-86, 0, 6), forearm_right=(-6, 0, 0), hand_right=(-74, 0, 0), curl_right=-2, spread_right=17, twist_right=86, jaw=11))
    kick = pose(**LOOSE | R_ | dict(at=(0, -1.5, 1.2), body=(-5, 0, 0), torso=(-9, 4, 2), head=(6, 4, 10), arm_right=(-97, 0, -2), forearm_right=(-30, 0, 0), hand_right=(-78, 0, 0), curl_right=6, spread_right=20, twist_right=86, jaw=26))
    lean = pose(**LOOSE | R_ | dict(at=(-.1, -1.3, .1), body=(1, -5, 0), torso=(1, -10, 0), head=(3, 14, 14), arm_right=(-88, 0, 4), forearm_right=(-14, 0, 0), hand_right=(-72, 0, 0), curl_right=4, spread_right=17, twist_right=86, jaw=18))
    drop = pose(**LOOSE | R_ | dict(at=(0, -.5, .2), torso=(4, 2, 0), head=(4, 0, -14), arm_right=(-30, 0, -8), forearm_right=(-34, 0, 0), hand_right=(24, 0, 0), curl_right=30, twist_right=20, jaw=3))
    return clip('blast', 2000, [(0, pose(**LOOSE | R_)), (260, draw), (520, out), (800, full), (880, full), (960, kick), (1120, lean), (1350, lean), (1700, drop), (2000, pose(**LOOSE | R_))], shake=[(520, 900, .9), (950, 1350, 1.4)], breath=.3, blend=100)


def gait(ms, stride, lift, lean, arms, bounce, run=False, back=False):
    """Two steps. A foot is down for half of it (less if it runs), going back with the ground, and then comes through."""
    keys, n, down = [], 16, .36 if run else .6
    for i in range(n):
        ph = i / n
        s, c = math.sin(2 * math.pi * ph), math.cos(2 * math.pi * ph)
        k = {}
        for side, o in (('left', 0.0), ('right', .5)):
            q = (ph + o) % 1
            if q < down:
                w = q / down
                z, y, pitch = stride * (w - .5), 0, (-14 * (1 - w / .18) if w < .18 and not run else 42 * max(0, (w - .62) / .38) ** 1.4)
            else:
                w = (q - down) / (1 - down)
                e = w * w * (3 - 2 * w)
                z, y, pitch = stride * (.5 - e), lift * math.sin(math.pi * w) ** 1.1 * (1 - .25 * w), 42 * (1 - w) ** 1.2 * (1.3 if run else 1) - 14 * w * (not run)
            k['foot_' + side] = (-.5, y, z, pitch, 5)
        # s > 0 in the first half: its left foot is down.
        hop = bounce * math.cos(4 * math.pi * (ph - (.18 if run else .30)))
        k.update(at=(.5 * s, -hop - bounce * .6, 0), body=(lean * .4, 7 * c, 3 * s), torso=(lean * .6 + 2 * abs(c), -13 * c, -4 * s), head=(-lean * .75, 6 * c, -5 * s if not run else 2 * s), jaw=26 if run else 5 + 3 * abs(s))
        for side, m in (('left', 1), ('right', -1)):
            w = m * c          # (+1: this side's leg is forward, so its arm is back.)
            k['arm_' + side] = (arms * w + (4 if run else 2), 0, m * (10 if run else 5))
            k['forearm_' + side] = ((-58 if run else -20) - (24 if run else 10) * -w, 0, 0)
            k['hand_' + side] = (8 - 8 * w, 0, 0)
        k.update(curl=30 if run else 18, spread=8 if run else 0)
        keys.append((ms * ((1 - ph) % 1 if back else ph), pose(**k)))
    return clip('run' if run else 'walk', ms, keys, loop=True, breath=.4, blend=180, drum=0 if run else 10, travel=(1 if back else -1) * stride / down / (ms / 1000) * -.16)


SCREAM = dict(body=(-6, 0, 0), at=(0, -1.4, .6), torso=(-16, 0, 0), head=(-12, 0, 0), jaw=48, arm=(-20, 0, 66), forearm=(-52, 0, 46), hand=(-8, 0, 10), twist=-70, curl=8, spread=17, foot=(2.2, 0, 0, 0, 20))


def rear():
    """It folds up small, and then opens, all of it at once, and screams."""
    small = pose(body=(14, 0, 0), at=(0, -3.0, .6), torso=(34, 0, 0), head=(14, 0, 0), arm=(-46, 0, 2), forearm=(-96, 0, 0), hand=(-34, 0, 0), curl=72, jaw=0, foot=(2.2, 0, 0, 0, 20))
    far = pose(**SCREAM | dict(torso=(-20, 3, 2), head=(-16, -4, 3), jaw=54, at=(0, -1.0, 1.0)))
    return clip('rear', 3000, [(0, pose(**LOOSE)), (520, small), (760, small), (1040, pose(**SCREAM)), (1700, far), (3000, pose(**SCREAM | dict(torso=(-17, -3, -2), jaw=46)))], shake=[(1000, 3000, 1.3)], blend=200)


def doubt():
    """Something is wrong with this one. It comes down out of it, looks, leans in to look, and takes a step away."""
    look = pose(**LOOSE | dict(torso=(10, -6, 4), head=(6, 4, 22), jaw=14, eyes=(0, -6), at=(.4, -.6, 0), arm=(-8, 0, 12), forearm=(-40, 0, 0), curl=28))
    close = pose(**LOOSE | dict(body=(8, 0, 0), torso=(20, 8, -4), head=(-8, -6, -24), jaw=4, at=(-.4, -1.4, -1.2), arm=(0, 0, 16), forearm=(-52, 0, 0), curl=40, hand=(22, 0, 0)))
    away = pose(**LOOSE | dict(body=(-4, -8, 0), torso=(-4, -14, 0), head=(-2, 20, -6), jaw=1, at=(0, -1.0, 2.2), arm=(-34, 0, 14), forearm=(-62, 0, 0), curl=10, spread=12, hand=(34, 0, 0), foot_left=(.9, 0, 3.6, 0, 20), foot_right=(.9, 0, 0, 0, 10)))
    step = pose(**LOOSE | dict(body=(0, -4, 0), torso=(6, -4, 0), head=(-4, 8, -14), jaw=2, at=(-.5, -1.0, .6), arm=(-20, 0, 15), forearm=(-58, 0, 0), curl=20, foot_left=(.9, 2.0, 1.8, 14, 18)))
    return clip('doubt', 3600, [(0, pose(**SCREAM)), (700, look), (1500, look), (2150, close), (2650, close), (2850, step), (3100, away), (3600, away)], blend=300, drum=18)


def swipe():
    """A hand like a hook, from behind its hip and right through; and it was not there. It goes on round after it."""
    wind = pose(body=(4, 26, 0), at=(-.8, -2.6, 1.0), torso=(4, 36, -6), head=(0, -48, 0), jaw=30, arm_right=(28, 0, -66), forearm_right=(-50, 0, 0), curl_right=34, spread_right=14, hand_right=(-30, 0, 0), arm_left=(-52, 0, 10), forearm_left=(-60, 0, 0), foot_left=(1.4, 0, -4.4, 0, 8), foot_right=(1.6, 0, 3.6, 16, 24))
    hit = pose(body=(12, -18, 0), at=(.8, -3.4, -2.4), torso=(22, -34, 4), head=(-6, 30, 0), jaw=46, arm_right=(-78, 18, -16), forearm_right=(-16, 0, 0), curl_right=20, spread_right=10, arm_left=(26, 0, 30), forearm_left=(-40, 0, 0), foot_left=(1.4, 0, -4.4, 0, 8), foot_right=(1.6, 0, 3.6, 38, 24))
    past = pose(body=(16, -34, -4), at=(1.4, -3.8, -3.2), torso=(30, -52, 8), head=(-4, 46, -6), jaw=34, arm_right=(-52, 52, 0), forearm_right=(-34, 0, 0), curl_right=40, arm_left=(44, 0, 42), forearm_left=(-24, 0, 0), foot_left=(1.4, 0, -4.4, 0, 8), foot_right=(1.6, 0, 3.0, 50, 24))
    turn = pose(body=(8, -20, 0), at=(.8, -2.4, -2), torso=(16, -26, 2), head=(-4, 44, -10), jaw=12, arm_right=(-28, 24, -6), forearm_right=(-36, 0, 0), curl_right=30, arm_left=(10, 0, 18), forearm_left=(-36, 0, 0), foot_left=(1.4, 0, -4.4, 0, 8), foot_right=(1.6, 0, 3.0, 20, 24))
    return clip('swipe', 1600, [(0, wind), (90, wind), (210, hit), (360, past), (620, past), (1600, turn)], breath=.3, blend=80)


def seize():
    """One hand, from high up behind it, for the back of a neck. It stops short at 300: somebody has it by the wrist. It looks at that; it
    pulls; it pulls with all it has."""
    stand = dict(foot_left=(1.2, 0, -2.6, 0, 10), foot_right=(1.4, 0, 2.8, 14, 20), arm_right=(18, 0, -14), forearm_right=(-44, 0, 0), curl_right=36)
    high = pose(**stand | dict(body=(-2, 14, 0), at=(0, -.6, .8), torso=(-8, 20, -4), head=(8, -24, 0), jaw=20, arm_left=(-158, 0, 22), forearm_left=(-52, 0, 0), hand_left=(-24, 0, 0), curl_left=30, spread_left=15))
    stop = pose(**stand | dict(body=(8, -8, 0), at=(0, -1.6, -1.0), torso=(18, -14, 0), head=(-10, 14, 0), jaw=24, arm_left=(-86, 0, 4), forearm_left=(-14, 0, 0), hand_left=(-26, 0, 0), curl_left=18, spread_left=13))
    sees = pose(**stand | dict(body=(4, -6, 0), at=(0, -1.2, -.4), torso=(10, -12, 2), head=(14, 12, 16), jaw=5, arm_left=(-84, 0, 4), forearm_left=(-20, 0, 0), hand_left=(-14, 0, 0), curl_left=4, spread_left=17))
    pull = pose(**stand | dict(body=(-6, 6, 0), at=(0, -2.0, 1.6), torso=(-10, 10, 4), head=(20, -6, -6), jaw=10, arm_left=(-90, 0, 4), forearm_left=(-4, 0, 0), curl_left=50, arm_right=(-20, 0, -22), forearm_right=(-60, 0, 0), spread_right=12))
    slack = pose(**stand | dict(body=(0, 0, 0), at=(0, -1.4, .5), torso=(2, 0, 2), head=(16, 2, 10), jaw=6, arm_left=(-88, 0, 4), forearm_left=(-14, 0, 0), curl_left=20))
    hard = pose(**stand | dict(body=(-10, 12, 2), at=(0, -3.0, 2.4), torso=(-16, 16, 6), head=(26, -10, -12), jaw=22, arm_left=(-94, 0, 2), forearm_left=(-2, 0, 0), curl_left=62, arm_right=(-58, 0, 16), forearm_right=(-50, 0, 0), curl_right=50))
    return clip('seize', 2300, [(0, high), (170, high), (290, stop), (380, stop), (820, sees), (1000, sees), (1130, pull), (1300, slack), (1560, slack), (1720, hard), (2300, hard)], shake=[(1680, 2300, 1.2)], breath=.3, blend=40)


def pulled():
    """Off its feet and round by one arm; down on a knee and a hand, in front of him; and it looks up."""
    off = pose(body=(30, 0, 12), at=(0, -2, 0), torso=(26, 0, 8), head=(-18, 0, -14), jaw=30, arm_left=(-128, 0, 8), forearm_left=(-4, 0, 0), curl_left=10, arm_right=(40, 0, -50), forearm_right=(-20, 0, 0), spread_right=15, foot_left=(1, 4.5, 6.5, 50, 0), foot_right=(1.8, 6.5, 9, 60, 0))
    down = pose(body=(26, -4, 0), at=(0, -8.4, .2), torso=(34, 0, 0), head=(10, 0, 8), jaw=16, arm_left=(-44, 0, 14), forearm_left=(-26, 0, 0), arm_right=(-50, 0, -14), forearm_right=(-16, 0, 0), curl=12, spread=14, foot_left=(1.4, 0, -4.8, 0, 12), foot_right=(1.0, 0, 3.8, 46, 8))
    up = {k: list(v) for k, v in down.items()}
    up['torso'], up['head'], up['at'], up['jaw'] = [20, 0, 0], [-26, 0, -8], [0, -7.4, .2], [8]
    return clip('pulled', 900, [(0, off), (230, off), (400, down), (500, down), (680, up), (900, up)], breath=.3, blend=60)


def flung():
    """Bent round the blow, arms and legs left behind it; two walls; and then flat."""
    fold = pose(body=(24, 0, 0), at=(0, 1.0, 3), torso=(40, 0, 0), head=(26, 0, 0), jaw=54, arm=(-94, 0, 14), forearm=(-12, 0, 0), curl=6, spread=14, foot=(.6, 8.5, -9.0, 34, 0))
    more = pose(body=(16, 8, 10), at=(0, .6, 3), torso=(46, 6, 6), head=(32, 0, -8), jaw=44, arm=(-104, 0, 24), forearm=(-6, 0, 0), curl=10, spread=12, foot=(1.6, 7.4, -10.0, 40, 0))
    lie = pose(body=(-82, 0, 5), at=(0, -15.8, 0), torso=(-4, 0, 4), head=(-6, 8, 18), jaw=26, arm_left=(-18, 0, 84), arm_right=(-10, 0, -58), forearm_left=(-20, 0, 0), forearm_right=(-34, 0, 0), curl=26, foot_left=(2.6, .6, -14.2, -60, 20), foot_right=(1.0, 0, -11.0, -6, 10))
    jolt = {k: list(v) for k, v in lie.items()}
    jolt['at'], jolt['body'], jolt['head'] = [0, -14.0, 0], [-76, 0, 5], [20, 4, 10]
    return clip('flung', 4000, [(0, fold), (550, more), (1000, fold), (1120, lie), (1260, jolt), (1420, lie), (4000, lie)], breath=.5, blend=20, drum=8), lie


def rise(lie):
    """One elbow, one knee, a hand on it; up, and it rolls its neck. It isn't playing any more."""
    sit = pose(body=(-38, 0, 8), at=(0, -13.7, 1.0), torso=(30, 10, 6), head=(6, -6, 12), jaw=12, arm_left=(36, 0, 22), forearm_left=(-20, 0, 0), arm_right=(-30, 0, -16), forearm_right=(-40, 0, 0), curl=20, foot_left=(1.8, 0, -8.6, -4, 16), foot_right=(1.2, 0, -6.4, -4, 12))
    kneel = pose(body=(26, 6, 0), at=(0, -8.0, .4), torso=(32, 6, 6), head=(-16, -8, 10), jaw=16, arm_left=(-40, 0, 6), forearm_left=(-34, 0, 0), arm_right=(-24, 0, -10), forearm_right=(-30, 0, 0), curl=26, foot_left=(1.2, 0, -4.6, 0, 12), foot_right=(.9, 0, 3.6, 46, 8))
    up = pose(**LOOSE | dict(body=(4, 0, 0), torso=(22, 0, 8), head=(20, 0, 22), jaw=6, at=(.3, -.8, 0), foot=(1.4, 0, 0, 0, 14)))
    roll = pose(**LOOSE | dict(torso=(2, 0, -6), head=(-10, 0, -26), jaw=10, at=(-.3, -.5, 0), arm=(10, 0, 14), curl=60, foot=(1.4, 0, 0, 0, 14)))
    angry = pose(**SCREAM | dict(body=(6, 0, 0), torso=(12, 0, 0), head=(-20, 0, 0), jaw=52, arm=(20, 0, 34), forearm=(-46, 0, 0), curl=36, spread=10, at=(0, -2.2, -.4)))
    return clip('rise', 4000, [(0, lie), (700, sit), (1000, sit), (1600, kneel), (1850, kneel), (2450, up), (2950, roll), (3350, angry), (4000, angry)], shake=[(3250, 4000, 1.5)], blend=60)


def build():
    f, lie = flung()
    return {'idle': idle(), 'taunt': taunt(), 'blast': blast(), 'walk': gait(1850, 12.5, 2.4, 7, 19, .35), 'back': gait(1500, 5.5, 1.4, -3, 9, .2, back=True), 'rear': rear(), 'doubt': doubt(), 'swipe': swipe(), 'seize': seize(), 'pulled': pulled(), 'flung': f, 'rise': rise(lie)}


def snaps(c):
    """Where a joint jumps: (degrees by which one twentieth of a second differs from the last, joint, when)."""
    out = []
    for n in c['keys'][0][1]:
        a = np.array([k[1][n]['rot'] for k in c['keys']])
        d = np.linalg.norm(np.diff(a, 2, axis=0), axis=1)
        out.append((round(float(d.max())), n, int(d.argmax() + 1) * STEP))
    return sorted(out, reverse=True)[:4]


if __name__ == '__main__':
    clips = build()
    write_clips(fb.NAME, clips, 'tools/finger_bearer_moves.py')
    for n, c in clips.items():
        print(n, snaps(c))
