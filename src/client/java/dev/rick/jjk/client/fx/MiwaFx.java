package dev.rick.jjk.client.fx;

import dev.rick.jjk.client.anim.HandPos;
import dev.rick.jjk.client.particle.EnergyParticle.Sprite;
import dev.rick.jjk.client.render.Flashes;
import dev.rick.jjk.core.net.FxPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import static dev.rick.jjk.client.fx.ClientFx.*;

/**
 * New Shadow Style's visual language (docs/MIWA_POLISH_PROMPT.md): white, thin and hard-edged, and it follows the steel.
 * The sword's own swept light is client/render/BladeTrail (read off the real blade every frame); this draws the rest:
 * <ul>
 *   <li>the circle: a crisp etched ring over a dark underline (so it reads on any ground), tick marks and a turning inner
 *       band; whoever crosses it is answered with a ripple and the ring lit bright for the Perfect Draw's timing;</li>
 *   <li>the cut a beat after the draw: a thin line hangs through each target, then snaps into two shards that drift apart
 *       with sparks (the Perfect Draw's snap carries the impact frame and the shake);</li>
 *   <li>the scabbard as a solid lacquered silhouette turning end over end, its pull a taut line to her hand;</li>
 *   <li>afterimages for Passing Cut and Iai Step, piercing spikes for the flurry, the impact kit's heavy hit for the kick.</li>
 * </ul>
 * Her sounds are original (tools/gen_miwa_sounds.py).
 */
public final class MiwaFx {
    static final float[] STEEL = {0.86f, 0.93f, 1f};
    static final float[] PALE = {0.55f, 0.75f, 1f};
    static final float[] SHEATH = {0.07f, 0.1f, 0.26f};
    static final float[] GOLD_FIT = {0.85f, 0.66f, 0.3f};
    static final float[] UNDER = {0.02f, 0.03f, 0.06f};
    static final Vec3 UP = new Vec3(0, 1, 0);

    private MiwaFx() {}

