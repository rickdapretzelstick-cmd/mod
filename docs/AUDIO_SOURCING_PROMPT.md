# Prompt: replace every sound with good, free, legally clean audio (no owner input needed)

Paste everything below the line into a Claude Code session on this repo.

---

You are replacing the audio of the JJK Fabric mod (this repo) so it can be published on CurseForge without any rights
problems, and so it sounds good. **Work end to end without the owner.** Don't ask them for accounts, keys, scores or
decisions; every choice below is already made. Read `CLAUDE.md` first and follow it (branches, never force-push,
`sounds.json` and `ModSounds.java` edited surgically, generated assets come from scripts in `tools/`).

## Why this is needed

- The main jar's sounds are built by `tools/roblox_sounds.py` from **Jujutsu Shenanigans' Roblox audio**. We can't
  publish them; every one must go.
- The "clean" jar's replacements (`tools/gen_clean_sounds.py`) are synthesised. They are legal but sound bad.
- Sounds built from CC0 recordings (`tools/sfx_library.py`, used by `gen_miwa_sounds.py`, `gen_impact_sounds.py` and
  `gen_domain_sounds.py`) are the model to follow.
- **No AI-generated audio**, for effects, music or voices.

  This bans models that *make* sound. Analysis models that only *score* existing recordings are allowed: the judge
  below uses them.

## Hard rule 1: only these sources (all downloadable without an account)

| Source | Licence | Notes |
|---|---|---|
| **Sonniss GDC Game Audio Bundles**, every year (sonniss.com/gameaudiogdc) | Sonniss royalty-free licence | The main pool: professional recordings of impacts, whooshes, metal, fire, electricity, magic, debris, explosions. Use only inside the mod. Never commit or ship the raw library. Read the licence file in each bundle and quote the clause that allows use in a game or mod in the ledger. If a bundle's licence doesn't clearly allow it, don't use that bundle. |
| **Kenney** (kenney.nl), all audio packs, including the Voiceover packs | CC0 | Direct zips. UI, ticks, light impacts, CC0 vocal shouts and grunts. |
| **OpenGameArt** (opengameart.org), CC0 items only | CC0 | Already used: Still North Media's medieval weapon set, artisticdude, qubodup, Independent nu ljudbank. |
| **Wikimedia Commons** audio, CC0 or public domain only | CC0 / PD | Check the file page's licence box. |
| **FreePD** (freepd.com), music | Public domain | For the 10 music slots. |
| **incompetech** (Kevin MacLeod), music | CC BY 4.0 | Allowed: the generated credits file carries the credit. |

**Always rejected:**
- CC BY-NC: CurseForge pays creators, so count it as commercial.
- CC BY-ND, CC BY-SA, Sampling+.
- BBC Sound Effects, Zapsplat, Pixabay, Mixkit.
- Anything from YouTube, Roblox, any game, anime or film, including "no copyright" uploads.
- Any sound with no licence or an unclear one.
- Any upload whose description suggests it was ripped.
- Freesound: skipped, because its full-quality downloads need the owner's account.

## Hard rule 2: a ledger entry for every file, enforced by the build

- `tools/audio_sources.json`: one entry per recording used, with:
  - source URL;
  - author or publisher;
  - licence, plus a URL to the licence text (the quoted clause, for Sonniss);
  - date downloaded;
  - original filename and SHA-256 of the original;
  - which of our `.ogg` files use it, and the processing applied.
- `docs/AUDIO_CREDITS.md` is generated from it.
- `tools/check_audio_ledger.py` runs in `./gradlew check`. It fails on any of these:
  - an `.ogg` not built from ledger entries;
  - a licence that isn't on the allow-list;
  - anything still from `roblox_sounds.py`.
- Raw libraries go in a cache outside the repo (as `JJK_SFX_CACHE` does), never in git.
- A generator script in `tools/` builds every `.ogg` from the cache: trims, layers, EQ, pitch, gain, fades. Never
  hand-edit outputs.

## Hard rule 3: an automatic judge, proven before it's trusted

You can't hear, and the owner won't score. So "good" is decided by a judge with three parts, and the judge itself must
pass a calibration test before it may accept anything.

