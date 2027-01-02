#!/usr/bin/env python3
"""How the Finger Bearer stands, walks and carries on: tall, loose and pleased with itself, and then suddenly not.

It never stoops to anybody. Its back is straight and its chin is up whatever it does, and it looks down its nose at you.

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
LATE = {'body': 0, 'torso': 25, 'head': 60, 'jaw': 30, 'arm': 40, 'forearm': 75, 'hand': 110, 'curl': 130, 'spread': 110, 'twist': 90, 'point': 110, 'foot': 0}
REST = {'body': (0, 0, 0), 'at': (0, 0, 0), 'torso': (0, 0, 0), 'head': (0, 0, 0), 'jaw': (0,), 'eyes': (0, 0)}
for _s in SIDES:
    REST |= {'arm_' + _s: (0, 0, 0), 'forearm_' + _s: (0, 0, 0), 'hand_' + _s: (0, 0, 0), 'curl_' + _s: (14,), 'spread_' + _s: (0,), 'twist_' + _s: (0,), 'point_' + _s: (0,), 'foot_' + _s: (0, 0, 0, 0, 0)}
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
    for n in ('arm', 'forearm', 'hand', 'curl', 'spread', 'twist', 'point', 'foot'):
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
        on, out_ = 2.6 * (1 - math.cos(a)), math.radians(turn)
        goal[s] = np.array([HOME[s][0] + m * (x + on * math.sin(out_)), 1.2 + y + 2.6 * math.sin(a), HOME[s][2] + z - on * math.cos(out_)])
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


# ---- A blow, from the floor up. It steps, and the foot is down before the fist is there; the back leg pushes, up on the ball of its
# foot, which turns with it; the hip goes, then the shoulder on that side, and the arm last, straight behind its knuckles.

def foot(out=0.0, ahead=0.0, turn=10.0, heel=0.0, up=0.0):
    """A foot by where the ball of it is: turning, or with its heel off the floor, it stays there."""
    a = math.radians(turn)
    return (out - 2.6 * math.sin(a), up, -(ahead + 2.6 * (1 - math.cos(a))), heel, turn)


def aim(p, side, to, bend=4.0, out=0.0):
    """Its fist to a place (to its left, up, ahead), or as near as that arm goes, its elbow bent so far and held so far out."""
    got = legs(p, {})['body']
    T = M('body', got['rot'])
    chest = T @ M('torso', p['torso'])
    c = at('body') + np.array([-got['pos'][0], got['pos'][1], got['pos'][2]])
    a, f, w = 'arm_' + side, 'forearm_' + side, 'wrist_' + side
    m = 1 if side == 'left' else -1
    s = c + T @ (at('torso') - at('body')) + chest @ (at(a) - at('torso'))
    low = M(f, (-bend, 0, 0)) @ (at(w) - at(f))
    want = np.array([to[0], to[1], -to[2]], float) - s

    def miss(v):
        d = chest @ M(a, v) @ (at(f) - at(a) + low)
        # (Which way, before how far.)
        return np.concatenate([(d / np.linalg.norm(d) - want / np.linalg.norm(want)) * 30, [.02 * (v[2] - m * out)]])
    v = least_squares(miss, (-75, 0, m * out), bounds=((-175, -100, -100), (60, 100, 100))).x
    return dict(p) | {a: [float(x) for x in v], f: [-bend, 0, 0]}


# Its hand round an arm: how much bigger that hand is then (a hand that size goes round nothing of yours), and where the middle of the arm is, by
# its wrist, as its hand hangs: outward, down, and out of its palm. client/bearer/Grip puts your arm there.
GRIP, IN_HAND = 1.5, (0.0, -1.35, -1.74)


def grasp(p, side, arm, tip, out=8.0):
    """Its hand round an arm: where the middle of that is (to its left, up, ahead); tip: how far that arm is from upright (its fist towards it)."""
    m = 1 if side == 'left' else -1
    got = legs(p, {})['body']
    chest = M('body', got['rot']) @ M('torso', p['torso'])
    c = at('body') + np.array([-got['pos'][0], got['pos'][1], got['pos'][2]])
    a, f, w, h = 'arm_' + side, 'forearm_' + side, 'wrist_' + side, 'hand_' + side
    s = c + M('body', got['rot']) @ (at('torso') - at('body')) + chest @ (at(a) - at('torso'))
    # Its thumb along the arm to the fist, its fingers across it, its palm against the outside of it.
    q = math.radians(tip)
    thumb, fingers = np.array([0, math.cos(q), math.sin(q)]), np.array([0, math.sin(q), -math.cos(q)])
    D = np.stack([thumb * m, -fingers, np.cross(thumb * m, -fingers)], 1)
    want = np.array([arm[0], arm[1], -arm[2]], float) - D @ (np.array(IN_HAND) * (m, 1, 1) * GRIP)

    def end(v):
        return s + chest @ M(a, v[:3]) @ (at(f) - at(a) + M(f, (-v[3], 0, 0)) @ (at(w) - at(f)))
    v = least_squares(lambda v: np.concatenate([end(v) - want, [.01 * (v[2] - m * out)]]), (-60, 0, m * out, 40), bounds=((-175, -100, -100, 2), (60, 100, 100, 135))).x
    off = float(np.linalg.norm(end(v) - want))
    assert off < .5, 'Its arm is not that long: %.1f' % off
    x, y, z = R.angles((chest @ M(a, v[:3]) @ M(f, (-v[3], 0, 0))).T @ D @ M(h).T)
    return dict(p) | {a: [float(q) for q in v[:3]], f: [-float(v[3]), 0, 0], h: [-x, -y, z], 'twist_' + side: [0]}


def own(p, side, to, out=0.0):
    """Its wrist to a place on itself (as it stands at rest: to its left, up, ahead), however its chest is turned."""
    m = 1 if side == 'left' else -1
    a, f, w = 'arm_' + side, 'forearm_' + side, 'wrist_' + side
    want = np.array([to[0], to[1], -to[2]], float) - at(a)

    def miss(v):
        return np.concatenate([M(a, v[:3]) @ (at(f) - at(a) + M(f, (-v[3], 0, 0)) @ (at(w) - at(f))) - want, [.012 * (v[2] - m * out)]])
    v = least_squares(miss, (-60, -m * 40, m * out, 70), bounds=((-175, -110, -100, 2), (60, 110, 100, 140))).x
    off = float(np.linalg.norm(miss(v)[:3]))
    assert off < .8, 'Its arm is not that long: %.1f' % off
    return dict(p) | {a: [float(q) for q in v[:3]], f: [-float(v[3]), 0, 0]}


def clip(name, ms, keys, loop=False, breath=1.0, drum=0.0, shake=(), blend=120, travel=0.0, late=1.0, step=STEP, planted=False, grips=None):
    """keys: [(time, pose)]. shake: [(from, to, how much)]. travel: how fast the ground goes by under it (units a second,
    for the cloth). drum: how much its fingers fidget, degrees. late: how much later than its hips the rest of it is, of what is usual (a blow
    says itself what goes when). planted: where its feet are goes with it, and the game puts them there, on whatever the ground is. grips: (from, until) it has somebody by the arm with its left hand."""
    keys = sorted(keys, key=lambda k: k[0])
    if loop:
        keys = [(t - ms, p) for t, p in keys] + keys + [(t + ms, p) for t, p in keys]
    times = [t for t, _ in keys]
    line = {n: PchipInterpolator(times, np.array([p[n] for _, p in keys], float), extrapolate=False) for n in REST}

    def value(n, t):
        t = t - LATE.get(n.split('_')[0], 0) * late
        return line[n](t if loop else min(max(t, times[0]), times[-1]))
    seed, out, swing, speed, was = {}, [], [0.0, 0.0], [0.0, 0.0], None
    around = list(range(0, ms + 1, step))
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
                v = (now - arm_was.get(s, now)) / (step / 1000)
                arm_was[s] = now
                for _ in range(5):
                    h = step / 5000
                    wrist[s][1] += ((np.clip(-v * .075, -38, 38) - wrist[s][0]) * 190 - wrist[s][1] * 15) * h
                    wrist[s][0] += wrist[s][1] * h
                # (A fist is not: it is straight on the end of its arm.)
                loose = np.clip(wrist[s][0], -42, 42) * (1 - .9 * float(np.clip((p['curl_' + s][0] - 50) / 30, 0, 1)) * planted)
                held = 0 if grips is None or s == 'right' else float(np.clip((t - grips[0]) / 75, 0, 1) * np.clip((grips[1] - t) / 75, 0, 1))
                loose = loose * (1 - held)
                got['arm_' + s], got['forearm_' + s] = {'rot': arm}, {'rot': fore}
                got['wrist_' + s] = {'rot': hand + (loose[0], 0, loose[1] * .7)}
                got['hand_' + s] = {'rot': [0, -m * p['twist_' + s][0], 0]}
                for i in range(1, 6):
                    # They close from the little one in, and open the same way; the ends of them last.
                    wait = {5: 190, 4: 0, 3: 50, 2: 100, 1: 150}[i]
                    near, far = value('curl_' + s, t - wait)[0], value('curl_' + s, t - wait - 60)[0]
                    sp = value('spread_' + s, t - wait * .5)[0]
                    beat = 2 * math.pi * (t / ms * round(ms / 1300) if loop else t / 1300) - i * .75 + (0 if s == 'left' else 2.1)
                    # (Pointing, the first one stays out of it.)
                    near, far = [q * (1 - float(np.clip(value('point_' + s, t - 60)[0], 0, 1.1)) * (i == 1)) for q in (near, far)]
                    fid = drum * max(0, math.sin(beat)) ** 3
                    k = np.clip(near * (1 + .10 * (i - 2.5) if i < 5 else .6) + fid - loose[0] * .35, -12, 88)
                    e = np.clip(far * (1.15 if i < 5 else 1) + fid * .6 - loose[0] * .5, -6, 95)
                    side = m * sp * ((2.5 - i) * .55 if i < 5 else 1.0)
                    if held > 0:
                        # (Flat over the side of it, and hooked in behind; the thumb along it.)
                        k, e, side = [q + (g - q) * held for q, g in zip((k, e, side), ((3, 97, m * (2.5 - i) * 3) if i < 5 else (-6, 4, m * 34)))]
                    got['finger_%s_%d' % (s, i)] = {'rot': [-k, 0, side]}
                    got['claw_%s_%d' % (s, i)] = {'rot': [-e, 0, 0]}
                if grips is not None and s == 'left':
                    big = 1 + (GRIP - 1) * float(np.clip(t / 50 + .4, 0, 1) * np.clip((grips[1] + 200 - t) / 200, 0, 1))
                    got['hand_left']['scale'] = [big] * 3
            # The cloth: down is down, whatever its hips do; it trails; and a knee lifts it.
            here = np.array(got['body']['pos'])[2]
            v = (0 if was is None else (here - was) / (step / 1000)) - travel
            was = here
            for i in range(2):
                aim = -v * .42 - p['body'][0]
                knees = [got['leg_' + s]['rot'][0] - 3 for s in SIDES]
                speed[i] += ((aim - swing[i]) * 60 - speed[i] * 8) * step / 1000
                swing[i] += speed[i] * step / 1000
                edge = min(knees) * .85 if i == 0 else max(knees) * .8
                if i == 0 and swing[i] > edge or i == 1 and swing[i] < edge:
                    swing[i], speed[i] = edge, 0
            got['cloth'], got['cloth_back'] = {'rot': [swing[0], 0, 0]}, {'rot': [swing[1], 0, 0]}
            hang = lambda a, k: {'rot': [float(np.clip(-a * .55 - k * .04, -50, 50)), 0, 0]}  # noqa: E731
            got['cloth_tip'], got['cloth_back_tip'] = hang(swing[0], speed[0]), hang(swing[1], speed[1])
            if planted:
                for s, m in (('left', 1), ('right', -1)):
                    x, y, z, pitch, turn = p['foot_' + s]
                    got['plant_' + s] = {'pos': [HOME[s][0] + m * x, y, HOME[s][2] + z], 'rot': [pitch, turn * m, 0]}
            out.append((t, {n: {c: [float(x) for x in v] for c, v in ch.items()} for n, ch in got.items()}))
    if loop:
        out[-1] = (ms, out[0][1])
    return dict(duration=ms, priority='SPECIAL', loop=loop, hold=not loop, blendIn=blend, blendOut=150, keys=out)


# ---------------------------------------------------------------- the poses

LOOSE = dict(arm=(4, 0, 5), forearm=(-14, 0, 0), hand=(6, 0, 0), curl=16, foot=(.7, 0, 0, 0, 12))


def blow(**k):
    """A pose of a blow: its eyes stay on you, whichever way the rest of it is turned; fists where nothing else is said."""
    p = pose(**dict(curl=84, at=(0, -.3, 0)) | k)
    p['head'][1] = float(np.clip(-(p['body'][1] + p['torso'][1]) * .96, -66, 66))
    return p


def _of(p):
    return {n: tuple(v) for n, v in p.items()}


# A fist that isn't busy: up by its ribs, where the next one comes from.
def chamber(side, far=0.0):
    m = 1 if side == 'left' else -1
    return {'arm_' + side: (22 + far, 0, m * 13), 'forearm_' + side: (-104, 0, 0)}


def guard(side):
    return {'arm_' + side: (-34, 0, 4 if side == 'left' else -4), 'forearm_' + side: (-112, 0, 0)}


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
    out = [(0, pose(**LOOSE)), (260, pose(**LOOSE | dict(at=(0, -.4, 0), torso=(2, 0, 0), head=(8, 0, 0), arm=(-16, 0, 2), forearm=(-46, 0, 0), curl=56, foot=(1.6, 0, 0, 0, 20))))]
    for i in range(7):
        k = (i % 2) * (1 - i / 9)
        out.append((720 + 150 * i, pose(**wide | dict(torso=(-12 + 5 * k, 4, 4), head=(8 - 7 * k, -6, -26 + 2 * k), jaw=7 + 12 * k, arm=(4, 0, 84 - 5 * k), forearm=(-6, 0, 8 + 6 * k), hand=(-6, 0, 14 * k), curl=12 + 14 * k, spread=15, twist=-80))))
    out += [(2100, pose(**wide | dict(head=(4, 10, 22), torso=(-10, -5, -4), jaw=3, arm=(4, 0, 82), forearm=(-8, 0, 6), curl=8, spread=16, twist=-84))), (2900, pose(**LOOSE | dict(at=(.2, -.3, 0), torso=(-3, 0, 0), head=(8, 4, 12), foot=(1.2, 0, 0, 0, 16))))]
    return clip('taunt', 2900, out, breath=.3, drum=10, blend=180)


def blast():
    """One hand, in no hurry, palm out; its fingers spread as what it has gathers there; and it lets go. It lets go at 900."""
    R_ = dict(arm_left=(6, 0, 7), forearm_left=(-20, 0, 0), curl_left=26, foot_left=(1.0, 0, 1.2, 0, 24), foot_right=(.9, 0, -2.4, 0, 8))
    draw = pose(**LOOSE | R_ | dict(at=(-.4, -.7, .5), body=(-2, -10, 0), torso=(-3, -16, 2), head=(4, 25, 6), arm_right=(-38, 14, -10), forearm_right=(-78, 0, 0), hand_right=(10, 0, 0), curl_right=58, twist_right=40))
    out = pose(**LOOSE | R_ | dict(at=(-.2, -.9, -.5), body=(2, 9, 0), torso=(-4, 15, -2), head=(10, -23, 15), arm_right=(-84, -22, 0), forearm_right=(-8, 0, 0), hand_right=(-66, 0, 0), curl_right=20, spread_right=6, twist_right=86, jaw=4))
    full = pose(**LOOSE | R_ | dict(at=(-.2, -1.1, -.6), body=(3, 11, 0), torso=(-5, 19, -2), head=(10, -28, 24), arm_right=(-86, -27, 0), forearm_right=(-6, 0, 0), hand_right=(-74, 0, 0), curl_right=-2, spread_right=17, twist_right=86, jaw=11))
    kick = pose(**LOOSE | R_ | dict(at=(0, -1.5, 1.2), body=(-5, 0, 0), torso=(-9, -4, 2), head=(6, 4, 10), arm_right=(-97, 4, -2), forearm_right=(-30, 0, 0), hand_right=(-78, 0, 0), curl_right=6, spread_right=20, twist_right=86, jaw=26))
    lean = pose(**LOOSE | R_ | dict(at=(-.1, -1.3, .1), body=(1, 5, 0), torso=(-5, 10, 0), head=(9, -14, 14), arm_right=(-88, -13, 0), forearm_right=(-14, 0, 0), hand_right=(-72, 0, 0), curl_right=4, spread_right=17, twist_right=86, jaw=18))
    drop = pose(**LOOSE | R_ | dict(at=(0, -.5, .2), torso=(-3, 2, 0), head=(9, 0, -14), arm_right=(-30, 0, -8), forearm_right=(-34, 0, 0), hand_right=(24, 0, 0), curl_right=30, twist_right=20, jaw=3))
    return clip('blast', 2000, [(0, pose(**LOOSE | R_)), (260, draw), (520, out), (800, full), (880, full), (960, kick), (1120, lean), (1350, lean), (1700, drop), (2000, pose(**LOOSE | R_))], shake=[(520, 900, .9), (950, 1350, 1.4)], breath=.3, blend=100, planted=True)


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


SCREAM = dict(body=(-4, 0, 0), at=(0, -.3, .3), torso=(-16, 0, 0), head=(-12, 0, 0), jaw=48, arm=(-20, 0, 66), forearm=(-52, 0, 46), hand=(-8, 0, 10), twist=-70, curl=8, spread=17, foot=(1.5, 0, 0, 0, 20))


def arrive():
    """Its entrance (bearer/Entrance.java). Until it screams it is only itself (Alive), and nothing of this is seen."""
    feet = dict(foot=SCREAM['foot'])
    tight = pose(**LOOSE | feet | dict(torso=(4, 0, 0), head=(12, 0, 6), arm=(-8, 0, 16), forearm=(-50, 0, 0), curl=82, jaw=8))
    wide = pose(**SCREAM | dict(torso=(-16, 0, 0), head=(-12, 0, 0), jaw=56, arm=(-16, 0, 72)))
    return clip('arrive', 9000, [(0, pose(**LOOSE)), (5750, pose(**LOOSE | feet)), (5950, tight), (6060, tight), (6170, wide), (7000, dict(wide) | dict(torso=[-18, 3, 2], head=[-13, -4, 3])), (7700, wide), (8300, pose(**LOOSE)), (9000, pose(**LOOSE))], shake=[(6150, 7600, 1.9)], blend=0, late=.5)


def rear():
    """It draws itself up, fists shut, looking down at you; and then opens, all of it at once, and screams."""
    small = pose(at=(0, 0, 0), torso=(-6, 0, 0), head=(22, 0, 0), arm=(4, 0, 9), forearm=(-26, 0, 0), curl=84, jaw=0, foot=(1.2, 0, 0, 0, 18))
    far = pose(**SCREAM | dict(torso=(-20, 3, 2), head=(-16, -4, 3), jaw=54, at=(0, -.2, .5)))
    return clip('rear', 3000, [(0, pose(**LOOSE)), (520, small), (760, small), (1040, pose(**SCREAM)), (1700, far), (3000, pose(**SCREAM | dict(torso=(-17, -3, -2), jaw=46)))], shake=[(1000, 3000, 1.3)], blend=200)


def doubt():
    """Something is wrong with this one. It comes down out of it, looks, looks again with its head on the other side, and takes a step away, no smaller for it."""
    look = pose(**LOOSE | dict(torso=(-3, -6, 4), head=(6, 4, 22), jaw=14, eyes=(0, -6), at=(.4, -.1, 0), arm=(-8, 0, 12), forearm=(-40, 0, 0), curl=28))
    close = pose(**LOOSE | dict(torso=(-5, 8, -4), head=(8, -6, -24), jaw=4, at=(-.4, -.1, 0), arm=(0, 0, 16), forearm=(-52, 0, 0), curl=40, hand=(22, 0, 0)))
    away = pose(**LOOSE | dict(body=(-2, -8, 0), torso=(-5, -14, 0), head=(6, 20, -6), jaw=1, at=(0, -.2, 1.6), arm=(-10, 0, 12), forearm=(-34, 0, 0), curl=10, spread=12, hand=(34, 0, 0), foot_left=(.9, 0, 3.6, 0, 20), foot_right=(.9, 0, 0, 0, 10)))
    step = pose(**LOOSE | dict(body=(0, -4, 0), torso=(-4, -4, 0), head=(-4, 8, -14), jaw=2, at=(-.5, -.2, .6), arm=(-20, 0, 15), forearm=(-58, 0, 0), curl=20, foot_left=(.9, 2.0, 1.8, 14, 18)))
    return clip('doubt', 3600, [(0, pose(**SCREAM)), (700, look), (1500, look), (2150, close), (2650, close), (2850, step), (3100, away), (3600, away)], blend=300, drum=18)


def swipe():
    """A hand like a hook, from behind its hip and right through, its back foot turning with it; and it was not there. It goes on round after it."""
    front = foot(.6, 4.6, 8)
    wind = blow(at=(-.4, -.7, 1.3), body=(0, -20, 0), torso=(-4, -34, 4), head=(0, 0, 0), jaw=30, arm_right=(28, 0, -66), forearm_right=(-50, 0, 0), curl_right=34, spread_right=14, hand_right=(-30, 0, 0), arm_left=(-52, 0, 10), forearm_left=(-60, 0, 0), foot_left=front, foot_right=foot(1.0, -3.4, 48))
    hips = blow(**_of(wind) | dict(at=(.1, -.9, -1.2), body=(1, 14, 0), torso=(-2, -20, 2), head=(3, 0, 0), jaw=40, arm_right=(4, 0, -72), forearm_right=(-46, 0, 0), foot_right=foot(1.0, -3.4, 26, 22)))
    hit = blow(at=(.5, -1.2, -2.8), body=(2, 28, 0), torso=(2, 22, -2), head=(4, 0, 0), jaw=46, **chamber('left'), foot_left=front, foot_right=foot(1.0, -3.4, 4, 38))
    hit = aim(hit, 'right', (0, 24, 22), 22, 40) | dict(curl_right=[20], spread_right=[10])
    past = blow(at=(.8, -1.4, -3.1), body=(3, 40, 2), torso=(3, 46, -4), head=(-4, 0, -6), jaw=34, arm_right=(-62, 30, 0), forearm_right=(-40, 0, 0), curl_right=40, **chamber('left', 14), foot_left=front, foot_right=foot(1.0, -3.4, -6, 46))
    turn = blow(at=(.5, -.6, -1.4), body=(1, 20, 0), torso=(-2, 24, -2), head=(-4, 0, -10), jaw=12, arm_right=(-28, 10, -6), forearm_right=(-36, 0, 0), curl_right=30, arm_left=(10, 0, 18), forearm_left=(-36, 0, 0), curl_left=40, foot_left=front, foot_right=foot(1.0, -3.0, 14, 16))
    return clip('swipe', 1600, [(0, wind), (90, wind), (150, hips), (210, hit), (330, past), (620, past), (1600, turn)], breath=.3, blend=80, late=.15, step=25)


def seize():
    """Standing over him, in no hurry: one hand, for the back of a neck. It stops short at 300: somebody has it by the wrist. It looks at that; it
    pulls; it pulls with all it has."""
    stand = dict(foot_left=(1.0, 0, -1.0, 0, 10), foot_right=(1.0, 0, 1.0, 0, 20), arm_right=(6, 0, -9), forearm_right=(-20, 0, 0), curl_right=30)
    high = pose(**stand | dict(body=(-2, 14, 0), at=(0, 0, .2), torso=(-8, 20, -4), head=(8, -24, 0), jaw=20, arm_left=(-158, 0, 22), forearm_left=(-52, 0, 0), hand_left=(-24, 0, 0), curl_left=30, spread_left=15))
    stop = pose(**stand | dict(body=(0, -8, 0), at=(0, 0, -.2), torso=(-2, -14, 0), head=(10, 14, 0), jaw=24, arm_left=(-86, 0, 4), forearm_left=(-14, 0, 0), hand_left=(-26, 0, 0), curl_left=18, spread_left=13))
    sees = pose(**stand | dict(body=(0, -6, 0), at=(0, 0, 0), torso=(-4, -12, 2), head=(14, 12, 16), jaw=5, arm_left=(-84, 0, 4), forearm_left=(-20, 0, 0), hand_left=(-14, 0, 0), curl_left=4, spread_left=17))
    pull = pose(**stand | dict(body=(-2, 6, 0), at=(0, 0, .5), torso=(-9, 10, 4), head=(20, -6, -6), jaw=10, arm_left=(-90, 0, 4), forearm_left=(-4, 0, 0), curl_left=50, arm_right=(4, 0, -16), forearm_right=(-34, 0, 0), spread_right=12))
    slack = pose(**stand | dict(body=(0, 0, 0), at=(0, 0, .2), torso=(-4, 0, 2), head=(16, 2, 10), jaw=6, arm_left=(-88, 0, 4), forearm_left=(-14, 0, 0), curl_left=20))
    hard = pose(**stand | dict(body=(-4, 12, 2), at=(0, -.2, .9), torso=(-13, 16, 6), head=(26, -10, -12), jaw=22, arm_left=(-94, 0, 2), forearm_left=(-2, 0, 0), curl_left=62, arm_right=(10, 0, -18), forearm_right=(-52, 0, 0), curl_right=82))
    return clip('seize', 2300, [(0, high), (170, high), (290, stop), (380, stop), (820, sees), (1000, sees), (1130, pull), (1300, slack), (1560, slack), (1720, hard), (2300, hard)], shake=[(1680, 2300, 1.2)], breath=.3, blend=40)


def pulled():
    """Off its feet and round by one arm. It comes down on them, in front of him; and is as tall as before, and looks down at him: how dare he."""
    off = pose(body=(16, 0, 12), at=(0, -.5, 0), torso=(8, 0, 8), head=(-4, 0, -14), jaw=30, arm_left=(-128, 0, 8), forearm_left=(-4, 0, 0), curl_left=10, arm_right=(30, 0, -50), forearm_right=(-20, 0, 0), spread_right=15, foot_left=(1, 3.0, 2.0, 34, 0), foot_right=(1.6, 4.5, 5, 50, 0))
    down = pose(body=(-3, -6, 0), at=(0, -1.6, .4), torso=(3, 0, 0), head=(8, 0, 8), jaw=14, arm_left=(-18, 0, 30), forearm_left=(-26, 0, 0), arm_right=(-10, 0, -34), forearm_right=(-26, 0, 0), curl=14, spread=14, foot_left=(1.5, 0, -1.6, 0, 14), foot_right=(1.5, 0, 1.8, 0, 16))
    up = pose(body=(-2, 0, 0), at=(0, -.1, .2), torso=(-9, 0, 0), head=(20, 0, -8), jaw=5, arm=(4, 0, 12), forearm=(-24, 0, 0), curl=82, foot_left=(1.2, 0, -1.2, 0, 14), foot_right=(1.2, 0, 1.2, 0, 16))
    return clip('pulled', 900, [(0, off), (230, off), (400, down), (470, down), (650, up), (900, up)], breath=.3, blend=60)


# ---- What it does about you. (Its hips and legs stay out of most of these: it can't be bothered to move them.)

FIST = dict(curl=82)


def slip(m):
    """A punch comes, and its top half isn't there; its face is, on one side, still looking at you. Then it is back where it was."""
    out = pose(**LOOSE | dict(torso=(-7, 15 * m, 31 * m), head=(7, -13 * m, -36 * m), jaw=5, arm_left=(-6, 0, 16 + 10 * m), arm_right=(-6, 0, -16 + 10 * m), curl=22))
    more = pose(**LOOSE | dict(torso=(-5, 13 * m, 29 * m), head=(5, -11 * m, -42 * m), jaw=12, arm_left=(4, 0, 14 + 8 * m), arm_right=(4, 0, -14 + 8 * m), curl=14))
    return clip('slip_' + ('left' if m > 0 else 'right'), 800, [(0, pose(**LOOSE)), (70, out), (160, out), (360, more), (480, more), (800, pose(**LOOSE))], breath=.2, blend=20)