    static void play(FxPayload p, Minecraft mc, ClientLevel level, Vec3 pos, Vec3 dir, float s, boolean mine, long now) {
        boolean drawn = lod > 0;
        Vec3 d = dir.lengthSqr() > 1e-4 ? dir.normalize() : new Vec3(0, 0, 1);
        switch (p.id()) {
            // --- M1s: the blade's own trail draws the cut; these are the sound and the contact ---
            case "miwa_swing" -> sound("miwa_swing", pos, s > 1.2f ? 1f : 0.8f, (s > 1.2f ? 0.85f : 0.95f) + RNG.nextFloat() * 0.12f);
            // The contact itself is the bite (miwa_bite, from the server once the hit is resolved): these are the victim's side.
            case "miwa_hit_light" -> victimFeedback(p, 0.25f);
            case "miwa_hit_heavy", "miwa_hit_launch", "miwa_hit_slam" -> {
                if (drawn && p.id().endsWith("slam")) Flashes.ground(groundBelow(level, pos), 0.3f, 2.2f, STEEL, 0.6f, 8, now);
                victimFeedback(p, 0.5f);
            }
            case "miwa_bite" -> bite(mc, level, p, pos, d, Math.max(1, Math.round(s)), now);
            case "miwa_bite_blunt" -> biteBlunt(mc, p, pos, Math.max(1, Math.round(s)), now);
            // --- 2: the stance and its circle ---
            case "miwa_stance_start" -> {
                sound("miwa_stance", pos, 0.9f, 1f);
                if (drawn) {
                    // A puff of sweeping dust at her feet as she sinks into the draw.
                    Vec3 g = groundBelow(level, feet(level, p, pos).add(0, 0.2, 0));
                    for (int i = 0; i < q(10); i++) {
                        double a = RNG.nextDouble() * Mth.TWO_PI;
                        level.addParticle(net.minecraft.core.particles.ParticleTypes.CLOUD, g.x + Math.cos(a) * 0.4, g.y + 0.1, g.z + Math.sin(a) * 0.4,
                                Math.cos(a) * 0.08, 0.01, Math.sin(a) * 0.08);
                    }
                }
            }
            case "miwa_circle" -> {
                if (drawn) circle(level, feet(level, p, pos), s, now);
            }
            case "miwa_cross" -> {
                sound("miwa_cross", pos, 0.9f, 1f);
                if (drawn) {
                    Vec3 g = groundBelow(level, pos.add(0, 0.6, 0));
                    Vec3 center = g.subtract(d.scale(s));
                    // A crit burst where they stepped in, and the whole ring lit with rising sparks: draw now.
                    for (int i = 0; i < q(10); i++) {
                        level.addParticle(net.minecraft.core.particles.ParticleTypes.CRIT, g.x, g.y + 0.3, g.z, gauss(0.25), 0.15 + RNG.nextDouble() * 0.2, gauss(0.25));
                    }
                    int n = q(Math.max(16, (int) (s * 7)));
                    for (int i = 0; i < n; i++) {
                        double a = Mth.TWO_PI * i / n;
                        level.addParticle(net.minecraft.core.particles.ParticleTypes.END_ROD, center.x + Math.cos(a) * s, center.y + 0.1,
                                center.z + Math.sin(a) * s, 0, 0.04 + RNG.nextDouble() * 0.03, 0);
                    }
                }
            }
            case "miwa_stance_end", "miwa_branch", "miwa_branch_empty", "miwa_parry_whiff" -> {}
            case "miwa_draw" -> {
                sound("miwa_draw", pos, 1f, 1.05f);
                if (drawn) release(level, feet(level, p, pos), s, false, now);
            }
            case "miwa_perfect" -> {
                sound("miwa_perfect", pos, 1.2f, 1f);
                if (drawn) release(level, feet(level, p, pos), s, true, now);
            }
            // The line the draw lays through someone: it hangs until the snap.
            case "miwa_line" -> {
                sound("miwa_line", pos, 0.45f, 1f + RNG.nextFloat() * 0.05f);
                if (drawn) {
                    // Laid along the path the blade really took through them (the snap will part along the same line).
                    Vec3 blade = dev.rick.jjk.client.render.BladeTrail.cutDirection(pos, 4.5);
                    cutLine(pos, blade != null ? blade : d.add(0, 0.12, 0), 0.95f * s, 0.04f, s > 1.2f ? 3 : 4, now);
                }
            }
            case "miwa_snap", "miwa_perfect_snap" -> {
                boolean perfect = p.id().equals("miwa_perfect_snap");
                sound("miwa_cut", pos, perfect ? 1.2f : 1f, perfect ? 0.85f : 1.05f + RNG.nextFloat() * 0.08f);
                if (drawn) snap(level, pos, d.add(0, 0.12, 0), perfect ? 1.4f : 1f, now);
                if (perfect && (mine || isAttackerClose(mc, pos) || mc.player != null && mc.player.position().distanceTo(pos) < 7)) {
                    ImpactFrames.play(ImpactFrames.Style.INK, 0.9f);
                    ScreenEffects.shake(0.55f, 8);
                    ScreenEffects.fovPunch(0.035f);
                } else if (mine || isAttackerClose(mc, pos)) {
                    ScreenEffects.shake(0.2f, 4);
                }
            }
            case "miwa_draw_hit" -> victimFeedback(p, 0.4f);
            case "miwa_perfect_hit", "miwa_finisher" -> {
                if (p.id().equals("miwa_finisher")) {
                    sound("miwa_cut", pos, 1.2f, 0.75f);
                    if (drawn) snap(level, pos, d.add(0, 0.3, 0), 1.6f, now);
                }
                victimFeedback(p, 0.8f);
            }
            // --- R in the stance: the parry ---
            case "miwa_parry_ready" -> sound("miwa_sheath", pos, 0.45f, 1.4f);
            case "miwa_parry" -> {
                sound("miwa_parry", pos, 1.1f, 1f);
                if (drawn) {
                    Vec3 at = pos.add(d.scale(0.6));
                    Flashes.flash(at, 2.0f, 0.3f, WHITE, 1f, 4, now);
                    Flashes.flash(at, 1.3f, 0.4f, GOLD, 0.7f, 6, now);
                    Flashes.spike(at, at.add(d.scale(1.4)).add(0, 0.5, 0), 0.06f, WHITE, 0.9f, 4, now);
                    Flashes.spike(at, at.add(d.scale(1.2)).add(0, -0.4, 0), 0.05f, WHITE, 0.8f, 4, now);
                    sparks(level, at, d, q(16), 0.7, GOLD, 0.1f, 7);
                    Flashes.ground(groundBelow(level, pos), 0.3f, 1.6f, GREY, 0.5f, 7, now);
                }
                if (mine) ScreenEffects.shake(0.3f, 5);
            }
            case "miwa_reflect" -> {
                sound("miwa_parry", pos, 1f, 1.25f);
                if (drawn) snap(level, pos, d.add(0, 0.6, 0), 0.9f, now);
            }
            case "miwa_free_follow" -> {
                if (drawn) Flashes.ring(pos, 0.3f, 1.6f, GOLD, 0.5f, 6, now);
            }
            // --- 1: the scabbard, and Rising Draw ---
            case "miwa_rising" -> {
                sound("miwa_draw", pos, 1f, 1.15f);
                if (drawn) Flashes.ripple(pos.add(0, -0.4, 0), UP, 0.2f, 1.6f, STEEL, 0.6f, 6, now);
            }
            case "miwa_rising_hit" -> {
                sound("miwa_cut", pos, 1f, 1.1f);
                if (drawn) snap(level, pos, new Vec3(d.x * 0.2, 1, d.z * 0.2), 1f, now);
                victimFeedback(p, 0.5f);
            }
            case "miwa_scabbard_throw" -> sound("miwa_scabbard_throw", pos, 0.9f, 1f);
            case "miwa_scabbard" -> {
                if (drawn) scabbard(pos, d, now);
            }
            case "miwa_scabbard_hit" -> {
                sound("miwa_scabbard_hit", pos, 1f, 1f);
                if (drawn) {
                    Flashes.flash(pos, 1.0f, 0.2f, WHITE, 0.9f, 3, now);
                    sparks(level, pos, d.reverse(), q(8), 0.45, STEEL, 0.08f, 5);
                }
                victimFeedback(p, 0.3f);
            }
            case "miwa_scabbard_wall" -> sound("miwa_scabbard_hit", pos, 0.8f, 0.8f);
            case "miwa_scabbard_return" -> {
                if (drawn) scabbard(pos, d.reverse(), now);
            }
            case "miwa_scabbard_catch" -> sound("miwa_sheath", pos, 0.5f, 0.9f);
            case "miwa_lure" -> {
                sound("miwa_step", pos, 0.9f, 0.8f);
                if (drawn) {
                    Entity owner = level.getEntity(p.entityId());
                    Vec3 hand = owner instanceof LivingEntity le ? HandPos.of(le, 0, false, 0.1f) : pos.add(d.scale(3));
                    // The pull: a taut line from the scabbard back to her left hand, and dust where they're dragged.
                    Flashes.beam(pos, hand, 0.035f, STEEL, 0.9f, 5, now);
                    Flashes.beam(pos, hand, 0.12f, PALE, 0.3f, 4, now);
                    burst(level, groundBelow(level, pos).add(0, 0.1, 0), q(6), 0.08, Sprite.SMOKE, GREY, 0.35f, 14);
                }
            }
            // --- 3: Passing Cut ---
            case "miwa_pass" -> {
                sound("miwa_draw", pos, 1f, 1.2f);
                if (drawn) {
                    Vec3 end = pos.add(dir);
                    double len = dir.length();
                    // Afterimages along the path: where she was, half a block apart, fading behind her.
                    for (double t = 0; t < len; t += 0.5) {
                        Vec3 at = pos.add(d.scale(t)).add(0, -0.9, 0);
                        silhouette(level, at, 0.45f + 0.4f * (float) (t / len), 8 + (int) (t * 2));
                    }
                    Flashes.beam(pos, end, 0.05f, WHITE, 0.9f, 4, now);
                    Flashes.beam(pos, end, 0.16f, PALE, 0.35f, 5, now);
                    Flashes.ground(groundBelow(level, end), 0.2f, 1.4f, GREY, 0.45f, 8, now);
                }
            }
            case "miwa_pass_cut" -> {
                sound("miwa_cut", pos, 1.1f, s > 1.1f ? 0.9f : 1.05f);
                if (drawn) snap(level, pos, d.add(0, 0.25, 0), 1.1f * s, now);
                if (mine || isAttackerClose(mc, pos)) ScreenEffects.shake(0.25f, 5);
            }
            case "miwa_pass_hit" -> victimFeedback(p, 0.55f);
            // --- 4: Piercing Flurry ---
            case "miwa_thrust" -> {
                sound("miwa_thrust", pos, 0.8f, 0.95f + RNG.nextFloat() * 0.2f);
                if (drawn) {
                    Vec3 off = new Vec3(gauss(0.06), gauss(0.1), gauss(0.06));
                    Vec3 a = pos.add(off), b = a.add(d.scale(2.0));
                    Flashes.spike(a, b, 0.07f, WHITE, 0.95f, 3, now);
                    Flashes.beam(a, b, 0.14f, PALE, 0.3f, 2, now);
                }
            }
            case "miwa_thrust_hit" -> {
                sound("miwa_hit", pos, 0.5f, 1.2f + RNG.nextFloat() * 0.15f);
                if (drawn) {
                    Flashes.flash(pos, 0.5f, 0.1f, WHITE, 0.9f, 2, now);
                    sparks(level, pos, d, q(4), 0.4, STEEL, 0.07f, 4);
                }
                victimFeedback(p, 0.15f);
            }
            case "miwa_bury" -> {
                sound("miwa_cut", pos, 1f, 0.75f);
                if (drawn) {
                    Flashes.flash(pos, 1.4f, 0.3f, WHITE, 1f, 5, now);
                    Flashes.spike(pos.subtract(d.scale(0.6)), pos.add(d.scale(1.6)), 0.1f, WHITE, 1f, 5, now);
                    Flashes.ripple(pos, d, 0.1f, 1.3f, STEEL, 0.7f, 6, now);
                }
                victimFeedback(p, 0.45f);
                if (mine || isAttackerClose(mc, pos)) ScreenEffects.shake(0.3f, 5);
            }
            case "miwa_kick" -> {
                sound("miwa_kick", pos, 1.1f, 1f);
                if (drawn) ImpactKit.play("kit:hit_heavy:white", mc, level, pos, d, 0.9f * s, now);
            }
            case "miwa_kick_hit" -> victimFeedback(p, 0.6f);
            case "miwa_sheath" -> {
                sound("miwa_sheath", pos, 1f, 1f);
                if (drawn) Flashes.flash(pos.add(d.scale(0.25)).add(0, -0.1, 0), 0.45f, 0.08f, STEEL, 0.9f, 3, now);
            }
            // --- R: Iai Step ---
            case "miwa_step" -> {
                sound("miwa_step", pos, 0.9f, 1f + RNG.nextFloat() * 0.1f);
                if (drawn) {
                    silhouette(level, pos.add(0, -0.9, 0), 0.7f, 10);
                    burst(level, groundBelow(level, pos).add(0, 0.1, 0), q(5), 0.07, Sprite.SMOKE, GREY, 0.3f, 12);
                }
            }
            case "miwa_step_dodge" -> {
                sound("miwa_step", pos, 1f, 1.3f);
                if (drawn) Flashes.flash(pos, 1.0f, 0.2f, STEEL, 0.7f, 4, now);
            }
            default -> {}
        }
    }

