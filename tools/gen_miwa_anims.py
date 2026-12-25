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
from anim_natural import Natural  # noqa: E402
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
    if in_saya(k):
        right = (hilt - sdir * SLIDE * slid(k), sdir, None)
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


SLIDE = 3.0   # px her right hand draws the sword along the scabbard at Saya(1) (client/render/YutaGear.MIWA_SLIDE)
BARE = 40.0   # ms the blade isn't drawn as it goes into the scabbard's mouth, or just after it comes out


class Saya:
    """The sword in its scabbard, slid ``out`` (0 home .. 1 as far as her arms take it) along it."""

    def __init__(self, out):
        self.out = out


def in_saya(k):
    return k.sword is None or isinstance(k.sword, Saya)


def slid(k):
    return k.sword.out if isinstance(k.sword, Saya) else 0.0


def with_slides(keys):
    """Every draw starts with the steel sliding out of the scabbard, and every noto ends with it sliding home: the keys
    authored as "point at the mouth" (NOTO) or straight from the hilt become slides along the scabbard."""
    keys = [K(k.t, k.body, k.sword, k.left, k.ease) for k in keys]
    out = []
    for i, k in enumerate(keys):
        nxt = keys[i + 1] if i + 1 < len(keys) else None
        prev = out[-1] if out else None
        at_mouth = k.sword is not None and not in_saya(k) and not callable(k.sword[0]) \
            and np.linalg.norm(np.array(k.sword[0], float) - np.array(_NOTO_GRIP)) < 1.6
        if at_mouth and nxt is not None and nxt.sword is None and prev is not None:
            # A long held cut lets go of its pose earlier, so the noto has time to be seen.
            before = out[-2].t if len(out) > 1 else prev.t
            if prev.ease == 'linear' and len(out) > 1:
                prev.t = min(prev.t, max(before + 10, nxt.t - 360))
            # Brought level across her waist, point to the left, then back over the scabbard's mouth: never down through the
            # floor or her own hips.
            span = nxt.t - prev.t
            out.append(K(prev.t + 0.3 * span, lerp_pose(prev.body, k.body, 0.7), ((3.6, 15.5, 10.0), (-0.9, 0.12, 0.42), (0.1, 1.0, 0.0)), 'saya', 'inout'))
            out.append(K(prev.t + 0.52 * span, k.body, Saya(1.0), 'saya', 'inout'))
            nxt.ease = 'inout'
            continue
        if prev is not None and prev.sword is None and not in_saya(k) and k.t - prev.t >= 50:
            u = 0.5
            out.append(K(prev.t + u * (k.t - prev.t), lerp_pose(prev.body, k.body, u * 0.8), Saya(1.0), 'saya', 'in'))
        out.append(k)
    return out


def sheathed_spans(keys, duration):
    """The clip times (ms) when the sword is in its scabbard (at rest, or sliding along it): the client draws it there,
    riding the scabbard, never in the hand. And the moments beside them when only its handle shows (BARE)."""
    spans, bare = [], []
    for i, a in enumerate(keys):
        b = keys[i + 1] if i + 1 < len(keys) else None
        if in_saya(a):
            end = duration if b is None else b.t if in_saya(b) else a.t
            if spans and a.t <= spans[-1][1] + 1e-6:
                spans[-1][1] = max(spans[-1][1], end)
            else:
                spans.append([a.t, end])
            if b is not None and not in_saya(b):
                bare.append([a.t, min(b.t, a.t + BARE)])
        elif b is not None and in_saya(b):
            bare.append([max(a.t, b.t - BARE), b.t])
    ints = lambda v: [[int(round(x)), int(round(y))] for x, y in v]
    return ints([x for x in spans if x[1] > x[0]]), ints(bare)


def build(name, duration, keys, loop=None, hold=False, priority='SPECIAL', blend_in=40, blend_out=150, tremble=None, step=STEP,
          slash=None, hide_blade=None, layer=None):
    if ONLY and name not in ONLY:
        return None
    keys = with_slides(sorted(keys, key=lambda k: k.t))
    spans, bare = sheathed_spans(keys, duration)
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

    def segment(t):
        i = max([j for j in range(len(keys)) if keys[j].t <= t + 1e-6] or [0])
        a, b = keys[i], keys[min(i + 1, len(keys) - 1)]
        return a, b, ease(0.0 if b.t == a.t else max(0.0, (t - a.t) / (b.t - a.t)), b.ease)

    def body_at(t):
        a, b, u = segment(t)
        return lerp_pose(a.body, b.body, u)

    def blade_at(t, bod):
        a, b, u = segment(t)
        (pa, da, ea), _ = concrete(a, bod)
        (pb, db, eb), _ = concrete(b, bod)
        edge = slerp(ea, eb, u) if ea is not None and eb is not None else eb if ea is None else ea
        return arc_point(pa, pb, u, center), slerp(da, db, u), edge
    natural = Natural(name, duration, keys, loop, body_at, blade_at, in_saya)
    out = []
    worst = [0.0, 0.0, 0.0]
    slash_samples = []
    if slash:
        # Sample the strike densely (every 4 ms) so the baked slash follows the arc, not the keys.
        extra = [slash[0] + (slash[1] - slash[0]) * i / 12 for i in range(13)]
        times = sorted(set([round(x, 3) for x in times + extra]))
    for t in times:
        a, b, u = segment(t)
        bod = natural.body(t)
        la, lb = concrete(a, bod)[1], concrete(b, bod)[1]
        grip, blade, edge = natural.blade(t, *blade_at(t, bod))
        xr, er = ik.solve_arm(bod, 'right', grip, blade, edge, prior.get('right'))
        worst[0] = max(worst[0], er[0])
        if os.environ.get('IKDBG') and (er[0] > 3 or er[1] > 8):
            print('   miss t=%d grip %.1f px blade %.0f deg  target %s dir %s' % (t, er[0], er[1], np.round(ik.to_author(grip - root_offset(bod)), 1), np.round(blade, 2)))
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
    if bare:
        data['bare'] = bare
    if any(slid(k) for k in keys):
        curve = []
        for t in sorted(set(times)):
            a, b, u = segment(t)
            if in_saya(a) and (in_saya(b) or u < 1e-6):
                curve.append([round(t, 1), round(slid(a) + (slid(b) - slid(a)) * u, 3) if in_saya(b) else slid(a)])
            elif in_saya(b) and (not curve or curve[-1][0] != b.t):
                curve.append([round(b.t - 0.1, 1), slid(b)])
        data['slide'] = curve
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


