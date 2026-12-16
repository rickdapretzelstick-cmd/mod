#!/usr/bin/env python3
"""1.20.1 port: every jjk sound event played with vanilla Minecraft sounds, at the pitch the original sat at.

For each original clip (read from the 26.3 branch, where they live) this finds the vanilla 1.20.1 sound that sounds
most like it and the pitch that puts it where the original was:
  * spectrum: 96 log-spaced bands (12 per octave, 40 Hz..10 kHz). Pitching a clip by p slides its spectrum along by
    12*log2(p) bands, so the band shapes are compared at every shift from -12 to +12 semitones (Minecraft's 0.5..2.0)
    and the best shift is the pitch;
  * time: length, attack and the loudness envelope, scaled by the pitch (a clip played at 2.0 lasts half as long);
  * noisiness (spectral flatness).
Each event's name picks the pool searched (music from music/records, voices from illager/warden-like voices, hums
and ambiences from sustained sounds, everything else from combat-worthy sounds: no farm animals, no player grunts).
Within one event the variants get different files, and a file already used elsewhere is mildly penalised, so the
mod doesn't collapse onto a handful of favourites.

Writes src/main/resources/assets/jjk/sounds.json (events keep their subtitles) and docs/VANILLA_SOUNDS_1201.md.

  python3 tools/vanilla_sounds_1201.py [--ref origin/claude/minecraft-mod-testing-mo7vla] [--assets ~/.gradle/caches/fabric-loom/assets]
"""
import argparse
import hashlib
import json
import os
import re
import subprocess
import sys

import numpy as np

SR = 22050
HOP = 256
BANDS = 96
F0 = 40.0
MAX_SHIFT = 12
CACHE_VERSION = 3

