#!/usr/bin/env python3
"""
Builds the animation viewer: a single web page that plays every player clip of the mod on the mod's own rig (the same
bones, pivots, elbow/knee splits and rotation order as client.anim.rig.Rig), with a clip list, play/pause, scrub, speed
and an orbiting camera, so animation work can be judged in real time without starting the game.

    python3 tools/build_anim_viewer.py                    # writes build/anim_viewer.html
    python3 tools/build_anim_viewer.py --before HEAD~1    # and a Before button on the clips changed since that commit
    node tools/anim_viewer/sheet.js miwa/miwa_beat_1 out.png [ms,ms,...] [34,front,side,top]   # look at one from four sides
    node tools/anim_viewer/sheet.js --check miwa/         # what the page's own checks find (grip, feet, blade, joints)

Miwa's clips also carry her katana and scabbard, placed as client/render/YutaGearLayer places them, and her moves that
are made of several clips are listed whole too (MIWA_MOVES), played end to end: the game cuts from one to the next on its
own ticks, so the pauses between them are only roughly the game's.

Reads assets/jjk/animations/*/*.json (player-rig clips only: entity rigs are skipped) and poses/*.json, resolving what
the game's loader resolves: named poses (and their mirrored "!name" form), frame keys ("f" with fps/refStart), bone
aliases, bare-array bone values (rotation). Each clip becomes per-bone tracks of [ms, [x, y, z], ease], as AnimLibrary
compiles them (a bone's value between its own keys, eased by the later key's ease, held before the first and after
the last). The page template is tools/anim_viewer/template.html; the data replaces its /*CLIPS*/ marker, and the
footage conversions written by tools/r6_fit.py --clip (build/fit/*/conversion.json) its /*CONVERSIONS*/ marker.
"""
import glob
import json
import os
import re
import subprocess
import sys

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
ANIMS = os.path.join(ROOT, 'src', 'main', 'resources', 'assets', 'jjk', 'animations')
TEMPLATE = os.path.join(ROOT, 'tools', 'anim_viewer', 'template.html')
OUT = os.path.join(ROOT, 'build', 'anim_viewer.html')

BONES = ['root', 'hips', 'chest', 'neck', 'head', 'rightArm', 'rightForearm', 'rightHand', 'leftArm', 'leftForearm', 'leftHand',
         'rightThigh', 'rightShin', 'rightFoot', 'leftThigh', 'leftShin', 'leftFoot']
ALIAS = {}
for b in BONES:
    ALIAS[b.lower()] = b
for b, names in {'hips': 'waist pelvis lowerTorso lower_torso', 'chest': 'torso body upperTorso upper_torso spine',
                 'rightArm': 'rightUpperArm right_upper_arm mainArm right_arm', 'rightForearm': 'rightLowerArm right_lower_arm rightElbow mainForearm',
                 'rightHand': 'rightFist rightWrist mainHand', 'leftArm': 'leftUpperArm left_upper_arm offArm left_arm',
                 'leftForearm': 'leftLowerArm left_lower_arm leftElbow offForearm', 'leftHand': 'leftFist leftWrist offHand',
                 'rightThigh': 'rightLeg rightUpperLeg right_upper_leg right_leg', 'rightShin': 'rightLowerLeg right_lower_leg rightKnee rightCalf',
                 'rightFoot': 'rightAnkle', 'leftThigh': 'leftLeg leftUpperLeg left_upper_leg left_leg',
                 'leftShin': 'leftLowerLeg left_lower_leg leftKnee leftCalf', 'leftFoot': 'leftAnkle'}.items():
    for n in names.split():
        ALIAS[n.lower()] = b
EASES = {'LINEAR', 'EASE_IN', 'EASE_OUT', 'EASE_IN_OUT', 'STEP', 'OVERSHOOT', 'SPRING'}


def ease_name(s, default='EASE_IN_OUT'):
    if not s:
        return default
    s = s.upper().replace('-', '_')
    s = {'IN': 'EASE_IN', 'OUT': 'EASE_OUT', 'IN_OUT': 'EASE_IN_OUT', 'SMOOTH': 'EASE_IN_OUT'}.get(s, s)
    return s if s in EASES else default


def bone_values(bones):
    """{bone: {'rot': [...], 'pos': [...]}} from a clip's or pose's bones object (bare arrays are rotations)."""
    out = {}
    for name, v in (bones or {}).items():
        b = ALIAS.get(name.lower())
        if not b:
            continue
        if isinstance(v, list):
            out[b] = {'rot': v}
        elif isinstance(v, dict):
            out[b] = {k: v[k] for k in ('rot', 'pos') if k in v}
            if 'ease' in v:
                out[b]['ease'] = v['ease']
    return out