# The blade's tip at the scabbard's mouth, about to slide home (as the M1 noto).
PARRY_NOTO = ((7.5, 11.0, 7.0), (0.3, -0.6, 0.74), (0.0, -0.7, -0.7))


# ---- R in Batto Circle: the parry --------------------------------------------------------------------------------------

def parry_clips():
    build('miwa_parry_ready', 400, [
        K(0, stance_body(), None, 'saya'),
        # The thumb eases the guard off the mouth (koiguchi no kirikata): the hilt a finger forward.
        K(90, stance_body(1.05, twist=14), Saya(0.35), 'saya', 'out'),
        K(400, stance_body(1.05, twist=14), Saya(0.35), 'saya', 'linear'),
    ], hold=True, blend_in=0, step=50)
    build('miwa_parry', 560, [
        K(0, stance_body(1.05, twist=14), Saya(0.35), 'saya'),
        # Drawn straight up into an upright block in front of her (uke-nagashi), the blade's flat taking the blow.
        K(55, cut_body(-6, crouch=2.6), ((0.5, 20.0, 8.0), (-0.25, 0.94, 0.2), (0.0, 0.0, 1.0)), 'saya', 'snap'),
        K(120, cut_body(-10, crouch=2.8, fwd=-0.5), ((1.5, 21.0, 7.0), (-0.45, 0.85, 0.2), (0.3, 0.0, 1.0)), 'two', 'out'),
        K(260, cut_body(-10, crouch=2.8, fwd=-0.5), ((1.5, 21.0, 7.0), (-0.45, 0.85, 0.2), (0.3, 0.0, 1.0)), 'two', 'linear'),
        # The stance survives the parry, so the blade goes straight home (noto) and she sinks back into it: the move
        # ends (400 ms) as the blade slides in, and the clip lands on the very pose the stance holds.
        K(400, cut_body(-4, crouch=2.6), PARRY_NOTO, 'saya', 'inout'),
        K(560, stance_body(), None, 'saya', 'inout'),
    ], blend_in=0)


