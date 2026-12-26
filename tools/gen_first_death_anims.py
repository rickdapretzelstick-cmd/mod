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

# ------------------------------------------------------------------ Hakari: it lands. Slowly, he starts to grin
hung = dict(ra=(-24, 0, 58), rf=-30, la=(-10, 0, -64), lf=-22, rl=(-20, 0, 8), rs=16, ll=(12, 0, -8), ls=22)
clip('fd_hakari_hit', 4000, [
    (0, pose(head=(-10, 0, 0), chest=(4, 0, 0)), 'LINEAR'),
    (110, pose(**dict(hung, head=(-52, 24, 14), chest=(-24, 14, 8), hips=(-6, 6, 0))), 'EASE_OUT'),
    (420, pose(**dict(hung, head=(-58, 28, 18), chest=(-29, 17, 10), hips=(-8, 8, 0), ra=(-30, 0, 70), la=(-14, 0, -78))), 'EASE_OUT'),
    (1500, pose(**dict(hung, head=(-46, 22, 16), chest=(-22, 14, 8), hips=(-5, 6, 0), ra=(-18, 0, 44), la=(-8, 0, -50))), 'EASE_IN_OUT'),
    (2500, pose(head=(-16, 10, 12), chest=(-8, 8, 4), ra=(-6, 0, 22), rf=-20, la=(-4, 0, -26), lf=-16, rl=(-8, 0, 7), rs=8, ll=(8, 0, -7), ls=9), 'EASE_IN_OUT'),
    (3300, pose(head=(10, 0, 8), chest=(6, 0, 2), ra=(-12, 0, 18), rf=-44, la=(-8, 0, -18), lf=-36, rl=(-9, 0, 9), rs=14, ll=(8, 0, -9), ls=12), 'EASE_IN_OUT'),
    (4000, pose(head=(14, 0, 9), chest=(10, 0, 0), ra=(-14, 0, 24), rf=-74, la=(-12, 0, -24), lf=-70, rl=(-14, 0, 11), rs=26, ll=(10, 0, -11), ls=20), 'EASE_IN_OUT')],
     hold=True, blendIn=30)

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

# ------------------------------------------------------------------ Miwa: past it, and the blade put away
noto = json.load(open(os.path.join(BASE, 'miwa/miwa_abs_noto.json')))
first = {b: dict(v) for b, v in noto['keys'][0]['bones'].items()}


def breathe(k):
    b = json.loads(json.dumps(first))
    b['chest']['rot'][0] += k
    b['head']['rot'][0] += k * 0.6
    return b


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