# Families of vanilla sounds that make sense for a kind of move. An event searches the union of its families, and the
# acoustic match picks the clip and the pitch inside them, so a cut always sounds like metal and air, never a sheep.
F = {
    "whoosh": r"^(entity/player/attack/(sweep|weak)|item/trident/(throw|riptide)|random/bow\d|mob/phantom/(swoop|flap)|"
              r"mob/enderdragon/wings|entity/witch/throw|mob/blaze/breathe|entity/bobber/castfast|item/crossbow/shoot|"
              r"entity/endereye/endereye_launch|mob/irongolem/throw)",
    "blade": r"^(item/trident/(hit|pierce|return)|item/axe/(strip|scrape)|item/armor/equip_(iron|chain|netherite)|"
             r"block/chain/(break|step)|item/crossbow/loading_(start|end)|item/shield/block|enchant/thorns/hit|"
             r"random/anvil_land|ui/stonecutter/cut|block/grindstone|block/smithing_table|item/spyglass/(use|stop)|"
             r"entity/player/attack/sweep|random/bowhit|entity/shulker_bullet/hit|entity/itemframe/rotate_item)",
    "sheath": r"^(item/armor/equip_(iron|chain|netherite|gold|diamond)|block/chain/step|item/crossbow/loading_end|"
              r"block/iron_trapdoor/close|item/spyglass/stop|random/click\d|block/lodestone/lock|item/book/close_put)",
    "punch": r"^(entity/player/attack/(strong|knockback|crit)|mob/irongolem/(hit|damage)|mob/ravager/(bite|stun)|"
             r"mob/hoglin/attack|mob/warden/attack_impact|item/shield/block|mob/zombie/(wood|metal)\d|"
             r"entity/armorstand/hit|block/(basalt|deepslate|bone_block|netherite)/(break|step)|damage/fallsmall|"
             r"mob/phantom/bite|random/successful_hit|entity/rabbit/attack)",
    "slam": r"^(random/explode|mob/warden/(sonic_boom|attack_impact|dig|emerge)|mob/ravager/(stun|step)|damage/fallbig|"
            r"mob/irongolem/(hit|death)|random/anvil_(land|break)|mob/zombie/woodbreak|fireworks/(blast|largeblast)|"
            r"block/(ancient_debris|deepslate|basalt|netherite)/break|block/pointed_dripstone/land|"
            r"item/trident/ground_impact|block/respawn_anchor/deplete|ambient/nether/basalt_deltas/(plode|debris)|"
            r"liquid/heavy_splash)",
    "boom": r"^(random/explode|fireworks/(largeblast|blast)|mob/warden/sonic_boom|item/trident/thunder|"
            r"ambient/weather/thunder|mob/wither/(shoot|spawn|death)|mob/enderdragon/(end|growl|hit)|"
            r"block/respawn_anchor/deplete|mob/ghast/fireball|mob/blaze/death|random/anvil_break)",
    "charge": r"^(block/beacon/(activate|power)|block/respawn_anchor/(charge|set_spawn)|block/conduit/(activate|short)|"
              r"item/trident/riptide|item/crossbow/(loading_(start|middle)|quick_charge)|mob/evocation_illager/prepare|"
              r"mob/illusion_illager/prepare|mob/warden/sonic_charge|block/amethyst/(resonate|shimmer)|portal/trigger|"
              r"mob/vex/charge|mob/ghast/charge|block/end_portal/eyeplace|random/fuse|item/totem/use_totem|"
              r"mob/guardian/attack_loop|enchant/soulspeed)",
    "beam": r"^(mob/warden/sonic_(boom|charge)|mob/ghast/fireball|mob/blaze/(breathe|hit)|mob/evocation_illager/(cast|fangs)|"
            r"fireworks/(launch|largeblast)|item/trident/(thunder|riptide)|random/fizz|mob/guardian/attack_loop|"
            r"mob/wither/shoot|entity/shulker/shoot|mob/enderdragon/growl|block/conduit/attack|"
            r"entity/endereye/endereye_launch|block/beacon/activate)",
    "blink": r"^(mob/endermen/portal|entity/shulker/(open|close)|mob/phantom/swoop|item/trident/riptide|"
             r"entity/player/attack/sweep|mob/enderdragon/wings|mob/illusion_illager/mirror_move|portal/trigger|"
             r"item/chorus_fruit/teleport|mob/vex/charge|enchant/soulspeed|mob/blaze/breathe)",
    "domain": r"^(block/end_portal/endportal|block/beacon/(activate|deactivate|power)|block/respawn_anchor/|"
              r"block/conduit/(activate|deactivate|ambient)|mob/warden/(emerge|dig|roar|heartbeat)|mob/guardian/curse|"
              r"mob/wither/spawn|portal/(travel|trigger)|block/sculk_shrieker/shriek|ambient/nether/|"
              r"mob/enderdragon/(end|growl)|event/raid/raidhorn|item/goat_horn/call|ui/toast/challenge_complete|"
              r"block/bell/(bell_use|resonate)|mob/elder_guardian|block/amethyst/resonate)",
    "loop": r"^(block/beacon/ambient|block/conduit/ambient|portal/portal|block/respawn_anchor/ambient|"
            r"ambient/nether/[a-z_]+/(ambience|mood|active)|ambient/underwater/underwater_ambience|item/elytra/elytra_loop|"
            r"mob/guardian/attack_loop|mob/warden/(heartbeat|ambient|listening)|liquid/lava\d|ambient/weather/rain|"
            r"mob/blaze/breathe|block/amethyst/resonate|mob/endermen/(stare|idle))",
    "glass": r"^(random/glass|block/amethyst(_cluster)?/break|block/amethyst/(place|shimmer)|fireworks/twinkle)",
    "chime": r"^(note/(bell|pling|icechime|chime|harp|bit|iron_xylophone|xylobone|cow_bell|flute|guitar|banjo)|"
             r"random/(orb|levelup)|block/amethyst/(shimmer|resonate)|block/bell/|ui/toast/(in|out|challenge_complete)|"
             r"block/beacon/power|item/totem/use_totem|entity/experience_orb)",
    "tick": r"^(note/(hat|snare|bd|bass|bassattack|basedrum|xylobone|bit)|random/(click|wood_click|click_stereo)|"
            r"ui/(button|loom/select_pattern|cartography_table)|block/lodestone/lock|tile/piston/(in|out)|"
            r"block/(iron_trapdoor|iron_door)/)",
    "door": r"^(block/iron_door/|block/iron_trapdoor/|random/door_(open|close)|tile/piston/(in|out)|"
            r"block/(chain|copper|netherite)/(break|step)|random/anvil_land|mob/zombie/(wood|metal)\d)",
    "grab": r"^(item/armor/equip_(leather|chain|generic)|item/bundle/(insert|remove_one)|mob/phantom/bite|"
            r"mob/ravager/bite|mob/hoglin/attack|item/shield/block|entity/leashknot/place|item/crossbow/loading_end|"
            r"entity/player/attack/weak|block/chain/step|entity/fish/flop)",
    "fall": r"^(damage/fall(big|small)|block/(deepslate|basalt|bone_block)/(step|break)|step/(stone|gravel|wood)|"
            r"entity/armorstand/break|mob/ravager/step|mob/irongolem/walk)",
    "step": r"^(step/(cloth|wool|snow|stone|gravel|sand|wood)|block/(powder_snow|deepslate|basalt|netherite|copper)/step|"
            r"entity/player/attack/weak|mob/phantom/flap|enchant/soulspeed|liquid/swim)",
    "heal": r"^(random/levelup|item/totem/use_totem|block/beacon/power|block/respawn_anchor/(charge|set_spawn)|"
            r"block/amethyst/(resonate|shimmer)|block/conduit/activate|note/(pling|bell|icechime)|"
            r"ui/toast/challenge_complete|random/orb)",
    "cloth": r"^(item/armor/equip_(leather|generic|elytra)|step/cloth|dig/cloth|item/bundle/|entity/player/attack/weak|"
             r"item/book/(open_flip|close_put)|entity/leashknot)",
    "wind": r"^(item/elytra/elytra_loop|mob/enderdragon/wings|mob/phantom/(swoop|flap)|item/trident/riptide|"
            r"ambient/nether/soulsand_valley/wind|ambient/weather/rain|mob/blaze/breathe|item/firecharge/use|"
            r"portal/trigger|entity/player/attack/sweep)",
    "voice": r"^mob/(evocation_illager/(idle|cast|prepare|celebrate|hurt)|illusion_illager/(idle|prepare|hurt)|"
             r"vindication_illager/(idle|celebrate)|pillager/(idle|celebrate)|witch/|warden/(angry|agitated|roar|"
             r"nearby|ambient|listening)|wither/(idle|hurt|spawn)|piglin_brute/(angry|idle)|ghast/(moan|scream)|"
             r"enderdragon/growl|endermen/(scream|stare|idle)|vex/(idle|charge))",
    "music": r"^(music/(game|menu|creative|nether|end)|records/)",
}

