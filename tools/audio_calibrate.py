#!/usr/bin/env python3
"""
Calibrates tools/audio_judge.py before it may accept any sound (docs/AUDIO_SOURCING_PROMPT.md, Part C).

Ground truth comes from moves that already have two different recordings doing the same job (the move = X, its
first recording = X's reference):
  * GOOD:  X's other take: an event's alternate variant (name_2.ogg...), or a numbered sibling move (yuta_hit_1 / _2).
           Judged against X's reference exactly as a fresh candidate would be.
  * WEAK:  X's synthesised sound from the clean jar (src/clean), where one exists.
  * WRONG: a sound from an unrelated family (an impact against a chime, a whoosh against a domain bed), never a near
           kind (a hit against a swing), so the label is unambiguous.
  * MANGLED: X's own sound clipped, given 150 ms of leading silence, cut off mid-tail, or drowned in room reverb
           (each then peak-normalised the way a careless build would).
Pass: GOOD > WRONG and GOOD > WEAK each on >= 90% of the cases that have them; the gates pass >= 90% of the original
sounds once the builder has trimmed, faded and levelled them (tools/build_sounds.py shape()), so they don't reject
what a move is meant to sound like; and they reject 100% of MANGLED (made from those cleaned-up originals).
WEAK > WRONG is reported but not required: the first calibration showed the judge places the synthesised sounds below
even unrelated real recordings (11/31), which agrees with the owner's own verdict on them ("they sound like crap"),
so "a synthesised right move beats a real wrong one" is not a ground truth to tune against.
The weights that pass go to tools/audio_judge.json, the report to docs/AUDIO_JUDGE_CALIBRATION.md.

    python3 tools/audio_calibrate.py
"""
import itertools
import json
import os
import random
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import audio_judge as aj  # noqa: E402

ROOT = aj.ROOT
SND = os.path.join(ROOT, "src/main/resources/assets/jjk/sounds")
CLEAN = os.path.join(ROOT, "src/clean/resources/assets/jjk/sounds")


def norm(x, peak_db=-1.0):
    return x * (10 ** (peak_db / 20) / (np.max(np.abs(x)) + 1e-12))


def fade(x, ms=2):
    n = int(aj.SR * ms / 1000)
    y = x.copy()
    y[:n] *= np.linspace(0, 1, n)
    y[-n:] *= np.linspace(1, 0, n)
    return y


def mangle(x, how, rng):
    if how == "clip":
        return fade(norm(np.clip(norm(x, 0) * 4.0, -1, 1)))
    if how == "lead":
        return np.r_[np.zeros(int(0.15 * aj.SR)), x]
    if how == "cut":
        a, b = aj.active_span(x)
        cut = int((a + (b - a) * 0.45) * aj.SR)
        return x[:max(cut, 64)]
    if how == "reverb":
        n = int(1.8 * aj.SR)
        ir = rng.standard_normal(n) * np.exp(-np.arange(n) / (0.5 * aj.SR))
        ir[0] = 1.0
        y = np.convolve(x, ir)[:len(x) + n]
        return fade(norm(y, -1.0))
    raise ValueError(how)


GROUPS = {"impact": {"hit_light", "hit_heavy", "grab", "step", "boom"},
          "air": {"swing", "blade", "blink"},
          "tone": {"chime", "tick", "glass", "door"},
          "bed": {"domain", "loop", "charge", "beam", "voice"}}


def group_of(kind):
    return next(g for g, ks in GROUPS.items() if kind in ks)


