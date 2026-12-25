#!/usr/bin/env python3
"""
Makes a keyed sword move act like a body instead of a statue being turned (tools/gen_miwa_anims.py runs every clip of
hers through it before the arms are solved, so the grip follows whatever the body does). The key poses, their times and the
clip's first and last frames stay exactly as authored: contact frames, chained clips and the server's ticks are untouched.

  lead            the hips start each move first, then the root, the chest and the head, a few frames apart, and the blade last
  follow-through  where a part would stop dead it runs on along its own direction and settles back (body and blade)
  living holds    a held cut sinks a little and comes back rather than freezing (never the sheathed stance: that is dead still)
  feet            soles stay on the floor, not under it; a planted foot stays where it is; a foot that has to move takes a step
  floor           the blade's point skims the ground instead of going through it

NATURAL=0 python3 tools/gen_miwa_anims.py ...   # the raw keys, for comparison (1 is the default, 0.5 is half as much)
"""
import math
import os

import numpy as np

import sword_ik as ik

AMOUNT = float(os.environ.get('NATURAL', '1'))
LEAD = {'hips': 82.0, 'root': 58.0, 'chest': 44.0, 'neck': 20.0, 'head': 20.0}   # ms ahead of the blade
FEET_LEAD = 34.0
BODY_SOFT, BLADE_SOFT = 24.0, 9.0   # ms (one sigma)
BODY_T, BODY_CAP = 75.0, {'hips': 5.0, 'chest': 7.0, 'head': 5.0, 'neck': 3.0}   # ms, degrees
BLADE_T, BLADE_CAP, GRIP_CAP = 95.0, 15.0, 1.4                                   # ms, degrees, px
AIR = ('air', 'downslam', 'stomp', 'uppercut', 'step', 'dash', 'legs', 'abs_walk', 'sprint', 'flash')
FLOOR = 24.0
FOOT = np.array([[0, 2, z, 1.0] for z in (-2, 0, 2)])


def turn(axis_angle):
    """The rotation matrix for a rotation vector (radians)."""
    a = np.linalg.norm(axis_angle)
    if a < 1e-9:
        return np.eye(3)
    x, y, z = axis_angle / a
    k = np.array([[0, -z, y], [z, 0, -x], [-y, x, 0]])
    return np.eye(3) + math.sin(a) * k + (1 - math.cos(a)) * (k @ k)


def carry(dv, tau, T, cap):
    """How far a part runs on ``tau`` ms after it lost velocity ``dv`` (per ms): out along dv, then back to rest."""
    if tau <= 0:
        return dv * 0.0
    n = float(np.linalg.norm(dv))
    if n < 1e-9:
        return dv * 0.0
    peak = min(n * T / math.e, cap)
    return dv / n * peak * (tau / T) * math.exp(1 - tau / T)


def lost(v_in, v_out):
    """The velocity a part loses at a key (none if it speeds up there)."""
    return v_in - v_out if np.linalg.norm(v_out) < np.linalg.norm(v_in) * 0.7 else v_in * 0.0


