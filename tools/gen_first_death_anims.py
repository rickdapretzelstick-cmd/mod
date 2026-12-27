#!/usr/bin/env python3
"""The body clips of the six first-death scenes (docs/AWAKENING_SCENES.md). Run: python3 tools/gen_first_death_anims.py

Clips follow docs/ANIMATION.md. Times are the scenes' own ticks (50 ms). The height of the hips is worked out from the legs,
so the standing foot is on the ground in every key. Miwa's two are her own draw clips' poses and sword path (solved in
gen_miwa_anims.py), re-timed: held long after the cut, and put away very slowly."""
import json
import math
import os

BASE = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../src/main/resources/assets/jjk/animations')
OUT = os.path.join(BASE, 'first_death')
WHO = 'tools/gen_first_death_anims.py'


def pose(head=(0, 0, 0), chest=(0, 0, 0), hips=(0, 0, 0), ra=(0, 0, 6), rf=0, la=(0, 0, -6), lf=0, rl=(0, 0, 3), rs=0, ll=(0, 0, -3), ls=0,
         x=0, z=0, up=0, rh=(0, 0, 0), lh=(0, 0, 0), toe=(0, 0)):
    """One key: angles as in the clips; thighs forward are x-, shins bend x+. Feet are kept flat (but for `toe`), and the root as
    high as the straighter leg allows."""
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
    d = {'name': name, 'duration': duration, 'blendIn': 80, 'blendOut': 160, 'priority': 'SPECIAL', 'authored': WHO}
    d.update(more)
    d['keys'] = [{'t': t, 'bones': {k: dict(v, ease=e) for k, v in p.items()}} for t, p, e in keys]
    with open(os.path.join(OUT, name + '.json'), 'w') as f:
        json.dump(d, f, separators=(',', ':'))
        f.write('\n')


# ------------------------------------------------------------------ Gojo: hands in his pockets, never hurried
POCKETS = dict(ra=(14, 0, 13), rf=-34, la=(14, 0, -13), lf=-34)
stand = dict(POCKETS, head=(-3, 0, 2), chest=(-2, 0, 0), rl=(-4, 0, 4), rs=4, ll=(5, 0, -4), ls=2)
clip('fd_gojo_stand', 2400, [
    (0, pose(**stand), 'EASE_OUT'),
    (1200, pose(**dict(stand, head=(-5, 0, 3), chest=(-3.5, 0, 0), ra=(15, 0, 14.5), la=(15, 0, -14.5))), 'EASE_IN_OUT'),
    (2400, pose(**stand), 'EASE_IN_OUT')], loop=True, loopStart=0, loopEnd=2400, blendIn=180)


def stride(k):
    """One leg at k of its cycle (0 = its heel lands): straight and carried back under him, then folded and swung through."""
    if k < 0.55:
        u = k / 0.55
        return -27 + 50 * u, 4 + 5 * math.sin(math.pi * u) + 9 * max(0, u - 0.7) / 0.3
    u = (k - 0.55) / 0.45
    e = u * u * (3 - 2 * u)
    return 23 - 50 * e, 13 * (1 - u) + 44 * math.sin(math.pi * min(1, u * 1.05)) * (1 - 0.25 * u) + 4 * u


keys = []
for i in range(17):
    k = i / 16
    (rt, rs), (lt, ls) = stride(k), stride((k + 0.5) % 1)
    sway, turn = math.sin(2 * math.pi * k), math.cos(2 * math.pi * k)
    keys.append((round(800 * k), pose(head=(-3 - 0.8 * math.cos(4 * math.pi * k), 3.5 * turn, 0), chest=(1 + math.cos(4 * math.pi * k), -5 * turn, 1.2 * sway),
                                      hips=(0, 4 * turn, -1.5 * sway), ra=(14 + 3 * turn, 0, 13), rf=-34, la=(14 - 3 * turn, 0, -13), lf=-34,
                                      rl=(rt, 0, 3), rs=rs, ll=(lt, 0, -3), ls=ls, x=0.5 * sway), 'LINEAR'))
clip('fd_gojo_walk', 800, keys, loop=True, loopStart=0, loopEnd=800, blendIn=160)

step_in = dict(POCKETS, chest=(5, -4, 0), hips=(0, -3, 0), head=(-1, 6, 5), rl=(20, 0, 4), rs=9, ll=(-24, 0, -4), ls=20)
clip('fd_gojo_press', 1000, [
    (0, pose(**stand), 'LINEAR'),
    (130, pose(**dict(stand, ll=(-34, 0, -4), ls=48, rl=(6, 0, 4), rs=5, chest=(-3, 0, 0), toe=(0, -8))), 'EASE_IN_OUT'),
    (250, pose(**step_in), 'EASE_IN'),
    (620, pose(**dict(step_in, chest=(6.5, -5, 0), head=(-4, 7, 7))), 'EASE_OUT'),
    (1000, pose(**dict(stand, head=(-4, 3, 4), rl=(4, 0, 4), rs=5, ll=(-7, 0, -4), ls=8)), 'EASE_IN_OUT')], hold=True, blendIn=60)

