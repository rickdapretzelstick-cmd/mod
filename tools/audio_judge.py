#!/usr/bin/env python3
"""
The automatic judge for the mod's sounds (docs/AUDIO_SOURCING_PROMPT.md). Nobody listens before a sound goes in, so
"good" is decided here, by three parts, and only with weights that passed calibration (tools/audio_calibrate.py ->
tools/audio_judge.json):

  A. measured gates: clipping, noise floor, mains hum, clicks, silence before the attack, an unfinished tail, length,
     loudness against the move's reference, low-end weight for heavy sounds, dryness for close sounds. Any failure
     rejects the sound.
  B. does it sound like the right thing: two open *analysis* models, which only score recordings (they make no sound):
       * CLAP (laion/larger_clap_general): similarity to the move's written description, and to the move's current
         sound (the Jujutsu Shenanigans clip, used only as a private measuring stick of what the move should feel
         like: it is read from the repo, never copied into any output);
       * an AudioSet tagger (MIT/ast-finetuned-audioset): a punch that is tagged as speech, music, an animal or a door
         is rejected.
  C. a fingerprint: the spectral-band / envelope / length / attack distance to the reference after the best pitch
     shift (the matcher from tools/vanilla_sounds_1201.py).

Needs: torch (CPU is fine), transformers, numpy, scipy, ffmpeg on PATH. The models download from huggingface.co once.
Library use:  from audio_judge import Judge, load, gates
"""
import functools
import io
import json
import os
import subprocess

import numpy as np

SR = 48000
HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
CONFIG = os.path.join(HERE, "audio_judge.json")

# ---------------------------------------------------------------- audio io


def load(src, sr=SR, limit=None):
    """Mono float64 at sr from a path or the bytes of any audio file."""
    args = ["ffmpeg", "-loglevel", "error"]
    if limit:
        args += ["-t", str(limit)]
    data = None
    if isinstance(src, (bytes, bytearray)):
        args += ["-i", "pipe:0"]
        data = bytes(src)
    else:
        args += ["-i", src]
    args += ["-ac", "1", "-ar", str(sr), "-f", "f32le", "pipe:1"]
    out = subprocess.run(args, input=data, capture_output=True, check=True).stdout
    return np.frombuffer(out, dtype=np.float32).astype(np.float64)


def write_ogg(x, path, sr=SR, out_sr=44100):
    os.makedirs(os.path.dirname(path) or ".", exist_ok=True)
    subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-f", "f64le", "-ar", str(sr), "-ac", "1", "-i", "pipe:0",
                    "-ar", str(out_sr), "-ac", "1", "-c:a", "libvorbis", "-q:a", "6", path],
                   input=np.ascontiguousarray(x, dtype=np.float64).tobytes(), check=True)


