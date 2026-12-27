#!/usr/bin/env python3
"""The ones of docs/NPC_SKINS.md that no player skin can hold: the Finger Bearer (reworked from the supplied cursed_spirit.bbmodel: its
pale skin, blue-black bands, red hands and gold; a heavier, lopsided body and a face), and three of the transfigured. (Panda is Minecraft's own.)
Writes models/bb/<name>.bbmodel, textures/entity/<name>.png and animations/<name>/. Run: python3 tools/gen_npc_models.py"""
import math
import random

import gen_curse_models as base
from gen_curse_models import ClipBuilder, Mat, Model, R, RP, eye, ground, merge, osc, teeth_row, write_clips


# ------------------------------------------------------------------ the Finger Bearer
def finger_bearer():
    mats = {
        'skin': Mat('#d9d6cd', blotch='#b3adA8', blotch_amt=0.45, blotch_scale=7, lines='#a293a4', line_count=3, grain=0.035, rim=0.1),
        'meat': Mat('#c9c2bb', blotch='#a08f98', blotch_amt=0.5, blotch_scale=5, lines='#8a6f86', line_count=4, grain=0.04, rim=0.14),
        'hollow': Mat('#8f8489', blotch='#6d5f6b', blotch_amt=0.5, blotch_scale=5, grain=0.05, rim=0.1),
        'bone': Mat('#e8e3d2', blotch='#c3b996', blotch_amt=0.35, blotch_scale=3, rim=0.16),
        'band': Mat('#161c46', blotch='#0b0e26', blotch_amt=0.6, blotch_scale=4, rim=0.1),
        'red': Mat('#8e1a22', blotch='#4e0a14', blotch_amt=0.55, blotch_scale=5, lines='#c23a3a', line_count=2, rim=0.16),
        'wrist': Mat('#b9797a', blotch='#8e2a30', blotch_amt=0.6, blotch_scale=4, rim=0.05),
        'claw': Mat('#1d1318', grain=0.05, highlight='#6a5a62', rim=0.1),
        'gold': Mat('#c39a34', blotch='#7d5a18', blotch_amt=0.45, blotch_scale=3, highlight='#f4dc8c', rim=0.2),
        'cloth': Mat('#17161c', blotch='#0b0a0e', blotch_amt=0.5, blotch_scale=6, holes=0.07, rim=0.05),
        'flesh': Mat('#4a0c1a', blotch='#24040d', blotch_amt=0.5, blotch_scale=4, rim=0.05),
        'tooth': Mat('#e6dcb8', blotch='#a08c58', blotch_amt=0.4, blotch_scale=3, grain=0.04, rim=0.1),
        'sclera': Mat('#f0e4c0', lines='#a02a30', line_count=5, rim=0.12),
        'iris': Mat('#e2b01c', blotch='#96480a', blotch_amt=0.5, shade=False, rim=0.05),
        'pupil': Mat('#060404', grain=0.0, shade=False),
    }
    m, r = Model('finger_bearer', mats), random.Random(20)
    m.bone('root', [0, 0, 0]), m.bone('body', [0, 8, 1], 'root'), m.bone('torso', [0, 9, 1], 'body', rot=(-14, 0, 0))
    m.bone('head', [0, 20, -1.6], 'torso', rot=(10, 0, 0)), m.bone('jaw', [0, 22.6, -2.0], 'head'), m.bone('eye', [0, 27.0, -3.6], 'head')
    m.bone_pair('arm', [6.6, 18.4, 0.4], 'torso', 'torso', rot=(2, 0, 12)), m.bone_pair('forearm', [8, 10.2, 0.4], 'arm_left', 'arm_right', rot=(24, 0, -9))
    m.bone_pair('hand', [8, 3.0, 0.4], 'forearm_left', 'forearm_right', rot=(-10, 0, 0))
    m.bone_pair('leg', [2.6, 8.4, 1.4], 'body', 'body', rot=(-16, -8, 4)), m.bone_pair('shin', [2.9, 4.4, 1.0], 'leg_left', 'leg_right', rot=(26, 0, 0))
    # Hips: gold plates over them, the rag that hangs before and behind.
    m.cube('body', [-3.5, 6.6, -1.3], [3.5, 9.8, 3.2], 'meat'), m.cube('body', [-3.8, 8.7, -1.6], [3.8, 9.6, 3.5], 'gold')
    for s in (-1, 1):
        m.cube('body', [s * 2.0, 6.9, -1.9], [s * 4.1, 9.3, 0.4], 'gold', rot=(0, 0, s * 14)), m.cube('body', [s * 3.4, 6.3, 0.2], [s * 4.2, 8.9, 2.6], 'gold', rot=(0, 0, s * 18))
    m.cube('body', [-0.8, 8.2, -2.1], [0.8, 9.9, -1.4], 'gold'), m.cube('body', [-0.45, 8.6, -2.3], [0.45, 9.5, -2.0], 'red')
    m.cube('body', [-1.7, 1.6, -1.9], [1.7, 8.7, -1.65], 'cloth'), m.cube('body', [-1.2, 0.9, -2.05], [0.3, 7.0, -1.85], 'cloth', rot=(0, 0, 3)), m.cube('body', [-2.2, 1.2, 3.3], [2.2, 8.7, 3.55], 'cloth')
    # A waist too thin for it; the belly drawn in, each muscle of it by itself, none of them level.
    m.cube('torso', [-2.7, 9.0, -1.0], [2.7, 13.2, 2.6], 'hollow')
    for row in range(3):
        for s in (-1, 1):
            y, w = 9.4 + 1.25 * row, 1.55 + 0.18 * row
            m.cube('torso', [s * 0.12, y, -1.75 - 0.22 * row], [s * (0.12 + w), y + 1.1, -0.6], 'skin', rot=(0, 0, s * r.uniform(-9, 5)))
    for s in (-1, 1):
        m.cube('torso', [s * 2.0, 9.2, -0.9], [s * 3.3, 13.4, 2.2], 'meat', rot=(0, 0, s * -9))
    # The cage of the ribs, standing out through the skin; the breast; the notch between, open, something red in it.
    m.cube('torso', [-4.6, 12.7, -2.1], [4.6, 19.0, 3.4], 'meat'), m.cube('torso', [-5.4, 15.4, -1.9], [5.4, 19.6, 3.8], 'skin')
    for s in (-1, 1):
        for i in range(4):
            y = 12.5 + 0.95 * i
            m.cube('torso', [s * 0.9, y, -2.75], [s * (4.4 + 0.2 * i), y + 0.42, -1.9], 'bone', rot=(0, 0, s * (16 - 3 * i))), m.cube('torso', [s * (4.3 + 0.12 * i), y + 0.7, -2.2], [s * (4.85 + 0.12 * i), y + 1.15, 2.8], 'bone', rot=(-12, 0, 0))
        m.cube('torso', [s * 0.35, 15.9, -3.35], [s * 4.7, 18.9, -1.6], 'skin', rot=(0, 0, s * (-6 if s > 0 else -11))), m.cube('torso', [s * 0.5, 18.6, -2.7], [s * 5.4, 19.3, -1.5], 'bone', rot=(0, 0, s * 9))
        m.cube('torso', [s * 1.0, 18.9, -0.9], [s * 5.2, 21.0, 3.2], 'meat', rot=(0, 0, s * -20))
        m.cube('torso', [s * 1.0, 14.4, 3.2], [s * 4.6, 18.9, 4.5], 'skin', rot=(0, s * -10, s * 8))
    m.cube('torso', [-0.5, 13.6, -2.9], [0.5, 18.4, -2.2], 'flesh')
    for i in range(3):
        m.cube('torso', [-0.75, 14.2 + 1.4 * i, -3.05], [0.75, 14.5 + 1.4 * i, -2.6], 'bone', rot=(0, 0, r.uniform(-14, 14)))
    for i in range(9):
        y = 9.4 + 1.25 * i
        m.cube('torso', [-0.5, y, 2.3 + 0.24 * min(i, 7)], [0.5, y + 0.85, 4.0 + 0.27 * min(i, 7)], 'bone', rot=(18, 0, 0))
    # One shoulder is far too big; there is the beginning of another face in it, shut.
    m.cube('torso', [-8.4, 17.0, -2.4], [-3.6, 21.8, 3.0], 'skin', rot=(4, 0, 12)), m.cube('torso', [-7.6, 20.6, -1.6], [-4.4, 22.8, 2.2], 'meat', rot=(0, 12, 8))
    m.cube('torso', [-7.4, 19.6, -2.9], [-6.2, 20.0, -2.2], 'hollow', rot=(0, 0, 14)), m.cube('torso', [-5.6, 19.9, -2.9], [-4.4, 20.3, -2.2], 'hollow', rot=(0, 0, -6)), m.cube('torso', [-7.0, 18.0, -2.85], [-4.6, 18.35, -2.2], 'hollow', rot=(0, 0, 8))
    # The neck: cords. The head: long, narrow, too high.
    m.cube('head', [-1.3, 18.4, -3.0], [1.3, 23.0, 0.0], 'hollow')
    for x, z, t in ((-1.6, -2.6, -7), (1.6, -2.6, 7), (-0.7, -3.4, -3), (0.7, -3.4, 3), (-1.7, -0.8, -5), (1.7, -0.8, 5)):
        m.cube('head', [x - 0.35, 18.2, z - 0.35], [x + 0.35, 23.2, z + 0.35], 'skin', rot=(0, 0, t))
    m.cube('head', [-2.35, 23.4, -4.6], [2.35, 28.6, 0.6], 'skin'), m.cube('head', [-2.0, 28.4, -4.2], [2.0, 30.0, 0.2], 'skin'), m.cube('head', [-1.4, 29.8, -3.5], [1.4, 30.6, -0.5], 'meat')
    for s in (-1, 1):
        # The bands, from the crown down over each eye; the eyes sunk in them, two and two, none level; the bone of the brow and cheek.
        m.cube('head', [s * 0.55, 24.7, -4.95], [s * 2.05, 30.1, -4.15], 'band'), m.cube('head', [s * 0.6, 29.7, -4.3], [s * 1.9, 30.35, -0.6], 'band')
        m.cube('head', [s * 2.2, 25.2, -3.6], [s * 2.55, 28.2, -0.4], 'band')
        m.cube('head', [s * 0.4, 26.2, -5.3], [s * 2.3, 26.65, -4.4], 'skin', rot=(0, 0, s * 16)), m.cube('head', [s * 1.0, 23.5, -5.15], [s * 2.6, 24.8, -3.0], 'skin', rot=(0, 0, s * -14))
        eye(m, 'head', s * 1.3, 25.5 + (0.18 if s > 0 else -0.05), -4.85, 0.95, depth=0.6, protrude=0.25), eye(m, 'head', s * 1.42, 27.5 - (0.3 if s > 0 else 0), -4.8, 0.6, depth=0.5, protrude=0.2)
        m.cube('head', [s * 0.18, 24.2, -5.0], [s * 0.42, 24.9, -4.5], 'hollow')
    eye(m, 'eye', 0, 28.4, -4.35, 0.85, depth=0.6, protrude=0.25)
    # The mouth: no lips; it goes back to the ears.
    m.cube('head', [-2.15, 22.7, -4.8], [2.15, 23.6, -0.9], 'flesh')
    m.cube('jaw', [-2.2, 20.4, -4.9], [2.2, 21.5, -0.9], 'skin'), m.cube('jaw', [-1.9, 21.3, -4.6], [1.9, 21.75, -1.1], 'flesh'), m.cube('jaw', [-1.2, 19.7, -4.7], [1.2, 20.6, -3.0], 'meat')
    m.cube('jaw', [-0.8, 21.6, -5.2], [0.8, 21.95, -1.6], 'red', rot=(6, 0, 0))
    teeth_row(m, 'head', -2.2, 2.2, 23.5, 1.2, -5.05, 0.35, 0.42, True, rng=r), teeth_row(m, 'jaw', -2.2, 2.2, 21.4, 1.15, -5.1, 0.35, 0.42, False, rng=r)
    for s in (-1, 1):
        for i in range(5):
            z = -4.2 + 0.62 * i
            m.cube('head', [s * 2.05, 22.5, z], [s * 2.35, 23.4, z + 0.4], 'tooth'), m.cube('jaw', [s * 2.05, 21.4, z + 0.2], [s * 2.35, 22.2, z + 0.6], 'tooth')
    # The arms: his left long and stringy, the right swollen; from the wrist on they are red.
    for s, side, k in ((1, 'left', 0.0), (-1, 'right', 0.75)):
        a, f, h = 'arm_' + side, 'forearm_' + side, 'hand_' + side
        q = lambda b, lo, hi, mat, rot=None: m.cube(b, [s * lo[0], lo[1], lo[2]], [s * hi[0], hi[1], hi[2]], mat, rot=(rot[0], s * rot[1], s * rot[2]) if rot else None)
        q(a, (6.3 - k, 10.0, -1.0 - k * .5), (9.3 + k, 19.0, 2.0 + k * .5), 'meat'), q(a, (5.6, 15.8, -1.9 - k), (9.9 + k, 20.0, 2.6 + k), 'skin', (0, 0, -8)), q(a, (6.6, 11.4, -2.0 - k), (9.0 + k, 16.0, 0), 'skin', (5, 0, 3)), q(a, (6.4, 11.0, 1.2), (9.2 + k, 15.6, 2.9 + k), 'skin', (-6, 0, 0))
        q(a, (9.0 + k, 11.0, -0.4), (9.35 + k, 17.4, -0.05), 'hollow', (8, 0, 4))
        q(a, (6.9, 9.4, 1.6), (8.9, 11.2, 2.9 + k), 'bone')
        q(f, (6.5 - k * .6, 3.6, -0.8), (9.4 + k, 10.8, 2.0), 'meat'), q(f, (6.2 - k * .6, 6.6, -1.6 - k * .6), (9.7 + k, 10.6, 2.5 + k * .4), 'skin', (0, 0, -3)), q(f, (6.6, 3.0, -1.1), (9.3 + k, 5.6, 1.9), 'wrist'), q(f, (6.3, 2.6, -1.3), (9.5 + k, 3.8, 2.1), 'red'), q(f, (6.1, 5.2, -1.45), (9.8 + k, 5.8, 2.3), 'gold')
        if k:
            for x, y, z in ((9.9, 8.6, 0.2), (6.0, 7.4, -1.8), (9.6, 13.2, 1.4)):
                q(f if y < 11 else a, (x - .7, y - .7, z - .7), (x + .8, y + .9, z + .9), 'meat', (12, 20, 14))
        q(h, (6.2, 0.7, -1.7), (9.7 + k, 3.2, 1.9), 'red'), q(h, (6.6, 2.4, -2.1), (9.3 + k, 3.3, 0.6), 'red', (8, 0, 0))
        for i in range(5 if k else 4):
            x, long = 6.2 + 0.88 * i, (0.0, 0.7, 0.9, 0.5, 0.0)[i]
            q(h, (x, 0.9, -3.9 - long * .5), (x + .74, 1.9, -1.5), 'red', (4, 0, 0)), q(h, (x + .04, 0.3, -6.0 - long), (x + .7, 1.15, -3.6 - long * .5), 'red'), q(h, (x - .03, 0.75, -4.1 - long * .5), (x + .77, 1.75, -3.4 - long * .5), 'wrist'), q(h, (x + .15, 0.0, -7.6 - long), (x + .57, 0.6, -5.8 - long), 'claw')
        q(h, (5.2, 0.6, -2.8), (6.3, 1.7, 0.2), 'red', (0, 24, 0)), q(h, (4.9, 0.3, -4.4), (5.6, 1.0, -2.4), 'claw', (0, 14, 0))
        # Legs: bent, thick above, bone below; the feet red too, long in the toe.
        l, n = 'leg_' + side, 'shin_' + side
        q(l, (1.0, 4.0, -0.8), (4.6, 9.4, 3.0), 'meat'), q(l, (0.8, 5.4, -1.7), (4.4, 9.2, 0.6), 'skin', (4, 0, -4)), q(l, (3.5, 4.8, -0.6), (5.0, 9.0, 2.6), 'skin', (0, 0, 6)), q(l, (1.7, 3.6, -1.9), (3.9, 5.4, -0.2), 'bone')
        q(n, (1.6, 0.6, -0.4), (4.2, 5.0, 2.4), 'meat'), q(n, (2.1, 0.8, -1.0), (3.6, 4.4, 0.2), 'bone'), q(n, (1.5, 2.0, 1.6), (4.3, 4.6, 3.1), 'skin')
        q(n, (1.3, -0.5, -1.4), (4.5, 1.0, 2.6), 'red')
        for i in range(3):
            q(n, (1.3 + 1.1 * i, -0.5, -3.6), (2.25 + 1.1 * i, 0.5, -1.2), 'red'), q(n, (1.5 + 1.1 * i, -0.5, -4.5), (2.05 + 1.1 * i, 0.0, -3.5), 'claw')
    ground(m)
    m.write()


