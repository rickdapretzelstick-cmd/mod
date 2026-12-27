#!/usr/bin/env python3
"""Sets how loud every move plays, by what the sound is for, and writes the sounds.json volumes that get it there.

The sound set mixes recordings, Minecraft's own sounds and kept originals, each mastered at its own level, so a dash
could come out as loud as a punch and a heavy hit quieter than a light one. Every variant of every event is measured
as it really plays and given a target by its role (ROLE_DB: explosions on top, then heavy hits, light hits and
slashes, casts, swings, movement, hums):

  playback level = the file's loudness (K-weighted, loudest 100 ms window) after the sounds.json pitch
                   + 20 log10(min(1, code volume x sounds.json volume))

The code volume is the loudest literal a client fx call plays the event at (sound("name", pos, volume, pitch)).
Minecraft caps a sound's gain at 1, so a sounds.json volume can only lift a sound as far as that cap; anything still
short is listed. Kept originals (domain expansions, themes, voice lines) keep their audio; only their volume is set.

    python3 tools/audio_levels.py            # report -> docs/AUDIO_LEVELS.md
    python3 tools/audio_levels.py --apply    # also write the volumes into sounds.json
"""
import glob
import json
import math
import os
import re
import sys

import numpy as np
from scipy.signal import lfilter

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import audio_judge as aj  # noqa: E402
import build_sounds as bs  # noqa: E402

ROOT = bs.ROOT
OUT = os.path.join(ROOT, "docs/AUDIO_LEVELS.md")
TOL_DB = 1.5  # within this of the target counts as right

# Target playback level (dB, K-weighted 100 ms) by role. Anchored where Minecraft's own sounds sit, so most fallback
# vanilla sounds can reach it under the gain cap (the game's volume sliders set the overall level).
ROLE_DB = {
    "boom": -13,       # explosions, Purple, ultimate finishers
    "domain": -14,     # domain expansions and their cues
    "voice": -14,      # spoken lines must be understood over the fight
    "beam": -14,       # Red, beams, Granite Blast
    "hit_heavy": -15,  # heavy hits, slams, Black Flash, ground impacts
    "glass": -17,
    "hit_light": -18,  # M1 hits
    "blade": -18,      # slashes and sword hits
    "door": -18,
    "grab": -19,
    "music": -19,      # themes sit under the fight
    "chime": -20,      # Jackpot, clash results: feedback you should notice
    "charge": -21,     # casts, wind-ups, charges
    "swing": -22,      # whiffs and whooshes
    "tick": -23,       # UI-like cues: countdowns, reels
    "movement": -25,   # dash, teleports, dodges, steps: played constantly, must sit under the fighting
    "loop": -27,       # hums, ambiences, held auras
}
# Feedback that has to cut through a fight a little more (or less) than its kind.
EVENT_DB = {"parry": -15, "guard_break": -14, "clash_hit": -16, "block": -19,
            "miwa_deflect_loop": -20,
            # Gojo (tools/gen_gojo_sounds.py): the name says charge or boom, the moment says otherwise.
            "blue_cast": -20, "blue_spawn": -18, "blue_collapse": -16, "blue_hum": -25, "red_charge": -19, "red_compress": -18,
            "max_blue_wind": -18, "max_blue_absorb": -15, "max_blue_hum": -21, "max_blue_collapse": -13, "max_red_charge": -17,
            "purple_form": -18, "purple_fusion": -14, "max_charge": -17,
            # The rest of the fight (tools/gen_combat_sounds.py).
            "clash_start": -14, "clash_win": -15, "clash_perfect": -15, "clash_beat": -20, "clash_countdown": -19, "ball_throw": -20,
            "face_grater_throw": -17, "gamble_spin": -21, "gamble_riichi": -17, "gamble_stop": -19, "gamble_miss": -19, "jackpot": -15,
            "awaken_grab": -14, "rhythm_beat": -18, "zero_two_barrage": -17, "elbow_barrage": -16, "overwhelm_swing": -18,
            "crushing_charge": -19, "open_arrow": -18, "open_clap": -17, "open_idle": -23, "rush_start": -17, "rough_air": -16,
            "rika_summon": -15, "rika_move": -20, "rika_launch": -16, "rika_throw_start": -18, "rika_throw_finish": -16,
            "true_love_arm": -18, "fakeout_burst": -14, "aml_glass": -14, "jacobs_ladder": -14, "ryu_comb": -24, "ryu_sweet_comb": -23,
            "ryu_recovery": -22, "ryu_dessert_long_hit": -15, "ryu_invited_full_charge": -17, "surge_dash": -18}


def role(event):
    if event in EVENT_DB:
        return "event"
    k = aj.kind_of(event)
    if k in ("blink", "step") or re.search(r"(^|_)dash", event):
        return "movement"
    return k


def target_db(event):
    return EVENT_DB.get(event, ROLE_DB.get(role(event)))


def k_weight(x, sr):
    """ITU-R BS.1770 K-weighting (high shelf + high pass), biquads computed for this sample rate."""
    f0, G, Q = 1681.974450955533, 3.999843853973347, 0.7071752369554196
    K = math.tan(math.pi * f0 / sr)
    Vh = 10 ** (G / 20)
    Vb = Vh ** 0.4996667741545416
    a0 = 1 + K / Q + K * K
    b = [(Vh + Vb * K / Q + K * K) / a0, 2 * (K * K - Vh) / a0, (Vh - Vb * K / Q + K * K) / a0]
    a = [1, 2 * (K * K - 1) / a0, (1 - K / Q + K * K) / a0]
    y = lfilter(b, a, x)
    f0, Q = 38.13547087602444, 0.5003270373238773
    K = math.tan(math.pi * f0 / sr)
    a0 = 1 + K / Q + K * K
    return lfilter([1, -2, 1], [1, 2 * (K * K - 1) / a0, (1 - K / Q + K * K) / a0], y)