def slip_back():
    """Straight back from the waist, as far as it takes, arms hanging."""
    out = pose(**LOOSE | dict(torso=(-44, 0, 3), head=(36, 0, 8), jaw=6, arm=(30, 0, 12), forearm=(-8, 0, 0), curl=12))
    more = pose(**LOOSE | dict(torso=(-41, 0, 2), head=(38, 0, 18), jaw=14, arm=(36, 0, 14), forearm=(-6, 0, 0), curl=20))
    return clip('slip_back', 800, [(0, pose(**LOOSE)), (70, out), (160, out), (380, more), (480, more), (800, pose(**LOOSE))], breath=.2, blend=20)


def wag():
    """One finger: no, no, no."""
    up = dict(torso=(2, -5, 2), head=(3, 6, 18), jaw=3, arm_right=(-38, 0, -16), forearm_right=(-112, 0, 0), twist_right=80, curl_right=86, point_right=1.05, arm_left=(6, 0, 7))
    k = [(0, pose(**LOOSE)), (260, pose(**LOOSE | up | dict(curl_right=60)))]
    for i in range(6):
        m = 1 if i % 2 else -1
        k.append((380 + 145 * i, pose(**LOOSE | up | dict(hand_right=(-10, 0, 24 * m), head=(3, 6 - 3 * m, 18 + 4 * m), jaw=3 + 4 * (i % 2)))))
    k += [(1290, pose(**LOOSE | up | dict(jaw=2, head=(8, 6, 24)))), (1650, pose(**LOOSE))]
    return clip('wag', 1650, k, breath=.2, blend=60)


