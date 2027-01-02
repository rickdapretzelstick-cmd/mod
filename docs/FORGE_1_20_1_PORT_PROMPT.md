# Prompt: port the JJK mod to Forge 1.20.1 (the easy way)

Paste this to a Claude Code session working in this repo. Read `CLAUDE.md` first; every rule there still applies.

---

## Goal

Ship the JJK mod (today: Fabric, Minecraft 26.3, Java 25, Mojang mappings) so it runs on **Forge 1.20.1**, with the
least new code and without slowing down the main 26.3 line.

## The strategy (in this order — stop as soon as a step is good enough)

The hard part is not Fabric → Forge. It is **26.3 → 1.20.1**: three years of Minecraft API changes. So:

1. **Backport to Fabric 1.20.1** on its own branch. Same loader, same Fabric API concepts, same Mojang mappings: the
   cheapest version move there is.
2. **Run that Fabric 1.20.1 jar on Forge 1.20.1 with Sinytra Connector** (+ Forgified Fabric API). Connector is a
   compatibility layer that loads Fabric 1.20.1 mods on Forge 1.20.1 (it recommends Forge 47.1.3+); Forgified Fabric API
   replaces Fabric API there. If the mod plays correctly this way, **the Forge port is done** with zero Forge code:
   publish the Fabric 1.20.1 jar and tell Forge players to install Connector + Forgified Fabric API.
3. **Only if Connector can't run it well** (a mixin it can't remap, a Forge-only conflict), make a native Forge jar:
   move the 1.20.1 code into the MultiLoader Template layout (`common` + `fabric` + `forge` subprojects, Mojang mappings
   in common) and implement the few loader-specific seams (registration, networking, events, keybinds, HUD, gametests)
   per loader. Architectury API is an alternative if hand-written seams get large.

## Ground rules

- The **26.3 Fabric mod stays the main line** on `claude/minecraft-mod-testing-mo7vla`. The port lives on its own
  branch, `claude/port-1.20.1-<short-id>`, and never pushes to the shared branch.
- Port **gameplay, assets and feel 1:1**. Don't redesign while porting; note anything that can't be matched.
- Keep the port's commits small and say what was verified (compiled? gametests? launched in a client?).
- The port's jars go in `release/1.20.1/` (Fabric) and, only if step 3 happens, `release/1.20.1-forge/`. Never touch
  `release/jujutsu-<version>.jar` or `release/no-miwa/` from the port branch.
- **Verify every version number below against the official pages before using it** (Fabric's develop page, Forge's
  downloads page, the Connector / Forgified Fabric API release pages). The ones here are starting points, not facts.

## Phase 0 — make the backport mechanical (optional)

**Status: skipped in the first port session.** Most of these seams are a straight find-and-replace on the port branch,
and the parts that differ most (rendering, payloads, gametests) can't be shimmed, so the port went straight to Phase 1.
Worth doing later only if the 26.3 line keeps changing and changes need porting across regularly.

If it is done, do it on the main line, with the build green after each commit:

Add a small `dev.rick.jjk.compat` package and route the version-sensitive calls through it, so the 1.20.1 branch only
rewrites that package instead of hundreds of call sites:

| Seam | 26.3 call sites today (approx.) | 1.20.1 implementation later |
|---|---|---|
| `Ids.of(path)` | `Identifier` in ~27 files | `new ResourceLocation(ns, path)` |
| `Dmg.hurt(target, source, amount)` | `hurtServer` in ~11 files | `target.hurt(source, amount)` |
| `Heights.min(level)` / `max(level)` | `getMinY/getMaxY` in ~5 files | `getMinBuildHeight()` / `getMaxBuildHeight() - 1` |
| `Rules.mobGriefing(level)` | `getGameRules().get(...)` in ~2 files | `getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)` |
| `Net.send(player, payload)` / `Net.toTrackers(...)` | payload sends in ~35 files | 1.20.1 packet sending (see Phase 2) |

Rendering and gametests are too different to shim; they get ported directly (Phases 3 and 5).