def level(x, sr=aj.SR, win=0.1):
    """Loudest K-weighted window (dB): how loud a short effect hits."""
    y = k_weight(np.r_[x, np.zeros(int(win * sr))], sr) ** 2
    n = int(win * sr)
    c = np.cumsum(np.r_[0, y])
    return float(-0.691 + 10 * np.log10(((c[n:] - c[:-n]) / n).max() + 1e-12))


def code_volumes():
    """event -> loudest literal volume any client call site plays it at (capped at 1: the gain cap)."""
    src = "".join(open(f).read() for f in glob.glob(os.path.join(ROOT, "src/client/java/**/*.java"), recursive=True))
    vols = {}
    for m in re.finditer(r"\b(sound|follow)\(((?:[^;()]|\([^;()]*\))*)\)", src):
        args = m.group(2)
        names = re.findall(r'"([a-z0-9_]+)"', args)
        if not names:
            continue
        parts = re.split(r",(?![^()]*\))", args)
        vpart = parts[2] if m.group(1) == "sound" and len(parts) > 2 else parts[-1] if len(parts) > 1 else ""
        nums = [float(v) for v in re.findall(r"(\d+(?:\.\d+)?)f", vpart)]
        for n in names:
            if nums:
                vols[n] = max(vols.get(n, 0), min(1.0, max(nums)))
    return vols


def load_variant(item):
    """(clip at its sounds.json pitch, sounds.json volume, file name) for one sounds.json entry."""
    name = item if isinstance(item, str) else item["name"]
    pitch = 1.0 if isinstance(item, str) else item.get("pitch", 1.0)
    vol = 1.0 if isinstance(item, str) else item.get("volume", 1.0)
    ns, path = name.split(":")
    if ns == "jjk":
        x = aj.load(os.path.join(bs.SND, path + ".ogg"), limit=30)
        x = aj.resample(x, int(aj.SR * pitch), aj.SR) if pitch != 1.0 else x
    else:
        x = bs.vanilla_clip(path, pitch)
    return x, vol, path


def main(apply):
    sj = json.load(open(bs.SOUNDS_JSON))
    cv = code_volumes()
    rows, short = [], []
    for event, entry in sj.items():
        if event not in cv:
            continue  # no client code plays it
        tgt = target_db(event)
        if tgt is None:
            continue
        for i, item in enumerate(entry["sounds"]):
            x, jvol, path = load_variant(item)
            if x is None:
                continue
            raw = level(x)  # at full gain
            now = raw + 20 * math.log10(min(1.0, cv[event] * jvol))
            vol = float(np.clip(10 ** ((tgt - raw) / 20) / cv[event], 0.05, 1.0 / cv[event]))
            vol = round(vol, 2)
            after = raw + 20 * math.log10(min(1.0, cv[event] * vol))
            rows.append(dict(event=event, role=role(event), file=path, code=cv[event], target=tgt, now=now,
                             vol=vol, after=after))
            if after < tgt - TOL_DB:
                short.append(rows[-1])
            if apply:
                d = {"name": item} if isinstance(item, str) else dict(item)
                if abs(vol - 1.0) < 0.005:
                    d.pop("volume", None)
                else:
                    d["volume"] = vol
                entry["sounds"][i] = d["name"] if list(d) == ["name"] else d
    if apply:
        with open(bs.SOUNDS_JSON, "w") as fh:
            json.dump(sj, fh, indent=2)
            fh.write("\n")
    off = [r for r in rows if abs(r["now"] - r["target"]) > TOL_DB]
    with open(OUT, "w") as fh:
        fh.write("# Sound levels\n\n_Generated by `tools/audio_levels.py`._\n\n"
                 f"{len(rows)} sound variants set to a loudness by role (dB, K-weighted loudest 100 ms, as played). "
                 f"{len(off)} were more than {TOL_DB} dB off their target before; {len(short)} still play quieter than "
                 "their target because the file is quieter than Minecraft's gain cap allows to lift.\n\n"
                 "| Role | Target dB |\n|---|---|\n")
        for k, v in sorted(ROLE_DB.items(), key=lambda kv: -kv[1]):
            fh.write(f"| {k} | {v} |\n")
        for k, v in EVENT_DB.items():
            fh.write(f"| `{k}` (event) | {v} |\n")
        fh.write("\n| Event | Role | Plays | Code volume | Target | Was | sounds.json volume | Now |\n"
                 "|---|---|---|---|---|---|---|---|\n")
        for r in sorted(rows, key=lambda r: (r["role"], r["event"])):
            fh.write(f"| `{r['event']}` | {r['role']} | `{r['file']}` | {r['code']:.2f} | {r['target']} | "
                     f"{r['now']:.1f} | {r['vol']:.2f} | {r['after']:.1f} |\n")
    print(f"{len(rows)} variants; {len(off)} were off by > {TOL_DB} dB; {len(short)} still short of target:")
    for r in sorted(short, key=lambda r: r["after"] - r["target"]):
        print(f"  {r['event']:26s} {r['file']:40s} {r['after'] - r['target']:+.1f} dB")


if __name__ == "__main__":
    main("--apply" in sys.argv)
