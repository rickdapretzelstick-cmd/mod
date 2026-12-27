#!/usr/bin/env python3
"""
The curses of the Hush (docs/THE_HUSH.md): model, painted texture and clips, with the machinery of gen_curse_models.py.

    python3 tools/gen_hush_curses.py [preview_dir]

The Murmur: stooped, ash grey, arms too long for it. It keeps two small hands of its own over its eyes and hunts by ear.
They come away once it knows where one is. Clips are named after what it does (hush/Murmur.Doing) and timed to its ticks.
"""
import os
import random
import subprocess
import sys

import bb_pose_preview as preview
from gen_curse_models import (ASSETS, HERE, ClipBuilder, Mat, Model, P, R, RP, ground, merge, osc, sin, teeth_row, write_clips)

# Ticks, as in Murmur.java.
WINDUP, LUNGE, RECOVER = 16, 8, 26


def lowest(name, bones):
    """How low the model's lowest corner is in a pose, in pixels over the ground."""
    A = os.path.normpath(ASSETS)
    if name not in MODELS:
        MODELS[name] = preview.Model(A + '/models/bb/%s.bbmodel' % name, A + '/textures/entity/%s.png' % name)
    return min(p[1] for pts, _ in MODELS[name].quads(bones) for p in pts)


MODELS = {}


def stand(name, clip, steps=None):
    """Sets a clip's hips so that whatever is lowest in each key is just on the ground."""
    d = {'keys': [{'t': t, 'bones': b} for t, b in clip['keys']]}
    for t, b in clip['keys']:
        at = preview.sample(d, t)
        pos = list(at.get('body', {}).get('pos', [0, 0, 0]))
        pos[1] -= lowest(name, at)
        b['body'] = {**b.get('body', {}), 'pos': pos}
    return clip


def rest(name, pose, limbs, side='left'):
    """
    Lays limbs on the ground, the hips staying where the pose has them. limbs: [(upper, lower, end, upper angles, lower
    angles, y, z, toward)]: of all the ways to have no part of a limb under the floor and its middle and end on it, the
    one that reaches furthest (toward -1: to the front, 1: to the back).
    """
    model = preview.Model(os.path.normpath(ASSETS) + '/models/bb/%s.bbmodel' % name, os.path.normpath(ASSETS) + '/textures/entity/%s.png' % name)
    at = {}

    def find(g):
        at[g['name']] = g
        for c in g['children']:
            find(c)

    for g in model.roots:
        find(g)
    model.colour = lambda f: 0
    every = {n: g['cubes'] for n, g in at.items()}
    out = dict(pose)
    for up, low, end, ups, lows, y, z, toward in limbs:
        names = [n + '_' + side for n in (up, low, end)]
        for n, g in at.items():
            g['cubes'] = every[n] if n in names[1:] else []
        best = None
        for a in ups:
            for b in lows:
                for e in range(-60, 61, 15):
                    q = {**pose, names[0]: R(a, y, z), names[1]: R(b), names[2]: R(e)}
                    pts = [p for w, _ in model.quads(q) for p in w]
                    under = min(p[1] for p in pts)
                    cost = abs(under) * 6 + sum(p[1] for p in pts) / len(pts) * 3 + toward * -0.15 * sum(p[2] for p in pts) / len(pts)
                    if best is None or cost < best[0]:
                        best = (cost, a, b, e)
        _, a, b, e = best
        for s, sd in ((1, 'left'), (-1, 'right')):
            out[up + '_' + sd], out[low + '_' + sd], out[end + '_' + sd] = R(a, s * y, s * z), R(b), R(e)
    return out