def mirror(vals):
    out = {}
    for b, v in vals.items():
        n = b.replace('right', '\0').replace('left', 'right').replace('\0', 'left')
        m = {}
        if 'rot' in v:
            r = v['rot']
            m['rot'] = [r[0], -r[1], -r[2]]
        if 'pos' in v:
            p = v['pos']
            m['pos'] = [-p[0], p[1], p[2]]
        out[n] = m
    return out


def load_poses():
    poses = {}
    for f in glob.glob(os.path.join(ANIMS, 'poses', '*.json')):
        d = json.load(open(f))
        for name, p in d.get('poses', {}).items():
            poses[name] = bone_values(p.get('bones'))
    return poses


def compile_clip(d, poses):
    fps = d.get('fps', 50)
    frame = 1000.0 / fps
    ref = d.get('refStart', 0)
    tracks = {}
    for k in d.get('keys', []):
        t = k['t'] if 't' in k else (k['f'] - ref) * frame
        ease = ease_name(k.get('ease'))
        vals = {}
        names = k.get('pose', [])
        for p in [names] if isinstance(names, str) else names:
            m = p.startswith('!') or p.startswith('mirror:')
            base = poses.get(re.sub(r'^(!|mirror:)', '', p))
            if base:
                vals.update(mirror(base) if m else base)
        vals.update(bone_values(k.get('bones')))
        for b, v in vals.items():
            for ch in ('rot', 'pos'):
                if ch in v:
                    tracks.setdefault(b, {}).setdefault(ch, []).append([round(t, 1), [round(x, 2) for x in v[ch]], ease_name(v.get('ease'), ease)])
    for b in tracks.values():
        for ch in b.values():
            ch.sort(key=lambda e: e[0])
    return tracks


MIWA_BLEND = 60  # ms to ease from one clip of a move into the next
MIWA_MOVES = [
    ('M1 combo', ['light_1', 'light_2', 'light_3', 'light_4']),
    ('1 Three-Beat Form', ['beat_1', 'beat_2', 'beat_3']),
    ('2 Piercing Advance', ['advance', 'advance_withdraw']),
    ('3 Crosscut Pursuit', ['crosscut_1', 'crosscut_2', 'crosscut_3']),
    ('2 Evening Moon (left)', ['moon_left']),
    ('R Batto Circle', ['batto_enter', 'batto_idle', 'batto_exit']),
    ('Batto 1 Perfect Draw', ['batto_perfect']),
    ('Batto 2 Rising Moon', ['rising_moon']),
    ('Batto 3 Batto Rush', ['rush_prep', 'rush_1', 'rush_2', 'rush_3', 'rush_finish']),
    ('Batto 4 Batto Parry', ['parry_ready', 'parry']),
    ('G Absolute Batto Circle', ['abs_enter', 'batto_idle']),
    ('Ultimate: a blow cut away', ['batto_idle', 'abs_cut', 'batto_idle']),
    ('Ultimate: Release', ['abs_release_prep', 'abs_release']),
    ('Ultimate: Perfect Draw', ['abs_glare', 'abs_drop', 'abs_heavy', 'abs_noto']),
    ('Ultimate: Perfect Draw, the walk', ['abs_walk']),
    ('Ultimate: Return', ['abs_return']),
    ('Ultimate: Deflect, steered', ['deflect_catch', 'deflect_c', 'deflect_r', 'deflect_u', 'deflect_l', 'deflect_throw']),
]