# ------------------------------------------------------------------ Yuji: inside the blow, and his whole weight down
clip('fd_yuji_slip', 1200, [
    (0, pose(head=(-6, 0, 0), chest=(-8, 0, 0), ra=(-30, -10, 18), rf=-60, la=(-40, 10, -18), lf=-60, rl=(6, 0, 5), rs=8, ll=(-6, 0, -5), ls=8), 'LINEAR'),
    (90, pose(head=(-14, 18, 10), chest=(-14, 14, 14), hips=(0, 6, 6), ra=(-62, -20, 16), rf=-98, la=(-80, 20, -14), lf=-90, rl=(6, 0, 9), rs=26, ll=(-26, 0, -6), ls=34, x=-1), 'EASE_OUT'),
    (330, pose(head=(-2, 26, 16), chest=(16, 26, 20), hips=(4, 12, 8), ra=(-50, -22, 20), rf=-112, la=(-86, 22, -12), lf=-98, rl=(4, 0, 12), rs=48, ll=(-52, 0, -8), ls=70, x=-3), 'EASE_IN_OUT'),
    (640, pose(head=(-8, 16, 4), chest=(24, 34, 6), hips=(6, 18, 0), ra=(4, 20, 26), rf=-108, la=(-88, 20, -14), lf=-72, rl=(16, 0, 9), rs=58, ll=(-58, 0, -6), ls=64, x=-2), 'EASE_IN_OUT'),
    (860, pose(head=(-10, 12, 0), chest=(18, 30, 0), hips=(6, 20, 0), ra=(18, 26, 26), rf=-112, la=(-84, 20, -14), lf=-60, rl=(14, 0, 8), rs=34, ll=(-78, 0, -6), ls=72, x=0), 'EASE_IN_OUT'),
    (1000, pose(head=(-6, -10, 0), chest=(20, 40, 0), hips=(8, 26, 0), ra=(26, 32, 27), rf=-118, la=(-92, 28, -15), lf=-38, rl=(36, 0, 8), rs=38, ll=(-46, 0, -6), ls=62), 'EASE_IN'),
    (1200, pose(head=(4, -26, 0), chest=(14, 50, 0), hips=(12, 28, 0), ra=(26, 34, 27), rf=-119, la=(-93, 30, -15), lf=-35, rl=(34, 0, 8), rs=50, ll=(-38, 0, -6), ls=54), 'EASE_OUT')],
     hold=True, blendIn=50)

# The flash holds them both, and he goes on driving it in: lower, further, his whole back behind it (he starts as the punch left him).
fist = dict(chest=(13, -52, 0), head=(-2, 31, 0), hips=(26, -30, 0), ra=(-104, 0, -2), rf=0, rh=(-12, 0, 0), la=(34, -22, -18), lf=-36, rl=(50, 0, 4), rs=4, ll=(-46, 0, -4), ls=52)
clip('fd_yuji_drive', 1500, [
    (0, pose(z=8, **fist), 'LINEAR'),
    (260, pose(z=8, **dict(fist, chest=(10, -46, 2), ra=(-98, 0, 0), rf=-10)), 'EASE_OUT'),
    (900, pose(z=9.5, **dict(fist, chest=(19, -60, 3), head=(-10, 38, 4), ra=(-108, -6, -2), la=(46, -26, -26), lf=-62, rl=(54, 0, 5), ll=(-56, 0, -4), ls=66)), 'EASE_IN_OUT'),
    (1500, pose(z=11, **dict(fist, chest=(26, -68, 4), head=(-14, 44, 5), ra=(-112, -10, -2), la=(56, -28, -32), lf=-78, rl=(58, 0, 5), ll=(-62, 0, -4), ls=74)), 'EASE_IN')],
     hold=True, blendIn=60)

