#!/usr/bin/env python3
"""
The recorded sound library the generated sounds draw on: Still North Media's "Medieval sound effects" (Kickstarter-
funded field recordings of real weapons: katana, sabre, seax, dagger, Norse sword, spear, axe and mace drawn, sheathed,
swung and struck together, 24-bit/192 kHz). Released CC0 (no rights reserved: free for any use, no credit required),
mirrored on OpenGameArt:

    https://opengameart.org/content/medieval-sound-effects-weapon-textures   (draws, sheaths, swings, bows, crossbow)
    https://opengameart.org/content/medieval-sound-effects-weapon-impacts    (weapon on weapon: blade, hilt, haft)

Plus smaller CC0 packs for what the weapons library has no recording of (all from OpenGameArt, all CC0):

    artisticdude "Swishes Sound Pack" and "RPG Sound Pack"          (sword swishes and swings, cloth, metal ring)
    Kenney "50 RPG sound effects" and "Interface Sounds"            (footsteps, cloth, knife; clicks, glass ticks)
    qubodup "Impact" and "Punch"                                    (wet meat impacts, body punches)
    Independent nu ljudbank "37 hits/punches"                       (body hits)

The raw library (~490 MB) is not kept in the repository: it is fetched once into a cache (JJK_SFX_CACHE, default
~/.cache/jjk-sfx) and the generators bake the parts they use into the mod's .ogg files.

    python3 tools/sfx_library.py fetch              # download and unpack (needs py7zr: pip install py7zr)
    python3 tools/sfx_library.py list               # every recording, with how many takes it splits into
    python3 tools/sfx_library.py takes "Katana Swing" OUT_DIR   # write its takes as separate wavs to listen to

Every recording holds several takes of one action separated by silence; ``takes(name)`` splits them apart.
"""
import glob
import os
import sys
import urllib.request
import wave

import numpy as np
from scipy.signal import resample_poly

SR = 44100
BASE = 'https://opengameart.org/sites/default/files/'
ARCHIVES = ['medieval_sfx_textures_1_of_2.7z', 'medieval_sfx_textures_2_of_2.7z',
            'medieval_sfx_weapon_on_weapon_1_of_2.7z', 'medieval_sfx_weapon_on_weapon_2_of_2.7z']
# Extra CC0 packs: archive -> folder name under the cache's "extra" directory.
EXTRAS = {'swishes.zip': 'swishes', 'rpg_sound_pack.zip': 'rpg_sound_pack', 'RPGsounds_Kenney.zip': 'kenney_rpg',
          'kenney_interfaceSounds.zip': 'kenney_interface', 'qubodupImpact.7z': 'qubodup_impact',
          'qubodupPunch.7z': 'qubodup_punch', 'independent_nu_ljudbank-hits_and_punches.7z': 'ljudbank_hits'}
CACHE = os.environ.get('JJK_SFX_CACHE', os.path.join(os.path.expanduser('~'), '.cache', 'jjk-sfx'))
WAVS = os.path.join(CACHE, 'wav')
EXTRA = os.path.join(CACHE, 'extra')


def fetch():
    import py7zr
    os.makedirs(WAVS, exist_ok=True)
    for a in ARCHIVES:
        path = os.path.join(CACHE, a)
        if not os.path.exists(path):
            print('downloading', a)
            urllib.request.urlretrieve(BASE + a, path)
        with py7zr.SevenZipFile(path) as z:
            z.extractall(WAVS)
    print(len(glob.glob(os.path.join(WAVS, '*.wav'))), 'recordings in', WAVS)
    import zipfile
    for a, folder in EXTRAS.items():
        path = os.path.join(CACHE, a)
        if not os.path.exists(path):
            print('downloading', a)
            urllib.request.urlretrieve(BASE + a, path)
        out = os.path.join(EXTRA, folder)
        os.makedirs(out, exist_ok=True)
        if a.endswith('.zip'):
            zipfile.ZipFile(path).extractall(out)
        else:
            with py7zr.SevenZipFile(path) as z:
                z.extractall(out)
    print('extra packs in', EXTRA)


EXTRA_ENV = None


def extra(pattern):
    """Every file of the extra packs matching a glob under the extra directory (e.g. 'swishes/**/swish-*.wav'), sorted;
    macOS resource-fork junk skipped."""
    return sorted(p for p in glob.glob(os.path.join(EXTRA, pattern), recursive=True) if '__MACOSX' not in p)


