"""Writes Kasumi Miwa's (New Shadow Style) animation clips from SWORD paths. Run: python3 tools/gen_miwa_anims.py

Every move is authored as what the katana does, not as arm angles: at each key, where the grip is, which way the blade
points and which way its edge faces, plus the body under it. tools/sword_ik.py solves both arms to hold the sword there
(one hand, two hands on the hilt, or the right hand on the sheathed hilt and the left on the scabbard), densely sampled
along the path so the blade travels real arcs, the hips lead and the hands follow. Timing follows the moves' server ticks
(1 tick = 50 ms; docs/MIWA_KIT_PROMPT.md, the melee's startup ticks for the M1s).

Swordsmanship (iaido / kenjutsu), the reference for every path:
  * kamae: a low stance, right foot forward, the right hand resting on the hilt at the left hip, the left on the scabbard;
  * nukitsuke: the hips turn first, the blade leaves the scabbard edge-up/out and cuts level in a few frames, the arm
    ending fully extended; zanshin: a dead-still hold after the cut; chiburi: the flick that clears the blade; noto: the
    sword slid home along the left hand;
  * cuts: kesa-giri (shoulder to opposite hip), gyaku-kesa (rising), yoko (level), shomen (straight down from jodan);
    the edge always leads, the blade accelerates through the target and decelerates after, never stopping at contact.

Space for authors: (right, up, forward) in pixels above the ground between the feet (shoulders ~22 up, chest ~17,
waist ~12); directions as (right, up, forward) vectors.
"""
import json
import math
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import sword_ik as ik  # noqa: E402
from anim_author import arm, body, leg, pose  # noqa: E402

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'jjk', 'animations', 'miwa')
os.makedirs(OUT, exist_ok=True)
STEP = 25  # ms between solved samples on fast stretches


# ---- The sheathed sword (where the hilt and scabbard sit at the left hip, riding the chest) ------------------------

_REST = ik.fk({})
_CHEST_INV = np.linalg.inv(_REST['chest'])
# The scabbard as client/render/YutaGearLayer draws it for New Shadow Style: its mouth at the front left of the sash
# (chest frame + (2.2, 1, -3.4) px), turned Rx(177) Ry(-28); the blade runs down its -z, the handle stands out of it.
_MOUTH_REST = np.array([2.2, 9.0, -3.4])
_SHEATH_DIR_REST = ik.rot([177, 0, 0]) @ ik.rot([0, -28, 0]) @ np.array([0.0, 0, -1])  # (PoseStack: XP then YP)
_HILT_REST = _MOUTH_REST - _SHEATH_DIR_REST * 2.6
_SAYA_REST = _MOUTH_REST + _SHEATH_DIR_REST * 2.8


def _in_chest(world, p):
    q = _CHEST_INV @ np.append(p, 1)
    return (world['chest'] @ q)[:3]


def sheath(world):
    """(hilt grip point, blade direction in the scabbard, saya point for the left hand) for this body pose."""
    rot = world['chest'][:3, :3] @ _CHEST_INV[:3, :3]
    return _in_chest(world, _HILT_REST), rot @ _SHEATH_DIR_REST, _in_chest(world, _SAYA_REST)


# ---- Keys ------------------------------------------------------------------------------------------------------------

class K:
    """One key: time, how the body is, and what the hands do.

    sword: None for the sheathed hilt, or (grip, blade, edge) in author space (grip relative to the root's own offset).
    left:  'saya' (on the scabbard), 'two' (on the handle below the right hand) or a pose dict for a free left arm.
    """

    def __init__(self, t, bod, sword=None, left='saya', ease='inout'):
        self.t, self.body, self.sword, self.left, self.ease = t, bod, sword, left, ease


def ease(u, kind):
    if kind == 'linear':
        return u
    if kind == 'in':      # accelerating into the key (the cut)
        return u ** 2.2
    if kind == 'out':     # decelerating into the key (follow-through, settles)
        return 1 - (1 - u) ** 2.2
    if kind == 'snap':    # nearly all the travel at the very end (a draw leaving the scabbard)
        return u ** 3.5
    return u * u * (3 - 2 * u)


def lerp_pose(a, b, u):
    out = {}
    for bone in set(a) | set(b):
        va, vb = a.get(bone), b.get(bone)
        if va is None or vb is None:
            out[bone] = va or vb
            continue
        out[bone] = {}
        for ch in set(va) | set(vb):
            x, y = va.get(ch, vb.get(ch)), vb.get(ch, va.get(ch))
            out[bone][ch] = [p + (q - p) * u for p, q in zip(x, y)]
    return out


def slerp(a, b, u):
    a, b = a / np.linalg.norm(a), b / np.linalg.norm(b)
    d = max(-1.0, min(1.0, float(np.dot(a, b))))
    th = math.acos(d)
    if th < 1e-4:
        return a
    return (math.sin((1 - u) * th) * a + math.sin(u * th) * b) / math.sin(th)


def root_offset(bod):
    p = bod.get('root', {}).get('pos', [0, 0, 0])
    return np.array([-p[0], -p[1], -p[2]])


def ext(direction, dist=8.6):
    """A grip at arm's length from the right shoulder in ``direction`` (author vector): full extension that is truly
    reachable however the body is turned."""
    d = np.array(direction, float)
    d /= np.linalg.norm(d)

    def at(bod):
        w = ik.fk(bod)
        sh = ik.to_author(w['rightArm'][:3, 3] + w['chest'][:3, :3] @ ik.SHIFT['right'])
        # (Keys are relative to the root's own offset, which concrete() adds back.)
        return tuple(sh + d * dist - root_author(bod))
    return at