# Event (or clip) name -> families, first match wins. Several characters share move words, so the order matters.
RULES = [
    (r"_music$|jingle", "music"),
    (r"_voice$|^speech_|^wcs_line|rika_voice", "voice"),
    (r"_ambient$|_hum$|_hold$|_idle$|infinity_ripple|breathe|purple_travel|domain_surehit", "loop domain"),
    (r"domain|expand|^awaken|sukuna_awaken|shrine_(expand|ring|ready|splash)|idg_sealed|true_love_(start|ring)|"
     r"unlimited_purple_start|zero_two_open|ryu_ult_start|aml_start", "domain charge"),
    (r"sheath|scabbard_(throw)|miwa_stance|manji_startup|^open_hands|^open_idle", "sheath"),
    (r"glass|aml_glass", "glass"),
    (r"jackpot|lucky|gamble_(riichi|signal|stop)|clash_(perfect|win)|heal|recovery|max_charge", "chime heal"),
    (r"gamble_(visual|spin|miss)|rhythm|countdown|clash_beat|clash_start|ryu_comb|ryu_hair|tlb_small", "tick chime"),
    (r"door|shutter", "door"),
    (r"teleport|vanish|appear|veilstep|blink|dodge|surge_dash|side_dash|elbow_teleport|ryu_weave|manji_dodge|"
     r"second_wind_dash|ryu_unsat_dash|_dash$", "blink whoosh"),
    (r"grab|yank|pickup|resolute_grab|awaken_grab|rushdown_grab|rika_(move|summon)", "grab"),
    (r"ragdoll|_fall$|ground_impact", "fall slam"),
    (r"wind|absorb|max_blue|blue_(cast|spawn|collapse)|infinity_(on|off)|rough_air|aml_mini_fly", "wind charge"),
    (r"explo|explode|collision|purple_(end|fire|fusion|form)|unlimited_purple|open_(fire|explode)|ripple_bomb|"
     r"outburst_explosion|fakeout_burst|tlb_power|ryu_ult_(fire|hit)|max_red|red_(amplified|max)", "boom beam"),
    (r"charge|windup|_start$|startup|compress|power$|full_charge|red_charge|heavy_charge|crushing_charge|"
     r"divergent_charge|open_clap|open_arrow|true_love_arm|no_energy|cursed_strikes_start", "charge"),
    (r"fire|beam|granite|red_|blue_|arrow|ball_throw|face_grater_throw|rika_throw|jacobs_ladder|aml_clairvoyance", "beam whoosh"),
    (r"black_flash|kokusen|divergent|bf_|crush|slam|smash|haymaker|impact|final|finish|shockwave|break|guard_break|"
     r"heavy|launch|uppercut|fever_(break|crush)|manji_(slam|crush)|rush_(slam|break)|dessert_(impact|final)|"
     r"helping_slam|dismember|overwhelm_fist|rough_impact|lucky_final", "slam punch"),
    (r"miwa_(draw|cut|line|cross|through|thrust|perfect|run|m1_draw)|dismantle|cleave|slash|severing|yuta_(swing|metal)|"
     r"aml_(run_slash|cleave|dismantle|sword)|twofold|outburst_swing|resolute_swing|wcs|ryu_after_(swing|first_hit)|"
     r"ryu_invited_swing|sword|blade|katana|cut", "blade whoosh"),
    (r"swing|throw|spin|barrage|rush$|rushdown_rush|fever_rush|zero_two_barrage|cursed_strikes_(spin|slide)|"
     r"elbow_barrage|ryu_dessert_slide|face_grater_drag", "whoosh"),
    (r"parry|block|deflect|clash_(hit|miss)", "blade punch"),
    (r"step|slide|ryu_helping_air|rika_launch|leap|boost|slowdown|surge_launch", "step whoosh"),
    (r"bite|kick|hit|fist|elbow|strike|punch|ricochet|ball_hit|scabbard_hit|zero_two_hit", "punch"),
    (r"clap|hands|comb|hair|sweet", "cloth tick"),
]
DEFAULT = "punch whoosh"


