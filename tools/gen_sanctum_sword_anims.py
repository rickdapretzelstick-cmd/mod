#!/usr/bin/env python3
"""Miwa's clips for the scenes of hers (docs/SANCTUM_SCRIPTS.md: The Simple Swordswoman, The Final Draw): the sword in them held, drawn,
cut with and put away exactly as in her moves (tools/gen_miwa_anims.py). Run: python3 tools/gen_sanctum_sword_anims.py [clip ...]"""
import os

import gen_miwa_anims as g
import anim_author
from anim_author import body, leg
from gen_miwa_anims import FOLLOW, K, Saya, _edge_to, _sink, _wind, at_rest, breathing, build, cut_body, ext, guard_body, lerp_pose, stance_body

g.OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../src/main/resources/assets/jjk/animations/sanctum')
NOTO = ((7.5, 11.0, 7.0), (0.3, -0.6, 0.74), (0.0, -0.7, -0.7))


def pose(*parts):
    """A pose with the lower of its feet flat on the ground, whatever the knees do."""
    p = anim_author.pose(*parts)
    r = p.setdefault('root', {}).setdefault('pos', [0, 0, 0])
    r[1] = 0.0
    low = lambda y: (r.__setitem__(1, y), max(g._sole(p, 'right'), g._sole(p, 'left')))[1]
    a, b = low(0.0), low(-1.0)
    r[1] = round(-(24 - a) / (b - a) if abs(b - a) > 1e-3 else 0.0, 2)
    return p


def chain(name, before):
    g.CHAINED[name] = before


def cut(name, dur, contact, before, through, end, after=(), slash0=None, hold=True, left='two', quick=False):
    """A cut out of ``before``: through them on ``contact`` (ms), and to rest."""
    slash0 = contact - 26 if slash0 is None else slash0
    if left == 'saya':
        g.ONE_HAND.add(name)
    if quick:
        g.QUICK.add(name)
    keys = list(before) + [K(contact, through[3], through[:3], left, 'in'), K(contact + FOLLOW, lerp_pose(through[3], end[3], 0.6), end[:3], left, 'out'), at_rest(contact + 150, end, 'out', left, 0.7)] + list(after)
    if hold and not after:
        keys.append(at_rest(dur, end, 'inout', left, 1.0))
    build(name, dur, keys, blend_in=0, blend_out=180, step=10, hold=hold, slash=(slash0, contact + FOLLOW), hide_blade=(slash0, contact + 25))


def two(twist, lean, crouch, head=2, turn=0.0, reach=1.0):
    return pose(body(twist=twist, lean=lean, crouch=crouch, head_down=head, head_turn=turn), leg('right', -16 * reach, 18 * reach, 4, -4), leg('left', 15 * reach, 17 * reach, 4, 6))