REST = {'body': RP([0, 0, 0], [0, 0, 0]), 'torso': R(0), 'jaw': R(3), 'head': R(0), 'eye': R(0), 'arm_left': R(0), 'arm_right': R(0), 'forearm_left': R(0), 'forearm_right': R(0),
        'hand_left': R(0), 'hand_right': R(0), 'leg_left': R(0), 'leg_right': R(0), 'shin_left': R(0), 'shin_right': R(0)}


def pose(ease='EASE_IN_OUT', **k):
    d = merge(REST, {b: v if isinstance(v, dict) else R(*v) for b, v in k.items()})
    return {b: dict(v, ease=ease) for b, v in d.items()}


def bearer_clips():
    """What he does in "The King Takes Over" (KingTakesOverScene)."""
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


# ------------------------------------------------------------------ a body that walks, for the rest
def human_bones(m, hip, shoulder, head, arm_x, leg_x, lean=0):
    m.bone('root', [0, 0, 0]), m.bone('body', [0, hip, 0], 'root'), m.bone('torso', [0, hip, 0], 'body', rot=(-lean, 0, 0))
    m.bone('head', head, 'torso', rot=(lean, 0, 0)), m.bone('jaw', [head[0], head[1] + 1, head[2] - 1], 'head')
    m.bone_pair('arm', [arm_x, shoulder, 0], 'torso', 'torso'), m.bone_pair('leg', [leg_x, hip, 0], 'body', 'body')


