#!/usr/bin/env python3
"""The body clips of "The Sweetest Satisfaction" (sanctum/SweetestSatisfaction.java): the one with the pompadour (sws_*), Yuta and his
sword (yto_*), and Rika on her own rig (sws_rika_*). Run: python3 tools/gen_sweetest_anims.py [only names with this in them]

The rules and the helpers are gen_sanctum_anims.py's; its own clips are not made again for it. Nobody's face does anything: what he
feels is in how his shoulders go, where his head is and what he does with his hands."""
import ast
import math
import os
import sys

import numpy as np

from sword_ik import fk, solve_sword

HERE = os.path.dirname(os.path.abspath(__file__))
with open(os.path.join(HERE, 'gen_sanctum_anims.py')) as f:
    TOOLS = {'pose', 'clip', 'loop', 'mix', 'stride', 'rika_bones', 'rika_at', 'rika', 'her_pose', 'rika_hand', 'reach', 'both_hands'}
    NAMES = {'OUT', 'WHO', 'IO', 'RIKA'}
    tree = ast.parse(f.read())
    tree.body = [n for n in tree.body if isinstance(n, (ast.Import, ast.ImportFrom)) or isinstance(n, ast.FunctionDef) and n.name in TOOLS
                 or isinstance(n, ast.Assign) and any(isinstance(x, ast.Name) and x.id in NAMES for t in n.targets for x in ast.walk(t))]
    exec(compile(tree, 'gen_sanctum_anims.py', 'exec'), globals())
WHO = 'tools/gen_sweetest_anims.py'
ONLY = sys.argv[1] if len(sys.argv) > 1 else ''
_clip = clip


def clip(name, ms, keys, **more):  # noqa: F811
    if ONLY in name:
        _clip(name, ms, keys, **more)


def at(first):
    """Milliseconds from the tick a clip starts on to a tick of the scene."""
    return lambda tick: round((tick - first) * 50)


# ------------------------------------------------------------------ him
cool = dict(head=(-4, 0, 0), chest=(-4, 0, 0), hips=(0, 6, 0), ra=(4, 0, 15), rf=-20, la=(4, 0, -15), lf=-20, rl=(-8, 0, 9), rs=8, ll=(8, 0, -8), ls=5)
low = dict(head=(-6, 0, 0), chest=(12, 14, 0), hips=(4, 14, 0), ra=(-46, 0, 20), rf=-84, la=(-60, 6, -16), lf=-78, rl=(14, 0, 13), rs=24, ll=(-34, 0, -11), ls=38)


from sword_ik import to_author


def on_hips(base, **k):
    """Fists on the hips, the elbows out: solved, so that both are where they should be."""
    p = mix(base, **k)
    for side, m in (('right', 1), ('left', -1)):
        def miss(v):
            q = dict(p, **{side + 'Arm': {'rot': [v[0], v[1] * m, v[2] * m]}, side + 'Forearm': {'rot': [v[3], 0, 0]}})
            w = fk(q)
            el, ha = to_author(w[side + 'Forearm'][:3, 3]), to_author((w[side + 'Hand'] @ np.array([0, 1.5, 0, 1]))[:3])
            return np.concatenate([(ha - np.array([m * 6.2, 14.2, 0.8])) * 1.5, el - np.array([m * 9.0, 18.4, -2.6])])
        best = None
        for s in ([20, 0, 40, -80], [20, 60, 40, -90], [30, -60, 40, -90], [40, 90, 30, -100]):
            v, damp = np.array(s, float), 1.0
            for _ in range(120):
                e = miss(v)
                j = np.stack([(miss(v + d) - e) / 0.01 for d in np.eye(4) * 0.01], 1)
                st = np.linalg.solve(j.T @ j + damp * np.eye(4) * 0.01, -j.T @ e)
                v, damp = (v + st, damp * 0.5) if (miss(v + st) ** 2).sum() < (e ** 2).sum() else (v, damp * 3)
            c = (miss(v) ** 2).sum()
            if best is None or c < best[0]:
                best = (c, v)
        v = best[1]
        p[side + 'Arm'], p[side + 'Forearm'] = {'rot': [round(float(v[0]), 1), round(float(v[1]) * m, 1), round(float(v[2]) * m, 1)]}, {'rot': [round(float(v[3]), 1), 0, 0]}
    return p


