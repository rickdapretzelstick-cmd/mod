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


# ---------------------------------------------------------------- Miwa (docs/MIWA_AUDIO_PROMPT.md)

# Miwa has no original clips: each event is judged against the original (at REF_COMMIT) of the closest existing move
# with the same role and feel. Variant slots cycle through the list. Adjustments to the prompt's table, with reasons:
#   * sheath: only yuta_metal_hit_1 (0.72 s; _2 and _3 ring 1.25-1.3 s, far too long for a click), as the table says
#     ("the shortest yuta_metal_hit_* clip").
PROXY_REF = {
    "miwa_draw": ["yuta_swing_1", "yuta_swing_2", "resolute_swing", "yuta_swing_3", "yuta_swing_4"],
    "miwa_m1_draw": ["yuta_swing_3", "yuta_swing_4", "resolute_swing", "yuta_swing_1", "yuta_swing_2"],
    "miwa_cut": ["dismantle_slash", "severing_swing_1", "severing_swing_2", "severing_swing_3", "aml_run_slash"],
    "miwa_line": ["severing_swing_1", "dismantle_slash", "aml_run_slash"],
    "miwa_cross": ["severing_swing_2", "dismantle_slash", "aml_run_slash"],
    "miwa_through": ["aml_run_slash", "severing_swing_3", "dismantle_slash"],
    "miwa_sheath": ["yuta_metal_hit_1"],
    "miwa_m1_sheath": ["yuta_metal_hit_1"],
    "miwa_stance": ["ryu_hair"],
    "miwa_perfect": ["black_flash", "clash_perfect"],
    "miwa_parry": ["parry"],
    "miwa_thrust": ["resolute_slash", "severing_hit_1", "severing_hit_2", "severing_hit_3", "severing_hit_4"],
    "miwa_bite": ["severing_hit_1", "severing_hit_2", "severing_hit_3", "resolute_slash"],
    "miwa_abs_start": ["clash_perfect"],
    "miwa_abs_store": ["yuta_metal_hit_1"],
    "miwa_abs_release": ["dismantle_slash", "resolute_swing"],
    "miwa_deflect": ["parry"],
    "miwa_deflect_loop": ["ryu_ult_hit"],
    "miwa_abs_shatter": ["clash_perfect"],
    "miwa_kick": ["twofold_hit1", "twofold_hit2"],
    "miwa_scabbard_throw": ["ball_throw"],
    "miwa_scabbard_hit": ["hit_light"],
    "miwa_step": ["dash"],
    "miwa_swing": ["swing"],
    "miwa_hit": ["hit_light"],
    "miwa_yank": ["rushdown_grab", "resolute_grab"],
}
# The generator's output (tools/gen_miwa_sounds.py) as it stood before this rebuild: the rival every recording must beat.
GEN_COMMIT = "0e49c31"
MIWA_LOG = os.path.join(ROOT, "docs/MIWA_AUDIO_REPORT.json")
MIWA_REPORT = os.path.join(ROOT, "docs/MIWA_AUDIO_REPORT.md")


class ProxySet:
    """A Miwa event's proxy references as one measuring stick: CLAP similarity to the set's centroid and to the event's
    written description, fingerprint distance to the closest member, and the gates against the slot's own proxy plus
    two stricter rules (no ringing past the set's shortest-ringing member's allowance, nor, for a dry kind, past the
    kind's longest length). Calibrated by tools/audio_calibrate.py --proxy (tools/audio_judge_proxy.json)."""

    def __init__(self, clips, embs, text_e=None):
        c = np.mean(np.stack(embs), axis=0)
        self.centroid = c / (np.linalg.norm(c) + 1e-12)
        self.text = text_e
        self.fps = [aj.fingerprint(x) for x in clips]
        self.ring = min(aj.decay_time(x) for x in clips)

    def parts(self, y, e):
        return {"ref": float(e @ self.centroid), "text": float(e @ self.text) if self.text is not None else 0.0,
                "fp": min(aj.fp_distance(aj.fingerprint(y), f) for f in self.fps)}

    @staticmethod
    def total(c, w):
        return w.get("text", 0) * c["text"] + w["ref"] * c["ref"] - w["fp"] * c["fp"]

    def score(self, y, e, w):
        c = self.parts(y, e)
        return self.total(c, w), c["ref"]

    def gates(self, y, kind, slot_ref, source_floor_db=None):
        g = aj.gates(y, kind, slot_ref, source_floor_db=source_floor_db)
        dt = aj.decay_time(y)
        if dt > max(0.3, 1.25 * self.ring + 0.1):
            g.append(f"rings {dt:.2f}s vs the proxy set's {self.ring:.2f}s")
        elif aj.KINDS[kind][3] and dt > aj.KINDS[kind][1]:
            g.append(f"rings {dt:.2f}s, longer than a {kind} may")
        return g


