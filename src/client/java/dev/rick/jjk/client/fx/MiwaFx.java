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
 *   <li>the circle: a ring of plain white dust particles at her feet; whoever crosses it sets off a crit burst and the
 *       whole ring sends up end-rod sparks for the Perfect Draw's timing;</li>
 *   <li>no slash marks hang in the air: the sword's own trail (fading to clear over 0.2 s) draws every cut and thrust;
 *       the cut landing a beat after the draw is a flash and sparks (the Perfect Draw's carries the impact frame);</li>
 *   <li>the bite: a dull chock and a held strain on contact, then a flash and spray as the blade drives through;</li>
 *   <li>the scabbard as a solid lacquered silhouette turning end over end, its pull a taut line to her hand;</li>
 *   <li>afterimages for Passing Cut and Iai Step, the impact kit's heavy hit for the kick.</li>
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
            // Every M1 is a draw-cut: the draw as it starts, the click as it is slid home.
            case "miwa_m1_draw" -> sound("miwa_m1_draw", pos, 0.85f, 0.97f + RNG.nextFloat() * 0.08f);
            case "miwa_m1_sheath" -> sound("miwa_m1_sheath", pos, 0.8f, 0.98f + RNG.nextFloat() * 0.06f);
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
                // (The sword's own trail draws the cut: no mark is left hanging in the air.)
                sound("miwa_line", pos, 0.45f, 1f + RNG.nextFloat() * 0.05f);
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
                    Flashes.ground(groundBelow(level, end), 0.2f, 1.4f, GREY, 0.45f, 8, now);
                }
            }
            case "miwa_pass_cut" -> {
                sound("miwa_cut", pos, 1.1f, s > 1.1f ? 0.9f : 1.05f);
                if (drawn) snap(level, pos, d.add(0, 0.25, 0), 1.1f * s, now);
                if (mine || isAttackerClose(mc, pos)) ScreenEffects.shake(0.25f, 5);
            }
            case "miwa_pass_hit" -> victimFeedback(p, 0.55f);
            // Passing Cut from the stance: the delayed slashes catching up with them, one after another (scale: which
            // one), each a thin bright arc snapping across them at its own angle and gone; the last a cross cut.
            case "miwa_multislash", "miwa_multislash_last" -> {
                boolean last = p.id().endsWith("last");
                int k = Math.round(s);
                sound(last ? "miwa_cut" : "miwa_through", pos, last ? 1.1f : 0.7f, (last ? 0.95f : 1.15f) + RNG.nextFloat() * 0.1f);
                if (drawn) {
                    // Angles walk round the body so no two slashes cross the same way.
                    double ang = k * 2.4 + RNG.nextDouble() * 0.5;
                    slashArc(pos, d, ang, last ? 1.25f : 0.95f, now);
                    if (last) slashArc(pos, d, ang + Math.PI / 2, 1.25f, now);
                    sparks(level, pos, d.scale(-1).add(0, 0.2, 0), q(last ? 10 : 4), last ? 0.5 : 0.3, STEEL, 0.07f, 5);
                    if (last) Flashes.flash(pos, 1.3f, 0.25f, WHITE, 1f, 3, now);
                }
                victimFeedback(p, last ? 0.45f : 0.12f);
                if (last && (mine || isAttackerClose(mc, pos))) ScreenEffects.shake(0.3f, 5);
            }
            case "miwa_slash_hit" -> {}
            // --- 4: Piercing Thrust (the big lunge, the lodge, the kick off the blade) ---
            case "miwa_thrust" -> {
                // (The sword's own trail draws each thrust.)
                sound("miwa_thrust", pos, 0.8f, 0.95f + RNG.nextFloat() * 0.2f);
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
                    // Driven in to the hilt: a hard flash, and the point bursting out of their back in a spray.
                    Flashes.flash(pos, 1.4f, 0.3f, WHITE, 1f, 5, now);
                    sparks(level, pos.add(d.scale(0.4)), d, q(14), 0.5, STEEL, 0.08f, 6);
                    Flashes.ripple(pos.add(d.scale(0.35)), d, 0.1f, 0.9f, STEEL, 0.6f, 5, now);
                }
                victimFeedback(p, 0.45f);
                if (mine || isAttackerClose(mc, pos)) ScreenEffects.shake(0.3f, 5);
            }
            // The blade lodged in them, grinding: a low scrape and a few sparks where it sits.
            case "miwa_lodge" -> {
                sound("miwa_bite", pos, 0.45f, 0.6f + RNG.nextFloat() * 0.1f);
                if (drawn) sparks(level, pos.add(d.scale(-0.3)), d.scale(-1).add(0, 0.3, 0), q(3), 0.15, STEEL, 0.05f, 4);
                if (mine) ScreenEffects.shake(0.08f, 3);
            }
            // Ripped out by the kick, as its bite lets go (scale: ticks until then): a tearing yank, a spray flung back
            // toward her along the blade's way out, a flash.
            case "miwa_dislodge" -> {
                boolean close = mine || isAttackerClose(mc, pos);
                later(now + Math.max(0, Math.round(s)), () -> {
                    sound("miwa_yank", pos, 1.1f, 0.95f + RNG.nextFloat() * 0.1f);
                    if (lod > 0) {
                        Flashes.flash(pos, 1.2f, 0.25f, WHITE, 1f, 3, now + Math.round(s));
                        sparks(mc.level, pos.add(d.scale(0.3)), d.add(0, 0.25, 0), q(18), 0.75, STEEL, 0.09f, 7);
                        sparks(mc.level, pos, d.scale(-1).add(0, 0.4, 0), q(6), 0.3, WHITE, 0.07f, 5);
                    }
                    if (close) {
                        ScreenEffects.shake(0.45f, 7);
                        ScreenEffects.fovPunch(0.025f);
                    }
                });
            }
            // The foot planting on their chest: a heavy thud and the impact kit's heavy hit, an ink impact frame for whoever
            // is close (the blade comes out a beat later: miwa_dislodge).
            case "miwa_kick" -> {
                sound("miwa_kick", pos, 1.3f, 0.85f);
                if (drawn) ImpactKit.play("kit:hit_heavy:white", mc, level, pos, d, 1.1f * s, now);
                if (mine || isAttackerClose(mc, pos)) {
                    ImpactFrames.play(ImpactFrames.Style.INK, 0.6f);
                    ScreenEffects.shake(0.4f, 6);
                }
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

    /**
     * The snap: the cut landing on them a beat after the draw, a flash and sparks spraying across the blade's path (the
     * sword's own trail drew the cut itself; nothing is left hanging in the air).
     */
    static void snap(ClientLevel level, Vec3 center, Vec3 dir, float s, long now) {
        Vec3 blade = dev.rick.jjk.client.render.BladeTrail.cutDirection(center, 4.5);
        Vec3 d = blade != null ? blade : dir.lengthSqr() > 1e-4 ? dir.normalize() : new Vec3(1, 0, 0);
        Vec3 perp = d.cross(UP);
        if (perp.lengthSqr() < 1e-4) perp = new Vec3(1, 0, 0);
        perp = perp.normalize().cross(d).normalize();
        float half = 1.0f * s;
        Flashes.flash(center, 1.1f * s, 0.2f, WHITE, 1f, 3, now);
        for (int i = 0; i < q(10); i++) {
            Vec3 at = center.add(d.scale((RNG.nextDouble() * 2 - 1) * half));
            sparks(level, at, perp.scale(RNG.nextBoolean() ? 1 : -1).add(d.scale(0.4)), 1, 0.35 * s, STEEL, 0.07f, 5);
        }
    }

    /**
     * A slash snapping across a body: a thin arc of light about {@code size} blocks long through {@code c}, in the plane
     * square to {@code along} (the line she passed on), turned {@code ang} round it; thickest in the middle, gone in two
     * ticks.
     */
    private static void slashArc(Vec3 c, Vec3 along, double ang, float size, long now) {
        Vec3 a = along.lengthSqr() > 1e-4 ? along.normalize() : new Vec3(0, 0, 1);
        Vec3 u = a.cross(UP);
        if (u.lengthSqr() < 1e-4) u = new Vec3(1, 0, 0);
        u = u.normalize();
        Vec3 v = u.cross(a).normalize();
        Vec3 dir = u.scale(Math.cos(ang)).add(v.scale(Math.sin(ang)));
        // Bowed toward her a little, like a blade's path.
        Vec3 bow = a.scale(-0.18 * size);
        int seg = 8;
        Vec3 prev = null;
        for (int i = 0; i <= seg; i++) {
            double t = i / (double) seg * 2 - 1;
            Vec3 p = c.add(dir.scale(t * size * 0.5)).add(bow.scale(1 - t * t));
            if (prev != null) {
                float w = (float) (0.05 * (1 - Math.abs(t) * 0.8)) * size;
                Flashes.beam(prev, p, w, WHITE, 1f, 2, now);
                Flashes.beam(prev, p, w * 3.5f, PALE, 0.3f, 2, now);
            }
            prev = p;
        }
    }

    /** Something due on a later client tick (the bite's drive-through, the blade ripped out). */
    private record Due(long at, Runnable run) {}

    private static final java.util.List<Due> DUE = new java.util.ArrayList<>();

    private static void later(long at, Runnable r) {
        DUE.add(new Due(at, r));
    }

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
            Flashes.flash(pos, 0.35f, 0.15f, WHITE, 0.9f, ticks, now);
            sparks(level, pos, c.scale(-1), q(heavy ? 4 : 2), 0.12, STEEL, 0.05f, 4);
        }
        if (close) ScreenEffects.shake(heavy ? 0.3f : 0.18f, ticks + 2);
        later(now + ticks, () -> {
            sound("miwa_through", pos, heavy ? 1f : 0.85f, (heavy ? 0.9f : 1.02f) + RNG.nextFloat() * 0.1f);
            if (heavy) sound("miwa_cut", pos, 0.6f, 0.85f);
            if (lod > 0 && mc.level != null) contact(mc.level, pos, d, heavy ? 1.6f : 1.15f, now + ticks);
            if (close) ScreenEffects.fovPunch(heavy ? 0.02f : 0.01f);
        });
    }

    /** A blunt blow catching (the kick, the thrown scabbard): the same strain and hold, a thud, no cut. */
    private static void biteBlunt(Minecraft mc, FxPayload p, Vec3 pos, int ticks, long now) {
        dev.rick.jjk.client.anim.ClientAnimations.bite(p.entityId(), ticks * 50f - 15f, 130f, now);
        sound("miwa_bite", pos, 0.7f, 0.75f);
        boolean close = mc.player != null && (p.entityId() == mc.player.getId() || isAttackerClose(mc, pos));
        if (close) ScreenEffects.shake(0.25f, ticks + 2);
    }

    /** Runs what has come due (called every client tick). */
    public static void tick(Minecraft mc) {
        if (DUE.isEmpty() || mc.level == null) return;
        long now = mc.level.getGameTime();
        for (Due d : java.util.List.copyOf(DUE)) {
            // (One left far in the future came from another world's clock: dropped.)
            if (now < d.at() && d.at() - now < 40) continue;
            DUE.remove(d);
            if (now >= d.at()) d.run().run();
        }
    }

    /** A clean contact on a target (the M1s): a short line along the blade's path and a few sparks. */
    private static void contact(ClientLevel level, Vec3 pos, Vec3 d, float s, long now) {
        Vec3 blade = dev.rick.jjk.client.render.BladeTrail.cutDirection(pos, 4.0);
        if (blade != null) d = blade;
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
    private static final net.minecraft.core.particles.DustParticleOptions RING_DUST = new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(1f, 1f, 1f), 0.75f);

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
