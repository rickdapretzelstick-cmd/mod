#!/usr/bin/env python3
"""The body clips of the first awakening that goes wrong (backfire/Backfires.java, docs/AWAKENING_BACKFIRES.md): bf_*.
Run: python3 tools/gen_backfire_anims.py [only names with this in them]

Poses as in gen_sanctum_anims.py (its helpers are used, its own clips are not made again). Miwa's is a sword clip, solved by
gen_miwa_anims.py. A clip without the legs in it leaves them to walk."""
import ast
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
with open(os.path.join(HERE, 'gen_sanctum_anims.py')) as f:
    TOOLS = {'pose', 'clip', 'loop', 'mix', 'reach'}
    tree = ast.parse(f.read())
    tree.body = [n for n in tree.body if isinstance(n, (ast.Import, ast.ImportFrom)) or isinstance(n, ast.FunctionDef) and n.name in TOOLS
                 or isinstance(n, ast.Assign) and any(isinstance(x, ast.Name) and x.id in {'IO', 'WHO'} for t in n.targets for x in ast.walk(t))]
    exec(compile(tree, 'gen_sanctum_anims.py', 'exec'), globals())
WHO = 'tools/gen_backfire_anims.py'
OUT = os.path.join(HERE, '..', 'src', 'main', 'resources', 'assets', 'jjk', 'animations', 'backfire')
ONLY = sys.argv[1] if len(sys.argv) > 1 else ''
_clip = clip


def clip(name, ms, keys, **more):  # noqa: F811
    if ONLY in name:
        _clip(name, ms, sorted(keys, key=lambda k: k[0]), **dict(dict(priority='AWAKENING'), **more))


def upper(p):
    """Only from the hips up: the legs go on walking."""
    return {k: v for k, v in p.items() if 'Thigh' not in k and 'Shin' not in k and 'Foot' not in k and k not in ('root', 'hips')}


def shiver(p, a, b, by, step=60, **between):
    """p from a to b (ms), shaking by ``by`` degrees."""
    out = []
    for i, t in enumerate(range(a, b + 1, step)):
        s = (-1) ** i
        out.append((t, mix(p, chest=(p['chest'][0] + by * s, p['chest'][1] + by * 0.6 * s, p['chest'][2]), head=(p['head'][0] - by * s, p['head'][1] + by * s * 0.8, p['head'][2])), LIN))
    return out


stand = dict(head=(0, 0, 0), chest=(2, 0, 0), hips=(0, 0, 0), ra=(4, 0, 9), rf=-12, la=(4, 0, -9), lf=-12, rl=(-6, 0, 6), rs=8, ll=(6, 0, -6), ls=5)
knees = dict(chest=(24, 0, 0), hips=(6, 0, 0), head=(20, 0, 0), ra=(-20, -6, 10), rf=-18, la=(-16, 6, -12), lf=-18, rl=(-34, 0, 9), rs=116, ll=(-34, 0, -9), ls=116)
# On hands and knees, the arms straight down under the shoulders.
fours = dict(knees, chest=(62, 0, 0), hips=(16, 0, 0), head=(16, 0, 0), ra=(-92, 0, 14), rf=-6, rh=(50, 0, 0), la=(-92, 0, -14), lf=-6, lh=(50, 0, 0), rl=(-46, 0, 10), rs=126, ll=(-46, 0, -10), ls=126)

# ------------------------------------------------------------------ Sukuna, out
# He tries the body on: a roll of the neck, the hands; and then it is too good, and he throws it all open and laughs.
own = dict(stand, chest=(-6, 0, 0), head=(-8, 0, 0), ra=(6, 0, 16), rf=-16, la=(6, 0, -16), lf=-16, rl=(-10, 0, 10), ll=(10, 0, -10))
open_ = dict(own, chest=(-24, 0, 0), hips=(-8, 0, 0), head=(-36, 0, 0), ra=(-34, 0, 78), rf=-26, rh=(-30, 0, 0), la=(-34, 0, -78), lf=-26, lh=(-30, 0, 0))
heave = [(t, mix(open_, chest=(-24 + (6 if i % 2 else 0), 0, 0), head=(-36 + (5 if i % 2 else 0), 0, 0), up=0.4 if i % 2 else 0), LIN) for i, t in enumerate(range(1050, 2551, 110))]
clip('bf_sukuna_laugh', 3000, [(0, pose(**stand), LIN), (260, mix(own, head=(4, 0, 26)), IO), (520, mix(own, head=(4, 0, -26)), IO), (760, mix(own, chest=(16, 0, 0), head=(20, 0, 0), ra=(-30, 0, 20), rf=-60, la=(-30, 0, -20), lf=-60), IO),
                               (980, pose(**open_), OE)] + heave + [(2800, pose(**own), IO), (3000, pose(**own), LIN)], hold=True)