def beckon():
    """Its arm out, palm up; and two fingers of it say: come on, then."""
    out = dict(torso=(-3, 9, -3), head=(2, -9, -20), jaw=4, arm_right=(-72, 0, -8), forearm_right=(-20, 0, 0), twist_right=-150, hand_right=(8, 0, 0), curl_right=12)
    k = [(0, pose(**LOOSE)), (340, pose(**LOOSE | out)), (560, pose(**LOOSE | out))]
    for i in range(2):
        k += [(720 + 320 * i, pose(**LOOSE | out | dict(curl_right=76, hand_right=(-16, 0, 0), jaw=11))), (880 + 320 * i, pose(**LOOSE | out))]
    k += [(1500, pose(**LOOSE | out | dict(head=(2, -9, -26)))), (1900, pose(**LOOSE))]
    return clip('beckon', 1900, k, breath=.2, blend=80)


def poke():
    """You are behind your arms. It taps on them, as on a door; twice; has a look at what that did; and then flicks them out of the way, at 1000."""
    ready = dict(torso=(-3, -8, 0), head=(16, 8, 20), jaw=2, arm_right=(-60, 24, 0), forearm_right=(-52, 0, 0), twist_right=10, curl_right=84, point_right=1.0)
    tap = dict(ready) | dict(torso=(0, 7, 0), head=(14, -7, 20), arm_right=(-70, 10, 0), forearm_right=(-20, 0, 0))
    look = dict(ready) | dict(torso=(-7, -6, 0), head=(18, 6, -24), jaw=8)
    cock = dict(ready) | dict(point_right=0, arm_right=(-66, 24, 0), forearm_right=(-34, 0, 0), hand_right=(-30, 0, 0), jaw=3)
    flick = dict(ready) | dict(torso=(1, 10, 0), head=(13, -10, 14), arm_right=(-72, 8, 0), forearm_right=(-14, 0, 0), hand_right=(14, 0, 0), curl_right=0, spread_right=14, jaw=20)
    P_ = lambda d: pose(**LOOSE | d)  # noqa: E731
    return clip('poke', 1600, [(0, pose(**LOOSE)), (230, P_(ready)), (330, P_(tap)), (430, P_(ready)), (520, P_(ready)), (600, P_(tap)), (690, P_(ready)), (820, P_(look)), (900, P_(cock)), (965, P_(cock)), (1010, P_(flick)), (1200, P_(flick)), (1600, pose(**LOOSE))], breath=.1, blend=60)


