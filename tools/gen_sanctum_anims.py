#!/usr/bin/env python3
"""The body clips of the sanctums' scenes (docs/SANCTUMS_PROMPT.md). Run: python3 tools/gen_sanctum_anims.py

As in gen_first_death_anims.py: a pose is angles, thighs forward are x-, shins bend x+, and the height of the hips is worked out
from the legs so that the standing foot is on the ground in every key."""
import json
import math
import os

import numpy as np

from sword_ik import fk, hand_frame, to_author

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../src/main/resources/assets/jjk/animations/sanctum')
WHO = 'tools/gen_sanctum_anims.py'
IO, OE, IE, LIN = 'EASE_IN_OUT', 'EASE_OUT', 'EASE_IN', 'LINEAR'


def pose(head=(0, 0, 0), chest=(0, 0, 0), hips=(0, 0, 0), ra=(0, 0, 6), rf=0, la=(0, 0, -6), lf=0, rl=(-3, 0, 3), rs=4, ll=(4, 0, -3), ls=3,
         x=0, z=0, up=0, rh=(0, 0, 0), lh=(0, 0, 0), toe=(0, 0)):
    def drop(t, s, spread):
        return 12 - (6 * math.cos(math.radians(t)) + 6 * math.cos(math.radians(t + s))) * math.cos(math.radians(spread))
    y = -min(drop(rl[0], rs, rl[2]), drop(ll[0], ls, ll[2])) + up
    b = {'head': head, 'chest': chest, 'hips': hips, 'rightArm': ra, 'rightForearm': (rf, 0, 0), 'rightHand': rh, 'leftArm': la,
         'leftForearm': (lf, 0, 0), 'leftHand': lh, 'rightThigh': rl, 'rightShin': (rs, 0, 0), 'rightFoot': (-(rl[0] + rs) * 0.9 + toe[0], 0, 0),
         'leftThigh': ll, 'leftShin': (ls, 0, 0), 'leftFoot': (-(ll[0] + ls) * 0.9 + toe[1], 0, 0)}
    out = {k: {'rot': [round(float(a), 2) for a in v]} for k, v in b.items()}
    out['root'] = {'pos': [round(float(x), 2), round(y, 2), round(float(z), 2)]}
    return out


def clip(name, duration, keys, **more):
    d = {'name': name, 'duration': duration, 'blendIn': 260, 'blendOut': 200, 'priority': 'SPECIAL', 'authored': WHO}
    d.update(more)
    d['keys'] = [{'t': t, 'bones': {k: dict(v, ease=e) for k, v in p.items()}} for t, p, e in keys]
    os.makedirs(OUT, exist_ok=True)
    with open(os.path.join(OUT, name + '.json'), 'w') as f:
        json.dump(d, f, separators=(',', ':'))
        f.write('\n')


def loop(name, ms, keys, **more):
    clip(name, ms, keys, loop=True, loopStart=0, loopEnd=ms, **more)


def mix(base, **k):
    return pose(**dict(base, **k))


def stride(k, reach=1.0):
    """One leg at k of its cycle (0 = its heel lands): straight and carried back, then folded and swung through."""
    if k < 0.55:
        u = k / 0.55
        return (-25 + 46 * u) * reach, 4 + 5 * math.sin(math.pi * u) + 9 * max(0, u - 0.7) / 0.3
    u = (k - 0.55) / 0.45
    e = u * u * (3 - 2 * u)
    return (21 - 46 * e) * reach, 13 * (1 - u) + 42 * math.sin(math.pi * min(1, u * 1.05)) * (1 - 0.25 * u) + 4 * u


def walk(name, ms, reach=1.0, lean=2.0, swing=18.0, head=-2.0, look=0.0, tilt=0.0, **arms):
    keys = []
    for i in range(17):
        k = i / 16
        (rt, rs), (lt, ls) = stride(k, reach), stride((k + 0.5) % 1, reach)
        sway, turn = math.sin(2 * math.pi * k), math.cos(2 * math.pi * k)
        a = dict(ra=(swing * turn, 0, 6), rf=-14 - 6 * max(0, -turn), la=(-swing * turn, 0, -6), lf=-14 - 6 * max(0, turn))
        a.update(arms)
        keys.append((round(ms * k), pose(head=(head - 0.8 * math.cos(4 * math.pi * k), look + 3 * turn, tilt), chest=(lean + math.cos(4 * math.pi * k), -5 * turn, 1.1 * sway),
                                         hips=(0, 4 * turn, -1.4 * sway), rl=(rt, 0, 3), rs=rs, ll=(lt, 0, -3), ls=ls, x=0.5 * sway, **a), LIN))
    loop(name, ms, keys, blendIn=160)


# ------------------------------------------------------------------ "What's In It": you
walk('room_walk', 1050, reach=0.78, lean=3, swing=13, head=-1)

# At the table: both hands on its edge, weight on them, looking at what lies there.
table = dict(chest=(17, 0, 0), hips=(3, 0, 0), head=(14, 0, 0), ra=(-44, -6, 9), rf=-20, la=(-44, 6, -9), lf=-20, rh=(-30, 0, 0), lh=(-30, 0, 0), rl=(-6, 0, 4), rs=8, ll=(9, 0, -4), ls=5)
clip('room_lean', 6300, [
    (0, pose(ra=(8, 0, 6), rf=-14, la=(-8, 0, -6), lf=-14), LIN),
    (420, mix(table, chest=(10, 0, 0), ra=(-38, -6, 9), la=(-26, 6, -9), rf=-26, lf=-34), IO),
    (760, pose(**table), OE),
    (1700, mix(table, head=(4, 34, 2), chest=(15, 6, 0)), IO),        # to the one who tells it
    (3000, mix(table, head=(5, 32, 4), chest=(16, 6, 1)), IO),
    (3700, mix(table, head=(18, 0, 0), chest=(19, 0, 0)), IO),        # it again
    (4700, mix(table, head=(17, -2, -3), chest=(18, 0, 0)), IO),
    (5500, mix(table, head=(2, -32, -3), chest=(15, -5, 0)), IO),     # to the other
    (6300, mix(table, head=(16, 0, 0), chest=(18, 0, 0)), IO)], hold=True)

# The paper. Each layer: find the edge, work it loose with the left while the right steadies, draw it off, lay it by.
work = dict(chest=(22, 0, 0), hips=(4, 0, 0), head=(20, 0, 0), ra=(-52, -20, 2), rf=-38, la=(-52, 20, -2), lf=-38, rh=(-12, 0, 0), lh=(-12, 0, 0), rl=(-6, 0, 4), rs=9, ll=(9, 0, -4), ls=6)
LAYERS, PEEL = (262, 318, 372, 424, 470), 210
keys = [(0, mix(table, head=(16, 0, 0), chest=(18, 0, 0)), LIN), (420, pose(**work), IO), (820, mix(work, la=(-56, 24, -2), lf=-30, lh=(-26, 0, 0), chest=(23, 2, 0)), IO)]
at = 820
for i, l in enumerate(LAYERS):
    t, s = (l - PEEL) * 50, 1 if i % 2 == 0 else -1
    near, far = ('l', 'r') if s > 0 else ('r', 'l')
    side = lambda k, v: {k + 'a': v}
    m = 1 if near == 'l' else -1
    loosen = {near + 'a': (-58, 24 * m, -3 * m), near + 'f': -30, near + 'h': (-34, 0, 12 * m), far + 'a': (-50, -17 * m, 3 * m), far + 'f': -40}
    pull = {near + 'a': (-54, 2 * m, -16 * m), near + 'f': -44, near + 'h': (8, 0, 20 * m), far + 'a': (-49, -18 * m, 3 * m), far + 'f': -41}
    lay = {near + 'a': (-40, -24 * m, -30 * m), near + 'f': -22, near + 'h': (-10, 0, 10 * m), far + 'a': (-52, -20 * m, 2 * m), far + 'f': -38}
    a = at + (t - at) * 0.45
    keys += [(round(a), mix(work, head=(22, 2 * m, 3 * m), chest=(23, 3 * m, 0), **loosen), IO),
             (round(t - 330), mix(work, head=(23, 4 * m, 2 * m), chest=(24, 2 * m, 0), **dict(loosen, **{near + 'f': -36})), IO),
             (t, mix(work, head=(20, 6 * m, 2 * m), chest=(20, 7 * m, 0), **pull), IE if i < 4 else IO)]
    if i < 4:
        keys += [(t + 420, mix(work, head=(18, 12 * m, 0), chest=(20, 10 * m, 0), **lay), IO), (t + 760, mix(work, head=(21, 0, 0)), IO)]
        at = t + 760
clip('room_unwrap', (470 - PEEL) * 50 + 200, keys + [((470 - PEEL) * 50 + 200, mix(work, head=(17, 0, 0), chest=(17, 0, 0), la=(-46, 4, -18), lf=-46), OE)], hold=True)

# It is open: the hands come away from it before the rest of you does.
back = dict(chest=(-5, 0, 0), hips=(-2, 0, 0), head=(17, 0, 0), ra=(-34, -4, 16), rf=-74, la=(-34, 4, -16), lf=-74, rh=(-30, 0, 0), lh=(-30, 0, 0), rl=(-9, 0, 4), rs=9, ll=(12, 0, -4), ls=8)
clip('room_start', 5000, [
    (0, mix(work, head=(17, 0, 0), chest=(17, 0, 0)), LIN), (200, pose(**dict(back, z=-1.6)), OE), (900, mix(back, z=-1.4, chest=(-2, 0, 0), ra=(-26, -4, 14), la=(-26, 4, -14), rf=-60, lf=-60), IO),
    (2300, mix(back, z=-1, chest=(3, 0, 0), head=(19, 0, 0), ra=(-14, -2, 10), la=(-14, 2, -10), rf=-34, lf=-34), IO),
    (3400, mix(back, z=-0.6, chest=(7, 0, 0), head=(20, 0, 3), ra=(-10, 0, 9), la=(-12, 2, -10), rf=-28, lf=-30), IO),
    (5000, mix(back, z=0, chest=(12, 0, 0), head=(20, 0, 3), ra=(-30, -8, 8), la=(-12, 2, -10), rf=-34, lf=-30), IO)], hold=True, blendIn=80)

# Two fingers and a thumb, by its very end; up into the light.
show = dict(chest=(4, -5, 0), hips=(0, -2, 0), head=(9, -4, 4), ra=(-34, -20, 3), rf=-64, rh=(-8, 0, 0), la=(-10, 2, -9), lf=-24, rl=(-5, 0, 4), rs=6, ll=(8, 0, -4), ls=5)
clip('room_pick', 1900, [
    (0, mix(back, chest=(12, 0, 0), head=(20, 0, 3), ra=(-30, -8, 8), rf=-34, la=(-12, 2, -10), lf=-30), LIN),
    (480, mix(work, chest=(25, -4, 0), head=(20, 2, 0), ra=(-60, -26, 0), rf=-26, rh=(-20, 0, 0), la=(-30, 8, -12), lf=-30), IO),
    (760, mix(work, chest=(26, -4, 0), head=(20, 2, 0), ra=(-61, -26, 0), rf=-27, rh=(-26, 0, 0), la=(-30, 8, -12), lf=-30), IO),
    (1400, mix(show, chest=(9, -5, 0), ra=(-34, -22, 3), rf=-56), IO), (1900, pose(**show), IO)], hold=True, blendIn=100)
clip('room_turn_it', 9000, [
    (0, pose(**show), LIN), (700, mix(show, rh=(-8, 50, 0), head=(9, -6, 8)), IO), (1500, mix(show, rh=(-10, -44, 0), head=(10, -2, -5), ra=(-36, -20, 3), rf=-68), IO),
    (2400, mix(show, rh=(-4, 12, 0), head=(8, -4, 4), ra=(-39, -21, 3), rf=-72), IO), (3200, mix(show, rh=(-4, 14, 0), head=(2, -34, 3), ra=(-35, -20, 3)), IO),   # "disgusting"
    (4300, mix(show, rh=(-4, 14, 0), head=(3, -30, 1)), IO), (5000, mix(show, head=(2, 6, 0), rh=(-4, 10, 0)), IO), (9000, mix(show, head=(4, 4, 0), rh=(-4, 8, 0), chest=(5, -5, 0)), IO)], hold=True)
# "No. Wait." The other hand up, flat, between them and it.
clip('room_no', 9000, [
    (0, mix(show, head=(3, 4, 0), rh=(-4, 10, 0)), LIN), (260, mix(show, head=(-2, 10, 0), chest=(0, 10, 0), ra=(-20, -26, 6), rf=-80, la=(-66, 6, -10), lf=-40, lh=(-52, 0, 0)), OE),
    (700, mix(show, head=(-1, 12, 2), chest=(1, 9, 0), ra=(-20, -26, 6), rf=-80, la=(-62, 6, -11), lf=-48, lh=(-50, 0, 0)), IO),
    (1600, mix(show, head=(0, -28, 2), chest=(1, 2, 0), ra=(-22, -24, 6), rf=-78, la=(-56, 4, -13), lf=-50, lh=(-46, 0, 0)), IO),
    (2500, mix(show, head=(8, -4, 4), la=(-20, 2, -10), lf=-34), IO), (4200, mix(show, head=(-22, 2, 0), chest=(0, 0, 0), la=(-12, 2, -9), lf=-24), IO),   # up at the lamp
    (5600, mix(show, head=(-20, 3, 2), chest=(0, 0, 0)), IO), (6500, mix(show, head=(11, -4, 3)), IO), (9000, mix(show, head=(13, -5, 2), chest=(6, -5, 0)), IO)], hold=True, blendIn=120)
# Nobody speaks. You cannot look away from it; it is a long way down.
clip('room_hold', 11000, [
    (0, mix(show, head=(13, -5, 2), chest=(6, -5, 0)), LIN), (3000, mix(show, head=(14, -6, 0), chest=(7, -6, 0), ra=(-38, -21, 3), rf=-70), IO),
    (6000, mix(show, head=(15, -7, -2), chest=(8, -6, 0), ra=(-41, -22, 2), rf=-74), IO), (11000, mix(show, head=(17, -8, -3), chest=(10, -7, 0), ra=(-44, -23, 2), rf=-76), IO)], hold=True, blendIn=400)
# The light is back, and there is nobody.
clip('room_alone', 2700, [
    (0, mix(show, head=(17, -8, -3), chest=(10, -7, 0), ra=(-44, -23, 2), rf=-76), LIN), (800, mix(show, head=(12, -8, 0), chest=(8, -6, 0)), IO),
    (1150, mix(show, head=(-3, 44, 0), chest=(2, 14, 0), ra=(-28, -18, 6), rf=-72), OE), (1600, mix(show, head=(-3, 46, 2), chest=(2, 14, 0), ra=(-28, -18, 6), rf=-72), IO),
    (1950, mix(show, head=(-3, -50, 0), chest=(2, -16, 0), ra=(-28, -18, 6), rf=-72), IO), (2250, mix(show, head=(-3, -50, 0), chest=(2, -16, 0), ra=(-28, -18, 6), rf=-72), IO),
    (2700, mix(show, head=(10, -4, 3), chest=(3, -5, 0)), IO)], hold=True, blendIn=60)


# ------------------------------------------------------------------ the three of them
easy = dict(chest=(4, 0, 0), head=(12, 0, 0), ra=(-4, 0, 7), rf=-12, la=(-2, 0, -7), lf=-10, rl=(-5, 0, 5), rs=5, ll=(6, 0, -5), ls=4)
folded = dict(ra=(-34, -34, 4), rf=-82, la=(-38, 36, -4), lf=-78, rh=(0, 0, 0))
props = dict(chest=(15, 0, 0), head=(12, 0, 0), ra=(-40, -4, 12), rf=-22, la=(-40, 4, -12), lf=-22, rh=(-30, 0, 0), lh=(-30, 0, 0), rl=(-6, 0, 5), rs=8, ll=(9, 0, -5), ls=5)
loop('stu_watch', 4200, [(0, pose(**easy), LIN), (1500, mix(easy, chest=(5.5, 2, 0), head=(13, 3, 2)), IO), (2900, mix(easy, chest=(4.5, -1, 1), head=(11, -5, 0), rl=(-4, 0, 5), ll=(7, 0, -5)), IO), (4200, pose(**easy), IO)])
loop('stu_fold', 4600, [(0, pose(**dict(easy, **folded)), LIN), (1700, mix(dict(easy, **folded), chest=(2, 3, 1), head=(10, 4, 3)), IO), (3200, mix(dict(easy, **folded), chest=(5, -2, 0), head=(14, -3, 0)), IO), (4600, pose(**dict(easy, **folded)), IO)])
loop('stu_lean', 4400, [(0, pose(**props), LIN), (1500, mix(props, chest=(18, 2, 0), head=(14, 2, 3)), IO), (3000, mix(props, chest=(17, -2, 0), head=(15, -4, -2)), IO), (4400, pose(**props), IO)])
# How it was found: under everything, at the very bottom; so big.
clip('stu_tell', 6200, [
    (0, pose(**easy), LIN), (350, mix(easy, head=(0, -12, 3), chest=(2, -8, 0), ra=(-40, -14, 14), rf=-52, rh=(0, 40, 0)), OE), (900, mix(easy, head=(2, -14, 0), chest=(6, -8, 0), ra=(-26, -10, 16), rf=-20, rh=(-20, 40, 0)), IO),
    (1250, mix(easy, head=(6, -10, 2), chest=(12, -6, 0), ra=(-22, -10, 12), rf=-14, la=(-20, 10, -12), lf=-14), IO), (1900, mix(easy, head=(0, -14, 4), chest=(3, -6, 0), ra=(-46, 2, 16), rf=-50, la=(-46, -2, -16), lf=-50), IO),
    (2300, mix(easy, head=(1, -12, 3), chest=(4, -6, 0), ra=(-44, -8, 12), rf=-54, la=(-44, 8, -12), lf=-54), IO), (3000, mix(easy, head=(12, 0, 2), chest=(9, 0, 0), ra=(-52, -10, 6), rf=-18, rh=(10, 0, 0), la=(-10, 0, -8), lf=-16), IO),   # points at it
    (3800, mix(easy, head=(4, 14, 5), chest=(8, 2, 0), ra=(-46, -10, 7), rf=-26, la=(-10, 0, -8), lf=-16), IO), (4600, mix(easy, head=(2, 16, 7), chest=(4, 4, 0), ra=(-24, 0, 14), rf=-60, rh=(0, 60, 0)), IO),
    (6200, pose(**props), IO)], hold=True)
# Laughs, because the other thing would be worse.
clip('stu_laugh', 3000, [
    (0, pose(**easy), LIN), (220, mix(easy, head=(-12, 6, 3), chest=(-6, 4, 0), ra=(-30, 0, 14), rf=-60), OE), (420, mix(easy, head=(-4, 6, 4), chest=(3, 4, 0), ra=(-34, 0, 14), rf=-66), IO), (600, mix(easy, head=(-11, 7, 4), chest=(-4, 4, 0), ra=(-32, 0, 14), rf=-62), IO),
    (800, mix(easy, head=(-3, 7, 5), chest=(4, 4, 0), ra=(-34, 0, 14), rf=-66), IO), (1000, mix(easy, head=(-7, 8, 4), chest=(0, 4, 0), ra=(-36, 0, 14), rf=-70), IO),
    (1500, mix(easy, head=(3, 10, 3), chest=(3, 4, 0), ra=(-128, -26, 12), rf=-104, rh=(-10, 0, 0)), IO), (2200, mix(easy, head=(6, 6, 0), chest=(4, 2, 0), ra=(-126, -28, 12), rf=-108), IO),   # rubs his neck
    (3000, pose(**easy), IO)], hold=True, blendIn=120)
# It is a finger. Back from the table, a hand to the mouth or up before them, and then, in spite of it, closer again.
clip('stu_recoil', 5000, [
    (0, pose(**props), LIN), (190, mix(easy, z=-3.5, head=(4, 6, 0), chest=(-12, 8, 0), ra=(-52, -8, 14), rf=-82, rh=(-40, 0, 0), la=(-46, 8, -16), lf=-78, lh=(-40, 0, 0), rl=(-16, 0, 5), rs=12, ll=(16, 0, -5), ls=12), OE),
    (700, mix(easy, z=-3.6, head=(8, 8, 2), chest=(-9, 8, 0), ra=(-46, -10, 12), rf=-88, la=(-38, 8, -14), lf=-70, rl=(-15, 0, 5), rs=12, ll=(15, 0, -5), ls=11), IO),
    (1900, mix(easy, z=-2.6, head=(12, 4, 3), chest=(-2, 4, 0), ra=(-30, -12, 8), rf=-90, la=(-14, 4, -10), lf=-30, rl=(-10, 0, 5), rs=9, ll=(11, 0, -5), ls=8), IO),
    (3500, mix(easy, z=-1.2, head=(15, 2, 3), chest=(6, 2, 0), ra=(-14, -4, 8), rf=-40, la=(-8, 2, -8), lf=-20), IO), (5000, mix(easy, z=-1, head=(14, 2, 2), chest=(5, 2, 0)), IO)], hold=True, blendIn=60)
clip('stu_mouth', 5000, [
    (0, pose(**props), LIN), (210, mix(easy, z=-3, head=(2, -8, 0), chest=(-10, -10, 0), ra=(-104, -34, 6), rf=-112, rh=(-10, 0, 0), la=(-20, 6, -12), lf=-50, rl=(-14, 0, 5), rs=11, ll=(15, 0, -5), ls=11), OE),
    (1400, mix(easy, z=-2.8, head=(8, -8, 3), chest=(-5, -8, 0), ra=(-104, -34, 6), rf=-114, la=(-24, 20, -8), lf=-76, rl=(-12, 0, 5), rs=10, ll=(13, 0, -5), ls=9), IO),
    (3300, mix(easy, z=-1.5, head=(14, -4, 4), chest=(4, -4, 0), ra=(-96, -34, 6), rf=-116, la=(-26, 22, -8), lf=-78), IO), (5000, mix(easy, z=-1.2, head=(14, -2, 3), chest=(5, -2, 0), ra=(-30, -26, 6), rf=-84, la=(-28, 26, -8), lf=-80), IO)], hold=True, blendIn=60)
# "That's disgusting." Turned half away from it, and still looking.
clip('stu_disgust', 2600, [
    (0, pose(**easy), LIN), (260, mix(easy, head=(6, 22, 8), chest=(-6, -16, 0), ra=(-42, -6, 18), rf=-70, rh=(-50, 0, 0)), OE), (800, mix(easy, head=(8, 24, 9), chest=(-4, -18, 0), ra=(-36, -4, 18), rf=-62, rh=(20, 0, 0)), IO),
    (1100, mix(easy, head=(6, 24, 8), chest=(-5, -18, 0), ra=(-42, -4, 18), rf=-66, rh=(-46, 0, 0)), IO), (1900, mix(easy, head=(2, 8, 4), chest=(-2, -10, 0), ra=(-14, 0, 12), rf=-30), IO), (2600, mix(easy, head=(10, 8, 3), chest=(1, -8, 0)), IO)], hold=True, blendIn=120)
# "Throw it away." At it; then at the door.
clip('stu_away', 2600, [
    (0, pose(**dict(easy, **folded)), LIN), (260, mix(easy, head=(6, 0, 0), chest=(8, 8, 0), ra=(-70, -8, 4), rf=-12, rh=(8, 0, 0)), OE), (700, mix(easy, head=(4, 2, -2), chest=(9, 8, 0), ra=(-68, -8, 4), rf=-16), IO),
    (1050, mix(easy, head=(-2, 0, 0), chest=(2, 14, 0), ra=(-74, 38, 22), rf=-14, rh=(0, 0, 0)), IO), (1600, mix(easy, head=(-2, -2, 0), chest=(2, 14, 0), ra=(-70, 40, 22), rf=-18), IO), (2600, pose(**dict(easy, **folded)), IO)], hold=True, blendIn=120)
# Something is in the room. Over one shoulder; the ceiling; each other; it.
clip('stu_uneasy', 9000, [
    (0, pose(**easy), LIN), (900, mix(easy, head=(-8, 46, 0), chest=(0, 16, 0), ra=(-16, 0, 9), rf=-34), IO), (2100, mix(easy, head=(-9, 48, 2), chest=(0, 17, 0), ra=(-18, 0, 9), rf=-38), IO),
    (2900, mix(easy, head=(6, 0, 0), chest=(4, 0, 0), ra=(-26, -24, 6), rf=-70, la=(-24, 24, -6), lf=-66), IO), (4600, mix(easy, head=(8, -20, 3), chest=(4, -4, 0), ra=(-28, -28, 6), rf=-76, la=(-26, 28, -6), lf=-72), IO),
    (5600, mix(easy, head=(-18, -8, 0), chest=(0, -4, 0), ra=(-28, -28, 6), rf=-76, la=(-26, 28, -6), lf=-72), IO), (6900, mix(easy, head=(14, 0, 0), chest=(7, 0, 0), ra=(-30, -30, 6), rf=-80, la=(-28, 30, -6), lf=-76), IO),
    (9000, mix(easy, head=(16, 0, 2), chest=(9, 0, 0), ra=(-32, -32, 6), rf=-84, la=(-30, 32, -6), lf=-80), IO)], hold=True, blendIn=300)
