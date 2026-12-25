#!/usr/bin/env python3
"""
Yuta's sword clips, made to move like a body and to carry their own slashes. Runs once, on the clips tools/yuta_anims.py
wrote (it refuses the ones it already did: restore them from the commit before the sword pass first).

    python3 tools/yuta_sword_pass.py [clip ...]      # yuta_ is added

They jumped from wound up to finished inside a frame or two, stood dead still for a tenth of a second, then drifted home.
Poses and the server's hit times stay as they are; what changes is how he gets from one to the next:

  * the swing takes the time it has: the turn of the trunk is spread out, the hips first, then the chest, the arm last;
  * after the blow the body and the sword run on along their own way and settle, instead of freezing;
  * feet stand on the floor, not in it; elbows don't fold backwards;
  * every real cut is baked in as the arc his drawn blade sweeps ("slash", or "slashes" for several), which the client
    draws along exactly that path (client/render/BladeTrail).
"""
import json
import math
import os
import sys
from types import SimpleNamespace

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import anim_natural  # noqa: E402
import sword_ik as ik  # noqa: E402
from anim_kit import ClipData  # noqa: E402

TAG = 'Yuta sword pass'
STEP = 16
FLOOR = 24.0
# clip: (when the blow lands, ms), (how many slashes: each the stroke nearest these moments)
CLIPS = {
    'light_1': (100, [80]), 'light_2': (100, [70]), 'light_3': (100, [70]), 'light_4': (150, [100]),
    'air_1': (100, [70]), 'air_2': (100, [70]), 'air_3': (100, [70]), 'sprint': (150, [120]), 'uppercut': (150, [110]),
    'downslam': (150, [110]), 'stomp': (150, [110]), 'heavy': (200, [165]),
    'severing_path': (300, [310]), 'severing_swings': (600, [270, 540, 870]), 'severing_whiff': (350, [215]),
    'resolute_slash': (150, [105]), 'outburst_swing': (200, [150]), 'outburst_parry': (90, [60]),
    'second_wind_swords': (200, [150, 400, 630, 875, 1130]), 'energy_ripple': (700, []), 'fakeout': (100, [80]),
    'blade_swing': (80, [60]),
    # Held poses: only their feet are put on the floor.
    'guard_katana': (0, None), 'heavy_charge': (0, None), 'outburst_grip': (0, None), 'resolute_flash': (0, None),
    'resolute_flash_windup': (0, None), 'resolute_windup': (0, None),
}
WHOLE_BODY = ('air_1', 'air_2', 'air_3', 'light_4', 'resolute_slash', 'outburst_swing')   # (the trunk turns furthest in these)
IN_AIR = ('air_1', 'air_2', 'air_3', 'downslam', 'stomp', 'uppercut')
# ms of rounding (one sigma), and ms ahead of the sword.
SOFT = {'root': 26, 'hips': 27, 'chest': 25, 'neck': 20, 'head': 24, 'rightArm': 14, 'rightForearm': 12, 'rightHand': 10}
AHEAD = {'root': 32, 'hips': 38, 'chest': 31, 'neck': 20, 'head': 24, 'rightArm': 16, 'rightForearm': 12, 'rightHand': 8}
# How far each part runs on after the blow (degrees).
RUN_ON = {'hips': 4.0, 'chest': 10.0, 'head': 3.0, 'rightArm': 23.0, 'rightForearm': 8.0, 'rightHand': 20.0, 'leftArm': 10.0, 'leftForearm': 5.0}
RUN_T = 80.0
Z = [-2.0, -1.5, -1.0, -0.5, 0.0, 0.5, 1.0, 1.5, 2.0]
W = [math.exp(-z * z / 2) for z in Z]


def edge(world, k):
    """A point of his katana's edge (YutaGear.katana, as YutaGearLayer puts it in the fist), guard (0) to point (1)."""
    local = np.array([0.0, 0.45 - 0.2 * k, -(1 + 17.4 * k)]) + ik.GRIP['right']
    w = world['rightHand']
    return w[:3, :3] @ local + w[:3, 3] + world['chest'][:3, :3] @ ik.SHIFT['right']