def stop():
    """A punch with all of it behind it, back heel to knuckles, and it isn't one: it stops at the end of your nose, and every bit of it with it. It
    waits to see what you make of that; puts its head on one side; and laughs; and then, at 1750, one finger."""
    front = foot(.4, 4.8, 8)
    wind = blow(at=(-.5, -.5, 1.1), body=(0, -16, 0), torso=(-4, -26, 0), head=(8, 0, 0), jaw=12, foot_left=front, foot_right=foot(.9, -4.6, 48), **chamber('right', 8), **guard('left'))
    push = blow(at=(.1, -.8, -.9), body=(1, 14, 0), torso=(-3, -14, 0), head=(8, 0, 0), jaw=8, foot_left=front, foot_right=foot(.9, -4.6, 28, 20), **chamber('right'), **guard('left'))
    out = blow(at=(.5, -.8, -.5), body=(2, 27, 0), torso=(1, 26, 0), head=(10, 0, 0), jaw=2, foot_left=front, foot_right=foot(.9, -4.6, 6, 38), **guard('left'))
    out = aim(out, 'right', (0, 25, 24), 36)
    tilt = dict(out) | dict(head=[12, out['head'][1], 20], jaw=[5])
    more = dict(out) | dict(head=[15, out['head'][1], 30], jaw=[11])
    ha = dict(out) | dict(head=[2, out['head'][1], 14], jaw=[30])
    hm = dict(out) | dict(head=[9, out['head'][1], 17], jaw=[13])
    cock = dict(more) | dict(head=[13, out['head'][1], -12], jaw=[4])
    flick = dict(cock) | dict(curl_right=[2], spread_right=[12], hand_right=[16, 0, 0], jaw=[24])
    away = blow(at=(.3, -.4, -.8), body=(0, 8, 0), torso=(-5, 4, 0), head=(12, 0, 12), jaw=10, foot_left=front, foot_right=foot(.9, -1.6, 16, 10, up=.8), arm=(-10, 0, 8), forearm=(-40, 0, 0), curl=24)
    beats = [(900 + 75 * i, ha if i % 2 == 0 else hm) for i in range(9)]
    return clip('stop', 2400, [(0, wind), (90, wind), (150, push), (210, out), (520, out), (660, tilt), (760, more), (830, more)] + beats + [(1600, cock), (1715, cock), (1760, flick), (1960, flick), (2180, away), (2400, pose(**LOOSE))], breath=.1, blend=20, late=.1, step=25, planted=True)