    /** Where her feet are (the entity's own position when known: the effect follows her). */
    private static Vec3 feet(ClientLevel level, FxPayload p, Vec3 pos) {
        Entity e = level.getEntity(p.entityId());
        return e != null ? e.position() : pos;
    }

    /** A thin, hard white line through {@code center} along {@code dir}, with a faint pale-blue halo. */
    static void cutLine(Vec3 center, Vec3 dir, float half, float width, int life, long now) {
        Vec3 d = dir.lengthSqr() > 1e-4 ? dir.normalize() : new Vec3(1, 0, 0);
        Vec3 a = center.subtract(d.scale(half)), b = center.add(d.scale(half));
        // An inked outline under the light, so the line reads against snow and sky alike.
        Flashes.darkBeam(a, b, width * 2.6f, UNDER, 0.7f, life, now);
        Flashes.beam(a, b, width, WHITE, 1f, life, now);
        Flashes.beam(a, b, width * 4f, PALE, 0.28f, Math.max(2, life - 1), now);
    }

    /**
     * The snap: the hanging line flares, then parts into two shards drifting apart across it, sparks spraying along the
     * cut. Shards are drawn a tick apart at growing offsets, so they visibly separate.
     */
    static void snap(ClientLevel level, Vec3 center, Vec3 dir, float s, long now) {
        Vec3 blade = dev.rick.jjk.client.render.BladeTrail.cutDirection(center, 4.5);
        Vec3 d = blade != null ? blade : dir.lengthSqr() > 1e-4 ? dir.normalize() : new Vec3(1, 0, 0);
        Vec3 perp = d.cross(UP);
        if (perp.lengthSqr() < 1e-4) perp = new Vec3(1, 0, 0);
        perp = perp.normalize().cross(d).normalize();
        float half = 1.0f * s;
        Flashes.beam(center.subtract(d.scale(half * 1.2)), center.add(d.scale(half * 1.2)), 0.07f * s, WHITE, 1f, 2, now);
        Flashes.flash(center, 1.1f * s, 0.2f, WHITE, 1f, 3, now);
        for (int k = 1; k <= 3; k++) {
            double off = 0.06 * k * s;
            float w = 0.04f * s * (1.1f - k * 0.25f);
            for (int side = -1; side <= 1; side += 2) {
                Vec3 o = perp.scale(off * side).add(d.scale(0.12 * k * side));
                Flashes.beam(center.subtract(d.scale(half)).add(o), center.add(d.scale(half * 0.15)).add(o), w, WHITE, 0.85f - 0.2f * k, 2, now + k);
            }
        }
        for (int i = 0; i < q(10); i++) {
            Vec3 at = center.add(d.scale((RNG.nextDouble() * 2 - 1) * half));
            sparks(level, at, perp.scale(RNG.nextBoolean() ? 1 : -1).add(d.scale(0.4)), 1, 0.35 * s, STEEL, 0.07f, 5);
        }
    }