def human_clips(sway, swing, ms, jaw=0.0, twitch=0.0):
    """Standing about, and going somewhere."""
    s = lambda p, k=1.0, o=0.0: math.sin(2 * math.pi * (k * p + o))
    idle = osc(ClipBuilder(3600, loop=True, blendIn=300), lambda p: {
        'body': RP([0, 0, sway * 0.4 * s(p)], [0, 0, 0]), 'torso': R(1.5 * s(p, 1, 0.1), sway * 0.5 * s(p), 0), 'head': R(2 * s(p, 1, 0.3), sway * s(p, 1, 0.2) + twitch * s(p, 5), sway * 0.6 * s(p, 2) + twitch * s(p, 7)),
        'jaw': R(jaw + jaw * 0.6 * s(p, 2)), 'arm_left': R(3 * s(p, 1, 0.2), 0, 2 + 1.5 * s(p)), 'arm_right': R(-3 * s(p, 1, 0.3), 0, -2 - 1.5 * s(p, 1, 0.1)), 'leg_left': R(0), 'leg_right': R(0)}, 3600, 24).done()
    walk = osc(ClipBuilder(ms, loop=True, blendIn=200), lambda p: {
        'body': RP([0, 4 * s(p), sway * s(p)], [0, 0.5 * abs(s(p, 1, 0.25)), 0]), 'torso': R(4, -6 * s(p), -sway * 0.7 * s(p)), 'head': R(-3 + 2 * s(p, 2), 3 * s(p), twitch * s(p, 3)), 'jaw': R(jaw + jaw * 0.6 * s(p, 2)),
        'arm_left': R(swing * s(p), 0, 3), 'arm_right': R(-swing * s(p), 0, -3), 'leg_left': R(-swing * s(p)), 'leg_right': R(swing * s(p))}, ms, 16).done()
    return {'idle': idle, 'walk': walk}