def yard():
    # Alone. Both hands on it, the point low; a breath all the way in and out; the fingers taken up one after another; and down into it.
    low = ((1.0, 12.5, 8.2), (0.0, -0.32, 0.95), (0.0, -0.95, -0.32))
    mid = ((1.0, 14.0, 9.0), (0.0, 0.42, 1.0), (0.0, -1.0, 0.3))
    grip = ((1.4, 13.0, 8.2), (0.08, 0.16, 0.98), (0.1, -0.98, 0.16))
    build('yard_ready', 10000, [
        K(0, two(-4, 2, 0.8, 12), low, 'two'), K(1300, two(-4, 0, 0.6, 12), ((1.0, 12.8, 8.0), low[1], low[2]), 'two'), K(2600, two(-4, 4, 1.0, 14), low, 'two'),
        K(3900, two(-5, -3, 0.3, 4), ((1.0, 13.4, 7.6), (0.0, -0.2, 0.98), (0.0, -0.98, -0.2)), 'two'), K(5200, two(-4, 5, 1.1, 8), low, 'two'),
        K(5900, two(-4, 4, 1.0, 16), grip, 'two'), K(6300, two(-3, 4, 1.0, 16), ((1.4, 13.2, 8.4), (-0.08, 0.2, 0.98), (-0.1, -0.98, 0.2)), 'two'), K(6800, two(-4, 4, 1.0, 12), grip, 'two'),
        K(8000, guard_body(-8, 2.4), mid, 'two'), K(9000, guard_body(-8, 2.7), ((1.0, 13.8, 9.0), mid[1], mid[2]), 'two'), K(10000, guard_body(-8, 2.9), mid, 'two')], hold=True, blend_in=0)

    # Five of them: shoulder to hip, back up the way it came, level, level again with the whole of the body, and straight down.
    guard = (mid[0], mid[1], mid[2], guard_body(-8, 2.9))
    over = (ext((0.5, 1.0, 0.12), 6.6), (0.4, 0.86, -0.32), (0.1, 0.3, 0.95), _wind(34))
    kesa = ((0.0, 17.0, 11.5), (-0.55, -0.35, 0.76), (-0.5, -0.8, -0.3), _sink(-14, 0.6))
    feet = (ext((-0.42, -0.86, 0.3), 8.6), (-0.42, -0.86, 0.3), (-0.6, -0.1, -0.8), _sink(-34, 1.2))
    cut('yard_cut_1', 1000, 300, [K(0, guard[3], guard[:3], 'two'), K(190, over[3], over[:3], 'two', 'inout')], kesa, feet)
    chain('yard_cut_1', 'yard_ready')
    back = ((0.5, 16.5, 11.5), (0.25, 0.1, 0.96), _edge_to((0.25, 0.1, 0.96), (0.6, 0.8, 0)), cut_body(4, lean=8, crouch=3.0, lunge=1.2))
    high = (ext((0.6, 0.95, 0.2), 7.2), (0.6, 0.78, 0.12), _edge_to((0.6, 0.78, 0.12), (0.4, 0.3, -0.9)), _wind(30))
    cut('yard_cut_2', 1000, 250, [at_rest(0, feet, further=1.0), at_rest(150, feet, 'inout', further=2.0)], back, high)
    chain('yard_cut_2', 'yard_cut_1')
    right = ((7.2, 16.0, 5.2), (0.92, 0.18, -0.34), _edge_to((0.92, 0.18, -0.34), (0.3, 0, 1)), _wind(40))
    level = ((0.8, 15.5, 11.5), (0.0, 0.0, 1.0), (-1.0, 0.0, 0.0), cut_body(0, lean=10, crouch=3.6, lunge=1.3))
    left = (ext((-0.85, -0.15, 0.42), 8.0), (-0.96, 0.02, 0.28), _edge_to((-0.96, 0.02, 0.28), (-0.2, 0, -1)), cut_body(-38, lean=12, crouch=4.6, lunge=1.4))
    cut('yard_cut_3', 1000, 300, [at_rest(0, high, further=1.0), K(190, right[3], right[:3], 'two', 'inout')], level, left)
    chain('yard_cut_3', 'yard_cut_2')
    level2 = ((1.0, 14.5, 11.5), (0.05, -0.05, 1.0), (1.0, 0.0, 0.0), cut_body(2, lean=14, crouch=4.6, lunge=1.5))
    right2 = (ext((0.9, -0.1, 0.35), 8.2), (0.97, 0.06, 0.2), _edge_to((0.97, 0.06, 0.2), (0.2, 0, -1)), cut_body(38, lean=13, crouch=5.2, lunge=1.6))
    cut('yard_cut_4', 1100, 400, [at_rest(0, left, further=1.0), at_rest(270, left, 'inout', further=2.6)], level2, right2)
    chain('yard_cut_4', 'yard_cut_3')
    top = ((0.8, 24.0, 5.0), (0.0, 0.8, -0.6), (0.0, 0.6, 0.8), pose(body(twist=0, lean=-7, crouch=0.6, head_down=-2), leg('right', -26, 26, 4, -4), leg('left', 20, 18, 4, 6)))
    down = ((0.5, 16.0, 11.5), (0.0, 0.0, 1.0), (0.0, -1.0, 0.0), cut_body(0, lean=14, crouch=3.4, lunge=1.2))
    under = ((0.5, 10.5, 10.0), (0.0, -0.62, 0.78), (0.0, -0.78, -0.62), cut_body(0, lean=20, crouch=5.0, lunge=1.4))
    cut('yard_cut_5', 1700, 550, [at_rest(0, right2, further=1.0), K(380, top[3], top[:3], 'two', 'inout'), K(490, top[3], top[:3], 'two', 'linear')], down, under)
    chain('yard_cut_5', 'yard_cut_4')

    # Out of breath over them: the shoulders going, the point nearly on the ground; and a look along what is left.
    keys = []
    for i in range(23):
        a, t = i * 0.5 * 3.14159, i * 230
        up = (1 - (i % 4 in (1, 2)) * 1.0) * (1 - i / 34)
        turn = 0 if i < 8 else 26 if i < 13 else -24 if i < 19 else 0
        keys.append(K(t, two(-4 + turn * 0.2, 11 - 7 * up, 2.4 - 0.9 * up, 12 - 5 * up, turn), ((1.0, 11.0 + 0.9 * up, 8.4), (0.06, -0.52, 0.85), (0.0, -0.85, -0.52)), 'two', 'inout'))
    keys[0] = at_rest(0, under, further=1.0)
    chain('yard_spent', 'yard_cut_5')
    build('yard_spent', 5060, keys, hold=True, blend_in=0)

    # Two steps back; the blade turned over, flicked clean, its back run along her hand, and home, the last of it all at once.
    def step(k, twist, lean=4):
        front, rear = ((-20, 22), (20, 14)) if k else ((8, 14), (-22, 24))
        return pose(body(twist=twist, lean=lean, crouch=1.0, head_down=4), leg('right', *front, 4, -2), leg('left', *rear, 4, 4))
    swept = (ext((0.8, -0.45, 0.45), 8.0), (0.85, -0.32, 0.42), _edge_to((0.85, -0.32, 0.42), (0.2, -0.6, -1)), two(18, 6, 2.0, 6))
    shut = pose(body(twist=12, lean=3, crouch=1.0, head_down=16), leg('right', -12, 13, 5, 0), leg('left', 10, 12, 6, 2))
    calm = pose(body(twist=12, lean=2, crouch=0.9, head_down=3), leg('right', -12, 13, 5, 0), leg('left', 10, 12, 6, 2))
    build('yard_noto', 4400, [
        K(0, two(-4, 8, 2.0, 10), ((1.0, 11.4, 8.4), (0.06, -0.52, 0.85), (0.0, -0.85, -0.52)), 'two'), K(300, step(0, -6), ((1.0, 13.0, 8.6), (0.0, 0.1, 1.0), (0.0, -1.0, 0.1)), 'two'),
        K(600, step(1, -6), mid, 'two'), K(900, step(0, -6), mid, 'two'), K(1200, two(-6, 2, 1.2), mid, 'two'), K(1700, two(-10, 1, 1.0, 4), ((2.0, 17.0, 8.5), (-0.3, 0.75, 0.58), (0.2, -0.5, 0.8)), 'saya'),
        K(1880, swept[3], swept[:3], 'saya', 'in'), K(2300, swept[3], swept[:3], 'saya', 'linear'), K(2950, cut_body(-18, crouch=2.0), ((7.5, 13.2, 7.0), (0.36, -0.42, 0.83), (0.0, -0.8, -0.5)), 'saya', 'inout'),
        K(3100, cut_body(-8, crouch=1.6), Saya(1.0), 'saya', 'inout'), K(3650, shut, Saya(0.35), 'saya', 'inout'), K(3720, shut, None, 'saya', 'in'), K(4400, calm, None, 'saya', 'inout')], hold=True, blend_in=0, step=20)
    chain('yard_noto', 'yard_spent')

    # Down, slowly, into the circle; and there she stays.
    deep = stance_body(1.12, twist=26)
    build('yard_sink', 8400, [K(0, calm, None, 'saya'), K(900, stance_body(0.35, twist=14), None, 'saya'), K(2100, deep, None, 'saya'), K(4200, stance_body(1.16, twist=26), None, 'saya'), K(6200, deep, None, 'saya'),
                              K(8000, stance_body(1.18, twist=28), None, 'saya'), K(8300, stance_body(1.2, twist=30), Saya(0.35), 'saya', 'out'), K(8400, stance_body(1.2, twist=30), Saya(0.35), 'saya', 'linear')], hold=True, blend_in=0)
    chain('yard_sink', 'yard_noto')
    # What comes at her: one rising cut out of the scabbard, held while the halves go by; and the sword home.
    rise = ((-1.0, 16.0, 11.0), (0.0, 0.25, 0.97), _edge_to((0.0, 0.25, 0.97), (0.7, 0.7, 0)), cut_body(0, lean=10, crouch=4.0, lunge=1.5))
    up = (ext((0.62, 0.72, 0.42), 8.6), (0.66, 0.7, 0.26), _edge_to((0.66, 0.7, 0.26), (0.4, 0.2, -0.9)), cut_body(-26, lean=6, crouch=4.4, lunge=1.6))
    cut('yard_draw', 2600, 300, [K(0, stance_body(1.2, twist=30), Saya(0.35), 'saya'), K(200, stance_body(1.32, twist=40), Saya(0.6), 'saya', 'inout'), K(262, stance_body(1.32, twist=40), Saya(1.0), 'saya', 'in')], rise, up,
        [at_rest(1250, up, 'inout', 'saya', 1.0), K(1560, cut_body(-22, crouch=3.0), ((7.5, 13.2, 7.0), (0.36, -0.42, 0.83), (0.0, -0.8, -0.5)), 'saya', 'inout'),
         K(1640, stance_body(0.8, twist=20), Saya(1.0), 'saya', 'in'), K(1720, stance_body(1.0, twist=24), None, 'saya', 'in'), K(2600, deep, None, 'saya', 'inout')], slash0=284, left='saya')
    chain('yard_draw', 'yard_sink')
    # It isn't enough. Up; the one, the other; her head goes down. The hand shuts on the handle; a breath; and again.
    stood = pose(body(twist=10, lean=4, crouch=0.8, head_down=8), leg('right', -10, 11, 5, 0), leg('left', 8, 11, 6, 2))
    look = lambda turn, down: pose(body(twist=10 - turn * 0.15, lean=5, crouch=0.9, head_down=down, head_turn=turn), leg('right', -10, 11, 5, 0), leg('left', 8, 11, 6, 2))
    build('yard_again', 9200, [
        K(0, deep, None, 'saya'), K(1100, stood, None, 'saya'), K(1900, look(32, 10), None, 'saya'), K(2700, look(28, 12), None, 'saya'), K(3500, look(-34, 9), None, 'saya'), K(4300, look(-28, 14), None, 'saya'),
        K(5100, look(0, 30), None, 'saya'), K(6000, pose(body(twist=11, lean=8, crouch=1.2, head_down=32), leg('right', -10, 12, 5, 0), leg('left', 8, 12, 6, 2)), None, 'saya'), K(6300, look(0, 26), Saya(0.18), 'saya', 'out'),
        K(6900, pose(body(twist=10, lean=-3, crouch=0.4, head_down=0), leg('right', -8, 8, 5, 0), leg('left', 7, 9, 6, 2)), Saya(0.12), 'saya'), K(7900, stance_body(0.8, twist=22), None, 'saya'), K(9200, deep, None, 'saya')], hold=True, blend_in=0)
    chain('yard_again', 'yard_draw')
    # The last one, at whoever is looking: out of the scabbard, round, and stopped with its point a hand from them.
    front = ((0.2, 17.5, 11.5), (-0.62, 0.02, 0.78), _edge_to((-0.62, 0.02, 0.78), (1, 0.1, 0)), cut_body(-2, lean=10, crouch=3.6, lunge=1.6))
    point = (ext((-0.12, -0.02, 1.0), 9.0), (-0.055, 0.075, 0.995), (0.99, 0.0, 0.05), cut_body(-24, lean=10, crouch=4.2, fwd=2.0, lunge=1.8))
    cut('yard_last', 3000, 700, [K(0, deep, None, 'saya'), K(480, stance_body(1.34, twist=42), None, 'saya'), K(640, stance_body(1.36, twist=44), Saya(1.0), 'saya', 'in')], front, point, slash0=676, left='saya')
    chain('yard_last', 'yard_again')