T = at(0)
stroke1 = reach(mix(cool, head=(6, 0, 0), chest=(-2, 0, 0)), 'right', (5.2, 32.6, 8.4))
stroke2 = reach(mix(cool, head=(-2, 0, 2), chest=(-5, 0, 0)), 'right', (5.8, 33.6, 0.6))
stroke3 = reach(mix(cool, head=(-10, 0, 4), chest=(-8, 0, 0)), 'right', (5.2, 31.0, -5.4))
point = reach(mix(cool, head=(-6, -6, 6), chest=(-2, -22, 0), hips=(0, -6, 0)), 'right', (1.4, 22.8, 14.5))
beckon = dict(reach(mix(cool, head=(-6, -4, 10), chest=(-3, -18, 0), hips=(0, -6, 0)), 'right', (3.0, 23.0, 11.5)), rightHand={'rot': [40, 0, 0]})
beckon_ = dict(beckon, rightHand={'rot': [-34, 0, 0]})
clip('sws_meet', 10400, [
    (0, pose(**cool), LIN), (T(26), mix(cool, chest=(-6, 0, 0), head=(-6, 0, 0)), IO), (T(44), mix(cool, head=(4, 0, 22), chest=(-3, 0, 4)), IO), (T(58), mix(cool, head=(4, 0, -20), chest=(-3, 0, -3)), IO), (T(68), mix(cool, head=(0, 0, 0)), IO),
    (T(78), stroke1, IO), (T(88), stroke2, IO), (T(97), stroke3, OE), (T(104), stroke3, LIN), (T(114), point, OE), (T(136), dict(point, head={'rot': [-7, -6, 9]}), IO),
    (T(142), beckon, IO), (T(147), beckon_, IO), (T(152), beckon, IO), (T(157), beckon_, IO), (T(162), beckon, IO), (T(176), mix(cool, chest=(2, 6, 0), head=(-2, 0, 3)), IO),
    (T(196), mix(low, chest=(6, 10, 0), rl=(8, 0, 11), ll=(-20, 0, -9), rs=12, ls=22, ra=(-10, 0, 18), rf=-50, la=(-16, 0, -18), lf=-50), IO), (T(208), pose(**low), IO)], hold=True, blendIn=0)

# The first course: out of the hair. Fists back, chin down onto the line of it; it kicks; and what has become of them?
aim = dict(low, chest=(12, 12, 0), head=(-10, -26, 0), hips=(4, 14, 0), ra=(34, 0, 26), rf=-78, la=(30, 0, -28), lf=-82, rl=(24, 0, 13), rs=14, ll=(-32, 0, -11), ls=30)
shot = dict(aim, chest=(2, 12, 0), head=(-14, -26, 0), hips=(-4, 14, 0), ra=(48, 0, 32), rf=-58, la=(44, 0, -34), lf=-62, z=-2.4)
T = at(206)
kick = [(T(240 + 2 * i), mix(shot, chest=(2 + 1.4 * (-1) ** i, 12 + (i % 3 - 1), 0), head=(-14 - 1.2 * (-1) ** i, -26, 0), z=-2.4 - 0.05 * i), LIN) for i in range(28)]
peer = dict(cool, chest=(10, -10, 14), hips=(0, 0, 4), head=(-4, 6, 10), ra=(-6, 0, 20), rf=-30, la=(0, 0, -16), lf=-26, rl=(-6, 0, 14), rs=18, ll=(6, 0, -10), ls=2)
nod = dict(cool, chest=(-6, 0, 0), head=(-10, 0, 8))
clip('sws_shot', 9900, [
    (0, pose(**low), LIN), (T(218), mix(aim, chest=(-4, 14, 0), head=(-4, -20, 0)), IO), (T(228), pose(**aim), IO), (T(235), mix(aim, chest=(19, 12, 0), head=(-8, -26, 0), z=-0.8), IO), (T(238), pose(**shot), OE)] + kick + [
    (T(304), mix(aim, chest=(8, 10, 0), head=(-6, -16, 0), z=-2), IO), (T(318), mix(cool, chest=(4, 0, 0), head=(-2, 0, 0), z=-1), IO), (T(332), pose(**peer), IO), (T(350), mix(peer, chest=(11, -12, 16), head=(-4, 4, 14)), IO),
    (T(362), pose(**nod), OE), (T(367), mix(nod, chest=(-3, 0, 0), ra=(0, 0, 20), la=(0, 0, -20), up=0.3), LIN), (T(371), pose(**nod), LIN), (T(375), mix(nod, chest=(-3, 0, 0), ra=(0, 0, 20), la=(0, 0, -20), up=0.3), LIN), (T(380), pose(**nod), LIN),
    (T(392), mix(low, chest=(4, 14, 0)), IO), (T(404), pose(**low), IO)], hold=True, blendIn=80)