CLAY = dict(blotch_scale=6, blotch_amt=0.55, grain=0.05, rim=0.1)


def husk(name, skin, dark, cloth, build):
    """One of the transfigured: something kneaded, like clay, into nearly a person, with what it had on still on it."""
    mats = {'skin': Mat(skin, blotch=dark, lines=dark, line_count=4, **CLAY), 'fold': Mat(dark, blotch=skin, **CLAY), 'cloth': Mat(cloth, blotch='#1c1c22', blotch_amt=0.35, blotch_scale=6, holes=0.05, rim=0.08), 'hair': Mat('#2a2424', blotch='#151112', blotch_amt=0.5, holes=0.1),
            'flesh': Mat('#3c1a2c', blotch='#1c0a14', blotch_amt=0.5, rim=0.05), 'tooth': Mat('#d9cfb2', blotch='#94855c', blotch_amt=0.4, rim=0.1), 'sclera': Mat('#eee8d8', rim=0.1), 'iris': Mat('#3c4a5c', shade=False, rim=0.0), 'pupil': Mat('#060505', grain=0.0, shade=False)}
    m, r = Model(name, mats), random.Random(name)

    def lumps(bone, lo, hi, n, size):
        for _ in range(n):
            c, w = [r.uniform(lo[i], hi[i]) for i in range(3)], r.uniform(size * 0.5, size)
            m.cube(bone, [c[0] - w, c[1] - w * 0.8, c[2] - w], [c[0] + w, c[1] + w * 0.8, c[2] + w], r.choice(['skin', 'skin', 'fold']), rot=[r.uniform(-30, 30) for _ in range(3)])

    def face(bone, x, y, z, k, tilt):
        """Eyes nowhere near level, a mouth pulled long."""
        eye(m, bone, x - 1.7 * k, y + 1.4 * k + tilt, z, 1.7 * k, depth=0.8, protrude=0.25), eye(m, bone, x + 1.5 * k, y + 0.7 * k - tilt, z, 1.1 * k, depth=0.8, protrude=0.25)
        m.cube(bone, [x - 1.3 * k, y - 2.8 * k, z - 0.15], [x + 1.0 * k, y - 0.6 * k, z + 0.6], 'flesh', rot=(0, 0, 14 * tilt))
        teeth_row(m, bone, x - 1.2 * k, x + 0.9 * k, y - 0.7 * k, 0.7 * k, z - 0.3, 0.3, 0.5, True, rng=r)
    build(m, lumps, face)
    ground(m), m.write()


