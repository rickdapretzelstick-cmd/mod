#!/usr/bin/env python3
"""Re-picks the vanilla Minecraft sound for events whose current one is too quiet to reach its loudness target
(tools/audio_levels.py) even at full gain.

For each such variant: the original clip it stands in for (REF_COMMIT) is the reference; every vanilla sound under
4 s (music and records excluded) that can reach the target at full gain is a candidate; the one closest to the
reference (CLAP similarity, at the best of a few pitches) wins, if it is at least as close as the current pick
minus a small allowance. sounds.json and tools/audio_sources.json are updated; run tools/audio_levels.py --apply
afterwards to set the volumes.

    python3 tools/vanilla_repick.py [--apply]
"""
import json
import math
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import audio_judge as aj  # noqa: E402
import audio_levels as al  # noqa: E402
import build_sounds as bs  # noqa: E402
import cc0_library as lib  # noqa: E402

SHORT_DB = 4.0     # re-pick when a variant plays this far under its target at full gain
ALLOW = 0.05       # a new pick may be this much less similar to the original than the current one
PITCHES = (0.7, 0.85, 1.0, 1.2, 1.4)
CACHE = os.path.join(lib.CACHE, "vanilla_emb.npz")


def vanilla_library(judge):
    """path -> (level at full gain, CLAP embedding) for every short vanilla sound, cached."""
    idx = bs.asset_index(None)
    paths = sorted(k[len("minecraft/sounds/"):-4] for k in idx
                   if k.startswith("minecraft/sounds/") and k.endswith(".ogg")
                   and not k.startswith(("minecraft/sounds/music/", "minecraft/sounds/records/")))
    have = dict(np.load(CACHE, allow_pickle=True)) if os.path.exists(CACHE) else {}
    todo = [p for p in paths if p.replace("/", "|") not in have]
    for i in range(0, len(todo), 32):
        clips, keep = [], []
        for p in todo[i:i + 32]:
            try:
                x = bs.vanilla_clip(p, 1.0)
            except Exception:
                x = None
            if x is None or len(x) > 4 * aj.SR or len(x) < aj.SR * 0.05:
                have[p.replace("/", "|")] = np.zeros(513)  # marked: not a candidate
                continue
            clips.append(x)
            keep.append(p)
        if clips:
            E = judge.audio_emb(clips)
            for p, x, e in zip(keep, clips, E):
                have[p.replace("/", "|")] = np.r_[al.level(x), e]
        if i % 320 == 0:
            np.savez(CACHE, **have)
            print(f"  vanilla library {min(i + 32, len(todo))}/{len(todo)}", file=sys.stderr)
    np.savez(CACHE, **have)
    lib_ = {k.replace("|", "/"): v for k, v in have.items() if v[1:].any()}
    return lib_


def main(apply):
    judge = aj.Judge()
    sj = json.load(open(bs.SOUNDS_JSON))
    old_sj = json.loads(bs.git_bytes(f"{bs.REF_COMMIT}:src/main/resources/assets/jjk/sounds.json"))
    ledger = json.load(open(bs.LEDGER))
    cv = al.code_volumes()
    vlib = vanilla_library(judge)
    names = list(vlib)
    L = np.array([vlib[n][0] for n in names])
    E = np.stack([vlib[n][1:] for n in names])
    changed = []
    for event, entry in sj.items():
        if event not in cv or al.target_db(event) is None:
            continue
        tgt = al.target_db(event)
        for i, item in enumerate(entry["sounds"]):
            d = {"name": item} if isinstance(item, str) else item
            if not d["name"].startswith("minecraft:"):
                continue
            x, _, path = al.load_variant(d)
            if x is None or al.level(x) >= tgt - SHORT_DB:
                continue
            old = old_sj.get(event, {}).get("sounds", [])
            if i >= len(old) or not str(old[i] if isinstance(old[i], str) else old[i]["name"]).startswith("jjk:"):
                continue
            orig = (old[i] if isinstance(old[i], str) else old[i]["name"])[4:]
            R = aj.load(bs.git_bytes(f"{bs.REF_COMMIT}:src/main/resources/assets/jjk/sounds/{orig}.ogg"), limit=30)
            re_ = judge.audio_emb([R])[0]
            cur = float(judge.audio_emb([x])[0] @ re_)
            ok = np.nonzero(L >= tgt - 1.0)[0]  # loud enough with a little headroom
            sims = E[ok] @ re_
            best = None
            for j in ok[np.argsort(-sims)[:8]]:
                base = bs.vanilla_clip(names[j], 1.0)
                for p in PITCHES:
                    y = aj.resample(base, int(aj.SR * p), aj.SR) if p != 1.0 else base
                    if al.level(y) < tgt - 1.0:
                        continue
                    s = float(judge.audio_emb([y])[0] @ re_)
                    if best is None or s > best[0]:
                        best = (s, names[j], p)
            if best is None or best[0] < cur - ALLOW:
                print(f"  {event:24s} {path:40s} keep (best {best[1] if best else '-'} {best[0] if best else 0:.2f} "
                      f"vs {cur:.2f})", file=sys.stderr)
                continue
            s, newp, p = best
            print(f"  {event:24s} {path:40s} -> {newp} @ {p} (sim {cur:.2f} -> {s:.2f})", file=sys.stderr)
            changed.append((event, path, newp, p))
            if apply:
                nd = {"name": f"minecraft:{newp}"}
                if p != 1.0:
                    nd["pitch"] = p
                entry["sounds"][i] = nd
                if orig + ".ogg" in ledger["files"] and "vanilla" in ledger["files"][orig + ".ogg"]:
                    ledger["files"][orig + ".ogg"]["vanilla"] = [newp, p]
    if apply:
        with open(bs.SOUNDS_JSON, "w") as fh:
            json.dump(sj, fh, indent=2)
            fh.write("\n")
        json.dump(ledger, open(bs.LEDGER, "w"), indent=1)
    print(f"{len(changed)} re-picked")


if __name__ == "__main__":
    main("--apply" in sys.argv)