clip('stu_uneasy_b', 9000, [
    (0, pose(**dict(easy, **folded)), LIN), (1300, mix(dict(easy, **folded), head=(-20, 6, 0), chest=(-1, 0, 0)), IO), (2600, mix(dict(easy, **folded), head=(-19, 10, 2), chest=(-1, 0, 0)), IO), (3500, mix(dict(easy, **folded), head=(4, 26, 0), chest=(3, 4, 0)), IO),
    (5000, mix(dict(easy, **folded), head=(4, 28, 2), chest=(3, 4, 0)), IO), (6000, mix(dict(easy, **folded), head=(2, -44, 0), chest=(2, -14, 0)), IO), (7200, mix(dict(easy, **folded), head=(2, -46, 0), chest=(2, -14, 0)), IO), (9000, mix(dict(easy, **folded), head=(16, 0, 0), chest=(8, 0, 0)), IO)], hold=True, blendIn=300)
# ================================================================== "The Evening Line": you
stand = dict(chest=(2, 0, 0), head=(2, 0, 0), ra=(-2, 0, 6), rf=-10, la=(2, 0, -6), lf=-9, rl=(-4, 0, 4), rs=5, ll=(5, 0, -4), ls=4)

# The end of another long day: slow, the head down, the arms just hanging.
walk('line_trudge', 860, reach=0.86, lean=9, swing=8, head=17)
walk('line_stroll', 600, reach=0.98, lean=1, swing=16, head=-3)
# Hand in hand up to the train: his left, her right.
walk('line_lead', 760, reach=0.95, lean=1, swing=10, head=-2, la=(-8, 0, -20), lf=-8)
walk('line_led', 760, reach=0.95, lean=1, swing=10, head=-2, ra=(-8, 0, 20), rf=-8)
walk('line_walk', 500, reach=1.0, lean=4, swing=20, head=0)

# On the train, holding on to a strap, going with every sway of it.
strap = dict(chest=(3, -4, 2), hips=(0, 0, 1), head=(12, 6, -3), ra=(-158, -8, 8), rf=-22, rh=(0, 0, 0), la=(4, 0, -6), lf=-14, rl=(-6, 0, 7), rs=6, ll=(7, 0, -7), ls=5)
loop('line_strap', 3600, [
    (0, pose(**strap), LIN), (900, mix(strap, chest=(4, -3, 4), hips=(0, 0, 2.5), head=(13, 4, -5), ra=(-157, -8, 5), x=0.5, rs=9), IO),
    (1800, mix(strap, chest=(3, -5, 0), head=(10, 12, -1), ra=(-159, -8, 9)), IO), (2700, mix(strap, chest=(2, -4, -1.5), hips=(0, 0, -1), head=(12, 8, -1), ra=(-160, -8, 12), x=-0.5, ls=8), IO), (3600, pose(**strap), IO)])

# Tonight. A breath, the shoulders, and off you go; and then the whole train gets up.
w1, w2 = dict(rl=(-24, 0, 3), rs=6, ll=(20, 0, -3), ls=16), dict(rl=(20, 0, 3), rs=16, ll=(-24, 0, -3), ls=6)
clip('line_brave', 1700, [
    (0, mix(strap, ra=(-60, -6, 8), rf=-30), LIN), (200, mix(stand, chest=(-4, 0, 0), head=(-4, 0, 0), ra=(-6, 0, 8), rf=-14, up=0.3), OE), (450, mix(stand, chest=(3, 2, 0), ra=(12, 0, 6), la=(-14, 0, -6), **w1), IO),
    (850, mix(stand, chest=(3, -2, 0), ra=(-14, 0, 6), la=(12, 0, -6), **w2), LIN), (1250, mix(stand, chest=(3, 2, 0), ra=(-22, -4, 8), rf=-34, la=(-8, 0, -6), **w1), LIN), (1700, mix(stand, head=(0, 0, 0), ra=(-26, -8, 8), rf=-40), OE)], hold=True, blendIn=140)
# Shouldered one way and the other, up on the toes to see over them. Then the seat, and nobody in it.
clip('line_lost', 3700, [
    (0, mix(stand, head=(0, 0, 0), ra=(-26, -8, 8), rf=-40), LIN), (350, mix(stand, x=0.8, chest=(-3, 14, -4), head=(-4, -10, 4), ra=(-38, -18, 14), rf=-70, la=(-30, 14, -14), lf=-62, rl=(-10, 0, 6), rs=8, ll=(12, 0, -6), ls=9), OE),
    (800, mix(stand, up=1.1, chest=(-2, 4, 2), head=(-12, 8, 0), ra=(-34, -14, 12), rf=-64, la=(-34, 14, -12), lf=-64, toe=(20, 20)), IO), (1200, mix(stand, x=-0.8, chest=(-2, -16, 4), head=(-6, 18, -3), ra=(-30, -14, 14), rf=-62, la=(-40, 18, -14), lf=-70, rl=(-10, 0, 6), rs=8, ll=(12, 0, -6), ls=9), IO),
    (1650, mix(stand, up=1.2, chest=(-2, 0, -1), head=(-13, 4, 0), ra=(-32, -12, 12), rf=-58, la=(-30, 12, -12), lf=-56, toe=(22, 22)), IO), (2150, mix(stand, chest=(4, 0, 0), head=(4, 6, 0), ra=(-20, -6, 8), rf=-34, la=(-16, 4, -8), lf=-28), IO),
    (2900, mix(stand, chest=(9, 0, 0), head=(16, 4, 3), ra=(-4, 0, 5), rf=-10, la=(-2, 0, -5), lf=-8), IO), (3700, mix(stand, chest=(11, 0, 0), head=(20, 2, 3), ra=(0, 0, 4), rf=-8, la=(0, 0, -4), lf=-7), IO)], hold=True, blendIn=100)

# Waiting on a platform. (The weight goes from one leg to the other.)
loop('line_wait', 5200, [
    (0, pose(**stand), LIN), (1300, mix(stand, x=0.4, hips=(0, 0, 2), chest=(1, 3, -1), head=(-2, -8, 0)), IO), (2300, mix(stand, x=0.4, hips=(0, 0, 2), chest=(1, 4, -1), head=(4, -4, 2)), IO),
    (3500, mix(stand, x=-0.4, hips=(0, 0, -2), chest=(3, -3, 1), head=(0, 6, 0)), IO), (5200, pose(**stand), IO)])
# "Morning." Caught looking: a small, quick bow.
clip('line_bow', 1800, [
    (0, pose(**stand), LIN), (200, mix(stand, chest=(-5, 0, 0), head=(-6, 0, 0), ra=(-14, 0, 9), rf=-24), OE), (560, mix(stand, chest=(19, 0, 0), hips=(8, 0, 0), head=(14, 0, 0), ra=(-10, 0, 5), rf=-8, la=(-10, 0, -5), lf=-8, z=0.8), IO),
    (800, mix(stand, chest=(20, 0, 0), hips=(8, 0, 0), head=(13, 0, 0), ra=(-10, 0, 5), rf=-8, la=(-10, 0, -5), lf=-8, z=0.8), IO), (1250, mix(stand, head=(-3, 0, 4), chest=(0, 0, 0)), IO),
    (1800, mix(stand, head=(0, 0, 5), chest=(1, 0, 0), ra=(-118, -26, 16), rf=-112), IO)], hold=True, blendIn=100)

# Across the platform, a whole arm of it.
wave = dict(chest=(-3, 0, -3), head=(-5, 0, 3), ra=(-150, 0, 22), rf=-24, la=(2, 0, -7), lf=-10, rl=(-5, 0, 4), rs=4, ll=(5, 0, -4), ls=4)
loop('line_wave', 800, [(0, mix(wave, ra=(-152, 0, 8), rf=-14), LIN), (400, mix(wave, ra=(-148, 0, 40), rf=-34, up=0.25), IO), (800, mix(wave, ra=(-152, 0, 8), rf=-14), IO)], blendIn=180)

# Talking, with the hands in it.
loop('line_talk', 3400, [
    (0, mix(stand, head=(0, 0, 3)), LIN), (420, mix(stand, head=(-3, 4, 5), chest=(4, 4, 0), ra=(-44, -6, 12), rf=-54, rh=(0, 50, 0)), IO), (900, mix(stand, head=(4, 2, 0), chest=(5, 2, 0), ra=(-34, -10, 14), rf=-42, rh=(0, 60, 0)), IO),
    (1400, mix(stand, head=(-7, -3, -3), chest=(-3, 0, 0), ra=(-16, -4, 8), rf=-30, la=(-10, 4, -8), lf=-26), IO), (2000, mix(stand, head=(3, -2, 4), chest=(4, -4, 0), la=(-42, 8, -12), lf=-52, lh=(0, -50, 0), ra=(-10, 0, 7), rf=-18), IO),
    (2700, mix(stand, head=(-2, 2, 6), chest=(1, 0, 0), la=(-14, 4, -8), lf=-24), IO), (3400, mix(stand, head=(0, 0, 3)), IO)])

# On the bench, hands between the knees; the one beside you is on your left.
seat = dict(chest=(9, 0, 0), hips=(0, 0, 0), head=(4, 0, 0), ra=(-34, -12, 4), rf=-22, la=(-34, 12, -4), lf=-22, rl=(-72, 0, 5), rs=68, ll=(-70, 0, -5), ls=66, up=0.7)
loop('line_sit', 5000, [
    (0, mix(seat, head=(2, -22, 0)), LIN), (1500, mix(seat, head=(6, -26, 2), chest=(10, -3, 0)), IO), (2700, mix(seat, head=(-9, -4, 0), chest=(6, 0, 0)), IO), (3700, mix(seat, head=(-10, 2, 0), chest=(6, 0, 0)), IO), (5000, mix(seat, head=(2, -22, 0)), IO)])
loop('line_sit_talk', 3300, [
    (0, mix(seat, head=(0, -34, 0), chest=(7, -8, 0)), LIN), (600, mix(seat, head=(-4, -36, 4), chest=(5, -10, 0), ra=(-48, -4, 10), rf=-44, rh=(0, 50, 0)), IO), (1300, mix(seat, head=(-14, -6, 0), chest=(3, -2, 0), ra=(-56, 4, 16), rf=-30, rh=(0, 60, 0)), IO),
    (2100, mix(seat, head=(-10, -10, 0), chest=(4, -4, 0), ra=(-44, -6, 10), rf=-34), IO), (2700, mix(seat, head=(4, -32, 4), chest=(9, -8, 0)), IO), (3300, mix(seat, head=(0, -34, 0), chest=(7, -8, 0)), IO)])

# The hand. Half way it nearly turns back. Then it is there, open, and it stays there.
clip('line_offer', 3100, [
    (0, pose(**stand), LIN), (350, mix(stand, head=(14, 0, 0), chest=(4, 0, 0), ra=(-8, -4, 6), rf=-26), IO), (700, mix(stand, head=(3, 0, 0), chest=(2, 6, 0), ra=(-34, -8, 6), rf=-34, rh=(0, 40, 0)), IO),
    (880, mix(stand, head=(5, 0, 0), chest=(2, 5, 0), ra=(-31, -8, 6), rf=-42, rh=(0, 40, 0)), IO), (1250, mix(stand, head=(1, 0, 2), chest=(5, 10, 0), ra=(-60, -8, 3), rf=-14, rh=(-10, 80, 0), z=0.6), OE),
    (2200, mix(stand, head=(3, 0, 2), chest=(5, 10, 0), ra=(-59, -8, 3), rf=-15, rh=(-10, 82, 0), z=0.6), IO), (3100, mix(stand, head=(-3, 0, 5), chest=(3, 10, 0), ra=(-57, -8, 3), rf=-17, rh=(-10, 82, 0), z=0.6), IO)], hold=True, blendIn=140)

# Side by side at the window, hand in hand. (Hers is on your right.)
loop('line_window', 4200, [
    (0, mix(stand, head=(0, 6, 0), ra=(-6, 0, 17), rf=-8), LIN), (1300, mix(stand, head=(2, 30, 3), chest=(1, 5, 0), ra=(-6, 0, 17), rf=-8), IO), (2700, mix(stand, head=(1, 32, 5), chest=(1, 6, 0), ra=(-7, 0, 17), rf=-9), IO), (4200, mix(stand, head=(0, 6, 0), ra=(-6, 0, 17), rf=-8), IO)])

# Something on the ground. Down on one knee; nearly rubbish; up with it again, into the light of the machine.
down = dict(chest=(24, 6, 0), hips=(8, 0, 0), head=(18, 6, 0), ra=(-46, -10, 4), rf=-8, la=(-46, 10, -10), lf=-62, rl=(18, 0, 5), rs=88, ll=(-78, 0, -4), ls=82, z=1.5)
read_ = dict(chest=(7, 0, 0), hips=(0, 0, 0), head=(16, 0, 0), ra=(-28, -18, 2), rf=-62, rh=(-4, 20, 0), la=(-26, 24, -2), lf=-66, rl=(-4, 0, 4), rs=5, ll=(6, 0, -4), ls=5)
clip('line_pick', 2400, [
    (0, mix(stand, head=(12, 0, 0)), LIN), (260, mix(stand, head=(24, 6, 0), chest=(8, 2, 0)), IO), (780, pose(**down), IO), (980, mix(down, chest=(29, 8, 0), ra=(-40, -10, 4), rf=-4), IO), (1200, mix(down, chest=(20, 4, 0), ra=(-52, -14, 3), rf=-34), IO),
    (1750, mix(read_, chest=(10, 0, 0), la=(-10, 0, -7), lf=-14), IO), (2050, mix(read_, head=(-2, 36, 0), chest=(5, 8, 0), la=(-10, 0, -7), lf=-14), IO), (2400, pose(**read_), IO)], hold=True, blendIn=120)

# From the slip to the board and back, a number at a time (the scene rings them on these beats); and then nothing moves at all.
keys = [(0, pose(**read_), LIN)]
for i in range(6):
    t = (6 + i * 10 + (6 if i == 5 else 0)) * 50
    keys += [(t - 150, mix(read_, head=(16 - i * 0.6, 0, 0)), IO), (t + 60, mix(read_, head=(-8 + i * 0.7, 16, 0), chest=(7 - 1.4 * i, 3, 0), ra=(-28 - 1.6 * i, -18, 2)), OE)]
keys += [(3300, mix(read_, head=(20, 0, 0), chest=(9, 0, 0), ra=(-36, -18, 2), rf=-64, la=(-34, 24, -2), lf=-68), OE), (3900, mix(read_, head=(20, 0, 0), chest=(9, 0, 0), ra=(-36, -18, 2), rf=-64, la=(-34, 24, -2), lf=-68), LIN)]
clip('line_check', 3900, keys, hold=True, blendIn=100)

# It starts in the shoulders. Then all of you: bent over with it, thrown back with it, up off the ground, both arms, the slip on high.
ha = dict(chest=(-12, 0, 0), hips=(-3, 0, 0), head=(-22, 0, 0), ra=(-24, -6, 16), rf=-70, la=(-24, 6, -16), lf=-70, rl=(-8, 0, 6), rs=8, ll=(8, 0, -6), ls=8)
bent = dict(chest=(26, 0, 0), hips=(8, 0, 0), head=(6, 0, 0), ra=(-34, -24, 4), rf=-72, la=(-34, 24, -4), lf=-72, rl=(-20, 0, 6), rs=30, ll=(-10, 0, -6), ls=26)
high = dict(chest=(-8, 0, 0), hips=(0, 0, 0), head=(-18, 0, 0), ra=(-168, 4, 14), rf=-8, la=(-164, -4, -18), lf=-12, rl=(-4, 0, 6), rs=4, ll=(6, 0, -6), ls=4)
load = dict(chest=(18, 0, 0), hips=(6, 0, 0), head=(-4, 0, 0), ra=(26, 0, 12), rf=-26, la=(26, 0, -12), lf=-26, rl=(-42, 0, 6), rs=66, ll=(-40, 0, -6), ls=64)
clip('line_laugh', 4100, [
    (0, mix(read_, head=(20, 0, 0), chest=(9, 0, 0), ra=(-36, -18, 2), rf=-64, la=(-34, 24, -2), lf=-68), LIN), (150, mix(read_, head=(10, 0, 0), chest=(4, 0, 0), ra=(-34, -18, 2), up=0.2), IO), (270, mix(read_, head=(16, 0, 0), chest=(10, 0, 0)), IO),
    (500, pose(**ha), OE), (620, mix(ha, chest=(-6, 0, 0), head=(-14, 0, 0)), IO), (740, mix(ha, chest=(-13, 0, 0), head=(-24, 0, 0)), IO), (1040, pose(**bent), IO), (1170, mix(bent, chest=(20, 0, 0)), IO), (1300, mix(bent, chest=(27, 0, 0)), IO),
    (1520, pose(**load), IO), (1700, mix(high, up=5.5, rl=(-30, 0, 6), rs=46, ll=(10, 0, -6), ls=40), OE), (1900, mix(high, up=3.4, rl=(-16, 0, 6), rs=22, ll=(6, 0, -6), ls=20), IE), (2020, mix(high, chest=(6, 0, 0), rl=(-30, 0, 6), rs=46, ll=(-26, 0, -6), ls=44), OE),
    (2280, pose(**high), IO), (2520, mix(high, chest=(-11, 3, 0), head=(-24, 4, 0), ra=(-162, 4, 20)), IO), (2760, mix(high, chest=(-7, -3, 0), head=(-16, -4, 0), la=(-158, -4, -26)), IO), (3050, mix(high, chest=(-11, 0, 0), head=(-23, 0, 0)), IO),
    (3500, mix(ha, chest=(-6, 0, 0), head=(-12, 0, 0), ra=(-150, 0, 14), rf=-14, la=(-60, 10, -10), lf=-90), IO), (4100, mix(ha, chest=(-3, 0, 0), head=(-8, 0, 3), ra=(-146, 0, 12), rf=-16, la=(-20, 8, -10), lf=-50), IO)], hold=True, blendIn=60)


# ------------------------------------------------------------------ "The Evening Line": her
book = dict(ra=(-40, -26, 4), rf=-62, rh=(0, 30, 0), la=(-40, 28, -4), lf=-62)
reads = dict(seat, chest=(7, 0, 0), head=(24, 0, 0), **book)
loop('line_read', 5200, [
    (0, pose(**reads), LIN), (1500, mix(reads, head=(26, -6, 2), chest=(8, 0, 0)), IO), (1900, mix(reads, head=(26, -7, 2), la=(-46, 16, -4), lf=-54, lh=(0, -30, 0)), IO), (2250, mix(reads, head=(24, 6, 0), la=(-40, 32, -4), lf=-66), IO),
    (3900, mix(reads, head=(26, -4, 0), chest=(8, 0, 0)), IO), (5200, pose(**reads), IO)])
standing = dict(stand, chest=(3, 0, 0), head=(23, 0, 0), **book)
loop('line_stand_read', 4000, [(0, pose(**standing), LIN), (1400, mix(standing, x=0.4, hips=(0, 0, 2), head=(25, -6, 2)), IO), (2900, mix(standing, head=(24, 5, 0)), IO), (4000, pose(**standing), IO)])
# Up from the page, and there you are. The book comes down on its own.
clip('line_notice', 2900, [
    (0, pose(**standing), LIN), (300, mix(standing, head=(18, 6, 0)), IO), (620, mix(standing, head=(-2, 0, 0), chest=(0, 0, 0)), OE), (1050, mix(standing, head=(-3, 0, 3), chest=(0, 0, 0), ra=(-24, -30, 4), rf=-74, la=(-24, 32, -4), lf=-74), IO),
    (1500, mix(standing, head=(6, 2, 8), chest=(1, 0, 2), ra=(-22, -32, 4), rf=-78, la=(-22, 34, -4), lf=-78, up=0.1), IO), (2900, mix(standing, head=(1, 0, 9), chest=(1, 0, 2), ra=(-22, -32, 4), rf=-80, la=(-22, 34, -4), lf=-80), IO)], hold=True, blendIn=80)
# She looks at the hand. She looks at you. Nobody says anything. She takes it. (With her left: the one across from your right.)
clip('line_take', 1600, [
    (0, pose(**stand), LIN), (250, mix(stand, head=(20, 6, 0)), IO), (620, mix(stand, head=(2, 0, -2)), IO), (1000, mix(stand, head=(12, 4, -3), chest=(5, -10, 0), la=(-58, 8, -3), lf=-14, lh=(20, 0, 0), z=0.6), IO),
    (1600, mix(stand, head=(-2, 0, -7), chest=(4, -10, 0), la=(-56, 8, -3), lf=-16, lh=(20, 0, 0), z=0.6), IO)], hold=True, blendIn=80)
loop('line_window_her', 4200, [
    (0, mix(stand, head=(2, -10, -8), la=(-6, 0, -17), lf=-8), LIN), (1600, mix(stand, head=(2, -28, -4), chest=(1, -5, 0), la=(-6, 0, -17), lf=-8), IO), (2900, mix(stand, head=(3, -8, -13), chest=(1, -2, -3), la=(-7, 0, -17), lf=-9), IO), (4200, mix(stand, head=(2, -10, -8), la=(-6, 0, -17), lf=-8), IO)])
# ================================================================== "Lamps for the Bend": you
# To the lantern: a hand to its little door, the flame, a look at it.
lamp = dict(chest=(12, 4, 0), hips=(3, 0, 0), head=(8, 0, 0), ra=(-66, -10, 4), rf=-26, rh=(-10, 0, 0), la=(-10, 4, -8), lf=-24, rl=(-8, 0, 4), rs=8, ll=(9, 0, -4), ls=6)
clip('mile_light', 1500, [
    (0, mix(stand, ra=(-20, 0, 6), rf=-20), LIN), (320, pose(**lamp), IO), (620, mix(lamp, rh=(-10, 40, 0), chest=(14, 5, 0), ra=(-70, -10, 4), rf=-20), IO), (820, mix(lamp, rh=(-10, -10, 0)), OE),
    (1100, mix(lamp, chest=(4, 0, 0), head=(2, 0, 5), ra=(-34, -6, 6), rf=-50), IO), (1500, mix(stand, head=(0, 0, 5), ra=(-10, 0, 6), rf=-22), IO)], hold=True, blendIn=140)
# The ring, out of a pocket, turned over once more; and held out, and you look anywhere but at her until you do.
ring_out = dict(stand, chest=(6, 8, 0), ra=(-62, -12, 2), rf=-22, rh=(-10, 80, 0), z=0.4)
clip('mile_give', 5400, [
    (0, pose(**stand), LIN), (350, mix(stand, head=(18, -8, 0), chest=(4, -6, 0), ra=(14, 4, 14), rf=-38), IO), (750, mix(stand, head=(20, -6, 0), chest=(6, -2, 0), ra=(-26, -16, 6), rf=-74, rh=(0, 30, 0)), IO),
    (1300, mix(stand, head=(22, -4, 4), chest=(7, -2, 0), ra=(-28, -18, 6), rf=-76, rh=(0, 60, 0)), IO), (1700, mix(ring_out, head=(-2, 26, 0)), OE), (2100, mix(ring_out, head=(4, 14, 0), ra=(-60, -12, 2), rf=-24), IO),
    (2500, mix(ring_out, head=(0, -4, 5)), IO), (3000, mix(stand, head=(0, 0, 6), chest=(3, 4, 0), ra=(-30, -8, 6), rf=-36), IO), (3600, mix(stand, head=(-2, 0, 7), chest=(0, 0, 0), ra=(-120, -30, 18), rf=-112), IO),
    (4300, mix(stand, head=(2, 4, 6), chest=(1, 0, 0), ra=(-116, -30, 18), rf=-114), IO), (4900, mix(stand, head=(4, 0, 4)), IO), (5400, mix(stand, head=(7, 0, 3), chest=(4, 0, 0)), IO)], hold=True, blendIn=140)
# She has run off across the road again. You watch her go.
clip('mile_watch', 3700, [
    (0, mix(stand, head=(4, 0, 3)), LIN), (300, mix(stand, head=(-4, 0, 4), chest=(-3, 0, 0), ra=(-20, 0, 10), rf=-30), OE), (800, mix(stand, head=(0, 0, 6), chest=(0, 2, 0), x=0.4, hips=(0, 0, 2)), IO),
    (2000, mix(stand, head=(-2, 4, 5), chest=(0, 3, 0), x=0.4, hips=(0, 0, 2)), IO), (2500, mix(stand, head=(-2, -34, 0), chest=(0, -6, 0)), OE), (3700, mix(stand, head=(-3, -38, 0), chest=(1, -10, 0), z=0.3), IO)], hold=True)
