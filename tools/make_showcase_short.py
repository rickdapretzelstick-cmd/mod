#!/usr/bin/env python3
"""Builds a vertical YouTube Short teaser (720x1280, 60 fps) from the showcase recordings, to send people to the full video.

Usage: python3 tools/make_showcase_short.py OUT.mp4 DIR [DIR ...] [--preview FRAMES.jpg]
       python3 tools/make_showcase_short.py OUT.mp4 SHORT_DIR --native [--grid judas] [--no-music] [--cues CUES.txt]

--native builds the Short from a run filmed upright for it (ShowcaseFilmClientTest with JJK_SCENES=short, a 720x1280
window): its shots as recorded, captions fitted to the narrow frame, a white flash on each cut, the game's own sounds
over a music bed, and the same end card. --grid judas cuts it on a beat grid instead (GRIDS: the tempo, and per shot
its beats and the game sound it hangs on): every cut on a beat and each shot's hit on its beat, the in-points worked out
from the recording's own sound log so a re-shoot stays in time. --no-music leaves the bed out (the song goes on in the
edit); --cues writes the cut list in seconds, bars and beats.

The DIRs are the same recording runs tools/make_showcase.py takes. The teaser is the showcase's hook re-cut for a phone:
each clip is cropped to 9:16 around where its action is (CLIPS: section, seconds in, crop centre as a fraction of the
width), hard cut on the bass hits of purple_music, with a headline over the top and an end card that points at the
full video. It is short so it loops. --preview writes one frame of each clip, to check the crops, and stops.
"""
import argparse
import os
import re
import subprocess
import sys
import tempfile

import imageio_ffmpeg
import numpy as np
import soundfile as sf
from PIL import Image, ImageDraw, ImageFont

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import make_domain_cinematic as mdc  # noqa: E402
import make_domain_soundtrack as mds  # noqa: E402
import make_showcase as ms  # noqa: E402

W, H, FPS, SR = 720, 1280, 60, ms.SR
CUTS = ms.HOOK_CUTS
CLIPS = [
    ('GOJO_SIXEYES', 1.3, 0.50),
    ('YUJI_BLACKFLASH', 0.25, 0.47),
    ('SHOW0', 1.4, 0.50),
    ('GOJO_PURPLE', 2.3, 0.70),
    ('SHOW1', 3.4, 0.50),
    ('RYU_ELD', 2.75, 0.68),
    ('SHOW2', 4.1, 0.50),
    ('GOJO_MAXBLUE', 1.6, 0.46),
    ('CLASH_Dgojo', 4.0, 0.46),
    ('SHOW3', 4.2, 0.60),
]
HEADLINE = ('JUJUTSU SHENANIGANS', 'IN MINECRAFT')
END_SECONDS = 2.6
END_LINES = ('FULL SHOWCASE', 'EVERY TECHNIQUE · EVERY DOMAIN', 'WATCH IT NOW')
TINT = (150, 176, 255)
NATIVE_MUSIC = 'clash_music'   # the domain clash's theme: 28 s of drive under the upright Short


def vertical(frame, cx):
    """The 9:16 slice of a 16:9 picture centred at ``cx`` (0..1 of its width), scaled to the Short's size."""
    h, w = frame.shape[:2]
    cw = int(round(h * 9 / 16))
    x0 = int(round(cx * w - cw / 2))
    x0 = max(0, min(w - cw, x0))
    im = Image.fromarray(frame[:, x0:x0 + cw].clip(0, 255).astype(np.uint8)).resize((W, H), Image.LANCZOS)
    return im


def stroke_text(d, xy, text, size, fill, stroke=6):
    font = ImageFont.truetype(mdc.BOLD, size)
    d.text(xy, text, font=font, fill=fill, anchor='mm', stroke_width=stroke, stroke_fill=(0, 0, 0))


