#!/usr/bin/env python3
"""How the three disasters carry themselves (docs/DISASTERS.md). One set of moves, and each has its own way of standing and its own temper.

    python3 -B tools/disaster_moves.py [jogo hanami dagon]      # writes animations/<name>_voxel/*.json

Poses, feet and blows are tools/finger_bearer_moves.py's. When a move lands is disaster/Act.java's business; the two have to agree (LANDS).

Jogo stands with his neck out and his shoulders rolled (that much is in his bones: voxel_jogo.stoop), looks you up and down with his head over on one side,
keeps his hands in his sleeves till there is a reason not to, and points at what he wants burnt. Hanami is slow, upright and sure of it: all
of that weight comes from the hips. Dagon doesn't touch the floor while he can help it, and throws his arms about as one does in water.
"""
import importlib
import sys
import os

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import voxel_finger_bearer as fb  # noqa: E402

LANDS = dict(cast=500, push=700, sweep=650, palm=400, swat=500, stomp=600, raise_=2200, sign=1400, glide=250,
             swarm=600, touch=(300, 450), snap=600, flame=700, combo=(450, 1000, 1700), ride=800, ward=2900, unveil=1500, cannon=2900, swim=(700, 1600, 2500), serpent=700, pillar=2200, spew=(600, 800, 1000), evolve=2300,
             pyre=2600, erupt=1500, forest=(1100, 2000, 2900, 3800), crush=700, tide=1300, shoal=1200, deep=1100)   # ms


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
    if jogo:        # (Up at you from under his hat, over on one side; then the other; his weight on one hip.)
        a = P(at=(1.0, -.2, 0), body=(0, 7, -3), torso=(-4, 5, 6), head=(5, -10, -13), eyes=(6, 0))
        b = P(at=(.5, -.1, 0), body=(0, 2, -2), torso=(-2, 1, 3), head=(-4, 2, -5), eyes=(-5, 2))
        c = P(at=(-1.0, -.2, 0), body=(0, -7, 3), torso=(-4, -5, -6), head=(5, 11, 12), eyes=(-6, 0))
        d = P(at=(-.5, -.1, 0), body=(0, -3, 2), torso=(-2, -2, -2), head=(-4, 2, 4), eyes=(4, -2))
    out['idle'] = clip('idle', 5200, [(0, a), (1300, b), (2600, c), (3900, d)], loop=True, blend=300, drum=8 if jogo else 4, breath=1.3 if hanami else 1)

    # ---- off the floor: his legs hang, one a little before the other, and the whole of him rides
    def hang(k, lean=0.0, **more):
        return P(**dict(at=(0, 1.2 * k, 0), body=(lean, 0, 0), foot_left=(.2, 1.0 + 1.2 * k, 1.4 - lean * .05, 46, 10), foot_right=(.5, 2.6 + 1.2 * k, 3.2 - lean * .05, 58, 12)) | more)
    arms = lambda k: dict(arm=(-4 - 4 * k, 0, 24 + 7 * k), forearm=(-30 + 6 * k, 0, 0), hand=(8 * k, 0, 10 * k), curl=18, spread=8)  # noqa: E731
    out['float'] = clip('float', 3200, [(0, hang(0, **arms(0))), (800, hang(1, **arms(1))), (1600, hang(.2, **arms(.1))), (2400, hang(-.8, **arms(-1)))], loop=True, blend=250, drum=6)
    # There, and here. What there is between the two nobody sees (LANDS glide): what there is before it is a shoulder, and after it, his clothes.
    if jogo:        # (He doesn't so much as take his hands out of his sleeves.)
        off, came = P(at=(.5, -.3, .3), body=(0, 10, 0), torso=(-5, 12, 2), head=(3, -22, -4)), P(at=(0, -.5, -.8), body=(0, -6, 0), torso=(-8, -6, 0), head=(8, 10, 5))
    elif hanami:    # (A palm down, to what carries it.)
        off = P(at=(0, -.5, 0), torso=(-2, 6, 3), head=(6, -6, 0), arm_right=(-20, 0, -22), forearm_right=(-10, 0, 0), hand_right=(-58, 0, 0), curl_right=-4, spread_right=16, twist_right=70)
        came = P(at=(0, -.7, -.6), body=(0, -5, 0), torso=(-9, -5, 0), head=(8, 6, 0), arm=(14, 0, 20), forearm=(-12, 0, 0), curl=12, foot_left=foot(1.2, 2.2, 14), foot_right=foot(1.2, -2.4, 26))
    else:           # (Over on his side, as into water; and out of it with his arms out.)
        off = hang(-.5, -6, torso=(-6, 20, 14), head=(4, -24, -10), arm_left=(-30, 20, 10), arm_right=(40, 0, -30), forearm=(-20, 0, 0), curl=10)
        came = hang(.6, 4, torso=(-13, -6, -6), head=(-2, 8, 4), arm=(20, 0, 50), forearm=(-16, 0, 0), curl=6, spread=16)
    out['glide'] = clip('glide', 750, [(0, P()), (170, off), (240, off), (260, came), (430, came), (750, P())], breath=.1, blend=50, late=.5, step=25)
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
    # The first of it there ever is (Act.ARRIVE): hung up by nothing, head down, while it is put together; then it has itself, all at once; holds that for
    # as long as anybody cares to look; and comes down on its feet.
    limp = hang(0, 0, torso=(5, 0, 0), head=(30, 0, 0), arm=(4, 0, 12), forearm=(-10, 0, 0), curl=34, jaw=0)
    wake = hang(.3, 0, torso=(2, 0, 0), head=(22, 0, 0), arm=(-16, -14, 16), forearm=(-64, 0, 0), curl=84, jaw=2)
    if jogo:        # (Palms up, as if somebody ought to clap; and then the look over his shoulder at you.)
        open_, vain = dict(torso=(-20, 0, 0), head=(-24, 0, 0), arm=(-8, 0, 78), forearm=(-22, 0, 14), twist=-90, curl=6, spread=18, jaw=52), dict(torso=(-8, -8, 0), head=(4, 12, 14), arm=(-10, 0, 56), forearm=(-36, 0, 10), twist=-100, curl=14, spread=12, jaw=24)
    elif hanami:    # (It opens like something that has been waiting for the spring.)
        open_, vain = dict(torso=(-14, 0, 0), head=(-20, 0, 0), arm=(-34, 0, 62), forearm=(-26, 0, 0), twist=-96, curl=2, spread=18, jaw=26), dict(torso=(-8, 0, 2), head=(-4, 0, -10), arm=(-22, 0, 50), forearm=(-30, 0, 0), twist=-90, curl=10, spread=12, jaw=6)
    else:           # (Up out of the deep, with everything he has thrown wide.)
        open_, vain = dict(torso=(-22, 0, 0), head=(-20, 0, 0), arm=(-20, 0, 104), forearm=(-24, 0, 20), twist=-60, curl=4, spread=20, jaw=50), dict(torso=(-14, 6, 0), head=(-6, -8, 4), arm=(-8, 0, 72), forearm=(-30, 0, 12), twist=-70, curl=12, spread=14, jaw=22)
    stood = P(at=(0, -1.5, -.3), torso=(4, 0, 0), head=(2, 0, 0), arm=(8, 0, 26), forearm=(-26, 0, 0), curl=30, foot=(1.5, 0, 0, 0, 18))
    out['arrive'] = clip('arrive', 9800, [(0, limp), (4200, hang(.4, 0, **dict(torso=(6, 2, 2), head=(32, 3, 3), arm=(6, 0, 15), forearm=(-12, 0, 0), curl=30))), (5300, limp), (5820, wake), (5980, hang(1, -4, **open_)), (6900, hang(1.2, -5, **open_)),
                                          (7500, hang(.8, -2, **vain)), (8350, hang(.6, 0, **vain | dict(jaw=8))), (8780, stood), (9200, stood), (9800, P())], shake=[(5500, 5900, 1.2), (5960, 6900, 2.0)], breath=.5, blend=0, late=.5)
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

    still = dict(foot_left=foot(.9, -2.0, 20), foot_right=foot(.7, 1.8, 8))
    if jogo:
        # ---- up they come, out of the top of him, and he needn't look. LANDS swarm
        ask = P(at=(0, -.3, .4), torso=(-9, 0, 0), head=(-16, 0, 0), jaw=14, arm=(-26, 0, 34), forearm=(-62, 0, 0), twist=-120, curl=30, spread=8)
        give = P(at=(0, .1, 0), torso=(-13, 0, 0), head=(-4, 0, 0), jaw=34, arm=(-34, 0, 52), forearm=(-44, 0, 0), twist=-140, curl=2, spread=18)
        at_you = P(**still | dict(at=(0, -.5, -.9), body=(0, 8, 0), torso=(-2, 16, 0), head=(6, -22, 8), jaw=10, arm_right=(-84, -22, 0), forearm_right=(-8, 0, 0), curl_right=72, twist_right=60, point_right=1))
        out['swarm'] = clip('swarm', 1700, [(0, P()), (330, ask), (540, ask), (620, give), (900, give), (1120, at_you), (1400, at_you), (1700, P())], shake=[(600, 860, 1.0)], breath=.3, blend=80, late=.5)
        # ---- past you; and his hand stays behind a moment, on your shoulder. LANDS touch
        sets = P(at=(.4, -.5, .5), body=(0, 14, 0), torso=(-3, 18, 0), head=(6, -30, 0), arm_right=(-40, 20, -20), forearm_right=(-92, 0, 0), curl_right=24, **free['left'])
        rests = P(at=(-.3, -.5, -.8), body=(0, -14, 0), torso=(-5, -34, -2), head=(6, -34, 10), jaw=12, arm_right=(54, 0, -52), forearm_right=(-4, 0, 0), hand_right=(-30, 0, 0), curl_right=6, spread_right=16, twist_right=-60, **still, **free['left'])
        leaves = P(at=(0, -.2, -.6), body=(0, -4, 0), torso=(-5, -12, 0), head=(4, -14, 14), jaw=24, arm_right=(10, 0, -34), forearm_right=(-70, 0, 0), curl_right=88, twist_right=-60, **free['left'])
        out['touch'] = clip('touch', 1700, [(0, P()), (190, sets), (290, sets), (320, rests), (760, rests), (1050, leaves), (1380, leaves), (1700, P())], breath=.2, blend=40, late=.35, step=25)
        # ---- a finger and a thumb. LANDS snap
        cocked = P(**free['left'] | dict(at=(.2, -.2, .2), torso=(-4, -8, 0), head=(2, 14, 8), arm_right=(-74, 0, -42), forearm_right=(-98, 0, 0), hand_right=(14, 0, 0), curl_right=46, twist_right=-50))
        snaps = P(**free['left'] | dict(at=(.1, -.4, -.3), torso=(-6, -4, 0), head=(6, 10, 14), jaw=16, arm_right=(-76, 0, -48), forearm_right=(-82, 0, 0), hand_right=(-26, 0, 0), curl_right=84, twist_right=-70))
        out['snap'] = clip('snap', 1300, [(0, P()), (310, cocked), (560, cocked), (610, snaps), (900, snaps), (1300, P())], breath=.3, blend=70, late=.5, step=25)
        # ---- one palm, and the other hand where it was; he turns, and it turns with him. LANDS flame, until 2700
        F2 = dict(foot_left=foot(.9, -2.8, 24), foot_right=foot(.5, 3.4, 4), **free['left'])
        coil = P(**F2 | dict(at=(-.2, -.6, .8), body=(0, -14, 0), torso=(-4, -22, 0), head=(6, 34, 0), arm_right=(-36, 10, -16), forearm_right=(-116, 0, 0), hand_right=(-40, 0, 0), curl_right=12, twist_right=70))
        pours = P(**F2 | dict(at=(.1, -1.1, -1.7), body=(1, 14, 0), torso=(-2, 26, 0), head=(5, -38, 0), jaw=34, arm_right=(-88, -30, 0), forearm_right=(-5, 0, 0), hand_right=(-66, 0, 0), curl_right=-2, spread_right=18, twist_right=84))
        out['flame'] = clip('flame', 3200, [(0, P()), (380, coil), (620, coil), (700, pours), (1400, dict(pours) | dict(at=[.1, -1.2, -1.4])), (2100, dict(pours) | dict(at=[.2, -1.3, -1.8])), (2700, pours), (3200, P())], shake=[(700, 2700, 1.5)], breath=.1, blend=70, late=.3, step=50)
        # ---- all of it, both palms. What it does to him is half of it: it throws him back on his heels, he gets a foot behind him, gets his head down and
        # leans on it till it gives; and when it stops there is nothing there to lean on any more. LANDS pyre, until 6500
        feet = lambda f, b, toe=0, heel=14: dict(foot_left=foot(1.2, f, 6, toe), foot_right=foot(1.5, -b, 48, heel))  # noqa: E731
        cups = dict(forearm_left=(-96, 0, 0), forearm_right=(-104, 0, 0), hand=(-34, 0, 0), curl=34, spread=12)
        gets = P(**feet(3.0, 2.6), **cups, at=(-.7, -1.4, 1.0), body=(0, -20, 0), torso=(4, -30, -4), head=(4, 46, -8), arm_left=(-34, -40, 4), arm_right=(18, 22, -8), twist=50)
        grows = P(**feet(3.0, 2.6), **cups, at=(-1.0, -2.1, 1.6), body=(0, -26, 0), torso=(9, -36, -6), head=(0, 56, -6), jaw=10, arm_left=(-26, -46, 2), arm_right=(28, 24, -10), twist=40)
        full = P(**feet(3.0, 2.6), **cups, at=(-1.1, -1.6, 2.5), body=(-4, -28, 0), torso=(-6, -38, -4), head=(-4, 58, -4), jaw=26, arm_left=(-22, -46, 4), arm_right=(36, 24, -12), twist=40)
        palms = dict(hand=(-46, 0, 0), curl=-4, spread=18, twist=84)
        thrust = P(**feet(5.4, 3.4, heel=30), **palms, at=(0, -1.9, -3.2), body=(4, 0, 0), torso=(12, 0, 0), head=(-6, 0, 0), jaw=40, arm=(-80, 7, 0), forearm=(-2, 0, 0))
        thrown = P(**feet(4.6, 4.2, toe=-22), **palms, at=(.4, -1.3, 3.2), body=(-7, 4, 0), torso=(-22, 6, 4), head=(20, -6, -6), jaw=34, arm=(-92, 4, 10), forearm=(-26, 0, 0))
        slides = P(**feet(4.8, 5.2), **palms, at=(-.3, -2.8, 1.9), body=(-2, -5, 0), torso=(-5, -8, -4), head=(10, 10, 4), jaw=22, arm=(-54, 5, 4), forearm=(-20, 0, 0))
        digs = P(**feet(4.8, 6.4, heel=24), **palms, at=(.1, -3.5, -.2), body=(5, 4, 0), torso=(17, 5, 2), head=(10, -6, 4), jaw=12, arm=(-70, 6, 0), forearm=(-9, 0, 0))
        leans = P(**feet(5.6, 6.2, heel=34), **palms, at=(-.3, -3.3, -2.0), body=(8, -4, 0), torso=(20, -6, -3), head=(-12, 8, -4), jaw=30, arm=(-76, 6, 0), forearm=(-4, 0, 0))
        gives = dict(leans) | dict(at=[.3, -3.6, -1.0], torso=[15, 7, 3], head=[4, -8, 5], forearm_left=[-22, 0, 0], forearm_right=[-14, 0, 0])
        shoves = P(**feet(6.4, 6.0, heel=42), **palms, at=(0, -3.1, -3.3), body=(10, 0, 0), torso=(23, 0, 0), head=(-22, 0, 0), jaw=46, arm=(-82, 6, 0), forearm=(0, 0, 0))
        falls = P(foot_left=foot(1.2, 7.2, 6), foot_right=foot(1.3, -3.6, 30, 40), at=(.2, -3.6, -5.0), body=(10, 8, 0), torso=(30, 10, 5), head=(-14, -12, -6), jaw=20, arm=(-52, 0, 20), forearm=(-30, 0, 0), curl=20, spread=8)
        smokes = P(foot_left=foot(1.2, 5.4, 6), foot_right=foot(1.3, -3.0, 30), at=(.5, -1.6, -1.6), torso=(8, 4, 4), head=(6, -6, -8), jaw=16, arm_left=(-10, 0, 18), arm_right=(-48, 10, -10), forearm_left=(-34, 0, 0), forearm_right=(-70, 0, 0), hand_right=(30, 0, 0), curl=14, spread=10)
        out['pyre'] = clip('pyre', 7500, [(0, P()), (420, gets), (1400, grows), (2300, full), (2480, full), (2600, thrust), (2740, thrown), (3120, slides), (3560, digs), (4150, leans), (4700, gives), (5250, leans), (5900, shoves), (6500, shoves), (6640, falls), (6950, smokes), (7200, smokes), (7500, P())],
                           shake=[(900, 2560, 1.3), (2600, 3600, 3.0), (3400, 6560, 2.2)], breath=.2, blend=90, late=.3, step=25, planted=True)
        # ---- and with somebody pushing back: it gives, he gets it back, and his feet look for somewhere better. As long as it takes.
        worst = dict(slides) | dict(at=[-.4, -3.4, .8], torso=[3, -9, -5], forearm_left=[-44, 0, 0], forearm_right=[-36, 0, 0])
        out['press'] = clip('press', 2000, [(0, digs), (420, leans), (900, shoves), (1250, gives), (1560, worst)], loop=True, shake=[(0, 2000, 2.4)], breath=.2, blend=120, late=.3, step=50, planted=True)
        # ---- both fists, as high as they go, and into the floor; he gets hold of something down there; it is heavy; and up it comes. LANDS erupt
        high = P(at=(0, .2, 1.2), body=(-4, 0, 0), torso=(-20, 0, 0), head=(4, 0, 0), jaw=20, arm=(-176, 0, 8), forearm=(-46, 0, 0), curl=88, foot=(1.8, 0, 0, 0, 22))
        into = P(at=(0, -9.6, -2.8), body=(20, 0, 0), torso=(58, 0, 0), head=(-44, 0, 0), jaw=34, arm=(-46, 0, 10), forearm=(0, 0, 0), curl=88, foot_left=foot(2.4, 4.6, 26), foot_right=(1.6, 0, 7.4, 66, 14))
        takes_ = dict(into) | dict(at=[.4, -9.8, -2.2], torso=[62, 5, 4], head=[-30, -8, 6])
        heaves = P(at=(0, -3.6, .4), body=(4, 0, 0), torso=(16, 0, 0), head=(-4, 0, 0), jaw=12, arm=(-50, 0, 22), forearm=(-48, 0, 0), twist=-120, curl=60, foot_left=foot(2.2, 3.2, 26), foot_right=foot(2.2, -3.0, 34))
        raises = P(at=(0, -.6, .8), body=(-4, 0, 0), torso=(-17, 0, 0), head=(-14, 0, 0), jaw=44, arm=(-134, 0, 34), forearm=(-32, 0, 0), twist=-120, curl=30, spread=16, foot_left=foot(2.2, 3.2, 26), foot_right=foot(2.2, -3.0, 34))
        behold = P(at=(.4, -.3, .6), body=(-2, 4, 0), torso=(-15, 6, 4), head=(-8, -8, -10), jaw=24, arm=(-24, 0, 76), forearm=(-24, 0, 0), twist=-110, curl=10, spread=14, foot=(1.8, 0, 0, 0, 24))
        out['erupt'] = clip('erupt', 3600, [(0, P()), (380, high), (620, high), (740, into), (900, into), (1250, takes_), (1500, heaves), (2050, raises), (2450, raises), (2800, behold), (3150, behold), (3600, P())], shake=[(740, 900, 2.4), (900, 2100, 1.9)], breath=.2, blend=80, late=.35, step=25, planted=True)
    if hanami:
        # ---- three, and every one of them from the floor up. LANDS combo
        a1 = blow(at=(-.5, -.7, 1.0), body=(0, -14, 0), torso=(-2, -26, 0), head=(5, 30, 0), foot_left=foot(.5, 2.4, 6), foot_right=foot(1.0, -3.6, 40), **chamber('right', 12), arm_left=(-50, 20, 0), forearm_left=(-50, 0, 0), curl_left=60)
        b1 = aim(blow(at=(.4, -1.2, -2.6), body=(1, 22, 0), torso=(-1, 26, 0), head=(6, -34, 0), foot_left=foot(.4, 5.2, 4), foot_right=foot(1.0, -3.6, 12, 34), curl_right=88, **chamber('left')), 'right', (1, 24, 24), 4)
        a2 = blow(at=(1.0, -.9, -.9), body=(0, 20, 2), torso=(-3, 34, 4), head=(5, -44, 0), foot_left=foot(.5, 5.2, 4), foot_right=foot(1.0, -1.0, 20, 20), arm_left=(-50, -50, 20), forearm_left=(-88, 0, 0), curl_left=88, **guard('right'))
        b2 = aim(blow(at=(-.5, -1.2, -3.0), body=(1, -24, 0), torso=(-2, -22, -4), head=(7, 40, 0), jaw=10, foot_left=foot(.5, 5.2, 14, 30), foot_right=foot(.9, 1.0, 6), curl_left=88, **guard('right')), 'left', (-1, 23, 22), 10, 26)
        a3 = blow(at=(.3, .3, .6), body=(-4, 4, 0), torso=(-16, 8, 0), head=(4, -6, 0), jaw=6, foot_left=foot(.9, 2.6, 8), foot_right=foot(1.0, -2.4, 30), arm=(-168, 0, 12), forearm=(-52, 0, 0), curl=80)
        b3 = blow(at=(0, -2.2, -2.8), body=(8, 0, 0), torso=(16, -4, 0), head=(-14, 4, 0), jaw=30, foot_left=foot(1.0, 6.2, 4), foot_right=foot(1.0, -2.4, 40), arm=(-58, 10, 0), forearm=(-12, 0, 0), curl=88)
        out['combo'] = clip('combo', 2500, [(0, P()), (240, a1), (370, a1), (450, b1), (570, b1), (800, a2), (920, a2), (1000, b2), (1120, b2), (1400, a3), (1600, a3), (1700, b3), (2050, b3), (2500, P())], shake=[(1700, 1950, 1.6)], breath=.1, blend=50, late=.18, step=25)
        # ---- it is carried; it has only to stand there. LANDS ride, until 4000
        calls = P(**still | dict(at=(0, -.6, 0), torso=(0, 8, 2), head=(6, -8, 0), arm_right=(-34, 0, -20), forearm_right=(-16, 0, 0), hand_right=(-62, 0, 0), curl_right=-4, spread_right=18, twist_right=76))
        aboard = P(at=(0, -.9, .2), body=(0, 26, 0), torso=(-7, 8, 2), head=(8, -34, 0), arm_left=(-16, 0, 34), arm_right=(22, 0, -30), forearm=(-20, 0, 0), curl=12, spread=10, foot_left=foot(2.0, 3.4, 12), foot_right=foot(2.0, -3.4, 30))
        # (It doesn't ride a wave: it stands on something that is growing. One hand says where to, and the other what comes up beside it.)
        stands = lambda m, **k: dict(aboard) | {n: list(v) for n, v in dict(at=(.3 * m, -.8, .1), body=(0, 20, -1 * m), torso=(-9, 6 + 5 * m, 2 * m), head=(7, -26 - 5 * m, -2 * m)).items()} | k  # noqa: E731
        points = dict(arm_right=[-88, -26, -6], forearm_right=[-10, 0, 0], hand_right=[-18, 0, 0], curl_right=[10], spread_right=[12], twist_right=[70])
        lifts = dict(arm_left=[-62, 0, 52], forearm_left=[-34, 0, 0], hand_left=[24, 0, 0], curl_left=[-4], spread_left=[18], twist_left=[-60])
        out['ride'] = clip('ride', 4600, [(0, P()), (380, calls), (740, calls), (960, aboard), (1350, stands(.6, **points)), (1900, stands(.8, **points)), (2200, stands(-.6, **points, **lifts)), (2700, stands(-.4, **points, **lifts)), (3050, stands(.5, **points)), (3500, stands(.3, **points)), (4000, aboard), (4600, P())], breath=.5, blend=110, late=.5, planted=True)
        # ---- shut; and open. LANDS ward
        shut = P(at=(0, -.8, .5), torso=(4, 0, 0), head=(12, 0, 0), arm=(-62, -44, 6), forearm=(-74, 0, 0), curl=70, foot=(1.3, 0, 0, 0, 14))
        open_ = P(at=(0, .2, -.4), torso=(-16, 0, 0), head=(-10, 0, 0), jaw=30, arm=(-20, 0, 82), forearm=(-10, 0, 0), curl=2, spread=18, twist=-70, foot=(2.2, 0, 0, 0, 22))
        out['ward'] = clip('ward', 3500, [(0, P()), (380, shut), (1500, dict(shut) | dict(head=[9, 0, 0])), (2780, dict(shut) | dict(at=[0, -1.1, .6], torso=[7, 0, 0], head=[16, 0, 0])), (2900, open_), (3150, open_), (3500, P())], shake=[(2300, 2860, 1.2), (2900, 3120, 1.8)], breath=.6, blend=80, late=.35)
        # ---- what is under the cloth. LANDS unveil
        takes = P(at=(.3, -.3, .2), torso=(0, 12, 4), head=(14, 24, 0), arm_right=(-62, 56, 0), forearm_right=(-104, 0, 0), curl_right=20, arm_left=(-14, 0, 16), forearm_left=(-24, 0, 0), curl_left=50)
        grips = dict(takes) | dict(curl_right=[88], at=[.5, -.5, .3], torso=[3, 18, 5])
        tears = P(at=(-.4, -.6, -.6), body=(0, -10, 0), torso=(-9, -28, -3), head=(-4, 26, 0), jaw=26, arm_right=(-30, 0, -84), forearm_right=(-14, 0, 0), curl_right=88, arm_left=(-50, 0, 40), forearm_left=(-30, 0, 0), curl_left=4, spread_left=18)
        looks = P(at=(0, -.3, 0), torso=(-4, -6, 0), head=(6, 30, 6), arm_left=(-76, 0, 30), forearm_left=(-52, 0, 0), twist_left=-110, curl_left=10, spread_left=14)
        out['unveil'] = clip('unveil', 2800, [(0, P()), (500, takes), (900, grips), (1380, grips), (1500, tears), (1800, tears), (2150, looks), (2380, dict(looks) | dict(curl_left=[86])), (2800, P())], shake=[(1000, 1480, 1.0), (1500, 1760, 1.5)], breath=.3, blend=110, late=.4)
        # ---- that arm, held in the other, and both its feet in the ground; and what it does to whoever holds it. LANDS cannon
        brace = dict(foot_left=foot(1.5, 5.0, 4), foot_right=foot(1.5, -4.6, 44))
        levels = P(**brace | dict(at=(0, -1.6, .2), body=(0, -18, 0), torso=(-3, -14, 0), head=(6, 28, 4), jaw=4, arm_left=(-88, 22, 0), forearm_left=(-4, 0, 0), hand_left=(-10, 0, 0), curl_left=6, spread_left=18, arm_right=(-68, 62, 0), forearm_right=(-58, 0, 0), curl_right=70))
        fires = P(**brace | dict(at=(.2, -1.1, 2.6), body=(-4, -14, 0), torso=(-20, -8, 0), head=(4, 20, 0), jaw=32, arm_left=(-122, 14, 10), forearm_left=(-24, 0, 0), hand_left=(-36, 0, 0), curl_left=0, spread_left=20, arm_right=(-84, 50, 0), forearm_right=(-50, 0, 0), curl_right=40))
        after = P(**brace | dict(at=(.3, -1.6, 1.8), body=(-2, -10, 0), torso=(-8, -6, 3), head=(14, 14, 6), jaw=14, arm_left=(-30, 0, 18), forearm_left=(-20, 0, 0), curl_left=24, arm_right=(-10, 0, -14), forearm_right=(-30, 0, 0)))
        out['cannon'] = clip('cannon', 4200, [(0, P()), (620, levels), (1500, dict(levels) | dict(at=[0, -1.8, -.2])), (2840, dict(levels) | dict(at=[0, -2.0, -.6])), (2900, levels), (2960, fires), (3260, dict(fires) | dict(at=[.2, -1.2, 2.2])), (3700, after), (4200, after)], shake=[(1500, 2880, 1.1), (2900, 3500, 2.2)], breath=.2, blend=110, late=.3, step=25)
        # It holds on to that while it lasts: the arm is thrown up, the other drags it down again, and its feet go further in.
        kicks = dict(fires) | dict(at=[.3, -1.0, 3.4], torso=[-24, -4, 3])
        bears = P(**brace | dict(at=(-.1, -3.2, .8), body=(2, -16, 0), torso=(5, -16, -3), head=(8, 30, 4), jaw=14, arm_left=(-94, 20, 0), forearm_left=(-14, 0, 0), hand_left=(-20, 0, 0), curl_left=0, spread_left=20, arm_right=(-76, 58, 0), forearm_right=(-52, 0, 0), curl_right=84))
        bows = P(**brace | dict(at=(0, -3.8, -1.6), body=(6, -18, 0), torso=(14, -18, 0), head=(-4, 34, 2), jaw=24, arm_left=(-104, 22, 0), forearm_left=(-3, 0, 0), hand_left=(-14, 0, 0), curl_left=-2, spread_left=22, arm_right=(-82, 60, 0), forearm_right=(-48, 0, 0), curl_right=88))
        out['cannon'] = clip('cannon', 5600, [(0, P()), (620, levels), (1500, dict(levels) | dict(at=[0, -1.8, -.2])), (2840, dict(levels) | dict(at=[0, -2.0, -.6])), (2900, levels), (2990, kicks), (3300, kicks), (3650, bears), (4050, bows), (4500, bows), (4680, after), (5050, after), (5600, P())], shake=[(1500, 2880, 1.1), (2900, 3600, 3.0), (3600, 4540, 1.9)], breath=.2, blend=110, late=.3, step=25, planted=True)
        out['press'] = clip('press', 2200, [(0, bears), (700, bows), (1200, dict(bows) | dict(at=[.2, -3.5, -1.0], torso=[10, -14, 2])), (1700, dict(bears) | dict(at=[-.2, -2.8, 1.6], torso=[-3, -13, -3], forearm_left=[-26, 0, 0]))], loop=True, shake=[(0, 2200, 2.1)], breath=.2, blend=120, late=.3, step=50, planted=True)
        # ---- an arm goes up and one of them goes up; it comes down, and so does that. One side and then the other, out of the hips, never in a hurry. LANDS forest
        low_ = {'arm': (-26, 0, 20), 'forearm': (-30, 0, 0), 'hand': (-10, 0, 0), 'twist': -130, 'curl': 14, 'spread': 8}
        tall = {'arm': (-158, 0, 24), 'forearm': (-22, 0, 0), 'hand': (-34, 0, 0), 'twist': -40, 'curl': 2, 'spread': 18}
        fall = {'arm': (-58, 12, 6), 'forearm': (-8, 0, 0), 'hand': (-50, 0, 0), 'twist': 76, 'curl': 20, 'spread': 16}

        def both_(le, ri, lean, **more):
            one = lambda q, side: {n + '_' + side: (v if not isinstance(v, tuple) or side == 'left' else (v[0], v[1], -v[2])) for n, v in q.items()}  # noqa: E731
            return P(**one(le, 'left') | one(ri, 'right') | dict(at=(lean * 1.2, -.9, 0), body=(0, lean * 8, -lean * 2), torso=(-4, lean * 12, lean * 7), head=(2, -lean * 10, -lean * 8), foot=(2.0, 0, 0, 0, 20)) | more)
        out['forest'] = clip('forest', 5200, [(0, P()), (700, both_(low_, low_, -.6, torso=(8, -8, -4))), (1080, both_(low_, low_, -.9, at=(-.8, -1.7, -.4), torso=(12, -12, -6))), (1600, both_(low_, tall, -1, torso=(-14, -12, -8))), (2000, both_(low_, tall, -.5, at=(.2, -1.4, 0))), (2420, both_(tall, tall, .5, torso=(-16, 4, 2), jaw=10)), (2600, both_(tall, fall, .9, at=(.9, -1.9, -1.2), torso=(6, 18, 6), jaw=18)),
                                               (2900, both_(tall, low_, .9)), (3330, both_(tall, tall, -.3, torso=(-16, -4, -2), jaw=10)), (3500, both_(fall, tall, -1, at=(-.9, -1.9, -1.2), torso=(6, -18, -6), jaw=18)), (3800, both_(low_, tall, -.8)), (4230, both_(tall, tall, .2, at=(0, -.4, .6), torso=(-19, 0, 0), head=(-8, 0, 0), jaw=16)), (4420, both_(tall, fall, .5)), (4700, both_(fall, fall, 0, at=(0, -2.6, -2.2), torso=(20, 0, 0), head=(-8, 0, 0), jaw=30)), (5200, P())],
                             shake=[(1100, 1600, .8), (2560, 2800, 1.3), (3460, 3700, 1.3), (4660, 5000, 1.9)], breath=.4, blend=160, late=.5, step=25, planted=True)
        # ---- there is something between its hands, and it doesn't want to be made smaller. LANDS crush; shut at 3100
        space = lambda q, **m: P(**dict(at=(0, -.8 - 1.6 * q, .5 - 1.2 * q), torso=(-10 + 20 * q, 0, 0), head=(4 - 4 * q, 0, 0), jaw=6 + 14 * q, arm=(-76, 0 - 6 * q, 62 - 62 * q), forearm=(-26 - 12 * q, 0, 0), hand=(-20, 0, 0), twist=10, curl=10 + 50 * q, spread=20 - 8 * q, foot=(2.2, 0, 0, 0, 24)) | m)  # noqa: E731
        shut = P(at=(0, -3.0, -1.6), torso=(18, 0, 0), head=(-8, 0, 0), jaw=34, arm=(-72, -32, 0), forearm=(-62, 0, 0), hand=(-8, 0, 0), twist=6, curl=80, foot=(2.2, 0, 0, 0, 24))
        out['crush'] = clip('crush', 4200, [(0, P()), (500, space(-.1)), (700, space(0)), (1500, space(.35)), (1750, space(.3, torso=(-6, 5, 3))), (2400, space(.68)), (2650, space(.6, torso=(0, -5, -3))), (2960, space(.78)), (3060, space(.7)), (3130, shut), (3600, shut), (4200, P())], shake=[(1300, 3060, 2.0), (3120, 3500, 2.4)], breath=.2, blend=110, late=.35, step=25, planted=True)
    if dagon:
        # ---- his hands together before his face; then they part, and there they are. LANDS swarm
        hands = P(at=(0, .2, 0), torso=(-3, 0, 0), head=(10, 0, 0), arm=(-52, -40, 12), forearm=(-92, 0, 0), hand=(-8, 0, 0), curl=-4, twist=4)
        opens = P(at=(0, .6, 0), torso=(-14, 0, 0), head=(-4, 0, 0), jaw=34, arm=(-58, 0, 58), forearm=(-26, 0, 0), hand=(-20, 0, 0), curl=0, spread=18, twist=-60)
        out['swarm'] = clip('swarm', 1700, [(0, P()), (340, hands), (540, hands), (620, opens), (1000, dict(opens) | dict(torso=[-16, 4, 2])), (1300, opens), (1700, P())], breath=.3, blend=80, late=.5)
        # ---- from one side, from the other, and from above; each of them goes all the way through. LANDS swim
        tuck = lambda m: hang(-.4, 6, torso=(4, m * 40, m * 10), head=(6, -m * 40, 0), jaw=4, **{'arm_right' if m > 0 else 'arm_left': (-50, m * 60, -m * 20), 'forearm_right' if m > 0 else 'forearm_left': (-96, 0, 0), 'curl_right' if m > 0 else 'curl_left': 84, 'arm_left' if m > 0 else 'arm_right': (24, 0, m * 24), 'forearm_left' if m > 0 else 'forearm_right': (-30, 0, 0)})  # noqa: E731
        reach = lambda m: hang(.4, 12, torso=(0, -m * 40, -m * 10), head=(6, m * 36, 0), jaw=26, **{'arm_right' if m > 0 else 'arm_left': (-84, -m * 26, -m * 20), 'forearm_right' if m > 0 else 'forearm_left': (-6, 0, 0), 'curl_right' if m > 0 else 'curl_left': 88, 'arm_left' if m > 0 else 'arm_right': (44, 0, m * 30), 'forearm_left' if m > 0 else 'forearm_right': (-20, 0, 0)})  # noqa: E731
        over = hang(1.4, -8, torso=(-20, 0, 0), head=(0, 0, 0), jaw=14, arm=(-170, 0, 12), forearm=(-56, 0, 0), curl=88)
        down_ = hang(-1.2, 18, torso=(20, 0, 0), head=(-18, 0, 0), jaw=40, arm=(-54, 10, 0), forearm=(-10, 0, 0), curl=88)
        out['swim'] = clip('swim', 3400, [(0, P()), (330, tuck(1)), (610, tuck(1)), (700, reach(1)), (880, reach(1)), (1240, tuck(-1)), (1510, tuck(-1)), (1600, reach(-1)), (1780, reach(-1)), (2140, over), (2400, over), (2500, down_), (2860, down_), (3400, P())], shake=[(2500, 2800, 1.6)], breath=.1, blend=60, late=.25, step=25)
        # ---- one arm, from the floor to as high as it goes, for something that long. LANDS serpent
        under = P(at=(.3, -.6, .2), body=(0, 12, 0), torso=(8, 26, 6), head=(6, -30, 0), arm_right=(-14, 30, -6), forearm_right=(-24, 0, 0), curl_right=6, twist_right=-90, arm_left=(-52, -36, 10), forearm_left=(-98, 0, 0), curl_left=-4)
        draws = P(at=(-.3, .9, -.6), body=(0, -12, 0), torso=(-15, -22, -6), head=(-12, 24, 0), jaw=36, arm_right=(-158, 0, -26), forearm_right=(-14, 0, 0), curl_right=20, spread_right=16, twist_right=-60, arm_left=(-52, -36, 10), forearm_left=(-98, 0, 0), curl_left=-4)
        out['serpent'] = clip('serpent', 1700, [(0, P()), (360, under), (560, under), (700, draws), (1150, draws), (1700, P())], breath=.2, blend=80, late=.45, step=25)
        # ---- up, all of it, and then let go. LANDS pillar
        lifts = lambda q: P(at=(0, .2 + .8 * q, 0), torso=(-6 - 10 * q, 0, 0), head=(2 - 20 * q, 0, 0), jaw=6 + 10 * q, arm=(-20 - 60 * q, 0, 50 + 30 * q), forearm=(-40 + 20 * q, 0, 0), hand=(-30 * q, 0, 0), curl=10, spread=16, twist=-120)  # noqa: E731
        drops = P(at=(0, -1.2, -.6), torso=(13, 0, 0), head=(-6, 0, 0), jaw=40, arm=(-40, 0, 34), forearm=(-8, 0, 0), hand=(-40, 0, 0), curl=4, spread=18, twist=60)
        out['pillar'] = clip('pillar', 3200, [(0, P()), (420, lifts(0)), (1400, lifts(.7)), (2050, lifts(1)), (2200, drops), (2600, drops), (3200, P())], shake=[(700, 2100, .9), (2200, 2560, 1.8)], breath=.3, blend=120, late=.5)
        # ---- he takes it away from you first, all of it, down and back; and then it is as heavy as the sea is, and over his head. LANDS tide; it goes at 3100
        draws_ = hang(-1.0, 10, torso=(20, 0, 0), head=(-14, 0, 0), jaw=6, arm=(-30, 0, 30), forearm=(-20, 0, 0), hand=(10, 0, 0), twist=-130, curl=30, spread=10)
        drags = hang(-1.6, 14, torso=(28, 0, 0), head=(-20, 0, 0), jaw=12, arm=(34, 0, 26), forearm=(-16, 0, 0), hand=(20, 0, 0), twist=-120, curl=50)
        bears_ = lambda q, m=0: hang(-1.4 + 2.8 * q, 10 - 20 * q, torso=(16 - 36 * q, 5 * m, 4 * m), head=(-10 - 8 * q, -4 * m, -5 * m), jaw=14 + 20 * q, arm=(-40 - 116 * q, 0, 40 - 8 * q), forearm=(-34, 0, 0), hand=(-50, 0, 0), twist=-130, curl=8, spread=18)  # noqa: E731
        lets = hang(-.9, 24, torso=(26, 0, 0), head=(-26, 0, 0), jaw=52, arm=(-64, 0, 18), forearm=(-4, 0, 0), hand=(-30, 0, 0), twist=80, curl=0, spread=20)
        out['tide'] = clip('tide', 4600, [(0, P()), (480, draws_), (1050, drags), (1300, drags), (1900, bears_(.4, 1)), (2400, bears_(.72, -1)), (2850, bears_(1)), (3000, bears_(.96)), (3160, lets), (3700, dict(lets) | dict(torso=[20, 4, 3])), (4050, lets), (4600, P())], shake=[(1300, 3050, 1.8), (3100, 3900, 2.0)], breath=.3, blend=130, late=.5, step=25)
        # ---- round, and round again, wider each time, and the sea with him. LANDS shoal
        stirs = lambda m, q: hang(.3 * q, -4 * q, body=(0, m * 24, m * 7), torso=(-4 - 6 * q, m * 32, m * 10), head=(4, -m * 20, -m * 6), jaw=10 + 20 * q, **{'arm_right' if m > 0 else 'arm_left': (-96 - 30 * q, -m * 40, -m * 24), 'forearm_right' if m > 0 else 'forearm_left': (-24, 0, 0), 'arm_left' if m > 0 else 'arm_right': (24, 0, m * (54 + 14 * q)), 'forearm_left' if m > 0 else 'forearm_right': (-20, 0, 0)}, curl=4, spread=18)  # noqa: E731
        sends_ = hang(1.5, -14, torso=(-24, 0, 0), head=(-10, 0, 0), jaw=54, arm=(-62, 0, 74), forearm=(-10, 0, 0), hand=(-30, 0, 0), twist=-60, curl=-2, spread=22)
        out['shoal'] = clip('shoal', 3800, [(0, P()), (420, stirs(1, 0)), (820, stirs(-1, .5)), (1080, stirs(1, 1)), (1220, sends_), (1700, sends_), (2200, stirs(-1, .6)), (2750, stirs(1, .4)), (3300, stirs(-1, .1)), (3800, P())], shake=[(1200, 1700, 1.8)], breath=.3, blend=120, late=.55, step=25)
        # ---- a flat hand over the floor, and his head on one side: it is there. He calls it with two fingers. Then he has hold of it. LANDS deep; it is out at 2900
        listens = hang(-1.8, 12, torso=(26, 20, 6), head=(-2, -34, -16), jaw=4, arm_right=(-54, 10, -8), forearm_right=(-10, 0, 0), hand_right=(-34, 0, 0), twist_right=86, curl_right=-4, spread_right=18, arm_left=(20, 0, 30), forearm_left=(-50, 0, 0))
        calls_ = dict(listens) | dict(torso=[22, 14, 4], head=[6, -28, -20], jaw=[16], curl_right=[60], hand_right=[-10, 0, 0])
        hauls = hang(-1.9, 16, torso=(30, 0, 0), head=(-20, 0, 0), jaw=10, arm=(-36, 0, 14), forearm=(-22, 0, 0), curl=88)
        up_it = hang(1.9, -18, torso=(-28, 0, 0), head=(-20, 0, 0), jaw=56, arm=(-172, 0, 16), forearm=(-8, 0, 0), curl=60, spread=10)
        over_ = hang(-.6, 16, torso=(18, -14, 0), head=(-14, 14, 0), jaw=30, arm=(-70, 0, 26), forearm=(-14, 0, 0), hand=(-30, 0, 0), curl=8, spread=18, twist=80)
        out['deep'] = clip('deep', 4100, [(0, P()), (480, listens), (1020, listens), (1180, calls_), (1420, listens), (1620, calls_), (1950, hauls), (2700, dict(hauls) | dict(torso=[33, 3, 2])), (2920, up_it), (3250, up_it), (3650, over_), (4100, P())], shake=[(1900, 2760, 2.1), (2900, 3300, 1.8)], breath=.3, blend=120, late=.45, step=25)
        # ---- it has to come up first. LANDS spew
        full = P(at=(0, .3, .8), torso=(-22, 0, 0), head=(-24, 0, 0), jaw=4, arm=(-30, -30, 20), forearm=(-80, 0, 0), curl=30)
        sick = P(at=(0, -.5, -1.0), torso=(8, 0, 0), head=(-10, 0, 0), jaw=56, arm=(10, 0, 40), forearm=(-60, 0, 0), curl=40)
        back = P(at=(0, 0, -.2), torso=(-4, 0, 0), head=(-16, 0, 0), jaw=40, arm=(4, 0, 34), forearm=(-64, 0, 0), curl=40)
        out['spew'] = clip('spew', 1700, [(0, P()), (360, full), (500, full), (590, sick), (690, back), (790, sick), (890, back), (990, sick), (1200, sick), (1700, P())], shake=[(300, 560, 1.4)], breath=.2, blend=70, late=.35, step=25)
        # ---- he holds it all in, both hands over his face; and then he is somebody. LANDS evolve
        holds = lambda q: P(at=(0, -.6 - .5 * q, .4), torso=(9 + 5 * q, 0, 0), head=(22 + 6 * q, 0, 0), jaw=4, arm=(-70, -40, 8), forearm=(-118, 0, 0), curl=34 + 20 * q, foot=(.4, 2, 3, 30, 8))  # noqa: E731
        born = P(at=(0, 1.4, -.4), torso=(-22, 0, 0), head=(-26, 0, 0), jaw=54, arm=(0, 0, 78), forearm=(-34, 0, 0), curl=12, spread=18, twist=-70)
        proud = P(at=(0, .4, 0), torso=(-11, 0, 0), head=(5, 0, 0), jaw=8, arm=(4, 0, 34), forearm=(-64, 0, 0), curl=88)
        out['evolve'] = clip('evolve', 3900, [(0, P()), (440, holds(0)), (1300, holds(.5)), (2180, holds(1)), (2300, born), (2850, born), (3300, proud), (3600, proud), (3900, P())], shake=[(500, 1400, .8), (1400, 2260, 2.0), (2300, 2800, 1.6)], breath=.3, blend=120, late=.45)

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
