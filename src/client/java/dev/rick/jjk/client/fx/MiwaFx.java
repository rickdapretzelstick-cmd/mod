package dev.rick.jjk.client.fx;

import dev.rick.jjk.client.particle.EnergyParticle.Sprite;
import dev.rick.jjk.client.render.Flashes;
import dev.rick.jjk.core.net.FxPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import static dev.rick.jjk.client.fx.ClientFx.*;

/**
 * New Shadow Style's visual language (docs/MIWA_KIT_PROMPT.md): white, thin and hard-edged. The circle is an etched
 * ring of fine white lines tinted pale blue; a draw leaves thin cut lines hanging in the air that snap; thrusts are white
 * streaks; the Perfect Draw adds an inked impact frame. Her sounds are original (tools/gen_miwa_sounds.py).
 */
final class MiwaFx {
    static final float[] STEEL = {0.86f, 0.93f, 1f};
    static final float[] PALE = {0.55f, 0.75f, 1f};
    static final float[] SHEATH = {0.08f, 0.12f, 0.3f};

    private MiwaFx() {}

    static void play(FxPayload p, Minecraft mc, ClientLevel level, Vec3 pos, Vec3 dir, float s, boolean mine, long now) {
        boolean drawn = lod > 0;
        Vec3 d = dir.lengthSqr() > 1e-4 ? dir.normalize() : new Vec3(0, 0, 1);
        switch (p.id()) {
            // --- M1s: the katana chain ---
            case "miwa_swing" -> {
                boolean heavy = s > 1.2f;
                sound("miwa_swing", pos, heavy ? 1f : 0.8f, heavy ? 0.85f : 0.95f + RNG.nextFloat() * 0.15f);
                if (drawn) swingTrail(pos, d, heavy ? 1.3f : 1.0f, heavy ? 0.07f : 0.04f, now);
            }
            case "miwa_hit_light" -> {
                sound("miwa_hit", pos, 0.9f, 0.95f + RNG.nextFloat() * 0.15f);
                if (drawn) {
                    cutLine(pos, d, 1.1f, 0.03f, 4, now);
                    Flashes.flash(pos, 0.9f, 0.2f, WHITE, 0.9f, 3, now);
                    sparks(level, pos, d, q(4), 0.35, STEEL, 0.08f, 5);
                }
                victimFeedback(p, 0.25f);
            }
            case "miwa_hit_heavy", "miwa_hit_launch", "miwa_hit_slam" -> {
                sound("miwa_cut", pos, 1f, p.id().endsWith("slam") ? 0.85f : 1f);
                if (drawn) {
                    cutLine(pos, d, 1.6f, 0.05f, 6, now);
                    Flashes.flash(pos, 1.5f, 0.3f, WHITE, 1f, 4, now);
                    Flashes.ring(pos, 0.2f, 1.4f, STEEL, 0.6f, 5, now);
                    sparks(level, pos, d, q(8), 0.55, STEEL, 0.1f, 6);
                }
                victimFeedback(p, 0.5f);
            }
            // --- 2: the stance and its circle ---
            case "miwa_stance_start" -> {
                sound("miwa_stance", pos, 0.9f, 1f);
                if (drawn) {
                    Vec3 feet = feet(level, p, pos);
                    Flashes.ground(feet.add(0, 0.03, 0), 0.4f, s, STEEL, 0.7f, 8, now);
                    Flashes.flash(pos.add(d.scale(0.25)).add(0, -0.1, 0), 0.5f, 0.1f, STEEL, 0.9f, 4, now);
                }
            }
            case "miwa_circle" -> {
                if (drawn) circle(level, feet(level, p, pos), s, now);
            }
            case "miwa_stance_end", "miwa_branch", "miwa_branch_empty", "miwa_parry_whiff" -> {}
            case "miwa_draw" -> {
                sound("miwa_draw", pos, 1f, 1.05f);
                if (drawn) draw(level, pos, d, s, false, now);
            }
            case "miwa_perfect" -> {
                sound("miwa_perfect", pos, 1.2f, 1f);
                if (drawn) draw(level, pos, d, s, true, now);
                if (mine || isAttackerClose(mc, pos) || mc.player != null && mc.player.position().distanceTo(pos) < s + 1) {
                    ImpactFrames.play(ImpactFrames.Style.INK, 0.9f);
                    ScreenEffects.shake(0.5f, 8);
                    ScreenEffects.fovPunch(0.03f);
                }
            }
            case "miwa_draw_hit" -> {
                sound("miwa_cut", pos, 0.9f, 1.05f + RNG.nextFloat() * 0.1f);
                if (drawn) {
                    cutLine(pos, d.add(0, 0.25, 0), 1.5f, 0.04f, 6, now);
                    sparks(level, pos, d, q(6), 0.5, STEEL, 0.09f, 6);
                }
                victimFeedback(p, 0.4f);
            }
            case "miwa_perfect_hit", "miwa_finisher" -> {
                sound("miwa_cut", pos, 1.2f, 0.8f);
                if (drawn) {
                    cutLine(pos, d.add(0, 0.4, 0), 2.6f, 0.08f, 10, now);
                    cutLine(pos, d.add(0, -0.3, 0), 2.0f, 0.05f, 9, now + 1);
                    Flashes.flash(pos, 2.2f, 0.4f, WHITE, 1f, 5, now);
                    sparks(level, pos, d, q(14), 0.8, STEEL, 0.12f, 8);
                }
                victimFeedback(p, 0.8f);
            }
            // --- R in the stance: the parry ---
            case "miwa_parry_ready" -> {
                sound("miwa_sheath", pos, 0.5f, 1.35f);
                if (drawn) Flashes.flash(pos.add(d.scale(0.3)), 0.6f, 0.1f, STEEL, 0.8f, 4, now);
            }
            case "miwa_parry" -> {
                sound("miwa_parry", pos, 1.1f, 1f);
                if (drawn) {
                    Vec3 at = pos.add(d.scale(0.6));
                    Flashes.flash(at, 2.0f, 0.3f, WHITE, 1f, 5, now);
                    Flashes.flash(at, 1.4f, 0.4f, GOLD, 0.8f, 7, now);
                    impactStar(at, Vec3.ZERO, 8, 1.6f, 0.05f, WHITE, now);
                    sparks(level, at, d, q(14), 0.6, GOLD, 0.1f, 7);
                }
                if (mine) ScreenEffects.shake(0.3f, 5);
            }
            case "miwa_reflect" -> {
                sound("miwa_parry", pos, 1f, 1.25f);
                if (drawn) {
                    cutLine(pos, d.add(0, 0.6, 0), 1.4f, 0.05f, 6, now);
                    Flashes.flash(pos, 1.4f, 0.3f, WHITE, 1f, 4, now);
                    sparks(level, pos, Vec3.ZERO, q(10), 0.5, STEEL, 0.09f, 6);
                }
            }
            case "miwa_free_follow" -> {
                if (drawn) Flashes.ring(pos, 0.3f, 1.6f, GOLD, 0.6f, 6, now);
            }
            // --- 1: the scabbard, and Rising Draw ---
            case "miwa_rising" -> {
                sound("miwa_draw", pos, 1f, 1.15f);
                if (drawn) {
                    Vec3 side = d.cross(new Vec3(0, 1, 0)).normalize().scale(0.25);
                    Flashes.beam(pos.add(side).add(0, -0.4, 0), pos.subtract(side).add(0, 2.6, 0), 0.07f, WHITE, 0.95f, 8, now);
                    Flashes.beam(pos.add(side).add(0, -0.4, 0), pos.subtract(side).add(0, 2.6, 0), 0.18f, PALE, 0.4f, 6, now);
                    Flashes.ripple(pos.add(0, 0.2, 0), new Vec3(0, 1, 0), 0.2f, 1.6f, STEEL, 0.6f, 6, now);
                }
            }
            case "miwa_rising_hit" -> {
                sound("miwa_cut", pos, 1f, 1.1f);
                if (drawn) {
                    Flashes.flash(pos, 1.4f, 0.3f, WHITE, 1f, 4, now);
                    sparks(level, pos, new Vec3(0, 1, 0), q(8), 0.6, STEEL, 0.1f, 6);
                }
                victimFeedback(p, 0.5f);
            }
            case "miwa_scabbard_throw" -> sound("miwa_scabbard_throw", pos, 0.9f, 1f);
            case "miwa_scabbard" -> {
                if (drawn) {
                    // The lacquered sheath spinning end over end along its flight.
                    double a = (now % 4) * Mth.HALF_PI;
                    Vec3 side = d.cross(new Vec3(0, 1, 0));
                    if (side.lengthSqr() < 1e-4) side = new Vec3(1, 0, 0);
                    Vec3 axis = d.scale(Math.cos(a)).add(new Vec3(0, 1, 0).scale(Math.sin(a))).normalize().scale(0.45);
                    Flashes.darkBeam(pos.subtract(axis), pos.add(axis), 0.09f, SHEATH, 0.95f, 2, now);
                    Flashes.beam(pos.subtract(d.scale(1.4)), pos, 0.05f, PALE, 0.35f, 3, now);
                }
            }
            case "miwa_scabbard_hit" -> {
                sound("miwa_scabbard_hit", pos, 1f, 1f);
                if (drawn) {
                    Flashes.flash(pos, 1.0f, 0.2f, WHITE, 0.9f, 3, now);
                    sparks(level, pos, d.reverse(), q(6), 0.4, STEEL, 0.08f, 5);
                }
                victimFeedback(p, 0.3f);
            }
            case "miwa_scabbard_wall" -> sound("miwa_scabbard_hit", pos, 0.8f, 0.8f);
            case "miwa_scabbard_return" -> {
                if (drawn) Flashes.beam(pos, pos.subtract(d.scale(1.6)), 0.05f, PALE, 0.4f, 4, now);
            }
            case "miwa_scabbard_catch" -> sound("miwa_sheath", pos, 0.5f, 0.9f);
            case "miwa_lure" -> {
                sound("miwa_step", pos, 0.9f, 0.8f);
                if (drawn) Flashes.beam(pos, pos.add(d.scale(3)), 0.04f, STEEL, 0.6f, 5, now);
            }
            // --- 3: Passing Cut ---
            case "miwa_pass" -> {
                sound("miwa_draw", pos, 1f, 1.2f);
                if (drawn) {
                    Vec3 end = pos.add(dir);
                    afterimage(level, pos.add(0, -0.1, 0));
                    for (int i = 0; i < 4; i++) {
                        Vec3 off = new Vec3(gauss(0.12), gauss(0.35), gauss(0.12));
                        Flashes.beam(pos.add(off), end.add(off), 0.03f + 0.02f * i, i == 0 ? WHITE : PALE, 0.8f - 0.15f * i, 4 + i, now);
                    }
                    // The line she leaves hanging on the way through: it snaps when the cut lands.
                    cutLine(pos.add(dir.scale(0.5)), d.add(0, 0.2, 0), (float) dir.length() * 0.5f + 0.6f, 0.025f, 10, now);
                }
            }
            case "miwa_pass_cut" -> {
                sound("miwa_cut", pos, 1.1f, s > 1.1f ? 0.9f : 1.05f);
                if (drawn) {
                    cutLine(pos, d.add(0, 0.35, 0), 1.9f * s, 0.07f, 7, now);
                    Flashes.flash(pos, 1.8f * s, 0.3f, WHITE, 1f, 5, now);
                    sparks(level, pos, d, q(10), 0.6, STEEL, 0.1f, 7);
                }
            }
            case "miwa_pass_hit" -> victimFeedback(p, 0.55f);
            // --- 4: Piercing Flurry ---
            case "miwa_thrust" -> {
                sound("miwa_thrust", pos, 0.8f, 0.95f + RNG.nextFloat() * 0.2f);
                if (drawn) {
                    Vec3 off = new Vec3(gauss(0.08), gauss(0.12), gauss(0.08));
                    Flashes.beam(pos.add(off), pos.add(off).add(d.scale(1.8)), 0.035f, WHITE, 0.95f, 3, now);
                    Flashes.flash(pos.add(off).add(d.scale(1.8)), 0.35f, 0.05f, STEEL, 0.9f, 2, now);
                }
            }
            case "miwa_thrust_hit" -> {
                sound("miwa_hit", pos, 0.5f, 1.2f + RNG.nextFloat() * 0.15f);
                if (drawn) sparks(level, pos, d, q(3), 0.3, STEEL, 0.07f, 4);
                victimFeedback(p, 0.15f);
            }
            case "miwa_bury" -> {
                sound("miwa_cut", pos, 1f, 0.75f);
                if (drawn) {
                    Flashes.flash(pos, 1.3f, 0.3f, WHITE, 1f, 5, now);
                    Flashes.ripple(pos, d, 0.1f, 1.2f, STEEL, 0.7f, 6, now);
                }
                victimFeedback(p, 0.45f);
            }
            case "miwa_kick" -> {
                sound("miwa_kick", pos, 1.1f, 1f);
                if (drawn) {
                    Flashes.flash(pos, 1.5f, 0.3f, WHITE, 1f, 4, now);
                    Flashes.ripple(pos, d, 0.2f, 1.9f * s, STEEL, 0.7f, 7, now);
                    burst(level, pos, q(4), 0.12, Sprite.SMOKE, GREY, 0.4f, 12);
                }
                if (mine || isAttackerClose(mc, pos)) ScreenEffects.fovPunch(0.025f);
            }
            case "miwa_kick_hit" -> victimFeedback(p, 0.6f);
            case "miwa_sheath" -> {
                sound("miwa_sheath", pos, 1f, 1f);
                if (drawn) Flashes.flash(pos.add(d.scale(0.25)).add(0, -0.1, 0), 0.45f, 0.08f, STEEL, 0.9f, 3, now);
            }
            // --- R: Iai Step ---
            case "miwa_step" -> {
                sound("miwa_step", pos, 0.9f, 1f + RNG.nextFloat() * 0.1f);
                if (drawn) afterimage(level, pos);
            }
            case "miwa_step_dodge" -> {
                sound("miwa_step", pos, 1f, 1.3f);
                if (drawn) Flashes.flash(pos, 1.2f, 0.2f, STEEL, 0.8f, 4, now);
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
        Flashes.beam(a, b, width, WHITE, 1f, life, now);
        Flashes.beam(a, b, width * 3.5f, PALE, 0.3f, Math.max(2, life - 2), now);
    }

    /**
     * The Simple Domain circle at her feet: an etched ring of fine lines, a faint inner ring, and tick marks crossing the
     * edge like engraving. Refreshed every two ticks by the server, so each piece lives just over that.
     */
    private static void circle(ClientLevel level, Vec3 feet, float r, long now) {
        Vec3 c = groundBelow(level, feet.add(0, 0.2, 0)).add(0, 0.03, 0);
        // The ring itself: a soft glow under a crisp, thin etched line.
        Flashes.ground(c, r, r, PALE, 0.35f, 3, now);
        // Kept lean: the circle is refreshed every other tick and the effect pool is shared with everything else.
        int seg = 32;
        for (int i = 0; i < seg; i++) {
            double t0 = Mth.TWO_PI * i / seg, t1 = Mth.TWO_PI * (i + 1) / seg;
            Flashes.beam(c.add(Math.cos(t0) * r, 0, Math.sin(t0) * r), c.add(Math.cos(t1) * r, 0, Math.sin(t1) * r), 0.035f, WHITE, 0.85f, 3, now);
            if (i % 3 == 0) {
                double ri = r * 0.93;
                Flashes.beam(c.add(Math.cos(t0) * ri, 0, Math.sin(t0) * ri), c.add(Math.cos(t1) * ri, 0, Math.sin(t1) * ri), 0.015f, PALE, 0.5f, 3, now);
            }
        }
        int marks = 18;
        double spin = (now % 360) * 0.004;
        for (int i = 0; i < marks; i++) {
            double t = Mth.TWO_PI * i / marks + spin;
            Vec3 dir = new Vec3(Math.cos(t), 0, Math.sin(t));
            double in = i % 2 == 0 ? 0.32 : 0.16;
            Flashes.beam(c.add(dir.scale(r - in)), c.add(dir.scale(r + 0.06)), i % 2 == 0 ? 0.03f : 0.018f, WHITE, 0.7f, 3, now);
        }
        // A rune-like inner band: short arcs every few marks.
        for (int i = 0; i < 6; i++) {
            double t0 = Mth.TWO_PI * i / 6 - spin * 2, t1 = t0 + 0.35;
            Vec3 a = c.add(Math.cos(t0) * r * 0.72, 0, Math.sin(t0) * r * 0.72);
            Vec3 b = c.add(Math.cos(t1) * r * 0.72, 0, Math.sin(t1) * r * 0.72);
            Flashes.beam(a, b, 0.02f, PALE, 0.5f, 3, now);
        }
    }

    /** The release: a sweep through the circle and cut lines hanging at different heights, then snapping. */
    private static void draw(ClientLevel level, Vec3 center, Vec3 d, float r, boolean perfect, long now) {
        int lines = perfect ? 12 : 7;
        Flashes.ripple(center, new Vec3(0, 1, 0), 0.3f, r, WHITE, perfect ? 0.9f : 0.7f, perfect ? 7 : 5, now);
        Flashes.flash(center, perfect ? 2.6f : 1.6f, 0.3f, WHITE, 1f, perfect ? 6 : 4, now);
        for (int i = 0; i < lines; i++) {
            double a = Mth.TWO_PI * i / lines + RNG.nextDouble() * 0.4;
            Vec3 dir = new Vec3(Math.cos(a), (RNG.nextDouble() - 0.5) * (perfect ? 0.9 : 0.5), Math.sin(a));
            Vec3 at = center.add(Math.cos(a + 1.2) * r * 0.45, (RNG.nextDouble() - 0.4) * (perfect ? 2.2 : 1.2), Math.sin(a + 1.2) * r * 0.45);
            cutLine(at, dir, r * (0.45f + RNG.nextFloat() * 0.35f), perfect ? 0.045f : 0.03f, (perfect ? 12 : 8) + RNG.nextInt(4), now + RNG.nextInt(2));
        }
        if (perfect) {
            // One tall stroke straight up through her: the cut that reaches above.
            Flashes.beam(center.add(0, -0.8, 0), center.add(0, 4.5, 0), 0.06f, WHITE, 1f, 8, now);
            sparks(level, center, Vec3.ZERO, q(20), 0.9, STEEL, 0.12f, 9);
        } else {
            sparks(level, center, Vec3.ZERO, q(10), 0.6, STEEL, 0.09f, 7);
        }
    }
}
