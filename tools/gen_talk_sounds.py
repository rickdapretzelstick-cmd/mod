#!/usr/bin/env python3
"""The blips people talk in during the scenes (client/sanctum/Voices.java): one very short syllable to a letter, in three makes of
voice and five vowels, each from nothing but a buzz and two or three resonances. The code pitches them, so everybody sounds like
themselves.

    python3 tools/gen_talk_sounds.py      # writes assets/jjk/sounds/talk_*.ogg, and their entries in sounds.json and the ledger
"""
import json
import os

import numpy as np
import soundfile as sf
from scipy.signal import lfilter

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, 'src/main/resources/assets/jjk')
SR = 48000
VOWELS = {'a': (800, 1250, 2600), 'e': (520, 1850, 2550), 'i': (320, 2250, 2950), 'o': (520, 900, 2450), 'u': (350, 750, 2300)}
# pitch, how fast the buzz falls off going up (soft: much), how high the throat sits, breath, seconds
MAKES = {'bright': (330, 1.1, 1.18, 0.02, 0.085), 'soft': (270, 1.8, 1.06, 0.07, 0.095), 'rough': (190, 0.8, 0.88, 0.05, 0.095)}


def syllable(make, vowel):
    f0, slope, throat, breath, sec = MAKES[make]
    t = np.arange(int(SR * sec)) / SR
    phase = 2 * np.pi * np.cumsum(f0 * (1.07 - 0.12 * t / sec)) / SR
    x = sum(np.sin(k * phase) / k ** slope for k in range(1, int(9000 / f0)))
    if make == 'rough':
        x *= 1 + 0.35 * np.sin(phase / 2)
    x += breath * 6 * np.random.default_rng(len(make) * 31 + ord(vowel)).standard_normal(len(t))
    y = np.zeros_like(x)
    for i, f in enumerate(VOWELS[vowel]):
        f, width = f * throat, 90 + 50 * i
        r = np.exp(-np.pi * width / SR)
        y += (1.0, 0.7, 0.3)[i] * (1 - r) * lfilter([1], [1, -2 * r * np.cos(2 * np.pi * f / SR), r * r], x)
    env = np.minimum(1, t / 0.006) * np.minimum(1, (sec - t) / 0.035) ** 1.5
    y *= env
    # (Every one as loud as the next.)
    y *= 0.16 / np.sqrt(np.mean(y ** 2))
    return np.tanh(y * 1.2) / 1.2


def main():
    path = os.path.join(ASSETS, 'sounds.json')
    with open(path) as f:
        text = f.read()
    had = json.loads(text)
    new = {}
    for make in MAKES:
        for v in VOWELS:
            sf.write(os.path.join(ASSETS, f'sounds/talk_{make}_{v}.ogg'), syllable(make, v), SR, format='OGG', subtype='VORBIS')
            if f'talk_{make}_{v}' not in had:
                new[f'talk_{make}_{v}'] = {'sounds': [{'name': f'jjk:talk_{make}_{v}', 'volume': 0.5}]}
    if new:
        # (Added at the end; what is there is left as it is written.)
        more = json.dumps(new, indent=2)[1:].rstrip('}').rstrip('\n')
        with open(path, 'w') as f:
            f.write(text.rstrip().rstrip('}').rstrip() + ',' + more + '\n}\n')
        json.load(open(path))
    led = os.path.join(ROOT, 'tools/audio_sources.json')
    with open(led) as f:
        text = f.read()
    had, more = json.loads(text)['files'], ''
    for make in MAKES:
        for v in VOWELS:
            n = f'talk_{make}_{v}'
            if n + '.ogg' not in had:
                e = {'event': n, 'built_by': 'tools/gen_talk_sounds.py', 'from': [], 'processing': 'synthesised'}
                more += ',\n  ' + json.dumps(n + '.ogg') + ': ' + json.dumps(e, indent=1).replace('\n', '\n  ')
    if more:
        body = text.rstrip()
        end = body[:-1].rstrip()[:-1].rstrip()
        with open(led, 'w') as f:
            f.write(end + more + '\n }\n}')
        json.load(open(led))
    print('talk sounds written:', len(MAKES) * len(VOWELS), 'new entries:', len(new))


if __name__ == '__main__':
    main()