def clip_frames(rec):
    marks = [int(round(c * FPS)) for c in CUTS]
    n = 0
    for i, (section, start, cx) in enumerate(CLIPS):
        g, k0 = ms.find(rec, section)
        for j in range(marks[i + 1] - marks[i]):
            s, kk = g.locate(min(g.count(FPS) - 1, k0 + int(start * FPS) + j), FPS)
            im = vertical(s.raw(kk, FPS), cx)
            d = ImageDraw.Draw(im)
            # The headline sits in the top third (clear of the Shorts UI at the bottom and right).
            pop = min(1.0, n / (FPS * 0.15))
            size = int(64 * (0.85 + 0.15 * pop))
            stroke_text(d, (W // 2, int(H * 0.17)), HEADLINE[0], int(size * 0.62), (255, 255, 255))
            stroke_text(d, (W // 2, int(H * 0.17) + 70), HEADLINE[1], size, TINT)
            n += 1
            yield np.asarray(im, dtype=np.float32)


def end_frames():
    base = Image.new('RGB', (W, H), (0, 0, 0))
    d = ImageDraw.Draw(base)
    stroke_text(d, (W // 2, int(H * 0.40)), END_LINES[0], 62, (255, 255, 255), 0)
    stroke_text(d, (W // 2, int(H * 0.40) + 80), END_LINES[1], 30, TINT, 0)
    stroke_text(d, (W // 2, int(H * 0.40) + 190), END_LINES[2], 46, (255, 255, 255), 0)
    # An arrow down to where the Short links the full video.
    ax, ay = W // 2, int(H * 0.40) + 270
    d.polygon([(ax - 34, ay), (ax + 34, ay), (ax, ay + 44)], fill=(255, 70, 70))
    base = np.asarray(base, dtype=np.float32)
    n = int(END_SECONDS * FPS)
    for k in range(n):
        t = k / FPS
        flash = max(0.0, 1 - t / 0.25)
        yield np.maximum(base * min(1, t / 0.2), np.full_like(base, 255 * flash))


def fitted(d, text, size, max_w):
    """The largest font up to ``size`` that keeps ``text`` within ``max_w``."""
    while size > 18 and ImageFont.truetype(mdc.BOLD, size).getlength(text) > max_w:
        size -= 2
    return size


def native_frames(rec):
    """The upright recording's shots, hard cut through a short white flash, captioned for a phone."""
    first = True
    for g in rec.groups:
        n = g.count(FPS)
        for k in range(n):
            s, kk = g.locate(k, FPS)
            im = Image.fromarray(s.raw(kk, FPS)[:H, :W].clip(0, 255).astype(np.uint8))
            d = ImageDraw.Draw(im)
            stroke_text(d, (W // 2, int(H * 0.085)), 'JJS IN MINECRAFT', 40, (255, 255, 255), 5)
            age = kk / FPS
            window = min(mdc.CAPTION_SECONDS, s.count(FPS) / FPS)
            if s.top and age < window:
                a = min(1, age / 0.15, (window - age) / 0.3)
                col = tuple(int(v * a) for v in s.rgb)
                y = int(H * 0.64)
                if s.sub:
                    stroke_text(d, (W // 2, y - 52), s.top, fitted(d, s.top, 38, W * 0.86), (int(255 * a),) * 3, 5)
                    stroke_text(d, (W // 2, y + 12), s.sub, fitted(d, s.sub, 74, W * 0.9), col, 7)
                else:
                    stroke_text(d, (W // 2, y), s.top, fitted(d, s.top, 74, W * 0.9), col, 7)
            arr = np.asarray(im, dtype=np.float32)
            if first:
                arr = arr * min(1, k / (FPS * 0.2))
            elif k < FPS * 0.12:
                f = 1 - k / (FPS * 0.12)
                arr = arr + (255 - arr) * f * 0.85
            yield arr
        first = False


# Beat grids for the upright Short. Each shot: (its first section, the game sound its hit makes, the beat that hit lands
# on, its first beat, its last beat). Beats count from the film's first frame (a downbeat); the end card fills the rest.
GRIDS = {
    # Lady Gaga, "Judas": 131 BPM in 4/4 (Musicnotes, via Wikipedia). Lay the song on with a downbeat of its chorus at
    # the film's first frame. The hits that the footage has room for land on bar lines (beats 16, 24, 28, 40).
    'judas': (131.0, [
        ('SH_SIXEYES', 'jjk:awaken', 1, 0, 4),
        ('SH_BLUE', 'jjk:hit_heavy', 7, 4, 8),
        ('SH_PURPLE', 'jjk:purple_fire', 14, 8, 15),
        ('SH_DIVERGENT', 'jjk:black_flash', 16, 15, 20),
        ('SH_TRUELOVE', 'jjk:true_love_arm', 24, 20, 26),
        ('SH_ELD', 'jjk:ryu_ult_fire', 28, 26, 35),
        ('SH_SHRINE', 'jjk:shrine_expand', 40, 35, 44),
    ], 52),
}


def shot_clock(g):
    """Where each of a shot's sections starts on the shot's own output clock, and a game time -> output time map."""
    starts, k = [], 0
    for sc in g.scenes:
        starts.append(k / FPS)
        k += sc.count(FPS)

    def at(t):
        for sc, st in zip(reversed(g.scenes), reversed(starts)):
            if t >= sc.t0 - 0.5:
                return st + max(0.0, t - sc.t0) / (20.0 * sc.speed)
        return 0.0
    return starts, at


def gridded(rec, grid):
    """[(group, in seconds, beats from, beats to)] for each shot on ``grid``, its hit on its beat."""
    bpm, plan, _ = GRIDS[grid]
    beat = 60.0 / bpm
    out = []
    for first, sound, hit_beat, b0, b1 in plan:
        g, _ = ms.find(rec, first)
        run = os.path.dirname(rec.rows[g.scenes[0].a][1])
        _, at = shot_clock(g)
        hits = [float(l.split()[0]) for l in open(os.path.join(run, 'sounds.txt'))
                if l.split()[1] == sound and g.scenes[0].t0 - 0.5 <= float(l.split()[0]) <= g.scenes[-1].t1 + 0.5]
        if not hits:
            raise SystemExit('no %s in shot %s' % (sound, first))
        t_in = at(hits[0]) - (hit_beat - b0) * beat
        length = g.count(FPS) / FPS
        need = (b1 - b0) * beat
        if t_in < 0 or t_in + need > length + 0.05:
            print('warning: %s needs %.2f-%.2f s of a %.2f s shot (held at the ends)' % (first, t_in, t_in + need, length))
        out.append((g, t_in, b0, b1))
    return out, beat


def caption_on(d, s, age):
    window = min(mdc.CAPTION_SECONDS, s.count(FPS) / FPS)
    if not s.top or age >= window:
        return
    a = min(1, age / 0.15, (window - age) / 0.3)
    col = tuple(int(v * a) for v in s.rgb)
    y = int(H * 0.64)
    if s.sub:
        stroke_text(d, (W // 2, y - 52), s.top, fitted(d, s.top, 38, W * 0.86), (int(255 * a),) * 3, 5)
        stroke_text(d, (W // 2, y + 12), s.sub, fitted(d, s.sub, 74, W * 0.9), col, 7)
    else:
        stroke_text(d, (W // 2, y), s.top, fitted(d, s.top, 74, W * 0.9), col, 7)


def grid_frames(rec, shots, beat, end_beat):
    """The shots on the beat grid (cut through a short white flash), then the end card to the last beat."""
    for i, (g, t_in, b0, b1) in enumerate(shots):
        starts, _ = shot_clock(g)
        f0, f1 = int(round(b0 * beat * FPS)), int(round(b1 * beat * FPS))
        last = g.count(FPS) - 1
        for j in range(f1 - f0):
            k = max(0, min(last, int(round(t_in * FPS)) + j))
            s, kk = g.locate(k, FPS)
            im = Image.fromarray(s.raw(kk, FPS)[:H, :W].clip(0, 255).astype(np.uint8))
            d = ImageDraw.Draw(im)
            stroke_text(d, (W // 2, int(H * 0.085)), 'JJS IN MINECRAFT', 40, (255, 255, 255), 5)
            # A caption counts from when its section comes on screen.
            st = starts[g.scenes.index(s)]
            caption_on(d, s, max(0.0, kk / FPS - max(0.0, t_in - st)))
            arr = np.asarray(im, dtype=np.float32)
            if i == 0:
                arr = arr * min(1, j / (FPS * 0.12))
            elif j < FPS * 0.1:
                arr = arr + (255 - arr) * (1 - j / (FPS * 0.1)) * 0.85
            yield arr
    n_end = int(round(end_beat * beat * FPS)) - int(round(shots[-1][3] * beat * FPS))
    global END_SECONDS
    END_SECONDS = n_end / FPS
    yield from end_frames()


def native(args):
    rec = mdc.Recording(args.dirs)
    assert (rec.w, rec.h) == (W, H), 'not an upright recording: %dx%d' % (rec.w, rec.h)
    work = tempfile.mkdtemp(prefix='short_')
    film = os.path.join(work, 'film.mp4')
    proc = subprocess.Popen([imageio_ffmpeg.get_ffmpeg_exe(), '-y', '-loglevel', 'error', '-f', 'rawvideo', '-pix_fmt', 'rgb24',
                             '-s', '%dx%d' % (W, H), '-r', str(FPS), '-i', '-', '-c:v', 'libx264', '-preset', 'slow', '-crf', '18',
                             '-pix_fmt', 'yuv420p', film], stdin=subprocess.PIPE)
    n, placed = 0, []
    if args.grid:
        shots, beat = gridded(rec, args.grid)
        end_beat = GRIDS[args.grid][2]
        cues = []
        for g, t_in, b0, b1 in shots:
            starts, _ = shot_clock(g)
            film0 = b0 * beat
            offs = []
            for sc, st in zip(g.scenes, starts):
                # This section's own start on the film clock, and the part of it on screen (in game time).
                at = film0 + st - t_in
                lo_out, hi_out = max(st, t_in), min(st + sc.count(FPS) / FPS, t_in + (b1 - b0) * beat)
                if hi_out <= lo_out:
                    continue
                gt = lambda o: sc.t0 + (o - st) * 20.0 * sc.speed
                offs.append((sc, at, gt(lo_out) - 0.5, gt(hi_out)))
            placed.append((os.path.dirname(rec.rows[g.scenes[0].a][1]), offs))
            cues.append((b0, re.sub(r'^S\d+_SH_', '', g.scenes[0].name)))
        cues.append((end_beat - 8, 'END CARD'))
        frames = grid_frames(rec, shots, beat, end_beat)
        if args.cues:
            with open(args.cues, 'w') as f:
                f.write('# %s at %.0f BPM: put a downbeat of the song at 0:00.000\n' % (args.grid, 60 / beat))
                for b, name in cues:
                    f.write('%7.3f s  bar %2d beat %d  %s\n' % (b * beat, b // 4 + 1, b % 4 + 1, name))
                f.write('%7.3f s  bar %2d beat 1  end\n' % (end_beat * beat, end_beat // 4 + 1))
    else:
        for g in rec.groups:
            offs, k = [], 0
            for sc in g.scenes:
                offs.append((sc, (n + k) / FPS))
                k += sc.count(FPS)
            placed.append((os.path.dirname(rec.rows[g.scenes[0].a][1]), offs))
            n += k
        frames = (f for part in (native_frames(rec), end_frames()) for f in part)
    count = 0
    for part in (frames,):
        for arr in part:
            proc.stdin.write(arr.clip(0, 255).astype(np.uint8).tobytes())
            count += 1
    proc.stdin.close()
    proc.wait()
    total = count / FPS
    sfx = ms.game_sounds(placed, total)
    sfx2 = np.stack([sfx, sfx], 1)
    mus = np.zeros_like(sfx2)
    if not args.no_music:
        bed = ms.bed(NATIVE_MUSIC, total, -18)
        mus[:len(bed)] += bed[:len(mus)]
        mus *= mds.duck_gain(sfx2, depth_db=5)[:, None]
    mastered = mds.master(mus + sfx2 * 10 ** (-3 / 20), total)
    raw, lim = os.path.join(work, 'mix.wav'), os.path.join(work, 'lim.wav')
    sf.write(raw, mastered, SR, subtype='FLOAT')
    mds.limit(raw, lim)
    subprocess.run([imageio_ffmpeg.get_ffmpeg_exe(), '-y', '-v', 'error', '-i', film, '-i', lim, '-map', '0:v', '-map', '1:a',
                    '-c:v', 'copy', '-c:a', 'aac', '-b:a', '256k', '-shortest', '-movflags', '+faststart', args.out], check=True)
    print('wrote %s: %.1f s, %dx%d, %d shots' % (args.out, total, W, H, len(rec.groups)))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('out')
    ap.add_argument('dirs', nargs='+')
    ap.add_argument('--preview')
    ap.add_argument('--native', action='store_true')
    ap.add_argument('--grid', choices=sorted(GRIDS))
    ap.add_argument('--no-music', action='store_true')
    ap.add_argument('--cues')
    args = ap.parse_args()
    if args.native:
        native(args)
        return
    rec = mdc.Recording(args.dirs)
    if args.preview:
        thumbs = []
        for section, start, cx in CLIPS:
            g, k0 = ms.find(rec, section)
            s, kk = g.locate(min(g.count(FPS) - 1, k0 + int(start * FPS) + 20), FPS)
            thumbs.append(vertical(s.raw(kk, FPS), cx).resize((W // 3, H // 3)))
        sheet = Image.new('RGB', (W // 3 * 5, H // 3 * 2))
        for i, t in enumerate(thumbs):
            sheet.paste(t, ((i % 5) * (W // 3), (i // 5) * (H // 3)))
        sheet.save(args.preview, quality=85)
        return
    work = tempfile.mkdtemp(prefix='short_')
    film = os.path.join(work, 'film.mp4')
    proc = subprocess.Popen([imageio_ffmpeg.get_ffmpeg_exe(), '-y', '-loglevel', 'error', '-f', 'rawvideo', '-pix_fmt', 'rgb24',
                             '-s', '%dx%d' % (W, H), '-r', str(FPS), '-i', '-', '-c:v', 'libx264', '-preset', 'slow', '-crf', '18',
                             '-pix_fmt', 'yuv420p', film], stdin=subprocess.PIPE)
    n = 0
    for part in (clip_frames(rec), end_frames()):
        for arr in part:
            proc.stdin.write(arr.clip(0, 255).astype(np.uint8).tobytes())
            n += 1
    proc.stdin.close()
    proc.wait()
    total = n / FPS
    # The hook's track, the title hit landing on the end card's flash, then let ring out.
    x = ms.music(ms.HOOK_MUSIC)
    x = x * 10 ** ((-16 - mds.lufs(x)) / 20)
    buf = np.zeros((int(total * SR), 2), np.float32)
    m = min(len(x), len(buf))
    buf[:m] = x[:m]
    buf = mds.fade(buf, 0.0, 0.5)
    mastered = mds.master(buf, total)
    raw, lim = os.path.join(work, 'mix.wav'), os.path.join(work, 'lim.wav')
    sf.write(raw, mastered, SR, subtype='FLOAT')
    mds.limit(raw, lim)
    subprocess.run([imageio_ffmpeg.get_ffmpeg_exe(), '-y', '-v', 'error', '-i', film, '-i', lim, '-map', '0:v', '-map', '1:a',
                    '-c:v', 'copy', '-c:a', 'aac', '-b:a', '256k', '-shortest', '-movflags', '+faststart', args.out], check=True)
    print('wrote %s: %.1f s, %dx%d' % (args.out, total, W, H))


if __name__ == '__main__':
    main()
