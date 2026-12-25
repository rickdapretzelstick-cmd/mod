#!/usr/bin/env python3
"""Cuts the release video (docs/RELEASE_VIDEO_PROMPT.md) from ReleaseFilmClientTest's recordings.

    python3 tools/make_release_video.py CUT.json OUT.mp4 --dirs DIR [DIR ...] --work DIR [--stills SECONDS,...] [--preset slow]

CUT.json is the whole edit: the shots in order (each a section of the recording and where to start in it), the narrator's
lines (cut from the voice recordings by their word times) and what is written on screen. The picture is rebuilt at 60
frames a second by game time; the sound is the game's own at the frames it played on, one licensed track eased back under
the voice and the hits, and the narrator, mastered to -14 LUFS. ``--work`` holds the fonts, voice and music, none of which
live in the repository.
"""
import argparse
import json
import math
import multiprocessing
import os
import subprocess
import sys

import imageio_ffmpeg
import numpy as np
import soundfile as sf
from PIL import Image, ImageDraw, ImageFont
from scipy import signal

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import make_domain_cinematic as mdc  # noqa: E402
import make_domain_soundtrack as mds  # noqa: E402
import make_showcase as ms  # noqa: E402

SR, FPS = mds.SR, 60


def short(name):
    """A section's name without its shot number."""
    head, _, rest = name.partition('_')
    return rest if head[:1] == 'S' and head[1:].isdigit() else name


def ease(x):
    x = min(1.0, max(0.0, x))
    return x * x * (3 - 2 * x)