def root_author(bod):
    p = bod.get('root', {}).get('pos', [0, 0, 0])
    return np.array([p[0], p[1], p[2]])


def concrete(k, bod):
    """The key's right-hand target (model space point, blade dir, edge dir or None) and left-hand target."""
    world = ik.fk(bod)
    hilt, sdir, saya = sheath(world)
    if k.sword is None:
        right = (hilt, sdir, None)
    else:
        g, b, e = k.sword
        if callable(g):
            g = g(bod)
        right = (ik.from_author(g) + root_offset(bod), ik.dir_from_author(b), ik.dir_from_author(e) if e is not None else None)
    if k.left == 'saya':
        left = ('pt', saya, sdir)
    elif k.left == 'two':
        left = ('two',)
    else:
        left = ('free', k.left)
    return right, left


def arc_point(a, b, u, center):
    """Between two grip points along an arc round the body's vertical axis (cuts sweep round the body, not through it)."""
    ra, rb = a - center, b - center
    ha, hb = ra[1], rb[1]
    fa, fb = np.array([ra[0], ra[2]]), np.array([rb[0], rb[2]])
    la, lb = np.linalg.norm(fa), np.linalg.norm(fb)
    if la < 1.5 or lb < 1.5:
        return a + (b - a) * u
    aa, ab = math.atan2(fa[1], fa[0]), math.atan2(fb[1], fb[0])
    da = (ab - aa + math.pi) % (2 * math.pi) - math.pi
    ang = aa + da * u
    r = la + (lb - la) * u
    h = ha + (hb - ha) * u
    return center + np.array([math.cos(ang) * r, h, math.sin(ang) * r])


ONLY = set(a for a in sys.argv[1:] if not a.startswith('-'))

_NOTO_GRIP = (7.5, 11.0, 7.0)


def sheathed_spans(keys, duration):
    """The clip times (ms) when the sword is in its scabbard as far as anyone can see: the hand resting on the sheathed
    hilt, and the last slide home from the scabbard's mouth (noto). The client draws the sheathed sword then, never the
    held one, so no blade shows through the scabbard (client/render/YutaGearLayer)."""
    out = []
    for i, a in enumerate(keys):
        b = keys[i + 1] if i + 1 < len(keys) else None
        if b is None:
            if a.sword is None:
                out.append([a.t, duration])
            continue
        if b.sword is None:
            near_mouth = a.sword is not None and np.linalg.norm(np.array(a.sword[0], float) - np.array(_NOTO_GRIP)) < 1.6
            if a.sword is None or near_mouth:
                out.append([a.t, b.t])
            else:
                # Any other way back into the scabbard: sheathed for its last half (the blade gone in by then).
                out.append([(a.t + b.t) / 2, b.t])
    merged = []
    for sp in out:
        if merged and sp[0] <= merged[-1][1] + 1e-6:
            merged[-1][1] = max(merged[-1][1], sp[1])
        else:
            merged.append(list(sp))
    return [[int(round(x)), int(round(y))] for x, y in merged]


