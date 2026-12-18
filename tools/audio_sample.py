#!/usr/bin/env python3
"""A listening sample of the rebuilt sounds: for each sound tools/build_sounds.py replaced with a CC0 recording, the
old clip, a short gap, then the new one. Writes an MP3 and a timestamped track list.

    python3 tools/audio_sample.py OUT.mp3 [max pairs]
"""
import json
import os
import subprocess
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import audio_judge as aj  # noqa: E402
import build_sounds as bs  # noqa: E402


def main(out, limit=60):
    rows = [r for r in json.load(open(os.path.join(bs.ROOT, "docs/AUDIO_BUILD_REPORT.md.json")))
            if r["result"] == "recording"][:limit]
    parts, lines, t = [], [], 0.0
    gap, pause = np.zeros(int(aj.SR * 0.4)), np.zeros(int(aj.SR * 1.0))
    for r in rows:
        old = aj.load(bs.git_bytes(f"{bs.REF_COMMIT}:src/main/resources/assets/jjk/sounds/{r['file']}.ogg"), limit=6)
        new = aj.load(os.path.join(bs.SND, r["file"] + ".ogg"), limit=6)
        lines.append(f"{int(t // 60)}:{t % 60:05.2f}  {r['file']}  (old, then new)  from {r['source']}")
        for seg in (old, gap, new, pause):
            parts.append(seg)
            t += len(seg) / aj.SR
    y = np.concatenate(parts) * 0.9
    wav = out + ".wav"
    import wave
    with wave.open(wav, "wb") as w:
        w.setnchannels(1), w.setsampwidth(2), w.setframerate(aj.SR)
        w.writeframes((np.clip(y, -1, 1) * 32767).astype("<i2").tobytes())
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", wav, "-b:a", "192k", out], check=True)
    os.remove(wav)
    open(os.path.splitext(out)[0] + ".txt", "w").write("\n".join(lines) + "\n")
    print(f"{len(rows)} pairs, {t:.0f} s -> {out}")


if __name__ == "__main__":
    main(sys.argv[1], int(sys.argv[2]) if len(sys.argv) > 2 else 60)