# The hand up over the whole of it, palm to the sky, and he only looks on: the shrine does the rest.
lord = dict(own, chest=(-8, -8, 0), head=(-4, 8, 6), ra=(-150, 0, 26), rf=-24, rh=(-50, 0, 0), la=(12, 0, -14), lf=-30)
clip('bf_sukuna_lord', 4000, [(0, pose(**own), LIN), (340, mix(lord, ra=(-164, 0, 22)), OE), (620, pose(**lord), IO), (1700, mix(lord, head=(-4, -10, 4), chest=(-6, -5, 0)), IO), (2900, mix(lord, head=(2, 14, 8)), IO), (4000, pose(**lord), IO)],
     loop=True, loopStart=620, loopEnd=4000)
# Something has hold of him from inside: his own hand comes up and shuts over his face. He laughs at it; it doesn't let go. Then the
# legs go; and it is the boy who is on all fours there, and looks up at what is left.
face = reach(mix(own, chest=(4, -10, 0), head=(-8, -6, 0)), 'right', (0.6, 27.6, 7.2))
grab = dict(own, chest=(4, -10, 0), head=(-8, -6, 0), ra=tuple(face['rightArm']['rot']), rf=face['rightForearm']['rot'][0], la=(-10, 0, -40), lf=-30)
back = dict(grab, chest=(-22, -14, -6), hips=(-8, 0, 0), head=(-30, -10, -6), la=(-30, 0, -70), rl=(10, 0, 10), rs=22, ll=(-22, 0, -10), ls=16)
bent = dict(grab, chest=(40, -8, 6), hips=(10, 0, 0), head=(18, 0, 6), la=(-50, 0, -20), lf=-60, rl=(-30, 0, 11), rs=46, ll=(-22, 0, -11), ls=46)
drop = dict(bent, rl=(-40, 0, 10), rs=112, ll=(-36, 0, -10), ls=114, chest=(30, 0, 0))
clip('bf_yuji_back', 7600, [(0, pose(**own), LIN), (260, mix(grab, chest=(-4, -14, 0)), OE), (430, pose(**grab), LIN)] + shiver(grab, 480, 900, 1.6) + [(1080, pose(**back), OE)] + shiver(back, 1140, 1500, 2.2) + [
    (1720, pose(**bent), IO)] + shiver(bent, 1780, 2200, 2.4) + [(2420, pose(**drop), IE), (2620, mix(fours, chest=(70, 0, 0), head=(34, 0, 0)), OE), (2900, mix(fours, head=(30, 0, 0)), IO)] + [
    (3200 + 420 * i, mix(fours, chest=(62 + (4 if i % 2 else 0), 0, 0), head=(30, 0, 0)), IO) for i in range(5)] + [
    (5500, mix(fours, head=(-18, 0, 0), chest=(56, 0, 0)), IO), (6200, mix(fours, head=(-20, 24, 0), chest=(55, 4, 0)), IO), (7000, mix(fours, head=(-18, -22, 0), chest=(56, -3, 0)), IO), (7600, mix(fours, head=(26, 0, 0)), IO)], hold=True, blendIn=80)