## Phase 1 — the 1.20.1 Fabric project

- New branch from the main line (first port session: `claude/port-1.20.1-k7x2`, checked out as a separate worktree so
  the 26.3 checkout is never touched).
- Build setup used: the classic remapping Loom plugin (`id 'fabric-loom' version '1.18.2'`) with
  `mappings loom.officialMojangMappings()`, Fabric Loader 0.16.x, **Fabric API `0.92.2+1.20.1`** (the version Forgified
  Fabric API tracks, so nothing used is missing under Connector), a Java 17 toolchain. If Maven Central answers 429
  (rate limited), a machine-local Gradle init script pointing at Google's Maven Central mirror
  (`https://maven-central.storage-download.googleapis.com/maven2/`) gets around it; don't commit that.
- Toolchain: **Java 17**, Fabric Loader + **Fabric API 0.92.x for 1.20.1**, a Loom version that supports 1.20.1,
  `mappings loom.officialMojangMappings()` (Parchment optional for parameter names).
- `fabric.mod.json`: `"minecraft": "~1.20.1"`, `"java": ">=17"`.
- Java 25 → 17: replace anything newer than 17 (`List.getFirst()/getLast()` on non-deques → `get(0)` / `get(size-1)`,
  unnamed `_` variables, `SequencedCollection` methods, newer `String`/`Stream` APIs). Let the compiler find them.
- Get it to **compile with gameplay stubbed where needed**, then un-stub system by system.

## Phase 2 — server and gameplay (the bulk, mostly mechanical)

- **Networking (~35 payloads):** 1.20.1 predates `CustomPacketPayload` / `StreamCodec`. Use Fabric API's 1.20.1
  `FabricPacket` + `PacketType` (closest to the payload records the mod already has), or plain channels with
  `FriendlyByteBuf`. Keep each payload's fields and order identical.
- **Entity / combat APIs:** `hurtServer` → `hurt`; damage types via `DamageSource` + the 1.20.1 damage-type registry
  (data-driven damage types exist since 1.19.4, so `ModDamageTypes` ports closely); teleport signatures; status effects.
- **Saved data / attachments (~7 files using Fabric attachments, ~5 using `ValueInput/ValueOutput`):** use the plain
  NBT `CompoundTag` save/load of 1.20.1. If Fabric's data-attachment API isn't available for 1.20.1 in the Fabric API
  version used, store per-entity state with a small mixin adding NBT read/write, or Cardinal Components API.
- **World restoration / destruction:** `setBlock` flags and `BlockState.updateNeighbourShapes` exist in 1.20.1 under
  the same names; `Block.UPDATE_*` constants too. `LevelChunkSection.hasOnlyAir()` exists. Port as is, then check.
- **Registries, sounds, items, entities:** 1.20.1 `Registry.register(BuiltInRegistries.X, ...)`; `sounds.json` and all
  `.ogg` files carry over unchanged.