def build(name, duration, keys, loop=None, hold=False, priority='SPECIAL', blend_in=40, blend_out=150, tremble=None, step=STEP,
          slash=None, hide_blade=None, layer=None):
    if ONLY and name not in ONLY:
        return None
    keys = sorted(keys, key=lambda k: k.t)
    spans = sheathed_spans(keys, duration)
    if os.environ.get('SPANS_ONLY'):
        # Only refresh the sheathed spans in the clip already written (no re-solve).
        path = os.path.join(OUT, name + '.json')
        with open(path) as f:
            data = json.load(f)
        if spans:
            data['sheathed'] = spans
        else:
            data.pop('sheathed', None)
        with open(path, 'w') as f:
            json.dump(data, f, separators=(',', ':'))
        print('%-22s sheathed %s' % (name, spans))
        return None
    times = []
    for a, b in zip(keys, keys[1:]):
        span = b.t - a.t
        fast = span <= 260 or b.ease in ('in', 'snap')
        n = max(1, int(round(span / (step if fast else 50))))
        times += [a.t + span * i / n for i in range(n)]
    times.append(keys[-1].t)
    center = ik.from_author((0, 17, 0))
    prior = {}
    out = []
    worst = [0.0, 0.0, 0.0]
    slash_samples = []
    if slash:
        # Sample the strike densely (every 4 ms) so the baked slash follows the arc, not the keys.
        extra = [slash[0] + (slash[1] - slash[0]) * i / 12 for i in range(13)]
        times = sorted(set([round(x, 3) for x in times + extra]))
    for t in times:
        i = max(j for j in range(len(keys)) if keys[j].t <= t + 1e-6)
        a = keys[i]
        b = keys[min(i + 1, len(keys) - 1)]
        u = 0.0 if b.t == a.t else (t - a.t) / (b.t - a.t)
        u = ease(u, b.ease)
        bod = lerp_pose(a.body, b.body, u)
        (pa, da, ea), la = concrete(a, bod)
        (pb, db, eb), lb = concrete(b, bod)
        grip = arc_point(pa, pb, u, center)
        blade = slerp(da, db, u)
        edge = None
        if ea is not None and eb is not None:
            edge = slerp(ea, eb, u)
        elif eb is not None:
            edge = eb
        elif ea is not None:
            edge = ea
        xr, er = ik.solve_arm(bod, 'right', grip, blade, edge, prior.get('right'))
        worst[0] = max(worst[0], er[0])
        worst[1] = max(worst[1], er[1])
        prior['right'] = xr
        arms = ik._unpack('right', xr)
        lk = la if u < 0.5 else lb
        lpose = None
        if la[0] == 'pt' and lb[0] == 'pt':
            target = la[1] + (lb[1] - la[1]) * u
            ldir = slerp(la[2], lb[2], u)
        elif lk[0] == 'two' or (la[0] == 'two' and lb[0] == 'two'):
            target, ldir = grip - blade * ik.TWO_HAND_GAP, blade
        elif lk[0] == 'pt':
            target, ldir = lk[1], lk[2]
        else:
            target = None
            lpose = lerp_pose(la[1] if la[0] == 'free' else lb[1], lb[1] if lb[0] == 'free' else la[1], u)
        # A hand moving between the scabbard and the handle travels: blend its target across the change.
        if target is not None and la[0] != lb[0] and 'free' not in (la[0], lb[0]):
            def tgt(spec):
                return (spec[1], spec[2]) if spec[0] == 'pt' else (grip - blade * ik.TWO_HAND_GAP, blade)
            (t0, d0), (t1, d1) = tgt(la), tgt(lb)
            target, ldir = t0 + (t1 - t0) * u, slerp(d0, d1, u)
        b2 = dict(bod)
        b2.update(arms)
        if target is not None:
            xl, el = ik.solve_arm(b2, 'left', target, ldir, None, prior.get('left'), w_dir=6.0)
            worst[2] = max(worst[2], el[0])
            prior['left'] = xl
            arms.update(ik._unpack('left', xl))
        elif lpose:
            arms.update(lpose)
        frame = dict(bod)
        frame.update(arms)
        out.append({'t': int(round(t)), 'bones': ik.rounded(frame)})
        if slash and slash[0] - 1e-6 <= t <= slash[1] + 1e-6:
            wv = ik.fk(frame)
            # (Kept above the ground: model y 24 is the floor under her feet.)
            b_, c_ = ik.miwa_edge(wv, 0.45), ik.miwa_edge(wv, 1.0)
            b_[1], c_[1] = min(b_[1], 23.0), min(c_[1], 23.5)
            slash_samples.append((t, b_, c_))
    # Dense keys, linear between them: the shape of the motion lives in the samples.
    for k in out:
        for v in k['bones'].values():
            v['ease'] = 'LINEAR'
    data = {'name': name, 'duration': duration, 'blendIn': blend_in, 'blendOut': blend_out, 'priority': priority}
    if hold:
        data['hold'] = True
    if layer:
        data['layer'] = layer
    if loop:
        data.update({'loop': True, 'loopStart': loop[0], 'loopEnd': loop[1]})
    if tremble:
        data['tremble'] = tremble
    if slash_samples:
        # The cut as the blade's edge swept it (model px, inner edge point and the point's own), drawn whole the moment
        # the strike starts (client/render/BladeTrail): the sword moves too fast to be seen, the slash is what shows.
        data['slash'] = {'t': [round(a, 1) for a, _, _ in slash_samples],
                         'base': [ik.r1(b) for _, b, _ in slash_samples], 'tip': [ik.r1(c) for _, _, c in slash_samples]}
    if hide_blade:
        data['hideBlade'] = list(hide_blade)
    if spans:
        data['sheathed'] = spans
    data['authored'] = 'tools/gen_miwa_anims.py (sword paths solved by tools/sword_ik.py)'
    data['keys'] = out
    with open(os.path.join(OUT, name + '.json'), 'w') as f:
        json.dump(data, f, separators=(',', ':'))
    print('%-22s %3d keys  worst: grip %.1f px, blade %.0f deg, left hand %.1f px' % (name, len(out), *worst))
    return out


# ---- Bodies ----------------------------------------------------------------------------------------------------------

def _sole(p, side):
    m = ik.fk(p)[side + 'Foot']
    return max((m @ np.array([0, 2, z, 1]))[1] for z in (-2, 0, 2))


_PLANTED = {}


def stance_body(depth=1.0, breath=0.0, twist=24.0):
    """Iai-goshi, the deep draw: sunk low over a deeply bent front (right) knee, the back leg stretched long behind,
    the hips square and low, the chest folded forward over the scabbard, the left hip turned to it, eyes up on them.
    Both soles stay planted: the drop and the back thigh are solved for each depth. ``breath`` is ignored: she is dead
    still in it."""
    key = (round(depth, 3), round(twist, 2))
    if key not in _PLANTED:
        from scipy.optimize import brentq

        def make(c, lt):
            p = pose(body(twist=twist, lean=4, crouch=c, head_down=-16, head_turn=-twist * 0.4),
                     leg('right', -85 * depth, 115 * depth, 6, -6), leg('left', lt, 20 * depth, 6, 10))
            p['chest'] = {'rot': [2 + 14 * depth, twist, 0]}
            return p
        c = brentq(lambda c: _sole(make(c, 30), 'right') - 24, -3, 16)
        lt = brentq(lambda lt: _sole(make(c, lt), 'left') - 24, -10, 89)
        _PLANTED[key] = make(c, lt)
    return {k: dict(v) for k, v in _PLANTED[key].items()}


def guard_body(twist=-6.0, crouch=1.6):
    """Chudan: upright and square, knees soft, the sword's point at their throat."""
    return pose(body(twist=twist, lean=4, crouch=crouch, head_down=2), leg('right', -16, 18, 3, -4), leg('left', 14, 16, 3, 6))


def cut_body(twist, lean=8.0, crouch=2.4, fwd=0.0, lunge=1.0):
    return pose(body(twist=twist, lean=lean, crouch=crouch, fwd=fwd, head_down=4, head_turn=-twist * 0.3),
                leg('right', -28 * lunge, 30 * lunge, 4, -6), leg('left', 26 * lunge, 22 * lunge, 4, 8))


