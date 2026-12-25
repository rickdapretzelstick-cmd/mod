#!/usr/bin/env python3
"""
Sword inverse kinematics for the player rig: author a katana move by where the BLADE is (the grip, the direction the
blade points, which way its edge faces) and let the arms be solved to hold it, one hand or two, frame by frame.

Forward kinematics follow the client exactly (client/anim/rig/Rig.java): model space in pixels, y down, right at -x,
forward at -z; each bone's world = parent * T(rest - parent rest - pos) * Rz Ry Rx (degrees in the clip, JOML
rotationZYX). The katana (client/render/YutaGearLayer + YutaGear.katana) sits in the fist 2 px past the wrist, its blade
along the hand's -z and its edge along the hand's +y; translateToHand shifts the arm 1 px out first.

Rig conventions for authors (tools/anim_author.py): arm x < 0 raises it forward; forearm x < 0 folds the elbow; thigh
x < 0 swings the leg forward; hips/chest y < 0 turn the right shoulder forward; root pos is (right, up, forward) px.
"""
import math

import numpy as np

# Rest pivots (model space, px) from the vanilla player model as Rig.Parts reads them.
REST = {
    'root': (0, 24, 0), 'hips': (0, 12, 0), 'chest': (0, 8, 0), 'neck': (0, 0, 0), 'head': (0, 0, 0),
    'rightArm': (-5, 2, 0), 'rightForearm': (-6, 6, 0), 'rightHand': (-6, 10, 0),
    'leftArm': (5, 2, 0), 'leftForearm': (6, 6, 0), 'leftHand': (6, 10, 0),
    'rightThigh': (-1.9, 12, 0), 'rightShin': (-1.9, 18, 0), 'rightFoot': (-1.9, 22, 0),
    'leftThigh': (1.9, 12, 0), 'leftShin': (1.9, 18, 0), 'leftFoot': (1.9, 22, 0),
}
PARENT = {'root': None, 'hips': 'root', 'chest': 'hips', 'neck': 'chest', 'head': 'neck',
          'rightArm': 'chest', 'rightForearm': 'rightArm', 'rightHand': 'rightForearm',
          'leftArm': 'chest', 'leftForearm': 'leftArm', 'leftHand': 'leftForearm',
          'rightThigh': 'hips', 'rightShin': 'rightThigh', 'rightFoot': 'rightShin',
          'leftThigh': 'hips', 'leftShin': 'leftThigh', 'leftFoot': 'leftShin'}
ORDER = list(REST)
# Where the katana is gripped, in the hand bone's frame (px), and the blade/edge axes there.
GRIP = {'right': np.array([0.0, 2.0, -0.2]), 'left': np.array([0.0, 2.0, -0.2])}
SHIFT = {'right': np.array([1.0, 0, 0]), 'left': np.array([-1.0, 0, 0])}
BLADE_LOCAL = np.array([0.0, 0, -1])
EDGE_LOCAL = np.array([0.0, 1, 0])
BLADE_LEN = 24.1
# How far down the handle the second hand holds (px from the first grip toward the pommel).
TWO_HAND_GAP = 3.6


def rot(deg):
    x, y, z = (math.radians(a) for a in deg)
    cx, sx, cy, sy, cz, sz = math.cos(x), math.sin(x), math.cos(y), math.sin(y), math.cos(z), math.sin(z)
    # rz @ ry @ rx, multiplied out
    return np.array([[cz * cy, cz * sy * sx - sz * cx, cz * sy * cx + sz * sx],
                     [sz * cy, sz * sy * sx + cz * cx, sz * sy * cx - cz * sx],
                     [-sy, cy * sx, cy * cx]])


def fk(pose):
    """World (model-space) 4x4 transforms of every bone for a pose {bone: {'rot': [x,y,z], 'pos': [r,u,f]}}."""
    world = {}
    for b in ORDER:
        v = pose.get(b, {})
        r = v.get('rot', [0, 0, 0])
        p = v.get('pos', [0, 0, 0])
        par = PARENT[b]
        pr = np.array(REST[par]) if par else np.zeros(3)
        t = np.array(REST[b]) - pr - np.array([p[0], p[1], p[2]])
        m = np.eye(4)
        m[:3, :3] = rot(r)
        m[:3, 3] = t
        world[b] = (world[par] if par else np.eye(4)) @ m
    return world


def from_author(v):
    """(right, up, forward) px above the ground between the feet -> model space."""
    return np.array([-v[0], 24 - v[1], -v[2]])


def to_author(m):
    return np.array([-m[0], 24 - m[1], -m[2]])


def dir_from_author(v):
    v = np.array([-v[0], -v[1], -v[2]], float)
    return v / np.linalg.norm(v)


