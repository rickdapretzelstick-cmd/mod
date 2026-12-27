#!/usr/bin/env python3
"""The curse of the detention centre in "The King Takes Over" (sanctum/KingTakesOver.java): a heap of a body dragging itself on its
arms, a mouth across its belly, irons on its wrists, and for a head a cage of bent bars with one eye shut up in it. Our own.
Writes models/bb/cell_giant.bbmodel, its texture and its clips. Run: python3 tools/gen_cell_giant.py"""
import math
import random

from gen_curse_models import ClipBuilder, Mat, Model, P, R, RP, eye, ground, merge, osc, teeth_row, write_clips


def model():
    mats = {
        'skin': Mat('#6d7468', blotch='#3c4440', blotch_amt=0.6, blotch_scale=3, lines='#2a1c26', line_count=5),
        'pale': Mat('#97988a', blotch='#5b6058', blotch_amt=0.5, blotch_scale=2, lines='#5a2a3c', line_count=6),
        'dark': Mat('#3a4040', blotch='#1f2426', blotch_amt=0.5),
        'iron': Mat('#4a4744', blotch='#7a4a2c', blotch_amt=0.45, blotch_scale=2, highlight='#8a867e', rim=0.12),
        'flesh': Mat('#4c0d1c', blotch='#26040e', blotch_amt=0.5, rim=0.05),
        'tooth': Mat('#ddd2ac', blotch='#8f7f56', blotch_amt=0.35, grain=0.04, rim=0.08),
        'claw': Mat('#1c1a1c', grain=0.05, highlight='#565058', rim=0.1),
        'sclera': Mat('#efe6c6', lines='#a02a30', line_count=6, rim=0.1),
        'iris': Mat('#e8a020', blotch='#8a3a08', blotch_amt=0.4, shade=False, rim=0.05),
        'pupil': Mat('#060404', grain=0.0, shade=False),
    }
    m = Model('cell_giant', mats)
    m.bone('root', [0, 0, 0])
    m.bone('body', [0, 8, 1], 'root')
    m.bone('torso', [0, 9, 1], 'body', rot=(-16, 0, 0))
    m.bone('jaw', [0, 9.6, -3.6], 'torso')
    m.bone('head', [0, 20, -2.4], 'torso', rot=(10, 0, 0))
    m.bone('eye', [0, 22.6, -4.6], 'head')
    m.bone_pair('arm', [6.6, 18.6, 0], 'torso', 'torso', rot=(2, 0, 14))
    m.bone_pair('forearm', [8, 10.2, 0], 'arm_left', 'arm_right', rot=(26, 0, -10))
    m.bone_pair('hand', [8, 2.6, 0], 'forearm_left', 'forearm_right', rot=(-10, 0, 0))
    m.bone_pair('leg', [3, 8, 1.5], 'body', 'body', rot=(-18, -8, 4))
    m.bone_pair('shin', [3.2, 4, 1.2], 'leg_left', 'leg_right', rot=(26, 0, 0))
    r = random.Random(3)
    # A heap: hips, belly, the slab of the back, rolls of it, and lumps that are nothing in particular.
    m.cube('body', [-4.8, 5.8, -1.6], [4.8, 10.4, 4.6], 'dark')
    m.cube('torso', [-5.6, 8.6, -3.2], [5.6, 14.2, 5.0], 'pale'), m.cube('torso', [-6.6, 13.4, -3.6], [6.6, 20.2, 4.6], 'skin'), m.cube('torso', [-5.2, 19.4, -2.6], [5.2, 21.8, 4.0], 'dark')
    m.cube('torso', [-5.9, 11.2, -2.0], [5.9, 12.0, 5.3], 'skin'), m.cube('torso', [-6.8, 16.6, -2.6], [6.8, 17.3, 4.9], 'dark')
    for _ in range(16):
        x, y, w = r.uniform(-5.6, 4.2), r.uniform(12, 20), r.uniform(1.0, 2.4)
        m.cube('torso', [x, y, 4.2], [x + w, y + w * 0.8, 4.8 + r.uniform(0.4, 1.4)], r.choice(['pale', 'skin', 'dark']))
    # Across the belly: a mouth.
    m.cube('torso', [-4.6, 10.0, -3.75], [4.6, 13.2, -3.0], 'flesh')
    m.cube('jaw', [-4.9, 7.4, -4.6], [4.9, 9.9, -1.4], 'pale'), m.cube('jaw', [-4.3, 9.4, -4.2], [4.3, 10.05, -1.8], 'flesh')
    m.cube('torso', [-4.9, 13.0, -4.5], [4.9, 14.2, -2.6], 'pale')
    teeth_row(m, 'torso', -4.6, 4.6, 13.1, 1.7, -4.5, 0.6, 0.95, True, rng=r), teeth_row(m, 'jaw', -4.6, 4.6, 9.8, 1.6, -4.6, 0.6, 0.95, False, rng=r)
    # The cage; what is in it.
    m.cube('head', [-3.4, 19.4, -5.6], [3.4, 20.4, 1.0], 'iron'), m.cube('head', [-3.4, 25.6, -5.6], [3.4, 26.5, 1.0], 'iron'), m.cube('head', [-2.2, 26.5, -4.4], [2.2, 27.1, -0.4], 'iron')
    for i in range(6):
        x = -3.2 + 1.28 * i
        bend = (0, 0, r.uniform(-7, 7)) if i not in (2, 3) else (0, 0, -16 if i == 2 else 16)
        m.cube('head', [x - 0.24, 20.2, -5.5], [x + 0.24, 25.8, -5.0], 'iron', rot=bend)
        m.cube('head', [x - 0.24, 20.2, 0.3], [x + 0.24, 25.8, 0.8], 'iron')
        for s in (-1, 1):
            z = -4.4 + 0.96 * i
            m.cube('head', [s * 3.1 - 0.24, 20.2, z - 0.24], [s * 3.1 + 0.24, 25.8, z + 0.24], 'iron', rot=(r.uniform(-6, 6), 0, 0))
    m.cube('head', [-1.8, 19.8, -2.6], [1.8, 21.2, 0], 'flesh')
    eye(m, 'eye', 0, 23.0, -4.4, 3.6, depth=3.6, protrude=0.5)
    for a in range(7):
        t = a / 7 * 2 * math.pi
        m.cube('eye', [1.5 * math.cos(t) - 0.2, 23.0 + 1.5 * math.sin(t) - 0.2, -1.2], [1.5 * math.cos(t) + 0.2, 23.0 + 1.5 * math.sin(t) + 0.2, 0.9], 'flesh')
    # Arms as long as it is tall; irons on them, a few links still hanging; hands like shovels.
    m.pair('arm_left', 'arm_right', [5.6, 9.6, -2.0], [10.0, 20.2, 2.2], 'skin'), m.pair('arm_left', 'arm_right', [5.2, 17.6, -2.5], [10.5, 21.0, 2.7], 'pale')
    m.pair('forearm_left', 'forearm_right', [5.9, 2.4, -2.0], [10.3, 10.8, 2.2], 'pale'), m.pair('forearm_left', 'forearm_right', [5.5, 3.2, -2.4], [10.7, 5.4, 2.6], 'iron')
    for i in range(4):
        m.pair('forearm_left', 'forearm_right', [10.6, 3.4 - 1.1 * i, -0.3], [11.1, 4.7 - 1.1 * i, 0.5] if i % 2 else [11.0, 4.7 - 1.1 * i, 0.3], 'iron')
    m.pair('hand_left', 'hand_right', [5.7, 0.2, -2.6], [10.5, 3.0, 2.2], 'skin')
    for i in range(4):
        m.pair('hand_left', 'hand_right', [5.7 + 1.25 * i, 0.0, -5.0], [6.7 + 1.25 * i, 1.7, -2.4], 'skin'), m.pair('hand_left', 'hand_right', [5.85 + 1.25 * i, 0.0, -6.4], [6.55 + 1.25 * i, 0.9, -4.9], 'claw')
    m.pair('leg_left', 'leg_right', [0.9, 3.4, -1.0], [5.3, 9.0, 3.6], 'skin'), m.pair('shin_left', 'shin_right', [1.3, 0.4, -0.8], [5.0, 4.8, 3.0], 'dark'), m.pair('shin_left', 'shin_right', [1.1, -0.4, -2.4], [5.2, 1.4, 2.8], 'skin')
    ground(m)
    m.write()