    /** A cut through that is due: the bite's second half. */
    private record Through(Vec3 pos, Vec3 dir, boolean heavy, boolean close, long at) {}

    private static final java.util.List<Through> THROUGH = new java.util.ArrayList<>();

    /**
     * An M1 bites (the server holds both of them {@code ticks}): the blade meets resistance — a dull chock, a tight notch
     * of light where the edge has sunk in, her swing straining nearly still — then drives through: the clip surges to
     * catch up (client/anim/AnimPlayer#bite), the blade trail flares with the speed, and the cut opens along the edge's
     * path with a tearing swish ({@link #tick}).
     */
    private static void bite(Minecraft mc, ClientLevel level, FxPayload p, Vec3 pos, Vec3 d, int ticks, long now) {
        boolean heavy = ticks > 2;
        // Held a little short of the server's hold so the drive-through has begun as the knockback lands.
        dev.rick.jjk.client.anim.ClientAnimations.bite(p.entityId(), ticks * 50f - 15f, heavy ? 150f : 115f, now);
        boolean close = mc.player != null && (p.entityId() == mc.player.getId() || isAttackerClose(mc, pos));
        sound("miwa_bite", pos, heavy ? 1f : 0.85f, (heavy ? 0.85f : 1f) + RNG.nextFloat() * 0.1f);
        if (lod > 0) {
            Vec3 blade = dev.rick.jjk.client.render.BladeTrail.cutDirection(pos, 4.0);
            Vec3 c = blade != null ? blade : d;
            // The notch: short, tight and hard, held while the blade is in.
            cutLine(pos, c, 0.22f * (heavy ? 1.3f : 1f), 0.03f, ticks + 1, now);
            Flashes.flash(pos, 0.35f, 0.15f, WHITE, 0.9f, ticks, now);
            sparks(level, pos, c.scale(-1), q(heavy ? 4 : 2), 0.12, STEEL, 0.05f, 4);
        }
        if (close) ScreenEffects.shake(heavy ? 0.3f : 0.18f, ticks + 2);
        THROUGH.add(new Through(pos, d, heavy, close, now + ticks));
    }