_DECODED = {}


def load_any(path):
    """Any audio file (wav, ogg, flac, mp3), mono at 44.1 kHz, trimmed of leading silence."""
    if path not in _DECODED:
        import subprocess
        raw = subprocess.run(['ffmpeg', '-v', 'error', '-i', path, '-f', 'f32le', '-ac', '1', '-ar', str(SR), '-'],
                             capture_output=True, check=True).stdout
        x = np.frombuffer(raw, np.float32).astype(float)
        x = x - np.mean(x) if len(x) else x
        env = np.abs(x)
        i = int(np.argmax(env > 0.05 * (env.max() or 1)))
        _DECODED[path] = x[max(0, i - int(SR * 0.003)):]
    return _DECODED[path]


def available():
    return os.path.isdir(WAVS) and bool(glob.glob(os.path.join(WAVS, '*.wav'))) and bool(extra('swishes/**/*.wav'))


def _read(path):
    with wave.open(path) as w:
        n, ch, sw, rate = w.getnframes(), w.getnchannels(), w.getsampwidth(), w.getframerate()
        raw = w.readframes(n)
    if sw == 3:
        b = np.frombuffer(raw, np.uint8).reshape(-1, 3)
        x = (b[:, 0].astype(np.int32) | (b[:, 1].astype(np.int32) << 8) | (b[:, 2].astype(np.int32) << 16))
        x = np.where(x >= 1 << 23, x - (1 << 24), x) / float(1 << 23)
    elif sw == 2:
        x = np.frombuffer(raw, np.int16) / 32768.0
    else:
        x = np.frombuffer(raw, np.int32) / float(1 << 31)
    x = x.reshape(-1, ch).mean(axis=1)
    return x, rate


_LOADED = {}


def load(name):
    """A recording by name (its file name without .wav), mono at 44.1 kHz."""
    if name not in _LOADED:
        x, rate = _read(os.path.join(WAVS, name + '.wav'))
        if rate != SR:
            g = np.gcd(rate, SR)
            x = resample_poly(x, SR // g, rate // g)
        _LOADED[name] = x - np.mean(x)
    return _LOADED[name]


def takes(name, gap=0.12, floor_db=-42.0, pre=0.004, tail_db=-60.0):
    """The separate takes in a recording: runs of sound split wherever it stays below ``floor_db`` (relative to the
    loudest moment) for ``gap`` seconds, each trimmed to start just before its onset and to end where it has decayed to
    ``tail_db``. Returned loudest-first-independent, in recorded order."""
    x = load(name)
    win = int(SR * 0.005)
    env = np.sqrt(np.convolve(x * x, np.ones(win) / win, mode='same'))
    peak = env.max() or 1.0
    on = env > peak * 10 ** (floor_db / 20)
    tail = env > peak * 10 ** (tail_db / 20)
    out, i, n = [], 0, len(x)
    g = int(SR * gap)
    while i < n:
        if not on[i]:
            i += 1
            continue
        start = i
        quiet = 0
        while i < n and quiet < g:
            quiet = quiet + 1 if not on[i] else 0
            i += 1
        end = i - quiet
        # Let the ring-out finish down to the tail floor (without running into the next take).
        while end < n and end < i + g and tail[end]:
            end += 1
        if end - start > int(SR * 0.03):
            out.append(x[max(0, start - int(SR * pre)):end].copy())
    return out


def _write(path, x):
    x = x / (np.max(np.abs(x)) or 1) * 0.9
    with wave.open(path, 'wb') as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes((x * 32767).astype(np.int16).tobytes())


if __name__ == '__main__':
    cmd = sys.argv[1] if len(sys.argv) > 1 else 'list'
    if cmd == 'fetch':
        fetch()
    elif cmd == 'list':
        for p in sorted(glob.glob(os.path.join(WAVS, '*.wav'))):
            n = os.path.basename(p)[:-4]
            t = takes(n)
            print('%-42s %2d takes  %s' % (n, len(t), ' '.join('%.2f' % (len(a) / SR) for a in t[:8])))
    elif cmd == 'takes':
        os.makedirs(sys.argv[3], exist_ok=True)
        for k, a in enumerate(takes(sys.argv[2])):
            _write(os.path.join(sys.argv[3], '%s_%02d.wav' % (sys.argv[2].replace(' ', '_'), k)), a)
