#!/usr/bin/env python3
"""How the three disasters carry themselves (docs/DISASTERS.md). One set of moves, and each has its own way of standing and its own temper.

    python3 -B tools/disaster_moves.py [jogo hanami dagon]      # writes animations/<name>_voxel/*.json

Poses, feet and blows are tools/finger_bearer_moves.py's. When a move lands is disaster/Act.java's business; the two have to agree (LANDS).

Jogo stands with his hands in his sleeves till there is a reason not to, and points at what he wants burnt. Hanami is slow, upright and sure of it: all
of that weight comes from the hips. Dagon doesn't touch the floor while he can help it, and throws his arms about as one does in water.
"""
import importlib
import sys
import os

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import voxel_finger_bearer as fb  # noqa: E402

LANDS = dict(beam=1800, cast=500, push=700, sweep=650, palm=400, swat=500, stomp=600, raise_=2200, sign=1400)   # ms


def moves(name):
    """{clip: what write_clips wants} for one of them."""
    boss = importlib.import_module('voxel_' + name)
    fb.sculpt = boss.sculpt
    import finger_bearer_moves as F
    F = importlib.reload(F)
    pose, clip, foot, aim, blow, chamber, guard = F.pose, F.clip, F.foot, F.aim, F.blow, F.chamber, F.guard
    jogo, hanami, dagon = (name == n for n in ('jogo', 'hanami', 'dagon'))
    # ---- how each of them stands
    if jogo:        # (His hands before him, one in the other's sleeve.)
        L = dict(arm=(-22, -26, 8), forearm=(-66, 0, 0), hand=(4, 0, 0), curl=30, torso=(-2, 0, 0), head=(-2, 0, 0), foot=(.3, 0, 0, 0, 14))
    elif hanami:    # (Like a tree: its feet apart, its arms hanging, its palms in.)
        L = dict(arm=(2, 0, 11), forearm=(-16, 0, 0), hand=(4, 0, 0), curl=20, torso=(-3, 0, 0), head=(2, 0, 0), foot=(1.6, 0, 0, 0, 16))
    else:
        L = dict(arm=(0, 0, 15), forearm=(-24, 0, 0), hand=(4, 0, 0), curl=26, torso=(-5, 0, 0), head=(4, 0, 0), foot=(1.5, 0, 0, 0, 18))
    P = lambda **k: pose(**L | k)  # noqa: E731
    slow = 1.3 if hanami else 1.0
    T = lambda keys: [(t * slow if t else 0, p) for t, p in keys]  # noqa: E731
    free = {'left': {'arm_left': L['arm'], 'forearm_left': L['forearm'], 'curl_left': L['curl']}}
    out = {}

    a = P(at=(.7, -.15, 0), body=(0, 4, -2), torso=(L['torso'][0], 4, 3), head=(L['head'][0], -7, -7 if jogo else -4), eyes=(5, 0))
    b = P(at=(.3, -.05, 0), body=(0, 1, -1), torso=(L['torso'][0] + 2, 1, 1), head=(L['head'][0] + 3, 3, -3), eyes=(-5, 2))
    c = P(at=(-.7, -.15, 0), body=(0, -4, 2), torso=(L['torso'][0], -4, -3), head=(L['head'][0], 8, 6 if jogo else 3), eyes=(-5, 0))
    d = P(at=(-.3, -.1, 0), body=(0, -2, 1), torso=(L['torso'][0] + 2, -2, -1), head=(L['head'][0] + 4, 2, 2), eyes=(4, -2))
    out['idle'] = clip('idle', 5200, [(0, a), (1300, b), (2600, c), (3900, d)], loop=True, blend=300, drum=8 if jogo else 4, breath=1.3 if hanami else 1)

    # ---- off the floor: his legs hang, one a little before the other, and the whole of him rides
    def hang(k, lean=0.0, **more):
        return P(**dict(at=(0, 1.2 * k, 0), body=(lean, 0, 0), foot_left=(.2, 1.0 + 1.2 * k, 1.4 - lean * .05, 46, 10), foot_right=(.5, 2.6 + 1.2 * k, 3.2 - lean * .05, 58, 12)) | more)
    arms = lambda k: dict(arm=(-4 - 4 * k, 0, 24 + 7 * k), forearm=(-30 + 6 * k, 0, 0), hand=(8 * k, 0, 10 * k), curl=18, spread=8)  # noqa: E731
    out['float'] = clip('float', 3200, [(0, hang(0, **arms(0))), (800, hang(1, **arms(1))), (1600, hang(.2, **arms(.1))), (2400, hang(-.8, **arms(-1)))], loop=True, blend=250, drum=6)
    go = dict(arm=(38, 0, 16), forearm=(-14, 0, 0), curl=30, head=(-16, 0, 0), torso=(4, 0, 0))
    out['glide'] = clip('glide', 1200, [(0, hang(0, 16, **go)), (300, hang(.5, 18, **go)), (600, hang(0, 16, **go)), (900, hang(-.5, 14, **go))], loop=True, blend=120)
    out['walk'] = F.gait(1500 if jogo else 2100 if hanami else 1800, 9 if jogo else 11.5, 2.0, -3, 5 if jogo else 15, .35)

    # ---- manners
    if jogo:        # (A hand out of the sleeve, palm up, and a shake of the head at what stands before him.)
        say = dict(at=(-.4, -.2, 0), torso=(-5, -6, -2), head=(4, 8, 12), arm_right=(-46, -6, -18), forearm_right=(-58, 0, 0), twist_right=-120, curl_right=14, spread_right=8)
        out['taunt'] = clip('taunt', 2600, [(0, P()), (420, P(**say)), (900, P(**say | dict(head=(6, -8, 8), jaw=8, twist_right=-136))), (1300, P(**say | dict(head=(4, 10, 14), jaw=14))), (1750, P(**say | dict(torso=(-8, -4, 0), head=(-6, 4, 6), jaw=22))), (2150, P(**say | dict(jaw=3, curl_right=60))), (2600, P())], blend=160)
    elif hanami:    # (Both hands a little out, palms to you, as one speaks to a child; and its head over to one side.)
        say = dict(torso=(-4, 0, 2), head=(6, 0, -12), arm=(-18, 0, 26), forearm=(-34, 0, 0), twist=-90, curl=10, spread=8)
        out['taunt'] = clip('taunt', 3000, [(0, P()), (700, P(**say)), (1400, P(**say | dict(head=(4, 8, -4), arm=(-22, 0, 30)))), (2200, P(**say | dict(head=(8, -6, 10)))), (3000, P())], blend=240)
    else:           # (He spreads himself, and his chest fills.)
        say = dict(torso=(-14, 0, 0), head=(-8, 0, 0), arm=(4, 0, 74), forearm=(-20, 0, 10), curl=8, spread=16, twist=-70, foot=(2.2, 0, 0, 0, 22))
        out['taunt'] = clip('taunt', 2600, [(0, P()), (500, P(**say | dict(torso=(4, 0, 0), head=(10, 0, 0), arm=(-14, 0, 22), curl=70))), (900, P(**say)), (1500, P(**say | dict(torso=(-18, 3, 0), head=(-16, 6, 4), jaw=20))), (2000, P(**say | dict(torso=(-16, -3, 0), head=(-12, -6, -4), jaw=12))), (2600, P())], shake=[(850, 2000, 1.2)], blend=160)
    k = [(0, P()), (300, P(head=(8, 0, 0), torso=(2, 0, 0)))]
    for i in range(8):
        h, e = i % 2, 1 - i / 12
        k.append((560 + 130 * i, P(torso=(-12 + 6 * h * e, 2, 0), head=(-18 + 9 * h * e, 2, 4), jaw=30 - 14 * h * e, arm=(-10, 0, 34 - 6 * h), forearm=(-50, 0, 0), curl=20 + 14 * h, spread=10)))
    out['laugh'] = clip('laugh', 2100, k + [(2100, P())], breath=.2, blend=100)
    # Angry: fists by his hips, all of him drawn up and shaking; and it goes out of the top of him at 900.
    tight = dict(torso=(3, 0, 0), head=(14, 0, 0), arm=(10, 0, 20), forearm=(-62, 0, 0), curl=86, jaw=4, foot=(1.6, 0, 0, 0, 20))
    wide = dict(torso=(-20, 0, 0), head=(-26, 0, 0), arm=(18, 0, 46), forearm=(-40, 0, 0), curl=70, jaw=44, foot=(1.6, 0, 0, 0, 20))
    out['rage'] = clip('rage', 2200, [(0, P()), (260, P(**tight)), (840, P(**tight)), (960, P(**wide)), (1700, P(**wide | dict(torso=(-17, 2, 2)))), (2200, P())], shake=[(300, 880, 1.6), (940, 1750, 2.0)], blend=80)

    # ---- one hand: it comes up, fingers loose, and the wrist lets go of it. LANDS cast
    F1 = dict(foot_left=foot(.8, -2.2, 24), foot_right=foot(.6, 2.2, 8), **free['left'])
    draw = P(**F1 | dict(at=(-.3, -.4, .5), body=(0, -12, 0), torso=(-4, -20, 0), head=(4, 30, 0), arm_right=(-58, 20, -26), forearm_right=(-96, 0, 0), hand_right=(-20, 0, 0), curl_right=40, twist_right=40))
    hit = P(**F1 | dict(at=(0, -.6, -1.0), body=(1, 10, 0), torso=(-1, 20, 0), head=(4, -28, 0), arm_right=(-88, -26, 0), forearm_right=(-5, 0, 0), hand_right=(-20, 0, 0), curl_right=6, spread_right=14, twist_right=70, jaw=12))
    past = P(**F1 | dict(at=(0, -.6, -.8), body=(1, 8, 0), torso=(-3, 16, 0), head=(4, -22, 4), arm_right=(-82, -20, -4), forearm_right=(-14, 0, 0), hand_right=(8, 0, 0), curl_right=16, spread_right=8, twist_right=60, jaw=4))
    out['cast'] = clip('cast', 1000, [(0, P()), (300, draw), (400, draw), (500, hit), (680, past), (1000, P())], breath=.2, blend=60, late=.4, step=25, planted=True)
    # The same and the same again, for as long as it is asked: from the hip, hand after hand.
    two = [(0, P())]
    for i in range(4):
        s, o, m = ('right', 'left', 1) if i % 2 == 0 else ('left', 'right', -1)
        t = 260 + 260 * i
        fling = P(at=(0, -.7, -.6), body=(1, m * 12, 0), torso=(-2, m * 20, 0), head=(5, -m * 29, 0), foot=(1.2, 0, 0, 0, 16), **{'arm_' + s: (-86, -m * 24, 0), 'forearm_' + s: (-6, 0, 0), 'hand_' + s: (-24, 0, 0), 'curl_' + s: 4, 'spread_' + s: 14, 'twist_' + s: 70, 'arm_' + o: (16, 0, -m * 20), 'forearm_' + o: (-84, 0, 0), 'curl_' + o: 50})
        two.append((t, fling))
    out['volley'] = clip('volley', 1500, two + [(1500, P())], breath=.1, blend=50, late=.3, step=25, planted=True)
    # ---- both palms. LANDS push
    low = dict(foot_left=foot(.6, 5.0, 6), foot_right=foot(1.0, -3.6, 36))
    load = P(foot_left=foot(.5, 1.0, 8), foot_right=foot(1.0, -3.6, 36), at=(0, -.6, 1.2), body=(0, -6, 0), torso=(-8, -8, 0), head=(8, 12, 0), arm=(12, 0, 16), forearm=(-112, 0, 0), hand=(-30, 0, 0), curl=18, spread=10, twist=60)
    both = P(**low | dict(at=(0, -1.5, -2.4), body=(3, 0, 0), torso=(3, 0, 0), head=(2, 0, 0), jaw=26, arm=(-88, 8, 0), forearm=(-6, 0, 0), hand=(-64, 0, 0), curl=-2, spread=16, twist=86))
    hold = dict(both) | dict(at=[0, -1.7, -2.7])
    out['push'] = clip('push', 1900, [(0, P()), (400, load), (600, load), (700, both), (900, hold), (1350, hold), (1900, P())], shake=[(690, 1350, 1.5)], breath=.1, blend=70, late=.3, step=25, planted=True)
    # And the same for as long as it lasts: it gathers, it goes (at LANDS beam), and it takes some holding.
    press = dict(both) | dict(at=[0, -1.2, -1.6], curl_left=[24], curl_right=[24], spread_left=[6], spread_right=[6], jaw=[6])
    out['beam'] = clip('beam', 4600, [(0, P()), (340, load), (700, press), (1700, press), (1800, both), (2000, hold), (2700, dict(hold) | dict(at=[.2, -1.8, -2.3])), (3550, hold), (4100, press), (4600, P())], shake=[(900, 1760, .9), (1800, 3600, 1.9)], breath=.1, blend=90, late=.3, step=50, planted=True)
    # ---- an arm across him, low to high: what comes out of the ground comes in a row. LANDS sweep
    wound = P(at=(.6, -.7, .6), body=(0, 14, 0), torso=(2, 26, 0), head=(4, -36, 0), foot_left=foot(1.0, -2.6, 20), foot_right=foot(.9, 2.0, 10), arm_right=(-34, 44, 0), forearm_right=(-52, 0, 0), curl_right=36, **{k: v for k, v in chamber('left').items()})
    swung = P(at=(-.5, -.8, -1.0), body=(0, -16, 0), torso=(-8, -24, 0), head=(2, 36, 0), foot_left=foot(1.0, -2.6, 8, 16), foot_right=foot(.9, 2.0, 24), jaw=18, arm_right=(-98, -16, -34), forearm_right=(-10, 0, 0), hand_right=(-16, 0, 0), curl_right=2, spread_right=14, twist_right=-40, **chamber('left'))
    out['sweep'] = clip('sweep', 1400, [(0, P()), (360, wound), (540, wound), (660, swung), (900, dict(swung) | dict(arm_right=[-104, -20, -40])), (1400, P())], breath=.1, blend=70, late=.35, step=25, planted=True)
    # ---- by hand, when you are that near. LANDS palm
    near = blow(at=(-.3, -.5, 1.0), body=(0, -14, 0), torso=(-2, -24, 0), head=(6, 0, 0), foot_left=foot(.4, 1.4, 8, up=.4), foot_right=foot(1.0, -4.0, 46), curl_right=10, **chamber('right', 10), arm_left=(-60, 24, 0), forearm_left=(-40, 0, 0), curl_left=10)
    struck = blow(at=(.4, -1.3, -3.4), body=(2, 24, 0), torso=(1, 26, 0), head=(8, 0, 0), jaw=20, foot_left=foot(.3, 6.8, 5), foot_right=foot(1.0, -4.0, 10, 38), curl_right=4, spread_right=12, **chamber('left'))
    struck = aim(struck, 'right', (0, 20, 24), 3) | dict(hand_right=[-66, 0, 0], twist_right=[80])
    out['palm'] = clip('palm', 1150, [(0, P()), (190, near), (290, near), (395, struck), (600, dict(struck) | dict(at=[.4, -1.5, -3.8])), (1150, P())], breath=.1, blend=30, late=.15, step=25, planted=True)
    far = foot(.8, -3.0, 20)
    across = blow(at=(1.0, -.6, .8), body=(0, 14, 0), torso=(-4, 30, 2), head=(6, 0, 6), jaw=4, foot_left=far, foot_right=foot(.3, .6, 4, 18), arm_right=(-58, 52, 0), forearm_right=(-92, 0, 0), curl_right=60, **chamber('left'))
    landed = blow(at=(-.4, -1.1, -2.7), body=(1, -19, 0), torso=(-1, 2, -3), head=(9, 0, 0), jaw=22, foot_left=foot(.8, -3.0, 2, 28), foot_right=foot(.6, 5.8, 24), **chamber('left'))
    landed = aim(landed, 'right', (-1, 24, 22), 8, 24)
    on = blow(at=(-.7, -1.2, -2.9), body=(1, -32, 0), torso=(-4, -32, -5), head=(4, 0, -6), jaw=10, foot_left=foot(.8, -3.0, -8, 36), foot_right=foot(.6, 5.8, 32), arm_right=(-62, -18, -52), forearm_right=(-10, 0, 0), curl_right=50, **guard('left'))
    out['swat'] = clip('swat', 1300, [(0, P()), (220, across), (410, across), (500, landed), (600, on), (820, on), (1300, P())], breath=.1, blend=40, late=.15, step=25, planted=True)
    # ---- a foot up, and down. LANDS stomp
    lift = P(at=(.9, -.1, .2), body=(-5, 0, -3), torso=(-4, 4, 0), head=(14, 0, 0), arm=(0, 0, 30), forearm=(-50, 0, 0), curl=50, foot_right=(.6, 7.5, -3.5, -6, 10), foot_left=(.6, 0, 0, 0, 14))
    down = P(at=(-.3, -1.6, -1.2), body=(4, 0, 2), torso=(5, -4, 0), head=(2, 0, 0), jaw=24, arm=(18, 0, 42), forearm=(-26, 0, 0), curl=16, spread=14, foot_right=(.8, 0, -4.4, 0, 12), foot_left=(.9, 0, 1.0, 10, 20))
    out['stomp'] = clip('stomp', 1400, [(0, P()), (380, lift), (510, lift), (600, down), (900, down), (1400, P())], shake=[(600, 860, 1.8)], breath=.1, blend=60, late=.3, step=25, planted=True)
    # ---- what takes both arms over his head, and a while. It goes at LANDS raise_
    up = P(at=(0, -.2, .3), body=(-3, 0, 0), torso=(-12, 0, 0), head=(-34, 0, 0), jaw=18, arm=(-162, 0, 20), forearm=(-26, 0, 0), hand=(-40, 0, 0), curl=6, spread=18, twist=-60, foot=(1.7, 0, 0, 0, 20))
    throw = P(at=(0, -1.9, -1.8), body=(6, 0, 0), torso=(14, 0, 0), head=(-10, 0, 0), jaw=36, arm=(-66, 0, 12), forearm=(-10, 0, 0), hand=(10, 0, 0), curl=10, spread=16, foot_left=foot(1.4, 3.6, 10), foot_right=foot(1.4, -2.8, 30, 20))
    out['raise'] = clip('raise', 3400, [(0, P()), (600, up), (1300, dict(up) | dict(torso=[-15, 0, 0])), (2100, dict(up) | dict(torso=[-17, 0, 0], head=[-38, 0, 0])), (2210, throw), (2700, throw), (3400, P())], shake=[(600, 2120, 1.2), (2200, 2500, 1.6)], breath=.3, blend=120, late=.5)
    # ---- the sign for what is his own. LANDS sign
    gather = P(torso=(-4, 0, 0), head=(6, 0, 0), arm=(-30, -30, 24), forearm=(-88, 0, 0), curl=30)
    if jogo:        # (Daikokuten's: his hands one over the other before his chest, the fingers locked.)
        made = dict(arm=(-28, -36, 10), forearm=(-88, 0, 0), hand=(-4, 0, 0), curl=58, twist=10)
    elif dagon:     # (His palms together, the fingers up.)
        made = dict(arm=(-30, -38, 14), forearm=(-98, 0, 0), hand=(-14, 0, 0), curl=-4, twist=4)
    else:
        made = dict(arm=(-40, -30, 12), forearm=(-84, 0, 0), hand=(0, 0, 0), curl=22, twist=-60)
    made = P(torso=(-3, 0, 0), head=(6, 0, 0), foot=(1.2, 0, 0, 0, 16), **made)
    out['sign'] = clip('sign', 2400, [(0, P()), (420, gather), (760, made), (1400, dict(made) | dict(head=[2, 0, 0], jaw=[10])), (1800, dict(made) | dict(head=[-2, 0, 0], jaw=[3])), (2400, P())], shake=[(1300, 1800, .8)], breath=.4, blend=120, late=.5)

    # ---- and what is done to them
    knocked = dict(torso=(-30, 14, 10), head=(-20, 10, 12), jaw=32, arm_left=(-40, 0, 40), arm_right=(-26, 0, -50), forearm=(-24, 0, 0), curl=6, spread=14, foot=(1.2, 0, 1.0, 0, 16))
    felt = dict(torso=(2, -8, -5), head=(24, -2, -6), jaw=14, arm_left=(-34, 0, 2), forearm_left=(-96, 0, 0), curl_left=40, arm_right=(-10, 0, -12), forearm_right=(-26, 0, 0), foot=(1.0, 0, 0, 0, 16))
    out['reel'] = clip('reel', 1000, [(0, P(**knocked)), (130, P(**knocked)), (430, P(**felt)), (1000, P())], shake=[(300, 700, 1)], breath=.4, blend=10)
    # Nothing left for the moment: his arms hang, his head is back and he is after his breath.
    empty = lambda q: P(at=(.8 * q, -1.2, .4), body=(-2, 6 * q, -3 * q), torso=(-9 + 3 * q, 4 * q, 4 * q), head=(-14 + 8 * q, 10 * q, 8 * q), jaw=24 - 8 * q, arm=(6, 0, 7), forearm=(-8, 0, 0), curl=18, foot_left=foot(1.8, 1.6, 22), foot_right=foot(1.4, -2.0, 26))  # noqa: E731
    out['spent'] = clip('spent', 2400, [(0, empty(1)), (600, empty(0)), (1200, empty(-1)), (1800, empty(0))], loop=True, blend=160, breath=3.2)
    sag = P(at=(0, -3, .6), torso=(5, 0, 4), head=(18, 0, 8), jaw=10, foot=(1.2, 0, 0, 0, 14))
    knees = dict(at=(0, -9.0, -1.0), foot=(1.0, 0, 7.0, 68, 8))
    fell = P(**knees | dict(torso=(3, 0, 0), head=(18, 0, 6), jaw=10, arm=(-6, 0, 8), forearm=(-20, 0, 0), curl=18))
    if jogo:        # (He looks up at what is coming, and for once has nothing to say to it.)
        last = P(**knees | dict(torso=(-10, 0, 0), head=(-30, 0, 0), jaw=26, arm=(4, 0, 14), forearm=(-16, 0, 0), twist=-80, curl=8))
    elif hanami:    # (Its palms open on its knees.)
        last = P(**knees | dict(torso=(-3, 0, 0), head=(-16, 0, 0), jaw=4, arm=(-24, 0, 10), forearm=(-46, 0, 0), twist=-130, curl=8, spread=8))
    else:           # (One arm up, for somebody.)
        last = P(**knees | dict(torso=(-8, 8, 0), head=(-26, 0, 0), jaw=40, arm_right=(-118, 0, -10), forearm_right=(-20, 0, 0), curl_right=6, spread_right=16, arm_left=(0, 0, 14)))
    out['kneel'] = clip('kneel', 3000, [(0, P()), (260, sag), (560, fell), (1100, fell), (1900, last), (3000, last)], shake=[(2100, 3000, 1.6)], breath=.5, blend=60)
    if hanami:
        # (It is in no hurry, but what lands when is the same for all of them.)
        for n in ('idle', 'walk'):
            out[n]['blendIn'] = 300
    for c in out.values():      # (Only what it has.)
        c['keys'] = [(t, {b: ch for b, ch in k.items() if b in F.BONES or b.startswith('plant')}) for t, k in c['keys']]
    return F, boss.NAME, out


if __name__ == '__main__':
    for n in sys.argv[1:] or ('jogo', 'hanami', 'dagon'):
        F, NAME, clips = moves(n)
        F.write_clips(NAME, clips, 'tools/disaster_moves.py')
        print({k: F.snaps(c)[0] for k, c in clips.items()})