def families_for(event, clip):
    for rx, fam in RULES:
        if re.search(rx, event) or re.search(rx, clip):
            return fam.split()
    return DEFAULT.split()


# ---------- decoding and features ----------

def decode(data_or_path, limit=60.0):
    args = ["ffmpeg", "-loglevel", "error", "-t", str(limit)]
    if isinstance(data_or_path, bytes):
        args += ["-i", "pipe:0"]
    else:
        args += ["-i", data_or_path]
    args += ["-ac", "1", "-ar", str(SR), "-f", "f32le", "pipe:1"]
    out = subprocess.run(args, input=data_or_path if isinstance(data_or_path, bytes) else None,
                         capture_output=True, check=True).stdout
    return np.frombuffer(out, dtype=np.float32).astype(np.float64)


EDGES = F0 * 2 ** (np.arange(BANDS + 1) / 12.0)
FREQS = np.fft.rfftfreq(2048, 1 / SR)
BAND_OF = np.digitize(FREQS, EDGES) - 1


def features(x):
    if len(x) < 2048:
        x = np.pad(x, (0, 2048 - len(x)))
    n = 1 + (len(x) - 1024) // HOP
    idx = np.arange(1024)[None, :] + HOP * np.arange(n)[:, None]
    env = np.sqrt(np.mean(x[idx] ** 2, axis=1)) + 1e-9
    peak = env.max()
    active = np.nonzero(env > peak * 10 ** (-35 / 20))[0]
    a0, a1 = active[0], active[-1]
    dur = max((a1 - a0 + 1) * HOP / SR, 0.02)
    attack = (np.argmax(env) - a0) * HOP / SR
    loud = 20 * np.log10(np.sqrt(np.mean(env[a0:a1 + 1] ** 2)))
    # Envelope shape over the active span, 16 points, dB below the peak.
    pts = np.linspace(a0, a1, 16).astype(int)
    shape = np.clip(20 * np.log10(env[pts] / peak), -40, 0)
    # Energy-weighted average spectrum over active frames.
    win = np.hanning(2048)
    starts = np.arange(a0 * HOP, max(a0 * HOP + 1, min(len(x) - 2048, (a1 + 1) * HOP)), 512)[:400]
    spec = np.zeros(len(FREQS))
    for s in starts:
        seg = x[s:s + 2048]
        if len(seg) < 2048:
            seg = np.pad(seg, (0, 2048 - len(seg)))
        spec += np.abs(np.fft.rfft(seg * win)) ** 2
    spec += 1e-12
    bands = np.zeros(BANDS)
    for b in range(BANDS):
        m = BAND_OF == b
        if m.any():
            bands[b] = spec[m].mean()
    # Empty low bands (narrower than one FFT bin) take their neighbour's value.
    for b in range(BANDS):
        if bands[b] == 0:
            bands[b] = bands[b - 1] if b else bands[np.nonzero(bands)[0][0]]
    db = 10 * np.log10(bands / bands.max())
    db = np.clip(db, -60, 0)
    sel = (FREQS > 50) & (FREQS < 8000)
    flat = float(np.exp(np.mean(np.log(spec[sel]))) / np.mean(spec[sel]))
    return {"dur": dur, "attack": attack, "loud": loud, "shape": shape.tolist(), "bands": db.tolist(), "flat": flat}


