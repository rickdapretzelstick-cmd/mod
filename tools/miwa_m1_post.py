#!/usr/bin/env python3
"""
Finishing touches on Miwa's M1 clips, applied to the written JSON (no re-solve; tools/gen_miwa_anims.py calls this after
writing them, and it can be run on its own):

  * Her arms and body don't visibly move through a cut, it is too fast to see: through the hidden-blade window they hold
    the ready pose, but for the flight of the draw (a quick half-draw flick out to the scabbard's mouth and back as the
    cut starts) and of the noto (out to the mouth again, then the existing slide home). The slash itself is baked from
    the real arc (clip "slash"), so it still shows the whole cut.
  * So the sword never visibly leaves its scabbard (the whole clip is "sheathed"): her hand on the hilt, the slash.
  * Her head is held tucked and low: about 18 degrees below level in the world, not looking at the ground, not looking
    straight ahead, the whole clip.

    python3 tools/miwa_m1_post.py            # every M1 clip and the ready stance, in place
"""
import json
import os
import sys

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'jjk', 'animations', 'miwa')
CLIPS = ['miwa_light_1', 'miwa_light_2', 'miwa_light_3', 'miwa_light_4', 'miwa_air_1', 'miwa_air_2', 'miwa_air_3',
         'miwa_uppercut', 'miwa_downslam', 'miwa_sprint', 'miwa_stomp', 'miwa_m1_ready']
ARMS = ['rightArm', 'rightForearm', 'rightHand', 'leftArm', 'leftForearm', 'leftHand']
BODY = ['chest', 'hips', 'root', 'neck']
HEAD_PITCH = 18.0   # degrees below level, in the world
# The draw's flight: out to the mouth by this long after the window opens, back on the hilt this long after that.
FLICK_OUT, FLICK_BACK = 14, 18
# The noto's flight: out to the mouth over this long before the existing slide home begins.
NOTO_OUT = 30


def _lerp(a, b, u):
    return [round(x + (y - x) * u, 1) for x, y in zip(a, b)]


def _pose_at(keys, t, bones):
    """Each bone's channels at time t (linear between keys, as the clips play)."""
    out = {}
    for b in bones:
        prev = nxt = None
        for k in keys:
            if b not in k['bones']:
                continue
            if k['t'] <= t:
                prev = k
            if k['t'] >= t and nxt is None:
                nxt = k
        if prev is None or nxt is None:
            continue
        u = 0.0 if nxt['t'] == prev['t'] else (t - prev['t']) / (nxt['t'] - prev['t'])
        out[b] = {ch: _lerp(prev['bones'][b][ch], nxt['bones'][b][ch], u) for ch in prev['bones'][b] if ch != 'ease'}
    return out


def _set(k, b, chans):
    if b not in k['bones']:
        return
    for ch, v in chans.items():
        k['bones'][b][ch] = list(v)


# How long the slide home from the scabbard's mouth takes after the noto key (the clips' noto: contact + 90 -> + 145).
NOTO_SLIDE = 55
_CANON = {}


def _canonical(air):
    """The one ready pose every ground chain clip holds (arms, body, head): miwa_m1_ready's, so no swing starts or ends
    on a differently solved elbow. Air clips keep their own first frame."""
    if air:
        return None
    if 'ground' not in _CANON:
        with open(os.path.join(OUT, 'miwa_m1_ready.json')) as f:
            ready = json.load(f)
        _CANON['ground'] = _pose_at(ready['keys'], 0, ARMS + BODY + ['head'])
    return _CANON['ground']


def still_arms(data, air=False):
    if 'hideBlade' not in data:
        return
    h0, h1 = data['hideBlade']
    keys = data['keys']
    rest = _canonical(air) or _pose_at(keys, 0, ARMS + BODY + ['head'])
    mouth = _pose_at(keys, h1, ARMS)          # the noto key: the hand at the scabbard's mouth
    for k in keys:
        t = k['t']
        noto = h1 <= t <= h1 + NOTO_SLIDE
        for b in BODY:
            if b in rest and not noto:
                _set(k, b, rest[b])
        if 'head' in rest and 'head' in k['bones']:
            # The head's turn held with the body (its pitch is set by tuck_head).
            k['bones']['head']['rot'][1] = rest['head']['rot'][1]
        for b in ARMS:
            if b not in rest or b not in mouth:
                continue
            if h0 <= t <= h0 + FLICK_OUT:
                v = _blend(rest[b], mouth[b], 0.5 * (t - h0) / FLICK_OUT)
            elif h0 + FLICK_OUT < t <= h0 + FLICK_OUT + FLICK_BACK:
                v = _blend(rest[b], mouth[b], 0.5 * (1 - (t - h0 - FLICK_OUT) / FLICK_BACK))
            elif h1 - NOTO_OUT <= t < h1:
                v = _blend(rest[b], mouth[b], (t - (h1 - NOTO_OUT)) / NOTO_OUT)
            elif noto:
                v = _blend(mouth[b], rest[b], (t - h1) / NOTO_SLIDE)
            else:
                v = rest[b]
            _set(k, b, v)


def _blend(a, b, u):
    return {ch: _lerp(a[ch], b[ch], u) for ch in a if ch in b}


def tuck_head(data):
    for k in data['keys']:
        bones = k['bones']
        if 'head' not in bones:
            continue
        lean = bones.get('hips', {}).get('rot', [0, 0, 0])[0] + bones.get('chest', {}).get('rot', [0, 0, 0])[0] \
            + bones.get('neck', {}).get('rot', [0, 0, 0])[0]
        r = bones['head']['rot']
        bones['head']['rot'] = [round(HEAD_PITCH - lean, 1), r[1], r[2]]


def process(name):
    path = os.path.join(OUT, name + '.json')
    if not os.path.exists(path):
        return False
    with open(path) as f:
        data = json.load(f)
    still_arms(data, air=name.startswith('miwa_air_') or name == 'miwa_downslam')
    tuck_head(data)
    if 'slash' in data:
        # The sword never visibly leaves the scabbard: her hand stays on the hilt, and the slash is all that shows.
        data['sheathed'] = [[0, data['duration']]]
    with open(path, 'w') as f:
        json.dump(data, f, separators=(',', ':'))
    return True


if __name__ == '__main__':
    names = [a for a in sys.argv[1:]] or CLIPS
    done = [n for n in names if process(n)]
    print('finished', len(done), 'clips:', ' '.join(done))
