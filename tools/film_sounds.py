"""The game's own sounds by event id, from the mod's sounds.json and the vanilla files in Loom's asset cache (for tools/cut_film.py)."""
import glob
import hashlib
import json
import os

import numpy as np
import soundfile as sf
from scipy import signal

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, 'src/main/resources/assets/jjk')
LOOM = os.path.expanduser('~/.gradle/caches/fabric-loom/assets')
SR = 48000


class Sounds:
    """Resolves a sound event id to a file: the mod's sounds.json, then the vanilla one in Loom's asset cache."""

    def __init__(self):
        self.events = {}
        for ev, spec in json.load(open(os.path.join(ASSETS, 'sounds.json'))).items():
            self.events['jjk:' + ev] = [self._entry(s, 'jjk') for s in spec.get('sounds', [])]
        self.vanilla = {}
        idx = sorted(glob.glob(os.path.join(LOOM, 'indexes', '*.json')))
        if idx:
            objects = json.load(open(idx[-1]))['objects']
            self.vanilla = {k: v['hash'] for k, v in objects.items()}
            if 'minecraft/sounds.json' in self.vanilla:
                for ev, spec in json.load(open(self._obj('minecraft/sounds.json'))).items():
                    self.events['minecraft:' + ev] = [self._entry(s, 'minecraft') for s in spec.get('sounds', [])]
        self.cache, self.missing = {}, {}

    @staticmethod
    def _entry(s, ns):
        if isinstance(s, str):
            return {'name': s if ':' in s else ns + ':' + s, 'volume': 1.0, 'pitch': 1.0, 'event': False}
        name = s['name'] if ':' in s['name'] else ns + ':' + s['name']
        return {'name': name, 'volume': s.get('volume', 1.0), 'pitch': s.get('pitch', 1.0), 'event': s.get('type') == 'event'}

    def _obj(self, key):
        h = self.vanilla[key]
        return os.path.join(LOOM, 'objects', h[:2], h)

    def _path(self, name):
        ns, path = name.split(':', 1)
        if ns == 'jjk':
            p = os.path.join(ASSETS, 'sounds', path + '.ogg')
            return p if os.path.exists(p) else None
        key = 'minecraft/sounds/' + path + '.ogg'
        return self._obj(key) if key in self.vanilla else None

    def load(self, event, seed):
        """(mono samples at SR, volume) for one play of ``event``, the variant picked by ``seed``; None if unknown."""
        entries = self.events.get(event)
        if not entries:
            self.missing[event] = self.missing.get(event, 0) + 1
            return None
        e = entries[int(hashlib.md5(seed.encode()).hexdigest(), 16) % len(entries)]
        if e['event']:
            got = self.load(e['name'], seed)
            return None if got is None else (got[0], got[1] * e['volume'])
        p = self._path(e['name'])
        if p is None:
            self.missing[event] = self.missing.get(event, 0) + 1
            return None
        if p not in self.cache:
            y, sr = sf.read(p, dtype='float32', always_2d=True)
            y = y.mean(axis=1)
            if sr != SR:
                y = signal.resample_poly(y, SR, sr).astype(np.float32)
            self.cache[p] = y
        return self.cache[p], e['volume']


def repitch(y, pitch):
    if abs(pitch - 1) < 0.01:
        return y
    n = max(1, int(len(y) / pitch))
    return np.interp(np.linspace(0, len(y) - 1, n), np.arange(len(y)), y).astype(np.float32)