class Film:
    def __init__(self, cut, dirs, work):
        self.cut, self.work = cut, work
        self.runs = {d: mdc.Recording([d]) for d in dirs}
        self.scenes = {}
        # (A later folder replaces an earlier one's take of the same section.)
        for d, rec in self.runs.items():
            for sc in rec.scenes:
                self.scenes[short(sc.name)] = (d, sc)
        first = next(iter(self.runs.values()))
        self.w, self.h = cut.get('size') or (first.w, first.h)
        self.fonts = {}
        self.shots, t = [], 0.0
        for s in cut['shots']:
            s = dict(s, t0=t)
            t = round(t + s['len'], 4)
            self.shots.append(s)
        self.total = t
        self.words = self.timed_words()

    def font(self, name, size):
        key = (name, size)
        if key not in self.fonts:
            f = ImageFont.truetype(os.path.join(self.work, 'fonts', name), size)
            if name.startswith('Montserrat'):
                f.set_variation_by_axes([900])
            self.fonts[key] = f
        return self.fonts[key]

    # ---- Picture ----
    def picture(self, s, k):
        """The shot's own picture, k output frames in."""
        if s.get('card') or s.get('black'):
            return np.zeros((self.h, self.w, 3), np.float32)
        d, sc = self.scenes[s['from']]
        n = sc.count(FPS)
        # ``rate``: how fast it plays against how it was filmed (sections filmed slowed are already slow).
        kk = int(s.get('at', 0) * FPS + k * s.get('rate', 1))
        arr = sc.raw(min(n - 1, kk), FPS)
        if arr.shape[:2] != (self.h, self.w):
            arr = np.asarray(Image.fromarray(arr.clip(0, 255).astype(np.uint8)).resize((self.w, self.h), Image.LANCZOS), dtype=np.float32)
        return arr

    def push(self, s, k, arr):
        """Punches in on a hit and drifts in slowly otherwise, with a short shake after each hit."""
        t = k / FPS
        zoom, dx, dy = s.get('zoom', 1.0) + s.get('drift', 0.0) * t, 0.0, 0.0
        for h in s.get('hits', []):
            a = t - h
            if 0 <= a < 0.45:
                p = math.exp(-a * 9)
                zoom += 0.07 * p
                dx += 0.012 * p * math.sin(a * 95)
                dy += 0.010 * p * math.cos(a * 118)
        if abs(zoom - 1) < 0.002 and not dx and not dy:
            return arr
        w, h = self.w, self.h
        zoom = max(zoom, 1 + 2 * max(abs(dx), abs(dy)))
        cw, ch = w / zoom, h / zoom
        cx, cy = w * (s.get('cx', 0.5) + dx), h * (s.get('cy', 0.5) + dy)
        x0, y0 = min(max(0, cx - cw / 2), w - cw), min(max(0, cy - ch / 2), h - ch)
        im = Image.fromarray(arr.clip(0, 255).astype(np.uint8)).resize((w, h), Image.BICUBIC, box=(x0, y0, x0 + cw, y0 + ch))
        return np.asarray(im, dtype=np.float32)

    def grade(self, arr):
        """A little contrast and colour, so a day scene isn't flat beside a night one."""
        x = arr / 255
        x = x + 0.10 * (x - x * x) * (2 * x - 1) * 2
        g = x.mean(axis=2, keepdims=True)
        return (g + (x - g) * 1.10) * 255

    def tag(self, d, s, t, length):
        """The move's name: large, its fighter's colour, wiped in from the left."""
        if not s.get('tag'):
            return
        w, h = self.w, self.h
        a = min(ease(t / 0.16), ease((length - t) / 0.12))
        if a <= 0:
            return
        big, small = self.font('Anton-Regular.ttf', int(h * 0.088)), self.font('Montserrat.ttf', int(h * 0.026))
        x, y = int(w * 0.045 - (1 - a) * w * 0.05), int(h * 0.075)
        rgb = tuple(s.get('rgb', (255, 255, 255)))
        al = int(255 * a)
        if s.get('who'):
            d.text((x + int(h * 0.02), y), s['who'], font=small, fill=(255, 255, 255, al), stroke_width=max(2, h // 360), stroke_fill=(0, 0, 0, al))
            y += int(h * 0.036)
        tall = int(h * 0.096)
        d.rectangle((x - int(h * 0.004), int(h * 0.078), x + int(h * 0.006), y + tall), fill=rgb + (al,))
        d.text((x + int(h * 0.02), y - int(h * 0.012)), s['tag'], font=big, fill=rgb + (al,), stroke_width=max(3, h // 216), stroke_fill=(0, 0, 0, al))

    def timed_words(self):
        """Every narrated word with its time in the film, grouped into the few that are on screen together."""
        out = []
        for v in self.cut['voice']:
            ws = json.load(open(os.path.join(self.work, 'voice', v['take'] + '.json')))
            ws = [q for q in ws if v['a'] - 0.03 <= q['start'] < v['b'] and q['end'] > q['start']]
            group = []
            show = v.get('text', {})
            for i, q in enumerate(ws):
                word = show.get(q['text'], q['text'])
                group.append((word, v['at'] + q['start'] - v['a'], v['at'] + q['end'] - v['a']))
                gap = ws[i + 1]['start'] - q['end'] if i + 1 < len(ws) else 9
                if len(group) >= 4 or q['text'][-1] in '.?!,' or gap > 0.25:
                    out.append(group)
                    group = []
            if group:
                out.append(group)
        return out

    def subtitle(self, d, t):
        """The words being said, the current one lit."""
        w, h = self.w, self.h
        for i, g in enumerate(self.words):
            end = g[-1][2] + 0.22
            if i + 1 < len(self.words):
                end = min(end, self.words[i + 1][0][1])
            if not g[0][1] - 0.04 <= t < end:
                continue
            f = self.font('Montserrat.ttf', int(h * 0.056))
            space = f.getlength(' ')
            text = [(q[0].upper().rstrip('.,'), q[1], q[2]) for q in g]
            total = sum(f.getlength(q[0]) for q in text) + space * (len(text) - 1)
            x, y = w / 2 - total / 2, h * 0.845
            pop = 1 - ease((t - g[0][1] + 0.04) / 0.08)
            for word, a, b in text:
                lit = a - 0.02 <= t
                d.text((x, y + pop * h * 0.012), word, font=f, anchor='lm', fill=(255, 214, 64, 255) if lit and t < b + 0.08 else (255, 255, 255, 255),
                       stroke_width=max(4, h // 170), stroke_fill=(0, 0, 0, 255))
                x += f.getlength(word) + space
            return

    def card(self, d, s, t, length):
        w, h = self.w, self.h
        for line in s.get('lines', []):
            a = min(ease((t - line.get('in', 0)) / 0.18), ease((length - t) / 0.25) if s.get('out') else 1)
            if a <= 0:
                continue
            f = self.font(line.get('font', 'Anton-Regular.ttf'), int(h * line['size']))
            d.text((w / 2, h * line['y'] + (1 - a) * h * 0.02), line['text'], font=f, anchor='mm', fill=tuple(line.get('rgb', (255, 255, 255))) + (int(255 * a),),
                   stroke_width=max(3, h // 216), stroke_fill=(0, 0, 0, int(255 * a)))

    def frame(self, i):
        t = i / FPS
        s = next((q for q in reversed(self.shots) if q['t0'] <= t + 1e-6), self.shots[0])
        k = i - int(round(s['t0'] * FPS))
        arr = self.push(s, k, self.picture(s, k))
        if not s.get('card'):
            arr = self.grade(arr)
        lt = k / FPS
        if s.get('dim'):
            arr = arr * s['dim']
        if s.get('flash') and lt < 0.2:
            arr = arr + (255 - arr) * (1 - lt / 0.2) ** 2 * s['flash']
        if s.get('fade_in') and lt < s['fade_in']:
            arr = arr * (lt / s['fade_in'])
        left = s['len'] - lt
        if s.get('fade_out') and left < s['fade_out']:
            arr = arr * max(0, left / s['fade_out'])
        im = Image.fromarray(arr.clip(0, 255).astype(np.uint8)).convert('RGB')
        layer = Image.new('RGBA', im.size, (0, 0, 0, 0))
        d = ImageDraw.Draw(layer)
        # (A name stays up across the shots that carry on under it.)
        self.tag(d, s, lt, s['len'])
        self.card(d, s, lt, s['len'])
        if not s.get('quiet'):
            self.subtitle(d, t)
        im.paste(layer, (0, 0), layer)
        return np.asarray(im)

    # ---- Sound ----
    def load(self, path):
        raw = subprocess.run([imageio_ffmpeg.get_ffmpeg_exe(), '-v', 'error', '-i', path, '-f', 'f32le', '-ac', '2', '-ar', str(SR), '-'],
                             capture_output=True, check=True).stdout
        return np.frombuffer(raw, np.float32).reshape(-1, 2).copy()

    def sound(self):
        n = int(self.total * SR)
        effects = np.zeros(n + SR, np.float32)
        for s in self.shots:
            if s.get('card') or s.get('black') or s.get('mute'):
                continue
            d, sc = self.scenes[s['from']]
            step = 20 * sc.speed * s.get('rate', 1)
            lo = sc.t0 + s.get('at', 0) * 20 * sc.speed
            hi = lo + (s['len'] + s.get('ring', 0)) * step
            one = ms.game_sounds([(d, [(sc, s['t0'] - s.get('at', 0), lo, hi)])], self.total)[:n + SR]
            # The shot's own sounds, let ring on a moment past the cut.
            env = np.zeros(n + SR, np.float32)
            a, b = int(s['t0'] * SR), int((s['t0'] + s['len']) * SR)
            tail = min(n + SR, b + int(s.get('tail', 0.5) * SR))
            env[a:b] = 1
            env[b:tail] = np.linspace(1, 0, tail - b) ** 2
            effects += one * env * s.get('gain', 1.0)
        effects = effects[:n]
        voice = np.zeros((n, 2), np.float32)
        takes = {}
        for v in self.cut['voice']:
            if v['take'] not in takes:
                x = self.load(os.path.join(self.work, 'voice', v['take'] + '.mp3'))
                takes[v['take']] = x * 10 ** ((-16 - mds.lufs(x)) / 20)
            # (A breath of room either side of the words, faded.)
            a, b = max(0, int((v['a'] - 0.05) * SR)), int((v['b'] + 0.12) * SR)
            clip = mds.fade(takes[v['take']][a:b], 0.02, 0.06)
            at = int((v['at'] - 0.05) * SR)
            m = min(len(clip), n - at)
            voice[at:at + m] += clip[:m]
        fx = np.stack([effects, effects], 1)
        peak = np.percentile(np.abs(fx[np.abs(fx) > 1e-3]), 99.5) if (np.abs(fx) > 1e-3).any() else 1
        fx = np.tanh(fx / peak * 0.8) * 0.62
        music = np.zeros((n, 2), np.float32)
        for m in self.cut['music']:
            x = self.load(os.path.join(self.work, m['file']))
            a = int(m.get('from', 0) * SR)
            seg = x[a:a + int(m['len'] * SR)]
            seg = seg * 10 ** ((m.get('lufs', -17) - mds.lufs(seg)) / 20)
            seg = mds.fade(seg, m.get('in', 0.01), m.get('out', 0.05))
            at = int(m['at'] * SR)
            c = min(len(seg), n - at)
            music[at:at + c] += seg[:c]
        speaking = mds.duck_gain(voice, 9.0)[:n]
        hits = mds.duck_gain(fx, 4.0)[:n]
        under = mds.duck_gain(voice, 7.0)[:n]
        shape = lambda g: g[:, None] if g.ndim == 1 else g  # noqa: E731
        mix = voice * 1.0 + fx * shape(under) + music * shape(speaking) * shape(hits)
        bed = fx * shape(under) + music * shape(speaking) * shape(hits)
        on = np.abs(voice).max(axis=1) > 0.02
        rms = lambda x: 20 * math.log10(math.sqrt(float((x ** 2).mean())) + 1e-9)  # noqa: E731
        print('voice over everything else while speaking: %+.1f dB' % (rms(voice[on]) - rms(bed[on])))
        return mix


def render(film, path, lo, hi, a):
    """Frames lo to hi of the picture, on their own (a cut's parts are drawn side by side and joined)."""
    wr = mdc.Writer(path, film.w, film.h, FPS, crf=a.crf, preset=a.preset)
    wr.part('film', 'film', (film.frame(i).astype(np.float32) for i in range(lo, hi)))
    wr.close()


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('cut')
    ap.add_argument('out')
    ap.add_argument('--dirs', nargs='+', required=True)
    ap.add_argument('--work', required=True)
    ap.add_argument('--stills', help='only these moments (seconds), as OUT_<t>.png')
    ap.add_argument('--preset', default='medium')
    ap.add_argument('--crf', type=int, default=18)
    ap.add_argument('--audio-only', action='store_true')
    ap.add_argument('--jobs', type=int, default=3)
    ap.add_argument('--frames', help='LO:HI, only these frames of the picture, without sound (to be joined later)')
    a = ap.parse_args()
    film = Film(json.load(open(a.cut)), a.dirs, a.work)
    print('%.2f s, %d shots' % (film.total, len(film.shots)))
    for s in film.shots:
        if s.get('from'):
            _, sc = film.scenes[s['from']]
            over = s.get('at', 0) + s['len'] * s.get('rate', 1) - sc.seconds(FPS)
            if over > 0.02:
                print('runs %.2f s past its take: %s at %.2f' % (over, s['from'], s['t0']))
    if a.stills:
        for t in a.stills.split(','):
            Image.fromarray(film.frame(int(float(t) * FPS))).save('%s_%06.2f.png' % (os.path.splitext(a.out)[0], float(t)))
        return
    if a.frames:
        render(film, a.out, *map(int, a.frames.split(':')), a)
        return
    wav = os.path.splitext(a.out)[0] + '.wav'
    sf.write(wav + '.raw.wav', mds.master(film.sound(), film.total), SR)
    mds.limit(wav + '.raw.wav', wav)
    os.remove(wav + '.raw.wav')
    if a.audio_only:
        return
    base, total = os.path.splitext(a.out)[0], int(round(film.total * FPS))
    silent, edges = base + '.silent.mp4', [total * k // a.jobs for k in range(a.jobs + 1)]
    parts = ['%s.part%d.mp4' % (base, k) for k in range(a.jobs)]
    workers = [multiprocessing.get_context('fork').Process(target=render, args=(film, p, lo, hi, a)) for p, lo, hi in zip(parts, edges, edges[1:])]
    for w in workers:
        w.start()
    for w in workers:
        w.join()
    if any(w.exitcode for w in workers):
        sys.exit('a part failed to render')
    with open(base + '.parts.txt', 'w') as f:
        f.writelines("file '%s'\n" % os.path.abspath(p) for p in parts)
    subprocess.run([imageio_ffmpeg.get_ffmpeg_exe(), '-y', '-v', 'error', '-f', 'concat', '-safe', '0', '-i', base + '.parts.txt', '-c', 'copy', silent], check=True)
    for p in parts + [base + '.parts.txt']:
        os.remove(p)
    subprocess.run([imageio_ffmpeg.get_ffmpeg_exe(), '-y', '-v', 'error', '-i', silent, '-i', wav, '-c:v', 'copy', '-c:a', 'aac', '-b:a', '256k',
                    '-movflags', '+faststart', '-shortest', a.out], check=True)
    os.remove(silent)
    print('wrote', a.out)


if __name__ == '__main__':
    main()