def main_miwa(only):
    """Rebuilds Miwa's sounds: each file judged against its proxy reference, against two rivals (the generator's sound
    and the closest loud-enough vanilla sound), with variants of one event kept clearly different takes."""
    import audio_levels as al
    import vanilla_repick as vr
    cfg = json.load(open(aj.CONFIG))
    assert cfg.get("passed"), "the judge has not passed calibration (tools/audio_calibrate.py)"
    pcfg_path = os.path.join(HERE, "audio_judge_proxy.json")
    pcfg = json.load(open(pcfg_path)) if os.path.exists(pcfg_path) else {}
    proxy_ok = bool(pcfg.get("passed"))  # never ship a Miwa recording on a proxy round that did not pass
    same_line = pcfg.get("same_take_line") or 0.0
    # the proxy round's own weights and floors: a proxy reference is measured on its own scale
    w = pcfg.get("weights") or cfg["weights"]
    ref_floor = pcfg.get("good_ref_p25", cfg["ref_floor"])
    total_floor = pcfg.get("good_total_p25", cfg["total_floor"])
    desc = aj.descriptions()
    judge = aj.Judge()
    sj = json.load(open(SOUNDS_JSON))
    meta = json.load(open(os.path.join(lib.CACHE, "takes.json")))
    emb = np.load(os.path.join(lib.CACHE, "emb.npz"))
    ids = [t for t in emb.files if meta[t]["source_ok"] and meta[t]["floor"] <= -60]
    E = np.stack([emb[t] for t in ids])
    downloads = json.load(open(os.path.join(lib.CACHE, "downloads.json")))
    index = json.load(open(lib.INDEX))
    ledger = json.load(open(LEDGER))
    vlib = vr.vanilla_library(judge)
    vnames = list(vlib)
    VL = np.array([vlib[n][0] for n in vnames])
    VE = np.stack([vlib[n][1:] for n in vnames])
    rows = {}
    if os.path.exists(MIWA_LOG) and os.environ.get("JJK_MIWA_RESUME"):
        rows = {r["file"]: r for r in json.load(open(MIWA_LOG))}

    def save():
        json.dump(ledger, open(LEDGER, "w"), indent=1)
        with open(SOUNDS_JSON, "w") as fh:
            json.dump(sj, fh, indent=2)
            fh.write("\n")
        json.dump(list(rows.values()), open(MIWA_LOG, "w"), indent=1)

    for event, entry in sj.items():
        if event not in PROXY_REF or (only and event not in only):
            continue
        kind = aj.kind_of(event)
        tgt = al.target_db(event)
        pnames = list(dict.fromkeys(PROXY_REF[event]))
        pclips = [aj.load(git_bytes(f"{REF_COMMIT}:src/main/resources/assets/jjk/sounds/{f}.ogg"), limit=30) for f in pnames]
        ps = ProxySet(pclips, list(judge.audio_emb(pclips)), judge.text_emb([desc[event]])[0])
        re_ = ps.centroid
        used_takes, used_vanilla, kept = set(), set(), []  # kept: fingerprints of this event's finished variants
        for slot, item in enumerate(entry["sounds"]):
            d = {"name": item} if isinstance(item, str) else dict(item)
            name = event if slot == 0 else f"{event}_{slot + 1}"
            if name in rows:
                r = rows[name]
                used_takes.update(r.get("takes", []))
                if r.get("vanilla"):
                    used_vanilla.add(r["vanilla"][0])
                if r["result"] == "recording" and os.path.exists(os.path.join(SND, name + ".ogg")):
                    kept.append(aj.fingerprint(aj.load(os.path.join(SND, name + ".ogg"))))
                continue
            proxy = PROXY_REF[event][slot % len(PROXY_REF[event])]
            R = pclips[pnames.index(proxy)]  # the slot's proxy: the length and loudness to shape to, the gates' reference
            ra, rb = aj.active_span(R)
            ref_dur, ref_loud = rb - ra, aj.loudness_db(R)
            rivals = {}
            try:
                G = aj.load(git_bytes(f"{GEN_COMMIT}:src/main/resources/assets/jjk/sounds/{name}.ogg"))
                rivals["generator"] = (ps.score(G, judge.audio_emb([G])[0], w)[0], G, None)
            except subprocess.CalledProcessError:
                G = None
            # vanilla: CLAP-closest to the proxy among the sounds loud enough to reach the move's level, best total
            ok = np.nonzero(VL >= (tgt - 1.0 if tgt is not None else -99))[0]
            ok = np.array([j for j in ok if vnames[j] not in used_vanilla], dtype=int)
            best_v = None
            for j in ok[np.argsort(-(VE[ok] @ re_))[:10]]:
                base = vanilla_clip(vnames[j], 1.0)
                if base is None:
                    continue
                for p in vr.PITCHES:
                    y = aj.resample(base, int(aj.SR * p), aj.SR) if p != 1.0 else base
                    if tgt is not None and al.level(y) < tgt - 1.0:
                        continue
                    t = ps.score(y, judge.audio_emb([y])[0], w)[0]
                    if best_v is None or t > best_v[0]:
                        best_v = (t, y, (vnames[j], p))
            if best_v:
                rivals["vanilla"] = best_v
            bar = max([r[0] + cfg["margin"] for r in rivals.values()] + [total_floor])
            sims = E @ re_
            order = [i for i in np.argsort(-sims)[:40] if ids[i] not in used_takes][:16]
            takes = [(ids[i], np.load(os.path.join(lib.TAKES, ids[i] + ".npy")).astype(np.float64)) for i in order]
            best = None
            for y, used, semis, how in candidates(takes, kind, ref_dur, ref_loud, R):
                fpy = aj.fingerprint(y)
                if any(aj.fp_distance(fpy, k) <= same_line for k in kept):
                    continue  # too close to a variant this event already has
                e = judge.audio_emb([y])[0]
                t, ref = ps.score(y, e, w)
                floor = max(meta[u]["floor"] for u in used)
                g = ps.gates(y, kind, R, source_floor_db=floor)
                ok_ = proxy_ok and not g and ref >= ref_floor and t >= bar
                if best is None or (ok_, t) > best[0]:
                    best = ((ok_, t), y, used, semis, how, ref, t, g)
            accepted, tags = False, []
            if best and best[0][0]:
                tags = judge.tags(best[1])
                accepted = not judge.bad_tags(tags, kind)
            row = {"event": event, "file": name, "kind": kind, "proxy": proxy, "bar": round(bar, 3),
                   "rivals": {k: round(v[0], 3) for k, v in rivals.items()},
                   "best_total": round(best[6], 3) if best else None, "best_ref": round(best[5], 3) if best else None}
            if accepted:
                _, y, used, semis, how, ref, t, _ = best
                aj.write_ogg(y, os.path.join(SND, name + ".ogg"))
                recs = []
                for u in used:
                    m = meta[u]
                    if m["path"] not in ledger["recordings"]:
                        ledger["recordings"][m["path"]] = provenance(m["path"], downloads, index)
                    recs.append({"recording": m["path"], "take": m["take"], "start_s": round(m["start"], 3)})
                ledger["files"][name + ".ogg"] = {
                    "event": event, "built_by": "tools/build_sounds.py", "from": recs,
                    "processing": f"{how}, pitch {semis:+d} st, trim, fade, loudness",
                    "judge": {"proxy_ref": proxy, "ref": round(ref, 3), "total": round(t, 3), "bar": round(bar, 3)}}
                d["name"] = "jjk:" + name
                entry["sounds"][slot] = d
                used_takes.update(used)
                kept.append(aj.fingerprint(y))
                row.update(result="recording", takes=list(used), tags=tags[:3],
                           source=", ".join(ledger["recordings"][r["recording"]]["entry"] for r in recs))
            else:
                why = "proxy round not passed" if not proxy_ok else (
                    "; ".join(best[7][:3]) if best and best[7] else
                    (f"best total {best[6]:.2f} < bar {bar:.2f}" if best and best[6] < bar else
                     f"reference match {best[5]:.2f} < floor {ref_floor}" if best and best[5] < ref_floor
                     else ("tags: " + ", ".join(judge.bad_tags(tags, kind)) if best else "no candidate")))
                # the better rival stays; synthesis must clearly win (by the margin) to keep its place over vanilla,
                # the owner's verdict on it ("sounds like crap")
                gen_t = rivals.get("generator", (-1e9,))[0]
                van_t = rivals.get("vanilla", (-1e9,))[0]
                if "vanilla" in rivals and van_t + cfg["margin"] >= gen_t:
                    path, p = rivals["vanilla"][2]
                    ledger["files"][name + ".ogg"] = {"event": event, "vanilla": [path, p],
                                                      "judge": {"proxy_ref": proxy, "total": round(van_t, 3)}}
                    nd = {"name": f"minecraft:{path}"}
                    if p != 1.0:
                        nd["pitch"] = p
                    if "volume" in d:
                        nd["volume"] = d["volume"]
                    entry["sounds"][slot] = nd
                    used_vanilla.add(path)
                    if os.path.exists(os.path.join(SND, name + ".ogg")):
                        os.remove(os.path.join(SND, name + ".ogg"))
                    row.update(result="vanilla", vanilla=[path, p], why=why)
                else:
                    if G is not None:
                        aj.write_ogg(G, os.path.join(SND, name + ".ogg")) if not os.path.exists(
                            os.path.join(SND, name + ".ogg")) else None
                    row.update(result="generator", why=why)
            rows[name] = row
            print(json.dumps(row), file=sys.stderr)
            save()
    save()
    write_credits(ledger)
    write_miwa_report(list(rows.values()), cfg, pcfg)


