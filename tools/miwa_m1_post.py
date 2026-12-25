#!/usr/bin/env python3
"""
Finishing touches on Miwa's M1 clips, applied to the written JSON (no re-solve; tools/gen_miwa_anims.py calls this after
writing them, and it can be run on its own):

  * Seamless between swings: each swing (and each lapse's slide home) starts holding the sword where the swing before it
    left it, so its held frames take that clip's last arm pose exactly (no elbow solved a different way).
  * Her head is held tucked and low: about 18 degrees below level in the world, not looking at the ground, not looking
    straight ahead, the whole clip.

    python3 tools/miwa_m1_post.py            # every M1 clip, in place
"""
import json
import os
import sys

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'jjk', 'animations', 'miwa')
CLIPS = ['miwa_light_1', 'miwa_light_2', 'miwa_light_3', 'miwa_light_4', 'miwa_air_1', 'miwa_air_2', 'miwa_air_3',
         'miwa_uppercut', 'miwa_downslam', 'miwa_sprint', 'miwa_stomp', 'miwa_m1_sheathe_1', 'miwa_m1_sheathe_2',
         'miwa_m1_sheathe_3', 'miwa_m1_sheathe_air_1', 'miwa_m1_sheathe_air_3']
# (clip, the clip whose resting sword it starts from), in order: a clip's start follows its predecessor's final pose.
CHAIN = [('miwa_light_2', 'miwa_light_1'), ('miwa_light_3', 'miwa_light_2'), ('miwa_light_4', 'miwa_light_3'),
         ('miwa_uppercut', 'miwa_light_3'), ('miwa_air_2', 'miwa_air_1'), ('miwa_air_3', 'miwa_air_2'),
         ('miwa_downslam', 'miwa_air_3'), ('miwa_m1_sheathe_1', 'miwa_light_1'), ('miwa_m1_sheathe_2', 'miwa_light_2'),
         ('miwa_m1_sheathe_3', 'miwa_light_3'), ('miwa_m1_sheathe_air_1', 'miwa_air_1'),
         ('miwa_m1_sheathe_air_3', 'miwa_air_3')]
ARMS = ['rightArm', 'rightForearm', 'rightHand', 'leftArm', 'leftForearm', 'leftHand']
HEAD_PITCH = 18.0   # degrees below level, in the world


def _load(name):
    with open(os.path.join(OUT, name + '.json')) as f:
        return json.load(f)


def continue_from(data, prev):
    """The held frames at the start of ``data`` (before it starts moving) take ``prev``'s last pose exactly (arms, chest,
    head: her finishing pose from the swing before, held on into this one)."""
    last = prev['keys'][-1]['bones']
    hold_until = data['hideBlade'][0] if 'hideBlade' in data else 0
    for k in data['keys']:
        if k['t'] > hold_until:
            break
        for b in ARMS + ['chest', 'neck', 'head']:
            if b in last and b in k['bones']:
                k['bones'][b]['rot'] = list(last[b]['rot'])


def tuck_head(data):
    for k in data['keys']:
        bones = k['bones']
        if 'head' not in bones:
            continue
        lean = bones.get('hips', {}).get('rot', [0, 0, 0])[0] + bones.get('chest', {}).get('rot', [0, 0, 0])[0] \
            + bones.get('neck', {}).get('rot', [0, 0, 0])[0]
        r = bones['head']['rot']
        bones['head']['rot'] = [round(HEAD_PITCH - lean, 1), r[1], r[2]]