# Both of them. The edge on two crossed arms; off with it; under an arm as long as he is; back from the second cut, all the way;
# and out from under what comes down.
T = at(404)
cross = dict(low, head=(-16, -4, 0), chest=(-2, 0, 0), hips=(4, 0, 0), ra=(-138, -30, 10), rf=-62, la=(-134, 34, -10), lf=-66, rl=(20, 0, 13), rs=32, ll=(-34, 0, -12), ls=50)
hold = [(T(450 + 2 * i), mix(cross, chest=(2 + 1.6 * (-1) ** i, (-1) ** i, 0), rs=40 + i, ls=60 + i, head=(-16, -4 if i < 5 else -4 + 7 * (i - 4), 0), z=-0.6 - 0.12 * i), LIN) for i in range(10)]
duck = dict(head=(-26, 0, 0), chest=(50, 0, 0), hips=(16, 0, 0), ra=(-60, 0, 30), rf=-50, la=(-50, 0, -34), lf=-50, rl=(-84, 0, 22), rs=118, ll=(-70, 0, -22), ls=122)
bent = dict(head=(16, 0, 0), chest=(-44, 0, 0), hips=(-18, 0, 0), ra=(30, 0, 54), rf=-20, la=(30, 0, -56), lf=-20, rl=(-30, 0, 12), rs=62, ll=(-12, 0, -12), ls=58, z=3)
slide = dict(head=(-20, 24, -8), chest=(34, 20, 20), hips=(10, 14, 0), ra=(-56, 0, 40), rf=-10, la=(20, 0, -70), lf=-20, rl=(-78, 0, 30), rs=104, ll=(-8, 0, -48), ls=14)
clip('sws_two', 7700, [
    (0, pose(**low), LIN), (T(420), mix(low, chest=(8, 16, 0), head=(-6, 0, 4)), IO), (T(434), mix(low, chest=(14, 12, 0)), IO), (T(442), mix(cross, chest=(-8, 0, 0), rs=20, ls=36), IO), (T(446), mix(cross, chest=(6, 0, 0), rs=48, ls=70, rl=(6, 0, 13), ll=(-46, 0, -12), z=-0.8), OE)] + hold + [
    (T(474), mix(low, head=(-6, 0, 0), chest=(-10, 0, 0), ra=(-86, 40, 40), rf=-20, la=(-86, -40, -40), lf=-20), OE), (T(479), mix(low, chest=(10, 0, 0), ra=(-60, 0, 40), la=(-60, 0, -40)), IO), (T(484), pose(**duck), OE), (T(493), mix(duck, chest=(54, 0, 0), head=(-20, 0, 0)), LIN),
    (T(500), mix(low, chest=(6, 0, 0)), IO), (T(505), pose(**bent), OE), (T(511), mix(bent, chest=(-48, 6, 0), head=(10, 0, 0)), IO), (T(518), mix(low, chest=(4, -6, 0), head=(-16, 0, 0)), IO), (T(525), mix(low, chest=(16, 10, 14), head=(-34, 0, 0), rl=(-50, 0, 16), rs=70, ll=(-30, 0, -10), ls=60), IO),
    (T(529), mix(slide, chest=(20, 0, 26), rl=(-20, 0, 34), rs=30, up=2), OE), (T(534), pose(**slide), OE), (T(542), mix(slide, chest=(30, 20, 16)), IO), (T(553), mix(cool, chest=(8, 0, 0), head=(4, 0, 0)), IO)], hold=True, blendIn=60)