# Through it. He stays where it left him, then stands, and looks at the fist that did that.
clip('fd_yuji_through', 2700, [
    (0, pose(z=11, **dict(fist, chest=(26, -68, 4), head=(-14, 44, 5), ra=(-112, -10, -2), la=(56, -28, -32), lf=-78, rl=(58, 0, 5), ll=(-62, 0, -4), ls=74)), 'LINEAR'),
    (90, pose(z=13, **dict(fist, chest=(32, -84, 8), head=(-18, 58, 6), ra=(-100, -34, 6), rf=-4, la=(62, -30, -40), lf=-60, rl=(62, 0, 6), ll=(-66, 0, -4), ls=76)), 'EASE_OUT'),
    (700, pose(z=12, **dict(fist, chest=(28, -76, 7), head=(-16, 54, 5), ra=(-94, -30, 8), rf=-10, la=(48, -26, -34), lf=-52, rl=(60, 0, 6), ll=(-64, 0, -4), ls=74)), 'EASE_IN_OUT'),
    (1250, pose(z=6, head=(10, 20, 2), chest=(12, -22, 2), hips=(6, -10, 0), ra=(-44, -4, 14), rf=-34, la=(12, 0, -16), lf=-24, rl=(26, 0, 6), rs=16, ll=(-24, 0, -5), ls=30), 'EASE_IN_OUT'),
    (1650, pose(z=2, head=(20, 14, 4), chest=(4, -6, 0), hips=(0, -4, 0), ra=(-24, 2, 12), rf=-76, rh=(0, 30, 0), la=(6, 0, -12), lf=-16, rl=(10, 0, 5), rs=6, ll=(-8, 0, -5), ls=9), 'EASE_IN_OUT'),
    (2200, pose(z=2, head=(22, 14, 5), chest=(5, -6, 0), hips=(0, -4, 0), ra=(-26, 2, 12), rf=-80, rh=(0, -20, 0), la=(6, 0, -12), lf=-16, rl=(10, 0, 5), rs=6, ll=(-8, 0, -5), ls=9), 'EASE_IN_OUT'),
    (2700, pose(z=0, head=(0, 0, 0), chest=(0, 0, 0), ra=(-20, 0, 9), rf=-60, la=(2, 0, -9), lf=-12, rl=(5, 0, 4), rs=4, ll=(-5, 0, -4), ls=5), 'EASE_IN_OUT')],
     hold=True, blendIn=30)

# ------------------------------------------------------------------ Hakari: it lands, and takes his arm. Slowly, he starts to grin
# (His left arm is not there from the blow until it grows back: what it does until then is nobody's to see.)
hung = dict(ra=(-24, 0, 58), rf=-30, la=(-30, 0, -40), lf=-10, rl=(-20, 0, 8), rs=16, ll=(12, 0, -8), ls=22)
hold_it = dict(ra=(-42, -62, 0), rf=-84, la=(0, 0, -10), lf=-10)
clip('fd_hakari_hit', 4000, [
    (0, pose(head=(-10, 0, 0), chest=(4, 0, 0), la=(-30, 0, -40)), 'LINEAR'),
    (110, pose(**dict(hung, head=(-34, 24, 14), chest=(-20, 34, 10), hips=(-6, 14, 0))), 'EASE_OUT'),
    (420, pose(**dict(hung, head=(-30, 20, 16), chest=(-18, 40, 12), hips=(-8, 16, 0), ra=(-30, 0, 66))), 'EASE_OUT'),
    # Down over it, his good hand going to where it was.
    (1000, pose(head=(26, -26, 4), chest=(22, 14, 4), hips=(4, 6, 0), rl=(-22, 0, 8), rs=34, ll=(10, 0, -8), ls=32, **hold_it), 'EASE_IN_OUT'),
    (1700, pose(head=(24, -20, 2), chest=(20, 12, 3), hips=(4, 6, 0), rl=(-21, 0, 8), rs=32, ll=(10, 0, -8), ls=30, **hold_it), 'EASE_IN_OUT'),
    # And up again, from under his brow, grinning.
    (2500, pose(head=(12, -14, 7), chest=(16, 8, 3), hips=(3, 4, 0), rl=(-18, 0, 8), rs=26, ll=(9, 0, -8), ls=25, **hold_it), 'EASE_IN_OUT'),
    (3400, pose(head=(-4, -12, 9), chest=(10, 6, 3), hips=(2, 4, 0), rl=(-14, 0, 8), rs=20, ll=(9, 0, -8), ls=20, **hold_it), 'EASE_IN_OUT'),
    (4000, pose(head=(-8, -12, 10), chest=(8, 6, 3), hips=(2, 4, 0), rl=(-14, 0, 8), rs=19, ll=(9, 0, -8), ls=19, **hold_it), 'EASE_IN_OUT')],
     hold=True, blendIn=30)