- **Config:** unchanged (it's our own JSON).
- **Mixins (~36):** re-target each one; many method names/descriptors differ. Delete any whose purpose 1.20.1 doesn't
  need, and note it.

## Phase 3 — client (the hardest part: rendering)

26.3 renders through `SubmitNodeCollector` and entity **render states** (~30 files: `BladeTrail`, `Flashes`, `Glow`,
`YutaGearLayer`, the FX classes, HUD bits). 1.20.1 has neither:

- Render layers become `RenderLayer.render(PoseStack, MultiBufferSource, int light, T entity, ...)`, reading the entity
  directly instead of a render state. Data the mod stashes in render states (`PoseKeys.VISUAL` flags etc.) is read from
  the entity at render time instead.
- World FX (`Flashes`, `BladeTrail`, beams, rings) draw in `WorldRenderEvents.AFTER_TRANSLUCENT` / `LAST` with a
  `VertexConsumer` from the buffer source; port `Glow.sweep` / `ribbon` / `submit` to that.
- The animation system (`client/anim`: clips, rig, `AnimPlayer`, `HandPos`) is our own math on `ModelPart` rotations
  and ports nearly unchanged; only the model-posing hook (mixin into the player model's `setupAnim`) needs re-targeting.
- HUD: `HudRenderCallback` + `GuiGraphics` exist in 1.20.1.
- Keybinds, screens, particles, sounds: straightforward.

Port one character end to end first (Gojo: Blue / Red / Hollow Purple, the domain, the HUD) to settle every pattern,
then the rest follow the same moves.

## Phase 4 — Forge

1. Build the Fabric 1.20.1 jar. Make a Forge 1.20.1 instance (Forge 47.x) with **Sinytra Connector** and
   **Forgified Fabric API** (the 1.20.1 builds of both) and the jar in `mods/`.
2. Play the checklist below. Read the log for Connector warnings (mixin remap failures, missing Fabric API modules).
3. Fix what's fixable in the Fabric code (usually: avoid a Fabric API module Forgified Fabric API lacks, or a mixin
   target Forge patches). If it all plays: done — release the Fabric 1.20.1 jar as the Forge build too, with install
   notes.
4. Only if that fails: MultiLoader Template (native Forge jar). Loader seams to write: registration (DeferredRegister),
   networking (SimpleChannel), events (Forge event bus), keybinds (RegisterKeyMappingsEvent), HUD (RenderGuiOverlay),
   render hooks (RenderLevelStageEvent), gametests (Forge's `@GameTestHolder`).

## Phase 4b — audio for the Forge build (the user's requirement)

When the port reaches Forge, **all of the mod's audio is to be transformed into Minecraft sounds**. Before doing it,
confirm with the user which they mean: (a) every custom sound replaced by Minecraft's own vanilla sound events (no
custom audio shipped at all), or (b) the mod's sounds remade/converted to fit Minecraft's own sound style and format.
Tools to start from: `docs/ELEVENLABS_AUDIO_PROMPTS.md` (every sound, what it accompanies in game), the existing "clean"
build (`./gradlew cleanJar`, `src/clean/resources`: every JJS sound already replaced by an original one), and
`ModSounds.NAMES` / `sounds.json` (a `sounds.json` entry can point at vanilla sound files, e.g. `"minecraft:entity/..."`).

## Phase 5 — tests

- The 26.3 gametests use the new environment-based API; 1.20.1 uses the old `@GameTest(template = ...)` form with
  structure templates. Port the server gametests that protect gameplay (combat, each character's kit, destruction and
  restoration, the air lock, hold-M1 chains) — not the client screenshot tests.
- Green bar for the port: it compiles, the ported gametests pass, and the checklist below plays in a real client.

## Playtest checklist (each in Fabric 1.20.1, then Forge 1.20.1 + Connector)

- Every character selectable; every move of each kit; Awakenings and domains open, clash, and end.
- M1s: hold-to-chain, no heavy; air lock (both airborne), downslam; destruction carves and restores.
- Animations play (no T-pose), FX draw, sounds play, HUD shows; no log spam; multiplayer with two clients.

## Done means

A tagged commit on the port branch, the jar(s) in `release/1.20.1/` (and `release/1.20.1-forge/` only if Phase 4 step 4
was needed), a short `docs/PORT_1.20.1_NOTES.md` listing anything that couldn't be matched 1:1, and install notes for
Forge players (Forge 47.x + Sinytra Connector + Forgified Fabric API + the jar).

---

### References (check for current versions)

- Sinytra Connector — <https://github.com/Sinytra/Connector> · <https://modrinth.com/mod/connector>
- Forgified Fabric API (1.20.1 builds) — <https://modrinth.com/mod/forgified-fabric-api> ·
  <https://curseforge.com/minecraft/mc-mods/forgified-fabric-api>
- MultiLoader Template — <https://github.com/jaredlll08/MultiLoader-Template>
- Architectury API — <https://docs.architectury.dev/api/>
- Parchment mappings — <https://parchmentmc.org/docs/getting-started>