def air_body(twist, tuck=1.0):
    return pose(body(twist=twist, lean=10, crouch=0.5, head_down=4, head_turn=-twist * 0.3),
                leg('right', -40 * tuck, 70 * tuck, 6, 0), leg('left', -10 * tuck, 80 * tuck, 6, 0))


# Chudan no kamae: two hands, point forward and up at the throat, edge down.
CHUDAN = ((1.0, 14.0, 9.0), (0.0, 0.42, 1.0), (0.0, -1.0, 0.3))


def chudan(t, ease='inout', twist=-6.0):
    return K(t, guard_body(twist), CHUDAN, 'two', ease)


# ---- 2 · the stance and the draws ------------------------------------------------------------------------------------

def stance_clips():
    # Sinks into the deep draw and then holds it dead still: no breathing, no tremble.
    keys = [K(0, guard_body(), CHUDAN, 'two'), K(110, stance_body(1.08), None, 'saya', 'in'), K(220, stance_body(), None, 'saya', 'out'),
            K(400, stance_body(), None, 'saya', 'linear'), K(1700, stance_body(), None, 'saya', 'linear')]
    build('miwa_stance', 1700, keys, loop=(400, 1700), blend_in=60, step=50)

    def draw(name, deep, dur, hold_to, perfect=False):
        d = 1.15 if deep else 1.0
        tw = 1.25 if deep else 1.0
        build(name, dur, [
            K(0, stance_body(d), None, 'saya'),
            # The hips turn first and the handle slides forward out of the scabbard, edge up.
            K(40, stance_body(d, twist=8), ((-3.0, 14.0, 6.5), (-0.55, -0.35, 0.76), (0.0, 1.0, 0.2)), 'saya', 'snap'),
            # The blade clears and cuts level across the front, the edge leading.
            K(75, cut_body(-12 * tw, crouch=3.4 * d), (ext((-0.25, -0.4, 0.88), 7.6), (-0.35, 0.02, 0.94), (0.94, 0.0, 0.35)), 'saya', 'in'),
            K(105, cut_body(-32 * tw, crouch=3.6 * d, fwd=1.5), (ext((0.45, -0.35, 0.82), 8.2), (0.65, 0.03, 0.76), (0.76, 0.0, -0.65)), 'saya', 'linear'),
            # Follow-through to full extension, decelerating; the left hand pulls the scabbard back (saya-biki).
            K(190, cut_body(-44 * tw, crouch=3.8 * d, fwd=2.0), (ext((0.92, -0.32, 0.25)), (0.99, 0.05, 0.1), (0.1, 0.0, -0.99)), 'saya', 'out'),
            # Zanshin: dead still.
            K(hold_to, cut_body(-45 * tw, crouch=3.8 * d, fwd=2.0), (ext((0.92, -0.3, 0.24)), (0.99, 0.06, 0.08), (0.08, 0.0, -0.99)), 'saya', 'linear'),
            chudan(dur, 'inout'),
        ], blend_in=0, step=20 if perfect else STEP)

    draw('miwa_draw', False, 820, 420)
    draw('miwa_perfect_draw', True, 1150, 700, perfect=True)


# ---- R in the stance: the parry --------------------------------------------------------------------------------------

def parry_clips():
    build('miwa_parry_ready', 400, [
        K(0, stance_body(), None, 'saya'),
        # The thumb eases the guard off the mouth (koiguchi no kirikata): the hilt a finger forward.
        K(90, stance_body(1.05, twist=14), ((-3.4, 13.4, 4.6), (-0.1, -0.55, -0.83), None), 'saya', 'out'),
        K(400, stance_body(1.05, twist=14), ((-3.4, 13.4, 4.6), (-0.1, -0.55, -0.83), None), 'saya', 'linear'),
    ], hold=True, blend_in=0, step=50)
    build('miwa_parry', 560, [
        K(0, stance_body(1.05, twist=14), ((-3.4, 13.4, 4.6), (-0.1, -0.55, -0.83), None), 'saya'),
        # Drawn straight up into an upright block in front of her (uke-nagashi), the blade's flat taking the blow.
        K(55, cut_body(-6, crouch=2.6), ((0.5, 20.0, 8.0), (-0.25, 0.94, 0.2), (0.0, 0.0, 1.0)), 'saya', 'snap'),
        K(120, cut_body(-10, crouch=2.8, fwd=-0.5), ((1.5, 21.0, 7.0), (-0.45, 0.85, 0.2), (0.3, 0.0, 1.0)), 'two', 'out'),
        K(260, cut_body(-10, crouch=2.8, fwd=-0.5), ((1.5, 21.0, 7.0), (-0.45, 0.85, 0.2), (0.3, 0.0, 1.0)), 'two', 'linear'),
        chudan(560),
    ], blend_in=0)


# ---- 1 · Rising Draw and the scabbard --------------------------------------------------------------------------------

