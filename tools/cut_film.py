#!/usr/bin/env python3
"""Cuts a narrated video from the clips tools/film.py made.

    python3 -B tools/cut_film.py CUT.json OUT.mp4 --clips DIR --work DIR [--stills SHEET.png]

CUT.json holds the whole edit. ``beats`` in order, each with what is said over it (``say``: lines of ``lines``; WORK/voice/ID.wav
is the narrator reading them) and the ``shots`` it is said over: ``clip``, ``at`` (seconds into it), ``len`` (or a share of what
the beat has left), ``speed``, ``hold`` (one picture held), ``zoom`` [from, to], ``cx``/``cy`` (where it zooms to), ``label`` /
``sub`` / ``rgb`` (a name in the corner), ``big`` (a title over it), ``sfx`` [[event, seconds, gain]]. ``music``: [{file, from,
start, end, gain}] in beats. The pictures of a shot come from its own clip only: one that is a little
too short is played slower, and one that is much too short stops the edit.

The sound is the game's own, at the moment each was played (its .sounds, beside the clip), under the narrator, mastered to
-14 LUFS. The captions and names are drawn by libass. WORK holds the voice, the music and the fonts; none of it is in the repo.
"""
import argparse
import json
import os
import subprocess
import sys
from concurrent.futures import ThreadPoolExecutor

import numpy as np
import soundfile as sf
from scipy import signal

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from film_sounds import SR, Sounds, repitch  # noqa: E402

FPS, W, H = 30, 1920, 1080


def ff(*a):
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', *a], check=True)


def length(path):
    return float(subprocess.run(['ffprobe', '-v', 'error', '-show_entries', 'format=duration', '-of', 'csv=p=0', path], capture_output=True, text=True, check=True).stdout)


def load(path):
    r = subprocess.run(['ffmpeg', '-v', 'error', '-i', path, '-f', 'f32le', '-ac', '2', '-ar', str(SR), '-'], capture_output=True, check=True).stdout
    return np.frombuffer(r, np.float32).reshape(-1, 2).copy()


def plan(cut, clips, work):
    """Every shot and every line with its time in the film."""
    t, shots, says, starts = 0.0, [], [], {}
    for b in cut['beats']:
        starts[b['id']] = t
        at = t + b.get('lead', 0.15)
        for i in b.get('say', []):
            n = sf.info(os.path.join(work, 'voice', i + '.wav')).duration
            says.append((i, at, n))
            at += n + b.get('gap', 0.28)
        total = max(at - t + b.get('tail', 0.1), b.get('min', 0))
        fixed = sum(s.get('len', 0) for s in b['shots'])
        free = [s for s in b['shots'] if 'len' not in s]
        if free:
            for s in free:
                s['len'] = (total - fixed) / len(free)
        elif fixed < total:
            b['shots'][-1]['len'] += total - fixed
        for s in b['shots']:
            n = max(1, round((t + s['len']) * FPS) - round(t * FPS))
            s = dict(s, t0=round(t * FPS) / FPS, n=n)
            path = os.path.join(clips, s['clip'] + '.mp4')
            need = s.get('at', 0) + (0 if s.get('hold') else n / FPS * s.get('speed', 1))
            have = length(path) - s.get('at', 0)
            if need > have + s.get('at', 0) and have / (n / FPS) >= 0.5:
                s['speed'] = have / (n / FPS)       # (A little short: played a little slower.)
            elif need > length(path) + 0.05:
                raise SystemExit('%s: %s is %.1f s, this shot needs it up to %.1f' % (b['id'], s['clip'], length(path), need))
            shots.append(s)
            t += s['len']
    return shots, says, starts, round(t * FPS) / FPS


def draw(i, s, clips, tmp):
    z0, z1 = s.get('zoom', [1.0, 1.04])
    cx, cy = s.get('cx', 0.5), s.get('cy', 0.5)
    n = s['n']
    z = '(%f+(%f)*on/%d)' % (z0, z1 - z0, max(1, n - 1))
    f = []
    if s.get('hold'):
        f.append('trim=end_frame=1,loop=%d:1:0,setpts=N/%d/TB' % (n, FPS))
    else:
        f.append('setpts=(PTS-STARTPTS)/%f,fps=%d' % (s.get('speed', 1), FPS))
        f.append('tpad=stop_mode=clone:stop=3')
    # (Drawn at twice the size first: zoompan moves by whole pixels.)
    f.append('scale=%d:%d:flags=bicubic' % (W * 2, H * 2))
    f.append("zoompan=z='%s':x='(iw-iw/zoom)*%f':y='(ih-ih/zoom)*%f':d=1:s=%dx%d:fps=%d" % (z, cx, cy, W, H, FPS))
    if s.get('eq'):
        f.append('eq=' + s['eq'])
    out = os.path.join(tmp, 's%03d.mp4' % i)
    ff('-ss', '%.3f' % s.get('at', 0), '-i', os.path.join(clips, s['clip'] + '.mp4'), '-vf', ','.join(f), '-frames:v', str(n), '-an',
       '-c:v', 'libx264', '-preset', 'ultrafast', '-crf', '12', '-pix_fmt', 'yuv420p', '-threads', '1', out)
    return out