    /** A blunt blow catching (the kick, the thrown scabbard): the same strain and hold, a thud, no cut. */
    private static void biteBlunt(Minecraft mc, FxPayload p, Vec3 pos, int ticks, long now) {
        dev.rick.jjk.client.anim.ClientAnimations.bite(p.entityId(), ticks * 50f - 15f, 130f, now);
        sound("miwa_bite", pos, 0.7f, 0.75f);
        boolean close = mc.player != null && (p.entityId() == mc.player.getId() || isAttackerClose(mc, pos));
        if (close) ScreenEffects.shake(0.25f, ticks + 2);
    }

    /** Lets due cuts through happen (called every client tick). */
    public static void tick(Minecraft mc) {
        if (THROUGH.isEmpty() || mc.level == null) return;
        long now = mc.level.getGameTime();
        for (java.util.Iterator<Through> it = THROUGH.iterator(); it.hasNext(); ) {
            Through t = it.next();
            // (One left far in the future came from another world's clock: dropped.)
            if (now < t.at() && t.at() - now < 40) continue;
            it.remove();
            if (now < t.at()) continue;
            sound("miwa_through", t.pos(), t.heavy() ? 1f : 0.85f, (t.heavy() ? 0.9f : 1.02f) + RNG.nextFloat() * 0.1f);
            if (t.heavy()) sound("miwa_cut", t.pos(), 0.6f, 0.85f);
            if (lod > 0) contact(mc.level, t.pos(), t.dir(), t.heavy() ? 1.6f : 1.15f, now);
            if (t.close()) ScreenEffects.fovPunch(t.heavy() ? 0.02f : 0.01f);
        }
    }