def batto_walk_clip():
    """Walking in Batto Circle: the deep iai-goshi kept, the feet sliding in short suriashi steps (the front foot
    leads, the back one follows), no bob, the body above them dead still and the hand on the hilt."""
    def slid(front, back):
        p = stance_body()
        p = {k: {kk: list(vv) for kk, vv in v.items()} for k, v in p.items()}
        p['rightThigh']['rot'][0] += front
        p['rightShin']['rot'][0] -= front * 0.5
        p['leftThigh']['rot'][0] += back
        p['leftShin']['rot'][0] += abs(back) * 0.4
        return p
    build('miwa_batto_legs_walk', 1100, [
        K(0, slid(0, 0), None, 'saya'),
        K(275, slid(-9, 4), None, 'saya', 'inout'),
        K(550, slid(-4, -7), None, 'saya', 'inout'),
        K(825, slid(2, -3), None, 'saya', 'inout'),
        K(1100, slid(0, 0), None, 'saya', 'inout'),
    ], loop=(0, 1100), priority='ATTACK', blend_in=0, step=100, layer='LOWER_BODY')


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

    def edge_to(blade, motion):
        """The edge facing the way the blade moves (square to the blade)."""
        bv = np.array(blade, float) / np.linalg.norm(blade)
        m = np.array(motion, float)
        e = m - np.dot(m, bv) * bv
        return tuple(np.round(e / np.linalg.norm(e), 3))

    def settled(bod, amount=0.3):
        """A finishing pose eased back a little from its extreme (the body settling after the cut, still committed)."""
        out = {k: {kk: list(vv) for kk, vv in v.items()} for k, v in bod.items()}
        for bname in ('chest', 'hips', 'head'):
            if bname in out:
                out[bname]['rot'] = [x * (1 - amount) for x in out[bname]['rot']]
        return out

    def swing(name, dur, contact, prev, start, through, end, sheath_ms=None, air=False, layer=None, left='two'):
        """One M1 of the chain; each position is (grip, blade, edge, body). ``prev``: where the last swing left her (None:
        the chain's first swing, which spends the run-up settling into her stance, hand on the hilt, before the draw);
        ``start`` (optional) the arc's start if it isn't there; ``through`` at contact; ``end`` the cut's far end, her
        body following through into it, then easing a little and holding that pose (the clip is held) until the next
        swing cuts on from it, or the chain lapses and it is slid home (miwa_m1_sheathe_*). ``sheath_ms``: a chain's last
        swing slides it home itself. The cut itself crosses in ~50 ms: the blur the baked slash records."""
        if prev is None:
            setup = air_body(4) if air else stance_body(0.35, twist=12)
            ready = air_body(10) if air else M1_READY
            keys = [K(0, setup, None, 'saya'), K(75, ready, None, 'saya', 'out'), K(contact - 34, ready, None, 'saya', 'linear'),
                    K(contact - FAST_IN, start[3], start[:3], left, 'linear')]
            hide0, slash0 = contact - 34, contact - FAST_IN
        else:
            pb = settled(prev[3])
            keys = [K(0, pb, prev[:3], 'two'), K(contact - 30, pb, prev[:3], 'two', 'linear')]
            if start is not None:
                keys.append(K(contact - FAST_IN, start[3], start[:3], 'two', 'linear'))
            hide0, slash0 = contact - 30, contact - 30
        keys += [K(contact, through[3], through[:3], left, 'linear'), K(contact + FAST_OUT, end[3], end[:3], left, 'out'),
                 K(contact + 140, settled(end[3]), end[:3], left, 'out')]
        if sheath_ms:
            keys += [K(sheath_ms - 90, settled(end[3]), end[:3], left, 'linear'),
                     K(sheath_ms - 40, cut_body(-22, crouch=2.4) if not air else air_body(-10), NOTO, 'saya', 'inout'),
                     K(sheath_ms, M1_READY if not air else air_body(0), None, 'saya', 'in'),
                     K(dur, M1_READY if not air else air_body(0), None, 'saya', 'linear')]
        else:
            keys.append(K(dur, settled(end[3]), end[:3], left, 'linear'))
        build(name, dur, keys, priority='ATTACK', blend_in=0 if prev is not None else 40, blend_out=160, step=8,
              hold=not sheath_ms, slash=(slash0, contact + FAST_OUT), hide_blade=(hide0, contact + FAST_OUT), layer=layer)

    def sheathe(name, frm):
        """The chain lapsed: from where the sword rests, out to the scabbard's mouth and slid home (sheathed at 175 ms)."""
        build(name, 400, [K(0, settled(frm[3]), frm[:3], 'two'), K(120, cut_body(-22, crouch=2.4), NOTO, 'saya', 'inout'),
                          K(175, M1_READY, None, 'saya', 'in'), K(400, M1_READY, None, 'saya', 'linear')],
              priority='ATTACK', blend_in=0, blend_out=160, step=10, layer='UPPER_BODY')

    # The chain's path: each swing cuts on from where the last came to rest, the body following each cut through.
    # Kesa-giri: drawn up over the right side of her head, diagonally through them, down past her left foot.
    over_r = (ext((0.32, 1.0, -0.12), 8.4), (0.25, 0.72, -0.64), (0.2, 0.55, 0.8), wind_body(30))
    kesa_thru = ((0.0, 17.0, 11.5), (-0.55, -0.35, 0.76), (-0.5, -0.8, -0.3), sink_body(-14, 0.4))
    feet_l = (ext((-0.42, -0.86, 0.3), 8.6), (-0.42, -0.86, 0.3), (-0.6, -0.1, -0.8), sink_body(-32, 1.0))
    # From down by her left foot, a shallow rising cut out to her right at the waist, the body turning with it.
    rise_thru = ((1.0, 16.5, 11.5), (0.35, 0.15, 0.92), edge_to((0.35, 0.15, 0.92), (1, 0.4, 0)), cut_body(4, crouch=2.8, fwd=1.5))
    mid_r = (ext((0.9, -0.1, 0.35), 8.6), (0.92, 0.05, 0.38), edge_to((0.92, 0.05, 0.38), (0.3, 0.2, -1)), cut_body(30, crouch=2.6, fwd=1.5))
    # From out on her right, rising up across to over her left shoulder, rising tall with it.
    up_thru = ((-0.5, 19.5, 11.0), (-0.3, 0.6, 0.74), edge_to((-0.3, 0.6, 0.74), (-0.7, 0.6, 0)), cut_body(4, lean=2, crouch=1.6))
    over_l = (ext((-0.3, 1.0, -0.15), 8.4), (-0.3, 0.85, -0.43), edge_to((-0.3, 0.85, -0.43), (-0.3, 0.4, -0.9)), wind_body(-20))
    # The finisher: from over her left shoulder straight down through them to the ground, sinking deep into it.
    shomen_thru = ((0.0, 15.5, 13.0), (0.0, -0.35, 0.94), (0.0, -0.94, -0.35), sink_body(-4, 0.5, fwd=4.5))
    ground = (ext((0.0, -0.8, 0.6), 8.6), (0.0, -0.88, 0.47), (0.0, -0.47, -0.88), sink_body(-4, 1.2, fwd=5.0))
    U = 'UPPER_BODY'
    swing('miwa_light_1', 440, 110, None, over_r, kesa_thru, feet_l, layer=U)
    swing('miwa_light_2', 440, 110, feet_l, None, rise_thru, mid_r, layer=U)
    swing('miwa_light_3', 450, 110, mid_r, None, up_thru, over_l, layer=U)
    swing('miwa_light_4', 690, 150, over_l, None, shomen_thru, ground, sheath_ms=420, layer=U)
    # The uppercut (jump held on the 4th): whipped down low from over her left shoulder, then a vertical rising cut.
    low = ((1.5, 10.0, 7.0), (0.0, -0.7, 0.7), (0.0, 0.7, 0.7), cut_body(-6, crouch=3.6))
    rise = ((1.0, 20.0, 10.0), (0.0, 0.72, 0.7), (0.0, 0.7, -0.72), cut_body(-4, lean=0, crouch=1.4, fwd=1.5))
    high = ((1.5, 28.0, 4.0), (0.0, 0.97, -0.25), (0.0, 0.25, 0.97), cut_body(-4, lean=-8, crouch=0.6, fwd=1.5))
    swing('miwa_uppercut', 620, 150, over_l, low, rise, high, sheath_ms=420, layer=U)
    # In the air: reverse kesa from over her left shoulder down past her right foot; rising up across to over her left
    # shoulder; down from there to level and out to her right; the downslam (up over her head, down to the ground).
    over_l2 = (ext((-0.32, 1.0, -0.12), 8.4), (-0.25, 0.72, -0.64), edge_to((-0.25, 0.72, -0.64), (0.4, 0.3, 0.9)), air_body(-14))
    gk_thru = ((0.0, 17.0, 11.5), (0.55, -0.35, 0.76), edge_to((0.55, -0.35, 0.76), (0.5, -0.8, -0.3)), air_body(6))
    feet_r = (ext((0.42, -0.86, 0.3), 8.6), (0.42, -0.86, 0.3), edge_to((0.42, -0.86, 0.3), (0.6, -0.1, -0.8)), air_body(24))
    kiri_thru = ((-1.0, 18.0, 11.5), (-0.45, 0.55, 0.7), edge_to((-0.45, 0.55, 0.7), (-0.6, 0.75, -0.2)), air_body(4))
    over_l_air = (over_l[0], over_l[1], over_l[2], air_body(-18))
    yoko_thru = ((1.0, 16.0, 11.5), (0.2, 0.02, 0.98), (0.98, 0.0, -0.2), air_body(-4))
    yoko_r = (ext((0.92, -0.3, 0.25)), (0.99, 0.05, 0.1), (0.1, 0.0, -0.99), air_body(-30))
    over = (ext((0.05, 1.0, -0.22), 8.6), (0.0, 0.42, -0.91), (0.0, 0.91, 0.42), air_body(4))
    shomen_air = (shomen_thru[0], shomen_thru[1], shomen_thru[2], air_body(-4))
    ground_air = (ground[0], ground[1], ground[2], air_body(-6))
    swing('miwa_air_1', 410, 110, None, over_l2, gk_thru, feet_r, air=True)
    swing('miwa_air_2', 410, 110, feet_r, None, kiri_thru, over_l_air, air=True)
    swing('miwa_air_3', 410, 110, over_l_air, None, yoko_thru, yoko_r, air=True)
    swing('miwa_downslam', 610, 150, yoko_r, over, shomen_air, ground_air, sheath_ms=420, air=True)
    # The sprint cut: running, a level draw-cut left to right as she passes; slid home after.
    run = pose(body(twist=10, lean=22, crouch=2.6, fwd=2.0, head_down=-8), leg('right', -50, 60, 4), leg('left', 36, 40, 4))
    s_l = ((-6.0, 14.0, 7.0), (-0.8, 0.0, 0.6), (0.6, 0.0, 0.8), run)
    s_thru = ((2.0, 15.0, 12.0), (0.3, 0.02, 0.95), (0.95, 0.0, -0.3), cut_body(-24, lean=20, crouch=3.0, fwd=4.0, lunge=1.2))
    s_r = (ext((0.92, -0.3, 0.25)), (0.99, 0.05, 0.1), (0.1, 0.0, -0.99), cut_body(-44, lean=18, crouch=3.0, fwd=4.0, lunge=1.2))
    swing('miwa_sprint', 580, 150, None, s_l, s_thru, s_r, sheath_ms=420, left='saya')
    # The stomp: drawn straight up and stabbed down into someone on the ground; slid home after.
    up = ((1.0, 24.0, 7.0), (0.0, -0.97, 0.25), (0.0, 0.25, 0.97), guard_body(0, crouch=1.0))
    stab = ((0.5, 12.0, 9.0), (0.0, -0.99, 0.1), (0.0, 0.1, 0.99), cut_body(0, lean=22, crouch=4.4, fwd=3.0))
    deep = ((0.5, 10.0, 9.0), (0.0, -0.99, 0.1), (0.0, 0.1, 0.99), cut_body(0, lean=26, crouch=5.0, fwd=3.0))
    swing('miwa_stomp', 570, 150, None, up, stab, deep, sheath_ms=420)
    # The chain lapsed: slid home from wherever the last swing left the sword.
    sheathe('miwa_m1_sheathe_1', feet_l)
    sheathe('miwa_m1_sheathe_2', mid_r)
    sheathe('miwa_m1_sheathe_3', over_l)
    sheathe('miwa_m1_sheathe_air_1', (feet_r[0], feet_r[1], feet_r[2], M1_READY))
    sheathe('miwa_m1_sheathe_air_3', (yoko_r[0], yoko_r[1], yoko_r[2], M1_READY))

    # (No heavy: holding M1 runs the chain. MiwaCharacter)
    # Finishing touches on the written clips: arms still through the cut, the head tucked (tools/miwa_m1_post.py).
    if not os.environ.get('SPANS_ONLY'):
        import miwa_m1_post
        mine = [n for n in miwa_m1_post.CLIPS if not ONLY or n in ONLY]
        if mine:  # (No names means all of them, there.)
            miwa_m1_post.process_all(mine)