def whole_moves(clips):
    """Miwa's moves as single clips: their parts end to end, each eased into the next over MIWA_BLEND."""
    by = {c['name']: c for c in clips if c['group'] == 'miwa'}
    out = []
    for name, parts in MIWA_MOVES:
        at, tracks, sheathed, bare, slide, marks = 0, {}, [], [], [], []
        for k, part in enumerate(parts):
            c = by['miwa_' + part]
            # (Steering a beam, the game turns the blade no faster than this.)
            at += (240 if part.startswith('deflect_') and part != 'deflect_throw' and k > 1 else MIWA_BLEND) if k else 0
            marks.append(at)
            for b, chs in c['tracks'].items():
                for ch, keys in chs.items():
                    tracks.setdefault(b, {}).setdefault(ch, []).extend([round(t + at, 1), v, e] for t, v, e in keys)
            sheathed += [[a + at, z + at] for a, z in c['sheathed']]
            bare += [[a + at, z + at] for a, z in c['bare']]
            if c['sheathed']:
                slide += [[t + at, f] for t, f in (c['slide'] or [[0, 0], [c['duration'], 0]])]
            at += c['duration']
        # A sword sheathed on both sides of a join stays sheathed through it.
        spans = []
        for a, z in sheathed:
            if spans and a - spans[-1][1] <= MIWA_BLEND:
                spans[-1][1] = z
            else:
                spans.append([a, z])
        out.append({'name': name, 'group': 'miwa: whole moves', 'duration': at, 'hold': False, 'priority': ' + '.join(parts),
                    'authored': False, 'tracks': tracks, 'sheathed': spans, 'bare': bare, 'slide': slide, 'marks': marks, 'parts': parts})
    return out


def one(d, group, name, poses):
    c = {'name': d.get('name', name), 'group': group, 'duration': d.get('duration', 500), 'hold': bool(d.get('hold')),
         'priority': d.get('priority', ''), 'authored': bool(d.get('authored')) and group != 'miwa', 'tracks': compile_clip(d, poses)}
    if group == 'miwa':  # (all of hers are authored; the tag would only crowd the list)
        c['sheathed'], c['bare'], c['slide'] = d.get('sheathed', []), d.get('bare', []), d.get('slide', [])
    return c


def at_commit(ref, clips, poses):
    """The clips as they were at ``ref``, where they differ from now (poses as they are now)."""
    out, was = {}, []
    for c in clips:
        path = 'src/main/resources/assets/jjk/animations/%s/%s.json' % (c['group'], c['name'])
        got = subprocess.run(['git', '-C', ROOT, 'show', ref + ':' + path], capture_output=True, text=True)
        was.append(one(json.loads(got.stdout), c['group'], c['name'], poses) if got.returncode == 0 else c)
    pairs = list(zip(clips, was)) + list(zip(whole_moves(clips), whole_moves(was)))
    for now, then in pairs:
        if then['tracks'] != now['tracks'] or then.get('sheathed') != now.get('sheathed'):
            out[now['group'] + '/' + now['name']] = then
    return out


def main():
    poses = load_poses()
    clips = []
    for f in sorted(glob.glob(os.path.join(ANIMS, '*', '*.json'))):
        group = os.path.basename(os.path.dirname(f))
        if group == 'poses':
            continue
        try:
            d = json.load(open(f))
        except Exception:
            continue
        if d.get('rig', 'player') != 'player' or 'keys' not in d:
            continue
        clips.append(one(d, group, os.path.basename(f)[:-5], poses))
    ref = sys.argv[sys.argv.index('--before') + 1] if '--before' in sys.argv else None
    before = at_commit(ref, clips, poses) if ref else {}
    clips = whole_moves(clips) + sorted(clips, key=lambda c: c['group'] != 'miwa')
    # Footage conversions (tools/r6_fit.py --clip) whose clip still exists.
    ids = {c['group'] + '/' + c['name'] for c in clips}
    convs = []
    for f in sorted(glob.glob(os.path.join(ROOT, 'build', 'fit', '*', 'conversion.json'))):
        v = json.load(open(f))
        own = os.path.join(os.path.dirname(f), 'clip.json')
        if v.get('clip', '').startswith('preview/') and v['clip'] not in ids and os.path.exists(own):
            # A preview's clip lives beside it, not in the game's assets.
            d = json.load(open(own))
            clips.append({'name': v['clip'].split('/', 1)[1], 'group': 'preview', 'duration': d.get('duration', 500), 'hold': False,
                          'priority': d.get('priority', ''), 'authored': False, 'tracks': compile_clip(d, poses)})
            ids.add(v['clip'])
        if v.get('clip') in ids:
            convs.append(v)
    html = open(TEMPLATE).read().replace('/*CLIPS*/[]', json.dumps(clips, separators=(',', ':')))
    html = html.replace('/*CONVERSIONS*/[]', json.dumps(convs, separators=(',', ':')))
    html = html.replace('/*BEFORE*/{}', json.dumps(before, separators=(',', ':')))
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    open(OUT, 'w').write(html)
    print(f'{OUT}: {len(clips)} player clips, {len(convs)} conversions, {len(before)} changed, {len(html) // 1024} KB')


if __name__ == '__main__':
    main()