# ------------------------------------------------------------------ Ryu's hair
# It catches in his throat of a cannon: the head jerks; a cough; and he waves it away from in front of him. Where does it come
# from? The eyes go up. And up.
brace = dict(stand, chest=(-4, 0, 0), head=(-6, 0, 0), ra=(36, 0, 26), rf=-70, la=(36, 0, -28), lf=-70, rl=(16, 0, 12), rs=14, ll=(-24, 0, -11), ls=24)
cough = dict(stand, chest=(30, 0, 0), hips=(6, 0, 0), head=(16, 0, 0), ra=(-70, -34, 6), rf=-112, la=(6, 0, -18), lf=-40, rl=(-16, 0, 8), rs=26, ll=(-8, 0, -8), ls=18)
wave = lambda s: dict(stand, chest=(-4, 10 * s, 0), head=(-6, -8 * s, 6), ra=(-96, -30 + 34 * s, 10), rf=-70, rh=(0, 0, 0))
up = dict(stand, chest=(-4, 0, 0), head=(-14, 0, 8), ra=(-10, 0, 14), rf=-46, la=(-10, 0, -14), lf=-46)
clip('bf_ryu_choke', 2900, [(0, pose(**brace), LIN), (90, mix(brace, chest=(8, 0, 0), head=(14, 0, 0)), OE), (190, mix(brace, chest=(-12, 0, 0), head=(-18, 0, 0)), LIN), (280, mix(brace, chest=(10, 0, 0), head=(12, 0, 0)), LIN),
    (460, pose(**cough), OE), (560, mix(cough, chest=(22, 0, 0)), LIN), (660, mix(cough, chest=(34, 0, 0), head=(20, 0, 0)), LIN), (760, mix(cough, chest=(24, 0, 0)), LIN), (880, mix(cough, chest=(34, 0, 0)), LIN),
    (1120, pose(**wave(1)), IO), (1270, pose(**wave(-1)), IO), (1420, pose(**wave(1)), IO), (1570, pose(**wave(-1)), IO), (1900, mix(up, head=(0, 0, 4)), IO), (2300, mix(up, head=(-10, 0, 9)), IO), (2700, pose(**up), IO), (2900, mix(up, head=(-18, 0, 10), chest=(-6, 0, 0)), LIN)], hold=True, blendIn=30)
# FIRE. Both hands at it, one after the other, as fast as they go, the head ducking from its own hair.
base = dict(stand, chest=(14, 0, 0), head=(12, 0, 0))
hit = lambda p, side, at: reach(p, side, at)
ra_, la_ = hit(mix(base), 'right', (1.6, 34.5, 6.0)), hit(mix(base), 'left', (-1.6, 34.5, 6.0))
R, L = dict(ra=tuple(ra_['rightArm']['rot']), rf=ra_['rightForearm']['rot'][0]), dict(la=tuple(la_['leftArm']['rot']), lf=la_['leftForearm']['rot'][0])
off = lambda t: (t[0] - 24, t[1], t[2] * 1.0)
one = mix(base, chest=(16, 12, 5), head=(18, -8, 8), **R, la=(L['la'][0] - 26, L['la'][1], L['la'][2] - 24), lf=-50)
two = mix(base, chest=(16, -12, -5), head=(18, 8, -8), **L, ra=(R['ra'][0] - 26, R['ra'][1], R['ra'][2] + 24), rf=-50)
clip('bf_ryu_fire', 280, [(0, upper(one), LIN), (140, upper(two), IO), (280, upper(one), IO)], loop=True, loopStart=0, loopEnd=280, blendIn=90)
# Out. The hands stay up there a moment. One finger, to see. Still hot. He puts it back in its place as if nothing had been.
limp = dict(stand, chest=(12, 0, 0), head=(14, 0, 0), ra=(-4, 0, 7), rf=-6, la=(-4, 0, -7), lf=-6)
poke = reach(mix(stand, chest=(2, 0, 0), head=(-6, 0, 4)), 'right', (2.0, 33.6, 8.6))
clip('bf_ryu_out', 3600, [(0, mix(base, **R, **L), LIN), (500, mix(base, chest=(6, 0, 0), head=(6, 0, 0), **R, **L), IO), (900, pose(**limp), IO), (1500, mix(limp, chest=(16, 0, 0), head=(18, 0, 0)), IO), (1950, poke, IO), (2050, poke, LIN),
    (2140, mix(stand, chest=(-4, 10, 0), head=(-8, -6, 0), ra=(-40, 0, 40), rf=-90, rh=(-40, 0, 0)), OE)] + [(2240 + 80 * i, mix(stand, chest=(0, 6, 0), head=(4, -6, 0), ra=(-40, 0, 36), rf=-90, rh=(-40 if i % 2 else 30, 0, 0)), LIN) for i in range(6)] + [
    (3000, mix(stand, chest=(-4, 0, 0), head=(-6, 0, 0)), IO), (3600, pose(**stand), IO)], blendIn=60)