# ---- The overhaul's moveset (docs/MIWA_MOVESET.md): one clip per cut, each with its own baked slash ------------------
#
# Clip times line up with the server's ticks (1 tick = 50 ms): a clip played on tick A whose cut lands on tick C has its
# contact at (C - A) * 50 ms. Every cut has an anticipation (the hips and the hilt turn first), a fast active stretch
# (the slash is baked across it), a follow-through decelerating past the target, and a recovery or a held rest.

def _edge_to(blade, motion):
    bv = np.array(blade, float) / np.linalg.norm(blade)
    m = np.array(motion, float)
    e = m - np.dot(m, bv) * bv
    return tuple(np.round(e / np.linalg.norm(e), 3))


def _settled(bod, amount=0.3):
    out = {k: {kk: list(vv) for kk, vv in v.items()} for k, v in bod.items()}
    for bname in ('chest', 'hips', 'head'):
        if bname in out:
            out[bname]['rot'] = [x * (1 - amount) for x in out[bname]['rot']]
    return out


def _wind(tw):
    return pose(body(twist=tw, lean=-6, crouch=1.2, head_down=-6, head_turn=-tw * 0.3), leg('right', -20, 20, 4, -4), leg('left', 18, 18, 4, 6))


def _sink(tw, deep=1.0, fwd=3.5):
    return pose(body(twist=tw, lean=14 + 12 * deep, crouch=3.2 + 2.2 * deep, fwd=fwd, head_down=6, head_turn=-tw * 0.3),
                leg('right', -34 - 14 * deep, 36 + 22 * deep, 5, -6), leg('left', 28 + 8 * deep, 24 + 10 * deep, 5, 8))


def _run(tw=10, lean=22):
    return pose(body(twist=tw, lean=lean, crouch=2.6, fwd=2.0, head_down=-8), leg('right', -50, 60, 4), leg('left', 36, 40, 4))


def _wide(tw, deep=1.0):
    """Planted wide for a finisher: feet far apart, hips low, the cut driven from the legs."""
    return pose(body(twist=tw, lean=15, crouch=5.8 * deep, fwd=2.5, head_down=2, head_turn=-tw * 0.3),
                leg('right', -48 * deep, 46 * deep, 10, -8), leg('left', 40 * deep, 26 * deep, 10, 10))


NOTO_KEY = ((7.5, 11.0, 7.0), (0.3, -0.6, 0.74), (0.0, -0.7, -0.7))
HILT_OUT = ((-3.0, 14.0, 6.5), (-0.55, -0.35, 0.76), (0.0, 1.0, 0.2))