# ---------- matching ----------

def match(t, cands, used_here, used_count, music=False):
    """Best (index, semitones, score) for target features t against the candidate arrays."""
    C = cands
    tb = np.array(t["bands"])
    best = (None, 0, 1e9)
    max_shift = 3 if music else MAX_SHIFT
    for s in range(-max_shift, max_shift + 1):
        # Pitching a candidate up by s semitones moves its band b to b+s.
        if s >= 0:
            cb, tt = C["bands"][:, :BANDS - s], tb[s:]
        else:
            cb, tt = C["bands"][:, -s:], tb[:BANDS + s]
        # Only where either has energy worth hearing.
        w = (tt > -45).astype(float) + 0.25
        spec = (np.abs(cb - tt[None, :]) * w[None, :]).sum(1) / w.sum()
        p = 2 ** (s / 12)
        dur = np.abs(np.log(t["dur"]) - np.log(C["dur"] / p))
        att = np.abs(np.log(t["attack"] + 0.01) - np.log(C["attack"] / p + 0.01))
        flat = np.abs(t["flat"] - C["flat"])
        shape = np.abs(C["shape"] - np.array(t["shape"])[None, :]).mean(1)
        score = (spec / 6.0 + 1.4 * dur + 0.5 * att + 2.0 * flat + shape / 10.0 + 0.04 * abs(s)
                 + 0.25 * np.minimum(C["used"], 4) + 5.0 * C["here"])
        i = int(np.argmin(score))
        if score[i] < best[2]:
            best = (i, s, float(score[i]))
    return best