def hand_frame(world, side):
    """(grip point, blade direction, edge direction) in model space for a side's hand."""
    w = world[side + 'Hand']
    chest = world['chest']
    # translateToHand's 1 px shift happens in the arm's parent (chest) frame before the arm turns.
    p = w[:3, :3] @ GRIP[side] + w[:3, 3] + chest[:3, :3] @ SHIFT[side]
    return p, w[:3, :3] @ BLADE_LOCAL, w[:3, :3] @ EDGE_LOCAL


MIWA_BLADE, MIWA_SORI = 22.5, 3.0


def miwa_edge_local(k):
    """A point on Miwa's cutting edge, k from habaki (0) to point (1), in the hand bone's frame (px): YutaGear.miwaEdge
    (the katana's own frame) moved into the fist the way the renderer holds it (GRIP)."""
    sv = MIWA_BLADE * k
    h = 1.75 - 0.6 * k
    top = h * (0.62 - (k - 0.86) / 0.14 * 0.57) if k > 0.86 else h * 0.62
    sag = MIWA_SORI * (sv / MIWA_BLADE) ** 2
    return np.array([0.0, -sag + top + 0.3, -(1.6 + sv)]) + GRIP['right']


def miwa_edge(world, k):
    """That edge point in model space for a posed body (right hand)."""
    w = world['rightHand']
    chest = world['chest']
    return w[:3, :3] @ miwa_edge_local(k) + w[:3, 3] + chest[:3, :3] @ SHIFT['right']


def blade_tip(world, side='right'):
    p, d, _ = hand_frame(world, side)
    return p + d * BLADE_LEN


ARM_KEYS = ('Arm', 'Forearm', 'Hand')
# Comfortable limits (degrees): shoulder, elbow hinge (folding only), wrist.
LIMITS = {'Arm': [(-200, 70), (-110, 110), (-120, 120)], 'Forearm': [(-150, 0)], 'Hand': [(-100, 100), (-70, 70), (-70, 70)]}


def _unpack(side, x):
    return {side + 'Arm': {'rot': [x[0], x[1], x[2]]}, side + 'Forearm': {'rot': [x[3], 0, 0]},
            side + 'Hand': {'rot': [x[4], x[5], x[6]]}}


def _bounds():
    lo, hi = [], []
    for k in ARM_KEYS:
        for a, b in LIMITS[k]:
            lo.append(a)
            hi.append(b)
    return np.array(lo, float), np.array(hi, float)


class _Fit:
    __slots__ = ('x', 'cost')


def _least(res, x, lo, hi, tries=60):
    """Least squares inside bounds for a handful of angles (Levenberg-Marquardt, steps clipped to the bounds)."""
    n, h, lam = len(x), 1e-3, 1e-2
    r = res(x)
    cost = 0.5 * float(r @ r)
    for _ in range(tries):
        jac = np.empty((len(r), n))
        for i in range(n):
            y = x.copy()
            y[i] += h if y[i] + h <= hi[i] else -h
            jac[:, i] = (res(y) - r) / (y[i] - x[i])
        grad = jac.T @ r
        # An angle resting on its bound and pushed further into it stays there.
        free = ~(((x <= lo + 1e-9) & (grad > 0)) | ((x >= hi - 1e-9) & (grad < 0)))
        if not free.any():
            break
        jtj, better = jac[:, free].T @ jac[:, free], False
        for _ in range(8):
            step = np.linalg.solve(jtj + lam * np.diag(np.diag(jtj) + 1e-6), -grad[free])
            y = x.copy()
            y[free] = np.clip(x[free] + step, lo[free], hi[free])
            ry = res(y)
            cy = 0.5 * float(ry @ ry)
            if cy < cost:
                gain, x, r, cost, lam, better = cost - cy, y, ry, cy, max(1e-7, lam * 0.25), True
                break
            lam *= 5
        if not better or gain < 1e-7 * max(cost, 1e-3):
            break
    out = _Fit()
    out.x, out.cost = x, cost
    return out