# The jackpot lifts him upright, the stump held out; he watches it come, turns the hand over, and shuts it.
reach = dict(ra=(-10, 0, 20), rf=-26, rl=(-14, 0, 9), rs=14, ll=(14, 0, -9), ls=12)
clip('fd_hakari_regrow', 2600, [
    (0, pose(head=(-8, -12, 10), chest=(8, 6, 3), rl=(-14, 0, 8), rs=19, ll=(9, 0, -8), ls=19, **hold_it), 'LINEAR'),
    (140, pose(head=(-30, 0, 0), chest=(-16, 0, 0), ra=(-30, 0, 70), rf=-24, la=(-30, 0, -70), lf=-14, rl=(-10, 0, 10), rs=8, ll=(10, 0, -10), ls=8), 'EASE_OUT'),
    (420, pose(head=(-26, 0, 0), chest=(-14, 0, 0), ra=(-26, 0, 64), rf=-28, la=(-60, -8, -40), lf=-12, rl=(-10, 0, 10), rs=8, ll=(10, 0, -10), ls=8), 'EASE_IN_OUT'),
    (640, pose(**dict(reach, head=(4, -40, 6), chest=(0, 10, 0), la=(-78, 4, -8), lf=-10)), 'EASE_IN_OUT'),
    (1700, pose(**dict(reach, head=(6, -38, 9), chest=(2, 8, 0), la=(-82, 6, -6), lf=-14, lh=(0, 20, 0))), 'EASE_IN_OUT'),
    (2050, pose(**dict(reach, head=(8, -34, 9), chest=(3, 6, 0), la=(-80, 6, -6), lf=-26, lh=(0, -40, 0))), 'EASE_IN_OUT'),
    # The fist, brought up between him and it.
    (2300, pose(**dict(reach, head=(6, -20, 8), chest=(4, -4, 0), la=(-58, 4, -10), lf=-92, lh=(-10, 0, 0))), 'EASE_IN_OUT'),
    (2600, pose(**dict(reach, head=(5, -8, 6), chest=(5, -16, 0), la=(-44, -14, -20), lf=-116, ra=(-62, -6, 8), rf=-92, rl=(-20, 0, 8), rs=26, ll=(18, 0, -8), ls=22)), 'EASE_IN')],
     hold=True, blendIn=40)

# Done: the new hand opened and shut once more, a roll of the shoulder. It'll do.
clip('fd_hakari_after', 1400, [
    (0, pose(head=(0, 0, 0), ra=(-20, 0, 16), rf=-40, la=(-30, 0, -14), lf=-60), 'LINEAR'),
    (300, pose(head=(16, -10, 6), chest=(2, 6, 0), ra=(4, 0, 12), rf=-14, la=(-34, 2, -12), lf=-84, lh=(-10, 0, 0), rl=(-6, 0, 6), rs=6, ll=(8, 0, -6), ls=6), 'EASE_IN_OUT'),
    (650, pose(head=(17, -11, 7), chest=(3, 6, 0), ra=(4, 0, 12), rf=-14, la=(-36, 2, -12), lf=-88, lh=(24, 30, 0), rl=(-6, 0, 6), rs=6, ll=(8, 0, -6), ls=6), 'EASE_IN_OUT'),
    (900, pose(head=(8, -6, 8), chest=(0, 4, -2), ra=(4, 0, 12), rf=-14, la=(-28, 2, -13), lf=-76, lh=(-16, 0, 0), rl=(-6, 0, 6), rs=6, ll=(8, 0, -6), ls=6), 'EASE_IN_OUT'),
    (1400, pose(head=(-6, 0, 6), chest=(-3, 0, 0), ra=(2, 0, 12), rf=-12, la=(0, 0, -13), lf=-16, rl=(-6, 0, 6), rs=6, ll=(8, 0, -6), ls=6), 'EASE_IN_OUT')],
     hold=True, blendIn=160)

# ------------------------------------------------------------------ Yuta: arms up, eyes shut. And then the shadow is hers
curl = dict(head=(34, -14, 0), chest=(30, -8, 0), hips=(6, 0, 0), ra=(-128, -34, 0), rf=-96, la=(-124, 34, 0), lf=-98, rl=(-34, 0, 5), rs=64, ll=(-16, 0, -5), ls=62)
ease_up = dict(ra=(-6, 0, 9), rf=-14, la=(-6, 0, -9), lf=-14, rl=(-4, 0, 4), rs=6, ll=(5, 0, -4), ls=4)
clip('fd_yuta_curl', 6700, [
    (0, pose(head=(0, 0, 0), chest=(-4, 0, 0), ra=(-40, -10, 8), rf=-40, la=(-40, 10, -8), lf=-40), 'LINEAR'),
    (260, pose(**curl), 'EASE_OUT'),
    (640, pose(**dict(curl, chest=(33, -9, 1), head=(37, -15, 2))), 'EASE_IN_OUT'),
    (1150, pose(**dict(curl, chest=(31, -8, -1), head=(35, -13, -1))), 'EASE_IN_OUT'),
    # Nothing came. One eye.
    (1700, pose(head=(6, -4, 0), chest=(20, -4, 0), ra=(-104, -30, 4), rf=-88, la=(-98, 30, -4), lf=-90, rl=(-24, 0, 5), rs=44, ll=(-10, 0, -5), ls=42), 'EASE_IN_OUT'),
    (2600, pose(head=(-24, 8, 0), chest=(6, 2, 0), ra=(-44, -14, 10), rf=-50, la=(-40, 14, -10), lf=-52, rl=(-12, 0, 5), rs=22, ll=(-2, 0, -5), ls=18), 'EASE_IN_OUT'),
    (3300, pose(**dict(ease_up, head=(-34, 4, 0), chest=(-6, 0, 0))), 'EASE_IN_OUT'),
    (4400, pose(**dict(ease_up, head=(-26, 2, 0), chest=(-4, 0, 0))), 'EASE_IN_OUT'),
    (4900, pose(**dict(ease_up, head=(4, 0, 0), chest=(4, 0, 0))), 'EASE_IN_OUT'),
    (5500, pose(**dict(ease_up, head=(-12, 34, 4), chest=(0, 12, 0))), 'EASE_IN_OUT'),
    # His hand, to hers.
    (6200, pose(**dict(ease_up, head=(-18, 42, 7), chest=(-2, 16, 0), ra=(-98, 34, 8), rf=-18, rh=(-14, 0, 0))), 'EASE_IN_OUT'),
    (6700, pose(**dict(ease_up, head=(-14, 40, 10), chest=(-1, 15, 0), ra=(-94, 34, 8), rf=-24, rh=(-10, 0, 0))), 'EASE_IN_OUT')],
     hold=True, blendIn=50, blendOut=260)

