#!/usr/bin/env python3
"""Dresses a hand-cut gameplay video the way the domain cinematic was (tools/make_domain_cinematic.py), without cutting it:
the title (out of a white flash, on the character's theme), then the whole video exactly as cut (its own sound levelled,
a short fade to black after its last frame), then the disclaimer cards (verbatim, the same cards) on a quiet bed.

    python3 tools/make_hakari_edit.py IN.mp4 OUT.mp4
"""
import os
import subprocess
import sys
import tempfile

import numpy as np
from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import make_domain_cinematic as cine  # noqa: E402  (the same title and disclaimer cards)

SOUNDS = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'jjk', 'sounds')
W, H, FPS, SR = 1920, 1080, 30, 48000

# The title's music: the jackpot theme from its drop.
MUSIC_START = 7.62
TITLE = ('RESTLESS GAMBLER', 'HAKARI  ·  A JJS MOD FOR MINECRAFT')
TITLE_SECONDS = 2.2
GAME_LUFS, BED_LUFS, HOOK_LUFS, CARD_BED_LUFS, MASTER_LUFS = -16.0, -27.0, -17.0, -30.0, -14.0


class Rec:
    w, h = W, H


def run(cmd):
    subprocess.run(cmd, check=True)


def decode(path, start=0.0, dur=None):
    cmd = ['ffmpeg', '-v', 'error', '-ss', str(start), '-i', path]
    if dur:
        cmd += ['-t', str(dur)]
    cmd += ['-f', 'f32le', '-ac', '2', '-ar', str(SR), '-']
    raw = subprocess.run(cmd, capture_output=True, check=True).stdout
    return np.frombuffer(raw, np.float32).reshape(-1, 2).copy()