def resample(x, sr_from, sr_to):
    if sr_from == sr_to:
        return x
    from scipy.signal import resample_poly
    from math import gcd
    g = gcd(int(sr_from), int(sr_to))
    return resample_poly(x, sr_to // g, sr_from // g)


# ---------------------------------------------------------------- envelope helpers

HOP = 240  # 5 ms at 48 kHz


def envelope(x, sr=SR, hop=None):
    hop = hop or int(sr * 0.005)
    n = max(1, len(x) // hop)
    fr = x[:n * hop].reshape(n, hop)
    return np.sqrt(np.mean(fr ** 2, axis=1)) + 1e-12


def db(v):
    return 20 * np.log10(np.maximum(v, 1e-12))


def active_span(x, sr=SR, floor_db=-50):
    env = envelope(x, sr)
    pk = env.max()
    on = np.nonzero(db(env / pk) > floor_db)[0]
    if len(on) == 0:
        return 0, 0
    return on[0] * 0.005, (on[-1] + 1) * 0.005


def loudness_db(x, sr=SR):
    """RMS (dB FS) over the active part: what "how loud" means for a short effect."""
    a, b = active_span(x, sr, -40)
    seg = x[int(a * sr):max(int(b * sr), int(a * sr) + 1)]
    return float(db(np.sqrt(np.mean(seg ** 2)) + 1e-12))


def low_fraction(x, sr=SR, cutoff=250.0):
    spec = np.abs(np.fft.rfft(x * np.hanning(len(x)))) ** 2 if len(x) > 32 else np.ones(2)
    f = np.fft.rfftfreq(len(x), 1 / sr)
    tot = spec[f > 20].sum() + 1e-18
    return float(spec[(f > 20) & (f < cutoff)].sum() / tot)


# ---------------------------------------------------------------- kinds

# kind -> (min s, max s, needs weight, must be dry, max lead silence ms)
KINDS = {
    "hit_light": (0.12, 0.6, False, True, 10),
    "hit_heavy": (0.3, 1.6, True, True, 10),
    "swing": (0.12, 0.8, False, True, 10),
    "blade": (0.15, 1.0, False, True, 10),
    "boom": (0.6, 4.0, True, False, 30),
    "charge": (0.2, 6.0, False, False, 30),
    "beam": (0.2, 4.0, False, False, 30),
    "blink": (0.1, 1.5, False, False, 30),
    "domain": (0.5, 12.0, False, False, 30),
    "loop": (0.5, 30.0, False, False, 60),
    "chime": (0.1, 4.0, False, False, 30),
    "tick": (0.03, 1.0, False, False, 10),
    "door": (0.15, 2.5, False, False, 30),
    "glass": (0.2, 3.0, False, False, 30),
    "grab": (0.1, 1.0, False, True, 10),
    "step": (0.05, 0.8, False, True, 10),
    "voice": (0.2, 6.0, False, False, 60),
    "music": (10.0, 600.0, False, False, 500),
}

KIND_RULES = [
    (r"_music$|jingle", "music"),
    (r"_voice$|^speech_|^wcs_line", "voice"),
    # Miwa's events by what they are, not all as blades (docs/MIWA_AUDIO_PROMPT.md): the sheath click and the stance are
    # ticks, the sidestep is movement, the perfect draw a heavy hit, the scabbard and her foot plain hits
    (r"^miwa_(m1_)?sheath$|^miwa_stance$", "tick"),
    (r"^miwa_abs_store$", "tick"),
    (r"^miwa_(abs_release|abs_shatter|abs_start|deflect|deflect_loop)$", "hit_heavy"),
    (r"^miwa_abs_(open|land|boom)$", "boom"),
    (r"^miwa_abs_pulse$", "hit_light"),
    (r"^miwa_step$", "step"),
    (r"^miwa_perfect$", "hit_heavy"),
    (r"^miwa_(kick|scabbard_hit|hit)$", "hit_light"),
    (r"^miwa_(swing|scabbard_throw)$", "swing"),
    (r"_ambient$|_hum$|_hold$|_idle$|infinity_ripple|breathe|purple_travel|domain_surehit", "loop"),
    (r"domain|expand|^awaken|sukuna_awaken|shrine_(expand|ring|ready|splash)|idg_sealed|true_love_(start|ring)|"
     r"unlimited_purple_start|zero_two_open|ryu_ult_start|aml_start", "domain"),
    (r"glass", "glass"),
    (r"jackpot|lucky|gamble_(riichi|signal|stop)|clash_(perfect|win)|heal|recovery|max_charge", "chime"),
    (r"gamble_(visual|spin|miss)|rhythm|countdown|clash_beat|clash_start|ryu_comb|ryu_hair|tlb_small", "tick"),
    (r"door|shutter", "door"),
    (r"teleport|vanish|appear|veilstep|dodge|surge_dash|side_dash|elbow_teleport|ryu_weave|manji_dodge|"
     r"second_wind_dash|ryu_unsat_dash|_dash$", "blink"),
    (r"grab|yank|pickup|rika_(move|summon)", "grab"),
    (r"explo|collision|purple_(end|fire|fusion|form)|unlimited_purple|open_(fire|explode)|ripple_bomb|fakeout_burst|"
     r"tlb_power|ryu_ult_(fire|hit)|max_red|red_(amplified|max)", "boom"),
    (r"charge|windup|_start$|startup|compress|power$|red_charge|no_energy|open_clap|open_arrow|true_love_arm|"
     r"max_blue|blue_(cast|spawn|collapse)|infinity_(on|off)|wind|absorb", "charge"),
    (r"fire|beam|granite|red_|arrow|ball_throw|face_grater_throw|rika_throw|jacobs_ladder|clairvoyance", "beam"),
    (r"black_flash|kokusen|divergent|crush|slam|smash|haymaker|impact|final|finish|shockwave|break|heavy|launch|"
     r"uppercut|dismember|overwhelm_fist|ragdoll|_fall$", "hit_heavy"),
    (r"miwa_|dismantle|cleave|slash|severing|yuta_(swing|metal)|aml_(run_slash|sword)|twofold|outburst_swing|"
     r"resolute_swing|ryu_after_swing|ryu_invited_swing|sword|blade|cut", "blade"),
    (r"swing|throw|spin|barrage|rush$|rushdown_rush|fever_rush|cursed_strikes_(spin|slide)|slide|drag", "swing"),
    (r"step|leap|boost|slowdown|air", "step"),
]


def kind_of(event):
    import re
    for rx, k in KIND_RULES:
        if re.search(rx, event):
            return k
    return "hit_light"


# ---------------------------------------------------------------- Part A: gates


def decay_time(x, sr=SR):
    """Seconds from the loudest moment until the level stays 40 dB below it (how much ring or room follows)."""
    env = envelope(x, sr)
    rel = db(env / env.max())
    ipk = int(np.argmax(env))
    above = np.nonzero(rel[ipk:] > -40)[0]
    return (above[-1] + 1) * 0.005 if len(above) else 0.0


def hum_peak(x, sr=SR):
    """The mains frequency (50/60/100/120 Hz) standing > 15 dB above its neighbours, or None."""
    if len(x) < sr // 4:
        return None
    n = 1 << int(np.ceil(np.log2(len(x))))
    sp = db(np.abs(np.fft.rfft(x * np.hanning(len(x)), n)))
    f = np.fft.rfftfreq(n, 1 / sr)
    for hz in (50, 60, 100, 120):
        i = np.argmin(np.abs(f - hz))
        nb = np.r_[sp[max(0, i - 40):max(0, i - 8)], sp[i + 8:i + 40]]
        if len(nb) and sp[max(0, i - 2):i + 3].max() - np.median(nb) > 15:
            return hz
    return None


def gates(x, kind, ref=None, sr=SR, source_floor_db=None, slack=1.0):
    """Every measured rule this sound breaks (empty list = passes).

    Two sorts of rule. Craft rules hold for every sound: no clipping, a peak at most -1 dBFS, the attack right at the
    start, a tail that finishes, faded ends, no impulse clicks, a quiet source. Character rules are measured against
    the move's reference (ref), because a heavy hit is meant to be boomy and a domain is meant to ring: the length, the
    loudness, the low-end balance, how long it rings, and mains hum only where the reference has none.
    Calibrated in tools/audio_calibrate.py: the originals (after the builder's trim, fade and level) must pass, and
    deliberately broken sounds must not. slack (> 1) widens only the character rules (length, low end, ring); the
    builder's "decent" tier uses it, the calibrated judgement never does."""
    fails = []
    if len(x) < sr * 0.02:
        return ["empty"]
    mn, mx, weight, dry, lead_ms = KINDS[kind]
    peak = np.max(np.abs(x))
    if peak > 10 ** (-1 / 20) + 1e-4:
        fails.append(f"peak {db(peak):.1f} dBFS > -1")
    # clipping baked in before normalising: flat tops, runs of samples pinned at the peak
    pinned = np.abs(x) >= peak * 0.999
    runs = np.diff(np.r_[0, pinned.astype(np.int8), 0])
    lens = np.nonzero(runs == -1)[0] - np.nonzero(runs == 1)[0]
    if (lens >= 3).sum() >= 2:
        fails.append(f"clipped ({int((lens >= 3).sum())} flat tops)")
    env = envelope(x, sr)
    rel = db(env / env.max())
    on = np.nonzero(rel > -30)[0]
    lead = on[0] * 5 if len(on) else 0
    if lead > lead_ms:
        fails.append(f"{lead} ms silence before the attack (max {lead_ms})")
    tail = rel[-2:].max() if len(rel) > 2 else 0
    if tail > -55 and kind not in ("loop", "music"):
        fails.append(f"tail cut off ({tail:.0f} dB at the end)")
    if abs(x[0]) > 0.01 or abs(x[-1]) > 0.01:
        fails.append("not faded at the ends")
    # an impulse click: one sample jumping away from both neighbours, standing far above the sound around it (dense
    # noise jumps between samples too, but its neighbourhood is just as loud)
    if len(x) > 64:
        d1, d2 = x[1:-1] - x[:-2], x[1:-1] - x[2:]
        cand = np.nonzero((np.abs(d1) > 0.3) & (np.abs(d2) > 0.3) & (np.sign(d1) == np.sign(d2)))[0] + 1
        for i in cand[:200]:
            nb = np.r_[x[max(0, i - 48):i - 1], x[i + 2:i + 49]]
            if len(nb) and abs(x[i]) > 6 * np.sqrt(np.mean(nb ** 2)) + 1e-9:
                fails.append("impulse click")
                break
    if source_floor_db is not None and source_floor_db > -60:
        fails.append(f"noisy source (floor {source_floor_db:.0f} dB)")
    a, b = active_span(x, sr, -50)
    dur = b - a
    seg = x[int(a * sr):int(b * sr)] if b > a else x
    if ref is None:
        if not (mn <= dur <= mx):
            fails.append(f"length {dur:.2f}s outside {mn}-{mx}s for {kind}")
        return fails
    ra, rb = active_span(ref, sr, -50)
    rdur = rb - ra
    rseg = ref[int(ra * sr):int(rb * sr)] if rb > ra else ref
    if kind not in ("music", "loop") and rdur > 0 and not (0.55 / slack * rdur <= dur <= 1.6 * slack * rdur + 0.1):
        fails.append(f"length {dur:.2f}s vs the move's {rdur:.2f}s")
    ld, rl = loudness_db(x, sr), loudness_db(ref, sr)
    if abs(ld - rl) > 3.0:
        fails.append(f"loudness {ld:.1f} dB vs the move's {rl:.1f} dB")
    lf, rlf = low_fraction(seg, sr), low_fraction(rseg, sr)
    if lf < rlf - 0.3 * slack:
        fails.append(f"thin: {lf:.0%} energy below 250 Hz vs the move's {rlf:.0%}")
    if lf > rlf + 0.3 * slack:
        fails.append(f"boomy: {lf:.0%} energy below 250 Hz vs the move's {rlf:.0%}")
    dt, rdt = decay_time(x, sr), decay_time(ref, sr)
    if dt > max(0.3, 1.25 * slack * rdt + 0.1):
        fails.append(f"rings or echoes {dt:.2f}s after the peak vs the move's {rdt:.2f}s")
    h = hum_peak(seg, sr) if kind in ("loop", "domain", "charge", "beam", "music") else None
    if h and not hum_peak(rseg, sr):
        fails.append(f"mains hum at {h} Hz")
    return fails


def source_floor(x, sr=SR):
    """Noise floor of a source recording, peak-normalised: the quietest 50 ms window that isn't digital silence."""
    if len(x) < sr * 0.2:
        return -120.0
    x = x / (np.max(np.abs(x)) + 1e-12)
    env = envelope(x, sr, int(sr * 0.05))
    env = env[env > 1e-6]
    return float(db(env.min())) if len(env) else -120.0


# ---------------------------------------------------------------- Part C: fingerprint

BANDS = 96
F0 = 40.0
EDGES = F0 * 2 ** (np.arange(BANDS + 1) / 12.0)


def fingerprint(x, sr=SR):
    sr2 = 22050
    y = resample(x, sr, sr2)
    if len(y) < 2048:
        y = np.pad(y, (0, 2048 - len(y)))
    env = envelope(y, sr2, 256)
    pk = env.max()
    act = np.nonzero(env > pk * 10 ** (-35 / 20))[0]
    a0, a1 = act[0], act[-1]
    dur = max((a1 - a0 + 1) * 256 / sr2, 0.02)
    attack = (np.argmax(env) - a0) * 256 / sr2
    pts = np.linspace(a0, a1, 16).astype(int)
    shape = np.clip(20 * np.log10(env[pts] / pk), -40, 0)
    freqs = np.fft.rfftfreq(2048, 1 / sr2)
    band_of = np.digitize(freqs, EDGES) - 1
    win = np.hanning(2048)
    spec = np.zeros(len(freqs))
    for s in np.arange(a0 * 256, max(a0 * 256 + 1, min(len(y) - 2048, (a1 + 1) * 256)), 512)[:300]:
        w = y[s:s + 2048]  # (a clip that starts late and ends early runs out inside the window: silence after it)
        spec += np.abs(np.fft.rfft((w if len(w) == 2048 else np.pad(w, (0, 2048 - len(w)))) * win)) ** 2
    spec += 1e-12
    bands = np.array([spec[band_of == b].mean() if (band_of == b).any() else 0 for b in range(BANDS)])
    for b in range(BANDS):
        if bands[b] == 0:
            bands[b] = bands[b - 1] if b else bands[np.nonzero(bands)[0][0]]
    sel = (freqs > 50) & (freqs < 8000)
    return {"dur": dur, "attack": attack, "shape": shape, "bands": np.clip(10 * np.log10(bands / bands.max()), -60, 0),
            "flat": float(np.exp(np.mean(np.log(spec[sel]))) / np.mean(spec[sel]))}


def fp_distance(c, t, max_shift=0):
    """Distance from candidate c to target t (lower = closer); max_shift in semitones if pitch may still change."""
    best = 1e9
    for s in range(-max_shift, max_shift + 1):
        cb, tb = (c["bands"][:BANDS - s], t["bands"][s:]) if s >= 0 else (c["bands"][-s:], t["bands"][:BANDS + s])
        w = (tb > -45) + 0.25
        spec = float((np.abs(cb - tb) * w).sum() / w.sum())
        p = 2 ** (s / 12)
        d = (spec / 6.0 + 1.4 * abs(np.log(t["dur"]) - np.log(c["dur"] / p))
             + 0.5 * abs(np.log(t["attack"] + 0.01) - np.log(c["attack"] / p + 0.01))
             + 2.0 * abs(t["flat"] - c["flat"]) + float(np.abs(c["shape"] - t["shape"]).mean()) / 10.0)
        best = min(best, d)
    return best


# ---------------------------------------------------------------- Part B: analysis models

BAD_TAGS = ("Speech", "Music", "Animal", "Vehicle", "Door", "Telephone", "Bird", "Dog", "Laughter", "Applause",
            "Singing", "Musical instrument", "Cat", "Livestock, farm animals, working animals")


class Judge:
    def __init__(self, threads=None):
        import torch
        torch.set_num_threads(threads or os.cpu_count())
        self.torch = torch
        self.cfg = json.load(open(CONFIG)) if os.path.exists(CONFIG) else None

    @functools.cached_property
    def clap(self):
        from transformers import ClapModel, ClapProcessor
        m = "laion/larger_clap_general"
        return ClapModel.from_pretrained(m).eval(), ClapProcessor.from_pretrained(m)

    @functools.cached_property
    def ast(self):
        from transformers import ASTFeatureExtractor, ASTForAudioClassification
        m = "MIT/ast-finetuned-audioset-10-10-0.4593"
        return ASTForAudioClassification.from_pretrained(m).eval(), ASTFeatureExtractor.from_pretrained(m)

    def audio_emb(self, clips, sr=SR):
        """CLAP embeddings (unit vectors) for a list of clips."""
        model, proc = self.clap
        out = []
        for i in range(0, len(clips), 16):
            batch = [resample(c, sr, 48000)[:48000 * 10].astype(np.float32) for c in clips[i:i + 16]]
            with self.torch.no_grad():
                inp = proc(audio=batch, sampling_rate=48000, return_tensors="pt")
                e = model.get_audio_features(**inp)
                e = e if isinstance(e, self.torch.Tensor) else e.pooler_output
            out.append(self.torch.nn.functional.normalize(e, dim=-1).numpy())
        return np.concatenate(out) if out else np.zeros((0, 512))

    def text_emb(self, texts):
        model, proc = self.clap
        with self.torch.no_grad():
            inp = proc(text=list(texts), return_tensors="pt", padding=True)
            e = model.get_text_features(**inp)
            e = e if isinstance(e, self.torch.Tensor) else e.pooler_output
        return self.torch.nn.functional.normalize(e, dim=-1).numpy()

    def tags(self, x, sr=SR, top=5):
        model, fe = self.ast
        y = resample(x, sr, 16000)[:16000 * 10].astype(np.float32)
        with self.torch.no_grad():
            p = self.torch.sigmoid(model(**fe(y, sampling_rate=16000, return_tensors="pt")).logits[0]).numpy()
        idx = np.argsort(-p)[:top]
        return [(model.config.id2label[int(i)], float(p[i])) for i in idx]

    @staticmethod
    def bad_tags(tags, kind):
        bad = []
        for name, p in tags:
            if p <= 0.2:
                continue
            if kind == "music" and name.startswith("Music"):
                continue
            if kind == "voice" and name in ("Speech", "Shout", "Yell", "Grunt", "Battle cry", "Male speech, man speaking",
                                            "Female speech, woman speaking", "Screaming"):
                continue
            if name in BAD_TAGS or (kind != "music" and "music" in name.lower()):
                bad.append(f"{name} {p:.2f}")
        return bad

    def score(self, x, kind, text_e, ref_e, ref_fp, ref_clip=None, sr=SR, emb=None, source_floor_db=None):
        """Everything the acceptance rule needs for one candidate clip."""
        e = emb if emb is not None else self.audio_emb([x], sr)[0]
        text = float(e @ text_e)
        ref = float(e @ ref_e)
        fp = fp_distance(fingerprint(x, sr), ref_fp)
        tg = self.tags(x, sr)
        w = (self.cfg or {}).get("weights", {"text": 1.0, "ref": 1.0, "fp": 0.15})
        total = w["text"] * text + w["ref"] * ref - w["fp"] * fp
        return {"text": text, "ref": ref, "fp": fp, "tags": tg, "bad_tags": self.bad_tags(tg, kind),
                "gates": gates(x, kind, ref_clip, sr, source_floor_db), "total": total}


def descriptions():
    """Event -> the written description of what it should sound like (docs/elevenlabs_audio_prompts.csv)."""
    import csv
    out = {}
    with open(os.path.join(ROOT, "docs/elevenlabs_audio_prompts.csv")) as fh:
        for r in csv.DictReader(fh):
            p = r["prompt"].split(" Anime fighting game sound effect")[0]
            out[r["sound"]] = p
    return out