# ------------------------------------------------------------------ everything at once
# He has it: the chin comes up, the hands open. Then it goes on coming.
have = dict(stand, chest=(-10, 0, 0), head=(-16, 0, 0), ra=(-14, 0, 30), rf=-24, rh=(-20, 0, 0), la=(-14, 0, -30), lf=-24, lh=(-20, 0, 0))
c = mix(stand, chest=(14, 0, 0), head=(16, 0, 0))
cr, cl = reach(dict(c), 'right', (4.6, 28.6, 3.4)), reach(dict(c), 'left', (-4.6, 28.6, 3.4))
H = dict(ra=tuple(cr['rightArm']['rot']), rf=cr['rightForearm']['rot'][0], la=tuple(cl['leftArm']['rot']), lf=cl['leftForearm']['rot'][0])
hold = dict(stand, chest=(14, 0, 0), head=(16, 0, 0), **H)
deep = dict(hold, chest=(44, 6, 4), hips=(10, 0, 0), head=(24, 0, 4), rl=(-30, 0, 11), rs=50, ll=(-20, 0, -11), ls=48)
down = dict(knees, chest=(46, 0, 0), hips=(12, 0, 0), head=(30, 0, 0), **H)
clip('bf_gojo_over', 7400, [(0, pose(**have), LIN), (500, mix(have, chest=(-14, 0, 0), head=(-22, 0, 0)), IO), (800, mix(have, head=(-10, 26, 0)), OE), (930, mix(have, head=(-6, -28, 0)), OE), (1050, mix(have, head=(-14, 18, 10)), OE), (1300, pose(**hold), OE)] + shiver(hold, 1360, 1900, 2.2) + [
    (2100, mix(hold, chest=(-26, 0, 0), hips=(-8, 0, 0), head=(-34, 0, 0)), OE)] + shiver(dict(hold, chest=(-26, 0, 0), hips=(-8, 0, 0), head=(-34, 0, 0)), 2160, 2500, 2.6) + [(2700, pose(**deep), IO)] + shiver(deep, 2760, 3200, 2.6) + [
    (3400, mix(down, chest=(30, 0, 0)), IE), (3600, pose(**down), OE)] + shiver(down, 3700, 4900, 1.2, 100) + [
    (5400, mix(fours, head=(32, 0, 0)), IO), (5900, mix(fours, head=(28, 0, 0), chest=(66, 0, 0)), IO), (6400, mix(fours, head=(32, 0, 0)), IO), (6900, mix(fours, head=(28, 0, 0), chest=(66, 0, 0)), IO), (7400, mix(fours, head=(30, 0, 0)), IO)], hold=True, blendIn=120)

# ------------------------------------------------------------------ she doesn't know him
# The hand out to her, as ever. She doesn't take it. It stays there; he goes back a step without knowing.
give = dict(stand, chest=(4, -8, 0), head=(-14, 0, 0), ra=(-74, -6, 4), rf=-16, rh=(-20, 0, 0), la=(0, 0, -8), lf=-10)
clip('bf_yuta_reach', 3200, [(0, pose(**stand), LIN), (420, pose(**give), IO), (1300, mix(give, head=(-18, 0, 7)), IO), (1900, mix(give, ra=(-60, -6, 6), rf=-34, head=(-20, 0, -4)), IO),
    (2300, mix(give, chest=(-8, -6, 0), ra=(-40, -6, 10), rf=-66, rl=(16, 0, 7), rs=12, ll=(-20, 0, -7), ls=16, head=(-18, 0, 0)), IO), (3200, mix(give, chest=(-12, -6, 0), ra=(-44, -20, 10), rf=-84, la=(-40, 10, -14), lf=-70, rl=(18, 0, 8), rs=20, ll=(-22, 0, -8), ls=26, head=(-20, 0, 0)), IO)], hold=True)
fly = dict(head=(26, 0, 0), chest=(26, 10, 8), hips=(-10, 0, 0), ra=(-76, 0, 40), rf=-14, la=(-70, 0, -46), lf=-20, rl=(-56, 0, 12), rs=30, ll=(-40, 0, -14), ls=44, up=2)
prop = dict(knees, chest=(34, 14, 6), head=(-6, -8, 0), ra=(-84, 0, 10), rf=-8, rh=(50, 0, 0), la=(-16, 10, -10), lf=-90)
clip('bf_yuta_fell', 4200, [(0, pose(**give), LIN), (90, pose(**fly), OE), (420, mix(fly, up=1), LIN), (560, mix(knees, chest=(58, 0, 0), head=(30, 0, 0), ra=(-80, 0, 30), la=(-80, 0, -30), rl=(-50, 0, 10), rs=124, ll=(-50, 0, -10), ls=124), OE), (1000, pose(**prop), IO),
    (1700, mix(prop, head=(-24, -4, 0), chest=(26, 8, 2)), IO), (2300, mix(knees, chest=(10, -10, 0), head=(-14, 6, 0), ra=(-82, -4, 4), rf=-10, rh=(-14, 0, 0)), IO), (3100, mix(knees, chest=(12, -10, 0), head=(-12, 6, 0), ra=(-78, -4, 4), rf=-14, rh=(0, 0, 0)), IO), (3800, mix(knees, ra=(-30, 0, 8), rf=-20), IO), (4200, pose(**knees), IO)], hold=True, blendIn=20)