def stamp(t):
    c = int(round(t * 100))
    return '%d:%02d:%02d.%02d' % (c // 360000, c // 6000 % 60, c // 100 % 60, c % 100)


def bgr(rgb):
    return '&H%02X%02X%02X&' % (rgb[2], rgb[1], rgb[0])


def titles(cut, shots, says, path):
    o = ['[Script Info]', 'PlayResX: %d' % W, 'PlayResY: %d' % H, 'WrapStyle: 2', 'ScaledBorderAndShadow: yes', '', '[V4+ Styles]',
         'Format: Name, Fontname, Fontsize, PrimaryColour, OutlineColour, BackColour, Bold, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV',
         'Style: Say,Montserrat ExtraBold,92,&H00FFFFFF,&H00000000,&H80000000,0,1,6,0,2,100,100,70',
         'Style: Name,Anton,150,&H00FFFFFF,&H00000000,&H80000000,0,1,5,0,7,84,84,62',
         'Style: Sub,Montserrat ExtraBold,64,&H00FFFFFF,&H00000000,&H80000000,0,1,4,0,7,90,84,212',
         'Style: Big,Anton,290,&H00FFFFFF,&H00000000,&H80000000,0,1,8,0,5,40,40,0', '',
         '[Events]', 'Format: Layer, Start, End, Style, Text']
    for i, at, n in says:
        words = cut['lines'][i].split()
        weight = [len(w) + 2 + (5 if w[-1] in '.?!:' else 3 if w[-1] == ',' else 0) for w in words]
        t, group, begun = at, [], at
        for k, w in enumerate(words):
            t += n * weight[k] / sum(weight)
            group.append(w)
            if len(' '.join(group)) > 24 or w[-1] in '.?!,:' or k == len(words) - 1:
                if k < len(words) - 1 and len(words) - 1 - k == 1 and w[-1] not in '.?!':
                    continue    # (never a last word on its own)
                o.append('Dialogue: 1,%s,%s,Say,{\\fscx92\\fscy92\\t(0,70,\\fscx100\\fscy100)}%s' % (stamp(begun), stamp(t), ' '.join(group)))
                group, begun = [], t
    for s in shots:
        a, b = s['t0'], s['t0'] + s.get('show', s['n'] / FPS)
        if s.get('label'):
            o.append('Dialogue: 2,%s,%s,Name,{\\fad(80,60)\\c%s\\move(44,62,84,62,0,140)}%s' % (stamp(a), stamp(b), bgr(s.get('rgb', [255, 255, 255])), s['label']))
        if s.get('sub'):
            o.append('Dialogue: 2,%s,%s,Sub,{\\fad(120,60)}%s' % (stamp(a), stamp(b), s['sub']))
        if s.get('big'):
            o.append('Dialogue: 3,%s,%s,Big,{\\fscx112\\fscy112\\t(0,110,\\fscx100\\fscy100)\\fad(0,120)}%s' % (stamp(a), stamp(b), s['big']))
    open(path, 'w').write('\n'.join(o) + '\n')


def rms(x):
    return 20 * np.log10(np.sqrt((x ** 2).mean()) + 1e-9)


def follow(x, attack=0.05, release=0.35):
    """How loud a track is just then, 0..1, quick to rise and slow to fall."""
    hop = SR // 100
    e = np.abs(x).max(axis=1)[:len(x) // hop * hop].reshape(-1, hop).max(axis=1)
    out, v = np.zeros(len(e)), 0.0
    for i, a in enumerate(np.clip(e / 0.12, 0, 1)):
        v += (a - v) * (hop / SR / (attack if a > v else release) if a != v else 0)
        out[i] = min(1, v)
    return np.interp(np.arange(len(x)), np.arange(len(out)) * hop, out)[:, None]


def sound(cut, shots, says, starts, total, clips, work):
    n = int(total * SR)
    voice, game, music = (np.zeros((n, 2), np.float32) for _ in range(3))

    def put(bus, y, t, gain):
        i = int(t * SR)
        if y.ndim == 1:
            y = np.stack([y, y], 1)
        if i < 0:
            y, i = y[-i:], 0
        m = min(len(y), n - i)
        if m > 0:
            bus[i:i + m] += y[:m] * gain

    for i, at, _ in says:
        y = load(os.path.join(work, 'voice', i + '.wav'))
        put(voice, y * 10 ** ((-19 - rms(y[np.abs(y).max(axis=1) > 0.01])) / 20), at, 1)
    snd = Sounds()
    for s in shots:
        a, dur, speed = s.get('at', 0), s['n'] / FPS, s.get('speed', 1)
        path = os.path.join(clips, s['clip'] + '.sounds')
        if os.path.exists(path) and not s.get('hold') and not s.get('mute'):
            rows = open(path).read().split('\n')
            ear, last, counts = [float(v) for v in rows[0].split()], {}, {}
            for l in rows[1:]:
                p = l.split()
                if len(p) < 8 or 'music' in p[1]:
                    continue
                t = float(p[0])
                # (One that began up to a second and a half earlier is still heard when the shot cuts in on it.)
                if not a - 1.5 <= t < a + dur * speed:
                    continue
                counts[(p[1], int(t * 20))] = counts.get((p[1], int(t * 20)), 0) + 1
                if counts[(p[1], int(t * 20))] > 2 or t - last.get(p[1], -9) < 0.1:
                    continue
                last[p[1]] = t
                got = snd.load(p[1], l)
                if got is None:
                    continue
                y = repitch(got[0], float(p[7]))
                far = 0 if p[5] == 'true' else sum((float(p[2 + k]) - ear[k]) ** 2 for k in range(3)) ** 0.5
                gain = min(1, float(p[6])) * got[1] / (1 + max(0, far - 6) / 14) * (0.25 if '.break' in p[1] or '.step' in p[1] else 1)
                when = s['t0'] + (t - a) / speed
                if when < s['t0']:
                    y, when = y[int((s['t0'] - when) * SR):], s['t0']
                # (It goes when its shot does, but for a short tail.)
                keep = int((s['t0'] + dur - when + 0.25) * SR)
                y = y[:keep].copy()
                if len(y) > SR // 5:
                    y[-SR // 5:] *= np.linspace(1, 0, SR // 5)
                put(game, y, when, gain * s.get('loud', 1))
        for ev, t, gain in s.get('sfx', []):
            got = snd.load(ev, ev)
            if got is None:
                raise SystemExit('No sound ' + ev)
            put(game, got[0], s['t0'] + t, gain)
    for m in cut.get('music', []):
        y = load(os.path.join(work, 'music', m['file']))[int(m.get('from', 0) * SR):]
        a, b = starts[m['start']], starts.get(m.get('end'), total)
        k = int((b - a + 0.6) * SR)
        while len(y) < k:
            y = np.concatenate([y, y])
        y = y[:k] * 10 ** ((m.get('level', -23) - rms(y[:k])) / 20)
        y[:SR // 4] *= np.linspace(0, 1, SR // 4)[:, None]
        y[-SR:] *= np.linspace(1, 0, SR)[:, None]
        put(music, y, a, 1)
    if snd.missing:
        print('sounds not found:', snd.missing)
    loud = rms(game[np.abs(game).max(axis=1) > 0.02]) if np.any(np.abs(game) > 0.02) else -20
    game *= 10 ** ((-19 - loud) / 20)
    game = np.tanh(game * 1.2) / 1.2
    v, g = follow(voice), follow(game)
    bed = game * 10 ** (-11 * v / 20) + music * 10 ** ((-6 * v - 5 * g) / 20)
    on = np.abs(voice).max(axis=1) > 0.02
    print('the narrator over everything else: %+.1f dB' % (rms(voice[on]) - rms(bed[on])))
    return voice + bed


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('cut')
    ap.add_argument('out')
    ap.add_argument('--clips', required=True)
    ap.add_argument('--work', required=True)
    ap.add_argument('--stills')
    a = ap.parse_args()
    cut = json.load(open(a.cut))
    tmp = os.path.join(a.work, 'parts')
    os.makedirs(tmp, exist_ok=True)
    shots, says, starts, total = plan(cut, a.clips, a.work)
    print('%d shots, %.1f s' % (len(shots), total))
    with ThreadPoolExecutor(os.cpu_count()) as ex:
        parts = list(ex.map(lambda q: draw(q[0], q[1], a.clips, tmp), enumerate(shots)))
    open(os.path.join(tmp, 'list'), 'w').write(''.join("file '%s'\n" % p for p in parts))
    ass, wav = os.path.join(tmp, 't.ass'), os.path.join(tmp, 'mix.wav')
    titles(cut, shots, says, ass)
    sf.write(wav, sound(cut, shots, says, starts, total, a.clips, a.work), SR, subtype='FLOAT')
    # Loudness in two passes, so it is one gain and not a pump.
    r = subprocess.run(['ffmpeg', '-i', wav, '-af', 'loudnorm=I=-14:TP=-1.5:LRA=11:print_format=json', '-f', 'null', '-'], capture_output=True, text=True).stderr
    j = json.loads(r[r.rindex('{'):r.rindex('}') + 1])
    norm = 'volume=%.2fdB,alimiter=limit=0.72:level=false:attack=2:release=60' % (-14 - float(j['input_i']))
    ff('-f', 'concat', '-safe', '0', '-i', os.path.join(tmp, 'list'), '-i', wav, '-vf', "ass='%s':fontsdir='%s'" % (ass, os.path.join(a.work, 'fonts')),
       '-af', norm, '-c:v', 'libx264', '-preset', 'faster', '-crf', '22', '-pix_fmt', 'yuv420p', '-c:a', 'aac', '-b:a', '192k', '-ar', '48000',
       '-movflags', '+faststart', '-t', '%.3f' % total, a.out)
    if a.stills:
        ff('-i', a.out, '-vf', 'fps=1/2,scale=320:-1,tile=10x%d' % (int(total / 20) + 1), '-frames:v', '1', a.stills)


if __name__ == '__main__':
    main()