def jab():
    """Nothing; and then a fist, with no going back for it that anybody would call a wind-up. It pushes off its back foot, the front one comes
    down, and the fist is there with that, at 300: one straight line from its heel to its knuckles. And back the way it went."""
    back = foot(.7, -3.8, 42)
    load = blow(at=(-.5, -.5, .9), body=(0, 7, 0), torso=(-3, 11, 0), head=(6, 0, 0), foot_left=foot(.3, 1.2, 6, up=.5), foot_right=back, **guard('right'), **guard('left'))
    push = blow(at=(.1, -.7, -1.6), body=(1, -13, 0), torso=(-3, 1, 0), head=(6, 0, 0), foot_left=foot(.2, 6.4, 4, up=.5), foot_right=foot(.7, -3.8, 32, 18), **guard('right'), arm_left=(-46, 0, 7), forearm_left=(-84, 0, 0))
    hit = blow(at=(.3, -1.0, -3.0), body=(2, -22, 0), torso=(1, -25, 0), head=(8, 0, 0), foot_left=foot(.2, 7.0, 4), foot_right=foot(.7, -3.8, 22, 32), **guard('right'))
    hit = aim(hit, 'left', (0, 23.5, 24), 3)
    sink = aim(blow(**_of(hit) | dict(at=(.3, -1.2, -3.3))), 'left', (0, 23.5, 24), 4)
    snap = blow(at=(.2, -.8, -2.0), body=(0, -12, 0), torso=(-2, -8, 0), head=(10, 0, 4), foot_left=foot(.2, 7.0, 4), foot_right=foot(.7, -3.8, 30, 12), **guard('right'), arm_left=(-52, 0, 6), forearm_left=(-78, 0, 0))
    step = blow(at=(-.3, -.4, .2), torso=(-4, 0, 0), head=(12, 0, 8), foot_left=foot(.5, 2.8, 8, up=1.0), foot_right=foot(.7, -2.0, 34), arm=(-8, 0, 8), forearm=(-50, 0, 0), curl=50)
    return clip('jab', 900, [(0, pose(**LOOSE)), (100, load), (210, push), (290, hit), (400, sink), (530, snap), (690, step), (900, pose(**LOOSE))], breath=.1, blend=20, late=.15, step=25, planted=True)


def swat():
    """The back of its hand: its arm goes across it, slowly, and it sits back on the other leg; stays there; and then it steps through, its hips open, and
    the arm comes round after them like the end of a whip. That is you, at 500."""
    far = foot(.8, -3.0, 20)
    across = blow(at=(.9, -.5, .7), body=(0, 12, 0), torso=(-4, 26, 2), head=(6, 0, 10), jaw=3, foot_left=far, foot_right=foot(.3, .6, 4, 16), arm_right=(-58, 52, 0), forearm_right=(-92, 0, 0), hand_right=(-16, 0, 0), curl_right=34, **chamber('left'))
    more = blow(at=(1.1, -.8, 1.1), body=(0, 17, 0), torso=(-5, 33, 3), head=(13, 0, 15), jaw=8, foot_left=far, foot_right=foot(.3, .6, 4, 24), arm_right=(-60, 56, 0), forearm_right=(-98, 0, 0), hand_right=(-18, 0, 0), curl_right=30, **chamber('left'))
    step = blow(at=(.1, -.8, -1.3), body=(0, -3, 0), torso=(-3, 26, 1), head=(10, 0, 4), jaw=14, foot_left=foot(.8, -3.0, 12, 12), foot_right=foot(.6, 5.4, 14, up=.35), arm_right=(-70, 48, 0), forearm_right=(-74, 0, 0), hand_right=(-22, 0, 0), curl_right=24, **chamber('left'))
    hit = blow(at=(-.4, -1.1, -2.7), body=(1, -19, 0), torso=(-1, 2, -3), head=(9, 0, 0), jaw=22, foot_left=foot(.8, -3.0, 2, 28), foot_right=foot(.6, 5.8, 24), **chamber('left'))
    hit = aim(hit, 'right', (-1, 25, 22), 8, 24) | dict(hand_right=[10, 0, 0], curl_right=[10], spread_right=[12])
    past = blow(at=(-.7, -1.2, -2.9), body=(1, -32, 0), torso=(-4, -32, -5), head=(4, 0, -6), jaw=12, foot_left=foot(.8, -3.0, -8, 36), foot_right=foot(.6, 5.8, 32), arm_right=(-62, -18, -52), forearm_right=(-10, 0, 0), hand_right=(22, 0, 0), curl_right=24, **guard('left'))
    rest = dict(past) | dict(torso=[-5, -28, -4], arm_right=[-44, -12, -50])
    home = blow(at=(-.2, -.4, -.8), body=(0, -10, 0), torso=(-4, -8, -2), head=(10, 0, 4), jaw=4, foot_left=foot(.8, .2, 10, 12, up=.8), foot_right=foot(.6, 3.2, 20), arm=(-4, 0, 12), forearm=(-36, 0, 0), curl=24)
    return clip('swat', 1400, [(0, pose(**LOOSE)), (220, across), (400, more), (455, step), (500, hit), (590, past), (820, rest), (1120, home), (1400, pose(**LOOSE))], breath=.1, blend=40, late=.15, step=25, planted=True)


def catch():
    """That is your fist, in its hand. It looks at it. At 500 it stands up straight, and its arm goes up with you on the end of it, and there you hang at 900,
    face to face; it puts its head on one side, and then on the other; it gives you a shake at 1350, and laughs at what that did. Then its other hand
    goes back to its hip; it lets go, at 2150; and before you have begun to fall that is there, off its back foot, at 2200."""
    front, back = foot(.4, 3.0, 8), foot(.9, -4.0, 40)
    still = dict(foot_left=front, foot_right=back, arm_right=(8, 0, -8), forearm_right=(-20, 0, 0), curl_right=24, curl_left=60, spread_left=4)

    def has(arm, tip, **k):
        return grasp(blow(**still | k), 'left', arm, tip)
    fist_, high = (3.4, 24, 11.8), (2.2, 33, 10)
    out = has(fist_, 41, at=(0, -.4, -.4), body=(0, -6, 0), torso=(-5, -6, 0), head=(12, 0, 0), jaw=4) | dict(curl_left=[4], spread_left=[14])
    shut = dict(out) | dict(curl_left=[60], spread_left=[4])
    look = dict(shut) | dict(head=[22, out['head'][1] - 8, 10], jaw=[2])
    sits = has((3.2, 24, 11.4), 41, at=(0, -.8, .1), body=(0, -5, 0), torso=(-4, -5, 0), head=(6, 0, 4), jaw=3)
    mid = has((2.8, 29, 11), 20, at=(-.1, -.3, .5), body=(-2, -6, 0), torso=(-7, -6, -2), head=(6, 0, 0), jaw=2)
    up = has(high, 4, at=(-.1, 0, .7), body=(-2, -7, 0), torso=(-8, -7, -3), head=(8, 0, 0), jaw=3)
    tilt = has(high, 4, at=(-.1, 0, .6), body=(-2, -6, 0), torso=(-7, -6, -3), head=(8, 0, 26), jaw=5)
    other = has(high, 4, at=(.2, -.1, .6), body=(-2, -7, 0), torso=(-7, -8, -3), head=(9, 0, -22), jaw=9)
    sh_a = has((.6, 33.2, 10), 4, at=(.2, -.1, .6), body=(-2, -7, 0), torso=(-7, -11, -3), head=(9, 0, -18), jaw=4)
    sh_b = has((3.6, 33.2, 10), 4, at=(.2, -.1, .6), body=(-2, -7, 0), torso=(-7, -3, -3), head=(9, 0, -18), jaw=4)
    ha = dict(up) | dict(jaw=[24], head=[0, up['head'][1], 10])
    hm = dict(up) | dict(jaw=[10], head=[6, up['head'][1], 8])
    fist = {'curl_right': 86} | chamber('right', 12)
    load = has(high, 4, at=(-.5, -.6, 1.4), body=(0, -18, 0), torso=(-5, -16, 0), head=(8, 0, 0), jaw=6, **fist)
    go = has((2.2, 32.7, 10), 4, at=(.1, -.7, -.6), body=(1, 10, 0), torso=(-3, -12, 0), head=(8, 0, 0), jaw=12, **fist) | dict(foot_right=list(foot(.9, -4.0, 26, 22)), curl_left=[0], spread_left=[16])
    give = blow(at=(.4, -1.1, -2.4), body=(3, 27, 0), torso=(2, 24, 0), head=(8, 0, 0), jaw=28, foot_left=front, foot_right=foot(.9, -4.0, 4, 40), curl_right=90, arm_left=(-30, 0, 26), forearm_left=(-70, 0, 0), curl_left=10, spread_left=14)
    give = aim(give, 'right', (0, 24, 24), 14)
    deep = aim(blow(**_of(give) | dict(at=(.5, -1.2, -2.9), body=(3, 32, 0), torso=(3, 30, 0))), 'right', (1, 25, 24), 3)
    home = blow(at=(0, -.4, -.4), body=(0, 6, 0), torso=(-5, 4, 0), head=(14, 0, 8), jaw=8, foot_left=front, foot_right=foot(.9, -1.0, 18, 10, up=.9), arm=(-6, 0, 8), forearm=(-36, 0, 0), curl=24)
    return clip('catch', 2900, [(0, out), (60, out), (140, shut), (270, look), (400, look), (500, sits), (700, mid), (900, up), (1010, tilt), (1150, tilt), (1290, other), (1350, other), (1400, sh_a), (1450, sh_b), (1500, sh_a), (1550, sh_b), (1610, up), (1650, ha),
                                (1720, hm), (1790, ha), (1860, hm), (1930, ha), (2030, load), (2110, load), (2160, go), (2200, give), (2270, deep), (2500, deep), (2720, home), (2900, pose(**LOOSE))], breath=.1, blend=10, late=.15, step=25, planted=True, grips=(60, 2160))