### Part A: measured gates (`tools/check_audio_quality.py`; failing any one rejects the sound)

Source files:
- 44.1 kHz or higher, 16-bit or higher, lossless (WAV/FLAC/AIFF).
- Lossy sources below 256 kbps are rejected.

Every output `.ogg`:
- **No clipping:** peak ≤ −1 dBFS; no run of ≥ 3 full-scale samples in the source.
- **Clean:** noise floor in silent parts below −60 dBFS. No mains-hum peaks (50/60/100/120 Hz more than 15 dB above
  their neighbours). First and last 2 ms faded, and no single-sample jumps bigger than 0.5.
- **Tight timing:** ≤ 10 ms of silence before the attack for hits, swings and cuts (≤ 30 ms otherwise). The tail
  reaches −60 dB before the file ends.
- **Length window by kind:**

  | Kind | Length |
  |---|---|
  | Light hit | 0.15–0.5 s |
  | Heavy hit | 0.4–1.2 s |
  | Swing | 0.15–0.6 s |
  | Blade cut | 0.2–0.8 s |
  | Explosion | 1–3 s |
  | Charge | the move's wind-up length, read from the code |

  Loops must be seamless: the RMS jump across the seam is < 1 dB.
- **Loudness:** within ±2 LU of its kind's target. Heavy hits louder than light ones. Nothing louder than a vanilla
  explosion.
- **Weight:** every heavy impact, slam and explosion has at least 25% of its energy below 250 Hz. Light hits and swings
  have at most 35%.
- **Dry:** hits, swings and cuts fall −40 dB within 0.4 s after the peak.
- **Output format:** OGG Vorbis, mono, 44.1 kHz, quality 6.

### Part B: does it sound like the right thing? (open analysis models, run locally)

- **CLAP** (LAION `larger_clap_general`, or the newest open LAION CLAP) gives two scores:
  - **text match:** cosine similarity between the candidate and the move's description. Take the descriptions from
    `docs/ELEVENLABS_AUDIO_PROMPTS.md`; they're just text describing each move.
  - **reference match:** cosine similarity between the candidate and the move's **current JJS sound**.

  The JJS sound is used only as a private measuring stick. It is never shipped, published or put in any output. It's
  the best description we have of what the move should feel like.
- **PANNs** (AudioSet tagger, `Cnn14`): top tags.
  - Reject a combat sound if any of these top-5 tags has probability above 0.2: Speech, Music, Animal, Vehicle, Door,
    Telephone, Bird, Dog, Laughter, Applause.
  - Exception: a voice line may be tagged Shout/Grunt/Yell. Music slots must be tagged Music.
  - Note the expected tags per kind (Punch/Thump/Whack, Whoosh, Sword/Clang/Clink, Explosion/Boom, Electricity/Zap…)
    in the ledger.
- **Fingerprint match** (the spectral-band, envelope, length and attack comparison in `tools/vanilla_sounds_1201.py`
  on branch `claude/port-1.20.1-k7x2`): distance from the candidate to the JJS reference, after the best pitch shift.

### Part C: calibration (run once, before any sound is accepted; repeat after any change to the judge)

1. **Build a test set:** for 40 events across every kind, collect:
   - the **JJS sound**: known right for the move;
   - the **clean-jar synthesised sound**: known weak;
   - a **wrong-kind sound**: the JJS sound of a different kind (a door for a punch, a chime for an explosion);
   - a **mangled sound**: the JJS sound with clipping, 150 ms of leading silence, a hard-cut tail or added room reverb.
2. **Required result:** the full judge must rank them JJS > synthesised > wrong-kind on at least 90% of events. Part A
   must reject 100% of the mangled sounds.
3. **If it falls short,** tune the weights and thresholds until it passes. Write the final numbers into
   `tools/audio_judge.json` and the calibration report into `docs/AUDIO_JUDGE_CALIBRATION.md`. No sound may be
   accepted by a judge that hasn't passed.

### Acceptance rule (applied by the judge, no exceptions)

A candidate is accepted only if it passes every gate in Part A and Part B, and:

