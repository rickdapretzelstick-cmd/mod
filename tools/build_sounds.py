#!/usr/bin/env python3
"""
Builds the mod's sounds from free, licence-clean recordings, judged automatically (docs/AUDIO_SOURCING_PROMPT.md).

For every sound file that came from Jujutsu Shenanigans (tools/roblox_sounds.py), except the ones the owner chose to
keep (domain expansions, their themes and the voice lines: KEEP below):
  1. the reference is the current clip, read from git at REF_COMMIT. It is only a measuring stick: it is never copied
     into an output;
  2. the closest takes in the CC0 library (tools/cc0_library.py) are found by CLAP similarity to the reference;
  3. candidates are built from them: pitch (as Minecraft pitches: speed and pitch together), onset trim, a fade that
     lets the tail finish, length capped near the reference's, loudness matched to the reference, and for hits a
     second take layered under the first;
  4. tools/audio_judge.py scores each one. A candidate ships only if it passes every gate, has no wrong AudioSet tag,
     reaches the calibrated floors (tools/audio_judge.json) and beats both the move's synthesised clean-jar sound and
     its vanilla Minecraft mapping by the calibrated margin;
  5. if none passes, the move gets whichever of the synthesised sound and the vanilla mapping scores higher, and is
     listed as "not yet good enough".
Every recording used is written to tools/audio_sources.json (tools/check_audio_ledger.py enforces it), and the full
result to docs/AUDIO_BUILD_REPORT.md.

    python3 tools/build_sounds.py [event ...]      # all events, or just these
"""
import json
import os
import re
import subprocess
import sys
import time

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import audio_judge as aj  # noqa: E402
import cc0_library as lib  # noqa: E402

ROOT = aj.ROOT
SND = os.path.join(ROOT, "src/main/resources/assets/jjk/sounds")
CLEAN = os.path.join(ROOT, "src/clean/resources/assets/jjk/sounds")
SOUNDS_JSON = os.path.join(ROOT, "src/main/resources/assets/jjk/sounds.json")
LEDGER = os.path.join(HERE, "audio_sources.json")
REPORT = os.path.join(ROOT, "docs/AUDIO_BUILD_REPORT.md")
# The last commit whose sounds are all the original clips: the references are read from here.
REF_COMMIT = "454a446"
VANILLA_TABLE_REF = "origin/claude/port-1.20.1-k7x2:docs/VANILLA_SOUNDS_1201.md"

# The owner's decision: domain expansions, their themes and every voice line keep their original sound.
KEEP = re.compile(r"(^domain_|^shrine_|^idg_|^true_love_(start|ring)|^zero_two_open|^ryu_ult_start|^aml_start|"
                  r"_music$|jingle|_voice$|^speech_|^wcs_line|^sukuna_awaken$|^awaken$|^awaken_end$|^gamble_visual$)")


def jjs_events():
    src = open(os.path.join(HERE, "roblox_sounds.py")).read()
    body = src[src.index("SOUNDS = {"):src.index("FALLBACK = {")]
    ev = set(re.findall(r'^\s{4}"([a-z_0-9]+)":', body, re.M)) | set(re.findall(r"^\s{4}'([a-z_0-9]+)':", body, re.M))
    ev |= set(re.findall(r'"([a-z_]+_music)"', src[src.index("MUSIC = {"):]))
    return ev


def git_bytes(spec):
    return subprocess.run(["git", "-C", ROOT, "show", spec], capture_output=True, check=True).stdout


# ---------------------------------------------------------------- candidate building


def pitch(x, semis):
    if semis == 0:
        return x
    return aj.resample(x, int(aj.SR * 2 ** (semis / 12)), aj.SR)