def peer():
    """It has a proper look at you, down its nose, chest out and hands behind it: one side, and then the other. Bend down to you? It?"""
    a = dict(body=(0, 0, 0), torso=(-11, 4, 3), head=(28, 0, 24), jaw=5, arm=(30, 0, -4), forearm=(-46, 0, 0), curl=50)
    b = dict(a) | dict(torso=(-12, -5, -3), head=(28, 5, -26), jaw=10)
    P_ = lambda d: pose(**LOOSE | d)  # noqa: E731
    return clip('peer', 2200, [(0, pose(**LOOSE)), (420, P_(a)), (900, P_(a)), (1020, P_(b)), (1600, P_(b | dict(jaw=4, head=(30, 5, -30)))), (2200, pose(**LOOSE))], breath=.2, blend=100)


def reel():
    """That one went in. Everything above its hips goes back; it stops that; looks down at where it was; and is as tall as before."""
    hit = dict(torso=(-36, 14, 12), head=(-22, 10, 14), jaw=34, arm_left=(-46, 0, 44), arm_right=(-30, 0, -56), forearm=(-20, 0, 0), curl=6, spread=14)
    fold = dict(torso=(3, -8, -6), head=(40, -2, -8), jaw=20, arm_left=(-34, 0, 2), forearm_left=(-98, 0, 0), curl_left=40, arm_right=(-10, 0, -10), forearm_right=(-22, 0, 0))
    P_ = lambda d: pose(**LOOSE | d)  # noqa: E731
    return clip('reel', 1400, [(0, P_(hit)), (160, P_(hit)), (480, P_(fold)), (900, P_(fold | dict(torso=(-4, -4, -3), head=(18, -2, -8), jaw=10))), (1400, pose(**LOOSE))], shake=[(450, 1000, 1)], breath=.5, blend=10)


def turn():
    """The turn. It stops; it looks down at the hole you made; puts a hand there; looks at what is on the hand; lets it drop. And then
    it looks at you, and there is nothing left of the other one in it."""
    down = dict(torso=(1, 0, 0), head=(44, 0, 0), jaw=7, arm=(2, 0, 4), curl=16)
    touch = dict(down) | dict(arm_right=(-26, 0, 20), forearm_right=(-108, 0, 0), hand_right=(-10, 0, 0), curl_right=24)
    hand = dict(down) | dict(torso=(-3, 0, 0), head=(32, 0, 8), jaw=3, arm_right=(-44, 0, 10), forearm_right=(-96, 0, 0), twist_right=-110, hand_right=(10, 0, 0), curl_right=20, spread_right=8)
    shut = dict(hand) | dict(curl_right=84, jaw=0)
    low = dict(torso=(-2, 0, 0), head=(38, 0, 0), jaw=0, arm=(2, 0, 3), forearm=(-8, 0, 0), curl=40)
    you = dict(torso=(-9, 0, 0), head=(21, 0, 0), jaw=0, arm=(2, 0, 3), forearm=(-8, 0, 0), curl=10)
    P_ = lambda d: pose(**LOOSE | d)  # noqa: E731
    return clip('turn', 3000, [(0, pose(**LOOSE)), (420, P_(down)), (620, P_(down)), (900, P_(touch)), (1180, P_(touch)), (1450, P_(hand)), (1800, P_(hand)), (1920, P_(shut)), (2160, P_(low)), (2540, P_(low)), (2620, P_(you)), (3000, P_(you))], breath=.05, blend=80)


def kneel():
    """Its knees go. Its back stays straight. It looks at its hands, and up; and comes apart."""
    sag = pose(**LOOSE | dict(at=(0, -3, .6), body=(0, 0, 0), torso=(5, 0, 4), head=(18, 0, 8), jaw=10, foot=(1.2, 0, 0, 0, 14)))
    down = pose(body=(0, 0, 0), at=(0, -9.0, -1.0), torso=(4, 0, 0), head=(20, 0, 6), jaw=12, arm=(-6, 0, 8), forearm=(-20, 0, 0), curl=18, foot=(1.0, 0, 7.0, 68, 8))
    hands = pose(body=(0, 0, 0), at=(0, -8.8, -1.0), torso=(1, 0, 0), head=(34, 0, 0), jaw=6, arm=(-34, 0, 4), forearm=(-66, 0, 0), twist=-110, curl=14, spread=8, foot=(1.0, 0, 7.0, 68, 8))
    up = pose(body=(-4, 0, 0), at=(0, -8.6, -1.0), torso=(-18, 0, 0), head=(-34, 0, 0), jaw=46, arm=(10, 0, 30), forearm=(-20, 0, 0), twist=-60, curl=6, spread=16, foot=(1.0, 0, 7.0, 68, 8))
    return clip('kneel', 3000, [(0, pose(**LOOSE)), (260, sag), (560, down), (900, down), (1300, hands), (1900, hands), (2300, up), (3000, up)], shake=[(2100, 3000, 2)], breath=.5, blend=60)


# ---- What it does on screen, and why there is nothing else in here: docs/FINGER_BEARER.md.

def laugh():
    """You got one in. It looks at where; at you; and then its head goes back and its whole chest laughs, from 700 on. Nobody near it stays on their feet."""
    see = dict(torso=(-3, 0, 2), head=(30, 0, 10), jaw=3, arm=(0, 0, 8), curl=20, foot=(1.3, 0, 0, 0, 18))
    breath = dict(torso=(-2, 0, 0), head=(14, 0, -6), jaw=10, arm=(-14, 0, 14), forearm=(-50, 0, 0), curl=60, foot=(1.5, 0, 0, 0, 20))
    out = [(0, pose(**LOOSE)), (230, pose(**LOOSE | see)), (400, pose(**LOOSE | see)), (600, pose(**LOOSE | breath))]
    for i in range(10):
        k, d = i % 2, 1 - i / 16
        out.append((700 + 115 * i, pose(**LOOSE | dict(at=(0, -.3 + .35 * k, .4), body=(-4, 0, 0), torso=(-20 + 8 * k * d, 2, 2), head=(-24 + 11 * k * d, 4, -6 + 3 * k), jaw=46 - 20 * k * d, arm=(2, 0, 58 - 7 * k), forearm=(-26, 0, 16 + 8 * k), hand=(-8, 0, 12 * k), curl=10 + 16 * k, spread=15, twist=-76, foot=(1.5, 0, 0, 0, 20)))))
    out += [(1950, pose(**LOOSE | dict(torso=(-9, 0, -2), head=(16, 0, -18), jaw=12, arm=(2, 0, 16), curl=18, foot=(1.3, 0, 0, 0, 18)))), (2300, pose(**LOOSE))]
    return clip('laugh', 2300, out, breath=.2, blend=80)


def sever():
    """It doesn't even look: two fingers, up and across, at 450; and it turns its head to see whether you have noticed yet."""
    up = dict(torso=(-5, -8, 0), head=(10, -14, 6), jaw=2, arm_right=(-46, 30, 0), forearm_right=(-104, 0, 0), hand_right=(-20, 0, 0), curl_right=80, point_right=.9)
    cut = dict(torso=(-3, -18, -2), head=(8, -10, 4), jaw=2, arm_right=(-80, -18, -34), forearm_right=(-8, 0, 0), hand_right=(18, 0, 0), curl_right=74, point_right=1.05)
    held = dict(cut) | dict(head=(8, -6, 2))
    sees = dict(cut) | dict(torso=(-7, -12, 0), head=(18, 14, 26), jaw=16, arm_right=(-58, -10, -40), forearm_right=(-22, 0, 0))
    P_ = lambda d: pose(**LOOSE | d)  # noqa: E731
    return clip('sever', 1300, [(0, pose(**LOOSE)), (230, P_(up)), (350, P_(up)), (430, P_(cut)), (600, P_(held)), (790, P_(sees)), (1000, P_(sees)), (1300, pose(**LOOSE))], breath=.1, blend=40)


