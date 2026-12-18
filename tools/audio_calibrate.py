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


def stem(event):
    import re
    return re.sub(r"_?\d+$", "", event)


def proxy_round():
    """The proxy round (docs/MIWA_AUDIO_PROMPT.md): Miwa has no original clips, so her sounds are judged against the
    original clip of a *different* move of the same role (tools/build_sounds.py PROXY_REF). Shows the judge still ranks
    right with such a stand-in: every original move X (at build_sounds.REF_COMMIT) is judged against a proxy Y, a
    different move of the same kind (and the PROXY_REF role groups against each other):
      * GOOD:    X's own original clip, judged against the proxy set exactly as a builder candidate is;
      * WRONG:   a clip from an unrelated group, judged against the same set;
      * MANGLED: X clipped, late, cut off or drowned in reverb, run through the builder's gates with the set.
    The first version judged against a single proxy clip and failed (GOOD > WRONG 157/260): one clip of another move
    does not pin down a role. The second judged against a set (the role group, or three moves of the kind) and its
    centroid, and failed too (162/260). This one adds the move's written description (CLAP text similarity,
    docs/elevenlabs_audio_prompts.csv) and chooses the weights on the round, as the main calibration does.
    Pass: GOOD > WRONG on >= 90% of cases and 100% of MANGLED rejected. Also measured: the GOOD totals' floor (25th
    percentile, as total_floor), and the "same take" line: the fingerprint distance between a clip and the same clip
    re-pitched by +-3 semitones and re-trimmed (95th percentile), which variants of one event must exceed.
    Written to tools/audio_judge_proxy.json and docs/AUDIO_JUDGE_PROXY_CALIBRATION.md. Never touches audio_judge.json.

        python3 tools/audio_calibrate.py --proxy
    """
    import build_sounds as bs
    rng = random.Random(11)
    nrng = np.random.default_rng(11)
    cfg = json.load(open(aj.CONFIG))
    w = cfg["weights"]
    old_sj = json.loads(bs.git_bytes(f"{bs.REF_COMMIT}:src/main/resources/assets/jjk/sounds.json"))
    jjs = bs.jjs_events()
    files = {}
    for e, v in old_sj.items():
        if e not in jjs or bs.KEEP.search(e):
            continue
        fs = [(s if isinstance(s, str) else s["name"]) for s in v["sounds"]]
        fs = [f[4:] for f in fs if f.startswith("jjk:")]
        if fs and aj.kind_of(e) not in ("music", "voice", "loop", "domain"):
            files[e] = fs
    owner = {f: e for e, fs in files.items() for f in fs}
    by_kind = {}
    for e in files:
        by_kind.setdefault(aj.kind_of(e), []).append(e)
    # A case: a move clip X, a proxy SET P of other moves' clips (never X's own move), and the slot proxy P[0] that X
    # is shaped to and gated against. Scored as the Miwa builder scores: CLAP similarity to the set's centroid and the
    # fingerprint distance to the closest member (build_sounds.proxy_score), plus the builder's extra ring rule.
    cases = []
    # the role groups the Miwa table uses, leave-one-out: X against the rest of its group
    for refs in {tuple(dict.fromkeys(v)) for v in bs.PROXY_REF.values()}:
        for x in refs:
            P = [y for y in refs if y in owner and x in owner and stem(owner[y]) != stem(owner[x])]
            if P:
                rng.shuffle(P)
                cases.append((x, tuple(P), aj.kind_of(owner[x])))
    # every other move against three different moves of its kind
    for e, fs in sorted(files.items()):
        k = aj.kind_of(e)
        others = sorted({stem(o): o for o in by_kind[k] if stem(o) != stem(e)}.values())
        if len(others) >= 2:
            P = tuple(files[o][0] for o in rng.sample(others, min(3, len(others))))
            cases.append((fs[0], P, k))
    cases = list(dict.fromkeys(cases))
    rng.shuffle(cases)
    cases = cases[:260]
    pool = {}
    for e in files:
        pool.setdefault(group_of(aj.kind_of(e)), []).append(e)
    judge = aj.Judge()
    desc = aj.descriptions()
    tcache = {}

    def text(event):
        if event not in tcache:
            tcache[event] = judge.text_emb([desc.get(event, event.replace("_", " "))])[0]
        return tcache[event]

    cache, ecache = {}, {}

    def clip(f):
        if f not in cache:
            cache[f] = aj.load(bs.git_bytes(f"{bs.REF_COMMIT}:src/main/resources/assets/jjk/sounds/{f}.ogg"), limit=12)
        return cache[f]

    def emb(f):
        if f not in ecache:
            ecache[f] = judge.audio_emb([clip(f)])[0]
        return ecache[f]

    rows, mangled, same = [], [], []
    for n, (x, P, k) in enumerate(cases):
        wrong = files[rng.choice([e for g, es in pool.items() if g != group_of(k) for e in es])][0]
        X, W, Y = clip(x), clip(wrong), clip(P[0])
        ps = bs.ProxySet([clip(f) for f in P], [emb(f) for f in P], text(owner[x]))
        a0, b0 = aj.active_span(Y)
        ydur, yl = b0 - a0, aj.loudness_db(Y)
        # judged as the builder judges a candidate: shaped to the slot proxy's length and loudness
        Xs, Ws = bs.shape(X, k, ydur, yl), bs.shape(W, k, ydur, yl)
        if Xs is None or Ws is None:
            continue
        ex, ew = judge.audio_emb([Xs, Ws])
        rows.append({"x": x, "proxy": "+".join(P), "kind": k, "wrong": wrong,
                     "c": {"good": ps.parts(Xs, ex), "wrong": ps.parts(Ws, ew)}})
        xa, xb = aj.active_span(X)
        Xn = bs.shape(X, k, xb - xa, aj.loudness_db(X))
        if Xn is not None:
            for how in ("clip", "lead", "cut") + (("reverb",) if aj.KINDS[k][3] else ()):
                mangled.append({"x": x, "proxy": P[0], "how": how, "fails": ps.gates(mangle(Xn, how, nrng), k, Y)})
            if n < 120:
                f0 = aj.fingerprint(Xn)
                for s in (-3, 3):
                    z = bs.shape(bs.pitch(X, s), k, (xb - xa) * 0.8, aj.loudness_db(X))
                    if z is not None:
                        same.append(aj.fp_distance(aj.fingerprint(z), f0))
        if n % 20 == 0:
            print(f"  proxy round {n}/{len(cases)}", file=sys.stderr)
    # The weights are chosen on this round, as the main calibration chooses its own: the best GOOD > WRONG rate.
    best = None
    for wt in itertools.product([0, 0.5, 1, 1.5, 2, 3], [0, 0.5, 1, 1.5, 2, 3], [0, 0.05, 0.1, 0.2, 0.3, 0.5]):
        if wt[0] == wt[1] == 0:
            continue
        ww = {"text": wt[0], "ref": wt[1], "fp": wt[2]}
        n_ok = sum(bs.ProxySet.total(r["c"]["good"], ww) > bs.ProxySet.total(r["c"]["wrong"], ww) for r in rows)
        sep = np.mean([bs.ProxySet.total(r["c"]["good"], ww) - bs.ProxySet.total(r["c"]["wrong"], ww) for r in rows])
        sep /= np.std([bs.ProxySet.total(r["c"][q], ww) for r in rows for q in ("good", "wrong")]) + 1e-9
        if best is None or (n_ok, sep) > best[0]:
            best = ((n_ok, sep), ww)
    w = best[1]
    for r in rows:
        r["good"], r["wrong_t"] = bs.ProxySet.total(r["c"]["good"], w), bs.ProxySet.total(r["c"]["wrong"], w)
        r["good_ref"] = r["c"]["good"]["ref"]
    gw = sum(r["good"] > r["wrong_t"] for r in rows)
    mok = sum(bool(m["fails"]) for m in mangled)
    passed = bool(gw >= 0.9 * len(rows) and mok == len(mangled))
    goods = [r["good"] for r in rows]
    out = {"passed": passed, "weights": w, "cases": len(rows), "good_over_wrong": [int(gw), len(rows)],
           "mangled_rejected": [int(mok), len(mangled)],
           "good_total_p25": round(float(np.percentile(goods, 25)), 4),
           "good_total_p10": round(float(np.percentile(goods, 10)), 4),
           "good_ref_p25": round(float(np.percentile([r["good_ref"] for r in rows], 25)), 4),
           "same_take_line": round(float(np.percentile(same, 95)), 4) if same else None,
           "different_take_median": round(float(np.median([aj.fp_distance(aj.fingerprint(clip(r["x"])),
                                                                          aj.fingerprint(clip(r["proxy"].split("+")[0])))
                                                           for r in rows[:120]])), 4)}
    json.dump(out, open(os.path.join(os.path.dirname(aj.CONFIG), "audio_judge_proxy.json"), "w"), indent=2)
    with open(os.path.join(ROOT, "docs/AUDIO_JUDGE_PROXY_CALIBRATION.md"), "w") as fh:
        fh.write("# Audio judge: proxy round\n\n_Generated by `tools/audio_calibrate.py --proxy`._\n\n")
        fh.write(f"**{'PASSED' if passed else 'FAILED'}** ({len(rows)} cases, each original move judged against the "
                 f"original of a different move of the same kind): GOOD > WRONG {gw}/{len(rows)} (needs 90%); gates "
                 f"rejected {mok}/{len(mangled)} mangled sounds with the proxy as reference (needs all).\n\n")
        fh.write(f"Weights chosen on this round: text {w['text']}, centroid {w['ref']}, fingerprint {w['fp']}.\n\n")
        fh.write(f"GOOD totals against a proxy: 25th percentile {out['good_total_p25']}, 10th {out['good_total_p10']} "
                 f"(the calibrated total floor, against the move's own clip, is {cfg['total_floor']}; Miwa's bar never "
                 f"goes under it). Reference match, 25th percentile: {out['good_ref_p25']} (floor {cfg['ref_floor']}).\n\n")
        fh.write(f"Same-take line (fingerprint distance of a clip to itself re-pitched +-3 st and re-trimmed, 95th "
                 f"percentile): {out['same_take_line']}; two different moves' clips sit at a median of "
                 f"{out['different_take_median']}.\n\n")
        fh.write("| Move clip | Proxy reference | Kind | WRONG | total GOOD / WRONG |\n|---|---|---|---|---|\n")
        for r in rows:
            fh.write(f"| `{r['x']}` | `{r['proxy']}` | {r['kind']} | `{r['wrong']}` | {r['good']:.2f} / {r['wrong_t']:.2f} |\n")
        missed = [m for m in mangled if not m["fails"]]
        fh.write(f"\n## Mangled sounds the gates missed\n\n{len(missed)} of {len(mangled)}.\n\n")
        for m in missed:
            fh.write(f"- `{m['x']}` ({m['how']}) against `{m['proxy']}`\n")
    print(json.dumps(out, indent=2))
    return out


if __name__ == "__main__":
    if "--proxy" in sys.argv:
        proxy_round()
    else:
        main()
