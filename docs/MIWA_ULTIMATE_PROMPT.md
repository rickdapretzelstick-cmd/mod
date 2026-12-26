# Prompt: Miwa's ultimate, Absolute Batto Circle, and her kit off cursed energy

Paste this into a Claude Code session on this repo (branch `claude/minecraft-mod-testing-mo7vla`). It runs without the
owner. Read `CLAUDE.md` first and follow it. The design below was agreed with the owner; build it, don't redesign it.
Every number is a starting value and lives in `JJKConfig.Miwa`.

> **Replaced:** the stored cuts, the release and the walk-down draw below are gone. The ultimate is now **Never Again**; see
> `docs/MIWA_MOVESET.md`. Part 1 (no cursed energy), the mirror and the return still hold.

---

## The idea in one line

"You can't hit me right now, and if you try I hit you hard in a few seconds." No transformation: she is never awakened.

## Part 1: no cursed energy

- Miwa's moves run on cooldowns only. No costs, no drain, no energy bar on her HUD. Other characters keep energy.
- **Batto Circle** lasts 160 ticks (8 s), then its cooldown.
- It is still her Simple Domain. Inside an enemy domain that is active, holding it up costs something else:
  - **Part-filled Awakening meter:** it drains (a full bar would last about 6 s) and the circle's timer stands still.
    She gains no meter while it drains.
  - **Empty meter:** the timer burns 3x as fast.
  - **Full meter:** never touched; it is saved for G. The timer burns 3x.
- The Simple Domain must stop **everything** a domain does to her, not only hits: `DomainManager.tickActive` calls
  `applySureHit` directly, and Unlimited Void applies its overload there and again in `onRelease`. Ask
  `DomainWards.warded(victim, domain)` before both.

## Part 2: G, Absolute Batto Circle

**Starting it.** A full meter, all of it spent. No timing needed. Castable off the stance, in it, or inside a domain.
Her stance keys stay; Batto Rush (4) is locked and 2 does nothing. Perfect Draw is ready at once.

**The ring.** 5 blocks, 160 ticks, follows her at the stance's walk. While it is up:

| What arrives | What happens | Cuts stored |
|---|---|---|
| a blow (melee, or a finisher) | parried, attacker staggered | +1 |
| something thrown | sent back | +1 |
| a small beam (tapped or held Granite Blast) | bounced straight back | +1 |
| a domain's sure-hit or effect | turned aside, free | +1 per hit |
| standing in an active enemy domain | the pressure charges her | +1 per 10 ticks |
| someone crossing the ring | an automatic draw-cut, at most every 30 ticks per target | +1 |
| an ultimate beam | the deflect (below) | spends |
| any other ultimate | the return (below) | spends |

Grabs get through and end it. Cap 12, reset every cast. She gains no meter while it is up.

**Inside a domain** the timer is the domain's: the ring shrinks from 5 to 2 blocks over the domain's remaining life, and
the release comes just before it closes. A short fixed timer would be pointless against a long Unlimited Void.

**Spending the cuts.** Exactly one of these ends the ultimate. Damage is a base plus an amount per cut, and never more
than 60% of the target's max health.

1. **Release** (G again, or when it runs out). An 8-tick dead-still warning, then:
   - outside a domain, everyone in the ring is cut;
   - inside one, she dashes to the domain's owner anywhere in it and cuts them.
   - Under 6 cuts a guard holds it; 6 or more breaks guard. I-frames avoid it: it is not a sure-hit.
2. **Perfect Draw, 1.** Locks whoever she is looking at when it is pressed (30 blocks, line of sight) and
   walks them down, slowly: the blade laid level across her face, a light run along it with a sparkle at her eye as it passes (26
   ticks); the point let fall to the ground (8); the walk, the point bumping through the dirt and leaving a cut exactly
   where it goes (up to 56). From the lock on they are held: no moving, no guard, no moves. Then one heavy swing ripped up
   out of the ground, low on her right to high on her left (10), and every cut she had stored, one hit each. Only i-frames
   or a wall stop it. True Perfect Draw damage plus the cuts (the same total as before), and a knockdown. No target: refused, nothing spent.