# ------------------------------------------------------------------ Ryu: he catches it, and is not impressed
clip('fd_ryu_catch', 900, [
    (0, pose(head=(0, 0, 0), la=(-40, 6, -8), lf=-30), 'LINEAR'),
    (70, pose(head=(2, -8, 0), chest=(2, 16, 0), hips=(0, 6, 0), la=(-92, 14, -4), lf=-16, lh=(-40, 0, 0), ra=(4, 0, 12), rf=-18, rl=(16, 0, 7), rs=12, ll=(-20, 0, -7), ls=20), 'EASE_OUT'),
    (150, pose(head=(5, -6, 0), chest=(-3, 10, 0), hips=(0, 4, 0), la=(-88, 12, -6), lf=-34, lh=(-44, 0, 0), ra=(6, 0, 14), rf=-20, rl=(17, 0, 7), rs=18, ll=(-24, 0, -7), ls=30, z=-1.2), 'EASE_OUT'),
    (420, pose(head=(4, -6, -7), chest=(1, 13, 0), hips=(0, 5, 0), la=(-90, 13, -5), lf=-26, lh=(-42, 0, 0), ra=(5, 0, 12), rf=-20, rl=(15, 0, 7), rs=12, ll=(-20, 0, -7), ls=21, z=-0.6), 'EASE_IN_OUT'),
    (900, pose(head=(5, -6, -10), chest=(1, 13, 0), hips=(0, 5, 0), la=(-90, 13, -5), lf=-26, lh=(-42, 0, 0), ra=(5, 0, 12), rf=-20, rl=(15, 0, 7), rs=12, ll=(-20, 0, -7), ls=21, z=-0.6), 'EASE_IN_OUT')],
     hold=True, blendIn=40)

# Nothing left in front of him. He breathes out, sweeps his hair back up with one hand, and looks at what he made.
clip('fd_ryu_comb', 2300, [
    (0, pose(head=(6, -20, 6), chest=(4, 20, 0), ra=(6, 0, 12), rf=-18, la=(-60, -14, -6), lf=-20, rl=(18, 0, 8), rs=12, ll=(-18, 0, -8), ls=16), 'LINEAR'),
    (380, pose(head=(20, 0, 0), chest=(12, 4, 0), ra=(-34, 0, 14), rf=-60, la=(-6, 0, -14), lf=-18, rl=(10, 0, 7), rs=12, ll=(-10, 0, -7), ls=14), 'EASE_IN_OUT'),
    (720, pose(head=(12, 6, -4), chest=(6, 0, 0), ra=(-146, -30, 4), rf=-88, rh=(-20, 0, 0), la=(0, 0, -12), lf=-14, rl=(7, 0, 6), rs=8, ll=(-7, 0, -6), ls=9), 'EASE_IN_OUT'),
    (1180, pose(head=(-20, 10, -7), chest=(-9, -4, 0), ra=(-168, -26, 10), rf=-112, rh=(-30, 0, 0), la=(4, 0, -13), lf=-16, rl=(5, 0, 6), rs=5, ll=(-5, 0, -6), ls=6), 'EASE_IN_OUT'),
    (1420, pose(head=(-17, 8, -9), chest=(-8, -3, 0), ra=(-120, 10, 58), rf=-84, la=(5, 0, -13), lf=-17, rl=(5, 0, 6), rs=5, ll=(-5, 0, -6), ls=6), 'EASE_IN'),
    (1700, pose(head=(-12, 6, -9), chest=(-6, -2, 0), ra=(-20, 4, 34), rf=-36, la=(6, 0, -13), lf=-18, rl=(5, 0, 6), rs=5, ll=(-5, 0, -6), ls=6), 'EASE_IN_OUT'),
    (2300, pose(head=(-6, 0, -8), chest=(-4, 0, 0), ra=(6, 0, 13), rf=-20, la=(6, 0, -13), lf=-20, rl=(5, 0, 6), rs=5, ll=(-5, 0, -6), ls=6), 'EASE_OUT')],
     hold=True, blendIn=160)