def tall(m, lumps, face):
    """Drawn out like dough: legs and neck too long, one arm to the ground and thick as a trunk, the other hardly there."""
    human_bones(m, 17, 29, [1, 31, -2], 4.6, 2, lean=12)
    m.cube('body', [-3.4, 15, -2], [3.4, 19, 2.4], 'cloth'), m.cube('torso', [-3, 18, -1.8], [3, 24, 2.2], 'skin'), m.cube('torso', [-4.6, 23, -2.4], [4.4, 30, 2.8], 'cloth'), lumps('torso', (-4, 24, 0), (4, 30, 3), 7, 1.7)
    m.cube('head', [-0.2, 29, -3], [2.2, 37, -0.8], 'skin', rot=(8, 0, -8)), m.cube('head', [-2.4, 35.6, -5.4], [4.0, 42.4, 0.6], 'skin', rot=(0, 0, -12)), m.cube('head', [-2.6, 41, -4.8], [3.4, 43.6, 1], 'hair', rot=(0, 0, -12)), face('head', 0.9, 38.8, -5.7, 1.0, 0.5), lumps('head', (1, 36, -2), (4, 41, 0), 4, 1.2)
    m.cube('arm_left', [4.2, 12, -2], [8.6, 30, 2.6], 'skin'), m.cube('arm_left', [3.8, 2, -2.8], [9.8, 13.6, 3.2], 'skin'), lumps('arm_left', (4.6, 4, -2), (9, 26, 2.6), 12, 1.9)
    for i in range(4):
        m.cube('arm_left', [3.8 + 1.6 * i, 0, -5.4], [5.0 + 1.6 * i, 3, -1.6], 'skin', rot=(10, 0, 0))
    m.cube('arm_right', [-6.2, 20, -0.9], [-4.6, 29.6, 0.9], 'skin'), m.cube('arm_right', [-6.0, 16.4, -2.4], [-4.8, 20.4, 0.2], 'fold', rot=(-24, 0, 0))
    m.pair('leg_left', 'leg_right', [0.7, 0.8, -1.5], [3.3, 17, 1.6], 'cloth'), m.pair('leg_left', 'leg_right', [0.5, 0, -3.8], [3.5, 1.6, 1.8], 'fold')


