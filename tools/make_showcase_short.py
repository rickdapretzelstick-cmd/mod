#!/usr/bin/env python3
"""Builds a vertical YouTube Short teaser (720x1280, 60 fps) from the showcase recordings, to send people to the full video.

Usage: python3 tools/make_showcase_short.py OUT.mp4 DIR [DIR ...] [--preview FRAMES.jpg]

The DIRs are the same recording runs tools/make_showcase.py takes. The teaser is the showcase's hook re-cut for a phone:
each clip is cropped to 9:16 around where its action is (CLIPS: section, seconds in, crop centre as a fraction of the
width), hard cut on the bass hits of purple_music, with a headline over the top and an end card that points at the
full video. It is short so it loops. --preview writes one frame of each clip, to check the crops, and stops.
"""
import argparse
import os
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


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('out')
    ap.add_argument('dirs', nargs='+')
    ap.add_argument('--preview')
    args = ap.parse_args()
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