    /** A clean contact on a target (the M1s): a short line along the blade's path and a few sparks. */
    private static void contact(ClientLevel level, Vec3 pos, Vec3 d, float s, long now) {
        Vec3 blade = dev.rick.jjk.client.render.BladeTrail.cutDirection(pos, 4.0);
        if (blade != null) d = blade;
        // The cut opens past the body along the edge's path: centred ahead of the contact, so it reads as carried through.
        Vec3 mid = pos.add(d.scale(0.25 * s));
        cutLine(mid, d, 0.75f * s, 0.035f * s, 3, now);
        Flashes.flash(pos, 0.9f * s, 0.2f, WHITE, 1f, 3, now);
        sparks(level, pos.add(d.scale(0.3)), d, q((int) (6 * s)), 0.55 * s, STEEL, 0.08f, 5);
    }

    /** The release: the circle flares and tightens on her, a ring of dust, and (perfect) a shockwave along the ground. */
    private static void release(ClientLevel level, Vec3 feet, float r, boolean perfect, long now) {
        Vec3 c = groundBelow(level, feet.add(0, 0.2, 0)).add(0, 0.04, 0);
        Flashes.ground(c, r, r * 0.35f, WHITE, perfect ? 0.95f : 0.75f, perfect ? 6 : 4, now);
        Flashes.flash(feet.add(0, 1.0, 0), perfect ? 1.6f : 1.0f, 0.2f, STEEL, 0.6f, 3, now);
        burst(level, c.add(0, 0.1, 0), q(perfect ? 10 : 5), 0.12, Sprite.SMOKE, GREY, 0.4f, 14);
        if (perfect) {
            Flashes.shock(c, UP, 0.5f, r * 1.7f, 0.18f, WHITE, PALE, 0.8f, 1.4f, 8, now);
            Flashes.beam(feet.add(0, -0.2, 0), feet.add(0, 4.4, 0), 0.05f, WHITE, 0.9f, 4, now + 1);
        }
    }

