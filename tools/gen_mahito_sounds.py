#!/usr/bin/env python3
"""Mahito's sounds, cut together from CC0 recordings in the library (tools/cc0_library.py): wet splats, flesh and bone breaking,
the undead's moans. Nothing synthesised, nothing from a game. Writes the files, sounds.json and the ledger.

    python3 tools/gen_mahito_sounds.py"""
import datetime
import hashlib
import json
import os
import subprocess

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
RAW = os.path.expanduser('~/.cache/jjk-sfx/cc0/raw')
SND = os.path.join(ROOT, 'src/main/resources/assets/jjk/sounds')
SR = 44100
SPLAT = '8-wet-squish-slurp-impacts/independent_nu_ljudbank-wet_squish_slurp_impacts.7z.d/impsplat/impactsplat%02d.mp3.flac'
WET = 'fleshy-bone-breaksnap-sfx/wet_breaks.zip.d/Wet Break %d.wav'
DEEP = 'deep-bone-crackbreak-sfx/deep_breaks.zip.d/Deep Break %d.wav'
TEAR = '2-wooden-squish-splatter-sequences/independent_nu_ljudbank-extreme_splatter.7z.d/extreme_splatter/crack%d.mp3.flac'
MOAN = 'undead-moans/undead-moans.zip.d/undead-%d.ogg'
SWISH = 'swishes-sound-pack/swishes.zip.d/swishes/swish-%d.wav'


def load(path, pitch=0.0, start=0.0, length=None, fade=0.03):
    """A recording from its first sound on, `pitch` semitones up or down (speed and pitch together)."""
    raw = subprocess.run(['ffmpeg', '-v', 'error', '-nostdin', '-i', os.path.join(RAW, path), '-ac', '1', '-ar', str(SR), '-f', 'f32le', '-'],
                         capture_output=True, check=True).stdout
    x = np.frombuffer(raw, np.float32).astype(float)
    on = np.nonzero(np.abs(x) > 0.03 * np.abs(x).max())[0][0]
    x = x[max(0, on - 80) + int(start * SR):]
    r = 2 ** (pitch / 12)
    x = np.interp(np.arange(0, len(x) - 1, r), np.arange(len(x)), x)
    if length:
        x = x[:int(length * SR)]
    n = min(len(x), int(fade * SR))
    x[-n:] *= np.linspace(1, 0, n) ** 2
    return x / (np.abs(x).max() + 1e-9)


def low(x, hz):
    k = np.exp(-2 * np.pi * hz / SR)
    from scipy.signal import lfilter
    return lfilter([1 - k], [1, -k], x)


# name: (peak, volume in sounds.json, [[(second, gain, recording, pitch, start, length), ...] per variant])
S = {
    'mahito_reach': (0.6, 0.6, [[(0, 1, SWISH % 9, -4, 0, None), (0.05, 0.25, SPLAT % 7, -3, 0, 0.3)]]),
    'mahito_touch': (0.9, 0.9, [[(0, 1, SPLAT % 8, -2, 0, None), (0.01, 0.55, DEEP % 2, -4, 0, 0.5)], [(0, 1, SPLAT % 7, -3, 0, None), (0.01, 0.55, DEEP % 3, -4, 0, 0.5)]]),
    'mahito_mark': (0.6, 0.6, [[(0, 1, SPLAT % 7, 4, 0, 0.3)], [(0, 1, SPLAT % 8, 5, 0, 0.3)]]),
    'mahito_keep': (0.6, 0.7, [[(0, 1, SPLAT % 7, -1, 0, 0.4), (0.13, 0.7, WET % 9, 3, 0, None)]]),
    'mahito_squish': (0.8, 0.8, [[(0, 1, SPLAT % 3, -2, 0, 0.5)], [(0, 1, SPLAT % 4, -3, 0, 0.5)], [(0, 1, SPLAT % 6, -2, 0, 0.5)]]),
    'mahito_burst': (0.95, 1.0, [[(0, 1, SPLAT % 5, -3, 0, None), (0, 0.8, WET % 4, -4, 0, None), (0.08, 0.6, SPLAT % 2, -5, 0, None)]]),
    'mahito_beast': (0.7, 0.7, [[(0, 1, MOAN % 1, -5, 0, 2.4), (0.3, 0.2, SPLAT % 8, -5, 0, None)], [(0, 1, MOAN % 2, -6, 0, 2.4)], [(0, 1, MOAN % 3, -5, 0, 2.4), (0.6, 0.18, SPLAT % 7, -5, 0, None)]]),
    # The change, cut to config changeTicks (3.2 s; the seconds here are stretched by 1.28): it gives; it swells, cracking; it folds; it is kneaded; the new one breaks out.
    'mahito_change': (0.95, 1.0, [[
        (0.00, 0.8, SPLAT % 2, -2, 0, None), (0.05, 0.42, MOAN % 4, 2, 0, 1.0), (0.18, 0.5, WET % 1, 0, 0, None), (0.36, 0.6, WET % 2, -3, 0, None),
        (0.52, 0.55, SPLAT % 6, -5, 0, None), (0.62, 0.8, DEEP % 1, -3, 0, None), (0.78, 0.7, WET % 5, -4, 0, None), (0.93, 0.85, WET % 7, -2, 0, None),
        (1.05, 0.9, SPLAT % 5, -6, 0, 1.0), (1.02, 0.4, TEAR % 12, -3, 0.4, 1.1), (1.28, 0.35, SPLAT % 7, -6, 0, None),
        (1.45, 0.8, WET % 3, -1, 0, None), (1.57, 0.75, DEEP % 4, 0, 0, None), (1.68, 0.8, WET % 6, 1, 0, None), (1.78, 0.6, SPLAT % 4, -2, 0, None),
        (1.88, 0.7, WET % 8, 2, 0, None), (2.05, 1.0, SPLAT % 1, -2, 0, None), (2.07, 0.5, DEEP % 3, -5, 0, 0.5)]]),
}