def moveset_clips():
    ready = stance_body(0.6, twist=22)
    # Where cuts start, pass through and end: (grip, blade, edge, body).
    over_r = (ext((0.32, 1.0, -0.12), 8.4), (0.25, 0.72, -0.64), (0.2, 0.55, 0.8), _wind(30))
    kesa_thru = ((0.0, 17.0, 11.5), (-0.55, -0.35, 0.76), (-0.5, -0.8, -0.3), _sink(-14, 0.4))
    feet_l = (ext((-0.42, -0.86, 0.3), 8.6), (-0.42, -0.86, 0.3), (-0.6, -0.1, -0.8), _sink(-32, 1.0))
    yoko_l = (ext((-0.9, -0.2, 0.35), 8.4), (-0.92, 0.0, 0.38), _edge_to((-0.92, 0.0, 0.38), (0.3, 0, 1)), cut_body(30, crouch=2.6))
    rev_thru = ((1.0, 16.0, 11.5), (0.3, 0.0, 0.95), _edge_to((0.3, 0.0, 0.95), (1, 0, 0)), cut_body(0, crouch=2.8, fwd=1.5))
    yoko_r = (ext((0.92, -0.2, 0.3)), (0.96, 0.02, 0.28), _edge_to((0.96, 0.02, 0.28), (0.2, 0, -1)), cut_body(-34, lean=13, crouch=5.0, fwd=2.0, lunge=1.5))
    over_l = (ext((-0.3, 1.0, -0.15), 8.4), (-0.3, 0.85, -0.43), _edge_to((-0.3, 0.85, -0.43), (-0.3, 0.4, -0.9)), _wind(-24))
    gk_down = ((0.0, 16.5, 12.0), (0.55, -0.35, 0.76), _edge_to((0.55, -0.35, 0.76), (0.5, -0.8, -0.3)), _sink(12, 0.8, fwd=4.5))
    feet_r = (ext((0.42, -0.86, 0.3), 8.6), (0.42, -0.86, 0.3), _edge_to((0.42, -0.86, 0.3), (0.6, -0.1, -0.8)), _sink(30, 1.2, fwd=5.0))
    rise_thru = ((1.0, 18.0, 11.0), (0.45, 0.5, 0.74), _edge_to((0.45, 0.5, 0.74), (0.6, 0.75, -0.2)), cut_body(-12, crouch=2.0, fwd=1.5))
    high_r = (ext((0.55, 0.85, -0.05), 8.4), (0.5, 0.86, -0.1), _edge_to((0.5, 0.86, -0.1), (0.3, 0.4, -0.9)), cut_body(-34, lean=-2, crouch=1.4))

    def cut(name, dur, contact, keys_before, through, end, after, slash0, hold=False, priority='SPECIAL'):
        """keys_before: the anticipation (ends at slash0); through at contact; end 25 ms later (the follow-through);
        after: the recovery keys."""
        keys = list(keys_before) + [K(contact, through[3], through[:3], 'two' if through[1][0] > -0.6 else 'saya', 'linear'),
                                    K(contact + 25, end[3], end[:3], 'two', 'out'),
                                    K(contact + 160, _settled(end[3]), end[:3], 'two', 'out')] + list(after)
        build(name, dur, keys, priority=priority, blend_in=0, blend_out=160, step=8, hold=hold,
              slash=(slash0, contact + 25), hide_blade=(slash0, contact + 25))

    def noto_then(t_noto, rest, rest_left='saya', dur=None, frm=None):
        """Chiburi and noto: the sword slid home at t_noto, then settled into ``rest``."""
        out = []
        if frm is not None:
            out.append(K(t_noto - 150, _settled(frm[3]), frm[:3], 'two', 'linear'))
        out += [K(t_noto - 60, cut_body(-22, crouch=2.4), NOTO_KEY, 'saya', 'inout'),
                K(t_noto, rest, None, rest_left, 'in')]
        if dur:
            out.append(K(dur, rest, None, rest_left, 'linear'))
        return out

    # 2 · Batto Circle: plant the feet, sink, hand on the hilt and the left on the scabbard (6 ticks), then dead still.
    deep = stance_body()
    # (Once planted, the stance itself is the client's: ClientAnimations#battoStance, from the synced status.)
    build('miwa_batto_enter', 450, [K(0, ready, None, 'saya'), K(120, stance_body(1.12), None, 'saya', 'in'),
                                    K(300, deep, None, 'saya', 'out'), K(450, deep, None, 'saya', 'linear')],
          blend_in=60, blend_out=200, step=50)
    build('miwa_batto_idle', 1000, [K(0, deep, None, 'saya'), K(1000, deep, None, 'saya', 'linear')], loop=(0, 1000), blend_in=80, step=100)
    build('miwa_batto_exit', 360, [K(0, deep, None, 'saya'), K(220, ready, None, 'saya', 'inout'), K(360, ready, None, 'saya', 'linear')],
          blend_in=0, step=50)

    # 1 · Three-Beat Form. Beat 1 played on tick 0, cut on 6 (300 ms): drawn from the sheath up over the right
    # shoulder and down through them (kesa-giri) to low left.
    cut('miwa_beat_1', 560, 300, [K(0, ready, None, 'saya'), K(150, stance_body(0.8, twist=10), HILT_OUT, 'saya', 'snap'),
                                  K(250, over_r[3], over_r[:3], 'two', 'out')],
        kesa_thru, feet_l, [K(560, _settled(feet_l[3]), feet_l[:3], 'two', 'linear')], 250, hold=True)
    # Beat 2 played 4 ticks before its cut (contact 200 ms): back the other way, a reverse cut level at the waist.
    cut('miwa_beat_2', 420, 200, [K(0, _settled(feet_l[3]), feet_l[:3], 'two'), K(120, yoko_l[3], yoko_l[:3], 'two', 'inout')],
        rev_thru, yoko_r, [K(420, _settled(yoko_r[3]), yoko_r[:3], 'two', 'linear')], 120, hold=True)
    # Beat 3 (contact 200 ms): she sets her feet, winds over the left shoulder and brings it down hard to low right;
    # noto 12 ticks after the cut (800 ms).
    cut('miwa_beat_3', 1100, 200, [K(0, _settled(yoko_r[3]), yoko_r[:3], 'two'), K(140, over_l[3], over_l[:3], 'two', 'out')],
        gk_down, feet_r, noto_then(800, ready, dur=1100, frm=feet_r), 140)

    # 1 in the stance · Perfect Draw: dead still for 7 ticks, the step (7-8), the cut on 9 (450 ms); noto on 27.
    still = stance_body(1.18, twist=30)
    lunge = cut_body(-20, lean=17, crouch=5.6, fwd=3.0, lunge=1.6)
    end_draw = (ext((0.92, -0.32, 0.25)), (0.99, 0.05, 0.1), (0.1, 0.0, -0.99), cut_body(-46, lean=17, crouch=6.2, fwd=3.0, lunge=1.7))
    pd_thru = (ext((-0.1, -0.38, 0.92), 7.8), (0.1, 0.02, 0.99), (0.99, 0.0, -0.1), lunge)
    # The hilt first slides out along the scabbard's own line (the blade still in it), then turns.
    pd_slide = Saya(1.0)
    cut('miwa_batto_perfect', 1650, 450, [K(0, deep, None, 'saya'), K(330, still, None, 'saya', 'inout'),
                                          K(368, stance_body(1.1, twist=22), pd_slide, 'saya', 'out'),
                                          K(400, cut_body(8, crouch=4.0, lunge=1.2), HILT_OUT, 'saya', 'snap')],
        pd_thru, end_draw, [K(1100, _settled(end_draw[3], 0.1), end_draw[:3], 'two', 'linear')] + noto_then(1350, deep, dur=1650), 400)

    # 3 · Piercing Advance: the coil (6 ticks), the lunge (ticks 6-10), held out through the carry.
    coil_b = pose(body(twist=32, lean=4, crouch=3.8, head_down=-10, head_turn=-12), leg('right', -42, 54, 5, -6), leg('left', 30, 42, 5, 8))
    lodge_b = cut_body(-18, lean=18, crouch=3.4, fwd=3.8, lunge=1.4)
    coil = ((4.8, 14.8, -1.8), (-0.08, 0.04, 1.0), (0.0, -1.0, 0.0))
    thrust_out = ((0.5, 15.0, 16.0), (0.0, -0.06, 1.0), (0.0, -1.0, 0.0))
    build('miwa_advance', 800, [K(0, ready, None, 'saya'), K(120, stance_body(0.8, twist=16), HILT_OUT, 'saya', 'snap'),
                                K(280, coil_b, coil, 'two', 'out'), K(340, lodge_b, thrust_out, 'two', 'snap'),
                                K(800, lodge_b, thrust_out, 'two', 'linear')], hold=True, blend_in=0, step=20)
    # Turn and withdraw: the blade drawn back out along its line with a step back, chiburi, noto (500 ms).
    back = pose(body(twist=24, lean=-4, crouch=2.6, head_down=-4), leg('right', -10, 30, 4, -6), leg('left', 34, 30, 4, 8))
    build('miwa_advance_withdraw', 820, [K(0, lodge_b, thrust_out, 'two'), K(160, back, ((5.0, 14.6, 0.0), (0.1, 0.05, 1.0), (0.0, -1.0, 0.0)), 'two', 'out'),
                                         K(300, cut_body(-24, crouch=2.4), ((8.0, 16.0, 6.0), (0.3, 0.35, 0.88), (0.0, -1.0, 0.0)), 'saya', 'in')]
          + noto_then(500, ready, dur=820), blend_in=0, step=20)

    # 3 in the stance · Rising Moon: lower than the stance (ticks 0-4), the step (4-5), the crescent on 6 (300 ms) from
    # low at the left hip up to high over the right shoulder; noto on 16 (800 ms), back into the stance.
    low = stance_body(1.35, twist=18)
    moon_thru = ((1.0, 17.0, 11.0), (0.25, 0.6, 0.76), _edge_to((0.25, 0.6, 0.76), (0.3, 0.9, -0.2)), cut_body(-10, lean=2, crouch=1.6, fwd=1.5))
    moon_end = (ext((0.4, 0.92, -0.05), 8.6), (0.38, 0.92, -0.08), _edge_to((0.38, 0.92, -0.08), (0.2, 0.3, -1)),
                pose(body(twist=-28, lean=-8, crouch=0.2, head_down=-14), leg('right', -30, 30, 4), leg('left', 20, 30, 4)))
    cut('miwa_rising_moon', 1000, 300, [K(0, deep, None, 'saya'), K(180, low, None, 'saya', 'inout'),
                                        K(260, cut_body(10, crouch=3.6), ((-3.0, 12.0, 6.0), (-0.5, -0.6, 0.62), (0.0, 0.6, 0.8)), 'saya', 'snap')],
        moon_thru, moon_end, noto_then(800, deep, dur=1000, frm=moon_end), 260)

    # 4 · Crosscut Pursuit. Cut 1 (played on 0, cut on 7 = 350 ms): the burst, drawn on arrival into a rising diagonal.
    cut('miwa_crosscut_1', 600, 350, [K(0, ready, None, 'saya'), K(120, _run(), None, 'saya', 'out'),
                                      K(300, _run(16, 18), ((-3.0, 12.5, 6.0), (-0.5, -0.6, 0.62), (0.0, 0.6, 0.8)), 'saya', 'snap')],
        rise_thru, high_r, [K(600, _settled(high_r[3]), high_r[:3], 'two', 'linear')], 300, hold=True)
    # Cut 2 (played 4 ticks ahead, contact 200 ms): pivoting round them, the reverse cut from high right down to low left.
    pivot = pose(body(twist=40, lean=8, crouch=3.0, fwd=1.0, head_turn=-30), leg('right', -30, 40, 8, -8), leg('left', 20, 40, 8, 8))
    cut('miwa_crosscut_2', 420, 200, [K(0, _settled(high_r[3]), high_r[:3], 'two'), K(150, pivot, over_r[:3], 'two', 'inout')],
        kesa_thru, feet_l, [K(420, _settled(feet_l[3]), feet_l[:3], 'two', 'linear')], 150, hold=True)
    # Cut 3 (contact 200 ms): planted wide, the flat finisher from far left to far right; noto 12 ticks on (800 ms).
    yoko_lw = (yoko_l[0], yoko_l[1], yoko_l[2], _wide(36))
    fin_thru = ((1.0, 15.5, 12.0), (0.2, 0.0, 0.98), (0.98, 0.0, -0.2), _wide(0))
    fin_end = (ext((0.95, -0.25, 0.2)), (0.99, 0.02, 0.12), (0.12, 0.0, -0.99), _wide(-46))
    cut('miwa_crosscut_3', 1100, 200, [K(0, _settled(feet_l[3]), feet_l[:3], 'two'), K(150, yoko_lw[3], yoko_lw[:3], 'two', 'out')],
        fin_thru, fin_end, noto_then(800, ready, dur=1100, frm=fin_end), 150)
    # A pursuit (or a rush) that broke off: chiburi and noto from wherever the cut left the sword (noto 600 ms).
    build('miwa_crosscut_recover', 800, [K(0, _settled(yoko_r[3]), yoko_r[:3], 'two')] + noto_then(600, ready, dur=800, frm=yoko_r),
          blend_in=60, step=20)

    # 4 in the stance · Batto Rush. Preparation: sunk to the deepest of her stance, the hilt turned out (held, 8 ticks).
    prep = stance_body(1.4, twist=36)
    build('miwa_rush_prep', 600, [K(0, deep, None, 'saya'), K(250, prep, None, 'saya', 'inout'), K(600, prep, None, 'saya', 'linear')],
          hold=True, blend_in=0, step=40)
    # The three passing cuts (each played 2-3 ticks before its cut): a level draw left to right as she passes; back
    # right to left from the other side; a rising cut from behind.
    run = _run(12, 26)
    cut('miwa_rush_1', 260, 100, [K(0, prep, None, 'saya'), K(60, run, HILT_OUT, 'saya', 'snap')],
        rev_thru, yoko_r, [K(260, _settled(yoko_r[3]), yoko_r[:3], 'two', 'linear')], 60, hold=True)
    yoko_l_run = (yoko_l[0], yoko_l[1], yoko_l[2], cut_body(34, lean=16, crouch=3.0, fwd=2.0))
    back_thru = ((-1.0, 16.0, 11.5), (-0.3, 0.0, 0.95), _edge_to((-0.3, 0.0, 0.95), (-1, 0, 0)), cut_body(0, lean=16, crouch=3.0, fwd=2.0))
    cut('miwa_rush_2', 260, 150, [K(0, _settled(yoko_r[3]), yoko_r[:3], 'two'), K(110, run, yoko_r[:3], 'two', 'linear')],
        back_thru, yoko_l_run, [K(260, _settled(yoko_l_run[3]), yoko_l_run[:3], 'two', 'linear')], 110, hold=True)
    cut('miwa_rush_3', 260, 150, [K(0, _settled(yoko_l_run[3]), yoko_l_run[:3], 'two'), K(110, run, feet_l[:3], 'two', 'inout')],
        rise_thru, high_r, [K(260, _settled(high_r[3]), high_r[:3], 'two', 'linear')], 110, hold=True)
    # The finisher (played 3 ticks ahead, contact 150 ms): planted wide on their far side, the widest flat cut of her
    # kit; zanshin through the hit-stop and the held beat, the blade lowered; noto as the cuts open (500 ms).
    fin_end2 = (ext((0.97, -0.3, 0.05)), (0.99, 0.0, -0.05), (-0.05, 0.0, -0.99), _wide(-52, 1.15))
    cut('miwa_rush_finish', 1100, 150, [K(0, _settled(high_r[3]), high_r[:3], 'two'), K(110, _wide(40, 1.15), yoko_l[:3], 'two', 'out')],
        fin_thru, fin_end2, [K(380, _settled(fin_end2[3], 0.1), fin_end2[:3], 'two', 'linear')] + noto_then(500, ready, dur=1100), 110)