def shape(x, kind, ref_dur, ref_loud):
    """Trim to the onset, cap the length near the reference's, fade so the tail finishes, match loudness, limit."""
    env = aj.envelope(x)
    pk = env.max()
    rel = aj.db(env / pk)
    on = np.nonzero(rel > -30)[0]
    if len(on) == 0:
        return None
    start = max(0, on[0] * 240 - 48)  # 1 ms before the attack
    y = x[start:].copy()
    env = aj.envelope(y)
    rel = aj.db(env / env.max())
    tail = np.nonzero(rel > -50)[0]
    end = (tail[-1] + 1) * 240 if len(tail) else len(y)
    mn, mx = aj.KINDS[kind][0], aj.KINDS[kind][1]
    cap = int(min(mx, max(mn, ref_dur * 1.35 + 0.05)) * aj.SR)
    end = min(end, cap, len(y))
    y = y[:end]
    if len(y) < aj.SR * 0.03:
        return None
    # fade: 2 ms in; out over the last 30% (max 250 ms) so whatever was cut decays instead of stopping
    n_in = int(aj.SR * 0.002)
    y[:n_in] *= np.linspace(0, 1, n_in)
    n_out = min(int(aj.SR * 0.25), max(int(len(y) * 0.3), int(aj.SR * 0.01)))
    y[-n_out:] *= np.linspace(1, 0, n_out) ** 2
    y = np.r_[y, np.zeros(int(aj.SR * 0.01))]
    # loudness to the reference, then keep the peak at -1 dBFS with a soft (never flat) limiter
    y *= 10 ** ((ref_loud - aj.loudness_db(y)) / 20)
    ceil = 10 ** (-1.05 / 20)
    if np.max(np.abs(y)) > ceil:
        y = ceil * np.tanh(y / ceil)
        y *= 10 ** ((ref_loud - aj.loudness_db(y)) / 20)
        if np.max(np.abs(y)) > ceil:
            y *= ceil / np.max(np.abs(y))
    return y


def candidates(takes, kind, ref_dur, ref_loud):
    """(clip, [take ids], semitones, description) for the best takes, at a few pitches, alone and layered."""
    out = []
    shifts = (-3, 0, 3) if kind not in ("tick", "chime") else (0,)
    for tid, x in takes[:6]:
        for s in shifts:
            y = shape(pitch(x, s), kind, ref_dur, ref_loud)
            if y is not None:
                out.append((y, [tid], s, "single"))
    if kind in ("hit_light", "hit_heavy", "blade", "boom", "grab") and len(takes) >= 2:
        # a body from one take, a second take layered under it 6 dB down, onsets aligned
        for (ta, a), (tb, b) in [(takes[0], takes[1]), (takes[0], takes[2] if len(takes) > 2 else takes[1]),
                                 (takes[1], takes[2] if len(takes) > 2 else takes[0])]:
            if ta == tb:
                continue
            sa, sb = shape(a, kind, ref_dur, -20), shape(b, kind, ref_dur, -26)
            if sa is None or sb is None:
                continue
            n = max(len(sa), len(sb))
            mix = np.pad(sa, (0, n - len(sa))) + np.pad(sb, (0, n - len(sb)))
            y = shape(mix, kind, ref_dur, ref_loud)
            if y is not None:
                out.append((y, [ta, tb], 0, "layered"))
    return out


# ---------------------------------------------------------------- main