# The proxy round failed three times (tools/audio_judge_proxy.json: a single proxy clip, a proxy set, a proxy set with
# the written description; best 198/260 GOOD > WRONG, 130/163 on Miwa's own kinds, against the 90% it needs), so no
# recording is accepted for her by the judge against a proxy. What is proven instead: the recordings that already passed
# the judge against the REAL original of the move her event borrows its role from (PROXY_REF). Her events play those
# (every take of the proxy's event that is a judged recording), each variant a different take where there are enough,
# else the same take at a clearly different pitch. Events whose proxies have no judged recording keep the generator.
# miwa_line and miwa_cross are not slashes (a soft high ring under the draw's cut line; the tick of someone crossing the
# circle): they keep the generator too.
MIWA_REUSE_SKIP = {"miwa_line", "miwa_cross"}
MIWA_PITCH = {"blade": 1.06, "swing": 1.08}   # a lighter blade than Yuta's: the same recordings a little higher
PITCH_STEPS = (1.0, 1.12, 0.9, 1.2)


def miwa_reuse():
    ledger = json.load(open(LEDGER))
    sj = json.load(open(SOUNDS_JSON))
    by_file = {}
    for e, v in sj.items():
        if e.startswith("miwa_"):
            continue  # (idempotent: a rerun finds the proxies' own events, not Miwa's that now play them)
        for s in v["sounds"]:
            n = s if isinstance(s, str) else s["name"]
            if n.startswith("jjk:"):
                by_file.setdefault(n[4:], e)

    def judged(f):
        e = ledger["files"].get(f + ".ogg", {})
        return e.get("built_by") == "tools/build_sounds.py" and e.get("from") and os.path.exists(os.path.join(SND, f + ".ogg"))

    rows = []
    for event, proxies in PROXY_REF.items():
        entry = sj[event]
        n = len(entry["sounds"])
        takes = []
        for f in dict.fromkeys(proxies):
            ev = by_file.get(f)
            if not ev or ev.startswith("miwa_"):
                continue
            for s in sj[ev]["sounds"]:
                g = (s if isinstance(s, str) else s["name"])
                if g.startswith("jjk:") and judged(g[4:]) and g[4:] not in takes:
                    takes.append(g[4:])
        if event in MIWA_REUSE_SKIP or not takes:
            rows.append({"event": event, "result": "generator", "files": n,
                         "why": "not a slash (see MIWA_REUSE_SKIP)" if event in MIWA_REUSE_SKIP else
                         "no proxy of this role plays a judged recording"})
            continue
        base = MIWA_PITCH.get(aj.kind_of(event), 1.0)
        new, used = [], []
        for i in range(n):
            old = entry["sounds"][i]
            f = takes[i % len(takes)]
            p = round(base * PITCH_STEPS[(i // len(takes)) % len(PITCH_STEPS)], 3)
            item = {"name": "jjk:" + f}
            if abs(p - 1.0) > 1e-3:
                item["pitch"] = p
            if isinstance(old, dict) and "volume" in old:
                item["volume"] = old["volume"]
            new.append(item)
            used.append({"file": f, "pitch": p, "judge": ledger["files"][f + ".ogg"].get("judge")})
            own = event if i == 0 else f"{event}_{i + 1}"
            if os.path.exists(os.path.join(SND, own + ".ogg")):
                os.remove(os.path.join(SND, own + ".ogg"))
            ledger["files"].pop(own + ".ogg", None)
        entry["sounds"] = new
        rows.append({"event": event, "result": "recording", "files": n, "plays": used})
    json.dump(ledger, open(LEDGER, "w"), indent=1)
    with open(SOUNDS_JSON, "w") as fh:
        json.dump(sj, fh, indent=2)
        fh.write("\n")
    write_credits(ledger)
    json.dump(rows, open(MIWA_LOG, "w"), indent=1)
    write_reuse_report(rows)
    return rows


def miwa_closest_vanilla(only, apply=False, top=6):
    """The closest vanilla sounds for Miwa events no judged recording fits (docs/MIWA_ULTIMATE_PROMPT.md, part 5): ranked
    by the proxy set's own score (reference, written description, fingerprint), loud enough for the event's level, tags
    checked, each variant a clearly different sound. What the event plays now is scored beside them."""
    import audio_levels as al
    import vanilla_repick as vr
    pcfg = json.load(open(os.path.join(HERE, "audio_judge_proxy.json")))
    w, same = pcfg.get("weights") or json.load(open(aj.CONFIG))["weights"], pcfg.get("same_take_line") or 0.0
    desc, judge = aj.descriptions(), aj.Judge()
    sj, ledger = json.load(open(SOUNDS_JSON)), json.load(open(LEDGER))
    vlib = vr.vanilla_library(judge)
    names = list(vlib)
    L, E = np.array([vlib[n][0] for n in names]), np.stack([vlib[n][1:] for n in names])
    for event in only:
        kind, tgt = aj.kind_of(event), al.target_db(event)
        clips = [aj.load(git_bytes(f"{REF_COMMIT}:src/main/resources/assets/jjk/sounds/{f}.ogg"), limit=30) for f in PROXY_REF[event]]
        text = judge.text_emb([desc[event]])[0]
        ps = ProxySet(clips, list(judge.audio_emb(clips)), text)
        # (No creatures, nor the XP ding: by numbers alone a llama's spit is the closest thing to a sword's release.)
        made = np.array([not re.search(r"^mob/|wolf|sulfur_cube|random/orb", n) for n in names])
        ok = np.nonzero((L >= (tgt - 1.0 if tgt is not None else -99)) & made)[0]
        pool = set(ok[np.argsort(-(E[ok] @ ps.centroid))[:25]]) | set(ok[np.argsort(-(E[ok] @ text))[:25]])
        found, longest = [], max(1.6 * max(len(c) for c in clips) / aj.SR, 0.5)
        for j in pool:
            base = vanilla_clip(names[j], 1.0)
            if base is None or len(base) / aj.SR > longest:
                continue
            ys = [(p, aj.resample(base, int(aj.SR * p), aj.SR) if p != 1.0 else base) for p in vr.PITCHES]
            ys = [(p, y) for p, y in ys if tgt is None or al.level(y) >= tgt - 1.0]
            if not ys:
                continue
            es = judge.audio_emb([y for _, y in ys])
            found.append(max(((ps.score(y, e, w)[0], names[j], p, y) for (p, y), e in zip(ys, es)), key=lambda r: r[0]))
        found.sort(key=lambda r: -r[0])
        picks, prints = [], []
        for t, n, p, y in found:
            fp = aj.fingerprint(y)
            if any(aj.fp_distance(fp, k) <= same for k in prints) or judge.bad_tags(judge.tags(y), kind):
                continue
            picks.append((round(t, 3), n, p))
            prints.append(fp)
            if len(picks) >= top:
                break
        now = []
        for s in sj.get(event, {}).get("sounds", []):
            n = s if isinstance(s, str) else s["name"]
            if n.startswith("jjk:"):
                y = aj.load(os.path.join(SND, n[4:] + ".ogg"))
                pitch = 1.0 if isinstance(s, str) else s.get("pitch", 1.0)
                y = aj.resample(y, int(aj.SR * pitch), aj.SR) if pitch != 1.0 else y
                now.append((n, round(ps.score(y, judge.audio_emb([y])[0], w)[0], 3)))
        print(event, kind, "now", now, "vanilla", picks, flush=True)
        if apply and picks:
            n = max(1, len(sj[event]["sounds"]))
            entry = []
            for i in range(n):
                _, path, p = picks[i % len(picks)]
                item = {"name": "minecraft:" + path}
                if p != 1.0:
                    item["pitch"] = p
                entry.append(item)
                own = event if i == 0 else f"{event}_{i + 1}"
                ledger["files"][own + ".ogg"] = {"event": event, "vanilla": [path, p], "judge": {"proxy_ref": PROXY_REF[event][0], "total": picks[i % len(picks)][0]}}
            sj[event]["sounds"] = entry
    if apply:
        json.dump(ledger, open(LEDGER, "w"), indent=1)
        with open(SOUNDS_JSON, "w") as fh:
            json.dump(sj, fh, indent=2)
            fh.write("\n")


# Her ultimate's sounds: library recordings only (no Minecraft sounds, the owner's decision), each among the best scored
# for its event by miwa_library, kept different from one another.
MIWA_LIBRARY = {
    "miwa_abs_start": [("outburst_swing", 0.85)],
    "miwa_abs_store": [("outburst_start", 1.2), ("yuta_swing_3", 1.2), ("yuta_hit_3", 1.2)],
    "miwa_abs_release": [("yuta_swing_3", 1.2), ("aml_cleave", 1.0)],
    "miwa_deflect": [("yuta_swing_2", 1.0)],
    "miwa_deflect_loop": [("ryu_ult_hit", 1.0)],
    "miwa_abs_shatter": [("ripple_start", 1.0)],
    # The ultimate: the ground taking the ring's weight, its one big blow (the hit, and the blast under it), a heartbeat.
    "miwa_abs_open": [("crushing_impact", 0.85)],
    "miwa_abs_land": [("yuta_slam", 0.85)],
    "miwa_abs_boom": [("open_explode", 0.85)],
    "miwa_abs_pulse": [("infinity_on", 0.85)],
    # Rika's beam gathering (was Minecraft's ender dragon and respawn anchor).
    "tlb_power": [("resolute_bf_windup", 0.85)],
    "tlb_charge": [("severing_start", 1.0)],
}


def miwa_library(only, picks=None, top=8):
    """The library recordings the judge already accepted for the other characters, ranked for Miwa events by the proxy set's
    own score. (The proxy round itself never passed, so it may order accepted recordings but not admit new ones.)
    picks {event: [(file, pitch), ...]} writes those to sounds.json."""
    import audio_levels as al
    pcfg = json.load(open(os.path.join(HERE, "audio_judge_proxy.json")))
    w = pcfg.get("weights") or json.load(open(aj.CONFIG))["weights"]
    ledger, sj = json.load(open(LEDGER)), json.load(open(SOUNDS_JSON))
    names = [f[:-4] for f, e in ledger["files"].items() if e.get("built_by") == "tools/build_sounds.py" and e.get("from")
             and e.get("judge") and os.path.exists(os.path.join(SND, f))]
    if picks:
        for event, chosen in picks.items():
            assert all(f in names for f, _ in chosen), "only accepted recordings"
            for i in range(12):
                ledger["files"].pop((event if i == 0 else f"{event}_{i + 1}") + ".ogg", None)
            sj[event]["sounds"] = [f"jjk:{f}" if p == 1.0 else {"name": f"jjk:{f}", "pitch": p} for f, p in chosen]
        json.dump(ledger, open(LEDGER, "w"), indent=1)
        with open(SOUNDS_JSON, "w") as fh:
            json.dump(sj, fh, indent=2)
            fh.write("\n")
        return
    desc, judge = aj.descriptions(), aj.Judge()
    takes = []
    for n in names:
        x = aj.load(os.path.join(SND, n + ".ogg"))
        takes += [(n, p, aj.resample(x, int(aj.SR * p), aj.SR) if p != 1.0 else x) for p in (0.85, 1.0, 1.2)]
    embs = judge.audio_emb([y for _, _, y in takes])
    for event in only:
        clips = [aj.load(git_bytes(f"{REF_COMMIT}:src/main/resources/assets/jjk/sounds/{f}.ogg"), limit=30) for f in PROXY_REF[event]]
        ps = ProxySet(clips, list(judge.audio_emb(clips)), judge.text_emb([desc[event]])[0])
        tgt, best = al.target_db(event), {}
        for (n, p, y), e in zip(takes, embs):
            t = ps.score(y, e, w)[0]
            if (n not in best or t > best[n][0]) and (tgt is None or al.level(y) >= tgt - 1.0):
                best[n] = (round(float(t), 3), p, round(len(y) / aj.SR, 2))
        for n, b in sorted(best.items(), key=lambda kv: -kv[1][0])[:top]:
            print(event, n, *b, str(ledger["files"][n + ".ogg"]["from"])[:150], flush=True)


def write_reuse_report(rows):
    pcfg = json.load(open(os.path.join(HERE, "audio_judge_proxy.json")))
    rec = [r for r in rows if r["result"] == "recording"]
    with open(MIWA_REPORT, "w") as fh:
        fh.write("# Kasumi Miwa: sound build report\n\n_Generated by `tools/build_sounds.py --miwa-reuse` "
                 "(docs/MIWA_AUDIO_PROMPT.md)._\n\n")
        fh.write(f"{len(rows)} events, {sum(r['files'] for r in rows)} sound slots: **{len(rec)} events "
                 f"({sum(r['files'] for r in rec)} slots) play judged CC0 recordings**, {len(rows) - len(rec)} events "
                 f"({sum(r['files'] for r in rows if r['result'] != 'recording')} slots) keep `tools/gen_miwa_sounds.py`. "
                 "Nothing is mapped to vanilla.\n\n")
        fh.write("## Why not new recordings judged against proxies\n\n"
                 "Miwa has no original clips. The prompt's plan was to judge new CC0 takes against a *proxy*: the original "
                 "clip of the closest existing move (`PROXY_REF`). Before trusting that, `tools/audio_calibrate.py --proxy` "
                 "tests it on moves that do have originals (each judged against other moves of its role, never its own): "
                 "the judge must rank the real take above an unrelated one in 90% of cases and the gates must reject every "
                 "broken sound. Three versions were tried, none passed:\n\n"
                 "| Version | GOOD > WRONG | Mangled rejected |\n|---|---|---|\n"
                 "| one proxy clip | 157/260 (60%) | 933/936 |\n"
                 "| a proxy set (centroid) | 162/260 (62%) | 932/934 |\n"
                 f"| a proxy set + the written description | {pcfg['good_over_wrong'][0]}/{pcfg['good_over_wrong'][1]} "
                 f"({100 * pcfg['good_over_wrong'][0] // pcfg['good_over_wrong'][1]}%; 130/163 on Miwa's own kinds) | "
                 f"{pcfg['mangled_rejected'][0]}/{pcfg['mangled_rejected'][1]} |\n\n"
                 "So the judge cannot pick a sound for a move it has no clip of, and no recording was accepted that way "
                 "(the hard rule: never ship on a round that did not pass, never lower a threshold).\n\n"
                 "## What she plays instead\n\n"
                 "The recordings that already passed the judge against the **real** original of the move each Miwa event "
                 "borrows its role from: Yuta's katana swings for her draws, the dismantle slash for her cuts, the severing "
                 "hits for her thrust and bite, the twofold kicks, the light hit, the swing, Ryu's hair tick for the stance. "
                 "Variants use different takes where the role has them, else the same take at a clearly different pitch; "
                 "her blades are pitched a little higher than Yuta's.\n\n")
        fh.write("| Event | Result | Plays (file @ pitch; its judge score against its own original) |\n|---|---|---|\n")
        for r in rows:
            if r["result"] == "recording":
                plays = "; ".join(f"`{u['file']}` @ {u['pitch']} ({(u['judge'] or {}).get('ref', '?')} / "
                                  f"{(u['judge'] or {}).get('total', '?')})" for u in r["plays"])
            else:
                plays = "generator: " + r["why"]
            fh.write(f"| `{r['event']}` | {r['result']} | {plays} |\n")


def write_miwa_report(rows, cfg, pcfg):
    n = {k: sum(r["result"] == k for r in rows) for k in ("recording", "vanilla", "generator")}
    with open(MIWA_REPORT, "w") as fh:
        fh.write("# Kasumi Miwa: sound build report\n\n_Generated by `tools/build_sounds.py --miwa` "
                 "(docs/MIWA_AUDIO_PROMPT.md)._\n\n")
        fh.write(f"{len(rows)} files judged: **{n['recording']} CC0 recordings**, {n['vanilla']} vanilla Minecraft "
                 f"sounds, {n['generator']} kept from `tools/gen_miwa_sounds.py`.\n\n")
        fh.write("Miwa has no original clips, so each file is judged against a **proxy reference**: the original clip of "
                 "the closest existing move with the same role (`PROXY_REF` in `tools/build_sounds.py`). A recording ships "
                 f"only if it passes every gate, reaches the calibrated floors (reference match {cfg['ref_floor']}, total "
                 f"{cfg['total_floor']}), has no wrong AudioSet tag, and beats both rivals (the generator's sound and the "
                 f"closest loud-enough vanilla sound) by the margin {cfg['margin']}. Otherwise the better rival stays; the "
                 "generator keeps its place only if it beats vanilla by the margin.\n\n")
        if pcfg:
            fh.write(f"**Proxy round {'PASSED' if pcfg['passed'] else 'FAILED'}** (`docs/AUDIO_JUDGE_PROXY_CALIBRATION.md`): "
                     f"GOOD > WRONG {pcfg['good_over_wrong'][0]}/{pcfg['good_over_wrong'][1]}, mangled rejected "
                     f"{pcfg['mangled_rejected'][0]}/{pcfg['mangled_rejected'][1]}; GOOD totals against a proxy, 25th "
                     f"percentile {pcfg['good_total_p25']}. Variants of one event must be different takes and sit above "
                     f"the same-take line (fingerprint distance {pcfg['same_take_line']}).\n\n")
        fh.write("| File | Kind | Proxy | Result | Judge (ref / total vs bar) | Rivals | Source or reason |\n"
                 "|---|---|---|---|---|---|---|\n")
        for r in sorted(rows, key=lambda r: r["file"]):
            riv = ", ".join(f"{k} {v}" for k, v in r["rivals"].items())
            src = r.get("source") if r["result"] == "recording" else (
                (f"`minecraft:{r['vanilla'][0]}` @ {r['vanilla'][1]}; " if r.get("vanilla") else "") + r.get("why", ""))
            fh.write(f"| `{r['file']}` | {r['kind']} | `{r['proxy']}` | {r['result']} | {r['best_ref']} / "
                     f"{r['best_total']} vs {r['bar']} | {riv} | {src} |\n")


# --redo-vanilla: rebuild only the sounds an earlier run mapped to vanilla, accepting the "decent" tier as well
REDO = "--redo-vanilla" in sys.argv
DECENT_SLACK = 1.6

if __name__ == "__main__":
    t0 = time.time()
    args = set(a for a in sys.argv[1:] if not a.startswith("--"))
    if "--miwa-vanilla" in sys.argv:
        miwa_closest_vanilla([a for a in sys.argv[1:] if not a.startswith("-")], "--apply" in sys.argv)
    elif "--miwa-library" in sys.argv:
        miwa_library([a for a in sys.argv[1:] if not a.startswith("-")], MIWA_LIBRARY if "--apply" in sys.argv else None)
    elif "--miwa-reuse" in sys.argv:
        for r in miwa_reuse():
            print(r["event"], r["result"], [(u["file"], u["pitch"]) for u in r.get("plays", [])] or r.get("why"))
    elif "--miwa" in sys.argv:
        main_miwa(args)
    else:
        main(args)
    print(f"done in {time.time() - t0:.0f}s", file=sys.stderr)