def murmur():
    mats = {
        'skin': Mat('#8f9092', blotch='#5d5f63', blotch_amt=0.6, blotch_scale=4, lines='#45474b', line_count=4, grain=0.06),
        'dark': Mat('#5c5e62', blotch='#3a3c40', blotch_amt=0.55, blotch_scale=3, lines='#2a2b2e', line_count=3),
        'pale': Mat('#b9b8b2', blotch='#8c8b86', blotch_amt=0.4, blotch_scale=3, lines='#6b6964', line_count=3),
        'ribs': Mat('#77797c', bands='#3e4044', grain=0.05),
        'ear': Mat('#7d7a7a', blotch='#4d4444', blotch_amt=0.6, blotch_scale=3, lines='#3b3030', line_count=6),
        'inner': Mat('#2a1a1c', blotch='#120a0b', blotch_amt=0.5, rim=0.05),
        'tooth': Mat('#dcd6c4', grain=0.05, rim=0.1),
        'claw': Mat('#1d1d20', grain=0.05, highlight='#6a6a70', rim=0.1),
        'socket': Mat('#0a0a0c', grain=0.0, shade=False, rim=0.0),
        'glow': Mat('#f4f6ee', grain=0.0, shade=False, highlight='#ffffff', rim=0.0),
    }
    m = Model('murmur', mats)
    # (At rest a minus about x leans forward: Blockbench's own sign, the opposite of a clip's.)
    m.bone('root', [0, 0, 0])
    m.bone('body', [0, 13, 2], 'root')
    m.bone('chest', [0, 15, 2], 'body', rot=(-34, 0, 0))
    m.bone('neck', [0, 26, 2], 'chest', rot=(-14, 0, 0))
    m.bone('head', [0, 29, 1], 'neck', rot=(34, 0, 0))
    m.bone('jaw', [0, 30.2, 1.5], 'head')
    m.bone_pair('ear', [4.2, 34.5, 1.5], 'head', 'head', rot=(0, 0, 0))
    m.bone_pair('lid', [4.4, 32.2, -1.0], 'head', 'head')
    m.bone_pair('arm', [6.2, 25, 2], 'chest', 'chest', rot=(40, 0, 6))
    m.bone_pair('forearm', [6.8, 14.5, 2], 'arm_left', 'arm_right', rot=(14, 0, -3))
    m.bone_pair('hand', [6.8, 3.5, 2], 'forearm_left', 'forearm_right', rot=(-16, 0, 0))
    m.bone_pair('thigh', [2.7, 13, 2], 'body', 'body', rot=(24, 0, 4))
    m.bone_pair('shin', [2.7, 7, 2], 'thigh_left', 'thigh_right', rot=(-42, 0, 0))
    m.bone_pair('foot', [2.7, 1, 2], 'shin_left', 'shin_right', rot=(18, 0, 0))

    # Hips, a thin waist, a cage of ribs, a row of knuckles down its back.
    m.cube('body', [-3.4, 11, -0.2], [3.4, 15, 4.2], 'dark')
    m.cube('chest', [-2.6, 14.5, 0.2], [2.6, 18.5, 3.8], 'skin')
    m.cube('chest', [-4.6, 18, -1.4], [4.6, 25.5, 4.6], 'ribs')
    m.cube('chest', [-5.6, 23.2, -0.8], [5.6, 26.4, 4.4], 'skin')
    for i, y in enumerate((15.5, 18, 20.5, 23, 25.2)):
        m.cube('chest', [-0.9, y, 4.2 if i else 3.6], [0.9, y + 1.5, 5.7 if i else 4.9], 'pale')
    m.cube('neck', [-1.7, 25, 0.4], [1.7, 30, 3.6], 'dark')
    # A long smooth head, all brow; the mouth low, wide and mostly shut.
    m.cube('head', [-3.8, 30, -3.4], [3.8, 37, 4.2], 'skin')
    m.cube('head', [-3.2, 36.6, -2.4], [3.2, 38, 3.4], 'skin')
    m.cube('head', [-3.0, 30.6, 4.0], [3.0, 36, 5.2], 'dark')
    m.cube('head', [-3.3, 29.3, -3.2], [3.3, 30.2, 2.0], 'inner')
    teeth_row(m, 'head', -3.0, 3.0, 30.1, 1.1, -3.3, 0.5, 0.75, True, rng=random.Random(3))
    for s in (1, -1):
        m.cube('head', [s * 0.7, 32.1, -3.55], [s * 3.2, 34.1, -3.3], 'socket')
        m.cube('head', [s * 1.35, 32.6, -3.75], [s * 2.35, 33.6, -3.5], 'glow')
    m.cube('jaw', [-3.4, 27.6, -3.1], [3.4, 29.3, 2.2], 'skin')
    m.cube('jaw', [-3.0, 29.2, -2.9], [3.0, 29.5, 1.6], 'inner')
    teeth_row(m, 'jaw', -2.8, 2.8, 29.2, 0.9, -3.1, 0.5, 0.75, False, rng=random.Random(8))
    # Ears: a long fold each, that hangs until there is something to hear.
    m.pair('ear_left', 'ear_right', [3.7, 29.0, 0.0], [4.7, 36.0, 4.4], 'ear')
    m.pair('ear_left', 'ear_right', [4.5, 25.5, 0.7], [5.4, 35.0, 5.0], 'ear')
    m.pair('ear_left', 'ear_right', [4.6, 30.0, -0.3], [5.0, 34.6, 0.8], 'inner')
    # The small hands over its eyes: a wrist from the temple, a palm, four fingers laid across.
    m.pair('lid_left', 'lid_right', [3.6, 31.4, -4.0], [5.0, 33.0, -0.4], 'pale')
    m.pair('lid_left', 'lid_right', [1.9, 31.3, -4.7], [4.6, 34.3, -3.8], 'pale')
    for i in range(4):
        m.pair('lid_left', 'lid_right', [0.25 + (i % 2) * 0.25, 31.35 + i * 0.78, -4.95], [2.3, 31.95 + i * 0.78, -4.1], 'pale')
    # Arms that reach the ground, and the hands it goes on.
    m.pair('arm_left', 'arm_right', [5.4, 14, 0.8], [8.2, 26, 3.4], 'skin')
    m.pair('forearm_left', 'forearm_right', [5.6, 3.2, 0.9], [8.0, 15, 3.2], 'dark')
    m.pair('forearm_left', 'forearm_right', [5.3, 12.6, 0.6], [8.3, 15.4, 3.6], 'skin')
    m.pair('hand_left', 'hand_right', [5.2, 1.0, 0.2], [8.4, 4.0, 3.6], 'pale')
    for i in range(4):
        x = 5.25 + i * 0.85
        m.pair('hand_left', 'hand_right', [x, 0.2, -3.0 + (i in (0, 3)) * 0.8], [x + 0.6, 1.4, 1.0], 'pale')
        m.pair('hand_left', 'hand_right', [x + 0.1, 0.0, -4.4 + (i in (0, 3)) * 0.8], [x + 0.5, 0.8, -2.8 + (i in (0, 3)) * 0.8], 'claw')
    m.pair('thigh_left', 'thigh_right', [1.4, 6.4, 0.6], [4.2, 13.4, 3.6], 'skin')
    m.pair('shin_left', 'shin_right', [1.7, 0.8, 0.9], [3.9, 7.4, 3.2], 'dark')
    m.pair('foot_left', 'foot_right', [1.3, 0, -2.4], [4.1, 1.5, 3.2], 'pale')
    ground(m)
    m.write()

    def sides(name, f):
        """f(sign, phase offset) for both sides; turns about y and z are mirrored."""
        out = {}
        for s, side, off in ((1, 'left', 0.0), (-1, 'right', 0.5)):
            v = f(off)
            out[name + '_' + side] = R(v[0], s * v[1], s * v[2])
        return out

    # (The lids: turned out from the temple, and up.)
    def lids(k):
        return sides('lid', lambda o: (-38 * k, -96 * k, 34 * k))

    def ears(up, out=0.0):
        return sides('ear', lambda o: (-6 * up, 0, 118 * up + 10 * out))

    clips = {}

    def loop(name, ms, fn, steps=16, pr='IDLE', blend=220):
        c = ClipBuilder(ms, pr, loop=True, blendIn=blend, blendOut=blend)
        osc(c, fn, ms, steps)
        clips[name] = c.done()

    # Standing: it breathes, shifts, its lips move all the time.
    loop('idle', 4000, lambda ph: merge(
        {'body': RP([0, 3 * sin(ph), 1.5 * sin(ph)], [0.5 * sin(ph), -0.4 + 0.3 * sin(ph, 2), 0]), 'chest': R(2.5 * sin(ph, 2), 2 * sin(ph, 1, .1), 0),
         'neck': R(3 * sin(ph, 1, .2), 7 * sin(ph, 1, .3), 0), 'head': R(3 * sin(ph, 2, .1), 9 * sin(ph, 1, .35), 5 * sin(ph, 1, .15)),
         'jaw': R(4 + 4 * max(0, sin(ph, 9)) + 3 * max(0, sin(ph, 5, .3)))},
        sides('arm', lambda o: (3 * sin(ph, 1, o * .4), 0, 2 * sin(ph, 2, o * .4))), sides('forearm', lambda o: (-2 * sin(ph, 1, o * .4 + .1), 0, 0)),
        sides('ear', lambda o: (0, 0, 5 + 4 * sin(ph, 2, o))), lids(0)), steps=36)

    def gait(ph, stride, lift, reach, low, sway):
        """Along on its feet and its knuckles, the hands crossing the feet."""
        out = {'body': RP([low, sway * sin(ph), sway * 0.7 * sin(ph)], [sway * 0.12 * sin(ph), -low * 0.12 + lift * 0.05 * sin(ph, 2), 0]),
               'chest': R(low * 0.5 + 3 * sin(ph, 2, .2), -sway * 1.2 * sin(ph), 0)}
        out.update(sides('thigh', lambda o: (-stride * sin(ph, 1, o), 0, 0)))
        out.update(sides('shin', lambda o: (lift * max(0, sin(ph, 1, o + .27)), 0, 0)))
        out.update(sides('foot', lambda o: (stride * .5 * sin(ph, 1, o) - lift * .3 * max(0, sin(ph, 1, o + .27)), 0, 0)))
        out.update(sides('arm', lambda o: (-reach * sin(ph, 1, o + .5) - low * .6, 0, 3)))
        out.update(sides('forearm', lambda o: (-lift * .7 * max(0, sin(ph, 1, o + .77)), 0, 0)))
        out.update(sides('hand', lambda o: (lift * .8 * max(0, sin(ph, 1, o + .77)), 0, 0)))
        return out

    loop('walk', 1400, lambda ph: merge(gait(ph, 20, 26, 20, 4, 5),
         {'head': R(2 * sin(ph, 2), 6 * sin(ph, 1, .4), 0), 'jaw': R(5 + 4 * max(0, sin(ph, 4)))},
         sides('ear', lambda o: (0, 0, 8 + 6 * sin(ph, 2, o * .3))), lids(0)), pr='MOVEMENT')
    # After somebody: low and fast, the hands gone from its eyes, the mouth open.
    loop('run', 560, lambda ph: merge(gait(ph, 40, 52, 44, 20, 7),
         {'neck': R(-10, 0, 0), 'head': R(-14 + 4 * sin(ph, 2, .3), 3 * sin(ph), 0), 'jaw': R(24 + 6 * sin(ph, 2))},
         ears(-0.02, 1 + sin(ph, 2)), lids(1)), pr='MOVEMENT', blend=140)

    # Something moved. Dead still but for the ears, that come up, and the head, that turns to it.
    c = ClipBuilder(1600, 'MOVEMENT', loop=True, blendIn=90, blendOut=180)
    osc(c, lambda ph: merge({'body': P(0, 0.6, 0), 'chest': R(-12 + 0.8 * sin(ph), 0, 0), 'neck': R(-8, 0, 0), 'head': R(-4, 4 * sin(ph, 1), 16 + 3 * sin(ph, 2)), 'jaw': R(0)},
                            {'ear_left': R(-6, 0, 112 + 5 * sin(ph, 3)), 'ear_right': R(-6, 0, -104 - 5 * sin(ph, 3, .4))},
                            sides('arm', lambda o: (-6, 0, 2)), lids(0)), 1600, 16)
    clips['listen'] = c.done()

    # The warning: it stands up, all of it, arms out behind, eyes on you; then it is still for a breath.
    T = 50.0
    tall = merge({'body': RP([-14, 0, 0], [0, 2.4, 2.0]), 'chest': R(-40, 0, 0), 'neck': R(-6, 0, 0), 'head': R(24, 0, 0), 'jaw': R(46)}, lids(1.1), ears(.75),
                 sides('arm', lambda o: (52, 0, 34)), sides('forearm', lambda o: (-46, 0, 0)), sides('hand', lambda o: (-30, 0, 0)),
                 sides('thigh', lambda o: (18, 0, 3)), sides('shin', lambda o: (-26, 0, 0)), sides('foot', lambda o: (18, 0, 0)))
    crouch = merge({'body': RP([16, 0, 0], [0, -3.6, 1.6]), 'chest': R(8, 0, 0), 'neck': R(-16, 0, 0), 'head': R(-14, 0, 0), 'jaw': R(16)}, lids(1.0), ears(.1),
                   sides('arm', lambda o: (38, 0, 14)), sides('forearm', lambda o: (-30, 0, 0)), sides('hand', lambda o: (0, 0, 0)),
                   sides('thigh', lambda o: (-34, 0, 5)), sides('shin', lambda o: (46, 0, 0)), sides('foot', lambda o: (-26, 0, 0)))
    c = ClipBuilder(WINDUP * T + 60, 'ATTACK', blendIn=70, blendOut=40)
    shake = {k: dict(v) for k, v in tall.items()}
    c.at(0, merge(tall, {'body': RP([0, 0, 0], [0, 0, 0]), 'chest': R(-8, 0, 0), 'jaw': R(8)}, sides('arm', lambda o: (6, 0, 6))))
    c.at(7 * T, tall)
    c.at(8.5 * T, merge(shake, {'head': R(24, 3, 5), 'jaw': R(52)}))
    c.at(10 * T, merge(shake, {'head': R(25, -3, -5), 'jaw': R(48)}))
    c.at(11.5 * T, tall)
    c.at(15 * T, crouch)
    c.at(WINDUP * T + 60, crouch)
    clips['windup'] = c.done()

    # The leap: everything it has, forward.
    fly = merge({'body': RP([38, 0, 0], [0, 2.0, -3.0]), 'chest': R(-10, 0, 0), 'neck': R(-20, 0, 0), 'head': R(-10, 0, 0), 'jaw': R(58)}, lids(1.1), ears(.3),
                sides('arm', lambda o: (-104, 12, 8)), sides('forearm', lambda o: (-6, 0, 0)), sides('hand', lambda o: (-34, 0, 0)),
                sides('thigh', lambda o: (46, 0, 3)), sides('shin', lambda o: (20, 0, 0)), sides('foot', lambda o: (34, 0, 0)))
    rake = merge(fly, {'body': RP([44, 0, 0], [0, -1.0, -3.0]), 'jaw': R(4)}, sides('arm', lambda o: (-46, 26, 2)), sides('forearm', lambda o: (-44, 0, 0)), sides('hand', lambda o: (24, 0, 0)))
    c = ClipBuilder((LUNGE + 1) * T, 'ATTACK', blendIn=30, blendOut=60)
    c.at(0, crouch)
    c.at(2 * T, fly)
    c.at(5 * T, merge(fly, {'jaw': R(62)}))
    c.at(7 * T, rake)
    c.at((LUNGE + 1) * T, rake)
    clips['lunge'] = c.done()

    # And what it costs it: down on its face, up again slowly, the hands feeling for its eyes.
    lying = [('arm', 'forearm', 'hand', range(-130, -20, 6), range(-60, 13, 6), 28, 4, -1), ('thigh', 'shin', 'foot', range(-90, 61, 10), range(0, 121, 10), 0, 14, 1)]
    down = rest('murmur', merge({'body': RP([30, 0, 6], [0, -7.5, -1.0]), 'chest': R(16, 0, 0), 'neck': R(-6, 0, 0), 'head': R(-20, 0, 12), 'jaw': R(20)}, lids(.7), ears(0)), lying)
    c = ClipBuilder(RECOVER * T, 'ATTACK', blendIn=60, blendOut=200)
    c.at(0, rake)
    c.at(4 * T, down)
    c.at(8 * T, merge(down, {'body': RP([28, 0, -5], [0, -6.4, -1.0]), 'head': R(-8, 22, 8)}))
    c.at(12 * T, merge(down, {'body': RP([28, 0, 5], [0, -6.6, -1.0]), 'head': R(-10, -24, -8)}))
    c.at(16 * T, merge(down, {'body': RP([24, 0, 0], [0, -5.8, -0.5]), 'head': R(-4, 6, 0)}, lids(.5)))
    c.at(RECOVER * T, merge({b: R() for b in down}, {'body': RP([6, 0, 0], [0, -0.8, 0])}, lids(1)))
    clips['recover'] = c.done()

    c = ClipBuilder(320, 'SPECIAL', blendIn=25, blendOut=120)
    c.at(0, {'chest': R(), 'head': R(), 'neck': R()})
    c.at(80, {'chest': R(-22, 14, 0), 'neck': R(-14, 0, 0), 'head': R(-26, 18, 16)})
    c.at(200, {'chest': R(8, -6, 0), 'neck': R(4, 0, 0), 'head': R(8, -8, -6)})
    c.at(320, {'chest': R(), 'head': R(), 'neck': R()})
    clips['hurt'] = c.done()

    flat = rest('murmur', merge({'body': RP([34, 0, 6], [0, -9.5, 0]), 'chest': R(12, 0, 0), 'neck': R(20, 0, 0), 'head': R(20, 0, 8), 'jaw': R(0)}, lids(0), ears(0)), lying)
    # Dying, it puts its hands back over its eyes.
    c = ClipBuilder(1500, 'RAGDOLL', hold=True, blendIn=60)
    c.at(0, merge({b: R() for b in down}, {'body': RP([0, 0, 0], [0, 0, 0])}, lids(1)))
    c.at(300, merge(tall, {'body': RP([-20, 0, 6], [0, 0, 3]), 'head': R(-30, 20, 12)}))
    c.at(700, merge(down, {'body': RP([10, 0, 8], [0, -7.5, 1]), 'head': R(8, 0, 6), 'jaw': R(6)}, lids(.4), sides('arm', lambda o: (-50, 0, 16))))
    c.at(1100, flat)
    c.at(1500, merge(flat, {'head': R(24, 0, 4)}))
    clips['death'] = c.done()
    for n in clips:
        if n not in ('lunge', 'hurt'):
            stand('murmur', clips[n])
    write_clips('murmur', clips, 'tools/gen_hush_curses.py')


if __name__ == '__main__':
    murmur()
    if len(sys.argv) > 1:
        A = os.path.normpath(ASSETS)
        for clip, ts in (('idle', '0'), ('listen', '0'), ('walk', '0 350 700'), ('run', '0 140 280'), ('windup', '350 750'), ('lunge', '100 350'), ('recover', '200 800'), ('death', '700 1500')):
            subprocess.run([sys.executable, os.path.join(HERE, 'bb_pose_preview.py'), A + '/models/bb/murmur.bbmodel', A + '/textures/entity/murmur.png',
                            A + '/animations/murmur/murmur_%s.json' % clip, os.path.join(sys.argv[1], 'm_%s.png' % clip)] + ts.split(), check=True)