def main(only):
    cfg = json.load(open(aj.CONFIG))
    assert cfg.get("passed"), "the judge has not passed calibration (tools/audio_calibrate.py)"
    w = cfg["weights"]
    judge = aj.Judge()
    sj = json.load(open(SOUNDS_JSON))
    jjs = jjs_events()
    meta = json.load(open(os.path.join(lib.CACHE, "takes.json")))
    emb = np.load(os.path.join(lib.CACHE, "emb.npz"))
    ids = [t for t in emb.files if meta[t]["source_ok"] and meta[t]["floor"] <= -60]
    E = np.stack([emb[t] for t in ids])
    downloads = json.load(open(os.path.join(lib.CACHE, "downloads.json")))
    index = json.load(open(lib.INDEX))
    ledger = json.load(open(LEDGER)) if os.path.exists(LEDGER) else {"recordings": {}, "files": {}}
    vanilla = vanilla_table()
    report = []
    seed_ledger(ledger, sj, jjs)

    def total(e, fp):
        return w["text"] * 0 + w["ref"] * float(e) - w["fp"] * fp

    for event, entry in sj.items():
        if only and event not in only:
            continue
        if event not in jjs or KEEP.search(event):
            continue
        kind = aj.kind_of(event)
        for item in entry["sounds"]:
            name = (item if isinstance(item, str) else item["name"]).split(":")[1]
            R = aj.load(git_bytes(f"{REF_COMMIT}:src/main/resources/assets/jjk/sounds/{name}.ogg"), limit=30)
            ra, rb = aj.active_span(R)
            ref_dur, ref_loud = rb - ra, aj.loudness_db(R)
            re_ = judge.audio_emb([R])[0]
            rfp = aj.fingerprint(R)
            # the bars to beat: the synthesised sound and the vanilla mapping
            rivals = {}
            cpath = os.path.join(CLEAN, name + ".ogg")
            if os.path.exists(cpath):
                S = aj.load(cpath)
                rivals["synth"] = (total(judge.audio_emb([S])[0] @ re_, aj.fp_distance(aj.fingerprint(S), rfp)), S, None)
            if name in vanilla:
                V = vanilla_clip(*vanilla[name])
                if V is not None:
                    rivals["vanilla"] = (total(judge.audio_emb([V])[0] @ re_, aj.fp_distance(aj.fingerprint(V), rfp)),
                                         V, vanilla[name])
            bar = max([r[0] for r in rivals.values()] + [cfg["total_floor"]]) + cfg["margin"]
            sims = E @ re_
            top = np.argsort(-sims)[:12]
            takes = [(ids[i], np.load(os.path.join(lib.TAKES, ids[i] + ".npy")).astype(np.float64)) for i in top]
            best = None
            for y, used, semis, how in candidates(takes, kind, ref_dur, ref_loud):
                e = judge.audio_emb([y])[0]
                ref = float(e @ re_)
                fp = aj.fp_distance(aj.fingerprint(y), rfp)
                t = total(ref, fp)
                floor = max(meta[u]["floor"] for u in used)
                g = aj.gates(y, kind, R, source_floor_db=floor)
                ok = not g and ref >= cfg["ref_floor"] and t >= bar
                key = (ok, t)
                if best is None or key > best[0]:
                    best = (key, y, used, semis, how, ref, t, g)
            accepted = False
            tags = []
            if best and best[0][0]:
                tags = judge.tags(best[1])
                bad = judge.bad_tags(tags, kind)
                accepted = not bad
                if bad:
                    best = best[:7] + (["tags: " + ", ".join(bad)],)
            row = {"event": event, "file": name, "kind": kind, "bar": round(bar, 3),
                   "rivals": {k: round(v[0], 3) for k, v in rivals.items()}}
            if accepted:
                _, y, used, semis, how, ref, t, _ = best
                aj.write_ogg(y, os.path.join(SND, name + ".ogg"))
                recs = []
                for u in used:
                    m = meta[u]
                    rid = m["path"]
                    if rid not in ledger["recordings"]:
                        ledger["recordings"][rid] = provenance(rid, downloads, index)
                    recs.append({"recording": rid, "take": m["take"], "start_s": round(m["start"], 3)})
                ledger["files"][name + ".ogg"] = {"event": event, "built_by": "tools/build_sounds.py", "from": recs,
                                                  "processing": f"{how}, pitch {semis:+d} st, trim, fade, loudness",
                                                  "judge": {"ref": round(ref, 3), "total": round(t, 3), "bar": round(bar, 3)}}
                row.update(result="recording", ref=round(ref, 3), total=round(t, 3), tags=tags[:3],
                           source=", ".join(ledger["recordings"][r["recording"]]["entry"] for r in recs))
            else:
                # fallback: the better of the rivals
                pick = max(rivals.items(), key=lambda kv: kv[1][0]) if rivals else None
                why = (best[7] if best else ["no candidate"]) if best else ["no candidate"]
                if best and not best[7]:
                    why = [f"best total {best[6]:.2f} < bar {bar:.2f}" if best[6] < bar else
                           f"reference match {best[5]:.2f} < floor {cfg['ref_floor']}"]
                row.update(result="fallback:" + (pick[0] if pick else "none"), why="; ".join(why[:3]),
                           best_total=round(best[6], 3) if best else None)
                if pick and pick[0] == "synth":
                    aj.write_ogg(pick[1][1], os.path.join(SND, name + ".ogg"))
                    ledger["files"][name + ".ogg"] = {"event": event, "built_by": "tools/gen_clean_sounds.py",
                                                      "from": [], "processing": "synthesised (no samples)"}
                elif pick:
                    ledger["files"][name + ".ogg"] = {"event": event, "vanilla": pick[1][2]}
            report.append(row)
            print(json.dumps(row), file=sys.stderr)
            json.dump(ledger, open(LEDGER, "w"), indent=1)
    write_report(report)
    apply_vanilla(ledger)


def seed_ledger(ledger, sj, jjs):
    """Entries for the files this script doesn't rebuild: kept originals and the mod's own generators' output."""
    for event, entry in sj.items():
        for item in entry["sounds"]:
            n = item if isinstance(item, str) else item["name"]
            if not n.startswith("jjk:"):
                continue
            f = n[4:] + ".ogg"
            if f in ledger["files"]:
                continue
            if event in jjs and KEEP.search(event):
                ledger["files"][f] = {"event": event, "kept": "original Jujutsu Shenanigans audio, kept by the owner's "
                                      "decision (domain expansions, their themes, voice lines); not licence-cleared"}
            elif f.startswith("miwa_"):
                ledger["files"][f] = {"event": event, "built_by": "tools/gen_miwa_sounds.py", "from": [],
                                      "processing": "CC0 recordings (tools/sfx_library.py: Still North Media and other "
                                                    "OpenGameArt CC0 packs) mixed with synthesis"}
            elif f.startswith("kit_"):
                ledger["files"][f] = {"event": event, "built_by": "tools/gen_impact_sounds.py", "from": [],
                                      "processing": "synthesised (no samples)"}
    json.dump(ledger, open(LEDGER, "w"), indent=1)


