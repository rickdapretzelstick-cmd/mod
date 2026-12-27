#!/usr/bin/env python3
"""How loud each part of the Jackpot song is, from its bass to its treble, thirty times a second: what Hakari's bars move to
(VoxelJackpot). Run again whenever the song changes; tools/check_audio_ledger.py says so when it has.

    python3 tools/gen_song_bars.py

The file: the song's SHA-256 (32 bytes), how many bands, how many a second, then a byte for each band at each moment."""
import hashlib
import os
import subprocess

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
SONG = os.path.join(ROOT, 'src/main/resources/assets/jjk/sounds/jackpot_music.ogg')
OUT = os.path.join(ROOT, 'src/main/resources/assets/jjk/bars/jackpot_music.bin')
BANDS, FPS, SR = 16, 30, 48000


def stale():
    """Whether the song is not the one that was measured."""
    return not os.path.exists(OUT) or open(OUT, 'rb').read(32) != hashlib.sha256(open(SONG, 'rb').read()).digest()


def main():
    import numpy as np
    x = np.frombuffer(subprocess.run(['ffmpeg', '-v', 'error', '-i', SONG, '-ac', '1', '-ar', str(SR), '-f', 'f32le', '-'], capture_output=True, check=True).stdout, np.float32)
    hop, win = SR // FPS, 4096
    pad = np.pad(x, (win // 2, win))
    n = len(x) // hop
    spec = np.abs(np.fft.rfft(np.stack([pad[i * hop:i * hop + win] for i in range(n)]) * np.hanning(win), axis=1)) ** 2
    f, edges = np.fft.rfftfreq(win, 1 / SR), np.geomspace(40, 11000, BANDS + 1)
    out = np.zeros((n, BANDS))
    for b in range(BANDS):
        pick = (f >= edges[b]) & (f < edges[b + 1])
        if not pick.any():
            pick[np.argmin(np.abs(f - (edges[b] + edges[b + 1]) / 2))] = True
        db = 10 * np.log10(spec[:, pick].sum(axis=1) + 1e-9)
        # Each band over its own range, so that every bar has something to do.
        lo, hi = np.percentile(db, 12), np.percentile(db, 98.5)
        v = np.clip((db - lo) / max(6, hi - lo), 0, 1) ** 1.6
        # Up at once, down as a meter falls.
        for i in range(1, n):
            v[i] = max(v[i], v[i - 1] - 2.6 / FPS)
        out[:, b] = v
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with open(OUT, 'wb') as o:
        o.write(hashlib.sha256(open(SONG, 'rb').read()).digest() + bytes([BANDS, FPS]) + np.round(out * 255).astype(np.uint8).tobytes())
    print(f'{n} moments, {BANDS} bands; mean {out.mean():.2f}, how much each moves {out.std(axis=0).round(2)}')


if __name__ == '__main__':
    main()
