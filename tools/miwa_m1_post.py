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


def process_all(names=None):
    names = set(names or CLIPS)
    # Continuity first, in chain order (each clip from its predecessor as written), then the head tucked on everything.
    for n, p in CHAIN:
        if n not in names or not os.path.exists(os.path.join(OUT, n + '.json')) or not os.path.exists(os.path.join(OUT, p + '.json')):
            continue
        d = _load(n)
        continue_from(d, _load(p))
        with open(os.path.join(OUT, n + '.json'), 'w') as f:
            json.dump(d, f, separators=(',', ':'))
    done = []
    for n in CLIPS:
        if n not in names or not os.path.exists(os.path.join(OUT, n + '.json')):
            continue
        d = _load(n)
        tuck_head(d)
        with open(os.path.join(OUT, n + '.json'), 'w') as f:
            json.dump(d, f, separators=(',', ':'))
        done.append(n)
    return done


if __name__ == '__main__':
    done = process_all([a for a in sys.argv[1:]] or None)
    print('finished', len(done), 'clips:', ' '.join(done))