# ------------------------------------------------------------------ Before each scene: them and their item (Thought.lead ticks; it
# leaves the right hand at Thought.gone). Each ends as its scene begins.
easy = dict(rl=(-4, 0, 4), rs=6, ll=(5, 0, -4), ls=5)

# Gojo: looks at the cloth once, brings it up over his eyes, ties it behind his head, and his hands go into his pockets.
clip('fd_gojo_item', 2000, [
    (0, pose(head=(20, -4, 0), chest=(2, 0, 0), ra=(-34, -26, 0), rf=-58, la=(-34, 26, 0), lf=-58, **easy), 'LINEAR'),
    (380, pose(head=(22, -4, 2), chest=(3, 0, 0), ra=(-37, -26, 0), rf=-60, la=(-37, 26, 0), lf=-60, **easy), 'EASE_IN_OUT'),
    (680, pose(head=(12, 0, 0), chest=(3, 0, 0), ra=(-112, -28, 0), rf=-92, la=(-112, 28, 0), lf=-92, **easy), 'EASE_IN_OUT'),
    (980, pose(head=(20, 0, 0), chest=(4, 0, 0), ra=(-150, 6, 26), rf=-124, la=(-150, -6, -26), lf=-124, **easy), 'EASE_IN_OUT'),
    # The knot, pulled tight.
    (1160, pose(head=(22, 0, 0), chest=(0, 0, 0), ra=(-146, 16, 42), rf=-116, la=(-146, -16, -42), lf=-116, **easy), 'EASE_IN'),
    (1340, pose(head=(6, 0, 0), chest=(-2, 0, 0), ra=(-120, 10, 36), rf=-90, la=(-120, -10, -36), lf=-90, **easy), 'EASE_IN_OUT'),
    (1720, pose(**dict(stand, head=(-7, 0, 4), ra=(0, 0, 18), rf=-30, la=(0, 0, -18), lf=-30)), 'EASE_IN_OUT'),
    (2000, pose(**stand), 'EASE_OUT')], hold=True, blendIn=40)

# Yuji: the finger, held up and looked at. Head back, down it goes. Then it fights him for the body, twice; he comes up himself.
clip('fd_yuji_item', 2400, [
    (0, pose(head=(16, -10, 0), chest=(2, -4, 0), ra=(-38, -22, 0), rf=-62, la=(4, 0, -12), lf=-20, **easy), 'LINEAR'),
    (500, pose(head=(14, -12, 6), chest=(1, -5, 0), ra=(-43, -22, 0), rf=-66, la=(4, 0, -12), lf=-24, **easy), 'EASE_IN_OUT'),
    (800, pose(head=(-32, -4, 0), chest=(-10, 0, 0), ra=(-74, -54, 0), rf=-106, la=(8, 0, -16), lf=-30, **easy), 'EASE_IN_OUT'),
    (1000, pose(head=(-36, 0, 0), chest=(-12, 0, 0), ra=(-80, -62, 0), rf=-120, la=(10, 0, -18), lf=-34, **easy), 'EASE_IN'),
    (1180, pose(head=(8, 0, 0), chest=(6, 0, 0), ra=(-76, -46, 0), rf=-112, la=(-10, 0, -14), lf=-40, rl=(-6, 0, 5), rs=10, ll=(5, 0, -5), ls=8), 'EASE_IN'),
    # The first pulse folds him over his own stomach.
    (1380, pose(head=(34, 6, 8), chest=(36, 8, 4), hips=(8, 0, 0), ra=(-34, -52, 0), rf=-86, la=(-30, 52, 0), lf=-90, rl=(-34, 0, 7), rs=58, ll=(-10, 0, -7), ls=50), 'EASE_OUT'),
    (1620, pose(head=(26, 2, 4), chest=(28, 4, 2), hips=(6, 0, 0), ra=(-32, -50, 0), rf=-84, la=(-28, 50, 0), lf=-88, rl=(-28, 0, 7), rs=48, ll=(-8, 0, -7), ls=42), 'EASE_IN_OUT'),
    # The second throws his head back, arms wide, every muscle in it.
    (1760, pose(head=(-34, 0, -8), chest=(-18, 0, -3), hips=(-4, 0, 0), ra=(-6, 0, 44), rf=-58, la=(-6, 0, -44), lf=-58, rl=(-14, 0, 9), rs=20, ll=(10, 0, -9), ls=16), 'EASE_OUT'),
    (2020, pose(head=(-28, 0, -5), chest=(-15, 0, -2), hips=(-3, 0, 0), ra=(-8, 0, 40), rf=-64, la=(-8, 0, -40), lf=-64, rl=(-13, 0, 9), rs=19, ll=(9, 0, -9), ls=16), 'EASE_IN_OUT'),
    (2400, pose(head=(-6, 0, 0), chest=(-8, 0, 0), ra=(-30, -10, 18), rf=-60, la=(-40, 10, -18), lf=-60, rl=(6, 0, 5), rs=8, ll=(-6, 0, -5), ls=8), 'EASE_IN_OUT')], hold=True, blendIn=40)