3. **Deflect**, automatic, against True Love Beam, Every Last Drop, the rifle's beam and Hollow Purple.
   - She turns to face it and catches it on the flat of the blade; the beam stops at her.
   - For up to 30 ticks A/D and W/S tilt the blade. It is a real mirror: a blade square to the beam sends it straight back
     (the default); tilted by t, the beam turns by 2t. Tilt at most 45 degrees, 60 degrees a second, slower for a
     heavier beam. Letting go keeps the angle. It can't be aimed into the ground at her feet.
   - The deflected beam leaves from the blade and cuts whoever it meets, bystanders included, at double strength plus
     the cuts. It can't be made to hit people her attacks can't target.
   - A sustained beam streams on while she steers. Hollow Purple is held on the blade and thrown when the time is up,
     or on G.
   - Then the incoming beam is spent and the ultimate ends.
4. **Return**, automatic, against any other ultimate. The circle takes it and shatters, and a homing slash carries
   75% of its damage plus the cuts back to whoever sent it.

After a release or a draw inside a domain she keeps the normal circle, at full time. Outside, the stance ends.

## Part 3: animation

Same standard as her other clips: sword paths through `tools/gen_miwa_anims.py` with the two-arm IK, and anticipation,
active, follow-through and recovery in every one, contact on the server's tick. Rebuild only the named clips.

| Clip | What it is |
|---|---|
| `miwa_abs_enter` | the sword drawn a hand's width and slammed home: the click that sets the ring |
| `miwa_abs_cut` | the automatic draw: hip turn, cut, back in the sheath, short enough to repeat |
| `miwa_abs_release_prep` / `miwa_abs_release` | sinking dead still, then the widest cut she has; long zanshin; noto |
| `miwa_abs_dash` | the low chasing run, hand on the hilt, held |
| `miwa_abs_draw` | the release's cut on a domain's owner as she arrives, through and past |
| `miwa_abs_glare` / `miwa_abs_drop` / `miwa_abs_walk` | Perfect Draw: the blade level over her eyes; the point let fall; the dragging walk (a loop) |
| `miwa_abs_heavy` / `miwa_abs_noto` | the swing up out of the ground, held high while the stored cuts land; the sword home |
| `miwa_deflect_catch` | the blade whipped up two-handed into the beam, and the shock of taking it |
| `miwa_deflect_{c,l,r,u,d}` | the held blade at 0 and 45 degrees each way; the client blends them by the real tilt |
| `miwa_deflect_throw` | shoving the beam off the blade; noto |
| `miwa_abs_return` | the circle breaking and the cut that sends it back |

The blade's flat in the held poses must match the mirror's angle, so the picture agrees with the physics. Add held
clips to `Anim.HELD` and every clip to `MotionBlurStyle`. Grip error under 5 px, checked by the generator's own print.
Look at every clip in the pose gallery or the film before calling it done.

## Part 4: what it looks like

White, thin and hard-edged like the rest of her kit; no dome. A double ring; one mark lights round it per stored
cut, and the ring turns gold at 6. The ring really is the hitbox's radius, shrinking with it. The deflected beam keeps
its own colour (pink, blue, purple), narrower and hotter; the aim line is drawn for her alone. Impact frames and
camera only on hits the server confirmed.

## Part 5: sound

Library recordings only, through `docs/AUDIO_SOURCING_PROMPT.md`'s method (`tools/build_sounds.py`, the judge, the
ledger). No AI audio, no Shenanigans audio, no lowered threshold.

| Event | What it is | Proxy reference |
|---|---|---|
| `miwa_abs_start` | the click and the ring opening | `clash_perfect` |
| `miwa_abs_store` | a cut stored: a tiny tick, pitched up with the count | the shortest `yuta_metal_hit_*` |
| `miwa_abs_release` | the big cut | `dismantle_slash`, `resolute_swing` |
| `miwa_deflect` | a beam meeting steel | `parry` |
| `miwa_deflect_loop` | the beam grinding on the blade | `ryu_ult_hit` |
| `miwa_abs_shatter` | the circle breaking | `clash_perfect` |

Also replace `miwa_through` and `miwa_bite`, which still play other characters' sounds. If nothing in the library clears
the bar for an event, use the closest vanilla sound and say so in the report.

## Part 6: tests, then ship

A server gametest for each rule above, written from this document, not from the code. The two old energy tests are
rewritten to the new rules, not loosened. Run them with `tools/testd`. Then film it, look at the frames, fix what looks
wrong, update `docs/MIWA_MOVESET.md`, run the full build, commit, push, rebuild the three jars.

## Done means

- Every row of both tables has a test that passes, and the full build is green.
- The clips and effects have been looked at, not only generated.
- Each new sound is in the ledger, or named in the report as vanilla.
- The docs say what is still unverified.
