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
    cap = int((ref_dur * 1.35 + 0.05) * aj.SR)  # never much longer than the move's own sound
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


def match_low(y, rlf):
    """Shelf EQ (split at 250 Hz) moving the low-end share toward the move's; at most +-18 dB."""
    n = len(y)
    sp = np.fft.rfft(y)
    f = np.fft.rfftfreq(n, 1 / aj.SR)
    lo = (f > 20) & (f < 250)
    el, eh = np.sum(np.abs(sp[lo]) ** 2) + 1e-18, np.sum(np.abs(sp[f >= 250]) ** 2) + 1e-18
    rlf = min(max(rlf, 0.02), 0.98)
    g = np.sqrt(rlf * eh / ((1 - rlf) * el))
    g = float(np.clip(g, 10 ** (-18 / 20), 10 ** (18 / 20)))
    # smooth half-octave transition so it is a shelf, not a brick wall
    t = np.clip(2 * np.log2(np.maximum(f, 1) / 250) + 0.5, 0, 1)
    sp *= g * (1 - t) + t
    return np.fft.irfft(sp, n)


def tighten(y, target_s):
    """Exponential release after the peak so the ring falls 40 dB within target_s (a gate, as a mixer would)."""
    env = aj.envelope(y)
    ipk = int(np.argmax(env)) * 240
    t = np.arange(len(y) - ipk) / aj.SR
    y = y.copy()
    y[ipk:] *= 10 ** (-40 * np.clip(t / max(target_s, 0.05), 0, None) ** 1.5 / 20)
    return y


def candidates(takes, kind, ref_dur, ref_loud, R=None):
    """(clip, [take ids], semitones, description) for the best takes, at a few pitches, alone and layered, raw and
    corrected toward the move's low-end balance and ring length."""
    out = []
    shifts = (-3, 0, 3) if kind not in ("tick", "chime") else (0,)
    rlf = aj.low_fraction(R) if R is not None else None
    rdt = aj.decay_time(R) if R is not None else None
    for tid, x in takes[:10]:
        for s in shifts:
            y = shape(pitch(x, s), kind, ref_dur, ref_loud)
            if y is None:
                continue
            out.append((y, [tid], s, "single"))
            if R is not None:
                z = match_low(y, rlf)
                if aj.decay_time(z) > 1.2 * rdt + 0.08:
                    z = tighten(z, 1.1 * rdt + 0.05)
                z = shape(z, kind, ref_dur, ref_loud)
                if z is not None:
                    out.append((z, [tid], s, "single, eq+gate"))
    if kind in ("hit_light", "hit_heavy", "blade", "boom", "grab") and len(takes) >= 2:
        # a body from one take, a second take layered under it 6 dB down, onsets aligned
        pairs = [(takes[i], takes[j]) for i in range(min(4, len(takes))) for j in range(min(4, len(takes))) if i != j]
        for (ta, a), (tb, b) in pairs:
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
                if R is not None:
                    z = shape(match_low(y, rlf), kind, ref_dur, ref_loud)
                    if z is not None:
                        out.append((z, [ta, tb], 0, "layered, eq"))
    return out


# ---------------------------------------------------------------- main