# Hakari: a ticket out in front of him, scratched with the other thumb; he holds it up, likes what he sees, and flicks it away.
card = dict(ra=(-36, -20, 0), rf=-56)
keys = [(0, pose(head=(18, -8, 0), chest=(2, 0, 0), la=(-34, 40, 0), lf=-64, **card, **easy), 'LINEAR')]
for i in range(1, 9):
    keys.append((110 * i, pose(head=(19, -8, 1), chest=(2, 0, 0), la=(-34 + (3 if i % 2 else -3), 46 if i % 2 else 34, 0), lf=-64 - (5 if i % 2 else 0), **card, **easy), 'EASE_IN_OUT'))
clip('fd_hakari_item', 2100, keys + [
    (1150, pose(head=(4, -14, 8), chest=(-2, -6, 0), ra=(-64, -10, 6), rf=-46, la=(-20, 0, -16), lf=-44, **easy), 'EASE_OUT'),
    (1500, pose(head=(-6, -12, 11), chest=(-5, -6, 0), ra=(-66, -8, 6), rf=-44, la=(-6, 0, -18), lf=-26, **easy), 'EASE_IN_OUT'),
    (1640, pose(head=(-6, -8, 10), chest=(-3, -12, 0), ra=(-92, -34, 4), rf=-88, la=(-6, 0, -18), lf=-26, **easy), 'EASE_IN'),
    (1740, pose(head=(-8, -2, 8), chest=(-2, 10, 0), ra=(-84, 14, 22), rf=-10, la=(-4, 0, -20), lf=-22, **easy), 'EASE_OUT'),
    (2100, pose(head=(-10, 0, 0), chest=(4, 0, 0), la=(-30, 0, -40)), 'EASE_IN_OUT')], hold=True, blendIn=40)

# Yuta: the ring in his open hand. He closes both hands on it and holds it to his chest, bowed over it.
clip('fd_yuta_item', 2300, [
    (0, pose(head=(20, -4, 0), chest=(6, 0, 0), ra=(-34, -26, 0), rf=-54, la=(-28, 30, 0), lf=-60, rl=(-8, 0, 3), rs=14, ll=(2, 0, -3), ls=12), 'LINEAR'),
    (800, pose(head=(23, -5, 3), chest=(8, 0, 0), ra=(-36, -26, 0), rf=-57, la=(-30, 30, 0), lf=-62, rl=(-9, 0, 3), rs=16, ll=(2, 0, -3), ls=14), 'EASE_IN_OUT'),
    (1200, pose(head=(26, 0, 0), chest=(16, 0, 0), ra=(-44, -46, 0), rf=-112, la=(-44, 46, 0), lf=-112, rl=(-14, 0, 3), rs=26, ll=(0, 0, -3), ls=22), 'EASE_IN_OUT'),
    (1800, pose(head=(29, 0, 2), chest=(19, 0, 0), ra=(-46, -48, 0), rf=-116, la=(-46, 48, 0), lf=-116, rl=(-16, 0, 3), rs=30, ll=(0, 0, -3), ls=26), 'EASE_IN_OUT'),
    # And then he remembers what is in front of him.
    (2040, pose(head=(2, 0, 0), chest=(8, 0, 0), ra=(-46, -38, 0), rf=-96, la=(-46, 38, 0), lf=-96, rl=(-8, 0, 3), rs=14, ll=(2, 0, -3), ls=12), 'EASE_OUT'),
    (2300, pose(head=(0, 0, 0), chest=(-4, 0, 0), ra=(-40, -10, 8), rf=-40, la=(-40, 10, -8), lf=-40), 'EASE_IN')], hold=True, blendIn=40)