# Off the kerb with a hand out, as far as it goes; and then the light, and the arm up before it.
reach_ = dict(chest=(18, 10, 0), hips=(6, 0, 0), head=(-8, 0, 0), ra=(-92, -4, 6), rf=-6, rh=(-20, 60, 0), la=(24, 0, -14), lf=-34, rl=(-34, 0, 4), rs=22, ll=(26, 0, -4), ls=18)
clip('mile_shout', 3200, [
    (0, mix(stand, head=(-3, -38, 0), chest=(1, -10, 0)), LIN), (180, mix(stand, chest=(-6, 0, 0), head=(-6, 0, 0), ra=(-30, 0, 14), rf=-50, la=(-20, 0, -14), lf=-50), OE), (420, mix(reach_, ra=(-60, -4, 6), rf=-30, rl=(-20, 0, 4), ll=(18, 0, -4)), IO),
    (700, pose(**reach_), OE), (1250, mix(reach_, chest=(20, 12, 0), ra=(-95, -4, 5)), IO), (1700, mix(reach_, chest=(4, 0, 0), head=(-2, 20, 0), ra=(-108, -34, 8), rf=-72, rh=(0, 0, 0), la=(-10, 0, -14), lf=-40, rl=(-12, 0, 4), rs=12, ll=(16, 0, -4), ls=12), IO),
    (3200, mix(reach_, chest=(-4, 0, 0), head=(6, 24, 0), ra=(-112, -38, 8), rf=-84, la=(-14, 0, -14), lf=-46, rl=(-10, 0, 4), rs=12, ll=(18, 0, -4), ls=14), IO)], hold=True, blendIn=60)
# Nothing moves but the ring; the head goes after it.
clip('mile_still', 8000, [
    (0, mix(stand, chest=(3, 0, 0), head=(2, 10, 0), ra=(-8, 0, 10), rf=-24, la=(-8, 0, -10), lf=-24), LIN), (1600, mix(stand, chest=(4, 0, 0), head=(12, 8, 0), ra=(-6, 0, 9), rf=-20, la=(-6, 0, -9), lf=-20), IO),
    (4000, mix(stand, chest=(5, 2, 0), head=(20, 0, 0), ra=(-4, 0, 7), rf=-14, la=(-4, 0, -7), lf=-14), IO), (5600, mix(stand, chest=(6, -2, 0), head=(22, -6, 0)), IO), (7000, mix(stand, chest=(8, 0, 0), head=(24, 0, 0)), IO), (8000, mix(stand, chest=(9, 0, 0), head=(24, 0, 3)), IO)], hold=True, blendIn=20)
walk('mile_run', 440, reach=1.25, lean=14, swing=34, head=6)
# Down on both knees; it is only a little way to reach, and it takes a long time. Then the hand shuts, and comes in to the chest.
knees = dict(chest=(24, 0, 0), hips=(6, 0, 0), head=(20, 0, 0), ra=(-20, -6, 6), rf=-18, la=(-16, 6, -8), lf=-18, rl=(-34, 0, 7), rs=116, ll=(-34, 0, -7), ls=116)
pick = dict(knees, chest=(44, 8, 0), head=(6, 0, 0), ra=(-66, -8, 2), rf=-6, rh=(-20, 0, 0), la=(-54, 8, -10), lf=-10)
shut = dict(knees, chest=(30, 0, 0), head=(30, 0, 0), ra=(-46, -36, 2), rf=-98, rh=(0, 0, 0), la=(-46, 36, -2), lf=-98)
clip('mile_kneel', 8100, [
    (0, mix(stand, chest=(14, 0, 0), rl=(-30, 0, 4), rs=24, ll=(20, 0, -4), ls=30), LIN), (260, mix(knees, chest=(12, 0, 0), rl=(-50, 0, 6), rs=80, ll=(-10, 0, -6), ls=84), IE), (420, mix(knees, chest=(34, 0, 0), head=(4, 0, 0), ra=(-40, 0, 14), la=(-40, 0, -14)), OE), (900, pose(**knees), IO),
    (2300, mix(knees, chest=(27, 0, 0), head=(23, 0, 0)), IO), (3300, mix(knees, chest=(34, 4, 0), head=(16, 0, 0), ra=(-44, -8, 4), rf=-22), IO), (3900, mix(knees, chest=(34, 4, 0), head=(16, 0, 0), ra=(-42, -8, 4), rf=-34), IO),
    (5000, mix(pick, ra=(-62, -8, 2), rf=-10), IO), (5800, pose(**pick), IO), (6300, mix(pick, chest=(36, 4, 0), head=(18, 0, 0), ra=(-52, -20, 2), rf=-50), IO), (7100, pose(**shut), IO), (8100, mix(shut, chest=(34, 0, 0), head=(32, 0, 0)), IO)], hold=True, blendIn=80)
# You don't let go of it. (The shoulders give it away.) And something is there: the head comes up; it does not turn round.
clip('mile_hold', 6000, [
    (0, mix(shut, chest=(34, 0, 0), head=(32, 0, 0)), LIN), (500, mix(shut, chest=(37, 0, 0), head=(33, 0, 0)), IO), (800, mix(shut, chest=(34, 1, 0), head=(32, 0, 0)), IO), (1200, mix(shut, chest=(38, 0, 0), head=(34, 0, 0)), IO), (1900, mix(shut, chest=(35, 0, 0), head=(33, 0, 0)), IO),
    (3100, mix(shut, chest=(32, 0, 0), head=(20, 0, 0)), IO), (3900, mix(shut, chest=(26, 0, 0), head=(2, -6, 0)), IO), (6000, mix(shut, chest=(24, 0, 0), head=(0, -9, 0)), IO)], hold=True, blendIn=160)
# The other hand still has the ring. This one is empty, and open, and out.
# (Its left. The ring is in the right.)
out_ = dict(knees, chest=(14, 10, -2), head=(4, 24, 0), la=(-30, 0, -78), lf=-10, lh=(-10, -90, 0), ra=(-46, -36, 2), rf=-98)
clip('mile_reach', 4200, [
    (0, mix(shut, chest=(24, 0, 0), head=(0, -9, 0)), LIN), (700, mix(shut, chest=(22, 0, 0), head=(14, -4, 0)), IO), (1500, mix(out_, la=(-50, 0, -10), lf=-60, chest=(18, 4, 0), head=(10, 14, 0)), IO), (2400, pose(**out_), IO),
    (3400, mix(out_, la=(-30, 0, -76), chest=(15, 10, -2)), IO), (4200, mix(out_, la=(-31, 0, -80), head=(2, 26, 0)), IO)], hold=True, blendIn=160)
# It has been taken. The breath goes out; the head goes up, to look at all those lights.
clip('mile_taken', 5400, [
    (0, mix(out_, la=(-31, 0, -80), head=(2, 26, 0)), LIN), (180, mix(out_, la=(-32, 0, -84), chest=(10, 10, -2), head=(-4, 28, 0)), OE), (900, mix(out_, chest=(20, 8, -2), head=(16, 18, 0)), IO), (2000, mix(out_, chest=(8, 8, 0), head=(-14, 10, 0)), IO),
    (3400, mix(out_, chest=(4, 6, 0), head=(-20, -14, 0)), IO), (4600, mix(knees, chest=(8, 0, 0), head=(-14, 0, 0), la=(-40, -20, -14), lf=-20, ra=(-46, -30, 4), rf=-86), IO), (5400, mix(knees, chest=(12, 0, 0), head=(10, 0, 0), ra=(-46, -20, 6), rf=-70), IO)], hold=True, blendIn=80)
# Up again; the ring, in an open hand; and then only standing there. There are two shadows.
clip('mile_rise', 6600, [
    (0, mix(knees, chest=(12, 0, 0), head=(10, 0, 0), ra=(-46, -20, 6), rf=-70), LIN), (600, mix(stand, chest=(26, 0, 0), hips=(8, 0, 0), head=(4, 0, 0), ra=(-30, -10, 6), rf=-50, rl=(-70, 0, 5), rs=80, ll=(6, 0, -5), ls=96), IO), (1300, mix(read_, chest=(9, 0, 0), la=(-4, 0, -9), lf=-12), IO),
    (3000, mix(read_, head=(18, 0, 3), la=(-4, 0, -9), lf=-12), IO), (3900, mix(read_, head=(6, 22, 4), ra=(-20, -14, 4), rf=-54, la=(-6, 0, -14), lf=-8), IO), (6600, mix(read_, head=(4, 26, 7), ra=(-18, -14, 4), rf=-52, la=(-6, 0, -14), lf=-8), IO)], hold=True, blendIn=120)

# ------------------------------------------------------------------ "Lamps for the Bend": her
# Both hands to her mouth; then she has it, and on it goes, and up it goes for you to see.
clip('mile_take', 5400, [
    (0, pose(**stand), LIN), (1000, mix(stand, head=(4, 0, 6)), IO), (1750, mix(stand, head=(14, 6, 0), chest=(5, 0, 0)), IO), (2150, mix(stand, chest=(-5, 0, 0), head=(8, 0, 0), ra=(-70, -34, 4), rf=-108, la=(-70, 34, -4), lf=-108), OE),
    (2700, mix(stand, chest=(6, 0, 0), head=(16, 0, 0), ra=(-54, -10, 4), rf=-24), IO), (3200, mix(stand, chest=(5, 0, 0), head=(24, 0, 3), ra=(-44, -26, 2), rf=-64, la=(-44, 24, -2), lf=-62), IO), (3700, mix(stand, chest=(5, 0, 0), head=(24, 0, 5), ra=(-44, -32, 2), rf=-68, la=(-44, 28, -2), lf=-64), IO),
    (4100, mix(stand, chest=(-4, 0, 0), head=(-6, 0, 8), ra=(-58, 4, 16), rf=-86, rh=(-20, 30, 0), la=(-10, 0, -8), lf=-20, up=0.3), OE), (4700, mix(stand, chest=(-2, 0, 0), head=(-2, 0, 10), ra=(-56, 2, 18), rf=-88, rh=(-20, -20, 0), la=(-10, 0, -8), lf=-20), IO), (5400, mix(stand, head=(0, 0, 6), ra=(-30, -4, 10), rf=-60), IO)], hold=True, blendIn=140)
walk('mile_skip', 430, reach=1.12, lean=8, swing=30, head=-4)
clip('mile_turned', 2400, [(0, mix(stand, chest=(6, 0, 0), rl=(-22, 0, 4), rs=14, ll=(18, 0, -4), ls=16), LIN), (220, mix(stand, chest=(-4, 0, 0), head=(-2, 0, 0), ra=(-14, 0, 14), rf=-34, la=(-14, 0, -14), lf=-34), OE), (600, mix(stand, chest=(-6, 0, 0), head=(4, 10, 0), ra=(-100, -30, 8), rf=-76, la=(-20, 0, -14), lf=-40), IO), (2400, mix(stand, chest=(-7, 0, 0), head=(6, 12, 0), ra=(-104, -34, 8), rf=-82, la=(-20, 0, -14), lf=-44), IO)], hold=True, blendIn=60)


# ------------------------------------------------------------------ "Lamps for the Bend": Rika, on her own rig
def rika_bones():
    """Each bone of models/bb/rika.bbmodel: its pivot, and what it hangs from."""
    with open(os.path.join(OUT, '../../models/bb/rika.bbmodel')) as f:
        d = json.load(f)
    groups, bones = {g['uuid']: g for g in d.get('groups', [])}, {}

    def walk_(n, up):
        g = groups.get(n['uuid'], n)
        bones[g['name']] = (np.array(g['origin'], float), up)
        for c in n['children']:
            if not isinstance(c, str):
                walk_(c, g['name'])
    for n in d['outliner']:
        walk_(n, None)
    return bones


RIKA = rika_bones()


def rika_at(p, bone, point):
    """Where a point of one of her bones is in pose p (pixels; as BbModel.apply does it), and which way that bone is turned."""
    at, turn = np.array(point, float), np.eye(3)
    while bone:
        o, up = RIKA[bone]
        q = p.get(bone, {})
        x, y, z = (math.radians(a) for a in q.get('rot', (0, 0, 0)))
        x, y = -x, -y
        rx = np.array([[1, 0, 0], [0, math.cos(x), -math.sin(x)], [0, math.sin(x), math.cos(x)]])
        ry = np.array([[math.cos(y), 0, math.sin(y)], [0, 1, 0], [-math.sin(y), 0, math.cos(y)]])
        rz = np.array([[math.cos(z), -math.sin(z), 0], [math.sin(z), math.cos(z), 0], [0, 0, 1]])
        r, m = rz @ ry @ rx, q.get('pos', (0, 0, 0))
        at, turn = r @ (at - o) + o + np.array([-m[0], m[1], m[2]]), r @ turn
        bone = up
    return at, turn


def rika_hand(p, to, droop=0.0):
    """Pose p with the hollow of her right hand at `to`, the fingers hanging over whatever is in it."""
    names = ('right_upper_arm', 'right_forearm', 'right_hand')

    def miss(v):
        q = dict(p, **{n: {'rot': v[3 * i:3 * i + 3]} for i, n in enumerate(names)})
        at, turn = rika_at(q, 'right_hand', (-18, 13.5, -12.5))
        want = np.array([[1, 0, 0], [0, math.cos(droop), -math.sin(droop)], [0, math.sin(droop), math.cos(droop)]])
        return np.concatenate([(at - to) * 1.0, (turn - want).ravel() * 5, v * 0.022, v[4:6] * 0.2])
    v = np.array([-30.0, 0, 0, -20, 0, 0, 0, 0, 0])
    damp = 1.0
    for _ in range(300):
        e = miss(v)
        j = np.stack([(miss(v + d) - e) / 0.01 for d in np.eye(9) * 0.01], 1)
        step = np.linalg.solve(j.T @ j + damp * np.eye(9) * 0.01, -j.T @ e)
        if (miss(v + step) ** 2).sum() < (e ** 2).sum():
            v, damp = v + step, damp * 0.5
        else:
            damp *= 3
    out = dict(p, **{n: {'rot': [round(float(a), 2) for a in v[3 * i:3 * i + 3]]} for i, n in enumerate(names)})
    print('her hand is', np.round(rika_at(out, 'right_hand', (-18, 13.5, -12.5))[0] - to, 1), 'px off')
    return out


def rika(name, ms, keys, **more):
    clip(name, ms, [(t, {b: {k: [round(float(a), 2) for a in v] for k, v in ch.items()} for b, ch in p.items()}, e) for t, p, e in keys], rig='rika', **more)


def her_pose(bend=0.0, head=(18, 0, 0), jaw=0.0, down=0.0, sway=0.0, side=0.0, arm=None, droop=0.0, left=(4, 0, 0), fore=(-20, 0, 0)):
    """Bent forward at the waist, the back and the shoulders together; the head is turned from the way the back points."""
    p = {'body': {'rot': (bend * 0.45, 0, sway), 'pos': (0, -down, 0)}, 'spine': {'rot': (bend * 0.3, side * 0.5, 0)}, 'chest': {'rot': (bend * 0.25, side * 0.5, 0)},
         'head': {'rot': head}, 'jaw': {'rot': (jaw, 0, 0)}, 'right_upper_arm': {'rot': (6, 0, 4)}, 'right_forearm': {'rot': (6, 0, 0)}, 'right_hand': {'rot': (0, 0, 0)},
         'left_upper_arm': {'rot': left}, 'left_forearm': {'rot': fore}, 'left_hand': {'rot': (0, 0, 0)}, 'tail_1': {'rot': (0, 0, sway * 2)}, 'tail_4': {'rot': (0, sway * 3, 0)}}
    return rika_hand(p, np.array(arm, float), droop) if arm is not None else p


# Straight up out of the road, looking down at whoever kneels there, her head on one side.
rika('mile_rika_loom', 4000, [(0, her_pose(6, (30, 0, 6)), LIN), (1300, her_pose(9, (32, 0, 9), 2, 0, 1.5), IO), (2700, her_pose(7, (31, 0, 4), 1, 0, -1.5), IO), (4000, her_pose(6, (30, 0, 6)), IO)], loop=True, loopStart=0, loopEnd=4000)
# She bends down, and down; her hand stops short of theirs; and closes over it. When she goes, it is the last to let go.
def their_hand(p):
    """Where the hero's left hand is in pose p, on her rig: both stand where BrokenMile.KNEES and BrokenMile.RIKA have them, facing -x."""
    grip = to_author(hand_frame(fk(p), 'left')[0]) * 0.9375 / 16
    x, y, z = -5.1 - grip[2], grip[1], 3.1 - grip[0]
    size = 0.85 / 16
    return np.array([-(z - 3.9) / size, y / size, (x + 3.8) / size])


# (Every key from the moment it closes is one of mile_taken's, 4000 ms on: the two hands go together.)
taken = {4000: mix(out_, la=(-31, 0, -80), head=(2, 26, 0)), 4180: mix(out_, la=(-32, 0, -84), chest=(10, 10, -2)), 4900: mix(out_, chest=(20, 8, -2)), 6000: mix(out_, chest=(8, 8, 0)), 7400: mix(out_, chest=(4, 6, 0))}
HAND = {t: their_hand(p) + np.array([0, 1, 0]) for t, p in taken.items()}
near = HAND[4000] + np.array([-1, 8, 6])
print('their hand, on her rig:', {t: np.round(h, 1).tolist() for t, h in HAND.items()})
rika('mile_rika_bend', 8600, [
    (0, her_pose(6, (30, 0, 6)), LIN), (1500, her_pose(28, (24, 0, 8), 2, 1), IO), (2700, her_pose(50, (8, 6, 10), 3, 3, arm=near + np.array([-4, 7, 4])), IO),
    (3300, her_pose(54, (6, 8, 12), 2, 3.5, arm=near), IO), (3700, her_pose(53, (6, 8, 13), 2, 3.5, arm=near + np.array([0, 1, 1])), IO),
    (4000, her_pose(56, (6, 8, 13), 0, 4, arm=HAND[4000]), IO), (4180, her_pose(56, (6, 8, 13), 0, 4, arm=HAND[4180]), OE), (4900, her_pose(57, (2, 10, 16), 0, 4.5, arm=HAND[4900]), IO),
    (6000, her_pose(56, (2, 8, 14), 0, 4, arm=HAND[6000]), IO), (7400, her_pose(54, (2, 8, 12), 0, 4, arm=HAND[7400]), IO), (8600, her_pose(30, (20, 0, 6), 0, 2), IO)], hold=True, blendIn=300)
# ------------------------------------------------------------------ "The Last Lesson": you
def lying(up, **k):
    """On one's back (up 0) to sitting on the ground (up 90): the hips stay where they lie, the legs stay along the ground."""
    a = 90 - up
    k = dict(dict(rl=(-up + 2, 0, 5), rs=4, ll=(-up, 0, -7), ls=3), **k)
    p = pose(**k)
    p['root'] = {'rot': [-a, 0, 0], 'pos': [0, round(2.2 - 12 * math.cos(math.radians(a)), 2), round(-(12 - 12 * math.sin(math.radians(a))), 2)]}
    p['rightFoot']['rot'] = [24, 0, 10]
    p['leftFoot']['rot'] = [28, 0, -12]
    return p


def reach(p, side, target, tries=6000):
    """Turns one arm of pose p so that its grip is at ``target`` (pixels: right, up, forward), the elbow kept natural."""
    rnd, m = np.random.default_rng(5), 1 if side == 'right' else -1
    lo, hi = np.array([-175, -70, -60, -145.0]), np.array([60, 70, 60, -5.0])
    def put(x):
        p[side + 'Arm'] = {'rot': [round(float(x[0]), 1), round(float(x[1]) * m, 1), round(float(x[2]) * m, 1)]}
        p[side + 'Forearm'] = {'rot': [round(float(x[3]), 1), 0, 0]}
        grip = to_author(hand_frame(fk(p), side)[0])
        return float(np.sum((grip - np.array(target)) ** 2) + 0.0006 * np.sum((x - np.array([-70, -20, 14, -80])) ** 2))
    x = np.array([-70, -20, 14, -80.0])
    best = put(x)
    for i in range(tries):
        y = np.clip(x + rnd.normal(0, 24 * (1 - i / tries) + 0.6, 4), lo, hi)
        d = put(y)
        if d < best:
            x, best = y, d
    put(x)
    return p


down = dict(head=(4, 22, 0), chest=(0, 0, 0), ra=(-6, 0, 38), rf=-22, la=(-10, 0, -52), lf=-34, rl=(-2, 0, 7), rs=5, ll=(-14, 0, -11), ls=30)
curl = lambda d, n: dict(d, rf=-22 - n, rh=(-1.6 * n, 0, 0))
clip('lesson_down', 16500, [
    (0, lying(0, **down), LIN), (4300, lying(0, **down), LIN),
    (4650, lying(0, **curl(down, 11)), OE), (4950, lying(0, **curl(down, 4)), IO), (5250, lying(0, **curl(down, 15)), OE), (5900, lying(0, **curl(down, 3)), IO),
    (7400, lying(0, **dict(down, head=(4, 20, 0), chest=(-1, 0, 0))), IO), (8300, lying(0, **dict(down, head=(6, 4, 0), chest=(2, 0, 0))), IO),
    (9900, lying(0, **dict(down, head=(6, 0, 0), chest=(-2, 0, 0))), IO), (11400, lying(0, **dict(down, head=(7, 0, 0), chest=(1, 0, 0))), IO),
    (13000, lying(0, **dict(down, head=(8, -2, 0), chest=(-3, 0, 0), ll=(-9, 0, -9), ls=18)), IO), (14600, lying(0, **dict(down, head=(12, 0, 0), chest=(2, 0, 0), ll=(-6, 0, -8), ls=12)), IO),
    (16500, lying(2, **dict(down, head=(20, 0, 0), chest=(6, 0, 0), ra=(4, 0, 30), la=(4, 0, -34), rf=-34, lf=-38, ll=(-6, 0, -8), ls=10)), IO)], hold=True)
# Up on the hands; then the hands themselves, turned over; then not the hands.
sat = dict(rl=(-88, 0, 9), rs=14, ll=(-94, 0, -11), ls=26)
look = dict(sat, head=(26, 0, 0), chest=(14, 0, 0), ra=(-38, -12, 6), rf=-62, la=(-38, 12, -6), lf=-62, rh=(0, 0, 0), lh=(0, 0, 0))
clip('lesson_sit', 5600, [
    (0, lying(2, **dict(down, head=(20, 0, 0), chest=(6, 0, 0), ra=(4, 0, 30), la=(4, 0, -34), rf=-34, lf=-38, ll=(-6, 0, -8), ls=10)), LIN),
    (620, lying(40, **dict(sat, head=(20, 0, 0), chest=(14, 0, 0), ra=(34, 0, 24), la=(34, 0, -24), rf=-30, lf=-30, rl=(-44, 0, 8), ll=(-48, 0, -10), ls=20)), IO),
    (1150, lying(78, **dict(sat, head=(20, 0, 2), chest=(14, 0, 0), ra=(16, 0, 16), la=(18, 0, -17), rf=-22, lf=-22)), OE),
    (1900, lying(80, **look), IO), (2500, lying(80, **dict(look, rh=(0, 40, 0), lh=(0, -40, 0), head=(27, -7, 0))), IO), (3050, lying(80, **dict(look, rh=(-16, 30, 0), rf=-68, lh=(0, -40, 0), head=(26, 8, 2))), IO),
    (3700, lying(82, **dict(look, head=(12, 0, 5), chest=(6, 0, 0), ra=(-30, -8, 8), la=(-30, 8, -8), rf=-50, lf=-50)), IO),
    (4400, lying(82, **dict(look, head=(-6, 0, 7), chest=(-3, 0, 0), ra=(-20, -4, 10), la=(-20, 4, -10), rf=-36, lf=-36)), IO),
    (5600, lying(82, **dict(look, head=(-8, 0, 6), chest=(-5, 0, 0), ra=(-18, -4, 11), la=(-18, 4, -11), rf=-34, lf=-34)), IO)], hold=True)
# Off the ground without anything being pushed against: the legs only follow.
hang = dict(head=(-4, 0, 0), chest=(-4, 0, 0), hips=(0, 0, 0), ra=(4, 0, 20), rf=-16, la=(4, 0, -20), lf=-16, rl=(-7, 0, 3), rs=16, ll=(5, 0, -4), ls=12, toe=(34, 38))
aloft = lambda y=0, **k: (lambda p: (p['root'].update(pos=[0, y, 0]), p)[1])(mix(hang, **k))
clip('lesson_rise', 9000, [
    (0, lying(82, **dict(look, head=(-8, 0, 6), chest=(-5, 0, 0), ra=(-18, -4, 11), la=(-18, 4, -11), rf=-34, lf=-34)), LIN),
    (1300, (lambda p: (p['root'].update(rot=[-10, 0, 0], pos=[0, -4, -3]), p)[1])(pose(head=(6, 0, 4), chest=(4, 0, 0), ra=(4, 0, 26), rf=-24, la=(4, 0, -26), lf=-24, rl=(-46, 0, 6), rs=54, ll=(-34, 0, -8), ls=48, toe=(20, 24))), IO),
    (2900, aloft(0.6, head=(10, 0, 0), chest=(2, 0, 0), ra=(6, 0, 30), la=(6, 0, -30), rl=(-16, 0, 4), rs=30), IO), (4800, aloft(0, head=(-14, 0, 0), chest=(-8, 0, 0), ra=(8, 0, 34), la=(8, 0, -34)), IO),
    (6600, aloft(0.4, head=(-6, 0, 2)), IO), (9000, aloft(0, head=(-2, 0, 0)), IO)], hold=True, blendIn=0)
# Said to nobody in particular: the arms open, the head goes back a little; then it comes down, to the one over there.
clip('lesson_say', 6400, [
    (0, aloft(0, head=(-2, 0, 0)), LIN), (1100, aloft(0.5, head=(-13, 0, 4), chest=(-7, 0, 0), ra=(-14, 0, 40), rf=-34, rh=(0, 40, 0), la=(-8, 0, -36), lf=-28), IO),
    (2700, aloft(0.2, head=(-10, 0, 6), chest=(-6, 0, 0), ra=(-16, 0, 44), rf=-36, rh=(0, 44, 0), la=(-10, 0, -40), lf=-30), IO),
    (4200, aloft(0.5, head=(2, 0, 3), chest=(-3, 0, 0), ra=(0, 0, 24), rf=-20, la=(2, 0, -22), lf=-18), IO), (6400, aloft(0, head=(5, 0, 2), chest=(-2, 0, 0)), IO)], hold=True)