def steer_left():
    """The five deflect poses are blended by where she steers the beam (client: ClientAnimations): her left arm in each is
    chosen so that her left hand stays on the handle in between them too, not only in the poses themselves."""
    import numpy as np
    import sword_ik as ik
    clips = {k: _load('miwa_deflect_' + k) for k in 'crlud'}
    left = ('leftArm', 'leftForearm', 'leftHand')
    pairs = [(a, b, u) for a, b in ('ru', 'ul', 'ld', 'dr') for u in (0.25, 0.5, 0.75)] + [('c', a, u) for a in 'rlud' for u in (0.3, 0.5, 0.7)]
    lo, hi = np.tile(ik._bounds()[0], 4), np.tile(ik._bounds()[1], 4)
    lo[::7], hi[::7], lo[2::7], hi[2::7] = -230, 110, -200, 200
    flat = lambda b: np.array(b['leftArm']['rot'] + b['leftForearm']['rot'][:1] + b['leftHand']['rot'], float)
    x, was = None, None
    for n in range(len(clips['c']['keys'])):
        bones = {k: clips[k]['keys'][n]['bones'] for k in clips}
        own = np.concatenate([flat(bones[k]) for k in 'rlud'])
        c = flat(bones['c'])
        still = {}

        def ready(a, b, u):
            mixed = {j: {ch: [p + (q - p) * u for p, q in zip(v, bones[b][j][ch])] for ch, v in bones[a][j].items() if ch != 'ease'} for j in bones[a]}
            w = ik.fk(mixed)
            p, d, _ = ik.hand_frame(w, 'right')
            chest = w['chest']
            m = np.eye(4)
            m[:3, :3], m[:3, 3] = chest[:3, :3], chest[:3, 3] + chest[:3, :3] @ ik.SHIFT['left']
            return m, p - d * ik.TWO_HAND_GAP
        spots = [(a, b, u) + ready(a, b, u) for a, b, u in pairs + [(a, a, 0.0) for a in 'rlud']]
        links = [np.array(ik.REST['leftArm'], float) - np.array(ik.REST['chest']), np.array(ik.REST['leftForearm'], float) - np.array(ik.REST['leftArm']),
                 np.array(ik.REST['leftHand'], float) - np.array(ik.REST['leftForearm'])]

        def res(y):
            arm = dict(zip('rlud', y.reshape(4, 7)), c=c)
            out = []
            for a, b, u, m, want in spots:
                q = arm[a] + (arm[b] - arm[a]) * u
                r1 = m[:3, :3] @ ik.rot(q[:3])
                r2 = r1 @ ik.rot((q[3], 0, 0))
                at = m[:3, 3] + m[:3, :3] @ links[0] + r1 @ links[1] + r2 @ links[2] + r2 @ ik.rot(q[4:]) @ ik.GRIP['left']
                out.append((at - want) * (1.5 if a == b or a == 'c' else 1.0))
            return np.concatenate(out + [0.012 * (y - own if was is None else y - was)])
        x = ik._least(res, own.copy() if x is None else x, lo, hi, 60).x
        was = x
        for k, v in zip('rlud', x.reshape(4, 7)):
            for j, rot in zip(left, (v[:3], [v[3], 0, 0], v[4:])):
                bones[k][j]['rot'] = [round(float(q), 1) for q in rot]
    for k in 'rlud':
        with open(os.path.join(OUT, 'miwa_deflect_' + k + '.json'), 'w') as f:
            json.dump(clips[k], f, separators=(',', ':'))


def process_all(names=None):
    names = set(names or CLIPS)
    # Continuity first, in chain order (each clip from its predecessor as written), then the head tucked on everything.
    for n, p in CHAIN:
        if n not in names or not os.path.exists(os.path.join(OUT, n + '.json')) or not os.path.exists(os.path.join(OUT, p + '.json')):
            continue
        d = _load(n)
        # (The solver starts each clip on its predecessor's arms already: tools/gen_miwa_anims.py CHAINED.)
        with open(os.path.join(OUT, n + '.json'), 'w') as f:
            json.dump(d, f, separators=(',', ':'))
    done = []
    for n in CLIPS:
        if n not in names or not os.path.exists(os.path.join(OUT, n + '.json')):
            continue
        d = _load(n)
        # (Her head: tools/anim_natural.py _eyes.)
        with open(os.path.join(OUT, n + '.json'), 'w') as f:
            json.dump(d, f, separators=(',', ':'))
        done.append(n)
    return done


if __name__ == '__main__':
    done = process_all([a for a in sys.argv[1:]] or None)
    steer_left()
    print('finished', len(done), 'clips:', ' '.join(done))
