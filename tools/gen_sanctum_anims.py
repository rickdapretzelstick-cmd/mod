#!/usr/bin/env python3
"""The body clips of the sanctums' scenes (docs/SANCTUMS_PROMPT.md). Run: python3 tools/gen_sanctum_anims.py

As in gen_first_death_anims.py: a pose is angles, thighs forward are x-, shins bend x+, and the height of the hips is worked out
from the legs so that the standing foot is on the ground in every key."""
import json
import math
import os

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


def walk(name, ms, reach=1.0, lean=2.0, swing=18.0, head=-2.0, look=0.0, **arms):
    keys = []
    for i in range(17):
        k = i / 16
        (rt, rs), (lt, ls) = stride(k, reach), stride((k + 0.5) % 1, reach)
        sway, turn = math.sin(2 * math.pi * k), math.cos(2 * math.pi * k)
        a = dict(ra=(swing * turn, 0, 6), rf=-14 - 6 * max(0, -turn), la=(-swing * turn, 0, -6), lf=-14 - 6 * max(0, turn))
        a.update(arms)
        keys.append((round(ms * k), pose(head=(head - 0.8 * math.cos(4 * math.pi * k), look + 3 * turn, 0), chest=(lean + math.cos(4 * math.pi * k), -5 * turn, 1.1 * sway),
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
print('sanctum clips written:', len(os.listdir(OUT)))