def punch():
    """All of it goes into one fist, held back behind it, its weight down on that leg, and it looks at you over its shoulder all the while. It goes at
    1120: it steps, its back leg drives, its hips come round, and its shoulder; and at 1300, last, its fist, with all of that behind it. Its arm stays
    where it put it."""
    there = foot(.5, 8.2, 6)
    set_ = blow(at=(-.3, -.4, .9), body=(0, -18, 0), torso=(-3, -26, 0), head=(12, 0, 0), jaw=4, foot_left=foot(.3, 4.4, 8), foot_right=foot(1.1, -5.0, 52), **chamber('right', 10), arm_left=(-76, 34, 0), forearm_left=(-14, 0, 0), curl_left=8, spread_left=14)
    full = blow(at=(-.5, -.7, 1.5), body=(1, -24, 0), torso=(-3, -34, 0), head=(14, 0, 4), jaw=16, foot_left=foot(.3, 4.4, 8, 10), foot_right=foot(1.1, -5.0, 54), **chamber('right', 26), arm_left=(-80, 42, 0), forearm_left=(-8, 0, 0), curl_left=4, spread_left=16)
    step = blow(at=(-.1, -.8, -.6), body=(1, -14, 0), torso=(-3, -36, 0), head=(10, 0, 0), jaw=22, foot_left=foot(.5, 7.4, 6, up=.9), foot_right=foot(1.1, -5.0, 42, 18), **chamber('right', 22), arm_left=(-66, 26, 0), forearm_left=(-40, 0, 0), curl_left=40)
    hips = blow(at=(.3, -1.5, -2.6), body=(2, 20, 0), torso=(-2, -18, 0), head=(10, 0, 0), jaw=28, foot_left=there, foot_right=foot(1.1, -5.0, 18, 34), **chamber('right'), arm_left=(-36, 0, 8), forearm_left=(-90, 0, 0))
    hit = blow(at=(.5, -1.9, -4.0), body=(4, 34, 0), torso=(3, 30, 0), head=(8, 0, 0), jaw=34, curl_right=90, foot_left=there, foot_right=foot(1.1, -5.0, 2, 46), **chamber('left', 6))
    hit = aim(hit, 'right', (0, 21, 24), 2)
    deep = blow(**_of(hit) | dict(at=(.6, -2.2, -4.5), body=(5, 38, 0), torso=(4, 36, 0)))
    deep = aim(deep, 'right', (1.5, 20, 24), 3)
    stay = dict(deep) | dict(head=[16, deep['head'][1] + 6, 12], jaw=[6])
    look = dict(hit) | dict(head=[20, hit['head'][1] + 10, -10], jaw=[2])
    home = blow(at=(.3, -.5, -1.2), body=(0, 10, 0), torso=(-4, 6, 0), head=(14, 0, -6), jaw=2, foot_left=foot(.5, 8.2, 10), foot_right=foot(.8, 1.0, 14, 14, up=1.1), arm=(-8, 0, 10), forearm=(-36, 0, 0), curl=34)
    return clip('punch', 2500, [(0, pose(**LOOSE)), (260, set_), (700, full), (1110, full), (1190, step), (1240, hips), (1295, hit), (1380, deep), (1560, deep), (1750, stay), (2000, look), (2250, home), (2500, pose(**LOOSE))], shake=[(500, 1110, 1.1), (1300, 1480, 1.6)], breath=.1, blend=60, late=.15, step=25, planted=True)


def pour():
    """As its blast; only it doesn't stop. From 800 to 3000 it leans on it, and its other arm opens: look at that, will you."""
    R_ = dict(foot_left=(1.0, 0, 1.2, 0, 24), foot_right=(1.1, 0, -2.4, 0, 8))
    draw = dict(R_) | dict(at=(-.4, -.7, .5), body=(-2, -10, 0), torso=(-4, -16, 2), head=(6, 25, 6), arm_right=(-38, 14, -10), forearm_right=(-78, 0, 0), hand_right=(10, 0, 0), curl_right=64, twist_right=40, arm_left=(6, 0, 7))
    full = dict(R_) | dict(at=(-.2, -1.1, -.4), body=(2, 11, 0), torso=(-6, 19, -2), head=(12, -28, 24), arm_right=(-86, -27, 0), forearm_right=(-6, 0, 0), hand_right=(-74, 0, 0), curl_right=-2, spread_right=17, twist_right=86, jaw=8, arm_left=(6, 0, 10))
    kick = dict(full) | dict(at=(0, -1.5, 1.3), body=(-5, 0, 0), torso=(-11, -2, 2), head=(8, 2, 10), arm_right=(-97, 2, -2), forearm_right=(-28, 0, 0), hand_right=(-78, 0, 0), jaw=28)
    a = dict(full) | dict(at=(0, -1.2, .4), body=(-1, 4, 0), torso=(-9, 9, 2), head=(10, -13, 16), arm_right=(-90, -12, 0), forearm_right=(-14, 0, 0), hand_right=(-74, 0, 0), jaw=22, arm_left=(0, 0, 52), forearm_left=(-20, 0, 10), curl_left=12, spread_left=15)
    b = dict(a) | dict(torso=(-11, 6, -3), head=(6, -10, -14), jaw=36, arm_left=(4, 0, 68), forearm_left=(-10, 0, 16))
    drop = dict(R_) | dict(at=(0, -.5, .2), torso=(-4, 2, 0), head=(12, 0, -14), arm_right=(-30, 0, -8), forearm_right=(-34, 0, 0), hand_right=(24, 0, 0), curl_right=30, twist_right=20, jaw=4)
    P_ = lambda d: pose(**LOOSE | d)  # noqa: E731
    return clip('pour', 3800, [(0, pose(**LOOSE)), (230, P_(draw)), (480, P_(full)), (760, P_(full)), (860, P_(kick)), (1100, P_(a)), (1700, P_(b)), (2250, P_(a)), (2800, P_(b)), (3000, P_(a)), (3350, P_(drop)), (3800, pose(**LOOSE))], shake=[(480, 800, .9), (850, 3000, 1.7)], breath=.2, blend=80, planted=True)


def drive():
    """A hand out of nowhere, a step behind it, at 300, and it has you up by the collar; its head goes over on one side: well? It sits back; at 850 they
    are both gone, off its back leg; and at 950 there was a wall. It lets you drop off it, and lets its hand hang open."""
    feet = dict(foot_left=foot(.4, 4.0, 6), foot_right=foot(.9, -4.2, 38))
    reach = blow(at=(-.4, -.5, .6), body=(0, 6, 0), torso=(-3, 12, 0), head=(10, 0, 0), jaw=2, foot_left=foot(.4, 2.4, 6, up=.7), foot_right=foot(.9, -4.2, 42), arm_left=(-34, 0, 6), forearm_left=(-84, 0, 0), hand_left=(-20, 0, 0), curl_left=4, spread_left=16, **chamber('right'))
    has = blow(at=(.2, -.9, -1.6), body=(0, -16, 0), torso=(-3, -14, 0), head=(10, 0, 0), jaw=4, foot_left=feet['foot_left'], foot_right=foot(.9, -4.2, 24, 18), **chamber('right'))
    has = aim(has, 'left', (0, 28, 22), 10) | dict(hand_left=[-16, 0, 0], curl_left=[62], spread_left=[4])
    well = blow(**_of(has) | feet | dict(at=(0, -.5, .2), body=(0, -10, 0), torso=(-7, -8, 3), head=(8, 0, 28), jaw=18))
    well = aim(well, 'left', (0, 30, 22), 12)
    back = blow(**_of(well) | dict(at=(-.5, -1.1, 1.6), body=(0, -2, 0), torso=(-6, -2, 0), head=(8, 0, 10), jaw=10))
    back = aim(back, 'left', (0, 29, 20), 34)
    go = blow(**_of(has) | dict(at=(.3, -1.5, -3.2), body=(4, -24, 0), torso=(3, -22, 0), head=(4, 0, 0), jaw=30, foot_left=foot(.4, 7.6, 4), foot_right=foot(.9, -4.2, 6, 42)))
    go = aim(go, 'left', (0, 28, 24), 2)
    there = blow(**_of(go) | dict(at=(.3, -1.8, -3.8), body=(5, -28, 0), torso=(4, -26, 0), jaw=40))
    there = aim(there, 'left', (0, 27, 24), 6)
    done = blow(at=(0, -.5, -.9), body=(0, -6, 0), torso=(-7, -6, 0), head=(20, 0, 14), jaw=8, foot_left=foot(.4, 5.0, 8), foot_right=foot(.9, -.6, 22, 8), arm_left=(-58, 8, 0), forearm_left=(-26, 0, 0), hand_left=(22, 0, 0), curl_left=2, spread_left=15, arm_right=(8, 0, -10), forearm_right=(-34, 0, 0), curl_right=30)
    return clip('drive', 2100, [(0, pose(**LOOSE)), (150, reach), (285, has), (420, has), (600, well), (710, well), (800, back), (860, go), (950, there), (1200, there), (1550, done), (2100, pose(**LOOSE))], shake=[(930, 1200, 1.5)], breath=.1, blend=30, late=.15, step=25, planted=True)


