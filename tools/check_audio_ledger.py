#!/usr/bin/env python3
"""
Fails the build when a shipped sound has no clean provenance (docs/AUDIO_SOURCING_PROMPT.md, hard rule 2).

Every .ogg in src/main/resources/assets/jjk/sounds must be used by sounds.json and have an entry in
tools/audio_sources.json saying where it came from:
  * built by tools/build_sounds.py from recordings listed under "recordings", each under an allowed licence;
  * built by one of the mod's own generators (synthesised, or from the CC0 library in tools/sfx_library.py);
  * or "kept": an original clip the owner chose to keep (domain expansions, their themes, voice lines). These are
    reported on every run, so nobody forgets they are not licence-cleared.
Anything built by tools/roblox_sounds.py without being "kept" fails.

    python3 tools/check_audio_ledger.py
"""
import json
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
SND = os.path.join(ROOT, "src/main/resources/assets/jjk/sounds")
ALLOWED = {"CC0 1.0"}
GENERATORS = {"tools/build_sounds.py", "tools/gen_clean_sounds.py", "tools/gen_miwa_sounds.py",
              "tools/gen_impact_sounds.py", "tools/gen_mahito_sounds.py", "tools/gen_talk_sounds.py",
              "tools/gen_gojo_sounds.py", "tools/gen_combat_sounds.py",
              "tools/gen_bearer_sounds.py", "tools/gen_ko_guy_sounds.py",
              "tools/gen_disaster_sounds.py", "tools/gen_foley.py"}


def main():
    led = json.load(open(os.path.join(HERE, "audio_sources.json")))
    sj = json.load(open(os.path.join(ROOT, "src/main/resources/assets/jjk/sounds.json")))
    used = set()
    for e in sj.values():
        for s in e["sounds"]:
            n = s if isinstance(s, str) else s["name"]
            if n.startswith("jjk:"):
                used.add(n[4:] + ".ogg")
    fails, kept = [], []
    files = sorted(f for f in os.listdir(SND) if f.endswith(".ogg"))
    for f in files:
        if f not in used:
            fails.append(f"{f}: not used by sounds.json (delete it)")
            continue
        entry = led["files"].get(f)
        if entry is None:
            fails.append(f"{f}: no ledger entry")
            continue
        if entry.get("kept"):
            kept.append(f)
            continue
        if "vanilla" in entry:
            fails.append(f"{f}: ledger says it plays a vanilla sound, but the file is still shipped")
            continue
        if entry.get("built_by") not in GENERATORS:
            fails.append(f"{f}: built by {entry.get('built_by')!r}, not a known clean generator")
            continue
        for r in entry.get("from", []):
            rec = led["recordings"].get(r["recording"])
            if rec is None:
                fails.append(f"{f}: recording {r['recording']} not in the ledger")
            elif rec.get("licence") not in ALLOWED:
                fails.append(f"{f}: {rec.get('entry')} is {rec.get('licence')}, not an allowed licence")
    for f in used - set(files):
        fails.append(f"{f}: used by sounds.json but missing")
    # vanilla targets must exist in this Minecraft version (checked when tools/build_sounds.py cached its asset index)
    import glob
    idx = sorted(glob.glob(os.path.expanduser("~/.cache/jjk-sfx/cc0/assets-*.json")))
    if idx:
        objs = json.load(open(idx[-1]))["objects"]
        for ev, e in sj.items():
            for s in e["sounds"]:
                n = s if isinstance(s, str) else s["name"]
                if n.startswith("minecraft:") and f"minecraft/sounds/{n[10:]}.ogg" not in objs:
                    fails.append(f"{ev}: plays {n}, which this Minecraft version does not have")
    # Hakari's bars move to this song.
    sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
    import gen_song_bars
    if gen_song_bars.stale():
        fails.append("jackpot_music.ogg: changed since its bars were measured (run tools/gen_song_bars.py)")
    print(f"audio ledger: {len(files)} files, {len(kept)} kept originals (not licence-cleared, owner's decision)")
    if fails:
        print("\n".join("  FAIL " + x for x in fails[:60]))
        print(f"{len(fails)} failure(s)")
        sys.exit(1)


if __name__ == "__main__":
    main()