def recording(led, idx, path):
    if path in led['recordings']:
        return
    entry = path.split('/')[0]
    e = idx[entry]
    assert any('CC0' in x for x in e['licenses']), (entry, e['licenses'])
    arch = path.split('/')[1]
    arch = arch[:-2] if arch.endswith('.d') else arch
    f = os.path.join(RAW, entry, arch)
    led['recordings'][path] = {
        'entry': 'https://opengameart.org/content/' + entry, 'title': e['title'], 'author': e['author'], 'licence': 'CC0 1.0',
        'licence_url': 'https://creativecommons.org/publicdomain/zero/1.0/', 'listed_licences': e['licenses'], 'download': arch,
        'download_sha256': hashlib.sha256(open(f, 'rb').read()).hexdigest(),
        'downloaded': datetime.date.fromtimestamp(os.path.getmtime(f)).isoformat(), 'member': path}


def main():
    led_p, sj_p = os.path.join(HERE, 'audio_sources.json'), os.path.join(ROOT, 'src/main/resources/assets/jjk/sounds.json')
    led_t, sj_t = open(led_p).read(), open(sj_p).read()
    led, sj = json.loads(led_t), json.loads(sj_t)
    idx = json.load(open(os.path.expanduser('~/.cache/jjk-sfx/cc0/oga_index.json')))
    for name, (peak, vol, variants) in S.items():
        names = []
        for i, layers in enumerate(variants):
            out = np.zeros(int(SR * 6))
            for at, gain, path, pitch, start, length in layers:
                x = load(path, pitch, start, length)
                if name == 'mahito_beast' and 'moan' in path:
                    x = low(x, 2600)
                k = int(at * SR * (1.28 if name == 'mahito_change' else 1))
                out[k:k + len(x)] += gain * x[:len(out) - k]
                recording(led, idx, path)
            end = np.nonzero(np.abs(out) > 0.004)[0][-1] + 400
            out = np.tanh(out[:end] / np.abs(out).max() * 1.5)
            out *= peak / np.abs(out).max()
            f = name + (f'_{i + 1}' if len(variants) > 1 else '')
            subprocess.run(['ffmpeg', '-v', 'error', '-y', '-f', 'f32le', '-ar', str(SR), '-ac', '1', '-i', '-', '-map_metadata', '-1', '-c:a', 'libvorbis', '-q:a', '5',
                            os.path.join(SND, f + '.ogg')], input=out.astype(np.float32).tobytes(), check=True)
            led['files'][f + '.ogg'] = {'event': name, 'built_by': 'tools/gen_mahito_sounds.py',
                                        'from': [{'recording': p, 'start_s': s} for _, _, p, _, s, _ in layers], 'processing': 'layered, pitched, trimmed, faded'}
            names.append({'name': 'jjk:' + f, 'volume': vol})
            print(f, round(len(out) / SR, 2), 's')
        sj[name] = {'sounds': names}
    for p, t, d in ((led_p, led_t, led), (sj_p, sj_t, sj)):
        ind = len(t.split('\n')[1]) - len(t.split('\n')[1].lstrip())
        with open(p, 'w') as f:
            json.dump(d, f, indent=ind, ensure_ascii='\\u' in t)
            if t.endswith('\n'):
                f.write('\n')


main()