# It gets out of him: bent over it first, a hand on a knee, and then right back, both arms thrown open.
T = at(552)
bow = dict(head=(18, 0, 6), chest=(34, 6, 4), hips=(8, 0, 0), ra=(-44, 0, 10), rf=-22, la=(-14, 0, -26), lf=-70, rl=(-26, 0, 11), rs=34, ll=(-10, 0, -10), ls=26)
open_ = dict(head=(-34, 0, 0), chest=(-20, 0, 0), hips=(-6, 0, 0), ra=(-30, 0, 74), rf=-24, la=(-30, 0, -74), lf=-24, rh=(-30, 0, 0), lh=(-30, 0, 0), rl=(-6, 0, 13), rs=10, ll=(4, 0, -13), ls=10)
heave = lambda p, d, up, a, b: [(T(a + 2 * i), mix(p, chest=(p['chest'][0] + (d if i % 2 else 0), 0, 0), up=up if i % 2 else 0), LIN) for i in range((b - a) // 2 + 1)]
clip('sws_laugh', 2700, [(0, mix(cool, chest=(8, 0, 0), head=(4, 0, 0)), LIN), (T(556), pose(**bow), OE)] + heave(bow, -5, 0.3, 558, 570) + [(T(576), pose(**open_), OE)] + heave(open_, 5, 0.4, 578, 594) + [
    (T(599), mix(low, chest=(6, 10, 0)), IO), (T(606), mix(low, chest=(30, 0, 0), head=(-20, 0, 0), rl=(-40, 0, 13), rs=76, ll=(-44, 0, -11), ls=80, ra=(40, 0, 24), la=(40, 0, -24), rf=-20, lf=-20), IO)], hold=True, blendIn=120)


# Back over the length of a street, heels over head, and down on both feet and a hand.
def over(turn, p):
    p = {k: dict(v) for k, v in p.items()}
    a = math.radians(turn)
    p['root'] = {'rot': [-turn, 0, 0], 'pos': [0, round(12 - 12 * math.cos(a) - 1.5, 2), round(12 * math.sin(a), 2)]}
    return p


T = at(606)
squat = mix(low, chest=(30, 0, 0), head=(-20, 0, 0), rl=(-40, 0, 13), rs=76, ll=(-44, 0, -11), ls=80, ra=(40, 0, 24), la=(40, 0, -24), rf=-20, lf=-20)
spring = pose(head=(-24, 0, 0), chest=(-26, 0, 0), hips=(-10, 0, 0), ra=(-160, 0, 20), rf=-10, la=(-160, 0, -20), lf=-10, rl=(16, 0, 5), rs=10, ll=(20, 0, -5), ls=14)
tuck = pose(head=(-30, 0, 0), chest=(16, 0, 0), hips=(0, 0, 0), ra=(-60, 0, 30), rf=-60, la=(-60, 0, -30), lf=-60, rl=(-96, 0, 8), rs=100, ll=(-90, 0, -8), ls=104)
opened = pose(head=(10, 0, 0), chest=(4, 0, 0), ra=(-50, 0, 60), rf=-10, la=(-50, 0, -60), lf=-10, rl=(-40, 0, 10), rs=30, ll=(-30, 0, -10), ls=34)
landed = pose(head=(-30, 0, 0), chest=(46, 10, 0), hips=(14, 0, 0), ra=(-66, 0, 12), rf=-6, la=(30, 0, -56), lf=-20, rl=(-92, 0, 20), rs=122, ll=(-66, 0, -26), ls=112)
clip('sws_leap', 1500, [(0, squat, LIN), (T(608), over(20, spring), OE), (T(613), over(110, tuck), LIN), (T(618), over(215, tuck), LIN), (T(623), over(310, opened), LIN), (T(626), over(360, opened), LIN), (T(626) + 1, over(0, opened), LIN), (T(629), landed, OE), (T(636), landed, LIN)], hold=True, blendIn=0)

# One foot, and the other, into the road; and everything there is. And then he takes hold of it.
T = at(636)
root_ = dict(head=(-2, 0, 0), chest=(8, 0, 0), hips=(4, 0, 0), ra=(10, 0, 36), rf=-74, la=(10, 0, -36), lf=-74, rl=(-22, 0, 24), rs=34, ll=(-22, 0, -24), ls=34)
stamp = lambda s: mix(root_, chest=(4, 0, 6 * s), **({'rl': (-64, 0, 22), 'rs': 70} if s < 0 else {'ll': (-64, 0, -22), 'ls': 70}))
swell = lambda i: mix(root_, head=(-2 - 3 * (i % 2), 0, (-1) ** (i // 2)), chest=(8 - 0.35 * i + 1.6 * (-1) ** i, 0, 0), ra=(10 + 0.3 * i, 0, 36 + 2 * (-1) ** i), la=(10 + 0.3 * i, 0, -36 - 2 * (-1) ** i))
burst = mix(root_, head=(-34, 0, 0), chest=(-20, 0, 0), ra=(30, 0, 56), la=(30, 0, -56), rf=-50, lf=-50)
# (It gathers at the end of the hair, so that is held level and steady, and all the rest of him is behind it.)
G = [mix(root_, head=(-2, 0, 0), chest=(4 + 2 * k, 0, 0), ra=(16 + 8 * k, 0, 40 + 2 * k), la=(16 + 8 * k, 0, -40 - 2 * k), rf=-84, lf=-84, rs=36 + 5 * k, ls=36 + 5 * k, rl=(-24 - 3 * k, 0, 24), ll=(-24 - 3 * k, 0, -24)) for k in range(4)]
drawn = mix(root_, head=(2, 0, 0), chest=(-12, 0, 0), hips=(-4, 0, 0), ra=(-34, 0, 34), la=(-34, 0, -34), rf=-100, lf=-100, rl=(-30, 0, 24), rs=48, ll=(-14, 0, -24), ls=36)
clip('sws_full', 8400, [(0, landed, LIN), (T(646), mix(root_, chest=(14, 0, 0), head=(-10, 0, 0)), IO), (T(650), stamp(-1), IO), (T(653), mix(root_, chest=(12, 0, -4)), IE), (T(658), stamp(1), IO), (T(661), mix(root_, chest=(12, 0, 4)), IE)] + [
    (T(666 + 2 * i), swell(i), LIN) for i in range(16)] + [(T(702), burst, OE)] + [(T(704 + 2 * i), dict(burst, chest={'rot': [-20 + 2.0 * (-1) ** i, 0, 0]}), LIN) for i in range(8)] + [
    (T(732), G[0], IO), (T(746), G[1], IO), (T(760), G[2], IO), (T(774), G[3], IO), (T(788), G[3], LIN), (T(799), drawn, IO), (T(804), drawn, LIN)], hold=True, blendIn=0)

# All of him behind it: the hair at them like the barrel of a gun, both arms thrown back.
T = at(802)
give = lambda i: dict(GIVE, chest={'rot': [22 + 1.5 * (-1) ** i, 0, 1.2 * (-1) ** (i // 2)]}, head={'rot': [-20 - (-1) ** i, 0, 0]})
GIVE = mix(root_, chest=(22, 0, 0), head=(-20, 0, 0), hips=(8, 0, 0), ra=(52, 0, 40), la=(52, 0, -40), rf=-16, lf=-16, rl=(30, 0, 16), rs=12, ll=(-50, 0, -14), ls=58)
clip('sws_beam', 6600, [(0, drawn, LIN), (T(805), GIVE, OE)] + [(T(807 + 2 * i), give(i), LIN) for i in range(62)] + [(6600, give(1), LIN)], hold=True, blendIn=0)

# And then: are they—? They are. Look at that. Hands on his hips; it goes through his shoulders; head on one side, as if at a menu.
T = at(930)
slack = dict(cool, head=(10, 0, 0), chest=(16, 0, 0), ra=(-14, 0, 12), rf=-16, la=(-14, 0, -12), lf=-16, rl=(-14, 0, 12), rs=20, ll=(4, 0, -12), ls=14)
proud = lambda **k: on_hips(dict(cool, rl=(-4, 0, 13), rs=2, ll=(3, 0, -13), ls=2), **dict(dict(chest=(-10, 0, 0), head=(-6, 0, 0)), **k))
P0 = proud()
glad = lambda i, h=0: dict(P0, chest={'rot': [-10 + (5 if i % 2 else 0), 0, 0]}, head={'rot': [-12 + (4 if i % 2 else 0), 0, h]}, root={'pos': [0, P0['root']['pos'][1] + (0.4 if i % 2 else 0), 0]})
clip('sws_after', 13500, [(0, GIVE, LIN), (T(942), mix(root_, chest=(20, 0, 0), head=(6, 0, 0), ra=(-40, 0, 16), rf=-30, la=(-40, 0, -16), lf=-30), IO), (T(956), pose(**slack), IO), (T(970), mix(slack, chest=(10, 0, 0)), IO), (T(984), mix(slack, chest=(17, 0, 0)), IO),
    (T(998), mix(peer, chest=(14, -8, 12), head=(-8, 4, 10)), IO), (T(1020), mix(peer, chest=(15, -8, 14), head=(-9, 2, 13)), IO), (T(1034), mix(cool, chest=(-2, 0, 0), head=(-4, 0, 0)), OE), (T(1050), P0, IO), (T(1060), dict(P0, head={'rot': [-8, 0, 0]}), IO)] + [
    (T(1064 + 2 * i), glad(i), LIN) for i in range(12)] + [(T(1094), dict(P0, head={'rot': [-4, 0, 17]}), OE), (T(1120), dict(P0, head={'rot': [-4, 0, 18]}, chest={'rot': [-12, 0, 0]}), IO), (T(1140), dict(P0, head={'rot': [-9, 0, 0]}, chest={'rot': [-13, 0, 0]}), IO)] + [
    (T(1150 + 2 * i), glad(i), LIN) for i in range(8)] + [(T(1172), P0, IO), (T(1200), dict(P0, chest={'rot': [-12, 0, 0]}), IO)], hold=True, blendIn=0)


# ------------------------------------------------------------------ Yuta, and his sword (grip, where it points, which way its edge looks: right, up, forward)
def sword(base, grip, blade, edge, two=True, left=None, prior=None, **k):
    p = mix(base, **k)
    b, d = np.array(blade, float), np.array(edge, float)
    b /= np.linalg.norm(b)
    d -= b * (d @ b)
    d /= np.linalg.norm(d)
    free = {'leftArm': {'rot': list(left[0])}, 'leftForearm': {'rot': [left[1], 0, 0]}, 'leftHand': {'rot': [0, 0, 0]}} if left else None
    out, errs, _ = solve_sword(p, grip, b, d, two, prior, free)
    for n, v in out.items():
        p[n] = {'rot': [round(float(a), 1) for a in v['rot']]}
    if errs[0][0] > 1.5 or errs[0][1] > 8 or two and errs[1][0] > 2.5:
        print('  the sword is off:', grip, blade, [tuple(round(float(e), 1) for e in x) for x in errs])
    return p


calm = dict(head=(4, 0, 0), chest=(6, -8, 0), hips=(0, -6, 0), rl=(-8, 0, 5), rs=8, ll=(8, 0, -5), ls=6)
ready = dict(head=(0, 8, 0), chest=(8, -14, 0), hips=(4, -10, 0), rl=(-26, 0, 9), rs=30, ll=(20, 0, -10), ls=20)
LEFT = ((-6, 0, -9), -16)
down_ = sword(calm, (8, 12.5, 4), (0.15, -0.55, 0.85), (0, -1, -0.5), False, LEFT)
down2 = sword(calm, (8, 12.7, 4), (0.12, -0.5, 0.88), (0, -1, -0.5), False, LEFT, chest=(8, -8, 0), head=(2, 0, 0))
guard = sword(ready, (1.0, 15.5, 9.5), (-0.05, 0.62, 0.8), (0, -0.8, 0.62))
guard2 = sword(ready, (1.0, 15.2, 9.6), (-0.05, 0.58, 0.82), (0, -0.8, 0.62), chest=(10, -14, 0), rs=34, ls=24)
T = at(0)
clip('yto_wait', 11700, [(0, down_, LIN), (T(40), down2, IO), (T(80), down_, IO), (T(120), down2, IO), (T(140), dict(down2, head={'rot': [-2, -34, 0]}), IO), (T(162), dict(down2, head={'rot': [-2, -34, 0]}), LIN), (T(182), guard, IO), (T(210), guard2, IO), (T(224), sword(ready, (1, 14.5, 9), (-0.05, 0.7, 0.7), (0, -0.7, 0.7), chest=(14, -14, 0), rs=44, ls=36), OE), (T(234), guard2, LIN)], hold=True, blendIn=0)
# The light on every side of her; an arm up against it.
T = at(234)
hide = sword(dict(head=(22, 0, 6), chest=(24, 14, 0), hips=(8, 0, 0), rl=(-40, 0, 9), rs=62, ll=(4, 0, -11), ls=48), (8.5, 10, -1), (0.3, -0.5, -0.8), (0, -1, 0.5), False, ((-104, 36, -6), -88))
up_at = sword(ready, (6.5, 13, 5.5), (0.25, 0.1, 0.95), (0, -1, 0.1), False, LEFT, head=(-30, -14, 0), chest=(2, -8, 0))
side_ = sword(ready, (4.5, 12.5, 2.0), (0.4, -0.25, -0.9), (0.1, -1, 0.2), True, chest=(18, -34, 0), hips=(8, -20, 0), head=(-14, 40, 0), rl=(10, 0, 9), rs=36, ll=(-34, 0, -10), ls=52)
clip('yto_brace', 8500, [(0, guard2, LIN), (T(242), hide, OE)] + [(T(246 + 4 * i), dict(hide, chest={'rot': [24 + 2 * (-1) ** i, 14, 0]}), LIN) for i in range(17)] + [(T(326), hide, IO), (T(344), up_at, IO), (T(368), dict(up_at, head={'rot': [-26, -14, 0]}), IO), (T(384), guard, IO), (T(398), side_, IO), (T(404), side_, LIN)], hold=True, blendIn=40)


def run(name, ms, reach_=1.25, lean=26):
    keys = []
    for i in range(13):
        k = i / 12
        (rt, rs), (lt, ls) = stride(k, reach_), stride((k + 0.5) % 1, reach_)
        turn, bob = math.cos(2 * math.pi * k), math.cos(4 * math.pi * k)
        keys.append((round(ms * k), sword(dict(head=(-20, -4, 0), chest=(lean + bob, -10 - 5 * turn, 0), hips=(8, 5 * turn, 0), rl=(rt - 10, 0, 4), rs=rs + 14, ll=(lt - 10, 0, -4), ls=ls + 14, up=0.8 + 0.8 * bob),
                                          (8, 12, -2.5), (0.3, -0.12, -0.95), (0.1, -1, 0.1), False, ((30 * turn - 10, 0, -14), -50)), LIN))
    loop(name, ms, keys, blendIn=80)


run('yto_run', 420)
# Over the top, onto two crossed arms, and all his weight after it; off them; low and across; and out of her way.
T = at(438)
lunge = dict(head=(2, 0, 0), chest=(16, 0, 0), hips=(8, 0, 0), rl=(-44, 0, 7), rs=48, ll=(28, 0, -8), ls=16)
over_ = sword(lunge, (0.5, 33, 2.5), (0, 0.55, -0.83), (0, 0.8, 0.55), chest=(-10, 0, 0), up=3, rl=(-60, 0, 7), rs=70, ll=(10, 0, -8), ls=50)
met = sword(lunge, (0.4, 24.0, 10.0), (0, 0.42, 0.91), (0, -0.9, 0.42))
bear = lambda i: sword(lunge, (0.4, 23.6 + 0.3 * (-1) ** i, 10.4), (0.03 * (-1) ** i, 0.36, 0.93), (0, -0.9, 0.4), chest=(20 + (-1) ** i, 0, 0), z=0.4)
bears = [bear(0), bear(1)]
off = sword(dict(head=(10, 0, 0), chest=(-20, 0, 0), hips=(-4, 0, 0), rl=(-26, 0, 9), rs=20, ll=(14, 0, -10), ls=30), (3, 29, 4), (0.3, 0.9, -0.3), (0, 0.3, 0.95))
cock = sword(ready, (-3.5, 15.5, 5.0), (-0.75, 0.1, -0.65), (-0.6, -0.1, 0.75), chest=(16, 34, 0), hips=(6, 20, 0), head=(-6, -44, 0), rl=(-40, 0, 9), rs=56, ll=(10, 0, -10), ls=40)
across = sword(lunge, (2.0, 20.0, 11.5), (0.15, 0.06, 1), (1, 0, -0.15), chest=(14, 0, 0))
through = sword(lunge, (7.5, 20.0, 6.0), (0.95, 0.1, 0.25), (0.25, 0, -0.95), chest=(14, -36, 0), hips=(6, -16, 0), head=(-4, 30, 0))
hop = sword(ready, (3.5, 14, 6.5), (0.1, 0.35, 0.93), (0, -0.9, 0.35), chest=(20, -14, 0), rl=(-50, 0, 10), rs=70, ll=(-10, 0, -12), ls=62)
clip('yto_cuts', 6100, [(0, over_, LIN), (T(442), over_, LIN), (T(446), met, IE)] + [(T(450 + 2 * i), bears[i % 2], LIN) for i in range(11)] + [(T(474), off, OE), (T(484), hop, IO), (T(497), cock, IO), (T(502), cock, LIN), (T(505), across, IE), (T(508), through, OE), (T(514), through, LIN), (T(522), hop, IO), (T(538), guard2, IO), (T(560), guard, IO)], hold=True, blendIn=60)
loop('yto_ready', 1800, [(0, guard, LIN), (900, guard2, IO), (1800, guard, IO)], blendIn=200)
# The flat of the light on the edge of it: the blade straight up, both hands, and everything he weighs.
T = at(786)
stem = dict(head=(8, 0, 0), chest=(20, 0, 0), hips=(8, 0, 0), rl=(-40, 0, 9), rs=56, ll=(34, 0, -10), ls=22)
stand_ = lambda c=20.0, y=17.0, z=9.5, x=0.0: sword(stem, (0.3 + x, y, z), (0.0, 0.985, 0.17), (0, -0.17, 0.985), chest=(c, 0, 0))
S_ = [stand_(20, 17, 9.5), stand_(23, 16.6, 9.1, 0.3), stand_(18, 17.2, 9.4, -0.3)]
# (Up; and then out in front of him, at what is coming, with everything the two of them have going down the length of it.)
out_ = lambda lean, z, y=18.5: sword(dict(head=(-lean, 0, 0), chest=(lean, 0, 0), hips=(8, 0, 0), rl=(-46, 0, 9), rs=54, ll=(30, 0, -11), ls=20), (0.6, y, z), (0, 0.06, 1), (0, -1, 0.06))
O_ = [out_(16, 11.0), out_(18, 10.7, 18.2), out_(14, 10.8, 18.8)]
clip('yto_raise', 7300, [(0, guard, LIN), (T(799), S_[2], IO), (T(804), S_[2], LIN), (T(808), O_[0], OE)] + [(T(810 + 2 * i), O_[(i * 2 + i // 3) % 3], LIN) for i in range(59)] + [(7300, O_[0], LIN)], hold=True, blendIn=80)
T = at(930)
tired_ = sword(dict(calm, head=(24, 0, 0), chest=(26, 0, 0), hips=(8, 0, 0), rl=(-34, 0, 9), rs=52, ll=(8, 0, -10), ls=44), (3.0, 12.5, 8.5), (0.05, 0.5, 0.86), (0, -0.86, 0.5))
clip('yto_after', 13500, [(0, O_[0], LIN), (T(950), stand_(24, 16.5, 9.2), IO), (T(966), tired_, IO), (T(984), dict(tired_, chest={'rot': [21, 0, 0]}), IO), (T(1002), tired_, IO), (T(1020), dict(tired_, head={'rot': [-6, 0, 0]}), IO), (T(1040), guard, IO), (T(1070), guard2, IO), (T(1100), guard, IO), (T(1130), guard2, IO), (T(1160), guard, IO), (T(1200), guard2, IO)], hold=True, blendIn=0)

# ------------------------------------------------------------------ her (blocks from where she is, what is in front of her at +z)
BIG = 1.7 * 0.85 / 16


def she(bend, head, jaw, near_, far_, name='', sway=0.0, curl=0.0, side=0.0, down=0.0):
    here = lambda v: np.array([-v[0] / BIG, v[1] / BIG, -v[2] / BIG])
    p = both_hands(her_pose(bend, head, jaw, down, sway, side), here(near_), here(far_), name) if not ONLY or 'rika' in ONLY or 'sws_rika'.startswith(ONLY) else her_pose()
    for s in ('right', 'left'):
        for f in (1, 2, 3, 4):
            p[f'{s}_finger_{f}'] = {'rot': (curl, 0, 0)}
    return p


loom = lambda s=0.0, j=6: she(24 + s, (2, 0, 2 * s), j, (1.7, 1.3 + 0.04 * s, 1.0), (-1.7, 1.2 - 0.04 * s, 1.0), 'loom', s * 0.6, 16)
L0, L1, L2 = loom(), loom(2, 14), loom(-2, 4)
rika('sws_rika_loom', 3600, [(0, L0, LIN), (900, L1, IO), (1800, L0, IO), (2700, L2, IO), (3600, L0, IO)], loop=True, loopStart=0, loopEnd=3600, blendIn=300)
curlup = lambda s=0.0: she(46, (26 + s, 0, 0), 0, (-0.5, 2.0, 1.9 + 0.05 * s), (0.5, 1.4, 1.9 - 0.05 * s), 'shield', s, 22)
C0, C1, C2 = curlup(), curlup(2), curlup(-2)
rika('sws_rika_shield', 720, [(0, C0, LIN), (180, C1, LIN), (360, C0, LIN), (540, C2, LIN), (720, C0, LIN)], loop=True, loopStart=0, loopEnd=720, blendIn=90)
roar = lambda s=0.0: she(-8, (-20 + s, 0, 0), 50 + s, (2.9, 3.4, 0.3), (-2.9, 3.4, 0.3), 'roar', s, -16)
R0, R1 = roar(), roar(3)
rika('sws_rika_roar', 3400, [(0, C0, LIN), (500, she(30, (10, 0, 0), 10, (1.6, 1.6, 1.4), (-1.6, 1.6, 1.4), 'unfold', 0, 10), IO), (900, R0, OE)] + [(1000 + 100 * i, (R1, R0)[i % 2], LIN) for i in range(14)] + [(3000, L1, IO), (3400, L1, LIN)], hold=True, blendIn=120)
rush = lambda s=0.0: she(52, (-26, 0, 0), 24, (1.5, 1.7 + 0.05 * s, -1.5), (-1.5, 1.7 - 0.05 * s, -1.5), 'rush', s, 10)
F0, F1 = rush(), rush(3)
rika('sws_rika_rush', 600, [(0, F0, LIN), (300, F1, IO), (600, F0, IO)], loop=True, loopStart=0, loopEnd=600, blendIn=160)
# An arm, from out at the side, right across; then both, from as high as they go.
W0, W1, W2, W3 = (she(20, (4, 0, 0), 20, (2.6, 2.6, -1.2), (-1.4, 2.2, 1.2), 'back', 0, 8, 24), she(40, (-6, 0, 0), 34, (2.4, 1.6, 1.6), (-1.6, 1.8, -0.4), 'swing', 0, 8, 0), she(44, (-8, 0, 0), 34, (0.2, 1.5, 2.6), (-1.8, 1.8, -0.8), 'swung', 0, 8, -14), she(36, (-4, 0, 0), 20, (-1.6, 1.9, 1.9), (-1.8, 1.8, -0.8), 'past', 0, 8, -30))
rika('sws_rika_sweep', 1500, [(0, F0, LIN), (700, W0, IO), (900, W0, LIN), (980, W1, IE), (1050, W2, LIN), (1140, W3, OE), (1500, W3, LIN)], hold=True, blendIn=100)
H0, H1 = she(-10, (10, 0, 0), 40, (0.9, 5.4, 0.2), (-0.9, 5.4, 0.2), 'high', 0, 30), she(58, (-14, 0, 0), 30, (0.6, 0.35, 2.5), (-0.6, 0.35, 2.5), 'slam', 0, 34)
rika('sws_rika_slam', 2000, [(0, W3, LIN), (900, H0, IO), (1100, H0, LIN), (1260, H1, IE), (1700, H1, LIN), (2000, F0, IO)], hold=True, blendIn=60)
# Over his shoulder, a hand planted in the road on either side of him and her jaw as wide as it goes: it is she who fires.
fire = lambda s=0.0: she(46, (-34 + s, 0, 0), 54 + 2 * s, (1.8, 0.75, 1.5), (-1.8, 0.75, 1.5), 'fire', s, -6)
B0, B1, B2 = fire(), fire(2), fire(-2)
G0 = she(20, (-14, 0, 0), 26, (2.0, 1.5, 0.6), (-2.0, 1.5, 0.6), 'breath', 0, 6)
rika('sws_rika_brace', 7000, [(0, L0, LIN), (500, G0, IO), (700, G0, LIN), (850, B0, OE)] + [(850 + 100 * i, (B0, B1, B0, B2)[i % 4], LIN) for i in range(1, 61)] + [(7000, B0, LIN)], hold=True, blendIn=160)
for w, q in (('fires', B0),):
    m = rika_at(q, 'head', (0, 45, -13))[0] * BIG
    print('her mouth, when she', w, [round(float(v), 2) for v in (-m[0], m[1], -m[2])])
D0 = she(50, (22, 0, 4), 4, (1.5, 0.9, 1.5), (-1.3, 0.9, 1.5), 'spent', 0, 20)
rika('sws_rika_after', 6000, [(0, B0, LIN), (900, D0, IO), (2600, D0, IO), (3400, she(20, (-8, 0, 0), 26, (1.9, 1.5, 0.9), (-1.9, 1.4, 0.9), 'again', 0, 4), OE), (4400, L1, IO), (6000, L0, IO)], hold=True, blendIn=120)