def git_blob(ref, path):
    return subprocess.run(["git", "show", f"{ref}:{path}"], capture_output=True, check=True).stdout


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--ref", default="origin/claude/minecraft-mod-testing-mo7vla")
    ap.add_argument("--assets", default=os.path.expanduser("~/.gradle/caches/fabric-loom/assets"))
    ap.add_argument("--cache", default="build/vanilla_sound_features.json")
    a = ap.parse_args()

    src_json = json.loads(git_blob(a.ref, "src/main/resources/assets/jjk/sounds.json"))
    index = json.load(open(os.path.join(a.assets, "indexes", "1.20.1-5.json")))["objects"]
    vanilla = {k[len("minecraft/sounds/"):-4]: v["hash"] for k, v in index.items()
               if k.startswith("minecraft/sounds/") and k.endswith(".ogg")}

    cache = {}
    if os.path.exists(a.cache):
        cache = json.load(open(a.cache))
        if cache.get("version") != CACHE_VERSION:
            cache = {}
    cache["version"] = CACHE_VERSION
    vf = cache.setdefault("vanilla", {})
    tf = cache.setdefault("jjk", {})

    names = sorted(vanilla)
    for i, n in enumerate(names):
        h = vanilla[n]
        if vf.get(n, {}).get("hash") == h:
            continue
        x = decode(os.path.join(a.assets, "objects", h[:2], h))
        if len(x) == 0 or np.abs(x).max() < 1e-4:
            vf[n] = {"hash": h, "silent": True}
            continue
        vf[n] = dict(features(x), hash=h)
        if i % 200 == 0:
            print(f"vanilla {i}/{len(names)}", file=sys.stderr)

    files = sorted({(s if isinstance(s, str) else s["name"]).split(":")[1]
                    for e in src_json.values() for s in e["sounds"]})
    for f in files:
        blob = git_blob(a.ref, f"src/main/resources/assets/jjk/sounds/{f}.ogg")
        h = hashlib.sha1(blob).hexdigest()
        if tf.get(f, {}).get("hash") == h:
            continue
        tf[f] = dict(features(decode(blob)), hash=h)
    os.makedirs(os.path.dirname(a.cache), exist_ok=True)
    json.dump(cache, open(a.cache, "w"))

    pools = {}

    def pool(fams):
        key = " ".join(sorted(fams))
        if key not in pools:
            r = re.compile("|".join(F[f] for f in fams))
            sel = [n for n in names if r.search(n) and not vf[n].get("silent")]
            if len(sel) < 3:
                raise SystemExit(f"family {key} matches only {sel}")
            pools[key] = {
                "names": sel, "fams": fams,
                "bands": np.array([vf[n]["bands"] for n in sel]),
                "dur": np.array([vf[n]["dur"] for n in sel]),
                "attack": np.array([vf[n]["attack"] for n in sel]),
                "flat": np.array([vf[n]["flat"] for n in sel]),
                "shape": np.array([vf[n]["shape"] for n in sel]),
                "loud": np.array([vf[n]["loud"] for n in sel]),
            }
        return pools[key]

    for f in F:
        pool([f])
    used = {}
    out, rows = {}, []
    for event, entry in src_json.items():
        sounds, here = [], set()
        for s in entry["sounds"]:
            f = (s if isinstance(s, str) else s["name"]).split(":")[1]
            fams = families_for(event, f)
            P = pool(fams)
            pname = "+".join(fams)
            t = tf[f]
            P["used"] = np.array([used.get(n, 0) for n in P["names"]], dtype=float)
            P["here"] = np.array([n in here for n in P["names"]], dtype=float)
            i, semis, score = match(t, P, here, used, music="music" in fams)
            n = P["names"][i]
            here.add(n)
            used[n] = used.get(n, 0) + 1
            pitch = round(2 ** (semis / 12), 3)
            vol = float(np.clip(10 ** ((t["loud"] - P["loud"][i]) / 20), 0.3, 1.0))
            item = {"name": f"minecraft:{n}"}
            if pitch != 1.0:
                item["pitch"] = pitch
            if vol < 0.995:
                item["volume"] = round(vol, 2)
            if "music" in fams:
                item["stream"] = True
            sounds.append(item)
            rows.append((event, f, n, pitch, round(vol, 2), pname, score))
        new = {"sounds": sounds}
        if "subtitle" in entry:
            new["subtitle"] = entry["subtitle"]
        out[event] = new

    with open("src/main/resources/assets/jjk/sounds.json", "w") as fh:
        json.dump(out, fh, indent=2)
        fh.write("\n")
    with open("docs/VANILLA_SOUNDS_1201.md", "w") as fh:
        fh.write("# 1.20.1 port: vanilla sounds\n\n"
                 "Generated by `tools/vanilla_sounds_1201.py`; do not edit by hand. Every jjk sound event plays a vanilla "
                 "Minecraft 1.20.1 sound, at the pitch that puts it where the original clip sat.\n\n"
                 "| Event | Original clip | Vanilla sound | Pitch | Volume | Families |\n|---|---|---|---|---|---|\n")
        for e, f, n, p, v, pn, sc in rows:
            fh.write(f"| `{e}` | `{f}` | `{n}` | {p} | {v} | {pn} |\n")
    print(f"{len(out)} events, {len(rows)} clips, {len(used)} distinct vanilla sounds", file=sys.stderr)


if __name__ == "__main__":
    main()