# Ryu: with something about to hit him, he does his hair. Two strokes, front to back, chin up.
lean = dict(rl=(10, 0, 6), rs=8, ll=(-10, 0, -6), ls=12, la=(6, 0, -14), lf=-34)
clip('fd_ryu_item', 2100, [
    (0, pose(head=(6, 4, 0), chest=(2, 0, 0), ra=(-120, -34, 4), rf=-84, rh=(-10, 0, 0), **lean), 'LINEAR'),
    (260, pose(head=(8, 6, -3), chest=(2, 0, 0), ra=(-142, -32, 4), rf=-92, rh=(-20, 0, 0), **lean), 'EASE_IN_OUT'),
    (640, pose(head=(-16, 9, -7), chest=(-7, -3, 0), ra=(-168, -26, 10), rf=-112, rh=(-30, 0, 0), **lean), 'EASE_IN_OUT'),
    (880, pose(head=(4, 6, -4), chest=(0, 0, 0), ra=(-142, -32, 6), rf=-90, rh=(-20, 0, 0), **lean), 'EASE_IN_OUT'),
    (1240, pose(head=(-20, 10, -8), chest=(-9, -4, 0), ra=(-170, -24, 11), rf=-114, rh=(-30, 0, 0), **lean), 'EASE_IN_OUT'),
    (1440, pose(head=(-18, 8, -9), chest=(-8, -3, 0), ra=(-118, 8, 54), rf=-84, **lean), 'EASE_IN'),
    (1740, pose(head=(-6, 0, -7), chest=(-3, 0, 0), ra=(20, 0, 14), rf=-34, **lean), 'EASE_IN_OUT'),
    (2100, pose(head=(0, 0, 0), la=(-40, 6, -8), lf=-30), 'EASE_IN')], hold=True, blendIn=40)

# ------------------------------------------------------------------ Miwa: past it, and the blade put away
noto = json.load(open(os.path.join(BASE, 'miwa/miwa_abs_noto.json')))
first = {b: dict(v) for b, v in noto['keys'][0]['bones'].items()}


def breathe(k):
    b = json.loads(json.dumps(first))
    b['chest']['rot'][0] += k
    b['head']['rot'][0] += k * 0.6
    return b


# The sword held up before her in both hands, a bow to it, and it goes into her belt; her hands find the scabbard and the hilt.
enter = json.load(open(os.path.join(BASE, 'miwa/miwa_batto_enter.json')))['keys'][0]['bones']
girt = {b: {k: v[k] for k in ('rot', 'pos') if k in v} for b, v in enter.items()}
up = dict(ra=(-34, -30, 0), rf=-56, la=(-26, 34, 0), lf=-62, rl=(-3, 0, 2), rs=4, ll=(3, 0, -2), ls=3)
clip('fd_miwa_item', 2200, [
    (0, pose(head=(4, 0, 0), chest=(2, 0, 0), **up), 'LINEAR'),
    (360, pose(head=(6, 0, 0), chest=(3, 0, 0), **up), 'EASE_IN_OUT'),
    (760, pose(**dict(up, head=(18, 0, 0), chest=(17, 0, 0), ra=(-46, -30, 0), la=(-38, 34, 0))), 'EASE_IN_OUT'),
    (960, pose(**dict(up, head=(16, 0, 0), chest=(15, 0, 0), ra=(-44, -30, 0), la=(-36, 34, 0))), 'EASE_IN_OUT'),
    (1330, pose(head=(20, 14, 0), chest=(8, 12, 0), ra=(-28, -52, 10), rf=-50, la=(-20, 30, 10), lf=-84, rl=(-8, 0, 4), rs=12, ll=(6, 0, -4), ls=10), 'EASE_IN_OUT'),
    (1700, pose(head=(14, 6, 0), chest=(8, 10, 0), ra=(-34, -52, 14), rf=-50, la=(-14, -10, 20), lf=-88, rl=(-14, 0, 5), rs=22, ll=(12, 0, -5), ls=14), 'EASE_IN_OUT'),
    (2200, girt, 'EASE_IN_OUT')], hold=True, blendIn=40)

clip('fd_miwa_after', 1600, [(0, first, 'LINEAR'), (800, breathe(1.6), 'EASE_IN_OUT'), (1600, first, 'EASE_IN_OUT')], loop=True, loopStart=0, loopEnd=1600, blendIn=0)

# Her own timing -> this one's: brought round without hurry, the last inch of steel slower than all of it, the guard home at 1450.
MAP = [(0, 0), (230, 460), (364, 800), (398, 960), (419, 1190), (440, 1450), (640, 2050)]


def when(t):
    for (a, x), (b, y) in zip(MAP, MAP[1:]):
        if t <= b:
            return round(x + (y - x) * (t - a) / (b - a), 1)
    return MAP[-1][1]


d = {k: v for k, v in noto.items() if k != 'keys'}
d.update(name='fd_miwa_noto', duration=2050, authored=WHO, blendIn=60, sheathed=[[when(398), 2050]], bare=[[when(364), when(398)]],
         slide=[[when(t), v] for t, v in noto['slide']], keys=[dict(k, t=round(when(k['t']))) for k in noto['keys']])
with open(os.path.join(OUT, 'fd_miwa_noto.json'), 'w') as f:
    json.dump(d, f, separators=(',', ':'))
    f.write('\n')
