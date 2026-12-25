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
 *   <li>Batto Circle: a fine etched ring on the ground (client/render/BattoCircleRenderer) that flares when someone
 *       crosses it; a Simple Domain flare when it turns a sure-hit aside;</li>
 *   <li>no slash marks hang in the air: each cut's slash is baked along the real blade path in its clip
 *       (client/render/BladeTrail); these add each move's own impact: the Perfect Draw's snap and impact frame, the
 *       thrust's point spray, Rising Moon's burst under the target, the rush's afterimages and its delayed reaction;</li>
 *   <li>the bite: a dull chock and a held strain on contact, then a flash and spray as the blade drives through.</li>
 * </ul>
 * Hit-confirmed pieces (the camera, the impact frames) come from effects the server sends only for connected hits.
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
            // --- 2: Batto Circle (the circle itself is client/render/BattoCircleRenderer, from the synced status) ---
            case "miwa_batto_start" -> {
                sound("miwa_stance", pos, 0.9f, 1f);
                dev.rick.jjk.client.render.BattoCircleRenderer.started(p.entityId(), s, now);
                if (drawn) {
                    // A puff of dust swept out from her feet as she sinks and plants them.
                    Vec3 g = groundBelow(level, feet(level, p, pos).add(0, 0.2, 0));
                    for (int i = 0; i < q(12); i++) {
                        double a = RNG.nextDouble() * Mth.TWO_PI;
                        level.addParticle(net.minecraft.core.particles.ParticleTypes.CLOUD, g.x + Math.cos(a) * 0.4, g.y + 0.1, g.z + Math.sin(a) * 0.4,
                                Math.cos(a) * 0.1, 0.01, Math.sin(a) * 0.1);
                    }
                    Flashes.ground(g.add(0, 0.05, 0), 0.4f, s, STEEL, 0.5f, 6, now);
                }
            }
            case "miwa_batto_end" -> {
                dev.rick.jjk.client.render.BattoCircleRenderer.ended(p.entityId(), now);
                if (s > 0.5f) sound("miwa_sheath", pos, 0.5f, 0.85f);
            }
            case "miwa_cross" -> {
                sound("miwa_cross", pos, 0.9f, 1f);
                dev.rick.jjk.client.render.BattoCircleRenderer.crossed(p.entityId(), now);
                if (drawn) {
                    Vec3 g = groundBelow(level, pos.add(0, 0.6, 0));
                    for (int i = 0; i < q(10); i++) {
                        level.addParticle(net.minecraft.core.particles.ParticleTypes.CRIT, g.x, g.y + 0.3, g.z, gauss(0.25), 0.15 + RNG.nextDouble() * 0.2, gauss(0.25));
                    }
                    Flashes.ripple(g.add(0, 0.05, 0), UP, 0.1f, 0.9f, WHITE, 0.8f, 5, now);
                }
            }
            case "miwa_simple_domain" -> {
                // A sure-hit turned aside: the circle flares where the domain's guarantee met it.
                sound("miwa_parry", pos, 0.8f, 0.7f);
                if (drawn) {
                    Vec3 g = groundBelow(level, pos.add(0, 0.4, 0)).add(0, 0.05, 0);
                    Flashes.ground(g, 1f, 4.2f, WHITE, 0.9f, 7, now);
                    Flashes.shock(g, UP, 0.5f, 4.4f, 0.14f, WHITE, PALE, 0.7f, 0.02f, 7, now);
                }
            }
            case "miwa_circle_break" -> {
                sound("miwa_cut", pos, 1f, 0.6f);
                if (drawn) {
                    Vec3 g = groundBelow(level, pos.add(0, 0.4, 0)).add(0, 0.05, 0);
                    Flashes.ground(g, 3.6f, 5.2f, GREY, 0.7f, 8, now);
                    burst(level, g.add(0, 0.1, 0), q(12), 0.15, Sprite.SMOKE, GREY, 0.4f, 14);
                }
                if (mine) ScreenEffects.shake(0.35f, 6);
            }
            // --- 1: Three-Beat Form (the cuts are the blade's baked slashes; these are each beat's sound and air) ---
            case "miwa_draw" -> sound("miwa_draw", pos, 0.9f, 1.05f + RNG.nextFloat() * 0.05f);
            case "miwa_beat" -> {
                int k = Math.round(s);
                // Each beat its own voice: a light swish, a quicker one back, the heavy third a deep whoosh.
                sound("miwa_swing", pos, k == 3 ? 1f : 0.8f, k == 1 ? 1.0f : k == 2 ? 1.12f : 0.82f);
                if (k == 3) sound("miwa_through", pos, 0.5f, 0.8f);
                if (drawn && k == 3) burst(level, groundBelow(level, pos).add(0, 0.1, 0), q(5), 0.1, Sprite.SMOKE, GREY, 0.3f, 10);
            }
            case "miwa_heavy_hit" -> {
                sound("miwa_cut", pos, 1.1f, 0.85f + RNG.nextFloat() * 0.06f);
                if (drawn) {
                    snap(level, pos, d.add(0, -0.4, 0), 1.25f, now);
                    Flashes.ripple(pos, d, 0.2f, 1.4f, STEEL, 0.6f, 5, now);
                }
                victimFeedback(p, 0.55f);
                if (mine || isAttackerClose(mc, pos)) ScreenEffects.shake(0.3f, 5);
            }
            // --- 1 in the stance: Perfect Draw ---
            case "miwa_perfect_still" -> {
                // The still beat: a held breath, the faint ring of the guard eased off the mouth.
                sound("miwa_sheath", pos, 0.35f, 1.5f);
                if (drawn) Flashes.ring(pos.add(d.scale(0.3)).add(0, -0.1, 0), 0.6f, 0.15f, WHITE, 0.6f, Math.max(3, Math.round(s)), now);
            }
            case "miwa_perfect_step" -> {
                sound("miwa_step", pos, 1f, 0.8f);
                if (drawn) {
                    silhouette(level, feet(level, p, pos), 0.6f, 8);
                    Flashes.ground(groundBelow(level, pos.add(0, 0.3, 0)).add(0, 0.05, 0), 0.2f, 1.6f, WHITE, 0.6f, 5, now);
                }
            }
            case "miwa_perfect" -> {
                stopTrail(p.entityId());
                sound("miwa_perfect", pos, 1.1f, 1f);
                if (drawn) release(level, feet(level, p, pos), s, false, now);
            }
            // The line the draw lays through someone: it hangs until the snap.
            case "miwa_line" -> sound("miwa_line", pos, 0.45f, 1f + RNG.nextFloat() * 0.05f);
            case "miwa_perfect_confirm" -> {
                boolean truly = s > 0.5f;
                if (drawn) release(level, feet(level, p, pos.subtract(d.scale(2))), 3.6f, truly, now);
                if (truly && mine) MiwaCamera.perfect(pos);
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
            // --- 3: Piercing Advance ---
            case "miwa_coil" -> sound("miwa_draw", pos, 0.7f, 0.85f);
            case "miwa_thrust" -> {
                sound("miwa_thrust", pos, 1f, 0.9f + RNG.nextFloat() * 0.1f);
                if (drawn) {
                    // Her body travels: afterimages strung back along the line she lunges down, dust kicked off her heel.
                    for (int i = 0; i < 3; i++) silhouette(level, feet(level, p, pos).subtract(d.scale(i * 0.6)), 0.55f - i * 0.12f, 6 + i * 2);
                    burst(level, groundBelow(level, pos).add(0, 0.1, 0), q(14), 0.22, Sprite.SMOKE, GREY, 0.45f, 14);
                    trail(p.entityId(), now, 5);
                    // The line of the point itself, the length of the lunge, and the air it goes through opening round it.
                    double far = s + 1.6;
                    Flashes.beam(pos, pos.add(d.scale(far)), 0.07f, WHITE, 1f, 8, now + 1);
                    Flashes.beam(pos, pos.add(d.scale(far)), 0.26f, PALE, 0.5f, 6, now + 1);
                    for (int i = 0; i < 3; i++) {
                        Flashes.airRing(pos.add(d.scale(1.2 + i * far * 0.3)), d, 0.15f, 1.25f - i * 0.3f, 0.1f, i == 0 ? WHITE : STEEL, 0.85f - i * 0.15f, 0.02f, 7, now + i);
                    }
                }
            }
            case "miwa_thrust_hit" -> {
                // A point, not an edge: a tight flash and a spray straight out through them.
                sound("miwa_thrust", pos, 0.9f, 1.25f);
                sound("miwa_bite", pos, 0.8f, 0.8f);
                if (drawn) {
                    Flashes.flash(pos, 1.5f, 0.2f, WHITE, 1f, 4, now);
                    sparks(level, pos.add(d.scale(0.4)), d, q(22), 0.85, STEEL, 0.1f, 8);
                    Flashes.beam(pos, pos.add(d.scale(3.2)), 0.1f, WHITE, 0.95f, 6, now);
                    Flashes.ripple(pos.add(d.scale(0.5)), d, 0.1f, 1.6f, STEEL, 0.9f, 6, now);
                }
                victimFeedback(p, 0.45f);
                if (mine || isAttackerClose(mc, pos)) ScreenEffects.shake(0.25f, 4);
            }
            case "miwa_advance_confirm" -> {
                if (mine) ScreenEffects.fovPunch(0.02f);
            }
            // --- 3 in the stance: Rising Moon ---
            case "miwa_rising" -> {
                sound("miwa_draw", pos, 1f, 1.15f);
                sound("miwa_swing", pos, 0.7f, 0.8f);
                if (drawn) Flashes.ripple(pos.add(0, -0.25, 0), UP, 0.2f, 1.4f, STEEL, 0.5f, 5, now);
            }
            case "miwa_rising_hit" -> {
                sound("miwa_cut", pos, 1f, 1.1f);
                if (drawn) snap(level, pos, new Vec3(d.x * 0.2, 1, d.z * 0.2), 1f, now);
                victimFeedback(p, 0.5f);
            }
            case "miwa_rising_burst" -> {
                // The circle answers under them: a ring bursting up from the ground at their feet, and a column of light.
                sound("miwa_through", pos, 0.9f, 0.75f);
                if (drawn) {
                    Vec3 g = groundBelow(level, pos.add(0, 0.5, 0)).add(0, 0.05, 0);
                    Flashes.shock(g, UP, 0.2f, 2.2f, 0.12f, WHITE, PALE, 0.85f, 1.6f, 6, now);
                    Flashes.beam(g, g.add(0, 3.2, 0), 0.08f, WHITE, 0.8f, 4, now);
                    Flashes.beam(g, g.add(0, 3.2, 0), 0.3f, PALE, 0.25f, 5, now);
                    burst(level, g.add(0, 0.1, 0), q(8), 0.12, Sprite.SMOKE, GREY, 0.35f, 12);
                }
                if (mine || isAttackerClose(mc, pos)) ScreenEffects.shake(0.25f, 5);
            }
            // --- 4: Crosscut Pursuit ---
            case "miwa_burst" -> {
                sound("miwa_step", pos, 1f, 0.85f);
                if (drawn) burst(level, groundBelow(level, pos.add(0, 0.3, 0)).add(0, 0.1, 0), q(8), 0.16, Sprite.SMOKE, GREY, 0.4f, 12);
            }
            case "miwa_crosscut" -> {
                int k = Math.round(s);
                sound("miwa_swing", pos, k == 3 ? 1f : 0.85f, k == 1 ? 1.05f : k == 2 ? 0.98f : 0.8f);
                if (k == 3) sound("miwa_through", pos, 0.6f, 0.85f);
                if (drawn && k == 2) silhouette(level, feet(level, p, pos), 0.45f, 6);
            }
            case "miwa_cross_hit" -> {
                sound("miwa_cut", pos, 0.8f, 1.1f + RNG.nextFloat() * 0.08f);
                if (drawn) contact(level, pos, d, 1.1f, now);
                victimFeedback(p, 0.3f);
            }
            case "miwa_crosscut_confirm" -> {
                if (mine) ScreenEffects.fovPunch(0.015f);
            }
            // --- 4 in the stance: Batto Rush ---
            case "miwa_rush_prep" -> {
                // The held pose: the circle drawn in tight round her and the air going still.
                sound("miwa_stance", pos, 0.8f, 0.8f);
                if (drawn) {
                    Vec3 g = groundBelow(level, feet(level, p, pos).add(0, 0.2, 0)).add(0, 0.05, 0);
                    Flashes.ground(g, 3.6f, 1.0f, WHITE, 0.6f, Math.max(4, Math.round(s)), now);
                }
            }
            case "miwa_rush_trail" -> {
                // Her body travelling fast: an afterimage every tick of the burst and the passes.
                if (drawn && s > 0.35f) silhouette(level, feet(level, p, pos), Math.min(0.7f, 0.25f + s * 0.25f), 6);
            }
            case "miwa_rush_cut" -> {
                int k = Math.round(s);
                sound("miwa_swing", pos, 0.85f, 1.1f + k * 0.04f);
                sound("miwa_step", pos, 0.6f, 1.2f);
            }
            case "miwa_rush_hit" -> {
                sound("miwa_through", pos, 0.7f, 1.15f + RNG.nextFloat() * 0.1f);
                if (drawn) {
                    Flashes.flash(pos, 0.7f, 0.1f, WHITE, 0.9f, 2, now);
                    sparks(level, pos, d.scale(-1), q(5), 0.35, STEEL, 0.06f, 4);
                }
                victimFeedback(p, 0.2f);
            }
            case "miwa_rush_confirm" -> {
                if (mine) MiwaCamera.rush(pos, s > 0.5f);
            }
            case "miwa_rush_finish" -> {
                sound("miwa_perfect", pos, 1.1f, 0.9f);
                if (drawn) release(level, feet(level, p, pos), 2.6f, false, now);
            }
            case "miwa_rush_finish_hit" -> {
                sound("miwa_cut", pos, 1.2f, 0.8f);
                if (drawn) {
                    snap(level, pos, d, 1.5f, now);
                    Flashes.flash(pos, 1.8f, 0.3f, WHITE, 1f, 4, now);
                }
                if (mine || isAttackerClose(mc, pos)) {
                    ImpactFrames.play(ImpactFrames.Style.INK, 0.7f);
                    ScreenEffects.shake(0.4f, 6);
                }
                victimFeedback(p, 0.6f);
            }
            // The cuts open on them, all at once, as her sword clicks home: every pass's slash flashes across them.
            case "miwa_rush_reaction" -> {
                sound("miwa_cut", pos, 1.3f, 0.7f);
                sound("miwa_through", pos, 1f, 0.9f);
                if (drawn) {
                    for (int i = 0; i < 4; i++) slashArc(pos, d, i * 0.85 + RNG.nextDouble() * 0.3, i == 3 ? 1.6f : 1.2f, now + i / 2);
                    Flashes.flash(pos, 2.2f, 0.4f, WHITE, 1f, 5, now);
                    sparks(level, pos, d.add(0, 0.3, 0), q(20), 0.8, STEEL, 0.09f, 7);
                }
                if (mine || isAttackerClose(mc, pos)) {
                    ImpactFrames.play(ImpactFrames.Style.INK, 1f);
                    ScreenEffects.shake(0.6f, 9);
                    ScreenEffects.fovPunch(0.04f);
                }
            }
            case "miwa_rush_reaction_hit" -> victimFeedback(p, 0.9f);
            // --- R in the stance: the parry ---
            case "miwa_parry_ready" -> sound("miwa_sheath", pos, 0.45f, 1.4f);
            case "miwa_parry_whiff" -> {}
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
            case "miwa_sheath" -> {
                sound("miwa_sheath", pos, 1f, 1f);
                if (drawn) Flashes.flash(pos.add(d.scale(0.25)).add(0, -0.1, 0), 0.45f, 0.08f, STEEL, 0.9f, 3, now);
            }
            // --- R: Iai Step ---
            case "miwa_step" -> {
                sound("miwa_step", pos, 0.9f, 1f + RNG.nextFloat() * 0.1f);
                if (drawn) {
                    // She is gone before the eye follows: herself left standing, a string of her after it, the air closing behind.
                    silhouette(level, pos.add(0, -0.9, 0), 0.9f, 14);
                    silhouette(level, pos.add(0, -0.9, 0), 0.7f, 10);
                    trail(p.entityId(), now, 6);
                    burst(level, groundBelow(level, pos).add(0, 0.1, 0), q(12), 0.16, Sprite.SMOKE, GREY, 0.4f, 14);
                    Vec3 side = d.cross(UP).normalize();
                    for (int i = 0; i < 4; i++) {
                        Vec3 a = pos.add(side.scale((i % 2 == 0 ? 1 : -1) * 0.22)).add(0, -0.65 + i * 0.42, 0);
                        Flashes.beam(a, a.add(d.scale(3.4 - i % 2 * 0.7)), 0.05f, i % 2 == 0 ? WHITE : PALE, 0.8f, 6, now + i % 2);
                    }
                    Flashes.airRing(pos, d, 0.2f, 1.1f, 0.09f, STEEL, 0.8f, 0.02f, 7, now);
                }
            }
            case "miwa_step_dodge" -> {
                sound("miwa_step", pos, 1f, 1.3f);
                if (drawn) Flashes.flash(pos, 1.0f, 0.2f, STEEL, 0.7f, 4, now);
            }
            // --- G: Absolute Batto Circle (the ring and its marks: client/render/BattoCircleRenderer) ---
            case "miwa_abs_start" -> {
                dev.rick.jjk.client.render.BattoCircleRenderer.absolute(p.entityId(), s, now);
                sound("miwa_draw", pos, 0.6f, 1.25f);
                // The click as it is slammed home (6 ticks in, on the clip) is what throws the ring open.
                later(now + 5, () -> {
                    sound("miwa_abs_start", pos, 1.2f, 1f);
                    sound("miwa_sheath", pos, 1f, 0.9f);
                    if (!drawn) return;
                    Vec3 g = groundBelow(level, feet(level, p, pos).add(0, 0.2, 0)).add(0, 0.05, 0);
                    Flashes.flash(pos.add(0, -0.1, 0), 0.7f, 0.1f, WHITE, 1f, 3, now + 5);
                    Flashes.shock(g, UP, 0.4f, s * 1.25f, 0.16f, WHITE, PALE, 0.9f, 0.02f, 8, now + 5);
                    Flashes.ground(g, 0.6f, s, WHITE, 0.8f, 8, now + 5);
                    burst(level, g.add(0, 0.1, 0), q(14), 0.22, Sprite.SMOKE, GREY, 0.4f, 14);
                });
                if (mine) ScreenEffects.shake(0.25f, 5);
            }
            case "miwa_abs_store" -> {
                int cuts = (int) Math.round(dir.x), max = (int) Math.round(dir.y);
                dev.rick.jjk.client.render.BattoCircleRenderer.stored(p.entityId(), cuts, max, now);
                // A tick for each, climbing as they mount up.
                sound("miwa_abs_store", pos, 0.6f, 0.8f + 0.06f * cuts);
                if (cuts == dev.rick.jjk.config.JJKConfig.get().miwa.absGuardBreakCuts) {
                    sound("miwa_line", pos, 0.8f, 1.1f);
                    if (drawn) Flashes.shock(groundBelow(level, pos.add(0, 0.4, 0)).add(0, 0.05, 0), UP, s * 0.7f, s * 1.15f, 0.12f, GOLD, GOLD, 0.9f, 0.02f, 8, now);
                }
            }
            case "miwa_abs_state" -> dev.rick.jjk.client.render.BattoCircleRenderer.state(p.entityId(), (int) Math.round(dir.x), (float) dir.y, (float) dir.z, now);
            case "miwa_abs_cut" -> {
                sound("miwa_swing", pos, 0.8f, 1.2f + RNG.nextFloat() * 0.08f);
                sound("miwa_m1_sheath", pos, 0.5f, 1.1f);
                if (drawn) slashArc(pos, d, RNG.nextDouble() * 0.8 - 0.4, 2.2f, now);
            }
            case "miwa_abs_cut_hit" -> {
                sound("miwa_through", pos, 0.8f, 1.1f);
                if (drawn) contact(level, pos, d, 1.1f, now);
                victimFeedback(p, 0.3f);
            }
            case "miwa_bounce" -> {
                // A small beam or bolt batted back down the way it came (dir reaches all the way to whoever fired it).
                sound("miwa_parry", pos, 1f, 1.2f);
                if (drawn) {
                    Vec3 to = pos.add(dir);
                    Flashes.beam(pos, to, 0.09f, WHITE, 1f, 4, now);
                    Flashes.beam(pos, to, 0.32f, PALE, 0.4f, 6, now);
                    Flashes.flash(pos, 1.4f, 0.2f, WHITE, 1f, 4, now);
                    sparks(level, pos, d, q(10), 0.6, STEEL, 0.08f, 6);
                }
            }
            case "miwa_abs_warn" -> {
                // Everything goes still: the ring draws one breath in toward her.
                sound("miwa_stance", pos, 1f, 0.7f);
                sound("miwa_sheath", pos, 0.4f, 1.5f);
                if (drawn) {
                    float[] col = dir.x >= dev.rick.jjk.config.JJKConfig.get().miwa.absGuardBreakCuts ? GOLD : WHITE;
                    Vec3 g = groundBelow(level, pos.add(0, 0.3, 0)).add(0, 0.05, 0);
                    Flashes.ground(g, s, 0.4f, col, 0.9f, 8, now);
                    Flashes.shock(g, UP, s, 0.6f, 0.1f, col, PALE, 0.8f, 0.02f, 8, now);
                }
            }
            case "miwa_abs_dash" -> {
                dev.rick.jjk.client.render.BattoCircleRenderer.letGo(p.entityId());
                sound("miwa_step", pos, 1.1f, 0.75f);
                if (drawn) {
                    silhouette(level, feet(level, p, pos), 0.7f, 9);
                    Vec3 g = groundBelow(level, pos).add(0, 0.05, 0);
                    Flashes.shock(g, UP, 0.2f, 2.2f, 0.12f, WHITE, PALE, 0.8f, 0.02f, 6, now);
                    burst(level, g.add(0, 0.1, 0), q(10), 0.2, Sprite.SMOKE, GREY, 0.45f, 14);
                }
                trail(p.entityId(), now, 16);
            }
            case "miwa_abs_release" -> {
                int cuts = (int) Math.round(dir.x);
                float r = (float) dir.y;
                boolean heavy = cuts >= dev.rick.jjk.config.JJKConfig.get().miwa.absGuardBreakCuts;
                stopTrail(p.entityId());
                dev.rick.jjk.client.render.BattoCircleRenderer.letGo(p.entityId());
                sound("miwa_abs_release", pos, 1.3f, heavy ? 0.9f : 1f);
                sound("miwa_perfect", pos, 0.8f, 0.85f);
                if (drawn) {
                    release(level, feet(level, p, pos), r, heavy, now);
                    // Every stored cut goes out at once, each its own stroke of the ring.
                    for (int i = 0; i < Math.min(cuts, q(12)); i++) {
                        double a = Mth.TWO_PI * (i + RNG.nextDouble() * 0.5) / Math.max(1, cuts);
                        Vec3 at = pos.add(Math.cos(a) * r * 0.6, RNG.nextDouble() * 0.8 - 0.3, Math.sin(a) * r * 0.6);
                        slashArc(at, UP.scale(0.6).add(Math.cos(a), 0, Math.sin(a)), a, r * 0.8f, now + i / 4);
                    }
                    Vec3 g = groundBelow(level, pos).add(0, 0.05, 0);
                    Flashes.shock(g, UP, r * 0.3f, r * 1.15f, 0.2f, heavy ? GOLD : WHITE, PALE, 1f, 0.02f, 7, now);
                    burst(level, g.add(0, 0.1, 0), q(18), 0.3, Sprite.SMOKE, GREY, 0.5f, 16);
                }
                if (mine || isAttackerClose(mc, pos)) ScreenEffects.shake(0.5f, 8);
            }
            case "miwa_abs_hit" -> {
                sound("miwa_cut", pos, 1.3f, 0.75f);
                sound("miwa_through", pos, 1f, 0.85f);
                if (drawn) {
                    snap(level, pos, d.add(0, 0.2, 0), 1.6f, now);
                    Flashes.flash(pos, 2.0f, 0.4f, WHITE, 1f, 4, now);
                }
                if (mine || isAttackerClose(mc, pos)) {
                    ImpactFrames.play(ImpactFrames.Style.INK, 0.8f);
                    ScreenEffects.shake(0.45f, 7);
                }
                victimFeedback(p, 0.9f);
            }
            case "miwa_abs_lock" -> {
                sound("miwa_line", pos, 0.8f, 1.2f);
                if (drawn && mine) {
                    Flashes.ring(pos, 2.4f, 0.7f, GOLD, 1f, Math.max(6, Math.round(s)), now);
                    Flashes.ring(pos, 1.6f, 0.5f, WHITE, 0.8f, Math.max(5, Math.round(s) - 2), now);
                }
            }
            case "miwa_abs_end" -> {
                dev.rick.jjk.client.render.BattoCircleRenderer.absoluteEnded(p.entityId());
                stopTrail(p.entityId());
            }
            case "miwa_abs_shatter" -> {
                dev.rick.jjk.client.render.BattoCircleRenderer.letGo(p.entityId());
                sound("miwa_abs_shatter", pos, 1.4f, 1f);
                if (drawn) {
                    // The ring breaks into pieces that are flung up and out.
                    Vec3 g = groundBelow(level, pos.add(0, 0.3, 0)).add(0, 0.06, 0);
                    for (int i = 0; i < q(24); i++) {
                        double a = Mth.TWO_PI * i / 24.0, b = a + 0.12 + RNG.nextDouble() * 0.12;
                        Vec3 from = g.add(Math.cos(a) * s, 0, Math.sin(a) * s), to = g.add(Math.cos(b) * s, 0.1 + RNG.nextDouble() * 0.7, Math.sin(b) * s);
                        Flashes.beam(from, to, 0.06f, i % 3 == 0 ? GOLD : WHITE, 1f, 5 + RNG.nextInt(5), now);
                        sparks(level, from, new Vec3(Math.cos(a), 0.9, Math.sin(a)), 1, 0.5, STEEL, 0.1f, 9);
                    }
                    Flashes.shock(g, UP, s, s * 1.7f, 0.2f, WHITE, PALE, 1f, 0.02f, 8, now);
                    Flashes.flash(pos.add(d.scale(0.7)).add(0, 1.1, 0), 2.6f, 0.5f, WHITE, 1f, 5, now);
                }
                if (mine || isAttackerClose(mc, pos)) {
                    ImpactFrames.play(ImpactFrames.Style.INK, 0.8f);
                    ScreenEffects.shake(0.6f, 9);
                }
            }
            case "miwa_abs_return" -> {
                sound("miwa_abs_release", pos, 1.1f, 1.1f);
                if (drawn) {
                    release(level, feet(level, p, pos), 3f, true, now);
                    Flashes.ripple(pos, d, 0.4f, 3f, WHITE, 0.9f, 6, now);
                }
            }
            case "miwa_return_slash" -> {
                // The slash flying back: a tall crescent, square to its flight, with a tail behind it.
                if (drawn) {
                    slashArc(pos, d, Math.PI / 2 - 0.35, 5.5f, now);
                    slashArc(pos.subtract(d.scale(0.6)), d, Math.PI / 2 - 0.35, 4.6f, now);
                    slashArc(pos.subtract(d.scale(1.4)), d, Math.PI / 2 - 0.35, 3.4f, now);
                    Flashes.flash(pos, 1.4f, 0.4f, PALE, 0.6f, 3, now);
                    Flashes.beam(pos.subtract(d.scale(3)), pos, 0.2f, PALE, 0.5f, 4, now);
                }
            }
            // --- A beam on the blade ---
            case "miwa_deflect" -> {
                sound("miwa_deflect", pos, 1.5f, 1f);
                if (drawn) {
                    float[] col = kind(s);
                    Flashes.flash(pos, 3.2f, 0.6f, WHITE, 1f, 5, now);
                    Flashes.flash(pos, 4.5f, 1.2f, col, 0.7f, 8, now);
                    Flashes.ripple(pos, d, 0.4f, 4.5f, col, 0.9f, 8, now);
                    sparks(level, pos, d, q(26), 0.9, GOLD, 0.12f, 9);
                    burst(level, groundBelow(level, pos).add(0, 0.1, 0), q(14), 0.3, Sprite.SMOKE, GREY, 0.5f, 16);
                }
                if (mine || isAttackerClose(mc, pos)) {
                    ImpactFrames.play(ImpactFrames.Style.INK, 1f);
                    ScreenEffects.shake(0.7f, 10);
                }
            }
            case "miwa_beam_stop" -> dev.rick.jjk.client.clash.BeamClashClient.stop(p.entityId(), s, now + 8);
            case "miwa_deflect_tilt" -> {
                dev.rick.jjk.client.render.MiwaDeflects.tilt(p.entityId(), (float) dir.x, (float) dir.y, dir.z, now);
                if (now % 6 == 0) sound("miwa_deflect_loop", pos, 0.9f, 0.95f + RNG.nextFloat() * 0.1f);
                if (drawn) {
                    sparks(level, pos, gaussian().normalize(), q(4), 0.7, now % 2 == 0 ? GOLD : STEEL, 0.09f, 6);
                    Flashes.flash(pos, 1.1f + RNG.nextFloat() * 0.5f, 0.4f, kind(s), 0.7f, 2, now);
                    Flashes.flash(pos, 0.5f, 0.2f, WHITE, 1f, 2, now);
                }
                if (mine) ScreenEffects.shake(0.15f, 2);
            }
            // Where it is going, or (Purple, still held: scale 0) where it would go. Hers alone.
            case "miwa_deflect_aim" -> {
                if (mine) for (int i = 0; i < 12; i++) {
                    Vec3 a = pos.add(d.scale(1.5 + i * 2.2));
                    Flashes.beam(a, a.add(d.scale(1.1)), 0.05f, s < 0.5f ? WHITE : GOLD, 0.8f - i * 0.05f, 2, now);
                }
            }
            case "miwa_deflect_beam" -> {
                if (dev.rick.jjk.client.render.MiwaDeflects.beam(p.entityId(), pos, dir, Math.round(s), now)) {
                    sound("miwa_deflect", pos, 1.2f, 0.75f);
                    if (drawn) Flashes.ripple(pos, d, 0.4f, 3.5f, kind(s), 0.9f, 7, now);
                }
                if (drawn) {
                    Vec3 end = pos.add(dir);
                    sparks(level, end, d.scale(-1), q(5), 0.7, kind(s), 0.12f, 8);
                    if (now % 3 == 0) Flashes.flash(end, 2.4f, 0.8f, kind(s), 0.8f, 5, now);
                }
            }
            case "miwa_deflect_throw" -> {
                dev.rick.jjk.client.render.BattoCircleRenderer.letGo(p.entityId());
                sound("miwa_abs_release", pos, 1.1f, 1.2f);
                sound("miwa_deflect", pos, 1f, 1.2f);
                if (drawn) {
                    Flashes.flash(pos, 2.6f, 0.4f, WHITE, 1f, 4, now);
                    Flashes.ripple(pos, d, 0.4f, 4f, kind(s), 0.9f, 7, now);
                    sparks(level, pos, d, q(18), 1.0, STEEL, 0.1f, 8);
                }
                if (mine) ScreenEffects.shake(0.4f, 6);
            }
            case "miwa_deflect_end" -> dev.rick.jjk.client.render.MiwaDeflects.end(p.entityId());
            default -> {}
        }
    }

    /** The colour of the beam on her blade (AbsoluteDeflect: pink, blue, purple, the rifle's violet). */
    private static float[] kind(float s) {
        return switch (Math.round(s)) {
            case 1 -> new float[] {0.3f, 0.6f, 1f};
            case 2 -> new float[] {0.62f, 0.25f, 1f};
            case 3 -> new float[] {0.75f, 0.4f, 1f};
            default -> new float[] {1f, 0.45f, 0.95f};
        };
    }

    private static Vec3 gaussian() {
        return new Vec3(RNG.nextGaussian(), RNG.nextGaussian() + 0.4, RNG.nextGaussian());
    }

    /** Whoever is running someone down (entity id, until when): afterimages behind them every tick. */
    private static final java.util.Map<Integer, Long> TRAILS = new java.util.HashMap<>();

    private static void trail(int id, long now, int ticks) {
        TRAILS.put(id, now + ticks);
    }

    private static void stopTrail(int id) {
        TRAILS.remove(id);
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

    /** Runs what has come due (called every client tick). */
    public static void tick(Minecraft mc) {
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        TRAILS.entrySet().removeIf(t -> {
            Entity e = mc.level.getEntity(t.getKey());
            if (e == null || now > t.getValue() || t.getValue() - now > 40) return true;
            silhouette(mc.level, e.position(), 0.5f, 7);
            return false;
        });
        if (DUE.isEmpty()) return;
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
            Flashes.shock(c, UP, 0.5f, r * 1.7f, 0.18f, WHITE, PALE, 0.8f, 0.02f, 8, now);
            Flashes.beam(feet.add(0, -0.2, 0), feet.add(0, 4.4, 0), 0.05f, WHITE, 0.9f, 4, now + 1);
        }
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