def provenance(rel, downloads, index):
    slug = rel.split(os.sep)[0]
    dl = [d for u, d in downloads.items() if d["slug"] == slug and rel.split(os.sep)[1].startswith(d["file"])]
    d = dl[0] if dl else {}
    e = index.get(slug, {})
    return {"entry": f"https://opengameart.org/content/{slug}", "title": e.get("title"), "author": e.get("author"),
            "licence": "CC0 1.0", "licence_url": "https://creativecommons.org/publicdomain/zero/1.0/",
            "listed_licences": e.get("licenses"), "download": d.get("file"), "download_sha256": d.get("sha256"),
            "downloaded": d.get("date"), "member": rel}


def vanilla_table():
    """file -> (vanilla path, pitch) from the 1.20.1 port's mapping."""
    try:
        txt = git_bytes(VANILLA_TABLE_REF).decode()
    except subprocess.CalledProcessError:
        return {}
    out = {}
    for line in txt.splitlines():
        c = [x.strip().strip("`") for x in line.split("|")[1:-1]]
        if len(c) >= 5 and c[0] and c[0] != "Event" and not c[0].startswith("-"):
            out[c[1]] = (c[2], float(c[3]))
    return out


def vanilla_clip(path, p):
    idx = os.path.expanduser("~/.gradle/caches/fabric-loom/assets/indexes/1.20.1-5.json")
    if not os.path.exists(idx):
        return None
    o = json.load(open(idx))["objects"].get(f"minecraft/sounds/{path}.ogg")
    if not o:
        return None
    x = aj.load(os.path.expanduser(f"~/.gradle/caches/fabric-loom/assets/objects/{o['hash'][:2]}/{o['hash']}"))
    return aj.resample(x, int(aj.SR * p), aj.SR) if p != 1.0 else x


def apply_vanilla(ledger):
    """Point sounds.json at vanilla sounds for the files whose fallback was the vanilla mapping."""
    sj = json.load(open(SOUNDS_JSON))
    for event, entry in sj.items():
        new = []
        for item in entry["sounds"]:
            if isinstance(item, str) and item.startswith("jjk:"):
                f = ledger["files"].get(item.split(":")[1] + ".ogg", {})
                if "vanilla" in f:
                    path, p = f["vanilla"]
                    item = {"name": f"minecraft:{path}", "pitch": p} if p != 1.0 else {"name": f"minecraft:{path}"}
            new.append(item)
        entry["sounds"] = new
    with open(SOUNDS_JSON, "w") as fh:
        json.dump(sj, fh, indent=2)
        fh.write("\n")


def write_report(rows):
    prev = {}
    if os.path.exists(REPORT + ".json"):
        prev = {(r["event"], r["file"]): r for r in json.load(open(REPORT + ".json"))}
    for r in rows:
        prev[(r["event"], r["file"])] = r
    rows = list(prev.values())
    json.dump(rows, open(REPORT + ".json", "w"), indent=1)
    rec = [r for r in rows if r["result"] == "recording"]
    with open(REPORT, "w") as fh:
        fh.write("# Sound build report\n\n_Generated by `tools/build_sounds.py`._\n\n")
        fh.write(f"{len(rows)} sound files judged: **{len(rec)} replaced by CC0 recordings**, "
                 f"{sum(r['result'] == 'fallback:synth' for r in rows)} kept as the synthesised sound, "
                 f"{sum(r['result'] == 'fallback:vanilla' for r in rows)} mapped to a vanilla Minecraft sound "
                 "(not yet good enough: no recording passed the judge).\n\n")
        fh.write("| File | Kind | Result | Judge (ref / total vs bar) | Source or reason |\n|---|---|---|---|---|\n")
        for r in sorted(rows, key=lambda r: r["file"]):
            if r["result"] == "recording":
                fh.write(f"| `{r['file']}` | {r['kind']} | recording | {r['ref']} / {r['total']} vs {r['bar']} | "
                         f"{r['source']} |\n")
            else:
                fh.write(f"| `{r['file']}` | {r['kind']} | {r['result']} | best {r.get('best_total')} vs {r['bar']} | "
                         f"{r.get('why', '')} |\n")


if __name__ == "__main__":
    t0 = time.time()
    main(set(sys.argv[1:]))
    print(f"done in {time.time() - t0:.0f}s", file=sys.stderr)