def main(only):
    cfg = json.load(open(aj.CONFIG))
    assert cfg.get("passed"), "the judge has not passed calibration (tools/audio_calibrate.py)"
    w = cfg["weights"]
    judge = aj.Judge()
    sj = json.load(open(SOUNDS_JSON))
    old_sj = json.loads(git_bytes(f"{REF_COMMIT}:src/main/resources/assets/jjk/sounds.json"))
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

    # JJK_RESUME=<earlier build log>: keep the rows that log finished (except synth fallbacks, now vanilla-first)
    done = {}
    if os.environ.get("JJK_RESUME"):
        for line in open(os.environ["JJK_RESUME"]):
            if line.startswith("{"):
                r = json.loads(line)
                if r["result"] != "fallback:synth":
                    done[r["file"]] = r
        report.extend(done.values())

    for event, entry in sj.items():
        if only and event not in only:
            continue
        if event not in jjs or KEEP.search(event):
            continue
        kind = aj.kind_of(event)
        old_list = old_sj.get(event, {}).get("sounds", [])
        for slot, item in enumerate(entry["sounds"]):
            raw = item if isinstance(item, str) else item["name"]
            if raw.startswith("minecraft:"):
                # mapped to a vanilla sound by an earlier run: only --redo-vanilla rebuilds it, from the original it replaced
                o = old_list[slot] if slot < len(old_list) else None
                oname = (o if isinstance(o, str) else o["name"]) if o else ""
                if not REDO or not oname.startswith("jjk:"):
                    continue
                name = oname[4:]
            else:
                if REDO:
                    continue
                name = raw.split(":")[1]
            if name in done:
                # a resumed --redo-vanilla row that became a recording: its file and ledger entry are already written,
                # point sounds.json back at it (sounds.json itself is only saved at the end of a run)
                if REDO and done[name]["result"] == "recording" and raw.startswith("minecraft:"):
                    entry["sounds"][slot] = "jjk:" + name
                continue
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
            # at least as good as a real take of a move scores, and clearly better than both rivals
            # --redo-vanilla: the vanilla mapping is what is being replaced (the owner: it "sounds weird"), so it sets no bar
            bar = max([r[0] + cfg["margin"] for k, r in rivals.items() if not (REDO and k == "vanilla")] + [cfg["total_floor"]])
            sims = E @ re_
            top = np.argsort(-sims)[:16]
            takes = [(ids[i], np.load(os.path.join(lib.TAKES, ids[i] + ".npy")).astype(np.float64)) for i in top]
            best = decent = None
            for y, used, semis, how in candidates(takes, kind, ref_dur, ref_loud, R):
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
                # the "decent" tier (--redo-vanilla only): every craft gate passed, the character gates (length, low end,
                # ring) within DECENT_SLACK of the move's, clearly the right kind of sound (reference match over the
                # calibrated floor), the closest such take; the total bar not reached
                gd = aj.gates(y, kind, R, source_floor_db=floor, slack=DECENT_SLACK) if (REDO and g) else g
                if not gd and ref >= cfg["ref_floor"] and (decent is None or t > decent[6]):
                    decent = ((False, t), y, used, semis, how, ref, t, g)
            accepted = False
            tier = "recording"
            tags = []
            if best and best[0][0]:
                tags = judge.tags(best[1])
                bad = judge.bad_tags(tags, kind)
                accepted = not bad
                if bad:
                    best = best[:7] + (["tags: " + ", ".join(bad)],)
            if not accepted and REDO and decent is not None:
                tags = judge.tags(decent[1])
                if not judge.bad_tags(tags, kind):
                    best, accepted, tier = decent, True, "recording (decent)"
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
                ledger["files"][name + ".ogg"]["tier"] = tier
                if raw.startswith("minecraft:"):
                    entry["sounds"][slot] = "jjk:" + name  # back to the mod's own file
                row.update(result="recording", tier=tier, ref=round(ref, 3), total=round(t, 3), tags=tags[:3],
                           source=", ".join(ledger["recordings"][r["recording"]]["entry"] for r in recs))
            else:
                # fallback: the better of the rivals
                # the owner's verdict on the synthesised set ("sounds like crap"): vanilla whenever there is one
                pick = ("vanilla", rivals["vanilla"]) if "vanilla" in rivals else \
                    (max(rivals.items(), key=lambda kv: kv[1][0]) if rivals else None)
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
    if REDO:
        with open(SOUNDS_JSON, "w") as fh:
            json.dump(sj, fh, indent=2)
            fh.write("\n")
    apply_vanilla(ledger)
    write_credits(ledger)


def write_credits(ledger):
    """assets/jjk/SOUND_CREDITS.txt in the jar: every recording used, its author and entry (CC0 asks for none; given
    anyway), and which sounds are Minecraft's own or kept originals."""
    used = {}
    for f, e in sorted(ledger["files"].items()):
        for r in e.get("from", []):
            used.setdefault(r["recording"], []).append(f[:-4])
    by_entry = {}
    for rid, files in used.items():
        rec = ledger["recordings"][rid]
        by_entry.setdefault((rec.get("title") or rec["entry"], rec.get("author"), rec["entry"]), set()).update(files)
    lines = ["Jujutsu: sound credits", "",
             "Recordings (all CC0 1.0, public domain; https://creativecommons.org/publicdomain/zero/1.0/):", ""]
    for (title, author, url), files in sorted(by_entry.items(), key=lambda kv: kv[0][0].lower()):
        lines.append(f"- {title}" + (f" by {author}" if author else "") + f"  <{url}>")
        lines.append(f"    used in: {', '.join(sorted(files))}")
    van = sorted(f[:-4] for f, e in ledger["files"].items() if "vanilla" in e)
    lines += ["", f"{len(van)} sounds play Minecraft's own sounds (not shipped in this jar).",
              f"{sum(1 for e in ledger['files'].values() if e.get('kept'))} domain expansion, theme and voice clips are "
              "earlier recordings kept by the author and are not covered by the licence above.",
              "Other sounds are synthesised by the mod's own tools (tools/gen_*.py)."]
    open(os.path.join(ROOT, "src/main/resources/assets/jjk/SOUND_CREDITS.txt"), "w").write("\n".join(lines) + "\n")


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
    # the table was made against 1.20.1; a few vanilla files moved by 26.3: follow them by content hash, else drop
    old, new = asset_index("1.20.1"), asset_index(None)
    if old and new:
        by_hash = {o["hash"]: k for k, o in new.items() if k.startswith("minecraft/sounds/")}
        for f, (path, p) in list(out.items()):
            k = f"minecraft/sounds/{path}.ogg"
            if k in new:
                continue
            moved = by_hash.get(old.get(k, {}).get("hash"))
            if not moved:  # same mob and file name under another folder (entity/rabbit -> mob/rabbit)
                tail = "/" + "/".join(path.split("/")[-2:]) + ".ogg"
                same = [n for n in by_hash.values() if n.endswith(tail)]
                moved = same[0] if len(same) == 1 else None
            if moved:
                out[f] = (moved[len("minecraft/sounds/"):-4], p)
            else:
                del out[f]
    return out


