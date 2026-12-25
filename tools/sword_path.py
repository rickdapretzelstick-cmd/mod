"""
Solves an arm for a whole clip at once (tools/gen_miwa_anims.py), so how she holds the sword never depends on what came
before: every frame gets many ways of holding it, each scored for how well the sword sits and how comfortable the arm is
(a wrist near straight, no fist inside the body), and the smoothest comfortable path through the clip is taken. The same
stance is therefore always held by the same arms, in every clip.
"""
import numpy as np

import sword_ik as ik

LO, HI = ik._bounds()
LO[0], HI[0], LO[2], HI[2] = -230, 110, -200, 200   # (the wrist and elbow limit her; a shoulder rolls freely)
COMFORT = np.array([-55.0, 0, 0, -40, 0, 0, 0])
BEND, TWIST = 65.0, 80.0   # degrees a wrist bends and turns before it hurts


def rots(d):
    """Rz Ry Rx for (N, 3) degrees."""
    a = np.radians(d)
    cx, sx, cy, sy, cz, sz = np.cos(a[:, 0]), np.sin(a[:, 0]), np.cos(a[:, 1]), np.sin(a[:, 1]), np.cos(a[:, 2]), np.sin(a[:, 2])
    return np.stack([np.stack([cz * cy, cz * sy * sx - sz * cx, cz * sy * cx + sz * sx], -1),
                     np.stack([sz * cy, sz * sy * sx + cz * cx, sz * sy * cx - cz * sx], -1),
                     np.stack([-sy, cy * sx, cy * cx], -1)], -2)


class Arm:
    """One arm over a clip: ``chests`` the chest's world matrix per sample, the targets per sample."""

    def __init__(self, side, chests, points, blades, edges, w_dir, w_edge):
        c = np.array(chests)
        self.side, self.rot = side, c[:, :3, :3]
        self.pos = c[:, :3, 3] + self.rot @ ik.SHIFT[side]
        rest = {k: np.array(ik.REST[k if k == 'chest' else side + k], float) for k in ('chest', 'Arm', 'Forearm', 'Hand')}
        self.links = [rest['Arm'] - rest['chest'], rest['Forearm'] - rest['Arm'], rest['Hand'] - rest['Forearm']]
        self.points, self.blades, self.w_dir = np.array(points), np.array(blades), w_dir
        self.w_edge = np.array(w_edge, float)[:, None]
        self.edges = np.array([b * 0 if e is None else e for e, b in zip(edges, blades)])
        self.comfort = COMFORT.copy()

    def hand(self, i, x):
        c = self.rot[i]
        a = c @ rots(x[:, :3])
        f = a @ rots(np.stack([x[:, 3], 0 * x[:, 3], 0 * x[:, 3]], -1))
        local = rots(x[:, 4:7])
        h = f @ local
        wrist = self.pos[i] + c @ self.links[0] + a @ self.links[1] + f @ self.links[2]
        return wrist, wrist + h @ ik.GRIP[self.side], h @ ik.BLADE_LOCAL, h @ ik.EDGE_LOCAL, local

    def residual(self, i, x, near=None, w_near=0.0):
        wrist, p, d, e, local = self.hand(i, x)
        want = self.edges[i] - np.sum(self.edges[i] * d, 1, keepdims=True) * d
        n = np.linalg.norm(want, axis=1, keepdims=True)
        edge = np.where(n > 1e-3, e - want / np.maximum(n, 1e-3), 0.0) * self.w_edge[i]
        bend = np.degrees(np.arccos(np.clip(local[:, 1, 1], -0.99999, 0.99999)))
        twist = np.degrees(np.arctan2(local[:, 0, 2] - local[:, 2, 0], local[:, 0, 0] + local[:, 2, 2]))
        q = np.einsum('nji,nj->ni', self.rot[i], wrist - self.rot[i] @ ik.SHIFT[self.side] - self.pos[i] + self.rot[i] @ ik.SHIFT[self.side])
        inside = np.minimum(np.minimum(4.0 - np.abs(q[:, 0]), 3.2 - np.abs(q[:, 2])), np.minimum(q[:, 1], 14 - q[:, 1]))
        ache = np.stack([1.2 * local[:, 0, 1], 1.2 * local[:, 2, 1], 0.18 * np.maximum(0, bend - BEND), 0.006 * twist,
                         0.12 * np.maximum(0, np.abs(twist) - TWIST), 0.8 * np.maximum(0, inside), 0.03 * np.maximum(0, -x[:, 3] - 95)], -1)
        rows = [p - self.points[i], self.w_dir * (d - self.blades[i]), edge, ache, 0.005 * (x - self.comfort) * (np.arange(7) < 4)]
        if near is not None:
            rows.append(w_near * (x - near))
        return np.concatenate(rows, 1)

    def fit(self, i, x, near=None, w_near=0.0, tries=40):
        """Levenberg-Marquardt on every (sample, start) pair together."""
        x = np.clip(x, LO + 1e-3, HI - 1e-3)
        lam = np.full(len(x), 1e-2)
        r = self.residual(i, x, near, w_near)
        cost, live = 0.5 * np.sum(r * r, 1), np.ones(len(x), bool)
        for _ in range(tries):
            k = np.nonzero(live)[0]
            if not len(k):
                break
            xi, ii, ri = x[k], i[k], r[k]
            nr = None if near is None else near[k]
            wk = w_near[k] if isinstance(w_near, np.ndarray) else w_near
            jac = np.empty((len(k), ri.shape[1], 7))
            for c in range(7):
                y = xi.copy()
                h = np.where(y[:, c] + 1e-3 <= HI[c], 1e-3, -1e-3)
                y[:, c] += h
                jac[:, :, c] = (self.residual(ii, y, nr, wk) - ri) / h[:, None]
            grad = np.einsum('nrc,nr->nc', jac, ri)
            stuck = ((xi <= LO + 1e-9) & (grad > 0)) | ((xi >= HI - 1e-9) & (grad < 0))
            jac = np.where(stuck[:, None, :], 0.0, jac)
            jtj = np.einsum('nrc,nrd->ncd', jac, jac)
            diag = np.einsum('ncc->nc', jtj)
            a = jtj + (lam[k, None] * (diag + 1e-6) + 1e-9)[:, :, None] * np.eye(7)
            step = np.linalg.solve(a, -np.where(stuck, 0, grad)[:, :, None])[:, :, 0]
            y = np.clip(xi + step, LO, HI)
            ry = self.residual(ii, y, nr, wk)
            cy = 0.5 * np.sum(ry * ry, 1)
            ok = cy < cost[k]
            gain = cost[k] - cy
            x[k[ok]], r[k[ok]] = y[ok], ry[ok]
            done = (ok & (gain < 1e-6 * np.maximum(cost[k], 1e-2))) | (~ok & (lam[k] > 1e5))
            cost[k[ok]] = cy[ok]
            lam[k] = np.where(ok, np.maximum(1e-7, lam[k] * 0.25), lam[k] * 6)
            live[k[done]] = False
        return x, cost

    def errors(self, x):
        i = np.arange(len(x))
        _, p, d, _, _ = self.hand(i, x)
        return np.linalg.norm(p - self.points, axis=1), np.degrees(np.arccos(np.clip(np.sum(d * self.blades, 1), -1, 1)))