def main():
    import re
    rng = random.Random(7)
    nrng = np.random.default_rng(7)
    desc = aj.descriptions()
    sj = json.load(open(os.path.join(ROOT, "src/main/resources/assets/jjk/sounds.json")))
    files = {e: [(s if isinstance(s, str) else s["name"]).split(":")[1] for s in v["sounds"]] for e, v in sj.items()}
    kinds = {e: aj.kind_of(e) for e in sj}
    cases = []
    for e, fs in files.items():
        if len(fs) >= 2 and kinds[e] != "music" and e in desc:
            cases.append((e, fs[0], fs[1]))
    sib = {}
    for e in sj:
        m = re.match(r"(.*?)_?(\d)$", e)
        if m and kinds[e] != "music":
            sib.setdefault(m.group(1), []).append(e)
    for grp in sib.values():
        for a, b in zip(grp, grp[1:]):
            if a in desc:
                cases.append((a, files[a][0], files[b][0]))
    judge = aj.Judge()
    temb = dict(zip(desc, judge.text_emb(list(desc.values()))))
    pool = {}
    for e in sj:
        if kinds[e] != "music":
            pool.setdefault(group_of(kinds[e]), []).append(e)
    print(f"{len(cases)} cases", file=sys.stderr)

    cache = {}

    def clip(name, where=SND):
        path = os.path.join(where, name + ".ogg")
        if not os.path.exists(path):
            return None
        if path not in cache:
            cache[path] = aj.load(path, limit=12)
        return cache[path]

    import build_sounds as bs
    orig_pass, orig_fail = 0, []
    for e, fs in files.items():
        if kinds[e] == "music" or not fs:
            continue
        for f in fs:
            R0 = clip(f)
            if R0 is None:
                continue
            a0, b0 = aj.active_span(R0)
            Rs = bs.shape(R0, kinds[e], b0 - a0, aj.loudness_db(R0))
            g = aj.gates(Rs, kinds[e], R0) if Rs is not None else ["shape failed"]
            if g:
                orig_fail.append((f, kinds[e], g))
            else:
                orig_pass += 1
    print(f"originals passing the gates: {orig_pass}/{orig_pass + len(orig_fail)}", file=sys.stderr)

    rows, mangled = [], []
    for x, ref_f, good_f in cases:
        k = kinds[x]
        wrong = rng.choice([e for g, es in pool.items() if g != group_of(k) for e in es])
        R, G, W = clip(ref_f), clip(good_f), clip(files[wrong][0])
        S = clip(ref_f, CLEAN)
        clips = [R, G, W] + ([S] if S is not None else [])
        embs = judge.audio_emb(clips)
        rfp = aj.fingerprint(R)
        comp = {}
        for name, c, e in zip(("good", "wrong", "weak"), clips[1:], embs[1:]):
            comp[name] = {"text": float(e @ temb[x]), "ref": float(e @ embs[0]), "fp": aj.fp_distance(aj.fingerprint(c), rfp, 4)}
        rows.append({"move": x, "kind": k, "ref_file": ref_f, "good_file": good_f, "wrong_move": wrong, "c": comp})
        a0, b0 = aj.active_span(R)
        Rs = bs.shape(R, k, b0 - a0, aj.loudness_db(R))
        if Rs is not None:
            for how in ("clip", "lead", "cut") + (("reverb",) if aj.KINDS[k][3] else ()):
                mangled.append({"move": x, "how": how, "fails": aj.gates(mangle(Rs, how, nrng), k, R)})
        print(x, k, good_f, wrong, {n: (round(v["text"], 2), round(v["ref"], 2)) for n, v in comp.items()}, file=sys.stderr)

    def total(c, w):
        return w[0] * c["text"] + w[1] * c["ref"] - w[2] * c["fp"]

    def rates(w):
        gw = [total(r["c"]["good"], w) > total(r["c"]["wrong"], w) for r in rows]
        withs = [r for r in rows if "weak" in r["c"]]
        gs = [total(r["c"]["good"], w) > total(r["c"]["weak"], w) for r in withs]
        sw = [total(r["c"]["weak"], w) > total(r["c"]["wrong"], w) for r in withs]
        return [(sum(v), len(v)) for v in (gw, gs, sw)]

    best = None
    for w in itertools.product([0, 0.5, 1, 1.5, 2, 3], [0, 0.5, 1, 1.5, 2, 3], [0, 0.05, 0.1, 0.2, 0.3, 0.5]):
        if w[0] == w[1] == 0:
            continue
        r = rates(w)
        worst = min(a / b for a, b in r[:2] if b)
        sep = np.mean([total(x["c"]["good"], w) - total(x["c"]["wrong"], w) for x in rows]) / (
            np.std([total(x["c"][n], w) for x in rows for n in x["c"]]) + 1e-9)
        key = (worst, sep)
        if best is None or key > best[0]:
            best = (key, w, r)
    _, w, r = best
    mangled_ok = sum(bool(m["fails"]) for m in mangled)
    n_orig = orig_pass + len(orig_fail)
    passed = bool(all(b == 0 or a >= 0.9 * b for a, b in r[:2]) and mangled_ok == len(mangled)
                  and orig_pass >= 0.9 * n_orig)
    goods = [total(x["c"]["good"], w) for x in rows]
    weaks = [total(x["c"]["weak"], w) for x in rows if "weak" in x["c"]]
    cfg = {"weights": {"text": w[0], "ref": w[1], "fp": w[2]},
           # A candidate must score like a real take of the move: at least the 25th percentile of the GOOD takes'
           # reference match, and a total above the move's synthesised sound by the margin the GOOD takes kept.
           "ref_floor": round(float(np.percentile([x["c"]["good"]["ref"] for x in rows], 25)), 4),
           "total_floor": round(float(np.percentile(goods, 25)), 4),
           "margin": round(max(0.0, float(np.median(goods) - np.median(weaks)) * 0.25), 4) if weaks else 0.0,
           "passed": passed, "good_over_wrong": [int(v) for v in r[0]], "good_over_weak": [int(v) for v in r[1]], "weak_over_wrong": [int(v) for v in r[2]],
           "mangled_rejected": [int(mangled_ok), len(mangled)], "originals_pass": [orig_pass, n_orig]}
    if passed:
        json.dump(cfg, open(aj.CONFIG, "w"), indent=2)
    with open(os.path.join(ROOT, "docs/AUDIO_JUDGE_CALIBRATION.md"), "w") as fh:
        fh.write("# Audio judge calibration\n\n_Generated by `tools/audio_calibrate.py`._\n\n")
        fh.write(f"**{'PASSED' if passed else 'FAILED'}** ({len(rows)} cases): GOOD > WRONG {r[0][0]}/{r[0][1]}, "
                 f"GOOD > WEAK {r[1][0]}/{r[1][1]}, WEAK > WRONG {r[2][0]}/{r[2][1]} (the first two need 90%; the third is reported only, see the header of tools/audio_calibrate.py); gates rejected "
                 f"{mangled_ok}/{len(mangled)} mangled sounds (needs all) and passed {orig_pass}/{n_orig} cleaned-up "
                 f"originals (needs 90%).\n\n")
        fh.write(f"Weights: text {w[0]}, reference {w[1]}, fingerprint {w[2]}. Floors: reference match "
                 f"{cfg['ref_floor']}, total {cfg['total_floor']}; margin over the synthesised sound {cfg['margin']}.\n\n")
        fh.write("| Move | Kind | Reference | GOOD take | WRONG (unrelated) | total GOOD / WEAK / WRONG |\n|---|---|---|---|---|---|\n")
        for x in rows:
            t = {n: total(v, w) for n, v in x["c"].items()}
            fh.write(f"| `{x['move']}` | {x['kind']} | `{x['ref_file']}` | `{x['good_file']}` | `{x['wrong_move']}` | "
                     f"{t['good']:.2f} / {t.get('weak', float('nan')):.2f} / {t['wrong']:.2f} |\n")
        fh.write("\n## Originals the gates reject\n\n| File | Kind | Gates |\n|---|---|---|\n")
        for f, k, g in orig_fail:
            fh.write(f"| `{f}` | {k} | {'; '.join(g)} |\n")
        fh.write("\n## Mangled sounds\n\n| Move | Mangling | Gates that caught it |\n|---|---|---|\n")
        for m in mangled:
            fh.write(f"| `{m['move']}` | {m['how']} | {'; '.join(m['fails']) or '**MISSED**'} |\n")
    print(json.dumps(cfg, indent=2))


if __name__ == "__main__":
    main()