- **text match** ≥ 90% of what the JJS sound scores against the same description;
- **reference match** ≥ the threshold calibration found, and higher than the synthesised sound's reference match;
- **overall judge score** higher than both the synthesised sound and the best vanilla-sound mapping, by the margin
  calibration found to be meaningful.

How candidates are searched:
- Try at least 8 candidate builds per event, from different source recordings, layer combinations and pitches.
- Keep the best that passes.
- If none passes, the event keeps its current clean-jar sound and goes on a **"not yet good enough"** list in the
  report. Never lower a threshold to let a sound through.

## In-game proof (automatic)

1. Under Xvfb, start PulseAudio with a null sink (`pulseaudio -D; pactl load-module module-null-sink sink_name=rec`) so
   the game has an audio device.
2. Record each move with `ffmpeg -f x11grab … -f pulse -i rec.monitor`.
3. Check by measurement:
   - the sound's onset is within 50 ms of the visual hit (the hit frame from the game log or a flash in the frames);
   - nothing clips in the final mix;
   - a move's sounds don't bury each other: each layer's onset stays visible as a peak in the mix.
4. Save the clips in the scratchpad and list them in the report. Never commit `*.mp4` or `*.m4a`.

## Choices already made (don't ask)

- **Voice lines:** use CC0 vocal efforts (shouts, grunts, battle cries) from Kenney's voiceover packs and other CC0
  sources, with one consistent voice per character. If no CC0 voice fits a character, the line becomes a non-vocal
  sting (impact, whoosh and shimmer) built to the same timing. No words are spoken.
- **Music (10 slots):** FreePD or OpenGameArt CC0 first, incompetech (with credit) second. Pick by tempo, key/mood and
  energy to fit each slot. The judge's CLAP text match against the slot description decides between the top 3. Loop
  points are cut on a bar line, with the seam check from Part A.
- **Event and file names stay the same,** so the mod's code doesn't change. If a new sound's length differs, check the
  move's timing in code still lines up.

## Order of work

1. **Audit:** `docs/AUDIO_AUDIT.md` lists all 328 events and 389 files with their current provenance:
   - JJS/Roblox, from `roblox_sounds.py`;
   - synthesised, from `gen_clean_sounds.py` and the `gen_*` scripts;
   - CC0 library, from `sfx_library.py`;
   - unknown.

   JJS and unknown must be replaced. Synthesised is replaced wherever a recording wins under the judge.
2. **Tools before sounds:**
   1. Write the ledger, the ledger check, Part A and the judge.
   2. Run calibration until it passes.
   3. Run the ledger check on the current files; it must fail on the JJS ones.
3. **Network and disk:** downloads need `sonniss.com` (and its download host), `kenney.nl`, `opengameart.org`,
   `upload.wikimedia.org`, `commons.wikimedia.org`, `freepd.com`, `incompetech.com`, plus `huggingface.co` and its CDN
   for the CLAP and PANNs weights.
   - If blocked, add the hosts with the environment tools.
   - The Sonniss bundles are tens of GB. Fetch publisher archives one at a time, index them (name, length, tags, CLAP
     embedding) into the cache, delete what isn't needed, and watch the disk allowance.
4. **Batches,** most-heard first:
   1. shared combat;
   2. Yuji;
   3. Miwa;
   4. Gojo;
   5. Sukuna;
   6. Yuta and Rika;
   7. Hakari;
   8. Ryu;
   9. domains;
   10. music;
   11. voices.

   For each batch: index candidates, build, judge, record in game, run `./gradlew build` (all gametests plus both audio
   checks), commit with the judge's numbers in the message.
5. **Finish:**
   - when no JJS sound is left, retire `roblox_sounds.py` from the build and the clean jar;
   - rebuild `release/jujutsu-<version>.jar` from a green head;
   - update `release/1.20.1`'s sounds the same way on the port branch, replacing the vanilla mapping wherever a recorded
     sound passed.
6. **Report:**
   - per batch: what was replaced, every source and licence, each event's judge scores against JJS, synthesised and
     vanilla, and the "not yet good enough" list with why;
   - a before/after MP3 per batch in the scratchpad, so anyone can listen later. Nobody has to listen for the work to
     continue.