class Feet(anim_natural.Natural):
    """Its leg solver alone: a sole put where it is told."""

    def __init__(self, keys, duration):
        # Where each foot stands at the poses he comes to rest in; between them it steps (Natural._foot_at).
        self.keys, self.duration, self.moves, self.in_saya = keys, duration, False, lambda k: False
        self.fix = {s: np.zeros(4) for s in ('right', 'left')}
        self.plant = [self._stance(k.body) for k in keys]
        for a, b in zip(self.plant, self.plant[1:]):
            for s in ('right', 'left'):
                if np.linalg.norm((b[s][0] - a[s][0])[[0, 2]]) < 3.0:
                    b[s] = (a[s][0], b[s][1])


class Clip:
    def __init__(self, name):
        self.name, (self.blow, cuts) = name, CLIPS[name]
        self.cuts, self.held = cuts or [], cuts is None
        self.c = ClipData('yuta', 'yuta_' + name)
        self.length = self.c.duration
        self.turns = []   # (bone, axis, when, degrees): a whole turn the clip took back between two keys
        self._unwind()
        if not self.held:
            self._hips()
        blows = [] if self.held else self.cuts if len(self.cuts) > 1 else [self.blow]
        self.stops = []   # (when, bone, direction) of what stops dead at the end of each stroke
        for at in blows:
            end = at + (self.blow - self.cuts[0] if len(self.cuts) > 1 and self.name == 'second_wind_swords' else 35 if len(self.cuts) > 1 else 0)
            for bone, most in RUN_ON.items():
                a, b, c = (self.raw(bone, 'rot', t) for t in (end - 34, end - 4, end + 30))
                if a is None:
                    continue
                d, on = np.array(b) - a, np.array(c) - b
                n = np.linalg.norm(d)
                if n > 6 and np.linalg.norm(on) < 0.6 * n:
                    self.stops.append((end, bone, d / n * min(most, 0.35 * n)))

        rests = sorted({0.0, *([] if self.held else [self.blow] if len(self.cuts) < 2 else [n + 50 for n in self.cuts]), self.length})
        self.feet = None
        if name not in IN_AIR:
            bare = lambda t: {b: {ch: self.raw(b, ch, t) for ch in v} for b, v in self.c.tracks.items()}
            self.feet = Feet([SimpleNamespace(t=float(t), body=bare(t)) for t in rests], self.length)

    def _unwind(self):
        """A spin that ends by jumping back 360 degrees in a millisecond is one smooth turn here (put back in write())."""
        for bone, chans in self.c.tracks.items():
            tr, off, out = chans.get('rot', []), np.zeros(3), []
            for i, (t, v, e) in enumerate(tr):
                if i and t - tr[i - 1][0] <= 40:
                    for k in range(3):
                        d = tr[i - 1][1][k] - v[k]
                        n = round(d / 360.0) if abs(d) > 300 else 0
                        if n:
                            off[k] += 360 * n
                            self.turns.append((bone, k, t, 360 * n))
                out.append((t, list(np.array(v) + off), e))
            if tr:
                chans['rot'] = out

    def _hips(self):
        """Where only the chest turned, a third of its turn comes from the hips under it."""
        yaw = lambda b: [v[1] for _, v, _ in self.c.tracks.get(b, {}).get('rot', [])] or [0.0]
        if np.ptp(yaw('chest')) < 40 or np.ptp(yaw('hips')) > 0.25 * np.ptp(yaw('chest')):
            return
        chest = self.c.tracks['chest']['rot']
        ref = chest[-1][1][1]
        hips = lambda t: self.c.value('hips', 'rot', t) or [0.0, 0.0, 0.0]
        self.c.tracks.setdefault('hips', {})['rot'] = [(t, [hips(t)[0], hips(t)[1] + 0.33 * (v[1] - ref), hips(t)[2]], e) for t, v, e in chest]
        self.c.tracks['chest']['rot'] = [(t, [v[0], v[1] - 0.33 * (v[1] - ref), v[2]], e) for t, v, e in chest]

    def raw(self, bone, ch, t):
        return self.c.value(bone, ch, max(0.0, min(self.length, t)))

    def pose(self, t):
        out = {}
        left = max(0.0, self.length - t) / 2.2   # (the clip still ends exactly as it did)
        for bone, chans in self.c.tracks.items():
            soft = SOFT.get(bone, 20) * (1.35 if self.name in WHOLE_BODY and bone in ('hips', 'chest', 'head', 'root') else 1)
            s = 0 if self.held else min(soft, left)
            ahead = 0 if self.held else min(AHEAD.get(bone, 24), left)
            out[bone] = {}
            for ch in chans:
                v = sum(w * np.array(self.raw(bone, ch, t + ahead + z * s)) for z, w in zip(Z, W)) / sum(W)
                if ch == 'rot':
                    for at, b, d in self.stops:
                        tau = t - at + 12
                        if b == bone and tau > 0:
                            v = v + d * (tau / RUN_T) * math.exp(1 - tau / RUN_T) * min(1.0, left / 40)
                    if 'Forearm' in bone:
                        v[0] = min(v[0], 0.0)
                    if 'Shin' in bone:
                        v[0] = max(v[0], 0.0)
                out[bone][ch] = [float(x) for x in v]
        return self.grounded(t, out)

    def grounded(self, t, out):
        if self.feet:
            self.feet._feet(t, 1.0, out)
        return out

    def slash(self, near):
        """The stroke around ``near``: from where the blade is up to speed to where it has slowed, a little over half a turn at most."""
        T = np.arange(max(0, near - 130), min(self.length, near + 150), 4.0)
        worlds = [ik.fk(self.pose(t)) for t in T]
        tip = np.array([edge(w, 1.0) for w in worlds])
        v = np.linalg.norm(np.diff(tip, axis=0), axis=1)
        k = int(np.argmax(np.where(np.abs(T[:-1] - near) < 60, v, 0)))
        a = b = k
        room = 165.0   # px of path
        while room > 0 and (a > 0 and v[a - 1] > 0.22 * v[k] or b < len(v) - 1 and v[b + 1] > 0.22 * v[k]):
            back = v[a - 1] if a > 0 and v[a - 1] > 0.22 * v[k] else -1
            on = v[b + 1] if b < len(v) - 1 and v[b + 1] > 0.22 * v[k] else -1
            if on >= back:
                b += 1
            else:
                a -= 1
            room -= max(on, back)
        pick = np.unique(np.linspace(a, b + 1, 15).round().astype(int))
        # (Above the ground: model y 24 is the floor.)
        up = lambda p, y: ik.r1([p[0], min(p[1], y), p[2]])
        far = float(v[a:b + 1].sum())
        return {'t': [float(T[i]) for i in pick], 'base': [up(edge(worlds[i], 0.4), 23.0) for i in pick], 'tip': [up(tip[i], 23.5) for i in pick]}, far

    def write(self):
        times = sorted(set(list(range(0, int(self.length), STEP)) + [self.blow, int(self.length)]))
        keys = []
        for t in times:
            p = ik.rounded(self.pose(float(t)))
            for v in p.values():
                v['ease'] = 'LINEAR'
            keys.append({'t': t, 'bones': p})
        for bone, axis, at, deg in self.turns:
            # (Back by a whole turn between two keys a millisecond apart: the same pose, and nothing unwinds as it blends out.)
            i = next(i for i, k in enumerate(keys) if k['t'] >= at + 90)
            if not (i and keys[i]['t'] - keys[i - 1]['t'] == 1):
                keys.insert(i + 1, json.loads(json.dumps(keys[i])))
                keys[i + 1]['t'] += 1
                i += 1
            for k in keys[i:]:
                k['bones'][bone]['rot'][axis] = round(k['bones'][bone]['rot'][axis] - deg, 1)
        data = {k: v for k, v in self.c.meta.items() if k not in ('keys', 'markers', 'fps', 'refStart', 'endFrame', 'frames', 'slash', 'slashes')}
        data['duration'] = int(self.length)
        data['authored'] = data.get('authored', '') + f'; then tools/yuta_sword_pass.py ({TAG})'
        if self.c.markers:
            data['markers'] = [{'t': int(t), 'label': m} for t, m in self.c.markers]
        got = [self.slash(n) for n in self.cuts]
        if len(got) == 1:
            data['slash'] = got[0][0]
        elif got:
            data['slashes'] = [g for g, _ in got]
        data['keys'] = keys
        with open(self.c.path, 'w') as f:
            json.dump(data, f, separators=(',', ':'))
        print('%-20s %3d keys  ' % (self.name, len(keys)) + '  '.join('%d-%d ms %.1f blocks' % (g['t'][0], g['t'][-1], far / 16) for g, far in got))


def main(names):
    clips = [Clip(n) for n in names or CLIPS]
    done = [c.name for c in clips if TAG in c.c.meta.get('authored', '')]
    if done:
        raise SystemExit('already done: ' + ', '.join(done) + '. Restore them first (git restore --source=<commit before the pass> --worktree -- <clips>)')
    for c in clips:
        c.write()


if __name__ == '__main__':
    main(sys.argv[1:])