# ---- G: Absolute Batto Circle ------------------------------------------------------------------------------------------

# (AbsoluteDeflect.RECOVER and AbsoluteReturn.CUT_AT, in ms.)
THROW_NOTO, RETURN_CUT = 700, 250


def _tilted(v, right, up):
    """``v`` turned with a mirror whose face is leaned ``right`` / ``up`` degrees off square (author space)."""
    t = math.radians(math.hypot(right, up))
    v = np.array(v, float)
    if t < 1e-6:
        return tuple(v)
    lean = np.array([right, up, 0.0]) / math.hypot(right, up)
    f = np.array([0.0, 0.0, 1.0])
    axis = np.cross(f, lean)
    return tuple(v * math.cos(t) + np.cross(axis, v) * math.sin(t) + axis * np.dot(axis, v) * (1 - math.cos(t)))


def deflect_pose(right=0, up=0):
    """The blade held across a beam. Its flat is the mirror: blade x edge lies along the mirror's normal, so what is seen
    agrees with where the server sends the beam (AbsoluteDeflect#mirror)."""
    blade = _tilted((0.5, 0.866, 0.0), right, up)
    edge = _tilted((0.866, -0.5, 0.0), right, up)
    b = pose(body(twist=-8 - right * 0.35, lean=12 - up * 0.2, crouch=3.4, fwd=1.5, head_down=2 - up * 0.2, head_turn=6 - right * 0.1),
             leg('right', -46, 52, 6, -6), leg('left', 34, 26, 6, 10))
    grip = (0.2 + right * 0.03, 15.0 + up * 0.02, 8.0)
    return grip, blade, edge, b