def scabbard_clips():
    build('miwa_rising_draw', 700, [
        K(0, stance_body(), None, 'saya'),
        K(40, stance_body(twist=10), ((-3.0, 13.0, 6.0), (-0.5, -0.6, 0.62), (0.0, 0.6, 0.8)), 'saya', 'snap'),
        # Gyaku-kesa from the scabbard: low left up through them to high right, the body rising into the leap.
        K(90, cut_body(-14, crouch=1.5), ((1.0, 17.0, 10.5), (0.2, 0.55, 0.81), (0.2, 0.8, -0.5)), 'saya', 'in'),
        K(150, pose(body(twist=-26, lean=-6, crouch=-1.0, head_down=-16), leg('right', -45, 50, 4), leg('left', 10, 70, 4)),
          ((6.0, 27.0, 4.0), (0.35, 0.93, -0.05), (0.3, 0.0, -0.95)), 'saya', 'out'),
        K(420, air_body(-20), ((5.0, 26.0, 4.0), (0.3, 0.94, -0.1), (0.3, 0.0, -0.95)), 'saya', 'linear'),
        chudan(700),
    ], blend_in=0)
    # The scabbard thrown sidearm by the left hand; the right holds the drawn sword low and ready.
    low = ((5.0, 12.0, 6.0), (0.15, -0.25, 0.96), (0.0, -1.0, 0.2))
    build('miwa_scabbard_throw', 560, [
        K(0, guard_body(), CHUDAN, 'two'),
        K(110, cut_body(26, crouch=2.0), low, pose(arm('left', -30, -60, 70, -50, 0)), 'out'),
        K(180, cut_body(-22, crouch=2.0, fwd=1.5), low, pose(arm('left', -92, 40, 0, -4, -20)), 'in'),
        K(300, cut_body(-18, crouch=2.0, fwd=1.0), low, pose(arm('left', -70, 20, 10, -30, 0)), 'out'),
        chudan(560),
    ])


# ---- 3 · Passing Cut -------------------------------------------------------------------------------------------------

def passing_clips():
    trail = (ext((0.8, -0.55, -0.25)), (0.62, -0.18, -0.76), (-0.76, 0.0, -0.62))
    lunge = pose(body(twist=-46, lean=16, crouch=5.0, fwd=3.0, head_turn=34), leg('right', -56, 58, 8, -8), leg('left', 40, 30, 8, 10))
    build('miwa_passing_cut', 860, [
        K(0, stance_body(1.1), None, 'saya'),
        K(60, stance_body(1.25, twist=10), ((-3.0, 13.0, 6.5), (-0.55, -0.4, 0.73), (0.0, 1.0, 0.2)), 'saya', 'in'),
        # (She passes through on the 100 ms tick.) Already through: the blade trailing back past them, low and still.
        K(105, lunge, trail, 'saya', 'snap'),
        K(400, lunge, (ext((0.8, -0.56, -0.24)), (0.63, -0.2, -0.75), (-0.75, 0.0, -0.63)), 'saya', 'linear'),
        # Chiburi: a sharp flick down and out to the right that clears the blade.
        K(470, cut_body(-30, crouch=3.0), ((9.0, 15.0, 6.0), (0.35, 0.3, 0.88), (0.0, -1.0, 0.0)), 'saya', 'out'),
        K(530, cut_body(-26, crouch=2.8), ((8.0, 11.0, 7.0), (0.3, -0.55, 0.78), (0.0, -0.8, -0.6)), 'saya', 'in'),
        chudan(860),
    ], blend_in=0)


# ---- 4 · Piercing Thrust (id piercing_flurry) -------------------------------------------------------------------------

def flurry_clips():
    # One big thrust: she draws into a coil, the sword drawn back level past her right hip, point at them, the body
    # wound and sunk; gathers; then explodes into a long lunge and drives the blade in to the hilt (contact on the 300 ms
    # tick), and holds it lodged, grinding a quarter turn (held until the kick: the server decides how long).
    coil_b = pose(body(twist=30, lean=4, crouch=3.6, head_down=-10, head_turn=-12), leg('right', -40, 50, 5, -6), leg('left', 30, 40, 5, 8))
    gather_b = pose(body(twist=36, lean=6, crouch=4.2, head_down=-12, head_turn=-14), leg('right', -44, 58, 5, -6), leg('left', 32, 46, 5, 8))
    lodge_b = cut_body(-18, lean=16, crouch=3.4, fwd=3.6, lunge=1.3)
    coil = ((4.5, 15.0, -1.0), (-0.08, 0.04, 1.0), (0.0, -1.0, 0.0))
    gathered = ((5.0, 14.6, -2.2), (-0.1, 0.03, 1.0), (0.0, -1.0, 0.0))
    sunk = ((0.5, 15.0, 15.5), (0.0, -0.08, 1.0), (0.0, -1.0, 0.0))
    turned = ((0.6, 15.2, 15.2), (0.0, -0.06, 1.0), (0.55, -0.83, 0.0))
    build('miwa_flurry', 1000, [
        K(0, stance_body(), None, 'saya'),
        K(130, coil_b, coil, 'two', 'out'),
        K(250, gather_b, gathered, 'two', 'inout'),
        K(300, lodge_b, sunk, 'two', 'snap'),
        K(450, lodge_b, turned, 'two', 'out'),
        K(1000, lodge_b, turned, 'two', 'linear'),
    ], hold=True, blend_in=0, step=20)
    # The kick off the blade, emphasised: the knee comes all the way up to her chest, the foot planted on theirs (the
    # kick's contact on the 150 ms tick, and the bite holds it straining), then the hip drives through, the leg snapping
    # out straight as she leans far back and the arms rip the blade out along its own line, the yank carrying it up over
    # her right shoulder; the foot hangs out a beat; chiburi; noto.
    chamber = pose(body(twist=-8, lean=6, crouch=1.8, head_down=8), leg('right', -118, 124, 2, -8), leg('left', 16, 26, 3, 6))
    kick = pose(body(twist=6, lean=-24, crouch=0.6, head_down=10), leg('right', -104, 0, 2, -14), leg('left', 12, 14, 3, 6))
    reel = pose(body(twist=16, lean=-14, crouch=1.0, head_down=-2), leg('right', -70, 20, 3, -10), leg('left', 14, 16, 3, 6))
    sheathe_hilt = None
    build('miwa_flurry_kick', 940, [
        K(0, lodge_b, turned, 'two'),
        K(150, chamber, ((0.6, 15.0, 13.0), (0.0, -0.04, 1.0), (0.4, -0.9, 0.0)), 'two', 'out'),
        # The rip: grip hauled back to her hip along the blade's line as the foot drives them off it.
        K(210, kick, ((4.8, 14.0, 1.0), (0.12, 0.12, 1.0), (0.0, -1.0, 0.0)), 'two', 'in'),
        # The yank's momentum carries the blade on up and back over her shoulder; the leg still out.
        K(290, kick, ((5.5, 18.0, 1.0), (0.3, 0.88, -0.36), (0.3, 0.3, 0.9)), 'two', 'out'),
        K(380, reel, ((6.5, 18.0, 2.0), (0.35, 0.72, 0.6), (0.0, 0.6, -0.8)), 'two', 'inout'),
        # Chiburi, then noto: the sword slid home (it is sheathed on the 550 ms tick).
        K(450, cut_body(-24, crouch=2.4), ((8.0, 16.0, 6.0), (0.3, 0.35, 0.88), (0.0, -1.0, 0.0)), 'saya', 'in'),
        K(500, cut_body(-22, crouch=2.4), ((7.5, 11.0, 7.0), (0.3, -0.6, 0.74), (0.0, -0.7, -0.7)), 'saya', 'in'),
        K(550, stance_body(0.6, twist=12), sheathe_hilt, 'saya', 'inout'),
        K(940, stance_body(0.4, twist=8), None, 'saya', 'out'),
    ], blend_in=0, step=25)