# One hand out. The two come to it; it closes on both; two fingers let it go.
out = dict(chest=(0, 16, 0), hips=(0, 6, 0), head=(2, -18, 0), ra=(-82, -14, 4), rf=-10, rh=(-26, 0, 0), la=(10, 0, -22), lf=-26)
clip('lesson_cast', 10800, [
    (0, aloft(0, head=(5, 0, 2), chest=(-2, 0, 0)), LIN), (700, aloft(0.2, **out), OE), (2600, aloft(0, **dict(out, ra=(-84, -12, 4), head=(2, -14, 3))), IO), (3000, aloft(0.3, **dict(out, ra=(-80, -16, 5), rf=-16)), IO),
    (4900, aloft(0, **dict(out, ra=(-83, -14, 4), rf=-12)), IO), (6000, aloft(-0.3, **dict(out, ra=(-86, -16, 4), rf=-22, rh=(-8, 0, 0), chest=(4, 14, 0), la=(18, 0, -30))), IO),
    (7600, aloft(-0.6, **dict(out, ra=(-84, -20, 4), rf=-38, rh=(4, 0, 0), chest=(6, 6, 0), hips=(0, 2, 0), head=(3, -8, 0), la=(24, 0, -34))), IO),
    (7780, aloft(0.2, **dict(out, ra=(-88, -8, 4), rf=-2, rh=(-14, 0, 0), chest=(-6, 26, 0), head=(0, -26, 0), la=(30, 0, -48))), OE),
    (8300, aloft(0.6, **dict(out, ra=(-98, -8, 6), rf=-10, chest=(-9, 24, 0), head=(0, -24, 0), la=(24, 0, -42))), OE), (10800, aloft(0, **dict(out, ra=(-46, -4, 10), rf=-14, chest=(-3, 8, 0), head=(3, -8, 0), la=(6, 0, -24))), IO)], hold=True)
# Years on: the weight on one leg, both hands in the pockets.
easy = dict(head=(4, 0, 0), chest=(-3, -4, 1), hips=(-2, 3, -2), ra=(14, 0, 15), rf=-34, la=(14, 0, -15), lf=-34, rl=(-2, 0, 4), rs=2, ll=(-10, 0, -7), ls=14)
clip('lesson_room', 5400, [(0, pose(**easy), LIN), (1800, mix(easy, head=(6, 7, 0), chest=(-4, -4, 1)), IO), (3600, mix(easy, head=(2, -4, 0), chest=(-2, -4, 1)), IO), (5400, mix(easy, head=(6, 0, 0)), IO)], hold=True)
# A thumb under the edge of the cloth, over the bridge of the nose; it comes down, and off, and the head comes up.
hook, drawn = reach(mix(easy, head=(8, 0, 0), chest=(-1, 0, 0)), 'right', (1.5, 28.2, 6.4)), reach(mix(easy, head=(2, 0, 3), chest=(-3, 0, 0)), 'right', (1.6, 24.0, 7.2))
bare = dict(easy, head=(-3, 0, 4), chest=(-6, 0, 0), ra=(-26, 6, 18), rf=-98)
clip('lesson_bare', 3200, [(0, mix(easy, head=(6, 0, 0)), LIN), (640, hook, IO), (1150, hook, LIN), (1600, drawn, IO), (2300, mix(bare, ra=(-40, 6, 18), rf=-90), IO), (3200, pose(**bare), IO)], hold=True)
# Round to whoever is there, head a little on one side.
clip('lesson_turn', 4200, [
    (0, pose(**bare), LIN), (420, mix(easy, head=(0, 14, 2), chest=(-4, 6, 0), ra=(-26, 6, 18), rf=-98), IO), (1000, mix(easy, head=(-5, 2, 8), chest=(-5, 0, 0), ra=(-24, 6, 19), rf=-100), IO),
    (2100, mix(easy, head=(-2, 0, 7), chest=(-4, 0, 0), ra=(-24, 6, 19), rf=-100), IO), (4200, mix(easy, head=(-4, 0, 9), chest=(-5, 0, 0), ra=(-24, 6, 19), rf=-100), IO)], hold=True)
# The one over there: so sure of it; and then not.
won = dict(head=(8, 0, 0), chest=(-4, 0, 0), ra=(4, 0, 9), rf=-8, la=(4, 0, -9), lf=-8, rl=(-4, 0, 7), rs=4, ll=(3, 0, -7), ls=4)
loop('lesson_rival', 4000, [(0, pose(**won), LIN), (2000, mix(won, chest=(-2, 0, 0), head=(6, 0, 0)), IO), (4000, pose(**won), IO)])
clip('lesson_brace', 6000, [
    (0, pose(**won), LIN), (500, mix(won, head=(-12, 0, 0), chest=(-8, 0, 0), ra=(10, 0, 18), la=(10, 0, -18)), OE), (2400, mix(won, head=(-10, 0, 0), chest=(-6, 0, 0), rl=(14, 0, 8), rs=10, ra=(-10, 0, 20), rf=-30, la=(-6, 0, -18), lf=-26), IO),
    (4200, mix(won, head=(-4, 0, 0), chest=(12, 0, 0), rl=(18, 0, 9), rs=14, ll=(-24, 0, -9), ls=34, ra=(-88, -34, 0), rf=-70, la=(-84, 34, 0), lf=-74), OE), (6000, mix(won, head=(6, 0, 0), chest=(16, 0, 0), rl=(20, 0, 9), rs=16, ll=(-28, 0, -9), ls=40, ra=(-92, -36, 0), rf=-76, la=(-90, 36, 0), lf=-78), IO)], hold=True)
# ------------------------------------------------------------------ "Seven Palms": you, hands in your pockets
pocket = dict(ra=(14, 0, 15), rf=-34, la=(14, 0, -15), lf=-34)
walk('shore_walk', 900, reach=0.86, lean=-3, head=-3, **pocket)
walk('shore_walk_tilt', 900, reach=0.86, lean=-3, head=-2, tilt=15, **pocket)
idle = dict(easy, head=(-2, 0, 13), chest=(-4, 0, 0), hips=(0, 0, -1))
over = dict(idle, head=(-3, 62, 6), chest=(-5, 22, 0), hips=(0, 6, 0))
beck = dict(over, ra=(-24, 10, 34), rf=-108, rh=(0, 30, 0))
clip('shore_still', 13000, [
    (0, pose(**idle), LIN), (1000, mix(idle, head=(-3, 0, 12)), IO), (2500, mix(idle, head=(-4, 4, 10)), IO), (3300, pose(**over), IO), (4700, mix(over, head=(-6, 60, 10)), IO), (5700, mix(over, head=(-2, 60, 4)), IO),
    (6300, pose(**beck), IO), (6850, mix(beck, ra=(-24, 10, 40), rf=-122, rh=(-20, 30, 0)), IO), (7050, mix(idle, chest=(0, -14, 0), hips=(0, -4, 0), head=(0, 10, 0), ra=(-70, -30, 6), rf=-24, rh=(20, 0, 0)), OE),
    (7600, mix(idle, chest=(-1, -14, 0), head=(4, -6, 4), ra=(-62, -30, 6), rf=-28, rh=(20, 0, 0)), IO), (8800, mix(idle, head=(6, -8, 6)), IO), (11000, mix(idle, head=(-1, 0, 4)), IO), (13000, mix(idle, head=(-3, 0, 2)), IO)], hold=True, blendIn=160)
# A hand out, lazily; what is in front of it leans in. Then it shuts.
hold_ = dict(easy, head=(0, -14, 3), chest=(-1, 14, 0), hips=(0, 5, 0), ra=(-78, -14, 4), rf=-14, rh=(-34, 0, 0))
clip('shore_draw', 11600, [
    (0, mix(idle, head=(-3, 0, 2)), LIN), (560, pose(**hold_), OE), (1700, mix(hold_, ra=(-80, -14, 4), head=(1, -14, 5)), IO), (3000, mix(hold_, ra=(-77, -13, 4), rh=(-30, 0, 6)), IO), (4600, mix(hold_, ra=(-80, -15, 4), head=(-1, -15, 7)), IO),
    (6500, mix(hold_, ra=(-78, -14, 4), rf=-18), IO), (7700, mix(hold_, ra=(-74, -14, 4), rf=-30, rh=(-10, 0, 0)), IO), (7900, mix(hold_, ra=(-78, -14, 4), rf=-20, rh=(34, 0, 0), chest=(0, 18, 0)), OE),
    (8200, mix(hold_, ra=(-84, -20, 10), rf=-22, rh=(10, 0, 0), chest=(-5, 20, 0), head=(-6, -16, 6)), IO), (9400, mix(easy, head=(-8, 24, 4), chest=(-4, 0, 0)), IO), (11600, mix(easy, head=(-2, 0, 0), chest=(-4, 0, 0)), IO)], hold=True, blendIn=160)
# The glasses, up the nose a little, with one finger.
push, pushed = reach(mix(easy, head=(6, 0, 0), chest=(-3, 0, 0)), 'right', (0.8, 26.4, 6.8)), reach(mix(easy, head=(-2, 0, 0), chest=(-4, 0, 0)), 'right', (0.6, 27.8, 6.6))
clip('shore_glasses', 2300, [(0, mix(easy, head=(-2, 0, 0), chest=(-4, 0, 0)), LIN), (620, push, IO), (900, push, LIN), (1200, pushed, OE), (1550, pushed, LIN), (2300, mix(easy, head=(-3, 0, 0), chest=(-4, 0, 0)), IO)], hold=True, blendIn=160)
clip('shore_bored', 1200, [(0, mix(easy, head=(-3, 0, 0), chest=(-4, 0, 0)), LIN), (500, mix(easy, head=(-8, 6, 9), chest=(-6, 0, 0)), IO), (1200, mix(easy, head=(4, -14, 5), chest=(-3, 0, 0)), IO)], hold=True, blendIn=160)
# Years on, at the window. One hand to the glasses; off; and a look at them.
clip('shore_room', 3000, [(0, mix(easy, head=(-2, 0, 0)), LIN), (3000, mix(easy, head=(1, 0, 0), chest=(-4, -3, 1)), IO)], hold=True, blendIn=0)
take, away = reach(mix(easy, head=(2, 0, 0)), 'right', (3.6, 27.6, 5.6)), reach(mix(easy, head=(6, 0, 0)), 'right', (4.2, 25.2, 9.4))
low = reach(mix(easy, head=(26, -8, 2), chest=(3, -2, 0)), 'right', (2.4, 19.5, 8.6))
up_ = dict(easy, head=(-5, 0, 2), chest=(-4, 0, 0), ra=(-14, -8, 9), rf=-40)
clip('shore_unshade', 5000, [(0, mix(easy, head=(1, 0, 0), chest=(-4, -3, 1)), LIN), (560, take, IO), (760, take, LIN), (1150, away, IO), (1700, low, IO), (2700, low, LIN), (3150, pose(**up_), IO), (5000, mix(up_, head=(-6, 0, 3)), IO)], hold=True, blendIn=120)
# The cloth: off the table; both hands to it; up over the eyes, round, knotted behind. And then the look of them.
on_table = reach(mix(easy, head=(24, 16, 0), chest=(16, 6, 0), hips=(4, 0, 0)), 'right', (10.0, 18.2, 12.6))
wear, tie = dict(easy, chest=(-1, 0, 0), hips=(0, 0, 0), head=(8, 0, 0)), dict(easy, chest=(2, 0, 0), hips=(0, 0, 0), head=(16, 0, 0))
both = lambda p, r: reach(reach(p, 'right', r), 'left', (-r[0], r[1], r[2]))
front, eyes = both(mix(wear, head=(18, 0, 0)), (2.6, 20, 8)), both(mix(wear, head=(6, 0, 0)), (3.4, 27.5, 6.2))
round_, knot, knot2 = both(mix(tie), (6.2, 27.8, 0.5)), both(mix(tie), (3.6, 27.5, -3.5)), both(mix(tie, head=(17, 0, 2)), (4.6, 28.2, -3.0))
sure = dict(easy, head=(-5, 0, 7), chest=(-5, 0, 0))
clip('shore_blindfold', 8300, [
    (0, mix(up_, head=(-6, 0, 3)), LIN), (620, on_table, IO), (900, on_table, LIN), (1500, front, IO), (1900, front, LIN), (2300, eyes, IO), (2450, eyes, LIN), (2750, round_, IO), (3050, knot, IO), (3230, knot2, IO), (3400, knot, IO), (3560, knot2, OE),
    (4200, mix(easy, head=(2, 0, 0), chest=(-3, 0, 0), ra=(-10, 0, 14), rf=-36, la=(-10, 0, -14), lf=-36), IO), (4900, mix(easy, head=(-3, 0, 2), chest=(-4, 0, 0)), IO), (5600, pose(**sure), IO), (8300, mix(sure, head=(-6, 0, 9)), IO)], hold=True, blendIn=140)
# The two with you; they have seen it before.
walk('line_stroll_slow', 900, reach=0.86, lean=0, swing=14, head=-3)
loop('shore_amused', 3600, [(0, mix(stand, chest=(-4, 0, 0), ra=(-46, -44, 4), rf=-94, la=(-42, 46, -4), lf=-98), LIN),
    (1800, mix(stand, chest=(-6, 2, 0), head=(-6, 0, 5), ra=(-46, -44, 4), rf=-94, la=(-42, 46, -4), lf=-98), IO), (3600, mix(stand, chest=(-4, 0, 0), ra=(-46, -44, 4), rf=-94, la=(-42, 46, -4), lf=-98), IO)])
# And the others. Run at you with an oar; it will not go the last hand's width; it goes on not going.
walk('thug_run', 460, reach=1.45, lean=13, swing=34, head=-8, ra=(-70, -20, 14), rf=-80, la=(-64, 26, -10), lf=-84)
up2 = dict(chest=(-12, 16, 0), hips=(-4, 6, 0), head=(6, -10, 0), ra=(-160, -8, 10), rf=-52, la=(-150, 22, -4), lf=-62, rl=(-22, 0, 5), rs=26, ll=(18, 0, -5), ls=10)
hit = dict(rh=(72, 0, 0), chest=(12, -8, 0), hips=(6, -4, 0), head=(-6, 4, 0), ra=(-104, -16, 6), rf=-16, la=(-100, 26, -4), lf=-26, rl=(-30, 0, 5), rs=30, ll=(22, 0, -5), ls=12)
push_ = [(560 + 260 * i, mix(hit, chest=(12 + 5 * (i % 2), -8, 2 * (-1) ** i), ra=(-104 + 3 * (i % 2), -16, 6), head=(-6 + 6 * (i % 2), 4, 0)), IO) for i in range(1, 24)]
clip('thug_swing', 7200, [(0, pose(**up2), LIN), (300, mix(up2, chest=(-15, 20, 0)), IO), (500, pose(**hit), IE), (560, mix(hit, chest=(11, -8, 0), ra=(-108, -16, 6)), OE)] + push_ + [(7200, pose(**hit), IO)], hold=True, blendIn=60)
def tipped(pitch, y=0.0, **k):
    p = pose(**k)
    p['root'] = {'rot': [pitch, 0, 0], 'pos': [0, y, 0]}
    return p


loose = dict(ra=(-140, 0, 24), rf=-20, la=(-134, 0, -28), lf=-24, rl=(20, 0, 8), rs=24, ll=(8, 0, -8), ls=40, head=(-22, 0, 0), chest=(-14, 0, 0))
flat = dict(ra=(-150, 0, 34), rf=-46, la=(-160, 0, -26), lf=-30, rl=(0, 0, 9), rs=6, ll=(0, 0, -10), ls=16, head=(-4, 40, 0), chest=(0, 0, 0))
clip('thug_yanked', 1200, [(0, pose(**hit), LIN), (200, tipped(38, 1, **loose), OE), (620, tipped(74, 1, **loose), IO), (900, tipped(86, 2.4, **flat), IE), (1200, tipped(86, 2.2, **dict(flat, chest=(2, 0, 0))), OE)], hold=True, blendIn=40)
clip('thug_down', 6000, [(0, tipped(86, 2.2, **flat), LIN), (1800, tipped(86, 2.2, **flat), LIN), (2600, tipped(80, 2.4, **dict(flat, head=(-26, 10, 0), chest=(-10, 0, 0), ra=(-120, 0, 30), rf=-80)), IO), (3600, tipped(86, 2.2, **flat), IE), (6000, tipped(86, 2.2, **flat), LIN)], hold=True, blendIn=40)
# The next: arms wide, coming on; then the heels dug in, and it does no good.
clip('thug_dragged', 5400, [
    (0, pose(ra=(-60, 0, 40), rf=-40, la=(-60, 0, -40), lf=-40, rl=(-14, 0, 9), rs=16, ll=(14, 0, -9), ls=14, chest=(10, 0, 0)), LIN), (420, pose(ra=(-74, 0, 30), rf=-20, la=(-70, 0, -32), lf=-24, rl=(-34, 0, 10), rs=12, ll=(-20, 0, -10), ls=10, chest=(-10, 0, 0), head=(10, 0, 0), z=-3), OE),
    (1500, pose(ra=(-96, 0, 18), rf=-8, la=(-88, 0, -22), lf=-12, rl=(-44, 0, 10), rs=8, ll=(-32, 0, -10), ls=6, chest=(-16, 0, 0), head=(14, 0, 0), z=-5), IO), (3000, pose(ra=(-104, 0, 12), rf=-4, la=(-96, 0, -16), lf=-8, rl=(-52, 0, 10), rs=6, ll=(-40, 0, -10), ls=6, chest=(-20, 0, 4), head=(16, 0, 0), z=-6), IO),
    (3700, tipped(40, 2, **dict(loose, ra=(-170, 0, 10), la=(-164, 0, -12), rl=(26, 0, 8), ll=(34, 0, -8))), IO), (5400, tipped(52, 2, **dict(loose, ra=(-176, 0, 8), la=(-168, 0, -10), rl=(36, 0, 10), ll=(28, 0, -12), rs=30, ls=16)), IO)], hold=True, blendIn=100)
clip('thug_flung', 2100, [(0, tipped(52, 2, **loose), LIN), (100, tipped(10, 0, **dict(loose, chest=(30, 0, 0), rl=(-60, 0, 8), ll=(-50, 0, -8))), OE), (500, tipped(-120, 0, **dict(loose, chest=(20, 0, 0), rl=(-40, 0, 12), ll=(-20, 0, -12))), IO),
    (1100, tipped(-300, 0, **loose), LIN), (2100, tipped(-520, 0, **loose), LIN)], hold=True, blendIn=0)
ready = dict(chest=(9, 14, 0), hips=(0, 6, 0), head=(-4, -14, 0), ra=(-52, -10, 12), rf=-66, la=(-58, 18, -10), lf=-72, rl=(12, 0, 7), rs=14, ll=(-20, 0, -7), ls=26)
loop('thug_ready', 1500, [(0, pose(**ready), LIN), (750, mix(ready, chest=(11, 15, 0), ls=30, rs=18, head=(-5, -12, 0)), IO), (1500, pose(**ready), IO)])
loop('thug_back', 1100, [(0, mix(ready, rl=(16, 0, 7), rs=10, ll=(-18, 0, -7), ls=18, ra=(-70, -10, 14), la=(-74, 18, -12), chest=(-4, 6, 0)), LIN), (550, mix(ready, rl=(-14, 0, 7), rs=22, ll=(10, 0, -7), ls=12, ra=(-72, -10, 14), la=(-70, 18, -12), chest=(-6, -4, 0)), IO),
    (1100, mix(ready, rl=(16, 0, 7), rs=10, ll=(-18, 0, -7), ls=18, ra=(-70, -10, 14), la=(-74, 18, -12), chest=(-4, 6, 0)), IO)])
print('sanctum clips written:', len(os.listdir(OUT)))

# ------------------------------------------------------------------ "The Final Draw": the other one, in no hurry at all
walk('foe_stroll', 1500, reach=0.72, lean=-3, swing=9, head=3)
calm = dict(head=(5, 0, 0), chest=(-3, 0, 0), ra=(3, 0, 8), rf=-10, la=(3, 0, -8), lf=-10, rl=(-4, 0, 6), rs=4, ll=(4, 0, -6), ls=4)
loop('foe_stand', 4400, [(0, pose(**calm), LIN), (2200, mix(calm, chest=(-1.5, 0, 0), head=(6, 0, 4)), IO), (4400, pose(**calm), IO)])
caught = reach(mix(calm, chest=(-2, -22, 0), hips=(0, -8, 0), head=(9, 14, 0), rl=(-10, 0, 7), rs=6, ll=(9, 0, -7), ls=6), 'left', (-0.6, 15.2, 11.2))
clip('foe_catch', 6400, [(0, pose(**calm), LIN), (90, caught, OE), (6400, caught, IO)], hold=True, blendIn=0)
shoved = reach(mix(calm, chest=(6, -34, 0), hips=(0, -14, 0), head=(6, 24, 0), rl=(12, 0, 7), rs=8, ll=(-20, 0, -7), ls=16), 'left', (-0.6, 15.6, 13.0))
clip('foe_shove', 3000, [(0, caught, LIN), (90, shoved, OE), (700, shoved, IO), (1500, mix(calm, head=(9, 0, 0)), IO), (3000, mix(calm, head=(7, 0, 5)), IO)], hold=True, blendIn=0)

# ------------------------------------------------------------------ "The Last Course": you, who only came to eat
walk('course_walk', 900, reach=0.84, lean=1, swing=15, head=-2)
walk('course_hurry', 640, reach=1.12, lean=8, swing=26, head=0)
walk('course_run', 480, reach=1.5, lean=17, swing=40, head=-10)
brow = reach(pose(head=(2, 0, 0), chest=(2, 0, 0)), 'right', (3.6, 32.6, 6.2))
walk('course_shade', 900, reach=0.8, lean=2, head=3, ra=tuple(brow['rightArm']['rot']), rf=brow['rightForearm']['rot'][0], rh=(0, 0, 0))
over_ = reach(pose(head=(22, 0, 0), chest=(24, 0, 0)), 'right', (1.0, 27.0, 5.6))
gale = reach(pose(head=(16, 8, 0), chest=(16, -8, 0)), 'left', (0.6, 26.0, 8.0))
walk('course_wind', 860, reach=0.92, lean=17, swing=10, head=12, look=6, la=tuple(gale['leftArm']['rot']), lf=gale['leftForearm']['rot'][0], ra=(22, 0, 14), rf=-20)
# In out of it: up at the lights, and along the counter.
stand_ = dict(rl=(-4, 0, 4), rs=5, ll=(7, 0, -4), ls=5)
clip('course_look', 700, [(0, pose(chest=(1, 0, 0), ra=(4, 0, 7), rf=-14, la=(-4, 0, -7), lf=-14, **stand_), LIN), (320, pose(head=(-16, 22, 0), chest=(-3, 8, 0), ra=(2, 0, 9), rf=-18, la=(-6, 0, -8), lf=-16, **stand_), IO),
                          (700, pose(head=(-14, 26, 3), chest=(-3, 9, 0), ra=(2, 0, 9), rf=-18, la=(-6, 0, -8), lf=-16, **stand_), IO)], hold=True)
# The first one goes, right over their head.
low_ = dict(chest=(26, -10, 0), hips=(8, 0, 0), head=(22, 14, -6), rl=(-52, 0, 7), rs=72, ll=(-12, 0, -8), ls=52)
cower = reach(pose(**dict(low_, la=(-104, 40, -10), lf=-104)), 'right', (0.6, 21.5, 8.6))
clip('course_flinch', 1300, [(0, pose(head=(-14, 26, 3), chest=(-3, 9, 0), ra=(2, 0, 9), rf=-18, la=(-6, 0, -8), lf=-16, **stand_), LIN), (130, cower, OE), (420, mix(low_, ra=tuple(cower['rightArm']['rot']), rf=cower['rightForearm']['rot'][0], la=(-104, 40, -10), lf=-104, head=(20, 16, -8)), IO),
                             (900, mix(low_, chest=(18, -4, 0), head=(-6, -24, 0), ra=tuple(cower['rightArm']['rot']), rf=cower['rightForearm']['rot'][0], la=(-70, 30, -8), lf=-96, rl=(-34, 0, 6), rs=46, ll=(-2, 0, -7), ls=34), IO),
                             (1300, mix(low_, chest=(22, 0, 0), head=(16, 0, 0), ra=tuple(over_['rightArm']['rot']), rf=over_['rightForearm']['rot'][0], la=(-70, 30, -8), lf=-96, rl=(-26, 0, 5), rs=30, ll=(12, 0, -5), ls=20), IO)], hold=True, blendIn=40)