class Natural:
    def __init__(self, name, duration, keys, loop, body_at, blade_at, in_saya):
        """body_at(t) -> pose; blade_at(t, body) -> (grip, blade, edge or None) in model space."""
        self.keys, self.duration = keys, keys[-1].t
        self.body_at, self.blade_at = body_at, blade_at
        self.on = AMOUNT > 0
        self.chin = 18.0 if any(k in name for k in ('_light_', '_air_', 'm1_', 'uppercut', 'downslam', 'sprint', 'stomp')) else 10.0
        self.in_saya = in_saya
        self.moves = self.on and not loop and any(not in_saya(k) for k in keys)
        self.airborne = '_air' in name or name.endswith(('downslam', 'stomp'))
        self.feet = self.on and (not any(a in name for a in AIR) or name.endswith('legs_idle'))
        self.drops, self.blade_drops = [], []
        if self.moves:
            self._find_drops()
        if self.feet:
            self.plant = [self._stance(k.body) for k in keys]
            # A foot that would only shuffle stays planted (the clip's first and last poses are other clips' too).
            for a, b in zip(self.plant[:-2], self.plant[1:-1]):
                for s in ('right', 'left'):
                    if np.linalg.norm((b[s][0] - a[s][0])[[0, 2]]) < 3.0:
                        b[s] = (a[s][0], b[s][1])
            # Two poses a blink apart are one step: the foot goes straight to where it ends up.
            for i in range(len(keys) - 2, 0, -1):
                if keys[i + 1].t - keys[i].t < 150:
                    self.plant[i] = dict(self.plant[i + 1])
        self.fix = {s: np.zeros(4) for s in ('right', 'left')}

    def window(self, t):
        """0 on the first and last frame (they are other clips' poses), 1 between."""
        return max(0.0, min(1.0, t / 40.0, (self.duration - t) / 90.0)) * AMOUNT

    def _find_drops(self):
        h = 5.0
        for a, k, b in zip(self.keys, self.keys[1:], self.keys[2:]):
            before, now, after = self.body_at(k.t - h), self.body_at(k.t), self.body_at(k.t + h)
            for bone in BODY_CAP:
                if bone in now and bone in before and bone in after:
                    p, q, r = (np.array(x[bone].get('rot', [0, 0, 0]), float) for x in (before, now, after))
                    dv = lost((q - p) / h, (r - q) / h)
                    if dv.any():
                        self.drops.append((bone, k.t, dv))
            if self.in_saya(a) or self.in_saya(k) or self.in_saya(b):
                continue
            (g0, d0, _), (g1, d1, _), (g2, d2, _) = (self.blade_at(t, x) for t, x in ((k.t - h, before), (k.t, now), (k.t + h, after)))
            spin = lambda u, v: np.cross(u, v) / max(1e-9, np.linalg.norm(np.cross(u, v))) * math.acos(max(-1, min(1, float(u @ v)))) / h
            self.blade_drops.append((k.t, lost((g1 - g0) / h, (g2 - g1) / h), lost(spin(d0, d1), spin(d1, d2))))

    def _hold(self, t):
        """0..1..0 through a stretch where a drawn sword is held in one pose."""
        for a, b in zip(self.keys, self.keys[1:]):
            if a.t <= t <= b.t:
                if b.t - a.t < 200 or self.in_saya(a) or self.in_saya(b):
                    return 0.0
                same = all(np.allclose(a.body[k]['rot'], b.body[k]['rot'], atol=0.5) for k in a.body if k in b.body and 'rot' in a.body[k])
                return math.sin(math.pi * (t - a.t) / (b.t - a.t)) ** 2 if same else 0.0
        return 0.0

    def soft(self, t, ms):
        """Moments either side of ``t`` to average over, with weights: corners in the motion rounded off, the clip's own ends exact."""
        s = min(ms * AMOUNT, max(0.0, t) / 2.2, max(0.0, self.duration - t) / 2.2) if self.on else 0.0
        if s < 1.0:
            return [(t, 1.0)]
        at = [(t + s * z, math.exp(-z * z / 2)) for z in (-2.0, -1.5, -1.0, -0.5, 0.0, 0.5, 1.0, 1.5, 2.0)]
        n = sum(w for _, w in at)
        return [(a, w / n) for a, w in at]

    def body(self, t):
        """The body at ``t``: no joint turns a corner or jumps to a pose inside a frame."""
        parts = [(self.moved(a), w) for a, w in self.soft(t, BODY_SOFT if self.moves else 0)]
        out = {b: {c: [sum(w * p[b][c][i] for p, w in parts) for i in range(3)] for c in v} for b, v in parts[0][0].items()}
        return self.grounded(t, out)

    def moved(self, t):
        out = self.body_at(t)
        if not self.on:
            return out
        w = self.window(t)
        if self.moves:
            for bone, lead in LEAD.items():
                if bone in out:
                    out[bone] = self.body_at(max(0.0, min(self.duration, t + lead * w * min(1.0, t / 120.0)))).get(bone, out[bone])
            out = {k: {c: list(v) for c, v in d.items()} for k, d in out.items()}
            for bone, at, dv in self.drops:
                off = carry(dv, t + LEAD[bone] * w * min(1.0, t / 120.0) - at, BODY_T, BODY_CAP[bone]) * w
                out[bone]['rot'] = list(np.array(out[bone].get('rot', [0, 0, 0])) + off)
            sink = self._hold(t) * w
            if sink and 'chest' in out:
                r = out['chest']['rot']
                out['chest']['rot'] = [r[0] + 2.2 * sink, r[1], r[2]]
                out['hips']['rot'][0] += 0.8 * sink
        return out

    def grounded(self, t, out):
        if not self.on:
            return out
        self._eyes(out)
        w = self.window(t)
        if self.feet:
            self._feet(t, w, out)
        elif not self.airborne:
            # Moving feet are left to the clip, but never through the floor: she rides up on the lower one.
            world = ik.fk(out)
            sunk = max(self._sole(world, s)[1] for s in ('right', 'left')) - FLOOR
            if sunk > 0:
                p = list(out.get('root', {}).get('pos', [0, 0, 0]))
                out['root'] = dict(out.get('root', {}), pos=[p[0], p[1] + sunk, p[2]])
        return out

    def blade(self, t, grip, blade, edge):
        if self.moves:
            i = max([j for j in range(len(self.keys)) if self.keys[j].t <= t + 1e-6] or [0])
            near = self.keys[i:i + 2]
            if not any(self.in_saya(k) for k in near):
                # (Only among moments when it is drawn.)
                a = next((k.t for k in reversed(self.keys[:i + 1]) if self.in_saya(k)), 0.0)
                b = next((k.t for k in self.keys[i + 1:] if self.in_saya(k)), self.duration)
                s = min(BLADE_SOFT, (t - a) / 2.2, (b - t) / 2.2)
                if s > 1:
                    bod = self.body(t)
                    got = [(self.blade_at(x, bod), w) for x, w in self.soft(t, s)]
                    grip = sum(g * w for (g, _, _), w in got)
                    blade = sum(d * w for (_, d, _), w in got)
                    blade = blade / np.linalg.norm(blade)
                    if edge is not None:
                        e = sum(x * w for (_, _, x), w in got if x is not None)
                        edge = e / max(1e-6, np.linalg.norm(e))
        if not self.moves:
            return grip, blade, edge
        w = self.window(t)   # (the floor counts on every frame, so chained clips still meet)
        i = max([j for j in range(len(self.keys)) if self.keys[j].t <= t + 1e-6] or [0])
        a, b = self.keys[i], self.keys[min(i + 1, len(self.keys) - 1)]
        if self.in_saya(a) and self.in_saya(b) or self.in_saya(a) and t <= a.t:
            return grip, blade, edge   # (it rides the scabbard)
        if self.in_saya(a) or self.in_saya(b):
            u = (t - a.t) / max(1e-6, b.t - a.t)
            w *= u if self.in_saya(a) else 1 - u
        for at, dg, ds in self.blade_drops:
            grip = grip + carry(dg, t - at, BLADE_T, GRIP_CAP) * w
            r = turn(carry(ds, t - at, BLADE_T, math.radians(BLADE_CAP)) * w)
            blade, edge = r @ blade, None if edge is None else r @ edge
        sink = self._hold(t) * w
        if sink:
            blade = blade + np.array([0, 0.045 * sink, 0])
            blade = blade / np.linalg.norm(blade)
        low = (FLOOR - 0.9 - grip[1]) / ik.BLADE_LEN
        if blade[1] > low and low > -0.95 and not (self.in_saya(a) or self.in_saya(b)):  # (model y runs down)
            flat = np.array([blade[0], 0, blade[2]])
            n = np.linalg.norm(flat)
            if n > 1e-6:
                blade = flat / n * math.sqrt(max(0.0, 1 - low * low)) + np.array([0, low, 0])
        return grip, blade, edge

    def _eyes(self, out):
        """Her eyes stay on them whatever the body does: the head level (a little tucked) and facing forward, as far as a neck turns."""
        if 'chest' not in out:
            return
        world = ik.fk({k: v for k, v in out.items() if k != 'head'})['neck'][:3, :3]
        yaw = math.degrees(math.atan2(-world[0, 2], world[2, 2]))   # (which way her shoulders face)
        away = max(0.0, abs(yaw) - 62.0) * (1 if yaw > 0 else -1)
        want = ik.rot([0, -away, 0]) @ ik.rot([self.chin, 0, 0])
        m = world.T @ want
        y = math.asin(max(-1.0, min(1.0, -m[2, 0])))
        out['head'] = {'rot': [math.degrees(math.atan2(m[2, 1], m[2, 2])), math.degrees(y), math.degrees(math.atan2(m[1, 0], m[0, 0]))]}

    # ---- Feet ----

    @staticmethod
    def _sole(world, side):
        p = (world[side + 'Foot'] @ FOOT.T).T[:, :3]
        return p[1], float(p[:, 1].max())

    def _stance(self, bod):
        """Where each sole is in a key pose (its middle, and its lowest point, never under the floor)."""
        w = ik.fk(bod)
        # (A foot authored just off the floor was meant to stand on it.)
        plant = lambda low: FLOOR if low > FLOOR - 4 else low
        return {s: (self._sole(w, s)[0], plant(self._sole(w, s)[1])) for s in ('right', 'left')}

    def _foot_at(self, side, t):
        """Where a sole is: standing where a key put it, or in the air on its way to the next (a step takes its time)."""
        at, low = self.plant[0][side]
        lift = 0.0
        for i, (a, b) in enumerate(zip(self.keys, self.keys[1:])):
            to, tl = self.plant[i + 1][side]
            far = math.hypot(to[0] - at[0], to[2] - at[2])
            begin, end = a.t, max(b.t, a.t + 120.0)
            # It has to be down again before it leaves for the next place, or the clip ends.
            for k in range(i + 1, len(self.keys) - 1):
                nxt = self.plant[k + 1][side][0]
                if math.hypot(nxt[0] - to[0], nxt[2] - to[2]) > 0.4:
                    end = min(end, max(b.t, self.keys[k].t))
                    break
            end = min(end, self.duration)
            if far > 0.4 and end - begin > 260:
                begin = end - 260 if i + 2 < len(self.keys) and self.in_saya(b) and self.in_saya(a) else begin
                end = begin + 260
            if t <= begin:
                break
            u = 1.0 if t >= end or end <= begin else (t - begin) / (end - begin)
            s = u * u * (3 - 2 * u)
            other = 'left' if side == 'right' else 'right'
            o = np.linalg.norm((self.plant[i + 1][other][0] - self.plant[i][other][0])[[0, 2]])
            # (Only one foot steps at a time: when both move, the one with less far to go is drawn along the ground.)
            high = 1.15 if o > max(2.0, far) else min(2.4, max(1.1, 0.5 * far))
            lift = high * min(1.0, 2.2 * math.sin(math.pi * u)) if far > 0.4 and u < 1 else 0.0
            at, low = at + (to - at) * s, low + (tl - low) * s
            if u < 1:
                break
        return at, low - lift, lift

    def _feet(self, t, w, out):
        for side in ('right', 'left'):
            want, low, lift = self._foot_at(side, t + (FEET_LEAD * w if self.moves else 0))
            flat = 0.7 if want[2] < 0 and lift < 0.3 and low > FLOOR - 0.5 else 0.08
            thigh, shin, foot = side + 'Thigh', side + 'Shin', side + 'Foot'
            base = {k: list(out.get(k, {}).get('rot', [0, 0, 0])) for k in (thigh, shin, foot)}
            world = ik.fk({k: v for k, v in out.items() if k in ('root', 'hips')})['hips']

            def solved(x):
                return {thigh: [base[thigh][0] + x[0], base[thigh][1], base[thigh][2] + x[1]],
                        shin: [max(0.0, base[shin][0] + x[2]), base[shin][1], base[shin][2]],
                        foot: [base[foot][0] + x[3], base[foot][1], base[foot][2]]}

            def res(x):
                m, prev = world, 'hips'
                for bone, r in solved(x).items():
                    step = np.eye(4)
                    step[:3, :3] = ik.rot(r)
                    step[:3, 3] = np.array(ik.REST[bone]) - np.array(ik.REST[prev])
                    m, prev = m @ step, bone
                p = (m @ FOOT.T).T[:, :3]
                return np.concatenate([[p[1][0] - want[0], p[1][2] - want[2], 2 * (p[:, 1].max() - low),
                                        # (the front sole lies flat; the back foot may stand on its ball)
                                        flat * (p[0][1] - p[2][1])], 0.012 * x, [0.02 * (x[3] - self.fix[side][3])]])
            lo, hi = np.full(4, -90.0), np.full(4, 90.0)
            got = ik._least(res, self.fix[side].copy(), lo, hi, 25)
            if np.linalg.norm(res(got.x)[:3]) > 0.5:
                # (Stuck with a straight leg or the knee folded wrong: start over from other bends.)
                for s0 in ((0, 0, 0, 0), (-25, 0, 45, -20), (20, 0, 45, -20), (-40, 0, 20, 10), (0, 20, 30, 0), (0, -20, 30, 0)):
                    other = ik._least(res, np.array(s0, float), lo, hi, 25)
                    if other.cost < got.cost - 0.05:
                        got = other
            x = got.x
            self.fix[side] = x
            for bone, r in solved(x).items():
                out[bone] = dict(out.get(bone, {}), rot=r)