def crooked(m, lumps, face):
    """Folded over: a hump where the back was, the head hung from it upside down on its side, a third arm out of the hump."""
    human_bones(m, 10, 17, [-1, 16, -6], 5.6, 2.8, lean=34)
    m.cube('body', [-4.4, 7.6, -2.6], [4.4, 12, 3], 'cloth'), m.cube('torso', [-5, 10.6, -3], [5, 18.6, 4], 'cloth'), m.cube('torso', [-4.6, 16.6, -2.4], [5.6, 23, 5], 'skin', rot=(0, 0, 9)), lumps('torso', (-4, 16, 0), (5, 23, 5), 12, 2.2)
    m.cube('head', [-2.4, 13.4, -7.4], [0.6, 17.4, -1], 'skin'), m.cube('head', [-4.8, 9.6, -11.6], [2.4, 16, -5.6], 'skin', rot=(0, 0, 26)), m.cube('head', [-5.2, 8.6, -10.8], [2.2, 10.6, -5.2], 'hair', rot=(0, 0, 26)), face('head', -1.2, 13.2, -11.9, 1.1, -0.7)
    m.cube('torso', [2.2, 21, 1], [4.4, 30, 3.2], 'skin', rot=(24, 0, -22)), m.cube('torso', [5.0, 28.4, -5.6], [6.8, 30.2, 1.6], 'skin', rot=(16, 10, 0)), m.cube('torso', [4.8, 27.2, -7.6], [7.0, 29.4, -5.4], 'fold')
    m.pair('arm_left', 'arm_right', [4.8, 8.4, -1.8], [8.0, 18, 1.8], 'cloth'), m.pair('arm_left', 'arm_right', [4.6, 0, -2.4], [8.4, 9, 2], 'skin'), m.pair('arm_left', 'arm_right', [4.8, 0, -4.6], [8.2, 1.8, -2], 'fold'), lumps('arm_right', (-8, 2, -2), (-5, 14, 2), 5, 1.4)
    m.pair('leg_left', 'leg_right', [1.0, 0.8, -1.8], [4.6, 10, 2], 'cloth'), m.pair('leg_left', 'leg_right', [0.9, 0, -3.6], [4.8, 1.8, 2.2], 'skin')