# The barber's chair has them. In at the knees, twice round with their feet out, held by both wrists, the dryer down over their
# eyes; it has far too much; and then it is quiet, and there is something on their head.
def seat(k=0.0, rise=0.0, legs=0.0, **more):
    p = pose(**dict(dict(chest=(-6, 0, 0), hips=(0, 0, 0), head=(4, 0, 0), rl=(-86 - legs, 0, 8), rs=78 - legs * 0.7, ll=(-86 - legs, 0, -8), ls=78 - legs * 0.7), **more))
    p['root'] = {'pos': [0, round(1.0 + rise, 2), -1.4]}
    for side, m in (('right', 1), ('left', -1)):
        reach(p, side, (m * 6.3, 16.2 + rise + k, 2.2), tries=2500)
        p[side + 'Hand'] = {'rot': [-20, 0, 0]}
    return p
sat, flung, eyes = seat(), seat(legs=26, chest=(-16, 0, 6), head=(-14, 0, 14)), seat(chest=(-4, 0, 0), head=(-18, 0, 0))
tug = lambda s: seat(chest=(6, 12 * s, 0), head=(-10, 22 * s, 6 * s), rise=0.5)
buzz = [(1420 + 70 * i, seat(legs=16 + 5 * (-1) ** i, rise=0.5 * (i % 2), chest=(-9 + 2 * (-1) ** i, 0, 3 * (-1) ** i), head=(-3, 5 * (-1) ** i, 4 * (-1) ** (i // 2))), LIN) for i in range(14)]
clip('course_seat', 3400, [(0, seat(legs=10, chest=(22, 0, 0), head=(26, 0, 0)), LIN), (140, flung, OE), (650, seat(legs=30, chest=(-12, 0, -8), head=(-8, 0, -14)), IO), (1050, tug(1), IO), (1240, tug(-1), IO), (1380, seat(chest=(-8, 0, 0), head=(-4, 0, 0)), OE)] + buzz +
     [(2440, seat(rise=0.8, legs=22, chest=(-14, 0, 0), head=(-8, 0, 0)), OE), (2640, sat, IO), (2800, eyes, IO), (3050, eyes, LIN), (3180, seat(chest=(2, 0, 0), head=(6, 0, 0)), IO), (3400, seat(rise=2.5, chest=(16, 0, 0), head=(4, 0, 0)), IE)], hold=True, blendIn=60)
# What was that. (They come round as they straighten.)
clip('course_round', 700, [(0, pose(chest=(20, 0, 0), head=(14, 0, 0), ra=(-60, -16, 10), rf=-80, la=(-60, 20, -10), lf=-84, rl=(-20, 0, 5), rs=26, ll=(12, 0, -5), ls=18), LIN),
                           (260, pose(chest=(4, 12, 0), head=(-4, 18, 0), ra=(-20, 0, 20), rf=-50, la=(-26, 0, -18), lf=-46, rl=(8, 0, 7), rs=10, ll=(-12, 0, -7), ls=12), OE), (700, pose(chest=(5, 0, 0), head=(0, 0, 0), ra=(-14, 0, 14), rf=-40, la=(-16, 0, -14), lf=-38, rl=(6, 0, 6), rs=8, ll=(-10, 0, -6), ls=10), IO)], hold=True, blendIn=60)
# A hand on each side of the doorway, and out, and down. It is all going; each one that goes nearer, they draw in a little.
sill = dict(chest=(12, 0, 0), hips=(5, 0, 0), head=(16, 0, 0), ra=(-58, 0, 52), rf=-46, la=(-58, 0, -52), lf=-46, rh=(-24, 0, 0), lh=(-24, 0, 0), rl=(-14, 0, 6), rs=16, ll=(12, 0, -6), ls=8)
clip('course_sill', 3100, [(0, pose(chest=(8, 0, 0), ra=(-30, 0, 20), rf=-40, la=(-30, 0, -20), lf=-40, rl=(-16, 0, 4), rs=14, ll=(12, 0, -4), ls=10), LIN), (240, pose(**sill), OE), (900, mix(sill, head=(8, 0, 0), chest=(14, 0, 0)), IO),
                           (1500, mix(sill, head=(14, -10, 0), chest=(13, -4, 0)), IO), (2100, mix(sill, head=(22, 6, 0), chest=(15, 3, 0)), IO), (2700, mix(sill, head=(30, 0, 0), chest=(15, 0, 0)), IO), (3100, mix(sill, head=(34, 0, 0), chest=(16, 0, 0)), IO)], hold=True, blendIn=100)
# The one under their toes.
clip('course_start', 800, [(0, mix(sill, head=(34, 0, 0), chest=(16, 0, 0)), LIN), (150, pose(chest=(-14, 0, 0), head=(26, 0, 0), ra=(-54, 0, 58), rf=-30, la=(-50, 0, -62), lf=-26, rl=(-34, 0, 6), rs=20, ll=(16, 0, -6), ls=22, z=-1), OE),
                           (420, pose(chest=(-6, 0, 0), head=(18, 0, 0), ra=(-34, 0, 40), rf=-34, la=(-30, 0, -42), lf=-30, rl=(-18, 0, 6), rs=20, ll=(14, 0, -6), ls=20), IO), (800, pose(chest=(8, 0, 0), head=(4, 0, 0), ra=(-20, 0, 18), rf=-60, la=(-20, 0, -18), lf=-60, rl=(-20, 0, 5), rs=24, ll=(14, 0, -5), ls=20), IO)], hold=True, blendIn=40)
# The end of the pier. One foot; the other; it comes up through them, and they look at the hand it goes to; the arm comes up; and
# then not a hair moves. (0 is six ticks before the first foot is down.)
foot1 = pose(chest=(14, 4, 0), head=(6, 0, 0), ra=(16, 0, 18), rf=-30, la=(-30, 0, -20), lf=-40, rl=(20, 0, 6), rs=16, ll=(-36, 0, -6), ls=18)
foot1b = pose(chest=(16, 10, 0), hips=(4, 6, 0), head=(4, -8, 0), ra=(18, 0, 22), rf=-34, la=(-24, 0, -24), lf=-40, rl=(20, 0, 7), rs=30, ll=(-32, 0, -8), ls=36)
wide = dict(hips=(0, 14, 0), rl=(24, 0, 14), rs=12, ll=(-28, 0, -12), ls=26)
felt = mix(wide, chest=(6, 26, 0), head=(12, -22, 4), ra=(12, 0, 14), rf=-26, la=(-20, -6, -22), lf=-30)
seen = reach(mix(wide, chest=(2, 24, 0), head=(13, -8, 6), ra=(12, 0, 16), rf=-24), 'left', (-3.4, 20.5, 10.2))
seen['leftHand'] = {'rot': [-10, 0, 40]}
shut = {k: dict(v) for k, v in seen.items()}
shut['leftHand'], shut['head'] = {'rot': [26, 0, 20]}, {'rot': [14, -10, 4]}
# (It leaves from the hair: fists drawn back, chin level, and all of them behind it.)
aim = dict(wide, chest=(10, 14, 0), head=(-14, -27, 0), ra=(34, 0, 24), rf=-78, la=(30, 0, -26), lf=-82)
sweep1 = reach(mix(wide, chest=(4, 18, 0), head=(10, -27, 6), ra=(12, 0, 16), rf=-24), 'left', (-4.4, 31.0, 9.0))
sweep2 = reach(mix(wide, chest=(-2, 18, 0), head=(-6, -27, 4), ra=(12, 0, 16), rf=-24), 'left', (-6.0, 31.8, -1.0))
clip('course_plant', 9300, [
    (0, foot1, LIN), (300, foot1, IE), (400, foot1b, OE), (760, mix(wide, chest=(12, 18, 0), head=(4, -16, 0), ra=(8, 0, 30), rf=-20, la=(-14, 0, -34), lf=-26, rl=(-6, 0, 10), rs=30), IO), (900, mix(wide, chest=(13, 22, 0), hips=(4, 14, 0), head=(6, -18, 0), ra=(6, 0, 32), rf=-24, la=(-12, 0, -34), lf=-30, rs=22, ls=34), OE),
    (1500, felt, IO), (2400, seen, IO), (3200, seen, LIN), (3700, shut, OE), (4400, shut, LIN), (4900, sweep1, IO), (5400, sweep2, IO), (6000, mix(aim, chest=(-2, 14, 0), head=(-6, -27, 0)), IO), (6600, pose(**aim), OE), (9300, mix(aim, chest=(11, 14, 0), head=(-15, -27, 0)), LIN)], hold=True, blendIn=120)
# All of it. They are pushed, and do not go; and it goes on.
shot = dict(aim, chest=(2, 14, 0), hips=(-6, 14, 0), head=(-19, -27, 0), ra=(46, 0, 30), rf=-60, la=(42, 0, -32), lf=-64, rl=(28, 0, 14), rs=6, ll=(-34, 0, -12), ls=34, z=-2.4)
shake = [(300 + 90 * i, mix(shot, chest=(2 + 1.4 * (-1) ** i, 14 + (i % 3 - 1), 0), head=(-19 - 1.4 * (-1) ** i, -27, 0), la=(42 + 3 * (-1) ** i, 0, -32), z=-2.4 - 0.04 * i), IO) for i in range(50)]
clip('course_shot', 4900, [(0, mix(aim, chest=(11, 14, 0), head=(-15, -27, 0)), LIN), (100, mix(aim, chest=(17, 14, 0), head=(-10, -27, 0), z=-1.0), IE), (170, pose(**shot), OE)] + shake + [(4900, mix(shot, z=-4.2), IO)], hold=True, blendIn=0)
# Empty. The arm is the last to know.
tired = dict(wide, chest=(10, 18, 0), hips=(2, 10, 0), head=(-8, -18, 4), ra=(6, 0, 12), rf=-14, la=(-6, 0, -16), lf=-20, rl=(18, 0, 10), rs=14, ll=(-20, 0, -9), ls=26)
clip('course_spent', 5600, [(0, mix(shot, z=-4.2), LIN), (600, mix(shot, z=-3), IO), (1900, mix(aim, chest=(12, 14, 0), z=-2, head=(-12, -27, 0), ra=(20, 0, 20), rf=-50, la=(18, 0, -22), lf=-52), IO), (2800, pose(**tired), IO),
                            (3700, mix(tired, chest=(14, 14, 0), head=(0, -12, 0), la=(-10, 0, -12), lf=-14), IO), (4600, pose(chest=(3, 4, 0), head=(-16, -8, 4), ra=(4, 0, 9), rf=-12, la=(2, 0, -9), lf=-12, rl=(8, 0, 6), rs=8, ll=(-10, 0, -6), ls=10), IO),
                            (5600, pose(chest=(1, 0, 0), head=(-10, 30, 3), ra=(3, 0, 8), rf=-12, la=(2, 0, -8), lf=-12, rl=(4, 0, 5), rs=6, ll=(-6, 0, -5), ls=7), IO)], hold=True, blendIn=0)
# At the table. The left hand on the lid, that nobody has got off in years; round; up, and laid by; and the right one goes in.
S_ = 0.9375 / 16
on_jar = lambda x, y, z: ((2 - x) / S_, y / S_, (z - 12.27) / S_)     # a spot in the place's terms, as they have it from where they stand
at_t = dict(chest=(12, 0, 0), hips=(3, 0, 0), head=(6, 0, 0), rl=(-6, 0, 4), rs=8, ll=(9, 0, -4), ls=5, ra=(4, 0, 8), rf=-16, la=(4, 0, -8), lf=-16)
lid = reach(mix(at_t), 'left', on_jar(2.02, 1.45, 12.95))
turned = reach(mix(at_t, chest=(13, 9, 0), head=(6, -8, 3)), 'left', on_jar(2.02, 1.47, 12.95))
lifted = reach(mix(at_t, chest=(8, 6, 0), head=(2, -4, 0)), 'left', on_jar(2.14, 1.66, 12.90))
laid = reach(mix(at_t, chest=(15, -4, 0), head=(5, 6, 0)), 'left', on_jar(2.34, 1.05, 12.86))
wrist = lambda p, y: dict(p, leftHand={'rot': [-8, y, 0]})
def also_right(p, xyz):
    return reach({k: dict(v) for k, v in p.items()}, 'right', on_jar(*xyz))
near_ = also_right(laid, (1.94, 1.50, 12.90))
into = also_right(laid, (1.98, 1.36, 12.97))
out_of = reach(reach(mix(at_t, chest=(5, -4, 0), head=(2, 2, 0)), 'right', (3.0, 21.5, 9.2)), 'left', on_jar(2.34, 1.05, 12.86))
keys = [(0, pose(**dict(at_t, chest=(2, 0, 0), head=(-2, 0, 0))), LIN), (450, mix(at_t, la=(-30, 8, -10), lf=-40), IO), (700, wrist(lid, 30), OE), (820, wrist(lid, 30), LIN), (1450, wrist(turned, -50), IO), (1580, wrist(turned, -50), LIN),
        (1780, wrist(lifted, -40), IO), (2000, wrist(laid, -30), IO), (2060, wrist(laid, -30), LIN), (2280, near_, IO), (2500, into, OE), (2620, into, LIN), (3000, out_of, IO), (3800, mix(at_t, chest=(1, 0, 0), head=(0, 6, 0), ra=tuple(out_of['rightArm']['rot']), rf=out_of['rightForearm']['rot'][0]), IO)]
clip('course_open', 3800, keys, hold=True, blendIn=140)
def path(side, a, b, n=6):
    """Where a hand is between two keys of a clip, in the place's terms: what it carries goes with it."""
    (t0, p, _), (t1, q, e) = a, b
    for i in range(n + 1):
        k = i / n
        k = k * k * (3 - 2 * k)
        m = {bn: {c: [u + (v - u) * k for u, v in zip(p[bn].get(c, [0, 0, 0]), q[bn].get(c, [0, 0, 0]))] for c in ('rot', 'pos')} for bn in p}
        g = to_author(hand_frame(fk(m), side)[0]) * S_
        yield round(2 - g[0], 3), round(g[1], 3), round(12.27 + g[2], 3)
print('the lid goes', list(path('left', keys[5], keys[6])), list(path('left', keys[6], keys[7])))
print('the comb is met at', next(path('right', keys[10], keys[11])))
g = to_author(hand_frame(fk(pose(**shot)), 'left')[0]) * S_
print('it leaves the hand (it is the hair that fires) at', [round(float(v), 3) for v in (-g[0], g[1], 14.2 + g[2])])
g = to_author(hand_frame(fk(pose(**aim)), 'left')[0]) * S_
print('it gathers at', [round(float(v), 3) for v in (-g[0], g[1], 14.2 + g[2])], 'and is looked at in', [round(float(v), 3) for v in (lambda h: (-h[0], h[1], 14.2 + h[2]))(to_author(hand_frame(fk(seen), 'left')[0]) * S_)])
for what, p in (('gathers', aim), ('leaves', shot)):
    h = fk(pose(**p))['head']
    g = to_author(h[:3, :3] @ np.array([0, -8.3, -11.9]) + h[:3, 3]) * S_
    print('the tip of the hair, where it', what, [round(float(v), 3) for v in (-g[0], g[1], 14.2 + g[2])])
# Through the hair, front to back, twice, the other hand after it; then the sea.
ease_ = dict(chest=(-4, 0, 0), head=(-4, 0, 0), rl=(-3, 0, 5), rs=4, ll=(6, 0, -5), ls=4, ra=(4, 0, 8), rf=-14, la=(4, 0, -9), lf=-16)
stroke = lambda r, l, **k: reach(reach(mix(ease_, **k), 'right', r), 'left', l)
f1, m1, b1 = stroke((5.8, 32.0, 8.0), (-4.8, 28.6, 4.4), head=(4, 0, 0)), stroke((6.0, 33.4, 0.6), (-5.4, 31.0, 0.4), head=(2, 0, 0)), stroke((4.8, 31.2, -5.6), (-4.6, 29.8, -5.0), head=(-4, 0, 0))
clip('course_comb', 3600, [(0, mix(ease_, chest=(1, 0, 0), head=(0, 6, 0), ra=tuple(out_of['rightArm']['rot']), rf=out_of['rightForearm']['rot'][0]), LIN), (420, f1, IO), (700, m1, IO), (950, b1, OE), (1250, f1, IO), (1530, m1, IO), (1800, b1, OE), (1950, b1, LIN),
                           (2500, mix(ease_, head=(-9, 0, 5), chest=(-6, 0, 0), ra=(-22, -6, 14), rf=-64), IO), (3600, mix(ease_, head=(-8, 0, 7), chest=(-5, 0, 0), ra=(-20, -6, 14), rf=-60), IO)], hold=True, blendIn=120)

# ------------------------------------------------------------------ "Pure Love": Rika at her full height, on her own rig
BIG = 2.6 * 0.85 / 16
HERS = (0.0, 0.0, -2.7)


def in_court(x, y, z):
    """A place in the court (blocks), on her rig, standing where sanctum/PureLove.java has her."""
    return np.array([-(x - HERS[0]) / BIG, (y - HERS[1]) / BIG, -(z - HERS[2]) / BIG])


def both_hands(p, near_x, far_x, name=''):
    """Pose p with the hollows of her hands at two places (``near_x``: the hand on the scene's +x side)."""
    p = {k: dict(v) for k, v in p.items()}
    for side, m, to, guess in (('right', -1, near_x, (-40, 0, 6)), ('left', 1, far_x, (-40, 0, -6))):
        names, hollow = (side + '_upper_arm', side + '_forearm'), (m * (18 if m < 0 else 20), 13.5 if m < 0 else 32.5, -12.5 if m < 0 else -15.5)

        def miss(v):
            q = dict(p, **{names[0]: {'rot': (v[0], v[1], v[2])}, names[1]: {'rot': (v[3], v[4], 0)}})
            at, _ = rika_at(q, side + '_hand', hollow)
            return np.concatenate([at - to, (v - np.array([*guess, -10, 0])) * 0.015])
        v, damp = np.array([*guess, -10.0, 0]), 1.0
        for _ in range(200):
            e = miss(v)
            j = np.stack([(miss(v + d) - e) / 0.01 for d in np.eye(5) * 0.01], 1)
            step = np.linalg.solve(j.T @ j + damp * np.eye(5) * 0.01, -j.T @ e)
            v, damp = (v + step, damp * 0.5) if (miss(v + step) ** 2).sum() < (e ** 2).sum() else (v, damp * 3)
        p[names[0]], p[names[1]] = {'rot': (v[0], v[1], v[2])}, {'rot': (v[3], v[4], 0)}
        print(name, side, 'hand', round(float(np.linalg.norm(rika_at(p, side + '_hand', hollow)[0] - to)) * BIG, 2), 'blocks off', np.round(v))
    return p


def hers(bend, head, jaw, near_x, far_x, name='', sway=0.0, curl=0.0):
    p = both_hands(her_pose(bend, head, jaw, 0, sway), in_court(*near_x), in_court(*far_x), name)
    for side in ('right', 'left'):
        for f in (1, 2, 3, 4):
            p[f'{side}_finger_{f}'] = {'rot': (curl, 0, 0)}
    return p


# Up out of the dark with her arms over her head; they come down and round; and there she stays, breathing, over them.
round_ = lambda b=0.0, s=0.0: hers(34 + b, (6, 0, s), 4 + b, (2.1, 1.0 + b * 0.03, 1.7), (-2.1, 1.0 + b * 0.03, 1.7), 'round', s * 0.3, 18)
rise = hers(-6, (-24, 0, 0), 26, (4.2, 8.4, -3.2), (-4.2, 8.4, -3.2), 'rise', 0, -20)
wide = hers(14, (4, 0, 0), 30, (4.6, 4.6, 0.2), (-4.6, 4.6, 0.2), 'wide', 0, -14)
rika('love_rika_rise', 7000, [(0, her_pose(48, (30, 0, 0)), LIN), (1500, rise, OE), (2500, rise, IO), (3400, wide, IO), (4600, round_(), IO), (5800, round_(1.5, 3), IO), (7000, round_(), IO)], hold=True, blendIn=0)
rika('love_rika_guard', 3600, [(0, round_(), LIN), (1800, round_(2, 2), IO), (3600, round_(), IO)], loop=True, loopStart=0, loopEnd=3600, blendIn=200)
# Her hands to either side of what they make between them, her jaw over it.
hold_ = lambda w=1.5, b=0.0, jaw=20: hers(40 + b, (2, 0, 0), jaw, (w, 2.9, 2.2), (-w, 2.9, 2.2), 'hold', 0, 26)
rika('love_rika_hold', 9000, [(0, round_(), LIN), (1300, hold_(1.1), IO), (4000, hold_(1.5), IO), (7000, hold_(1.9, 2, 30), IO), (9000, hold_(2.1, -3, 38), IO)], hold=True, blendIn=200)
# Let go of: thrown open, and leaning into it.
open_ = lambda s: hers(37, (2, 0, 0), 52, (2.9, 3.1 + s, 1.6), (-2.9, 3.1 - s, 1.6), 'open', 0, -8)
rika('love_rika_fire', 800, [(0, open_(0), LIN), (200, open_(0.12), LIN), (400, open_(-0.1), LIN), (600, open_(0.08), LIN), (800, open_(0), LIN)], loop=True, loopStart=0, loopEnd=800, blendIn=100)
# Looking down at them, one last time.
last = lambda s=0.0: hers(44, (26, 0, 8 + s), 0, (1.7, 2.0, 0.3), (-2.8, 1.2, -1.5), 'last', 0, 14)
rika('love_rika_last', 5000, [(0, open_(0), LIN), (1300, last(), IO), (3000, last(3), IO), (5000, last(), IO)], hold=True, blendIn=300)

# You: worn out; a knee goes, and is not let go; both hands shut round the ring.
worn_ = dict(head=(16, 0, 3), chest=(17, 0, 2), hips=(5, 0, 0), ra=(-6, 0, 9), rf=-12, la=(-10, 0, -8), lf=-14, rl=(-16, 0, 5), rs=22, ll=(6, 0, -6), ls=14)
sag = mix(worn_, head=(24, 0, 6), chest=(28, 4, 6), rl=(-44, 0, 7), rs=62, ll=(-6, 0, -7), ls=52, ra=(-20, 0, 22), la=(-26, 0, -18), lf=-24)
clasp = lambda **k: reach(reach(mix(worn_, **k), 'left', (-0.9, 17.0, 6.6)), 'right', (0.7, 17.2, 7.4))
held = clasp()
clip('love_worn', 10200, [(0, pose(**worn_), LIN), (1000, mix(worn_, chest=(20, 0, 2), head=(13, 0, 3)), IO), (2000, pose(**worn_), IO), (2900, mix(worn_, chest=(21, 0, 3), head=(12, 0, 2)), IO), (3500, sag, IE), (3800, mix(worn_, head=(28, 0, 6), chest=(30, 4, 6), rl=(-48, 0, 7), rs=68, ll=(-8, 0, -7), ls=58, ra=(-22, 0, 24), la=(-28, 0, -20), lf=-24), OE),
    (4600, sag, IO), (5600, mix(worn_, chest=(20, 0, 1), head=(4, 0, 0)), IO), (6600, held, IO), (7600, clasp(chest=(20, 0, 2), head=(6, 0, 2)), IO), (8800, held, IO), (10200, clasp(chest=(19, 0, 1), head=(20, 0, 2)), IO)], hold=True, blendIn=0)
# The ring; a voice; then round, and up, to what stands behind; "I'll give you everything."
see = dict(head=(26, 6, 0), chest=(8, -6, 0), hips=(2, 0, 0), ra=(-8, 0, 8), rf=-14, rl=(-8, 0, 5), rs=10, ll=(8, 0, -5), ls=8)
seen_ = reach(mix(see, la=(-60, 30, -4), lf=-80), 'left', (-1.6, 20.5, 8.4))
about = reach(mix(see, head=(-24, -58, 0), chest=(-2, -34, 0), hips=(0, -14, 0), la=(-60, 30, -4), lf=-80), 'left', (-3.4, 18.6, 7.4))
clip('love_ring', 10000, [(0, clasp(chest=(19, 0, 1), head=(20, 0, 2)), LIN), (900, seen_, IO), (2600, dict(seen_, head={'rot': [28, 8, 3]}), IO), (4400, seen_, IO), (5600, about, IO), (7800, dict(about, head={'rot': [-26, -60, 2]}), IO), (9200, dict(about, head={'rot': [-14, -46, 0]}), IO), (10000, seen_, IO)], hold=True, blendIn=200)
# The ground goes; and then there is somebody over them, and they stand up straight.
brace = dict(head=(-4, 0, 0), chest=(14, 0, 0), ra=(-16, 0, 30), rf=-30, la=(-16, 0, -30), lf=-30, rl=(-26, 0, 9), rs=34, ll=(8, 0, -9), ls=26)
tall = dict(head=(-3, 0, 0), chest=(-3, 0, 0), ra=(4, 0, 9), rf=-14, la=(4, 0, -9), lf=-14, rl=(-6, 0, 5), rs=4, ll=(6, 0, -5), ls=4)
clip('love_stand', 12000, [(0, seen_, LIN), (500, pose(**brace), OE), (1100, mix(brace, chest=(17, 3, 2)), IO), (1900, mix(brace, chest=(13, -3, -2), rs=30, ls=22), IO), (3000, mix(brace, chest=(15, 2, 0)), IO), (4600, pose(**tall), IO), (6000, mix(tall, head=(-40, -14, 0), chest=(-7, -6, 0)), IO), (7600, mix(tall, head=(-40, -14, 0), chest=(-7, -6, 0)), IO), (8800, pose(**tall), IO), (12000, mix(tall, chest=(-1, 0, 0)), IO)], hold=True, blendIn=100)
# The hand with the ring up to hers; the other to it.
up_to = reach(mix(tall, head=(-26, 0, 0), chest=(-6, -10, 0), la=(-150, 10, -4), lf=-20), 'left', (-2.2, 32.0, 8.0))
two = reach(reach(mix(tall, head=(-12, 0, 0), chest=(4, -4, 0), rl=(-20, 0, 6), rs=16, ll=(16, 0, -6), ls=10), 'left', (-3.0, 27.5, 9.5)), 'right', (3.0, 27.5, 9.5))
press = reach(reach(mix(tall, head=(-4, 0, 0), chest=(12, 0, 0), rl=(-28, 0, 7), rs=30, ll=(18, 0, -7), ls=18), 'left', (-2.6, 25.0, 11.0)), 'right', (2.6, 25.0, 11.0))
clip('love_reach', 11000, [(0, pose(**tall), LIN), (1300, up_to, IO), (2800, dict(up_to, head={'rot': [-24, 0, 3]}), IO), (4200, two, IO), (6500, dict(two, chest={'rot': [6, -3, 1]}), IO), (9000, press, IO), (11000, dict(press, chest={'rot': [14, 0, 0]}), IO)], hold=True, blendIn=160)
# Back; and all of it, forward.
wound = mix(tall, head=(2, 30, 0), chest=(-6, -42, 0), hips=(0, -16, 0), la=(24, 0, -30), lf=-84, ra=(-62, -14, 8), rf=-30, rl=(-24, 0, 6), rs=26, ll=(20, 0, -7), ls=22)
thrown = reach(mix(tall, head=(2, -28, 0), chest=(16, 30, 0), hips=(4, 12, 0), lh=(-50, 0, 0), ra=(34, 0, 24), rf=-40, rl=(34, 0, 6), rs=10, ll=(-46, 0, -7), ls=50), 'left', (-1.0, 20.5, 15.5))
give = lambda s: dict(thrown, head={'rot': [2 + s, -28, 0]}, chest={'rot': [16 + s, 30 + s, s]})
shaking = [(520 + 90 * i, give((1.4, -1.2, 0.8, -1.6)[i % 4]), LIN) for i in range(1, 96)]
clip('love_give', 9400, [(0, press, LIN), (300, wound, IO), (400, wound, LIN), (520, give(0), OE)] + shaking + [(9400, give(0), LIN)], hold=True, blendIn=100)
# Nothing left to hold up; a hand down; round, to nobody; and the ring.
spent = dict(head=(12, 0, 0), chest=(12, 0, 0), ra=(-2, 0, 8), rf=-10, la=(-14, 0, -8), lf=-14, rl=(-10, 0, 5), rs=14, ll=(6, 0, -6), ls=10)
clip('love_after', 7000, [(0, give(0), LIN), (900, mix(spent, la=(-40, 4, -8), lf=-20, chest=(16, 6, 0)), IO), (1500, pose(**spent), IO), (2300, mix(spent, head=(-18, -46, 0), chest=(4, -26, 0), hips=(0, -10, 0)), IO), (3300, mix(spent, head=(-18, -46, 0), chest=(4, -26, 0), hips=(0, -10, 0)), IO), (4400, seen_, IO), (7000, dict(seen_, head={'rot': [28, 6, 2]}), IO)], hold=True, blendIn=300)

# The other one: at ease under all of that; then a hand up, and it comes; and then both arms, for what good it does.
sure = dict(head=(-3, 0, 0), chest=(-5, 0, 0), ra=(-150, 0, 26), rf=-30, la=(2, 0, -10), lf=-12, rl=(-4, 0, 7), rs=4, ll=(5, 0, -7), ls=4)
loop('court_hold', 3800, [(0, pose(**sure), LIN), (1900, mix(sure, ra=(-154, 0, 22), chest=(-3, 0, 0), head=(-5, 0, 3)), IO), (3800, pose(**sure), IO)])
throw = dict(head=(2, 0, 0), chest=(20, 16, 0), ra=(-96, 0, 4), rf=-6, la=(24, 0, -20), lf=-30, rl=(-34, 0, 7), rs=36, ll=(24, 0, -7), ls=12)
strain = lambda s: mix(throw, chest=(10 + s, 0, s), ra=(-96 + s, -10, 6), la=(-96 - s, 10, -6), rf=-24, lf=-24, rl=(26, 0, 8), rs=14, ll=(-32, 0, -8), ls=34)
clip('court_brace', 9000, [(0, pose(**sure), LIN), (300, mix(sure, head=(4, 0, 0), chest=(6, 0, 0)), IO), (900, mix(sure, head=(2, 0, 0), chest=(-10, -14, 0), ra=(-168, 0, 20), rl=(16, 0, 7), rs=10, ll=(-18, 0, -7), ls=14), IO), (1500, strain(0), IO), (9000, strain(1.5), IO)], hold=True, blendIn=200)
clip('court_strain', 720, [(0, strain(0), LIN), (180, strain(2.5), LIN), (360, strain(-2), LIN), (540, strain(1.6), LIN), (720, strain(0), LIN)], loop=True, loopStart=0, loopEnd=720, blendIn=80)

# ------------------------------------------------------------------ "The King Takes Over": you; and then not
hurt = dict(head=(14, 0, 5), chest=(20, 8, 5), hips=(6, 0, 0), ra=(-34, -46, 2), rf=-84, la=(-4, 0, -10), lf=-14, rl=(-18, 0, 6), rs=28, ll=(8, 0, -7), ls=16)
clip('king_hurt', 6000, [(0, pose(**hurt), LIN), (900, mix(hurt, chest=(24, 8, 6)), IO), (1800, mix(hurt, head=(2, 0, 4)), IO), (3000, mix(hurt, head=(-6, 0, 3), chest=(18, 8, 4)), IO), (4200, mix(hurt, head=(-10, 0, 3), chest=(22, 8, 5), rl=(-24, 0, 6), rs=38, ll=(4, 0, -7), ls=28), IO), (5100, mix(hurt, head=(-12, 0, 3), chest=(18, 8, 4)), IO), (6000, mix(hurt, head=(-12, 0, 3)), IO)], hold=True, blendIn=0)
guard_ = lambda up, **k: mix(hurt, **dict(dict(head=(-12, 0, 2), chest=(14, -6, 0), ra=(-20 - 46 * up, -20 * up, 6), rf=-30 - 74 * up, la=(-20 - 50 * up, 20 * up, -6), lf=-30 - 70 * up), **k))
clip('king_fists', 4200, [(0, mix(hurt, head=(-12, 0, 3)), LIN), (500, guard_(0.5), IO), (800, guard_(0.4), IO), (1200, guard_(0.86), IO), (1330, guard_(0.8, chest=(16, -4, 2)), LIN), (1460, guard_(0.86), LIN), (1590, guard_(0.76, chest=(17, -4, 2)), LIN), (1720, guard_(0.8), LIN), (2300, guard_(0.12, head=(-14, 0, 5), chest=(20, 0, 4)), IE), (3000, guard_(0.3, head=(-24, 0, 3), chest=(18, 0, 2)), IO), (4200, guard_(0.05, head=(-26, 0, 3), chest=(15, 0, 2)), IO)], hold=True, blendIn=120)
# A hand, open; it isn't enough. Eyes shut; and then nobody is holding any of it up.
palm_ = reach(mix(hurt, head=(24, -8, 2), chest=(12, 0, 2), ra=(-50, -20, 4), rf=-70, rh=(0, 60, 0), la=(-4, 0, -8), lf=-12), 'right', (1.6, 19.0, 8.6))
clip('king_look', 7400, [(0, guard_(0.05, head=(-26, 0, 3), chest=(15, 0, 2)), LIN), (1000, palm_, IO), (2300, dict(palm_, rightHand={'rot': [-14, 60, 0]}), IO), (3000, palm_, IO), (3700, mix(hurt, head=(20, -4, 2), chest=(12, 0, 2), ra=(-20, -10, 6), rf=-40), IO), (4300, mix(hurt, head=(2, 0, 0), chest=(6, 0, 0), ra=(-4, 0, 7), rf=-10, rl=(-8, 0, 5), rs=10, ll=(6, 0, -5), ls=8), IO), (7400, mix(hurt, head=(0, 0, 0), chest=(4, 0, 0), ra=(-2, 0, 7), rf=-8, rl=(-6, 0, 5), rs=8, ll=(6, 0, -5), ls=8), IO)], hold=True, blendIn=160)
gone = dict(head=(44, 0, 10), chest=(26, 0, 5), hips=(4, 0, 0), ra=(-27, 0, 4), rf=-3, la=(-26, 0, -4), lf=-3, rl=(-14, 0, 5), rs=24, ll=(-4, 0, -6), ls=22)
clip('king_limp', 3400, [(0, mix(hurt, head=(0, 0, 0), chest=(4, 0, 0), ra=(-2, 0, 7), rf=-8, rl=(-6, 0, 5), rs=8, ll=(6, 0, -5), ls=8), LIN), (420, mix(gone, chest=(32, 0, 7), head=(50, 0, 12)), IE), (900, mix(gone, chest=(23, 0, 3), ra=(-32, 0, 5), la=(-20, 0, -4)), IO), (1500, mix(gone, ra=(-23, 0, 4), la=(-29, 0, -4)), IO), (2300, pose(**gone), IO), (3400, pose(**gone), LIN)], hold=True, blendIn=80)
# (All of what he is, is in how he moves: nothing is drawn on the face. So everything is a size larger than life, held, and let go.)
# The head first, all by itself; a breath, as if air were new; the head falls to one side: well, well.
lord = dict(head=(-10, 0, 0), chest=(-6, 0, 0), hips=(-2, 0, 0), ra=(4, 0, 11), rf=-12, la=(4, 0, -11), lf=-12, rl=(-5, 0, 8), rs=3, ll=(4, 0, -8), ls=3)
clip('king_wakes', 5400, [(0, pose(**gone), LIN), (900, mix(gone, head=(20, 0, 14)), IO), (1900, mix(gone, head=(-14, 0, 12), chest=(22, 0, 4)), IO), (2600, mix(gone, head=(-20, 0, 7), chest=(14, 0, 2)), IO),
    (3400, mix(lord, head=(-24, 0, 0), chest=(-14, 0, 0), ra=(10, 0, 17), la=(10, 0, -17), up=0.4), OE), (4000, mix(lord, head=(-4, 0, 0), chest=(-3, 0, 0)), IO), (4400, mix(lord, head=(4, 0, 26), chest=(-3, 0, 3)), OE), (5000, mix(lord, head=(4, 0, 27), chest=(-3, 0, 3)), LIN), (5400, mix(lord, head=(0, 0, 8)), IO)], hold=True, blendIn=60)
# One shoulder, the other, the neck; two hands, turned over, as if they had just been bought. It starts in the shoulders; it bends him
# over; a hand goes to his face; and it throws his head back.
mine = reach(reach(mix(lord, head=(22, 6, 0), chest=(2, 0, 0), ra=(-50, -20, 4), rf=-80, la=(-50, 20, -4), lf=-80), 'right', (3.0, 18.5, 8.4)), 'left', (-3.0, 18.5, 8.4))
turned = lambda a: dict(mine, rightHand={'rot': [0, a, 0]}, leftHand={'rot': [0, -a, 0]})
held = reach(mix(lord, head=(30, 0, 4), chest=(20, 0, 0), ra=(-80, -30, 10), rf=-120, la=(-10, 0, -14), lf=-46), 'right', (1.0, 24.5, 9.6))
def over(k, back=0.0):
    a = dict(held)
    a['chest'], a['head'] = {'rot': [20 - 34 * back + k, 0, 0]}, {'rot': [30 - 66 * back - k * 0.5, 0, 4]}
    a['root'] = {'pos': [0, held['root']['pos'][1] - 0.05 * k, 0]}
    return a
wide = lambda k: mix(lord, head=(-38 + k, 0, 3), chest=(-18 + 1.3 * k, 0, 0), ra=(-14, 0, 66 - 1.5 * k), rf=-22, la=(-14, 0, -66 + 1.5 * k), lf=-22, up=0)
clip('king_ease', 8200, [(0, mix(lord, head=(0, 0, 8)), LIN), (450, mix(lord, chest=(-4, 20, -10), ra=(24, 0, 24), rf=-30, head=(-4, -14, 10)), IO), (950, mix(lord, chest=(-4, -20, 10), la=(24, 0, -24), lf=-30, head=(-4, 14, -10)), IO), (1450, mix(lord, head=(4, 0, -32)), IO), (1800, mix(lord, head=(4, 0, 32)), IO),
    (2500, turned(0), IO), (3100, turned(80), IO), (3650, turned(-20), IO), (3850, dict(turned(-20), chest={'rot': [6, 0, 0]}), LIN), (4000, turned(-20), LIN), (4150, dict(turned(-20), chest={'rot': [8, 0, 0]}), LIN),
    (4500, over(0), IO), (4640, over(8), LIN), (4780, over(0), LIN), (4920, over(9), LIN), (5060, over(0), LIN), (5200, over(8), LIN), (5500, wide(0), OE), (5660, wide(9), LIN), (5820, wide(0), LIN), (5980, wide(9), LIN), (6140, wide(0), LIN), (6300, wide(7), LIN), (6500, wide(0), LIN), (7200, mix(lord, head=(2, 0, 14)), IO), (8200, mix(lord, head=(2, 0, 18)), IO)], hold=True, blendIn=120)
# It is behind him; he doesn't look. One hand, back over his own shoulder, and its wrist is in it. Then he looks: first at the hand, and
# then at what is on the end of it. Round it comes. And he looks at the fist that did that; opens it, shuts it; shakes it out; and at
# where it went, his head on the other side.
catch_ = reach(mix(lord, head=(2, 0, 16), chest=(-5, -12, 0), ra=(6, 0, 12), la=(-150, 0, -10), lf=-60), 'left', (-5.6, 27.5, -4.2))
sees = lambda y, r: dict(catch_, head={'rot': [-4, y, r]})
cocked = mix(lord, head=(-2, -34, 0), chest=(4, 48, 0), hips=(0, 20, 0), ra=(38, 0, 34), rf=-104, la=(-60, 10, -6), lf=-40, rl=(20, 0, 7), rs=34, ll=(-30, 0, -7), ls=40)
through = mix(lord, head=(2, 30, 0), chest=(18, -46, 0), hips=(6, -18, 0), ra=(-98, -24, 0), rf=-2, la=(36, 0, -20), lf=-70, rl=(32, 0, 7), rs=12, ll=(-46, 0, -7), ls=52)
round_ = mix(lord, head=(4, 10, 0), chest=(14, 26, 0), hips=(0, 10, 0), ra=(30, 0, 26), rf=-70, la=(-92, 30, -10), lf=-14, rl=(20, 0, 7), rs=30, ll=(-26, 0, -7), ls=34)
clip('king_catch', 2800, [(0, mix(lord, head=(2, 0, 18)), LIN), (190, catch_, OE), (250, dict(catch_, chest={'rot': [-1, -12, 0]}), OE), (420, catch_, IO), (800, sees(0, 16), LIN), (1250, sees(-52, 6), IO), (1700, sees(-56, 16), IO), (2120, dict(sees(-44, 4), chest={'rot': [-6, -24, 0]}), IO), (2380, round_, OE), (2560, cocked, IO), (2800, cocked, LIN)], hold=True, blendIn=30)
fist = reach(mix(lord, head=(20, -16, 6), chest=(0, -6, 0), ra=(-60, -10, 8), rf=-90), 'right', (3.6, 20.5, 8.0))
shake = lambda a: dict(mix(lord, head=(-4, 0, -20), chest=(-6, 0, 0), ra=(-26, 0, 22), rf=-50), rightHand={'rot': [a, 0, 0]})
clip('king_punch', 3600, [(0, cocked, LIN), (180, dict(cocked, chest={'rot': [2, 54, 0]}), LIN), (300, through, OE), (900, dict(through, chest={'rot': [20, -50, 0]}), OE), (1400, through, IO), (2050, fist, IO), (2350, dict(fist, rightHand={'rot': [0, 60, 0]}), IO), (2650, dict(fist, rightHand={'rot': [0, -10, 0]}), IO),
    (2900, shake(40), IO), (2990, shake(-40), LIN), (3080, shake(40), LIN), (3170, shake(-30), LIN), (3300, shake(0), IO), (3600, mix(lord, head=(-4, 0, -24), chest=(-8, 0, 0)), IO)], hold=True, blendIn=50)
# Nobody has ever been in less of a hurry.
walk('king_stroll', 1320, reach=0.86, lean=-9, swing=20, head=-3, tilt=9)
clip('king_stand', 2000, [(0, pose(**lord), LIN), (700, mix(lord, head=(2, 0, 22), chest=(-8, 0, 0)), IO), (2000, mix(lord, head=(2, 0, 22), chest=(-8, 0, 0)), IO)], hold=True, blendIn=200)
# Two fingers' worth of trouble, and he doesn't even stand up straight for it. Then he breathes it in; opens his arms to it; and it is
# funny all over again.
flick0 = mix(lord, head=(2, 0, 16), chest=(-6, -8, 0), ra=(-92, -30, 12), rf=-66, rh=(-10, 0, 0))
flick1 = mix(lord, head=(-2, 0, 16), chest=(-2, 16, 0), ra=(-88, 34, 16), rf=-6, rh=(24, 0, 0), la=(16, 0, -16))
clip('king_raise', 9000, [(0, mix(lord, head=(2, 0, 22), chest=(-8, 0, 0)), LIN), (900, flick0, IO), (1840, dict(flick0, rightHand={'rot': [-30, 0, 0]}), IO), (1960, flick1, OE), (3000, flick1, IO), (3500, mix(lord, head=(6, 0, 10)), IO), (4600, wide(0), IO), (5600, wide(-4), IO),
    (5760, wide(6), LIN), (5920, wide(-2), LIN), (6080, wide(8), LIN), (6240, wide(-2), LIN), (6400, wide(8), LIN), (6560, wide(-2), LIN), (6720, wide(6), LIN), (6900, wide(0), LIN), (7700, mix(lord, head=(8, 0, 0)), IO), (9000, mix(lord, head=(8, 0, 0)), IO)], hold=True, blendIn=120)
# Round, to whoever is looking: he stops short; his head goes over, slowly; he leans in, to see better; one finger; and it wags: you next.
point_ = reach(mix(lord, head=(2, 0, 16), chest=(14, -4, 0), hips=(6, 0, 0), ra=(-70, -10, 10), rf=-110, la=(14, 0, -18), lf=-30), 'right', (5.2, 22.5, 8.6))
wag = lambda a: dict(point_, rightHand={'rot': [0, 0, a]}, head={'rot': [2, 0, 16 + a * 0.2]})
clip('king_turn', 6400, [(0, mix(lord, head=(8, 0, 0)), LIN), (500, mix(lord, head=(2, 30, 0), chest=(-4, 14, 0)), IO), (1000, mix(lord, head=(-6, 0, 0), chest=(-10, 0, 0)), OE), (1500, mix(lord, head=(-6, 0, 0), chest=(-10, 0, 0)), LIN), (2300, mix(lord, head=(2, 0, 28), chest=(2, 0, 4)), IO), (3100, wag(0), IO), (3500, wag(0), LIN),
    (3750, wag(24), IO), (4050, wag(-22), IO), (4350, wag(22), IO), (4650, wag(0), IO), (6400, wag(0), LIN)], hold=True, blendIn=200)

# ------------------------------------------------------------------ "The Fever": you, on a winning streak
# (Loose, always a little on the beat; nothing is drawn on the face, so when he grins it is a head on one side and the shoulders going.)
hot = dict(head=(-5, 0, 0), chest=(-3, 0, 0), ra=(2, 0, 13), rf=-20, la=(2, 0, -13), lf=-20, rl=(-9, 0, 9), rs=10, ll=(8, 0, -9), ls=10)
squat = dict(head=(16, 0, 0), chest=(34, 0, 0), hips=(8, 0, 0), ra=(-34, 0, 20), rf=-34, la=(-52, 0, -12), lf=-40, rl=(-104, 0, 16), rs=128, ll=(-98, 0, -16), ls=126)
loop('fvr_perch', 2000, [(0, pose(**squat), LIN), (1000, mix(squat, chest=(37, 0, 2), head=(20, -10, 0)), IO), (2000, pose(**squat), IO)])
clip('fvr_drop', 700, [(0, pose(**squat), LIN), (180, mix(squat, chest=(46, 0, 0), ra=(50, 0, 24), la=(50, 0, -24)), IO), (380, mix(hot, head=(14, 0, 0), chest=(4, 0, 0), ra=(-140, 0, 40), rf=-20, la=(-130, 0, -46), lf=-20, rl=(-50, 0, 10), rs=70, ll=(-10, 0, -8), ls=50), IO), (700, mix(hot, head=(20, 0, 0), chest=(10, 0, 0), ra=(-160, 0, 34), la=(-150, 0, -40), rl=(-30, 0, 10), rs=40, ll=(-14, 0, -8), ls=36), IO)], hold=True, blendIn=60)
land = dict(head=(4, 0, 0), chest=(58, 0, 0), hips=(12, 0, 0), ra=(-76, 0, 4), rf=-6, la=(46, 0, -44), lf=-14, rl=(-96, 0, 18), rs=122, ll=(-20, 0, -30), ls=96)
clip('fvr_land', 1200, [(0, mix(land, chest=(66, 0, 0), up=-0.6), LIN), (260, pose(**land), OE), (520, mix(land, head=(-34, 0, 6)), IO), (800, mix(land, head=(-30, 0, 8), chest=(44, 14, 0), ra=(20, 0, 24), rf=-80), IO), (1200, mix(land, head=(-30, 0, 8), chest=(44, 14, 0)), IO)], hold=True, blendIn=20)
wind = mix(hot, head=(-2, -40, 0), chest=(14, 52, 0), hips=(4, 22, 0), ra=(44, 0, 30), rf=-100, la=(-64, 10, -8), lf=-36, rl=(28, 0, 8), rs=36, ll=(-44, 0, -8), ls=54)
smash = mix(hot, head=(2, 36, 0), chest=(24, -54, 0), hips=(8, -20, 0), ra=(-100, -26, 0), rf=-2, la=(44, 0, -26), lf=-70, rl=(38, 0, 8), rs=10, ll=(-54, 0, -8), ls=58)
clip('fvr_first', 1700, [(0, pose(**dict(hot, chest=(20, 10, 0))), LIN), (260, wind, OE), (380, dict(wind, chest={'rot': [12, 60, 0]}), LIN), (450, smash, OE), (900, dict(smash, chest={'rot': [27, -60, 0]}), OE), (1700, mix(hot, chest=(4, -14, 0), ra=(-40, 0, 12), rf=-30), IO)], hold=True, blendIn=60)
clip('fvr_easy', 1200, [(0, mix(hot, chest=(4, -14, 0), ra=(-40, 0, 12), rf=-30), LIN), (350, mix(hot, head=(2, -10, 0), ra=(-34, 0, 24), rf=-70, rh=(30, 0, 0)), IO), (450, mix(hot, head=(2, -10, 0), ra=(-34, 0, 24), rf=-60, rh=(-30, 0, 0)), LIN), (550, mix(hot, head=(2, -10, 0), ra=(-34, 0, 24), rf=-70, rh=(20, 0, 0)), LIN), (850, mix(hot, head=(-6, 0, 12)), IO), (1200, mix(hot, head=(-6, 0, 12)), IO)], hold=True, blendIn=160)
# The sign: one hand flat, the other a ring over it, in front of the chest.
sign = reach(reach(mix(hot, head=(10, 0, 0), chest=(6, 0, 0), ra=(-60, -30, 0), rf=-90, la=(-60, 30, 0), lf=-90, rl=(-14, 0, 14), rs=20, ll=(10, 0, -14), ls=18), 'right', (0.8, 19.6, 7.4)), 'left', (-0.8, 17.2, 7.0))
clip('fvr_sign', 1500, [(0, mix(hot, head=(-6, 0, 12)), LIN), (240, dict(sign, chest={'rot': [-4, 0, 0]}), OE), (420, sign, IE), (1500, dict(sign, head={'rot': [4, 0, 6]}), IO)], hold=True, blendIn=80)
arms = lambda k=0.0: mix(hot, head=(-34 + k, 0, 0), chest=(-20 + k, 0, 0), ra=(-20, 0, 84 - k), rf=-26, la=(-20, 0, -84 + k), lf=-26, rl=(-10, 0, 14), rs=8, ll=(8, 0, -14), ls=8)
beat = lambda s, dip, **k: mix(hot, **dict(dict(head=(-4 + 12 * dip, 4 * s, 9 * s), chest=(-2 + 5 * dip, 7 * s, -4 * s), hips=(0, -6 * s, 6 * s), ra=(-8 + 14 * s, 0, 16), rf=-56 - 10 * dip, la=(-8 - 14 * s, 0, -16), lf=-56 - 10 * dip, rl=(-10 - 7 * dip, 0, 9), rs=12 + 15 * dip, ll=(4 - 7 * dip, 0, -9), ls=10 + 15 * dip), **k))
clip('fvr_win', 1700, [(0, sign, LIN), (120, mix(hot, chest=(16, 0, 0), head=(24, 0, 0), ra=(-40, -30, 0), rf=-100, la=(-40, 30, 0), lf=-100, rl=(-26, 0, 12), rs=44, ll=(-6, 0, -12), ls=40), OE), (320, arms(), OE), (900, arms(4), IO), (1300, beat(1, 1), IO), (1500, beat(-1, 0), IO), (1700, beat(-1, 1), IO)], hold=True, blendIn=30)
# He is hit eight times in this, and is busy with the song. (A blow every eight ticks.)
knock = lambda s, h: beat(s, 0.6, head=(h * 0.4, 24 * s, 12 * s), chest=(4, 12 * s, 5 * s))
# (Thirteen of them, four ticks apart and then three: TheFever.FLURRY says which are got out of the way of, which are stopped, and which he lets in.)
FLURRY = [(2, 'R', 'slip'), (6, 'L', 'slip'), (10, 'R', 'stop'), (14, 'K', 'stop'), (18, 'L', 'duck'), (22, 'R', 'in'), (26, 'L', 'slip'), (29, 'R', 'stop'), (32, 'L', 'in'), (35, 'R', 'slip'), (38, 'L', 'stop'), (41, 'R', 'duck'), (44, 'K', 'in')]
_loose = dict(hot, head=(0, 0, 0), chest=(8, 0, 0), ra=(-44, 0, 18), rf=-76, la=(-44, 0, -18), lf=-76, rl=(-20, 0, 12), rs=34, ll=(12, 0, -12), ls=28)
slip_ = lambda s: mix(_loose, head=(2, 10 * s, -22 * s), chest=(14, 26 * s, 30 * s), hips=(4, 10 * s, 10 * s), rl=(-34, 0, 18), rs=56, ll=(0, 0, -18), ls=44, x=2.0 * s)
stop_ = lambda g: mix(_loose, head=(10, 0, 0), chest=(4 - g, 0, 0), ra=(-96, -32, 8), rf=-88, la=(-96, 32, -8), lf=-88, rs=34 + g, ls=28 + g, z=-0.1 * g)
duck_ = mix(_loose, head=(-22, 0, 0), chest=(44, 0, 8), hips=(14, 0, 0), ra=(-50, 0, 26), rf=-70, la=(-50, 0, -26), lf=-70, rl=(-78, 0, 18), rs=108, ll=(-62, 0, -18), ls=108)
_keys = [(0, pose(**_loose), LIN)]
for _i, (_t, _w, _d) in enumerate(FLURRY):
    _s = -1 if _w == 'L' else 1
    if _d == 'stop':
        _keys += [(50 * _t - 60, stop_(0), OE), (50 * _t, stop_(10), IE), (50 * _t + 60, stop_(5), OE)]
    elif _d == 'in':
        _keys += [(50 * _t - 20, pose(**_loose), IO), (50 * _t + 40, knock(_s, 10 if _w != 'K' else -16), OE)]
    else:
        _p = slip_(_s) if _d == 'slip' else duck_
        _keys += [(50 * _t - 20, _p, IE), (50 * _t + 60, _p, LIN)]
clip('fvr_takes', 2500, _keys + [(2380, beat(0, 1), OE), (2500, beat(0, 0), IO)], hold=True, blendIn=60)
grin = lambda s=0.0: mix(hot, head=(-6 + s, 0, 20), chest=(4 + s, 0, 3), ra=(-4, 0, 16 + s), rf=-22, la=(-4, 0, -16 - s), lf=-22, up=0)
clip('fvr_roll', 900, [(0, beat(0, 0), LIN), (180, mix(hot, head=(18, 0, -26)), IO), (330, mix(hot, head=(16, 0, 26)), IO), (450, grin(0), IO), (530, grin(6), LIN), (610, grin(0), LIN), (690, grin(6), LIN), (900, grin(0), LIN)], hold=True, blendIn=60)
# Under it, and up: everything from the floor.
low = mix(hot, head=(-16, -30, 0), chest=(38, 44, -10), hips=(10, 20, 0), ra=(30, 0, 30), rf=-84, la=(-70, 20, -10), lf=-90, rl=(-30, 0, 12), rs=74, ll=(-58, 0, -12), ls=84)
rise_ = mix(hot, head=(-30, 20, 0), chest=(-14, -46, 6), hips=(-6, -20, 0), ra=(-164, -14, 10), rf=-26, la=(30, 0, -30), lf=-60, rl=(24, 0, 8), rs=6, ll=(-22, 0, -8), ls=20, toe=(26, 0))
clip('fvr_counter', 1500, [(0, grin(0), LIN), (260, low, OE), (380, dict(low, chest={'rot': [42, 50, -10]}), LIN), (450, rise_, OE), (900, dict(rise_, chest={'rot': [-17, -50, 6]}), OE), (1500, mix(hot, head=(-4, 0, 10)), IO)], hold=True, blendIn=40)
walk('fvr_swagger', 940, reach=0.95, lean=-5, swing=26, head=-4, tilt=5)
kicks = lambda up: mix(hot, head=(0, 10, 0), chest=(-16, -24, -8), hips=(-8, -30, 0), ra=(30, 0, 34), rf=-40, la=(-40, 0, -40), lf=-60, rl=(-92 * up, 0, 10), rs=6 + 60 * (1 - up), ll=(6, 0, -6), ls=18)
jolt = lambda p, k: dict(p, head={'rot': [-20 * k, 14 * k, 10 * k]}, chest={'rot': [-16 - 8 * k, -24, -8 + 6 * k]})
clip('fvr_kick', 1400, [(0, mix(hot, head=(-4, 0, 6)), LIN), (260, kicks(0.4), OE), (440, kicks(1), OE), (560, jolt(kicks(1), 1), LIN), (640, jolt(kicks(1), -0.6), LIN), (720, jolt(kicks(1), 1), LIN), (800, jolt(kicks(1), -0.4), LIN), (880, jolt(kicks(1), 0.8), LIN), (1050, kicks(0.98), IO), (1400, kicks(0.98), IO)], hold=True, blendIn=60)
clip('fvr_elbowed', 800, [(0, kicks(0.98), LIN), (70, mix(hot, head=(-46, 20, 8), chest=(-30, 16, 6), ra=(-20, 0, 60), la=(-20, 0, -60), rl=(-40, 0, 12), rs=30, ll=(16, 0, -8), ls=24), OE), (380, mix(hot, head=(-20, 8, 6), chest=(-6, 10, 4), ra=(0, 0, 30), la=(0, 0, -30), rl=(16, 0, 9), rs=26, ll=(-26, 0, -9), ls=34), IO), (800, mix(hot, head=(2, 0, 12), chest=(8, 0, 0), ra=(-40, 0, 14), rf=-80, la=(-40, 0, -14), lf=-80), IO)], hold=True, blendIn=10)
# Blow for blow, going forward.
jab = lambda s, out: mix(hot, head=(4, 10 * s, 0), chest=(14, -34 * s * out, 0), hips=(4, -12 * s * out, 0), ra=((-96, -14, 4) if s > 0 else (-40, -20, 8)) if out else (-50, -16, 8), rf=(-4 if s > 0 else -112) if out else -112, la=((-96, 14, -4) if s < 0 else (-40, 20, -8)) if out else (-50, 16, -8), lf=(-4 if s < 0 else -112) if out else -112, rl=(-26 * s, 0, 8), rs=30, ll=(26 * s, 0, -8), ls=30)
# (Four in twelve ticks: his, on a guard; his, and nobody there; the other's, stopped; the other's, past his ear.)
loop('fvr_trade', 600, [(0, jab(1, 0), LIN), (50, jab(1, 1), IE), (110, jab(1, 1), LIN), (200, jab(-1, 1), IE), (260, jab(-1, 1), LIN), (310, stop_(0), OE), (350, stop_(10), IE), (400, stop_(6), OE), (480, slip_(-1), IE), (540, slip_(-1), LIN), (600, jab(1, 0), IO)], blendIn=40)
# A door, to the side of the head. It stays there a moment; and then it comes back round by itself.
clip('fvr_door', 1900, [(0, jab(1, 0), LIN), (200, mix(hot, head=(2, 10, 0), chest=(4, 6, 0), ra=(-60, 0, 10), rf=-90, la=(-50, 0, -10), lf=-70), IO), (490, mix(hot, head=(2, 14, 0), chest=(4, 6, 0), ra=(-60, 0, 10), rf=-90, la=(-50, 0, -10), lf=-70), IO), (550, mix(hot, head=(10, -58, -30), chest=(10, -34, -20), hips=(0, -10, -8), ra=(-30, 0, 40), rf=-40, la=(-10, 0, -50), rl=(-6, 0, 20), rs=30, ll=(-14, 0, -2), ls=46), OE), (900, mix(hot, head=(12, -60, -30), chest=(10, -30, -16), rl=(-6, 0, 18), rs=26, ll=(-12, 0, -4), ls=36), OE), (1250, mix(hot, head=(4, -30, -14), chest=(4, -10, -6)), IO), (1550, mix(hot, head=(-4, 4, 14), chest=(0, 0, 0)), IO), (1900, mix(hot, head=(-4, 4, 14), chest=(0, 0, 0)), IO)], hold=True, blendIn=50)
stiff = lambda s: mix(hot, head=(-30 + 8 * s, 10 * s, 8 * s), chest=(-14 + 4 * s, 4 * s, 0), ra=(-10 + 6 * s, 0, 40 + 8 * s), rf=-50 - 20 * s, la=(-10 - 6 * s, 0, -40 + 8 * s), lf=-50 + 20 * s, rl=(-4, 0, 8), rs=4, ll=(4, 0, -8), ls=4, up=0.5)
blank = dict(head=(36, 0, 14), chest=(16, 0, 4), ra=(-16, 0, 6), rf=-4, la=(-16, 0, -6), lf=-4, rl=(-10, 0, 7), rs=18, ll=(-2, 0, -7), ls=16)
clip('fvr_fried', 1800, [(0, mix(hot, head=(-4, 4, 14)), LIN)] + [(50 + 70 * i, stiff(1 if i % 2 else -1), LIN) for i in range(12)] + [(1000, pose(**blank), IE), (1300, mix(blank, head=(38, 0, 16)), LIN), (1440, mix(hot, head=(-24, 0, 0), chest=(-8, 0, 0)), OE), (1800, mix(hot, head=(-4, 0, 0)), IO)], hold=True, blendIn=20)
# A finger to one side of the nose; a breath; out.
nose = reach(mix(hot, head=(-14, 14, 4), chest=(-8, 6, 0), ra=(-90, -30, 10), rf=-120), 'right', (1.6, 26.0, 6.6))
blow_ = reach(mix(hot, head=(34, -12, -8), chest=(24, -8, 0), ra=(-90, -30, 10), rf=-120, rl=(-14, 0, 9), rs=22, ll=(6, 0, -9), ls=20), 'right', (1.4, 22.6, 9.6))
clip('fvr_nose', 1000, [(0, mix(hot, head=(-4, 0, 0)), LIN), (260, nose, IO), (440, dict(nose, chest={'rot': [-14, 6, 0]}), IO), (510, blow_, OE), (700, blow_, LIN), (1000, mix(hot, head=(-4, 0, 14)), IO)], hold=True, blendIn=60)
bob = lambda d: mix(hot, head=(2, 8, 0), chest=(10, 14, 0), ra=(-50, -14, 8), rf=-100, la=(-60, 14, -8), lf=-84, rl=(16 - 4 * d, 0, 9), rs=24 + 12 * d, ll=(-28 - 4 * d, 0, -9), ls=32 + 12 * d)
loop('fvr_ready', 700, [(0, bob(0), LIN), (350, bob(1), IO), (700, bob(0), IO)], blendIn=60)
clip('fvr_torn', 2000, [(0, bob(0), LIN), (90, mix(hot, head=(-24, -34, 16), chest=(-20, -60, 14), hips=(-4, -26, 0), ra=(-20, 0, 64), rf=-30, la=(-60, 0, -50), rl=(-26, 0, 9), rs=18, ll=(24, 0, -9), ls=30), OE), (450, mix(hot, head=(-6, -30, 10), chest=(8, -40, 10), ra=(-30, 0, 40), rf=-40, rl=(20, 0, 10), rs=30, ll=(-30, 0, -9), ls=48), OE), (1000, mix(hot, head=(20, 30, 0), chest=(10, -10, 4), ra=(-10, 0, 20), rf=-30, la=(-10, 0, -20)), IO), (1600, mix(hot, head=(2, 0, 12), chest=(0, 0, 0), la=(-40, 0, -30)), IO), (2000, mix(hot, head=(2, 0, 12), chest=(0, 0, 0), la=(-60, 0, -36)), IO)], hold=True, blendIn=10)
under_ = mix(hot, head=(-20, 16, -20), chest=(30, 26, -34), hips=(8, 10, -8), ra=(-50, 0, 20), rf=-90, la=(30, 0, -36), lf=-30, rl=(-20, 0, 22), rs=60, ll=(-50, 0, -12), ls=80)
lcock = mix(hot, head=(-6, 34, 0), chest=(20, -54, 0), hips=(6, -22, 0), la=(46, 0, -34), lf=-96, ra=(-60, -10, 8), rf=-50, rl=(-46, 0, 8), rs=60, ll=(22, 0, -8), ls=40)
lhook = mix(hot, head=(0, -30, 0), chest=(18, 58, 0), hips=(6, 24, 0), la=(-98, 26, -4), lf=-4, ra=(44, 0, 28), rf=-60, rl=(-50, 0, 8), rs=56, ll=(36, 0, -8), ls=8)
clip('fvr_grown', 3000, [(0, mix(hot, head=(2, 0, 12), chest=(0, 0, 0), la=(-60, 0, -36)), LIN), (300, mix(hot, head=(4, 14, 0), chest=(8, 0, -6), la=(-20, 0, -40)), IO), (480, under_, OE), (900, under_, IO), (1500, lcock, IO), (1980, dict(lcock, chest={'rot': [18, -62, 0]}), LIN), (2100, lhook, OE), (2700, dict(lhook, chest={'rot': [20, 64, 0]}), OE), (3000, mix(hot, chest=(4, 14, 0), la=(-40, 0, -12), lf=-30), IO)], hold=True, blendIn=60)
new = reach(mix(hot, head=(20, 14, 4), chest=(0, 6, 0), la=(-60, 10, -8), lf=-90), 'left', (-3.4, 20.5, 8.0))
clip('fvr_admire', 1500, [(0, mix(hot, chest=(4, 14, 0), la=(-40, 0, -12), lf=-30), LIN), (300, new, IO), (480, dict(new, leftHand={'rot': [0, -70, 0]}), IO), (660, dict(new, leftHand={'rot': [0, 10, 0]}), IO), (850, beat(1, 1), IO), (1050, beat(-1, 0), IO), (1250, beat(-1, 1), IO), (1500, beat(1, 0), IO)], hold=True, blendIn=100)
# Caught in the middle of a step: where did it go?
clip('fvr_listen', 1900, [(0, beat(1, 0), LIN), (80, beat(1, 0.2), LIN), (420, beat(1, 0.2), LIN), (700, mix(hot, head=(-22, 26, 0), chest=(-2, 8, 0), ra=(-8, 0, 16), rf=-40), IO), (1100, mix(hot, head=(-22, -30, 0), chest=(-2, -8, 0), ra=(-8, 0, 16), rf=-30), IO), (1450, mix(hot, head=(0, 0, 0), chest=(0, 0, 0)), IO), (1750, mix(hot, head=(30, 12, 0), chest=(4, 0, 0)), IO), (1900, mix(hot, head=(32, 14, 0), chest=(5, 0, 0)), LIN)], hold=True, blendIn=10)
fold = dict(head=(30, 10, 0), chest=(34, 18, -16), hips=(8, 0, -4), ra=(-44, -58, 0), rf=-70, la=(-30, 40, 0), lf=-84, rl=(-20, 0, 9), rs=46, ll=(-10, 0, -9), ls=42)
knees = dict(head=(24, 8, 0), chest=(30, 14, -12), hips=(8, 0, 0), ra=(-46, -56, 0), rf=-70, la=(-30, 40, 0), lf=-86, rl=(-6, 0, 10), rs=92, ll=(-6, 0, -10), ls=92)
four = dict(knees, chest=(62, 8, -6), head=(10, 0, 0), ra=(-84, 0, 8), rf=-4, rl=(-24, 0, 12), rs=106, ll=(-24, 0, -12), ls=106)
clip('fvr_burst', 3600, [(0, mix(hot, head=(32, 14, 0), chest=(5, 0, 0)), LIN), (70, mix(hot, head=(-36, 0, 0), chest=(-26, 20, -10), ra=(-30, 0, 60), la=(-20, 0, -60), up=0.5), OE), (300, pose(**fold), IO), (620, mix(fold, chest=(40, 18, -16), rl=(-30, 0, 9), rs=64, ll=(-16, 0, -9), ls=58), IO), (900, pose(**knees), IE), (1100, mix(knees, chest=(36, 14, -12)), OE), (1500, pose(**four), IO), (2300, mix(four, chest=(65, 8, -6)), IO), (3100, mix(four, head=(20, 0, 4)), IO), (3600, mix(four, head=(-30, 0, 6)), IO)], hold=True, blendIn=10)
ksign = reach(reach(mix(knees, head=(-6, 0, 4), chest=(16, 0, 0), hips=(2, 0, 0), ra=(-60, -30, 0), rf=-90, la=(-60, 30, 0), lf=-90), 'right', (0.8, 13.6, 7.6)), 'left', (-0.8, 11.2, 7.2))
shaky = lambda s: dict(ksign, chest={'rot': [16 + s, s, 0]})
clip('fvr_again', 5400, [(0, mix(four, head=(-30, 0, 6)), LIN), (700, mix(knees, head=(-14, 0, 6), chest=(26, 0, -4), ra=(-30, -30, 0)), IO), (1200, shaky(0), IO), (1290, shaky(2.5), LIN), (1380, shaky(-1.5), LIN), (1470, shaky(2), LIN), (1560, dict(ksign, head={'rot': [-20, 0, 0]}, chest={'rot': [6, 0, 0]}), OE), (2400, dict(ksign, head={'rot': [-22, 0, 4]}, chest={'rot': [6, 0, 0]}), IO), (3600, dict(ksign, head={'rot': [-26, 0, 0]}, chest={'rot': [4, 0, 0]}), IO), (5400, dict(ksign, head={'rot': [-28, 0, 0]}, chest={'rot': [4, 0, 0]}), LIN)], hold=True, blendIn=60)
clip('fvr_whole', 1100, [(0, dict(ksign, head={'rot': [-28, 0, 0]}, chest={'rot': [4, 0, 0]}), LIN), (140, mix(knees, head=(20, 0, 0), chest=(30, 0, 0), ra=(-20, 0, 20), la=(-20, 0, -20), rf=-60, lf=-60), OE), (480, arms(), OE), (820, arms(3), IO), (1100, mix(hot, head=(-2, 0, 10), chest=(10, 0, 0)), IO)], hold=True, blendIn=20)
def ram(k):
    (rt, rs), (lt, ls) = stride(k, 1.5), stride((k + 0.5) % 1, 1.5)
    return pose(head=(-20, 0, 0), chest=(44, 0, 0), hips=(8, 0, 0), ra=(-74, -30, 10), rf=-60, la=(-74, 30, -10), lf=-60, rl=(rt - 12, 0, 6), rs=rs, ll=(lt - 12, 0, -6), ls=ls)
loop('fvr_drive', 440, [(55 * i, ram(i / 8), LIN) for i in range(9)], blendIn=40)
wade = lambda d: mix(hot, head=(0, 0, 0), chest=(8, 10, 2 * d), ra=(-44, 0, 26), rf=-60, la=(-50, 0, -26), lf=-56, rl=(12, 0, 12), rs=16 + 5 * d, ll=(-16, 0, -12), ls=20 + 5 * d)
clip('fvr_wade', 1400, [(0, mix(hot, head=(10, 0, 0), chest=(30, 0, 0), ra=(-30, 0, 60), la=(-30, 0, -60), rl=(-40, 0, 14), rs=70, ll=(-30, 0, -14), ls=66), LIN), (400, wade(0), IO), (900, wade(1), IO), (1400, wade(0), IO)], hold=True, blendIn=40)
# Braced for it; nothing; he looks down at the fist on his chest; brushes the place off.
clip('fvr_shrug', 2700, [(0, wade(0), LIN), (70, mix(hot, head=(6, 0, 0), chest=(-8, -10, 0), ra=(-60, 0, 30), rf=-90, la=(-60, 0, -30), lf=-90), OE), (420, mix(hot, head=(6, 0, 0), chest=(-4, -8, 0), ra=(-60, 0, 30), rf=-90, la=(-60, 0, -30), lf=-90), LIN), (760, mix(hot, head=(28, 0, 0), chest=(0, 0, 0)), IO), (1000, mix(hot, head=(28, 0, 12), chest=(0, 0, 0)), IO), (1200, reach(mix(hot, head=(20, 10, 14), chest=(0, 0, 0)), 'right', (-3.4, 22.0, 5.2)), IO), (1300, reach(mix(hot, head=(20, 10, 14), chest=(0, 0, 0)), 'right', (-6.0, 21.0, 5.0)), LIN), (1420, reach(mix(hot, head=(20, 10, 14), chest=(0, 0, 0)), 'right', (-3.4, 22.0, 5.2)), LIN), (1520, reach(mix(hot, head=(20, 10, 14), chest=(0, 0, 0)), 'right', (-6.2, 21.0, 5.0)), LIN), (1900, mix(hot, head=(-2, 0, 16)), IO), (2700, mix(hot, head=(16, 10, 0)), IO)], hold=True, blendIn=20)
throat = reach(reach(mix(hot, head=(-14, 0, 0), chest=(14, 0, 0), ra=(-80, -40, 0), rf=-120, la=(-80, 40, 0), lf=-120, rl=(-14, 0, 12), rs=26, ll=(6, 0, -12), ls=26), 'right', (1.6, 22.8, 5.4)), 'left', (-1.6, 22.4, 5.4))
cough = lambda c, h, r=0: dict(throat, chest={'rot': [c, 0, r]}, head={'rot': [h, 0, r]})
clip('fvr_choke', 1400, [(0, mix(hot, head=(16, 10, 0)), LIN), (200, cough(14, -14), OE), (330, cough(36, 20), OE), (520, cough(12, -20, 8), IO), (660, cough(40, 24, 6), OE), (850, cough(14, -24, -10), IO), (1100, cough(-8, -34, -16), IO), (1400, cough(-24, -36, -20), IO)], hold=True, blendIn=60)
float_ = lambda s: pose(head=(-26, 6 * s, 6), chest=(-26, 0, 4 * s), hips=(-30, 0, 0), ra=(-96 + 6 * s, 0, 40), rf=-20, la=(-88 - 6 * s, 0, -46), lf=-24, rl=(-34 + 6 * s, 0, 10), rs=26, ll=(-20 - 6 * s, 0, -10), ls=34, up=2)
clip('fvr_sink', 1900, [(0, cough(-24, -36, -20), LIN), (300, float_(1), IO), (900, float_(-1), IO), (1350, float_(0.4), IO), (1550, mix(hot, head=(-20, 0, 0), chest=(20, 0, 0), ra=(-20, 0, 20), rf=-90, la=(-20, 0, -20), lf=-90, rl=(-70, 0, 10), rs=110, ll=(-64, 0, -10), ls=110), IO), (1900, mix(hot, head=(-30, 0, 0), chest=(24, 0, 0), ra=(20, 0, 20), rf=-60, la=(20, 0, -20), lf=-60, rl=(-80, 0, 10), rs=120, ll=(-74, 0, -10), ls=120), IO)], hold=True, blendIn=100)
clip('fvr_up', 1300, [(0, mix(hot, head=(-30, 0, 0), chest=(10, 0, 0), ra=(-160, 0, 16), rf=-10, la=(-150, 0, -20), lf=-10, rl=(10, 0, 5), rs=10, ll=(20, 0, -5), ls=20), LIN), (320, mix(hot, head=(6, -30, 0), chest=(-12, 50, 0), ra=(-150, 0, 40), rf=-90, la=(-60, 0, -20), lf=-30, rl=(-60, 0, 10), rs=80, ll=(10, 0, -8), ls=50), IO), (560, mix(hot, head=(6, -30, 0), chest=(-14, 56, 0), ra=(-160, 0, 40), rf=-96, la=(-60, 0, -20), lf=-30, rl=(-60, 0, 10), rs=80, ll=(10, 0, -8), ls=50), LIN), (640, dict(smash, chest={'rot': [44, -50, 0]}), OE), (900, dict(smash, chest={'rot': [46, -54, 0]}), OE), (1300, lcock, IO)], hold=True, blendIn=20)
# The left; and it is not let go of. He looks at the hands on it; at him; and stands up straight: fine.
heldl = mix(hot, head=(6, -20, 0), chest=(14, 44, 0), hips=(4, 16, 0), la=(-94, 20, 0), lf=-6, ra=(30, 0, 24), rf=-70, rl=(-30, 0, 10), rs=34, ll=(28, 0, -10), ls=14)
pull = lambda k: dict(heldl, chest={'rot': [14 - 16 * k, 44 - 14 * k, 6 * k]}, head={'rot': [10 - 6 * k, -20, 0]})
clip('fvr_held', 1900, [(0, lcock, LIN), (330, heldl, OE), (480, pull(1), IO), (580, pull(0.2), LIN), (680, pull(1), IO), (780, pull(0.3), LIN), (900, dict(pull(0.4), head={'rot': [24, 0, 4]}), IO), (1150, dict(pull(0.2), head={'rot': [-4, -26, 14]}), IO), (1500, dict(pull(0), rightArm={'rot': [-30, -50, 0]}, rightForearm={'rot': [-100, 0, 0]}, head={'rot': [-4, -26, 16]}), IO), (1900, dict(pull(0), rightArm={'rot': [-60, -60, 0]}, rightForearm={'rot': [-110, 0, 0]}, head={'rot': [10, -10, 10]}), IO)], hold=True, blendIn=50)
clip('fvr_blown', 1300, [(0, pull(0), LIN), (120, mix(hot, head=(30, 0, 0), chest=(-20, -30, 0), ra=(-90, -60, 0), rf=-110, la=(-30, 0, -70), rl=(-30, 0, 10), rs=50, ll=(10, 0, -10), ls=40), OE), (1300, mix(hot, head=(40, 0, 0), chest=(20, -20, 0), ra=(-90, -60, 0), rf=-110, rl=(-30, 0, 10), rs=60, ll=(-10, 0, -10), ls=60), IO)], hold=True, blendIn=20)
# What is left of him: one arm, one good leg. It is enough.
def limp(k):
    (rt, rs), (lt, ls) = stride(k, 0.62), stride((k + 0.5) % 1, 0.34)
    s = math.sin(2 * math.pi * k)
    return pose(head=(12 - 3 * abs(s), 0, 5 * s), chest=(17 + 3 * s, -6, 6 * s + 4), hips=(4, 4 * s, -3 * s), ra=(8 - 12 * s, 0, 9), rf=-14, la=(0, 0, -8), lf=-8, rl=(rt, 0, 5), rs=rs + 6, ll=(lt, 0, -7), ls=ls + 12, x=0.8 * s)
loop('fvr_out', 1200, [(75 * i, limp(i / 16), LIN) for i in range(17)], blendIn=0)
tired = lambda s=0.0: mix(hot, head=(4 + s, 0, 24), chest=(10 + s, 0, 6), ra=(-2, 0, 13 + 0.5 * s), rf=-20, rl=(-10, 0, 9), rs=16, ll=(0, 0, -9), ls=18)
lastw = dict(wind, chest={'rot': [2, 62, 0]}, rightArm={'rot': [30, 0, 60]}, rightForearm={'rot': [-112, 0, 0]}, head={'rot': [4, -50, 12]})
clip('fvr_last', 1700, [(0, limp(0), LIN), (220, mix(hot, head=(18, 0, 0), chest=(14, 0, 4)), IO), (400, tired(0), IO), (470, tired(6), LIN), (540, tired(0), LIN), (610, tired(6), LIN), (700, tired(0), LIN), (1000, lastw, IO), (1120, dict(lastw, chest={'rot': [0, 68, 0]}), LIN), (1220, dict(smash, chest={'rot': [30, -56, 0]}, rightArm={'rot': [-86, -26, 0]}), OE), (1700, dict(smash, chest={'rot': [32, -60, 0]}, rightArm={'rot': [-86, -26, 0]}), OE)], hold=True, blendIn=80)

# ------------------------------------------------------------------ "The Fever": the other one, who has waited four hundred years for this
god = dict(head=(-6, 0, 0), chest=(-2, 0, 0), ra=(0, 0, 9), rf=-14, la=(0, 0, -9), lf=-14, rl=(-5, 0, 6), rs=5, ll=(5, 0, -6), ls=5)
walk('ksh_walk', 1180, reach=0.8, lean=-2, swing=10, head=-1)
staff = mix(god, head=(20, 0, 0), chest=(-8, -20, 0), ra=(-160, 0, 24), rf=-40, rl=(10, 0, 7), rs=10, ll=(-14, 0, -7), ls=12)
clip('ksh_raise', 1700, [(0, pose(**god), LIN), (500, mix(god, head=(24, 0, 0), ra=(-40, 0, 8), rf=-40), IO), (1100, staff, IO), (1700, dict(staff, chest={'rot': [-11, -24, 0]}), IO)], hold=True, blendIn=160)
clip('ksh_turn', 1150, [(0, staff, LIN), (120, mix(god, head=(6, 0, 0), chest=(-14, 0, 0), ra=(-120, 0, 30), rf=-50, la=(-40, 0, -30), lf=-60, rl=(14, 0, 7), rs=16, ll=(-20, 0, -7), ls=20), OE), (500, mix(god, head=(12, 0, -10), chest=(-6, 0, 0), ra=(-50, 0, 16), rf=-40), IO), (1150, mix(god, head=(6, 0, -12), chest=(-6, 0, 0), ra=(-40, 0, 14), rf=-40), IO)], hold=True, blendIn=30)
bent = dict(head=(44, 0, 0), chest=(46, 0, 0), hips=(30, 0, 0), ra=(-96, 0, 14), rf=-14, la=(-96, 0, -14), lf=-14, rl=(-66, 0, 8), rs=20, ll=(-58, 0, -8), ls=26, up=1)
clip('ksh_flung', 900, [(0, pose(**bent), LIN), (120, mix(bent, chest=(56, 0, 0)), OE), (500, mix(bent, hips=(-20, 0, 0), chest=(20, 30, 0), head=(10, 0, 0), ra=(-140, 0, 40), la=(-120, 0, -50)), IO), (900, mix(bent, hips=(-34, 0, 0), chest=(0, 40, 0), head=(-10, 0, 0), ra=(-150, 0, 50), la=(-130, 0, -60)), IO)], hold=True, blendIn=10)
slump = dict(head=(30, 0, 10), chest=(18, 0, 6), hips=(-16, 0, 0), ra=(-10, 0, 30), rf=-20, la=(-6, 0, -34), lf=-24, rl=(-78, 0, 12), rs=40, ll=(-70, 0, -14), ls=62)
clip('ksh_wall', 2900, [(0, mix(slump, chest=(-20, 0, 0), head=(-30, 0, 0), ra=(-60, 0, 70), la=(-60, 0, -70)), LIN), (200, pose(**slump), OE), (1500, mix(slump, head=(26, 0, 8)), IO), (2100, mix(slump, head=(-10, 0, 0), chest=(20, 0, 0)), IO), (2600, mix(god, head=(-10, 0, 0), chest=(30, 0, 0), hips=(6, 0, 0), rl=(-60, 0, 10), rs=80, ll=(-20, 0, -8), ls=60), IO), (2900, mix(god, head=(0, 0, 0), chest=(24, 0, 0)), IO)], hold=True, blendIn=20)
def dash(k):
    (rt, rs), (lt, ls) = stride(k, 1.7), stride((k + 0.5) % 1, 1.7)
    return pose(head=(-26, 0, 0), chest=(40, 0, 0), hips=(6, 0, 0), ra=(56, 0, 22), rf=-20, la=(56, 0, -22), lf=-20, rl=(rt - 14, 0, 5), rs=rs, ll=(lt - 14, 0, -5), ls=ls)
loop('ksh_run', 380, [(48 * i if i < 8 else 380, dash(i / 8), LIN) for i in range(9)], blendIn=50)
hit_ = lambda s, high: mix(god, head=(2, 20 * s, 0), chest=(16, -46 * s, 0), hips=(4, -16 * s, 0), ra=((-100 - 14 * high, -20, 0) if s > 0 else (20, 0, 20)), rf=-6 if s > 0 else -110, la=((-100 - 14 * high, 20, 0) if s < 0 else (20, 0, -20)), lf=-6 if s < 0 else -110, rl=(-28 * s, 0, 8), rs=30, ll=(28 * s, 0, -8), ls=26)
knee_ = mix(god, head=(6, 0, 0), chest=(20, -10, 0), ra=(-70, -10, 10), rf=-60, la=(-70, 10, -10), lf=-60, rl=(-104, 0, 8), rs=110, ll=(10, 0, -6), ls=12, toe=(0, 20))
_keys = [(0, hit_(-1, 0), LIN)]
for _t, _w, _d in FLURRY:
    _p = knee_ if _w == 'K' else hit_(1 if _w == 'R' else -1, 1 if _t % 4 else 0)
    _wind = mix(god, head=(2, 0, 0), chest=(14, {'R': 50, 'L': -50, 'K': 0}[_w], 0), hips=(4, {'R': 20, 'L': -20, 'K': 0}[_w], 0), ra=(-20, 0, 24), rf=-120, la=(-20, 0, -24), lf=-120, rl=(-20, 0, 9), rs=36, ll=(20, 0, -9), ls=30)
    _keys += [(max(20, 50 * _t - 75), _wind, IO), (50 * _t, _p, IE), (50 * _t + 50, _p, LIN)]
clip('ksh_flurry', 2600, _keys + [(2500, mix(god, chest=(8, 20, 0), ra=(-50, 0, 14), rf=-90, la=(-50, 0, -14), lf=-90), IO)], hold=True, blendIn=50)
clip('ksh_wary', 1400, [(0, hit_(1, 0), LIN), (300, mix(god, head=(0, 0, 14), chest=(6, 20, 0), ra=(-30, 0, 14), rf=-60, la=(-50, 0, -14), lf=-60, rl=(20, 0, 8), rs=24, ll=(-26, 0, -8), ls=34), IO), (880, mix(god, head=(0, 0, 14), chest=(6, 20, 0), ra=(-30, 0, 14), rf=-60, la=(-50, 0, -14), lf=-60, rl=(20, 0, 8), rs=24, ll=(-26, 0, -8), ls=34), LIN), (1150, hit_(-1, 1), OE), (1400, hit_(-1, 1), LIN)], hold=True, blendIn=60)
skid = dict(head=(-10, 0, 0), chest=(48, 0, 0), hips=(10, 0, 0), ra=(-70, 0, 10), rf=-10, la=(20, 0, -40), lf=-30, rl=(-84, 0, 14), rs=104, ll=(10, 0, -16), ls=74)
clip('ksh_slid', 1000, [(0, mix(skid, chest=(60, 0, 0), ra=(-90, 0, 10)), LIN), (300, pose(**skid), OE), (800, mix(skid, head=(-24, 0, 0)), IO), (1000, mix(skid, head=(-24, 0, 0), chest=(40, 0, 0)), IO)], hold=True, blendIn=20)
# The leg, under one arm; what is in him goes through it; and an elbow, over the top.
grab = reach(reach(mix(god, head=(8, 0, 0), chest=(18, -20, 0), hips=(4, 0, 0), rl=(20, 0, 9), rs=24, ll=(-28, 0, -9), ls=36), 'left', (-3.6, 15.0, 8.0)), 'right', (3.0, 18.0, 8.6))
elbow = mix(god, head=(6, 30, 0), chest=(26, 62, 0), hips=(6, 20, 0), la=(-88, 40, 0), lf=-142, ra=(20, 0, 20), rf=-80, rl=(34, 0, 9), rs=16, ll=(-44, 0, -9), ls=50)
clip('ksh_catch', 2100, [(0, dash(0.2), LIN), (260, mix(god, chest=(24, 10, 0), ra=(-40, 0, 20), rf=-50, la=(-40, 0, -20), lf=-50, rl=(-30, 0, 9), rs=50, ll=(-10, 0, -9), ls=40), IO), (500, grab, OE), (1050, grab, IO), (1200, dict(grab, chest={'rot': [6, -50, 0]}), IO), (1310, elbow, OE), (1700, elbow, OE), (2100, mix(god, chest=(10, 10, 0), ra=(-50, 0, 12), rf=-90, la=(-50, 0, -12), lf=-90), IO)], hold=True, blendIn=50)
kjab = lambda s, out: mix(hot, head=(0, 8 * s, 0), chest=(6, -30 * s * out, 0), ra=((-96, -10, 6) if s > 0 else (-70, -34, 0)) if out else (-60, -20, 6), rf=(-6 if s > 0 else -100) if out else -110, la=((-96, 10, -6) if s < 0 else (-70, 34, 0)) if out else (-60, 20, -6), lf=(-6 if s < 0 else -100) if out else -110, rl=(20 * s, 0, 8), rs=26, ll=(-20 * s, 0, -8), ls=26)
kstop = lambda g: mix(god, head=(8, 0, 0), chest=(4 - g, 0, 0), ra=(-96, -32, 8), rf=-88, la=(-96, 32, -8), lf=-88, rl=(20, 0, 9), rs=26 + g, ll=(-26, 0, -9), ls=34 + g)
kslip = mix(god, head=(2, 10, -22), chest=(14, 26, 30), hips=(4, 10, 10), ra=(-50, 0, 20), rf=-90, la=(-50, 0, -20), lf=-90, rl=(-34, 0, 18), rs=56, ll=(0, 0, -18), ls=44, x=2.0)
loop('ksh_trade', 600, [(0, kstop(0), LIN), (50, kstop(10), IE), (110, kstop(6), OE), (180, kslip, IE), (250, kslip, LIN), (300, kjab(1, 0), IO), (350, kjab(1, 1), IE), (420, kjab(1, 1), LIN), (500, kjab(-1, 1), IE), (550, kjab(-1, 1), LIN), (600, kstop(0), IO)], blendIn=40)
# A door off its hinges, in both hands, round.
swing0 = mix(god, head=(4, 40, 0), chest=(10, -66, 0), hips=(4, -26, 0), ra=(-80, 30, 0), rf=-40, la=(-86, -10, 0), lf=-50, rl=(-24, 0, 9), rs=30, ll=(20, 0, -9), ls=26)
swing1 = mix(god, head=(4, -10, 0), chest=(18, 50, 0), hips=(6, 22, 0), ra=(-94, -10, 0), rf=-14, la=(-90, 30, 0), lf=-40, rl=(30, 0, 9), rs=16, ll=(-36, 0, -9), ls=44)
clip('ksh_door', 1300, [(0, kjab(1, 0), LIN), (180, swing0, OE), (330, dict(swing0, chest={'rot': [4, -76, 0]}), IO), (540, swing1, OE), (900, dict(swing1, chest={'rot': [20, 58, 0]}), OE), (1300, mix(god, head=(2, 0, 0), chest=(4, 10, 0)), IO)], hold=True, blendIn=40)
palmk = mix(god, head=(2, 24, 0), chest=(6, -34, 0), ra=(-96, -30, 0), rf=-4, rh=(-60, 0, 0), la=(16, 0, -20), lf=-70, rl=(-20, 0, 9), rs=24, ll=(18, 0, -9), ls=18)
tremble = lambda s: dict(palmk, rightArm={'rot': [-96 + s, -30, 0]})
clip('ksh_palm', 3600, [(0, mix(god, head=(2, 0, 0), chest=(4, 10, 0)), LIN), (350, mix(god, chest=(2, 30, 0), ra=(-30, 0, 20), rf=-100), IO), (600, palmk, OE)] + [(700 + 100 * i, tremble(2 if i % 2 else -2), LIN) for i in range(8)] + [(1700, mix(god, head=(4, 0, 0), ra=(-20, 0, 10)), IO), (2650, mix(god, head=(4, 0, -12)), IO), (2820, mix(god, head=(20, -30, -20), chest=(16, -16, -20), ra=(-100, -40, 0), rf=-110, rl=(-10, 0, 14), rs=40, ll=(-24, 0, -6), ls=56), OE), (3100, mix(god, head=(10, -40, 0), chest=(6, -10, -8), ra=(-60, -30, 0), rf=-90), IO), (3600, mix(god, head=(0, 0, 0)), IO)], hold=True, blendIn=80)
sky = lambda s: mix(god, head=(-26 + s, 0, 0), chest=(-12, 0, s), ra=(-168 + s, 0, 20), rf=-16, la=(-168 - s, 0, -20), lf=-16, rl=(-8, 0, 10), rs=8, ll=(8, 0, -10), ls=8)
both = mix(god, head=(6, 0, 0), chest=(24, 0, 0), hips=(6, 0, 0), ra=(-108, -22, 0), rf=-6, rh=(-50, 0, 0), la=(-108, 22, 0), lf=-6, lh=(-50, 0, 0), rl=(26, 0, 9), rs=18, ll=(-36, 0, -9), ls=44)
clip('ksh_gather', 3000, [(0, pose(**god), LIN), (400, sky(0), OE)] + [(500 + 100 * i, sky(2 if i % 2 else -2), LIN) for i in range(10)] + [(1640, mix(god, head=(0, 0, 0), chest=(-10, 0, 0), ra=(-60, -30, 0), rf=-120, la=(-60, 30, 0), lf=-120), IO), (1780, both, OE), (2300, dict(both, chest={'rot': [27, 0, 0]}), OE), (3000, mix(god, chest=(20, 0, 0)), IO)], hold=True, blendIn=60)
hookw = mix(god, head=(0, -30, 0), chest=(10, 56, 0), hips=(4, 20, 0), ra=(10, 0, 70), rf=-90, la=(-50, 0, -20), lf=-60, rl=(20, 0, 9), rs=24, ll=(-30, 0, -9), ls=40)
hooks = mix(god, head=(10, 30, 0), chest=(30, -70, 0), hips=(8, -26, 0), ra=(-96, -60, 0), rf=-20, la=(30, 0, -20), lf=-60, rl=(34, 0, 9), rs=20, ll=(-46, 0, -9), ls=56)
clip('ksh_hook', 2300, [(0, dash(0), LIN), (330, hookw, OE), (560, hookw, LIN), (690, hooks, OE), (1100, dict(hooks, chest={'rot': [34, -78, 0]}), OE), (1700, mix(god, head=(-10, 10, 0), chest=(12, -20, 0), ra=(-40, 0, 10), rf=-70, la=(-40, 0, -14), lf=-70), IO), (2300, mix(god, head=(-10, 0, 0), chest=(-4, 0, 0), ra=(-70, -20, 0), rf=-90, la=(-70, 20, 0), lf=-90), IO)], hold=True, blendIn=50)
clip('ksh_rise', 1000, [(0, pose(**slump), LIN), (400, mix(skid, head=(-6, 0, 0)), IO), (1000, pose(**god), IO)], hold=True, blendIn=200)
# Two fingers, up beside his head; and shut.
snap = reach(mix(god, head=(2, 10, 6), chest=(-4, -8, 0), ra=(-80, -10, 20), rf=-110), 'right', (5.2, 24.0, 6.4))
clip('ksh_snap', 1700, [(0, pose(**god), LIN), (450, snap, IO), (650, dict(snap, rightHand={'rot': [-26, 0, 0]}), IO), (720, dict(snap, rightHand={'rot': [34, 0, 0]}), OE), (1200, dict(snap, rightHand={'rot': [30, 0, 0]}), LIN), (1700, pose(**god), IO)], hold=True, blendIn=120)
clip('ksh_look', 1400, [(0, pose(**god), LIN), (400, mix(god, head=(30, 0, -8)), IO), (1000, mix(god, head=(32, 0, -8), ra=(-50, 0, 12), rf=-70), IO), (1400, mix(god, head=(32, 0, -4), ra=(-120, 0, 24), rf=-60), IO)], hold=True, blendIn=160)
shield = mix(god, head=(20, 0, 0), chest=(-10, 10, 0), ra=(-100, -54, 0), rf=-100, la=(-90, 40, 0), lf=-100, rl=(24, 0, 8), rs=20, ll=(-18, 0, -8), ls=26)
clip('ksh_shield', 4800, [(0, mix(god, head=(32, 0, -4), ra=(-120, 0, 24), rf=-60), LIN), (160, shield, OE), (700, shield, LIN), (1100, mix(god, head=(-20, 40, 0), chest=(0, 10, 0)), IO), (1700, mix(god, head=(-24, -40, 0), chest=(0, -10, 0)), IO), (2300, mix(god, head=(-10, 0, 0)), IO), (3700, mix(god, head=(-10, 0, 0)), LIN), (4000, mix(god, head=(0, 0, 0), chest=(-10, 0, 0), ra=(-50, 0, 20), rf=-90, la=(-50, 0, -20), lf=-90, rl=(20, 0, 8), rs=24, ll=(-20, 0, -8), ls=30), OE), (4800, mix(god, head=(0, 0, 0), chest=(-10, 0, 0), ra=(-70, -20, 6), rf=-90, la=(-70, 20, -6), lf=-90, rl=(20, 0, 8), rs=24, ll=(-20, 0, -8), ls=30), IO)], hold=True, blendIn=40)
clip('ksh_carried', 1500, [(0, pose(**bent), LIN), (700, mix(bent, chest=(40, 14, 6), ra=(-80, 0, 30), la=(-110, 0, -30)), IO), (1100, mix(bent, hips=(0, 0, 0), ra=(-140, 0, 50), la=(-140, 0, -50)), IO), (1500, mix(bent, hips=(-20, 0, 0), chest=(10, 0, 0), ra=(-150, 0, 60), la=(-150, 0, -60)), IO)], hold=True, blendIn=10)
clip('ksh_wade', 700, [(0, mix(god, head=(-10, 0, 0), chest=(20, 0, 0), ra=(-40, 0, 70), la=(-40, 0, -70), rl=(-60, 0, 14), rs=90, ll=(-50, 0, -14), ls=84), LIN), (300, mix(god, head=(-6, 0, 0), chest=(10, 0, 0), ra=(-20, 0, 40), la=(-20, 0, -40), rl=(-10, 0, 12), rs=20, ll=(10, 0, -12), ls=20), IO), (700, mix(god, chest=(2, 40, 0), ra=(30, 0, 30), rf=-100, la=(-50, 0, -14), lf=-40), IO)], hold=True, blendIn=20)
clip('ksh_jab', 1700, [(0, mix(god, chest=(2, 40, 0), ra=(30, 0, 30), rf=-100, la=(-50, 0, -14), lf=-40), LIN), (300, dict(hookw, chest={'rot': [6, 60, 0]}), IO), (400, hit_(1, 0), OE), (850, hit_(1, 0), LIN), (1150, reach(mix(god, head=(24, -10, 0), chest=(4, -6, 0)), 'right', (3.4, 19.5, 8.0)), IO), (1700, reach(mix(god, head=(26, -10, 0), chest=(4, -6, 0)), 'right', (3.4, 19.5, 8.0)), IO)], hold=True, blendIn=20)
dip = mix(god, head=(-22, 0, 0), chest=(46, 0, 0), hips=(14, 0, 0), ra=(-40, 0, 16), rf=-6, la=(-40, 0, -16), lf=-6, rl=(-46, 0, 16), rs=66, ll=(-40, 0, -16), ls=62)
clip('ksh_plunge', 3000, [(0, mix(god, head=(24, 0, 0)), LIN), (250, mix(god, head=(-4, 0, 0), chest=(-8, 0, 0), ra=(-110, 0, 30), rf=-40, la=(-110, 0, -30), lf=-40), IO), (420, dip, OE), (1500, dict(dip, chest={'rot': [44, 0, 0]}), IO), (2200, mix(god, head=(4, -30, 0), chest=(4, -10, 0)), IO), (3000, mix(god, head=(12, -50, 0), chest=(4, -20, 0)), IO)], hold=True, blendIn=60)
clip('ksh_struck', 700, [(0, mix(god, head=(50, 20, 10), chest=(40, 20, 10), ra=(-30, 0, 40), la=(-30, 0, -40), rl=(-30, 0, 12), rs=60, ll=(-20, 0, -12), ls=56), LIN), (300, mix(god, head=(30, 10, 10), chest=(30, 10, 6), rl=(-20, 0, 12), rs=44, ll=(-10, 0, -12), ls=40), OE), (700, mix(god, head=(-6, 0, 0), chest=(14, 0, 0), ra=(-60, -10, 10), rf=-60, la=(-60, 10, -10), lf=-60), IO)], hold=True, blendIn=10)
clutch = reach(reach(mix(god, head=(-4, 0, 0), chest=(12, 0, 0), rl=(16, 0, 12), rs=24, ll=(-26, 0, -12), ls=36), 'right', (1.4, 20.6, 9.8)), 'left', (-1.4, 18.6, 9.0))
squeeze = lambda s: dict(clutch, chest={'rot': [12 + s, 0, s]}, head={'rot': [-4 - s, 0, 0]})
clip('ksh_grip', 2000, [(0, mix(god, head=(-6, 0, 0), chest=(14, 0, 0), ra=(-60, -10, 10), rf=-60, la=(-60, 10, -10), lf=-60), LIN), (200, clutch, OE)] + [(300 + 100 * i, squeeze(2 if i % 2 else -2), LIN) for i in range(14)] + [(2000, squeeze(4), LIN)], hold=True, blendIn=30)
spent = dict(head=(26, 0, 6), chest=(26, 0, 4), hips=(6, 0, 0), ra=(-30, 0, 10), rf=-10, la=(-20, 0, -14), lf=-14, rl=(-88, 0, 10), rs=90, ll=(-4, 0, -10), ls=92)
clip('ksh_kneel', 4100, [(0, pose(**spent), LIN), (800, mix(spent, chest=(30, 0, 4)), IO), (1500, mix(spent, chest=(24, 0, 4)), IO), (2300, mix(spent, head=(-14, 0, 4), chest=(18, 0, 2)), IO), (4100, mix(spent, head=(-18, 0, 4), chest=(16, 0, 2)), IO)], hold=True, blendIn=0)