def starts(side):
    m = 1 if side == 'right' else -1
    out = [[ax, ay * m, az * m, -30, hx, 0, hz * m] for ax in (-120, -60, 0) for ay in (-50, 0, 50) for az in (-30, 40) for hx, hz in ((0, 0), (50, 30), (-50, -30))]
    return np.array(out, float)


def solve(arm, times, first=None, last=None, seeds=()):
    """The arm's angles over the clip (T, 7). ``first`` / ``last``: angles it must begin or end on (another clip's)."""
    T = len(times)
    s = np.concatenate([starts(arm.side)] + [np.array(v)[None] for v in seeds])
    S = len(s)
    i = np.repeat(np.arange(T), S)
    x, cost = arm.fit(i, np.tile(s, (T, 1)))
    x, cost = x.reshape(T, S, 7), cost.reshape(T, S)
    if first is not None:
        x[0], cost[0] = first, 0
    if last is not None:
        x[-1], cost[-1] = last, 0
    best, back = cost[0].copy(), []
    weight = np.array([1, 1, 1, 1, 0.7, 0.7, 0.7])
    for t in range(1, T):
        # (Turning fast is what an arm does in a cut; jumping to another way of holding the sword is not.)
        d = (x[t - 1][:, None, :] - x[t][None, :, :]) * weight
        far = np.sqrt(np.sum(d * d, 2))
        gap = max(4.0, times[t] - times[t - 1])
        total = best[:, None] + 0.004 * far * far / gap + 0.35 * np.maximum(0, far - 2.2 * gap)
        k = np.argmin(total, 0)
        back.append(k)
        best = total[k, np.arange(S)] + cost[t]
    j = int(np.argmin(best))
    pick = [j]
    for k in reversed(back):
        j = int(k[j])
        pick.append(j)
    path = x[np.arange(T), pick[::-1]]
    pins = {k: v for k, v in (('first', first), ('last', last)) if v is not None}
    return relax(arm, times, path, pins, 12)


def relax(arm, times, path, pins, rounds=6, stiff=0.14):
    """``path`` eased as one motion: each frame leans toward the middle of its neighbours where the sword leaves it free to."""
    T, t = len(times), np.array(times, float)
    for _ in range(rounds):
        near = path.copy()
        if T > 2:
            u = ((t[1:-1] - t[:-2]) / np.maximum(1e-6, t[2:] - t[:-2]))[:, None]
            near[1:-1] = path[:-2] * (1 - u) + path[2:] * u
        new, _ = arm.fit(np.arange(T), path.copy(), near, stiff, 6)
        for end, k in (('first', 0), ('last', -1)):
            if end in pins:
                new[k] = pins[end]
        path = new
    return path