def crossing():
    """The Final Draw: hurt, and up against far too much; the vow; one cut; and the hand that lets go."""
    # Breath that doesn't come right, the point that won't quite stay up.
    keys = []
    for i in range(21):
        up = (0, 0.7, 1, 0.45, 0.1, 0.55, 0.9)[i % 7]
        w = (0.05, -0.04, 0.02, -0.06, 0.03)[i % 5]
        keys.append(K(i * 520, guard_body(-8 + 2 * w * 20, 1.8 - 0.8 * up), ((1.0, 13.0 + 0.7 * up, 8.8), (w, 0.24 + 0.1 * up, 1.0), (0.0, -1.0, 0.25 + 0.1 * up)), 'two', 'inout'))
    build('cross_ready', 10400, keys, hold=True, blend_in=0)
    last = keys[-1]
    # It is brought across, flat, to be looked at.
    flat = ((3.6, 14.6, 8.6), (-0.9, 0.12, 0.42), (0.0, -0.96, 0.28))
    build('cross_look', 4000, [at_rest(0, (*last.sword, last.body), further=0.1), K(900, two(4, 3, 1.0, 22, 8), flat, 'saya', 'inout'), K(2400, two(4, 5, 1.2, 24, 12), ((3.6, 14.4, 8.6), flat[1], flat[2]), 'saya', 'inout'),
                               K(4000, two(4, 4, 1.1, 22, 8), flat, 'saya', 'inout')], hold=True, blend_in=0)
    # Years of the same cut.
    mid = ((1.0, 14.0, 9.0), (0.0, 0.42, 1.0), (0.0, -1.0, 0.3))
    top = ((0.8, 24.0, 5.0), (0.0, 0.8, -0.6), (0.0, 0.6, 0.8), _wind(4))
    down = ((0.5, 16.0, 11.5), (0.0, 0.0, 1.0), (0.0, -1.0, 0.0), cut_body(0, lean=10, crouch=2.4, lunge=1.0))
    under = ((0.5, 12.0, 10.5), (0.0, -0.3, 0.95), (0.0, -0.95, -0.3), cut_body(0, lean=13, crouch=3.0, lunge=1.1))
    cut('cross_swing', 1300, 620, [K(0, guard_body(-4, 1.6), mid, 'two'), K(420, top[3], top[:3], 'two', 'inout'), K(540, top[3], top[:3], 'two', 'linear')], down, under)
    # The fingers shut on it; the head comes up; and it is not the same face.
    low = ((1.0, 12.2, 8.4), (0.0, -0.1, 1.0), (0.0, -1.0, -0.1))
    build('cross_grip', 4200, [K(0, two(-4, 5, 1.4, 24), low, 'two'), K(500, two(-4, 6, 1.5, 26), ((1.0, 12.0, 8.2), (0.06, -0.06, 1.0), (0.07, -1.0, -0.06)), 'two', 'inout'), K(900, two(-4, 6, 1.5, 26), low, 'two', 'inout'),
                               K(2200, two(-4, 1, 0.9, 0), ((1.0, 12.8, 8.4), (0.0, 0.0, 1.0), (0.0, -1.0, 0.0)), 'two', 'inout'), K(4200, two(-4, 0, 0.8, 0), ((1.0, 12.9, 8.4), (0.0, 0.02, 1.0), (0.0, -1.0, 0.02)), 'two', 'inout')], hold=True, blend_in=0)
    chain('cross_raise', 'cross_grip')
    up = lambda y, w=0.0: ((0.9, 16.5 + y, 8.2), (w, 1.0, 0.04), (0.0, -0.04, 1.0))
    stand = lambda c, h=0: two(-2, -1, c, h)
    build('cross_raise', 12000, [K(0, two(-4, 0, 0.8, 0), ((1.0, 12.9, 8.4), (0.0, 0.02, 1.0), (0.0, -1.0, 0.02)), 'two'), K(2600, stand(0.6), up(0), 'two', 'inout'), K(3400, stand(0.6, 3), up(0.2), 'two', 'inout')]
          + [K(4000 + 400 * i, stand(0.7 + 0.1 * (i % 2), 3 if i < 14 else 0), up(0.2 + 0.12 * (i % 2), 0.012 * (-1) ** i), 'two', 'inout') for i in range(21)], hold=True, blend_in=0)
    chain('cross_noto', 'cross_raise')
    swept = (ext((0.8, -0.45, 0.45), 8.0), (0.85, -0.32, 0.42), _edge_to((0.85, -0.32, 0.42), (0.2, -0.6, -1)), two(18, 6, 2.0, 6))
    calm = pose(body(twist=12, lean=2, crouch=0.9, head_down=3), leg('right', -12, 13, 5, 0), leg('left', 10, 12, 6, 2))
    build('cross_noto', 7200, [K(0, stand(0.7), up(0.2), 'two'), K(500, swept[3], swept[:3], 'saya', 'inout'), K(1300, cut_body(-18, crouch=2.0), ((7.5, 13.2, 7.0), (0.36, -0.42, 0.83), (0.0, -0.8, -0.5)), 'saya', 'inout'),
                               K(1450, cut_body(-8, crouch=1.6), Saya(1.0), 'saya', 'inout'), K(2000, calm, Saya(0.3), 'saya', 'inout'), K(2070, calm, None, 'saya', 'in'), K(2500, calm, None, 'saya', 'inout'),
                               K(4300, stance_body(1.16, twist=28), None, 'saya', 'inout'), K(6000, stance_body(1.2, twist=29), None, 'saya', 'inout'), K(7200, stance_body(1.24, twist=32), None, 'saya', 'inout')], hold=True, blend_in=0)
    chain('cross_go', 'cross_noto')
    # Everything there is, once. And it stops: against a hand.
    front = ((1.2, 17.0, 11.0), (0.25, 0.04, 0.96), _edge_to((0.25, 0.04, 0.96), (-1, 0, 0.2)), cut_body(6, lean=14, crouch=4.6, lunge=1.8))
    met = ((0.4, 17.2, 11.6), (-0.1, 0.05, 1.0), _edge_to((-0.1, 0.05, 1.0), (-1, 0, 0.0)), cut_body(-4, lean=16, crouch=5.0, lunge=1.9))
    push = [K(760 + 110 * i, cut_body(-4 - 0.6 * (i % 2), lean=17 + 0.5 * (i % 3), crouch=5.0 + 0.1 * (i % 2), lunge=1.9), ((0.4 + 0.12 * (-1) ** i, 17.2 + 0.08 * (i % 3), 11.6), (-0.1 - 0.012 * (i % 2), 0.05, 1.0), met[2]), 'two', 'linear') for i in range(56)]
    cut('cross_go', 6950, 500, [K(0, stance_body(1.24, twist=32), None, 'saya'), K(260, stance_body(1.36, twist=44), Saya(0.5), 'saya', 'inout'), K(440, stance_body(1.36, twist=44), Saya(1.0), 'saya', 'in')], front, met, push, slash0=476, left='saya')
    # Put back, as one puts somebody back. Down on a knee, up; and it is looked at.
    air = pose(body(twist=14, lean=-14, crouch=0.0, head_down=10), leg('right', -40, 40, 6, -4), leg('left', -12, 34, 8, 6))
    land = cut_body(10, lean=20, crouch=6.6, lunge=1.5)
    out = (ext((0.75, -0.55, 0.4), 8.6), (0.7, -0.3, 0.6), _edge_to((0.7, -0.3, 0.6), (0.1, -1, 0)))
    look = ((2.6, 13.4, 8.8), (-0.62, 0.16, 0.76), (0.0, -0.97, 0.2))
    build('cross_flung', 12000, [K(0, met[3], met[:3], 'two'), K(130, air, out, 'saya', 'out'), K(460, air, out, 'saya', 'inout'), K(640, land, out, 'saya', 'in'), K(1000, cut_body(8, lean=17, crouch=6.0, lunge=1.4), out, 'saya', 'out'),
                                 K(2000, two(6, 8, 2.0, 6), ((5.4, 11.4, 7.6), (0.3, -0.3, 0.9), (0.0, -0.95, -0.3)), 'saya', 'inout'), K(3100, two(4, 4, 1.2, 20, 4), look, 'saya', 'inout'), K(5200, two(4, 5, 1.3, 23, 4), ((2.6, 13.2, 8.8), look[1], look[2]), 'saya', 'inout')]
          + [K(5320 + 120 * i, two(4, 5, 1.3, 23, 4), ((2.6 + 0.16 * (-1) ** i, 13.2 + 0.12 * (i % 3 - 1), 8.8), look[1], look[2]), 'saya', 'linear') for i in range(54)], hold=True, blend_in=0)


if __name__ == '__main__':
    yard(), crossing()