def lufs(x):
    """Integrated loudness, roughly (K-weighting left out: fine for levelling cues against each other)."""
    if len(x) == 0:
        return -70.0
    blk = int(SR * 0.4)
    m = [np.mean(x[i:i + blk] ** 2) for i in range(0, max(1, len(x) - blk), blk // 4)]
    m = np.array([v for v in m if v > 1e-7]) if m else np.array([1e-7])
    if len(m) == 0:
        return -70.0
    gate = np.mean(m) * 0.1
    m = m[m > gate] if np.any(m > gate) else m
    return 10 * np.log10(np.mean(m)) - 0.691


def level(x, target):
    return x * (10 ** ((target - lufs(x)) / 20))


def fade(x, fin=0.0, fout=0.0):
    n = len(x)
    g = np.ones(n, np.float32)
    a, b = int(fin * SR), int(fout * SR)
    if a:
        g[:a] = np.linspace(0, 1, a)
    if b:
        g[n - b:] = np.minimum(g[n - b:], np.linspace(1, 0, b))
    return x * g[:, None]


def lowpass(x, hz):
    from scipy.signal import butter, sosfilt
    return sosfilt(butter(4, hz, 'low', fs=SR, output='sos'), x, axis=0).astype(np.float32)


def limit(x, ceiling=0.75):
    """A soft limiter: transparent below the ceiling, rounding off what pokes over."""
    return np.tanh(x / ceiling) * ceiling


def title_part(lines, seconds):
    """The cinematic's title (cine.title_part), its big line sized to fit the frame however long the name is."""
    from PIL import ImageDraw, ImageFont
    w, h = W, H
    size = int(h * 0.13)
    while size > 20:
        f = ImageFont.truetype(cine.SANS_BOLD, size)
        span = sum(f.getlength(c) for c in lines[0]) + size * 0.22 * (len(lines[0]) - 1)
        if span <= w * 0.86:
            break
        size -= 2
    base = Image.new('RGB', (w, h), (0, 0, 0))
    d = ImageDraw.Draw(base)
    cine.spaced(d, lines[0], ImageFont.truetype(cine.SANS_BOLD, size), w / 2, h * 0.455, 0.22, (255, 255, 255))
    cine.spaced(d, lines[1], ImageFont.truetype(cine.SANS_BOLD, int(h * 0.036)), w / 2, h * 0.455 + size * 0.96, 0.3, cine.CARD_TINT)
    base = np.asarray(base, dtype=np.float32)
    for k in range(int(round(seconds * FPS))):
        t = k / FPS
        text = base * min(1, t / 0.5) * min(1, (seconds - t) / 0.4)
        yield np.maximum(text, np.full_like(base, 255 * max(0, 1 - t / 0.45)))


def frames_to_video(frames, out):
    p = subprocess.Popen(['ffmpeg', '-v', 'error', '-y', '-f', 'rawvideo', '-pix_fmt', 'rgb24', '-s', '%dx%d' % (W, H),
                          '-r', str(FPS), '-i', '-', '-c:v', 'libx264', '-preset', 'medium', '-crf', '18',
                          '-pix_fmt', 'yuv420p', out], stdin=subprocess.PIPE)
    for f in frames:
        p.stdin.write(np.clip(f, 0, 255).astype(np.uint8).tobytes())
    p.stdin.close()
    p.wait()


def main():
    src, out = sys.argv[1], sys.argv[2]
    tmp = tempfile.mkdtemp()
    rec = Rec()
    # ---- Picture ----------------------------------------------------------------------------------------------------
    parts = []
    # The title (out of a white flash, like the last time) and the disclaimer cards, drawn by the cinematic's own code.
    cards = os.path.join(tmp, 'cards.mp4')
    card_secs = sum(s for s, _ in cine.CARDS)

    title = os.path.join(tmp, 'title.mp4')
    frames_to_video(title_part(TITLE, TITLE_SECONDS), title)
    parts.append(title)

    def card_frames():
        for seconds, paras in cine.CARDS:
            yield from cine.card_part(rec, seconds, paras, FPS)
    frames_to_video(card_frames(), cards)
    # The video itself, every frame as cut (nothing trimmed or faded over), then a short fade to black after it.
    dur_src = float(subprocess.run(['ffprobe', '-v', 'error', '-show_entries', 'format=duration', '-of', 'csv=p=0', src],
                                   capture_output=True, text=True).stdout)
    body = os.path.join(tmp, 'body.mp4')
    run(['ffmpeg', '-v', 'error', '-y', '-i', src, '-vf',
         'scale=%d:%d,fps=%d,tpad=stop_mode=clone:stop_duration=0.6,fade=t=out:st=%.3f:d=0.6,tpad=stop_mode=add:stop_duration=0.8:color=black'
         % (W, H, FPS, dur_src), '-an', '-c:v', 'libx264', '-preset', 'medium', '-crf', '18', '-pix_fmt', 'yuv420p', body])
    parts.append(body)
    # The disclaimer closes the video.
    parts.append(cards)
    listing = os.path.join(tmp, 'parts.txt')
    with open(listing, 'w') as f:
        for p in parts:
            f.write("file '%s'\n" % p)
    picture = os.path.join(tmp, 'picture.mp4')
    run(['ffmpeg', '-v', 'error', '-y', '-f', 'concat', '-safe', '0', '-i', listing, '-c', 'copy', picture])

    # ---- Sound ------------------------------------------------------------------------------------------------------
    t_body = TITLE_SECONDS
    t_cards = t_body + dur_src + 1.4
    total = t_cards + card_secs
    mix = np.zeros((int(total * SR) + SR, 2), np.float32)

    def put(x, at, scale=1.0):
        i = int(at * SR)
        n = min(len(x), len(mix) - i)
        mix[i:i + n] += x[:n] * scale

    jackpot = os.path.join(SOUNDS, 'jackpot_music.ogg')
    idg = os.path.join(SOUNDS, 'idg_music.ogg')
    # The title: the jackpot theme's drop hitting with the flash, easing away as the video starts.
    music = decode(jackpot, MUSIC_START, TITLE_SECONDS + 1.2)
    put(fade(level(music, HOOK_LUFS), 0.02, 1.4), 0)
    # The disclaimer at the end: a dark, quiet bed (the domain theme, muffled), rising in and out with the cards.
    bed = decode(idg, 0, card_secs)
    put(fade(level(lowpass(bed, 900), CARD_BED_LUFS), 2.0, 2.5), t_cards)
    # The video: its own sound, untouched but for its level (it is quiet), so it sits with the rest.
    game = decode(src)
    gain = 10 ** ((GAME_LUFS - lufs(game)) / 20)
    put(game, t_body, gain)
    mix = mix[:int(total * SR)]
    # The master: the video's level kept where it was set, only peaks rounded off.
    mix = limit(mix)
    wav = os.path.join(tmp, 'mix.wav')
    import wave
    with wave.open(wav, 'wb') as wf:
        wf.setnchannels(2)
        wf.setsampwidth(2)
        wf.setframerate(SR)
        wf.writeframes((np.clip(mix, -1, 1) * 32767).astype(np.int16).tobytes())
    run(['ffmpeg', '-v', 'error', '-y', '-i', picture, '-i', wav, '-map', '0:v', '-map', '1:a', '-c:v', 'copy', '-c:a', 'aac',
         '-b:a', '256k', '-shortest', '-movflags', '+faststart', out])
    print('wrote', out, '%.1f s: title %.1f, cards %.1f, video %.1f (uncut)' % (total, TITLE_SECONDS, card_secs, dur_src))


if __name__ == '__main__':
    main()