    /** The circle's dust: plain white, a little under the vanilla redstone size. */
    private static final net.minecraft.core.particles.DustParticleOptions RING_DUST = new net.minecraft.core.particles.DustParticleOptions(0xFFFFFF, 0.75f);

    /**
     * The Simple Domain circle at her feet, in plain Minecraft particles: a ring of still white dust motes just above the
     * ground (each lingers, drifts up a hair and shrinks away, the vanilla way). Refreshed every two ticks by the server;
     * each refresh lays a third of the ring at a rotating offset, so it stays evenly dotted without crowding.
     */
    private static void circle(ClientLevel level, Vec3 feet, float r, long now) {
        Vec3 c = groundBelow(level, feet.add(0, 0.2, 0)).add(0, 0.08, 0);
        // A mote every ~0.2 blocks around the edge, a third of them per refresh.
        int n = Math.max(12, (int) (Mth.TWO_PI * r / 0.2));
        int part = (int) ((now / 2) % 3);
        for (int i = part; i < n; i += 3) {
            if (lod < 1 && RNG.nextFloat() > lod) continue;
            double a = Mth.TWO_PI * (i + RNG.nextDouble() * 0.3) / n;
            level.addParticle(RING_DUST, c.x + Math.cos(a) * r, c.y, c.z + Math.sin(a) * r, 0, 0, 0);
        }
    }

    /** The lacquered scabbard in flight: a solid navy body turning end over end, gold at its ends, a pale wake. */
    private static void scabbard(Vec3 pos, Vec3 d, long now) {
        double a = (now % 6) * Mth.TWO_PI / 6;
        Vec3 side = d.cross(UP);
        if (side.lengthSqr() < 1e-4) side = new Vec3(1, 0, 0);
        Vec3 axis = d.scale(Math.cos(a)).add(UP.scale(Math.sin(a))).normalize().scale(0.5);
        Vec3 e0 = pos.subtract(axis), e1 = pos.add(axis);
        Flashes.darkBeam(e0, e1, 0.13f, SHEATH, 1f, 2, now);
        Flashes.darkBeam(e1.subtract(axis.scale(0.12)), e1, 0.15f, GOLD_FIT, 1f, 2, now);
        Flashes.darkBeam(e0, e0.add(axis.scale(0.1)), 0.15f, GOLD_FIT, 1f, 2, now);
        Flashes.beam(pos.subtract(d.scale(1.6)), pos, 0.06f, PALE, 0.35f, 3, now);
    }

    /** A fading figure of glowing motes, a body's height: where she just was. */
    private static void silhouette(ClientLevel level, Vec3 feet, float alpha, int life) {
        for (int i = 0; i < q(10); i++) {
            double h = RNG.nextDouble() * 1.75;
            double w = h > 1.35 ? 0.16 : 0.24;
            Vec3 at = feet.add(gauss(w), h, gauss(w));
            add(level, at, new Vec3(0, 0.005, 0), Sprite.GLOW, PALE, alpha, 0.22f, 0.04f, life + RNG.nextInt(4));
        }
    }
}