REST = {'body': RP([0, 0, 0], [0, 0, 0]), 'torso': R(0), 'jaw': R(3), 'head': R(0), 'eye': R(0), 'arm_left': R(0), 'arm_right': R(0), 'forearm_left': R(0), 'forearm_right': R(0),
        'hand_left': R(0), 'hand_right': R(0), 'leg_left': R(0), 'leg_right': R(0), 'shin_left': R(0), 'shin_right': R(0)}


def pose(ease='EASE_IN_OUT', **k):
    d = merge(REST, {b: v if isinstance(v, dict) else R(*v) for b, v in k.items()})
    return {b: dict(v, ease=ease) for b, v in d.items()}


def clips():
    out = {}

    def gait(reach, lift, ms, drop):
        def at(ph):
            s, c = math.sin(2 * math.pi * ph), math.cos(2 * math.pi * ph)
            up, down = max(0, c), max(0, -c)
            return pose('LINEAR', body=RP([4 + 2 * abs(s), 3 * s, 3 * s], [0.8 * s, -drop * abs(c) + 0.4, 0]), torso=(3 + 3 * abs(c), 4 * s, -3 * s), head=(-4 - 3 * abs(c), -4 * s, 4 * s), jaw=(6 + 6 * abs(s), 0, 0),
                        arm_left=(-reach * s, 0, 6 * up), forearm_left=(-lift * up, 0, 0), hand_left=(lift * 0.6 * up, 0, 0), arm_right=(reach * s, 0, -6 * down), forearm_right=(-lift * down, 0, 0), hand_right=(lift * 0.6 * down, 0, 0),
                        leg_left=(reach * 0.8 * s, 0, 0), leg_right=(-reach * 0.8 * s, 0, 0), shin_left=(10 * down, 0, 0), shin_right=(10 * up, 0, 0), eye=(0, 14 * math.sin(4 * math.pi * ph), 0))
        return osc(ClipBuilder(ms, loop=True, blendIn=220), at, ms, 12).done()
    out['walk'] = gait(24, 26, 2000, 0.8)
    out['charge'] = gait(46, 60, 640, 1.8)
    out['idle'] = osc(ClipBuilder(3000, loop=True, blendIn=300), lambda ph: pose('LINEAR', torso=(2.5 * math.sin(2 * math.pi * ph), 0, 0), jaw=(5 + 4 * math.sin(2 * math.pi * ph), 0, 0), head=(-2 * math.sin(2 * math.pi * ph), 6 * math.sin(2 * math.pi * ph), 0),
                                                                                arm_left=(0, 0, 2 * math.sin(2 * math.pi * ph)), arm_right=(0, 0, -2 * math.sin(2 * math.pi * ph)), eye=(4 * math.cos(4 * math.pi * ph), 12 * math.sin(2 * math.pi * ph), 0)), 3000, 10).done()
    # Both fists up to the ceiling, the belly wide open.
    up = dict(body=RP([-10, 0, 0], [0, 0.6, 1.5]), torso=(-14, 0, 0), jaw=(34, 0, 0), head=(8, 0, 0), arm_left=(-150, 0, 14), arm_right=(-150, 0, -14), forearm_left=(-30, 0, 0), forearm_right=(-30, 0, 0))
    out['rear'] = ClipBuilder(3000, hold=True, blendIn=200).at(0, pose()).at(500, pose(torso=(10, 0, 0), arm_left=(16, 0, 0), arm_right=(16, 0, 0))).at(1300, pose('EASE_OUT', **up)).at(3000, pose(**dict(up, torso=(-17, 3, 2), jaw=(40, 0, 0)))).done()
    # Down again; it looks, its head on one side; and backs off, not sure what of.
    out['doubt'] = ClipBuilder(3600, hold=True, blendIn=400).at(0, pose(**up)).at(1000, pose(torso=(6, 0, 0), head=(-4, 0, 16))).at(2200, pose(torso=(-6, 0, 0), head=(4, 0, -14), body=RP([-4, 0, 0], [0, 0, 1]), jaw=(1, 0, 0))).at(3600, pose(torso=(8, 0, 0), jaw=(26, 0, 0), arm_left=(12, 0, 6), arm_right=(12, 0, -6))).done()
    wind = dict(body=RP([0, -24, 0], [0, 0, 0]), torso=(-4, -34, 0), jaw=(30, 0, 0), arm_right=(-70, 0, -70), forearm_right=(-40, 0, 0), arm_left=(-20, 0, 8))
    past = dict(body=RP([14, 30, 0], [0, -1, -2]), torso=(16, 42, 0), jaw=(36, 0, 0), arm_right=(-74, 50, -10), forearm_right=(-4, 0, 0), arm_left=(30, 0, 20), head=(-14, -30, 0))
    out['swipe'] = ClipBuilder(1600, hold=True, blendIn=80).at(0, pose(**wind)).at(140, pose('EASE_IN', **past)).at(500, pose('EASE_OUT', **dict(past, torso=(20, 48, 0)))).at(1600, pose(**dict(past, torso=(18, 44, 0)))).done()
    fold = dict(body=RP([30, 0, 0], [0, 0, 4]), torso=(36, 0, 0), jaw=(48, 0, 0), head=(26, 0, 0), arm_left=(-80, 0, 20), arm_right=(-80, 0, -20), forearm_left=(-10, 0, 0), forearm_right=(-10, 0, 0), leg_left=(-70, 0, 10), leg_right=(-70, 0, -10))
    lie = dict(body=RP([-74, 0, 6], [0, -3.6, 0]), torso=(-8, 0, 0), jaw=(20, 0, 0), head=(-20, 0, 14), arm_left=(-20, 0, 74), arm_right=(-6, 0, -60), leg_left=(40, 0, 10), leg_right=(28, 0, -14))
    out['flung'] = ClipBuilder(4000, hold=True, blendIn=20).at(0, pose(**fold)).at(700, pose('LINEAR', **dict(fold, torso=(42, 0, 0)))).at(1050, pose('EASE_IN', **lie)).at(1250, pose(**dict(lie, body=RP([-70, 0, 6], [0, -2.8, 0])))).at(1450, pose('EASE_IN', **lie)).at(4000, pose(**lie)).done()
    get = dict(body=RP([10, 0, 8], [0, -2, 0]), torso=(26, 0, 6), jaw=(14, 0, 0), head=(-10, 0, 10), arm_left=(-26, 0, 10), arm_right=(-10, 0, -6), forearm_left=(-20, 0, 0), leg_left=(-20, 0, 0), leg_right=(10, 0, 0))
    stand = dict(torso=(4, 0, 4), jaw=(30, 0, 0), head=(-4, 0, -10), arm_left=(6, 0, 8), arm_right=(6, 0, -10))
    out['rise'] = ClipBuilder(4000, hold=True, blendIn=60).at(0, pose(**lie)).at(1100, pose(**dict(get, torso=(34, 0, 10)))).at(2000, pose(**get)).at(3000, pose(**stand)).at(4000, pose(**dict(stand, torso=(-8, 0, 0), jaw=(46, 0, 0), arm_left=(-20, 0, 26), arm_right=(-20, 0, -26)))).done()
    return out


if __name__ == '__main__':
    model()
    write_clips('cell_giant', {n: dict(c, priority='SPECIAL') for n, c in clips().items()})
