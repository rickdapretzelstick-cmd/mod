#!/usr/bin/env python3
"""Mahito's body clips (docs/ANIMATION.md). Run: python3 tools/gen_mahito_anims.py

mahito_touch: he sinks and draws the open hand back past his hip, head tilted at them; the step and the arm go together, palm
first, at 400 ms (config touchTick 8); it stays on them, fingers spread, while the soul gives, and is taken away slowly."""
import json
import math
import os

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../src/main/resources/assets/jjk/animations/mahito')


def pose(head=(0, 0, 0), chest=(0, 0, 0), hips=(0, 0, 0), ra=(0, 0, 6), rf=0, la=(0, 0, -6), lf=0, rl=(0, 0, 3), rs=0, ll=(0, 0, -3), ls=0,
         x=0, z=0, rh=(0, 0, 0), lh=(0, 0, 0), toe=(0, 0)):
    """Angles as in the clips (thighs forward x-, shins bend x+); the root as high as the straighter leg allows."""
    def drop(t, s, spread):
        return 12 - (6 * math.cos(math.radians(t)) + 6 * math.cos(math.radians(t + s))) * math.cos(math.radians(spread))
    y = -min(drop(rl[0], rs, rl[2]), drop(ll[0], ls, ll[2]))
    b = {'head': head, 'chest': chest, 'hips': hips, 'rightArm': ra, 'rightForearm': (rf, 0, 0), 'rightHand': rh, 'leftArm': la,
         'leftForearm': (lf, 0, 0), 'leftHand': lh, 'rightThigh': rl, 'rightShin': (rs, 0, 0), 'rightFoot': (-(rl[0] + rs) * 0.9 + toe[0], 0, 0),
         'leftThigh': ll, 'leftShin': (ls, 0, 0), 'leftFoot': (-(ll[0] + ls) * 0.9 + toe[1], 0, 0)}
    out = {k: {'rot': [round(float(a), 2) for a in v]} for k, v in b.items()}
    out['root'] = {'pos': [round(float(x), 2), round(y, 2), round(float(z), 2)]}
    return out


def clip(name, duration, keys, **more):
    d = {'name': name, 'duration': duration, 'blendIn': 60, 'blendOut': 180, 'priority': 'SPECIAL', 'authored': 'tools/gen_mahito_anims.py'}
    d.update(more)
    d['keys'] = [{'t': t, 'bones': {k: dict(v, ease=e) for k, v in p.items()}} for t, p, e in keys]
    os.makedirs(OUT, exist_ok=True)
    with open(os.path.join(OUT, name + '.json'), 'w') as f:
        json.dump(d, f, separators=(',', ':'))
        f.write('\n')


low = dict(head=(-14, -16, 12), chest=(16, 30, 0), hips=(0, 16, 0), ra=(38, 6, 26), rf=-96, rh=(-40, 0, 0), la=(-46, 14, -10), lf=-34, lh=(-20, 0, 0),
           rl=(26, 0, 7), rs=38, ll=(-46, 0, -6), ls=56)
deep = dict(low, chest=(20, 38, 0), ra=(48, 6, 30), rf=-108, head=(-18, -24, 16))
hit = dict(head=(-6, 26, 10), chest=(14, -36, 0), hips=(6, -16, 0), ra=(-92, -14, 0), rf=-4, rh=(-72, 0, 0), la=(34, 0, -30), lf=-52,
           rl=(34, 0, 5), rs=12, ll=(-52, 0, -5), ls=48, toe=(26, 0))
press = dict(hit, chest=(18, -40, 0), ra=(-95, -18, 0), rf=0, rh=(-80, 0, 0), head=(-10, 30, 18))
away = dict(head=(-4, 6, 8), chest=(4, -10, 0), ra=(-34, -4, 10), rf=-42, rh=(-24, 0, 0), la=(10, 0, -10), lf=-18, rl=(12, 0, 4), rs=8, ll=(-16, 0, -4), ls=16)
clip('mahito_touch', 900, [
    (0, pose(head=(-6, -4, 4), chest=(6, 10, 0), ra=(10, 0, 14), rf=-40, la=(-14, 0, -8), lf=-20, rl=(8, 0, 4), rs=14, ll=(-16, 0, -4), ls=22), 'EASE_OUT'),
    (170, pose(**low), 'EASE_OUT'),
    (290, pose(**deep), 'EASE_IN_OUT'),
    (400, pose(**hit), 'EASE_IN'),
    (470, pose(**press), 'EASE_OUT'),
    (680, pose(**dict(press, head=(-12, 32, 22), chest=(17, -39, 1))), 'EASE_IN_OUT'),
    (900, pose(**away), 'EASE_IN_OUT')])