def absolute_clips():
    """Absolute Batto Circle (docs/MIWA_ULTIMATE_PROMPT.md, part 3). Every contact is on the server's own tick."""
    deep, ready = stance_body(), stance_body(0.6, twist=22)
    slide = Saya(0.6)   # (a hand's width of steel, along the scabbard)
    low_draw = ((-3.0, 14.0, 6.5), (-0.55, -0.35, 0.76), (0.0, 1.0, 0.2))

    def cut(name, dur, contact, before, through, end, after, slash0, hold=False):
        keys = list(before) + [K(contact, through[3], through[:3], 'two', 'linear'), K(contact + 25, end[3], end[:3], 'two', 'out'),
                               K(contact + 130, _settled(end[3], 0.15), end[:3], 'two', 'out')] + list(after)
        build(name, dur, keys, blend_in=0, blend_out=160, step=8, hold=hold, slash=(slash0, contact + 25), hide_blade=(slash0, contact + 25))

    def noto(t, rest, dur, frm):
        return [K(t - 150, _settled(frm[3], 0.15), frm[:3], 'two', 'linear'), K(t - 60, cut_body(-22, crouch=2.4), NOTO_KEY, 'saya', 'inout'),
                K(t, rest, None, 'saya', 'in'), K(dur, rest, None, 'saya', 'linear')]

    # Set (8 ticks): a hand's width of steel eased out along the scabbard, held, slammed home (300 ms): the click.
    build('miwa_abs_enter', 480, [K(0, deep, None, 'saya'), K(120, stance_body(1.15, twist=30), slide, 'saya', 'out'),
                                  K(230, stance_body(1.2, twist=32), slide, 'saya', 'linear'), K(290, stance_body(1.3, twist=20), None, 'saya', 'in'),
                                  K(480, deep, None, 'saya', 'out')], blend_in=60, blend_out=160, step=25)
    # The automatic draw (contact 50 ms: the server's cut is already landing), home again by 320 ms.
    yoko = ((1.0, 15.0, 11.5), (0.2, 0.0, 0.98), _edge_to((0.2, 0.0, 0.98), (1, 0, 0)), cut_body(-6, crouch=3.6, lunge=1.25))
    yoko_end = (ext((0.92, -0.25, 0.3)), (0.96, 0.05, 0.28), _edge_to((0.96, 0.05, 0.28), (0.2, 0, -1)), cut_body(-34, lean=13, crouch=5.0, lunge=1.5))
    cut('miwa_abs_cut', 460, 50, [K(0, stance_body(1.0, twist=16), low_draw, 'saya')], yoko, yoko_end,
        [K(260, cut_body(-22, crouch=3.0), NOTO_KEY, 'saya', 'inout'), K(320, deep, None, 'saya', 'in'), K(460, deep, None, 'saya', 'linear')], 8)
    # The release: eight ticks sinking, dead still (held); then the widest cut she has, a long zanshin, noto at 700 ms.
    prep = stance_body(1.42, twist=38)
    build('miwa_abs_release_prep', 500, [K(0, deep, None, 'saya'), K(260, prep, None, 'saya', 'inout'), K(500, prep, None, 'saya', 'linear')],
          hold=True, blend_in=40, step=40)
    wide = ((1.0, 15.0, 12.0), (0.2, 0.0, 0.98), (0.98, 0.0, -0.2), _wide(0, 1.15))
    wide_end = (ext((0.97, -0.3, 0.05)), (0.99, 0.0, -0.05), (-0.05, 0.0, -0.99), _wide(-54, 1.2))
    cut('miwa_abs_release', 960, 60, [K(0, stance_body(1.3, twist=24), low_draw, 'saya')], wide, wide_end, noto(700, ready, 960, wide_end), 8)
    # The chase: low, long strides, the hand on the hilt and the eyes on them (held until she arrives).
    def stride(front, lift):
        # Full strides, the hand never leaving the hilt: the leading leg reaching, the other driving off behind her.
        back = 'left' if front == 'right' else 'right'
        return pose(body(twist=20 + (4 if front == 'right' else -4), lean=30, crouch=2.6 - lift, fwd=2.0, head_down=-12),
                    leg(front, -62 + 14 * lift, 42 + 34 * lift, 4), leg(back, 44 - 20 * lift, 34 + 46 * lift, 4))
    build('miwa_abs_dash', 500, [K(0, stance_body(1.2, twist=30), None, 'saya'), K(70, stride('right', 0), None, 'saya', 'out')]
          + [K(70 + 70 * i, stride('right' if i // 2 % 2 == 0 else 'left', i % 2) if i % 2 == 0 else stride('left' if i // 2 % 2 == 0 else 'right', 1), None, 'saya', 'inout') for i in range(1, 6)]
          + [K(500, stride('left', 0), None, 'saya', 'inout')],
          hold=True, blend_in=40, step=30)
    # On arrival (contact 50 ms): straight from the run into the draw, through and past them; noto at 700 ms.
    lunge = cut_body(-20, lean=18, crouch=5.8, fwd=3.0, lunge=1.65)
    thru = (ext((-0.1, -0.38, 0.92), 7.8), (0.1, 0.02, 0.99), (0.99, 0.0, -0.1), lunge)
    end = (ext((0.92, -0.32, 0.25)), (0.99, 0.05, 0.1), (0.1, 0.0, -0.99), cut_body(-50, lean=18, crouch=6.4, fwd=3.0, lunge=1.75))
    cut('miwa_abs_draw', 960, 50, [K(0, cut_body(10, lean=18, crouch=4.0, lunge=1.3), low_draw, 'saya')], thru, end, noto(700, ready, 960, end), 8)

    # The deflect. The catch: whipped up into the beam (100 ms), driven back by it, set against it.
    c = deflect_pose()
    shock = pose(body(twist=-2, lean=-6, crouch=4.0, fwd=-2.0, head_down=6), leg('right', -30, 40, 6, -6), leg('left', 44, 30, 6, 10))
    build('miwa_deflect_catch', 260, [K(0, stance_body(1.0, twist=16), low_draw, 'saya'), K(80, c[3], c[:3], 'two', 'snap'),
                                      K(130, shock, ((0.2, 15.0, 6.6), c[1], c[2]), 'two', 'out'), K(260, c[3], c[:3], 'two', 'inout')],
          blend_in=0, blend_out=60, step=12)
    # The held poses, blended by the blade's real tilt (ClientAnimations): square, and 45 degrees each way.
    for n, (r, u) in (('c', (0, 0)), ('l', (-45, 0)), ('r', (45, 0)), ('u', (0, 45)), ('d', (0, -45))):
        g, b, e, bod = deflect_pose(r, u)
        build('miwa_deflect_' + n, 400, [K(0, bod, (g, b, e), 'two'), K(400, bod, (g, b, e), 'two', 'linear')], loop=(0, 400), blend_in=60, step=200)
    # Shoved off the blade (50 ms), the sword swept out, chiburi, noto.
    shove = ((1.0, 15.5, 11.8), (-0.35, 0.6, 0.72), _edge_to((-0.35, 0.6, 0.72), (0.4, 0, 1)), cut_body(-10, lean=14, crouch=3.6, fwd=3.5, lunge=1.4))
    cut('miwa_deflect_throw', THROW_NOTO + 260, 60, [K(0, c[3], c[:3], 'two')], shove, end, noto(THROW_NOTO, ready, THROW_NOTO + 260, end), 10)
    # The circle shatters round her (0-200 ms, taking the blow on the blade), wound over the shoulder, and the cut that
    # sends it back; noto at 900 ms.
    over = (ext((0.32, 1.0, -0.12), 8.4), (0.25, 0.72, -0.64), (0.2, 0.55, 0.8), _wind(34))
    kesa = ((0.0, 17.0, 11.5), (-0.55, -0.35, 0.76), (-0.5, -0.8, -0.3), _sink(-14, 0.6))
    feet = (ext((-0.42, -0.86, 0.3), 8.6), (-0.42, -0.86, 0.3), (-0.6, -0.1, -0.8), _sink(-34, 1.2))
    cut('miwa_abs_return', 1200, RETURN_CUT, [K(0, stance_body(1.0, twist=16), low_draw, 'saya'), K(80, shock, ((0.2, 15.0, 6.6), c[1], c[2]), 'two', 'snap'),
                                              K(RETURN_CUT - 60, over[3], over[:3], 'two', 'inout')],
        kesa, feet, noto(900, ready, 1200, feet), RETURN_CUT - 50)


def main():
    for old in os.listdir(OUT):
        if old.startswith('miwa_iktest'):
            os.remove(os.path.join(OUT, old))
    parry_clips()
    batto_walk_clip()
    step_clips()
    m1_clips()
    moveset_clips()
    absolute_clips()
    print('wrote', len(os.listdir(OUT)), 'clips to', os.path.normpath(OUT))


if __name__ == '__main__':
    main()