def round_one(m, lumps, face):
    """Two of them pressed into one: a ball on short legs, a face on the front, another coming up out of the shoulder; small arms."""
    human_bones(m, 5, 13, [3.4, 17, 0], 8.4, 4)
    m.cube('body', [-7, 3.4, -5.4], [7, 8, 5.6], 'cloth'), m.cube('torso', [-8.6, 6.4, -6.8], [8.6, 16, 6.8], 'skin'), m.cube('torso', [-7, 15.4, -5.4], [7, 18.4, 5.6], 'skin'), m.cube('torso', [-9.2, 8, -5], [9.2, 14.4, 5.2], 'skin'), m.cube('torso', [-8.9, 6.2, -7.0], [8.9, 8.8, 7.0], 'cloth')
    lumps('torso', (-7, 8, 5), (7, 18, 7), 12, 2.4), face('torso', -1.6, 12.8, -7.2, 1.9, 0.8), lumps('torso', (4, 9, -6), (8, 15, -4), 4, 1.8)
    m.cube('head', [0.8, 16.6, -2.8], [6.4, 22.4, 2.8], 'skin', rot=(0, -14, -20)), m.cube('head', [1.4, 21.4, -2.6], [7.4, 23.8, 3], 'hair', rot=(0, -14, -20)), face('head', 3.9, 19.6, -3.3, 0.9, -0.5)
    m.pair('arm_left', 'arm_right', [8.2, 5.4, -1.6], [10.8, 13.6, 1.6], 'skin'), m.pair('arm_left', 'arm_right', [8.0, 3.6, -2.4], [11.0, 6, 1.8], 'fold')
    m.pair('leg_left', 'leg_right', [1.4, 0, -2.6], [6.4, 6, 2.8], 'cloth'), m.pair('leg_left', 'leg_right', [1.2, 0, -4.6], [6.6, 2, 3], 'fold')


if __name__ == '__main__':
    special = lambda clips: {n: dict(c, priority='SPECIAL') for n, c in clips.items()}
    base.DENSITY = 6
    finger_bearer(), write_clips('finger_bearer', special(bearer_clips()))
    base.DENSITY = 3
    for name, look, build, moves in (('transfigured_tall', ('#a59aa6', '#6e5f74', '#3a4458'), tall, (7, 20, 1700, 9, 5)), ('transfigured_crooked', ('#b3a08f', '#77604f', '#5a3a34'), crooked, (5, 24, 1100, 12, 8)), ('transfigured_round', ('#9aa596', '#5f7060', '#58563e'), round_one, (8, 30, 900, 10, 4))):
        husk(name, *look, build), write_clips(name, special(human_clips(*moves)))