def solve_arm(body, side, target, blade=None, edge=None, prior=None, w_dir=14.0, w_edge=5.0, w_prior=0.025):
    """Arm angles that put ``side``'s grip at ``target`` (model space) with the blade along ``blade`` and the edge
    toward ``edge`` (either may be None to leave free). ``prior`` (7 numbers) keeps it close to the last solution."""
    lo, hi = _bounds()
    x0 = np.array(prior if prior is not None else [-60, 0, 10 if side == 'right' else -10, -40, 0, 0, 0], float)
    x0 = np.clip(x0, lo + 1e-3, hi - 1e-3)

    # Only the arm moves while it is solved: the chest is worked out once and the three joints are chained by hand (the same
    # numbers as fk + hand_frame, many times faster).
    chest = fk(body)['chest']
    c_rot, c_pos = chest[:3, :3], chest[:3, 3] + chest[:3, :3] @ SHIFT[side]
    links = [np.array(REST[side + 'Arm'], float) - np.array(REST['chest'])]
    links += [np.array(REST[side + 'Forearm'], float) - np.array(REST[side + 'Arm']), np.array(REST[side + 'Hand'], float) - np.array(REST[side + 'Forearm'])]

    def hand(x):
        a = c_rot @ rot(x[0:3])
        f = a @ rot((x[3], 0, 0))
        h = f @ rot(x[4:7])
        return c_pos + c_rot @ links[0] + a @ links[1] + f @ links[2] + h @ GRIP[side], h @ BLADE_LOCAL, h @ EDGE_LOCAL

    def res(x):
        p, d, e = hand(x)
        r = list(p - target)
        if blade is not None:
            r += list(w_dir * (d - blade))
        if edge is not None:
            ee = edge - np.dot(edge, d) * d
            n = np.linalg.norm(ee)
            # (Always three numbers, so the residual keeps its length when the edge lines up with the blade.)
            r += list(w_edge * (e - ee / n)) if n > 1e-6 else [0.0, 0.0, 0.0]
        ref = prior if prior is not None else x0
        r += list(w_prior * (x - np.array(ref)))
        return np.array(r)

    best = None
    # The last solution first (continuity), then a few other ways an arm can hold the same grip: the best fit wins, and
    # the prior term in the cost keeps a jump to another branch from winning unless the old one has stopped reaching.
    alts = [np.array([-60, 30, 0, -40, 40, 0, 0]), np.array([30, -40, 20, -20, -40, 20, 0]), np.array([-100, 0, -20, 0, 60, 0, 30]),
            np.array([0, 60, 0, -60, 0, 0, 0])]
    starts = [x0] + [np.clip(x0 + d, lo + 1e-3, hi - 1e-3) for d in alts]
    for n, s in enumerate(starts):
        if n and prior is not None and best.cost < 0.35:
            break  # (it holds the sword well from where it was: no other way of holding it is worth a jump)
        r = _least(res, s, lo, hi)
        if best is None or r.cost < best.cost:
            best = r
    def errors(x):
        p, d, _ = hand(x)
        return (np.linalg.norm(p - target), math.degrees(math.acos(max(-1, min(1, np.dot(d, blade))))) if blade is not None else 0)

    e0 = errors(best.x)
    if (e0[0] > 1.5 or e0[1] > 4) and (prior is None or e0[0] > 3 or e0[1] > 12):
        # Still off: search the other ways an arm can hold it (out to the side, wrist cocked, overhead...).
        for ax in (-90, -30, 30):
            for ay in (-60, 0, 60):
                for az in (0, 70):
                    for hx in (0, 85):
                        s = np.clip(np.array([ax, ay, az * (1 if side == 'right' else -1), -10, hx, 0, 0], float), lo + 1e-3, hi - 1e-3)
                        r = _least(res, s, lo, hi, 40)
                        if r.cost < best.cost:
                            best = r
    pose = dict(body)
    pose.update(_unpack(side, best.x))
    p, d, _ = hand_frame(fk(pose), side)
    err = (np.linalg.norm(p - target), math.degrees(math.acos(max(-1, min(1, np.dot(d, blade))))) if blade is not None else 0)
    return best.x, err


def solve_sword(body, grip, blade, edge, two_hands=True, prior=None, left_free=None):
    """Both arms for a sword held at ``grip`` (author space) pointing ``blade`` with its edge toward ``edge`` (author
    vectors). One hand if ``two_hands`` is False (the left arm then takes ``left_free``, a pose dict, if given).
    Returns (pose dict of the arm bones, (right error, left error))."""
    g = from_author(grip)
    d = dir_from_author(blade)
    e = dir_from_author(edge) if edge is not None else None
    pr = prior or {}
    xr, er = solve_arm(body, 'right', g, d, e, pr.get('right'))
    out = _unpack('right', xr)
    errs = [er]
    sol = {'right': xr}
    if two_hands:
        lg = g - d * TWO_HAND_GAP
        b2 = dict(body)
        b2.update(out)
        xl, el = solve_arm(b2, 'left', lg, d, None, pr.get('left'), w_dir=8.0)
        out.update(_unpack('left', xl))
        errs.append(el)
        sol['left'] = xl
    elif left_free:
        out.update(left_free)
    return out, errs, sol


def r1(v):
    return [round(float(a), 1) for a in v]


def rounded(pose):
    return {b: {k: r1(v) for k, v in d.items()} for b, d in pose.items()}