# ------------------------------------------------------------------ one short
# Up at the reels. Seven. Seven! The fists come up, he is already going... It clicks once more. They stay up there a while with
# nothing to hold on to; and everything he has goes out of him.
see = dict(stand, chest=(-6, 0, 0), head=(-18, 0, 0), ra=(-6, 0, 12), rf=-30, la=(-6, 0, -12), lf=-30)
sway = lambda s, d: mix(see, chest=(-4, 0, 3 * s), head=(-18, 0, -4 * s), ra=(-30, 0, 16), rf=-78 - d, la=(-30, 0, -16), lf=-78 - d)
yes = dict(see, chest=(-14, 0, 0), head=(-26, 0, 0), ra=(-128, 0, 34), rf=-70, la=(-128, 0, -34), lf=-70, up=0.6)
hang = dict(stand, chest=(30, 0, 0), hips=(6, 0, 0), head=(34, 0, 0), ra=(-22, 0, 4), rf=-4, la=(-22, 0, -4), lf=-4, rl=(-14, 0, 6), rs=22, ll=(-8, 0, -6), ls=18)
clip('bf_hakari_short', 8200, [(0, pose(**see), LIN), (700, sway(1, 0), IO), (1100, sway(-1, 4), IO), (1500, sway(1, 8), IO), (1900, sway(-1, 14), IO)] + [(2100 + 110 * i, sway((-1) ** i, 20 + i), LIN) for i in range(12)] + [
    (3560, pose(**yes), OE), (3680, mix(yes, up=2.2), OE), (3800, mix(yes, up=0), IE), (4500, mix(yes, chest=(-8, 0, 0), head=(-18, 0, 8)), IO), (5000, mix(yes, chest=(-4, 0, 0), head=(-14, 0, 14), ra=(-116, 0, 30), rf=-90, la=(-116, 0, -30), lf=-90), IO),
    (5700, mix(see, chest=(8, 0, 0), head=(4, 0, 0), ra=(-20, 0, 10), rf=-20, la=(-20, 0, -10), lf=-20), IO), (6100, pose(**hang), IO), (6900, mix(hang, chest=(34, 0, 0), head=(38, 0, 0)), IO), (7500, mix(hang, chest=(30, 0, 0), head=(34, 0, 9)), IO), (8200, mix(hang, chest=(32, 0, 0), head=(36, 0, -9)), IO)], hold=True)

# ------------------------------------------------------------------ halfway
if ONLY in 'bf_miwa_stuck':
    import gen_miwa_anims as m
    m.OUT = OUT
    K, Saya, st = m.K, m.Saya, m.stance_body
    wait, coil, heave_ = st(1.22, twist=32), st(1.38, twist=44), m.cut_body(-2, lean=2, crouch=4.4)
    upright = m.pose(m.body(twist=6, lean=10, crouch=1.4, head_down=30), m.leg('right', -14, 16, 5, 0), m.leg('left', 12, 14, 6, 2))
    keys = [K(0, wait, None, 'saya'), K(260, coil, None, 'saya', 'inout'), K(400, heave_, Saya(1.0), 'saya', 'in')]
    # It stops. She pulls: three times, and all of her behind it.
    t = 460
    for deep_ in (1.0, 1.15, 1.3):
        for i in range(8):
            keys.append(K(t, m.lerp_pose(heave_, coil, 0.12 if i % 2 else 0.0), Saya(1.0 if i % 2 else 0.93), 'saya', 'linear'))
            t += 55
        keys.append(K(t + 160, st(deep_, twist=36), Saya(0.8), 'saya', 'inout'))
        keys.append(K(t + 300, heave_, Saya(1.0), 'saya', 'in'))
        t += 360
    # And it goes home by itself.
    keys += [K(t, coil, Saya(0.9), 'saya', 'inout'), K(t + 90, coil, None, 'saya', 'in'), K(t + 700, coil, None, 'saya', 'linear'), K(t + 1300, upright, None, 'saya', 'inout'), K(t + 2300, upright, None, 'saya', 'linear')]
    m.build('bf_miwa_stuck', int(t + 2300), keys, hold=True, blend_in=0, blend_out=220, step=20, priority='AWAKENING')
    print('stuck home at', t + 90, 'of', t + 2300)