def burst():
    """Too many of you, too near. It folds its arms in, and everything there is comes in with them; its head goes down; and at 900 it lets go of it, all ways at once."""
    feet = dict(foot=(1.9, 0, 0, 0, 24))
    draw = dict(feet) | dict(at=(0, -.6, 0), torso=(-2, 0, 0), head=(22, 0, 0), jaw=0, arm_left=(-44, -34, 0), arm_right=(-44, 34, 0), forearm=(-104, 0, 0), curl=86)
    hard = dict(draw) | dict(at=(0, -1.1, 0), torso=(0, 0, 0), head=(30, 0, 0))
    out = dict(feet) | dict(at=(0, .1, .3), body=(-4, 0, 0), torso=(-19, 0, 0), head=(-20, 0, 0), jaw=54, arm=(6, 0, 96), forearm=(-4, 0, 6), hand=(-14, 0, 0), curl=-4, spread=18, twist=-80)
    hold = dict(out) | dict(torso=(-15, 0, 0), head=(-10, 0, 4), jaw=40, arm=(4, 0, 84))
    P_ = lambda d: pose(**LOOSE | d)  # noqa: E731
    return clip('burst', 2200, [(0, pose(**LOOSE)), (260, P_(draw)), (760, P_(hard)), (850, P_(hard)), (920, P_(out)), (1150, P_(out)), (1500, P_(hold)), (2200, pose(**LOOSE))], shake=[(350, 860, 1.6), (900, 1500, 1.8)], breath=.1, blend=60, planted=True)


def again():
    """It is on its knees with its head back. And that turns into a laugh. And it gets up."""
    on = dict(body=(-4, 0, 0), at=(0, -8.6, -1.0), torso=(-18, 0, 0), head=(-34, 0, 0), jaw=46, arm=(10, 0, 30), forearm=(-20, 0, 0), twist=-60, curl=6, spread=16, foot=(1.0, 0, 7.0, 68, 8))
    down = dict(on) | dict(body=(0, 0, 0), torso=(-2, 0, 0), head=(18, 0, 8), jaw=3, arm=(-6, 0, 8), twist=0, curl=40, spread=0)
    out = [(0, pose(**on)), (500, pose(**on)), (900, pose(**down))]
    for i in range(6):
        k = i % 2
        out.append((1150 + 125 * i, pose(**down | dict(torso=(-6 + 5 * k, 0, 0), head=(6 + 6 * k, 0, 18), jaw=26 - 14 * k))))
    one = pose(body=(2, 4, 0), at=(0, -7.0, .2), torso=(-2, 6, 2), head=(14, -8, 10), jaw=10, arm_left=(-26, 0, 6), forearm_left=(-40, 0, 0), arm_right=(4, 0, -12), forearm_right=(-30, 0, 0), curl=26, foot_left=(1.2, 0, -4.0, 0, 12), foot_right=(.9, 0, 3.8, 48, 8))
    up = pose(**LOOSE | dict(torso=(-6, 0, 0), head=(20, 0, 0), jaw=3, arm=(2, 0, 7), curl=40))
    roll = pose(**LOOSE | dict(torso=(-9, 0, -3), head=(10, 0, -24), jaw=12, arm=(8, 0, 12), curl=70))
    out += [(2150, one), (2350, one), (2900, up), (3350, roll), (4000, up)]
    return clip('again', 4000, out, breath=.3, blend=60)


def flung():
    """Bent round the blow, arms and legs left behind it; two walls; and then flat."""
    fold = pose(body=(24, 0, 0), at=(0, 1.0, 3), torso=(40, 0, 0), head=(26, 0, 0), jaw=54, arm=(-94, 0, 14), forearm=(-12, 0, 0), curl=6, spread=14, foot=(.6, 8.5, -9.0, 34, 0))
    more = pose(body=(16, 8, 10), at=(0, .6, 3), torso=(46, 6, 6), head=(32, 0, -8), jaw=44, arm=(-104, 0, 24), forearm=(-6, 0, 0), curl=10, spread=12, foot=(1.6, 7.4, -10.0, 40, 0))
    lie = pose(body=(-82, 0, 5), at=(0, -15.8, 0), torso=(-4, 0, 4), head=(-6, 8, 18), jaw=26, arm_left=(-18, 0, 84), arm_right=(-10, 0, -58), forearm_left=(-20, 0, 0), forearm_right=(-34, 0, 0), curl=26, foot_left=(2.6, .6, -14.2, -60, 20), foot_right=(1.0, 0, -11.0, -6, 10))
    jolt = {k: list(v) for k, v in lie.items()}
    jolt['at'], jolt['body'], jolt['head'] = [0, -14.0, 0], [-76, 0, 5], [20, 4, 10]
    return clip('flung', 4000, [(0, fold), (550, more), (1000, fold), (1120, lie), (1260, jolt), (1420, lie), (4000, lie)], breath=.5, blend=20, drum=8), lie


def rise(lie):
    """One elbow, one knee, a hand on it; up, all the way, and it rolls its neck, and looks down at him from there. It isn't playing any more."""
    sit = pose(body=(-38, 0, 8), at=(0, -13.7, 1.0), torso=(30, 10, 6), head=(6, -6, 12), jaw=12, arm_left=(36, 0, 22), forearm_left=(-20, 0, 0), arm_right=(-30, 0, -16), forearm_right=(-40, 0, 0), curl=20, foot_left=(1.8, 0, -8.6, -4, 16), foot_right=(1.2, 0, -6.4, -4, 12))
    kneel = pose(body=(6, 6, 0), at=(0, -8.0, .4), torso=(8, 6, 4), head=(-4, -8, 8), jaw=16, arm_left=(-30, 0, 6), forearm_left=(-44, 0, 0), arm_right=(4, 0, -12), forearm_right=(-30, 0, 0), curl=26, foot_left=(1.2, 0, -4.6, 0, 12), foot_right=(.9, 0, 3.6, 46, 8))
    up = pose(**LOOSE | dict(torso=(0, 0, 4), head=(14, 0, 22), jaw=6, at=(.3, -.1, 0), foot=(1.4, 0, 0, 0, 14)))
    roll = pose(**LOOSE | dict(torso=(-8, 0, -4), head=(-4, 0, -26), jaw=10, at=(-.3, -.1, 0), arm=(10, 0, 14), curl=60, foot=(1.4, 0, 0, 0, 14)))
    angry = pose(**SCREAM | dict(body=(-2, 0, 0), torso=(-13, 0, 0), head=(14, 0, 0), jaw=44, arm=(8, 0, 24), forearm=(-24, 0, 0), twist=0, curl=40, spread=10, at=(0, -.1, .2), foot=(1.2, 0, 0, 0, 18)))
    return clip('rise', 4000, [(0, lie), (700, sit), (1000, sit), (1600, kneel), (1850, kneel), (2450, up), (2950, roll), (3350, angry), (4000, angry)], shake=[(3250, 4000, 1.5)], blend=60)


def build():
    f, lie = flung()
    return {'idle': idle(), 'taunt': taunt(), 'blast': blast(), 'walk': gait(1850, 12.5, 2.4, -4, 19, .35), 'back': gait(1500, 5.5, 1.4, -3, 9, .2, back=True), 'arrive': arrive(), 'rear': rear(), 'doubt': doubt(), 'swipe': swipe(), 'seize': seize(), 'slip_left': slip(1), 'slip_right': slip(-1), 'slip_back': slip_back(), 'wag': wag(), 'beckon': beckon(), 'poke': poke(), 'stop': stop(), 'jab': jab(), 'swat': swat(), 'catch': catch(), 'peer': peer(), 'reel': reel(), 'turn': turn(), 'kneel': kneel(), 'laugh': laugh(), 'sever': sever(), 'punch': punch(), 'pour': pour(), 'drive': drive(), 'burst': burst(), 'again': again(), 'pulled': pulled(), 'flung': f, 'rise': rise(lie)}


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