# ---- R · Iai Step ----------------------------------------------------------------------------------------------------

def step_clips():
    for side, (lean_x, roll) in {'left': (0, -16), 'right': (0, 16), 'back': (-14, 0), 'forward': (16, 0)}.items():
        low = pose(body(twist=16, lean=8 + lean_x, crouch=4.0, roll=roll * 0.6, head_down=-6),
                   leg('right', -30, 44, 6, -6), leg('left', 26, 40, 6, 8))
        build('miwa_step_' + side, 420, [
            K(0, stance_body(0.6), None, 'saya'),
            K(60, low, None, 'saya', 'out'),
            K(230, low, None, 'saya', 'linear'),
            K(420, stance_body(0.6), None, 'saya', 'inout'),
        ], blend_in=20, step=50)


# ---- M1s: two-handed cuts timed to the shared melee (contact on the startup tick) ------------------------------------

HASSO = ((6.0, 24.0, 3.0), (0.3, 0.86, -0.4), (0.4, 0.3, 0.86))
JODAN = ((1.0, 28.5, 2.0), (0.0, 0.62, -0.78), (0.0, 0.78, 0.62))


# Her M1 ready stance: hand on the sheathed hilt, low, turned a little to the scabbard.
M1_READY = None


def m1_clips():
    """Every M1 is a draw-cut (iai): her hand on the sheathed hilt, a beat of stillness, then the blade drawn straight into
    a cut that crosses from its start through them to the far end of the arc in about 50 ms (a blur only the trail
    records), held a moment, and slid home (noto) before the next swing can come: the server sheathes it on the
    clip's sheath tick (MiwaCombat#katanaSwing), drawing and sheathing sounds each time. The combo's timing is the
    shared melee's, unchanged: only the cut itself got faster."""
    global M1_READY
    M1_READY = stance_body(0.6, twist=22)
    # Held between the swings of a chain, until it ends (MiwaCombat): the same stance, dead still.
    build('miwa_m1_ready', 1000, [K(0, M1_READY, None, 'saya'), K(1000, M1_READY, None, 'saya', 'linear')],
          hold=True, priority='ATTACK', blend_in=0, blend_out=160, step=50, layer='UPPER_BODY')
    # Her legs through a ground chain (the client lays these under the upper-body swings, ClientAnimations#stance):
    # planted in the stance, or, walking, a slow suriashi: the front foot slides forward, the back foot draws up after it,
    # low and level the whole time.
    build('miwa_m1_legs_idle', 1000, [K(0, M1_READY, None, 'saya'), K(1000, M1_READY, None, 'saya', 'linear')],
          loop=(0, 1000), priority='ATTACK', blend_in=0, step=100, layer='LOWER_BODY')

    def shuffled(front, back, bob):
        p = stance_body(0.6, twist=22)
        p = {k: {kk: list(vv) for kk, vv in v.items()} for k, v in p.items()}
        p['rightThigh']['rot'][0] += front
        p['rightShin']['rot'][0] -= front * 0.6
        p['leftThigh']['rot'][0] += back
        p['leftShin']['rot'][0] += abs(back) * 0.5
        p['root']['pos'][1] += bob
        return p
    build('miwa_m1_legs_walk', 900, [
        K(0, shuffled(0, 0, 0), None, 'saya'),
        K(225, shuffled(-14, 6, 0.3), None, 'saya', 'inout'),
        K(450, shuffled(-6, -10, 0.0), None, 'saya', 'inout'),
        K(675, shuffled(4, -4, 0.3), None, 'saya', 'inout'),
        K(900, shuffled(0, 0, 0), None, 'saya', 'inout'),
    ], loop=(0, 900), priority='ATTACK', blend_in=0, step=75, layer='LOWER_BODY')
    FAST_IN, FAST_OUT = 16, 20
    NOTO = ((7.5, 11.0, 7.0), (0.3, -0.6, 0.74), (0.0, -0.7, -0.7))

    def wind_body(tw):
        return pose(body(twist=tw, lean=-6, crouch=1.2, head_down=-6, head_turn=-tw * 0.3), leg('right', -20, 20, 4, -4), leg('left', 18, 18, 4, 6))

    def sink_body(tw, deep=1.0, fwd=3.5):
        return pose(body(twist=tw, lean=14 + 12 * deep, crouch=3.2 + 2.2 * deep, fwd=fwd, head_down=6, head_turn=-tw * 0.3),
                    leg('right', -34 - 14 * deep, 36 + 22 * deep, 5, -6), leg('left', 28 + 8 * deep, 24 + 10 * deep, 5, 8))

    def iai(name, dur, contact, start, through, end, sheath_ms, air=False, hold=70, prio='ATTACK', blend_in=30,
            ready=None, left_through='two', layer=None):
        """start / through / end: (grip, blade, edge, body) at the start of the arc, at contact, at its far end. Her body
        barely moves: only the arm flashes out through the arc and back (the sword hidden meanwhile, the slash baked
        from the solved arc); she is seen gripping the sheathed hilt, and again sliding it home."""
        del hold, sheath_ms
        # One ready stance, held dead still before and after every swing of the chain (and between swings by
        # miwa_m1_ready): only during the strike itself, while the sword is hidden, does the body shift at all.
        rest = ready if ready is not None else (air_body(0) if air else M1_READY)

        def still(tw):
            return air_body(tw * 0.4) if air else stance_body(0.6, twist=tw)
        keys = [
            K(0, rest, None, 'saya'),
            K(contact - 48, rest, None, 'saya', 'linear'),
            K(contact - FAST_IN, still(26), start[:3], left_through, 'linear'),
            K(contact, still(14), through[:3], left_through, 'linear'),
            K(contact + FAST_OUT, still(4), end[:3], left_through, 'out'),
            # Back at the mouth of the scabbard at once (the sword shows again here), and slid home.
            K(contact + 90, rest, NOTO, 'saya', 'inout'),
            K(contact + 145, rest, None, 'saya', 'in'),
            K(dur, rest, None, 'saya', 'linear'),
        ]
        build(name, dur, keys, priority=prio, blend_in=blend_in, blend_out=160, step=8,
              slash=(contact - FAST_IN, contact + FAST_OUT), hide_blade=(contact - 48, contact + 90), layer=layer)

    # Kesa-giri: over the right side of her head, diagonally through them, down past her left foot.
    over_r = (ext((0.32, 1.0, -0.12), 8.4), (0.25, 0.72, -0.64), (0.2, 0.55, 0.8), wind_body(30))
    kesa_thru = ((0.0, 17.0, 11.5), (-0.55, -0.35, 0.76), (-0.5, -0.8, -0.3), sink_body(-14, 0.4))
    feet_l = (ext((-0.42, -0.86, 0.3), 8.6), (-0.42, -0.86, 0.3), (-0.6, -0.1, -0.8), sink_body(-32, 1.0))
    # Gyaku-kesa: from down by her left foot, up through them, to over her right shoulder.
    gyaku_thru = ((1.0, 18.0, 11.5), (0.45, 0.55, 0.7), (0.3, 0.8, -0.5), sink_body(6, 0.3))
    over_r2 = (ext((0.3, 1.0, -0.15), 8.4), (0.3, 0.85, -0.43), (0.25, 0.3, -0.92), wind_body(24))
    # Yoko: the classic draw: out of the scabbard level across the front, left to right.
    yoko_l = ((-6.0, 15.0, 6.5), (-0.6, 0.0, 0.8), (0.8, 0.0, 0.6), cut_body(10, crouch=2.6))
    yoko_thru = ((1.0, 16.0, 11.5), (0.2, 0.02, 0.98), (0.98, 0.0, -0.2), cut_body(-14, crouch=3.0, fwd=1.5))
    yoko_r = (ext((0.92, -0.3, 0.25)), (0.99, 0.05, 0.1), (0.1, 0.0, -0.99), cut_body(-40, crouch=3.2, fwd=2.0))
    def edge_to(blade, motion):
        """The edge facing the way the blade moves (square to the blade)."""
        b = np.array(blade, float) / np.linalg.norm(blade)
        m = np.array(motion, float)
        e = m - np.dot(m, b) * b
        return tuple(np.round(e / np.linalg.norm(e), 3))

    # Do: level at the waist, from out on her right across to her left (a backhand draw).
    do_r = ((6.0, 14.5, 6.0), (0.85, 0.0, 0.5), edge_to((0.85, 0.0, 0.5), (-1, 0, 0.2)), cut_body(-10, crouch=2.6))
    do_thru = ((0.0, 14.5, 11.0), (-0.15, 0.0, 0.99), edge_to((-0.15, 0.0, 0.99), (-1, 0, 0)), cut_body(6, crouch=2.8))
    do_l = ((-7.0, 14.5, 5.0), (-0.9, 0.0, 0.4), edge_to((-0.9, 0.0, 0.4), (-0.3, 0, -1)), cut_body(24, crouch=2.8))
    # Kiriage: rising on the other diagonal, from down by her right foot up past her left shoulder.
    low_r = (ext((0.45, -0.85, 0.3), 8.6), (0.45, -0.85, 0.3), edge_to((0.45, -0.85, 0.3), (-0.6, 0.75, 0.3)), sink_body(-20, 0.8))
    kiri_thru = ((-1.0, 18.0, 11.5), (-0.45, 0.55, 0.7), edge_to((-0.45, 0.55, 0.7), (-0.6, 0.75, -0.2)), sink_body(4, 0.3))
    over_l = (ext((-0.3, 1.0, -0.15), 8.4), (-0.3, 0.85, -0.43), edge_to((-0.3, 0.85, -0.43), (-0.3, 0.4, -0.9)), wind_body(-10))
    # Reverse kesa: from over her left shoulder down through them to past her right foot.
    over_l2 = (ext((-0.32, 1.0, -0.12), 8.4), (-0.25, 0.72, -0.64), edge_to((-0.25, 0.72, -0.64), (0.4, 0.3, 0.9)), wind_body(-10))
    gk_thru = ((0.0, 17.0, 11.5), (0.55, -0.35, 0.76), edge_to((0.55, -0.35, 0.76), (0.5, -0.8, -0.3)), sink_body(10, 0.4))
    feet_r = (ext((0.42, -0.86, 0.3), 8.6), (0.42, -0.86, 0.3), edge_to((0.42, -0.86, 0.3), (0.6, -0.1, -0.8)), sink_body(-20, 1.0))
    # The chain never repeats a line: down-left diagonal, level right-to-left, rising up-left, straight down (finisher).
    iai('miwa_light_1', 440, 110, over_r, kesa_thru, feet_l, 300, layer='UPPER_BODY')
    iai('miwa_light_2', 440, 110, do_r, do_thru, do_l, 300, layer='UPPER_BODY')
    iai('miwa_light_3', 450, 110, low_r, kiri_thru, over_l, 300, layer='UPPER_BODY')
    # In the air: down-right diagonal, rising up-left, level left-to-right.
    iai('miwa_air_1', 410, 110, over_l2, gk_thru, feet_r, 300, air=True)
    iai('miwa_air_2', 410, 110, low_r, kiri_thru, over_l, 300, air=True)
    iai('miwa_air_3', 410, 110, yoko_l, yoko_thru, yoko_r, 300, air=True, left_through='saya')

    # The finisher: shomen, straight down from high over her head to the ground at her feet.
    over = (ext((0.05, 1.0, -0.22), 8.6), (0.0, 0.42, -0.91), (0.0, 0.91, 0.42), wind_body(4))
    shomen_thru = ((0.0, 15.5, 13.0), (0.0, -0.35, 0.94), (0.0, -0.94, -0.35), sink_body(-4, 0.5, fwd=4.5))
    ground = (ext((0.0, -0.8, 0.6), 8.6), (0.0, -0.88, 0.47), (0.0, -0.47, -0.88), sink_body(-4, 1.2, fwd=5.0))
    iai('miwa_light_4', 690, 150, over, shomen_thru, ground, 350, hold=110, layer='UPPER_BODY')
    iai('miwa_downslam', 610, 150, over, shomen_thru, ground, 350, air=True, hold=100)
    # The uppercut: a vertical rising draw from low to high.
    low = ((1.5, 10.0, 7.0), (0.0, -0.7, 0.7), (0.0, 0.7, 0.7), cut_body(-6, crouch=3.6))
    rise = ((1.0, 20.0, 10.0), (0.0, 0.72, 0.7), (0.0, 0.7, -0.72), cut_body(-4, lean=0, crouch=1.4, fwd=1.5))
    high = ((1.5, 28.0, 4.0), (0.0, 0.97, -0.25), (0.0, 0.25, 0.97), cut_body(-4, lean=-8, crouch=0.6, fwd=1.5))
    iai('miwa_uppercut', 620, 150, low, rise, high, 350, hold=100)
    # The sprint cut: running, a level draw-cut left to right as she passes.
    run = pose(body(twist=10, lean=22, crouch=2.6, fwd=2.0, head_down=-8), leg('right', -50, 60, 4), leg('left', 36, 40, 4))
    s_l = ((-6.0, 14.0, 7.0), (-0.8, 0.0, 0.6), (0.6, 0.0, 0.8), run)
    s_thru = ((2.0, 15.0, 12.0), (0.3, 0.02, 0.95), (0.95, 0.0, -0.3), cut_body(-24, lean=20, crouch=3.0, fwd=4.0, lunge=1.2))
    s_r = (ext((0.92, -0.3, 0.25)), (0.99, 0.05, 0.1), (0.1, 0.0, -0.99), cut_body(-44, lean=18, crouch=3.0, fwd=4.0, lunge=1.2))
    iai('miwa_sprint', 580, 150, s_l, s_thru, s_r, 350, hold=90, ready=run, left_through='saya')
    # The stomp: drawn straight up and stabbed down into someone on the ground.
    up = ((1.0, 24.0, 7.0), (0.0, -0.97, 0.25), (0.0, 0.25, 0.97), guard_body(0, crouch=1.0))
    stab = ((0.5, 12.0, 9.0), (0.0, -0.99, 0.1), (0.0, 0.1, 0.99), cut_body(0, lean=22, crouch=4.4, fwd=3.0))
    deep = ((0.5, 10.0, 9.0), (0.0, -0.99, 0.1), (0.0, 0.1, 0.99), cut_body(0, lean=26, crouch=5.0, fwd=3.0))
    iai('miwa_stomp', 570, 150, up, stab, deep, 350, hold=110)
    # (No heavy: holding M1 runs the chain. MiwaCharacter)
    # Finishing touches on the written clips: arms still through the cut, the head tucked (tools/miwa_m1_post.py).
    if not os.environ.get('SPANS_ONLY'):
        import miwa_m1_post
        for n in miwa_m1_post.CLIPS:
            if not ONLY or n in ONLY:
                miwa_m1_post.process(n)


def main():
    for old in os.listdir(OUT):
        if old.startswith('miwa_iktest'):
            os.remove(os.path.join(OUT, old))
    stance_clips()
    parry_clips()
    scabbard_clips()
    passing_clips()
    flurry_clips()
    step_clips()
    m1_clips()
    print('wrote', len(os.listdir(OUT)), 'clips to', os.path.normpath(OUT))


if __name__ == '__main__':
    main()