def asset_index(version):
    """The asset index objects for 1.20.1 (Loom's cache) or, with None, for the version this branch builds."""
    if version:
        p = os.path.expanduser(f"~/.gradle/caches/fabric-loom/assets/indexes/{version}-5.json")
        return json.load(open(p))["objects"] if os.path.exists(p) else None
    mc = re.search(r"minecraft_version=(\S+)", open(os.path.join(ROOT, "gradle.properties")).read()).group(1)
    info = os.path.expanduser(f"~/.gradle/caches/fabric-loom/{mc}/mojang_minecraft_info.json")
    if not os.path.exists(info):
        return None
    ai = json.load(open(info))["assetIndex"]
    cache = os.path.join(lib.CACHE, f"assets-{ai['id']}.json")
    if not os.path.exists(cache):
        import urllib.request
        with urllib.request.urlopen(ai["url"]) as r:
            open(cache, "wb").write(r.read())
    return json.load(open(cache))["objects"]


def vanilla_clip(path, p):
    """The vanilla sound as this branch's Minecraft version ships it, at the mapped pitch."""
    o = (asset_index(None) or {}).get(f"minecraft/sounds/{path}.ogg")
    if not o:
        return None
    h = o["hash"]
    f = os.path.expanduser(f"~/.gradle/caches/fabric-loom/assets/objects/{h[:2]}/{h}")
    if not os.path.exists(f):
        f = os.path.join(lib.CACHE, "vanilla", h)
        if not os.path.exists(f):
            import urllib.request
            os.makedirs(os.path.dirname(f), exist_ok=True)
            with urllib.request.urlopen(f"https://resources.download.minecraft.net/{h[:2]}/{h}") as r:
                open(f, "wb").write(r.read())
    x = aj.load(f)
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
    for f, e in ledger["files"].items():  # a sound that now plays a vanilla one is no longer shipped
        if "vanilla" in e and os.path.exists(os.path.join(SND, f)):
            os.remove(os.path.join(SND, f))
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
        dec = sum(r.get("tier") == "recording (decent)" for r in rows)
        if dec:
            fh.write(f"Of the recordings, {dec} are the \"decent\" tier (--redo-vanilla: every gate passed and the right kind "
                     "of sound, but under the calibrated total bar); they replaced vanilla mappings at the owner's request.\n\n")
        fh.write("| File | Kind | Result | Judge (ref / total vs bar) | Source or reason |\n|---|---|---|---|---|\n")
        for r in sorted(rows, key=lambda r: r["file"]):
            if r["result"] == "recording":
                fh.write(f"| `{r['file']}` | {r['kind']} | {r.get('tier', 'recording')} | {r['ref']} / {r['total']} vs {r['bar']} | "
                         f"{r['source']} |\n")
            else:
                fh.write(f"| `{r['file']}` | {r['kind']} | {r['result']} | best {r.get('best_total')} vs {r['bar']} | "
                         f"{r.get('why', '')} |\n")


# --redo-vanilla: rebuild only the sounds an earlier run mapped to vanilla, accepting the "decent" tier as well
REDO = "--redo-vanilla" in sys.argv
DECENT_SLACK = 1.6

if __name__ == "__main__":
    t0 = time.time()
    main(set(a for a in sys.argv[1:] if not a.startswith("--")))
    print(f"done in {time.time() - t0:.0f}s", file=sys.stderr)
