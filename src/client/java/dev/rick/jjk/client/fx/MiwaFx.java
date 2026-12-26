package dev.rick.jjk.client.fx;

import dev.rick.jjk.client.anim.HandPos;
import dev.rick.jjk.client.particle.EnergyParticle.Sprite;
import dev.rick.jjk.client.render.BattoCircleRenderer;
import dev.rick.jjk.client.render.BladeTrail;
import dev.rick.jjk.client.render.Flashes;
import dev.rick.jjk.client.render.MiwaSpectacle;
import dev.rick.jjk.client.render.MiwaStalk;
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
    /** Evening Moon's light. */
    static final float[] MOON = {1f, 0.95f, 0.8f};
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
                if (drawn) {
                    int hold = Math.max(3, Math.round(s));
                    Vec3 mouth = pos.add(d.scale(0.3)).add(0, -0.1, 0);
                    Flashes.ring(mouth, 0.6f, 0.15f, WHITE, 0.6f, hold, now);
                    // The air drawn in to the scabbard's mouth, and a glint on the guard as it reaches it.
                    implode(level, mouth, 2.6, q(16), STEEL, 0.09f, hold);
                    glint(mouth, 1.2f, now + hold - 2);
                }
                if (mine || near(mc, pos, 7)) ScreenEffects.tint(0x70000208, Math.max(3, Math.round(s)));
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
                if (drawn) {
                    release(level, feet(level, p, pos), s, false, now);
                    MiwaSpectacle.drawCut(pos.add(0, 0.1, 0), d, s, 0.16, spent(p.entityId(), now) >= breakAt(), now, 8);
                    sparks(level, pos.add(d.scale(s * 0.6)), d, q(14), 0.8, STEEL, 0.09f, 7);
                }
            }
            // The line the draw lays through someone: it hangs until the snap.
            case "miwa_line" -> sound("miwa_line", pos, 0.45f, 1f + RNG.nextFloat() * 0.05f);
            case "miwa_perfect_confirm" -> {
                boolean truly = s > 0.5f;
                // (From the ultimate there is no ring on the ground: the cut is all of it.)
                if (drawn && spent(p.entityId(), now) == 0) release(level, feet(level, p, pos.subtract(d.scale(2))), 3.6f, truly, now);
                if (truly) {
                    int cuts = spent(p.entityId(), now), wait = dev.rick.jjk.config.JJKConfig.get().miwa.absCutWait, gap = dev.rick.jjk.config.JJKConfig.get().miwa.absCutGap;
                    boolean gold = cuts >= breakAt(), close = mine || near(mc, pos, 7);
                    if (drawn) {
                        // One line right across the world, dead still until the snap; then every cut she had kept, one after another.
                        Vec3 side = d.cross(UP).normalize();
                        MiwaSpectacle.worldCut(pos, side.add(0, 0.22, 0), cuts > 0 ? 13 : 9, 2, gold, now);
                        if (cuts > 0) {
                            // (One for each of the server's own hits: absCutWait, absCutGap.)
                            MiwaSpectacle.flurry(pos, cuts, 2.6f, gold, now + wait, gap);
                            for (int i = 0; i < cuts; i++) {
                                float pitch = 1.05f + 0.04f * i;
                                later(now + wait + i * gap, () -> {
                                    sound("miwa_swing", pos, 0.6f, pitch);
                                    if (close) ScreenEffects.shake(0.2f, 3);
                                });
                            }
                            Vec3 far = pos.add(d.scale(1.5));
                            later(now + wait + cuts * gap, () -> burstOpen(level, pos, far, 3.4f, gold, mc));
                        }
                        Vec3 g = groundBelow(level, pos).add(0, 0.05, 0);
                        MiwaSpectacle.gash(g.subtract(side.scale(4)), g.add(side.scale(4)), 0.13f, gold, now + 2, 26);
                    }
                    if (mine || near(mc, pos, 7)) ScreenEffects.tint(0x8C000208, 3);
                    if (mine) MiwaCamera.perfect(pos, cuts > 0, (wait + cuts * gap + 8) * 50);
                }
            }
            case "miwa_snap", "miwa_perfect_snap" -> {
                boolean perfect = p.id().equals("miwa_perfect_snap");
                sound("miwa_cut", pos, perfect ? 1.2f : 1f, perfect ? 0.85f : 1.05f + RNG.nextFloat() * 0.08f);
                if (drawn) snap(level, pos, d.add(0, 0.12, 0), perfect ? 1.4f : 1f, now);
                if (drawn && perfect) {
                    MiwaSpectacle.grind(pos, null, 40, 0.7, 3, now);
                    for (int i = -2; i <= 2; i++) sparks(level, pos.add(d.scale(i * 0.9)), UP.scale(i % 2 == 0 ? 1 : -0.6).add(d.scale(i * 0.3)), q(7), 0.8, STEEL, 0.1f, 9);
                    Flashes.shock(pos, d, 0.3f, 3.2f, 0.12f, WHITE, PALE, 1f, 0.02f, 7, now);
                }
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
            // --- 2: Evening Moon: the flash at the crouch, the click, and only then the cut ---
            case "miwa_moon_slip" -> {
                sound("miwa_step", pos, 0.8f, 1.05f);
                if (drawn) {
                    // Only the dust her back foot throws out behind her, low to the ground.
                    Vec3 g = groundBelow(level, pos).add(d.scale(-0.4)).add(0, 0.08, 0);
                    for (int i = 0; i < q(10); i++) {
                        level.addParticle(net.minecraft.core.particles.ParticleTypes.CLOUD, g.x + gauss(0.12), g.y, g.z + gauss(0.12),
                                -d.x * 0.18 + gauss(0.05), 0.015, -d.z * 0.18 + gauss(0.05));
                    }
                }
            }
            case "miwa_moon" -> {
                sound("miwa_m1_draw", pos, 0.8f, 1.35f);
                if (drawn) {
                    // A low crescent hung in front of her, thin and still, and a glint where the steel showed.
                    MiwaSpectacle.arcCut(pos.add(0, -0.05, 0), d, s * 0.72f, 0.05, 1.25, MOON, now, 7);
                    Flashes.flash(pos.add(d.scale(0.45)).add(0, 0.05, 0), 0.5f, 0.05f, MOON, 0.9f, 3, now);
                }
            }
            case "miwa_moon_click" -> {
                sound("miwa_sheath", pos, 1f, 1.12f);
                if (s > 0.5f) sound("miwa_line", pos, 0.4f, 1.1f);
            }
            case "miwa_moon_hit" -> {
                sound("miwa_cut", pos, 1f, 1.05f + RNG.nextFloat() * 0.06f);
                if (drawn) {
                    Vec3 side = d.cross(UP).normalize();
                    // One level line through the waist, where the crescent hung; sparks off its far end.
                    Vec3 at = pos.add(0, -0.15, 0);
                    MiwaSpectacle.streak(at.subtract(side.scale(1.5)), at.add(side.scale(1.5)), 0.07f, now, 6);
                    sparks(level, at.add(side.scale(0.4)), side, q(14), 0.7, MOON, 0.08f, 8);
                }
                victimFeedback(p, 0.45f);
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
                    scrape(p.entityId(), () -> striker(mc, p.entityId(), at), d, 34, 0.85, 4, now);
                }
                sound("miwa_through", pos, 0.8f, 0.7f);
                // (In the ultimate these come thick and fast: the weight is in the shake there, never a strobe of frames.)
                boolean ring = BattoCircleRenderer.absolute(p.entityId());
                if (mine || isAttackerClose(mc, pos)) {
                    if (!ring) ImpactFrames.play(ImpactFrames.Style.INK, 0.6f);
                    ScreenEffects.shake(ring ? 0.4f : 0.6f, 8);
                    ScreenEffects.fovPunch(ring ? 0.02f : 0.045f);
                }
            }
            case "miwa_reflect" -> {
                sound("miwa_parry", pos, 1f, 1.25f);
                sound("miwa_through", pos, 0.7f, 0.85f);
                if (drawn) {
                    snap(level, pos, d.add(0, 0.6, 0), 0.9f, now);
                    scrape(p.entityId(), () -> pos, d, 28, 0.8, 3, now);
                }
                if (mine) {
                    ScreenEffects.shake(0.4f, 7);
                    ScreenEffects.fovPunch(0.025f);
                }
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
                    // The push off the back foot, and the air closing behind her.
                    ClientFx.kickOff(level, pos, d, 1.2f, now);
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
                    // The click, the steel ringing off it, and under them the ground taking the weight of the whole ring.
                    sound("miwa_abs_start", pos, 1.4f, 1f);
                    sound("miwa_sheath", pos, 1.2f, 0.8f);
                    sound("miwa_abs_open", pos, 1.6f, 1f);
                    if (mine || near(mc, pos, 12)) ScreenEffects.shake(0.55f, 10);
                    if (mine) ScreenEffects.fovPunch(-0.05f);
                    if (!drawn) return;
                    Vec3 g = groundBelow(level, pos).add(0, 0.06, 0);
                    Flashes.ground(g, 0.4f, s * 1.9f, WHITE, 0.9f, 9, now + 5);
                    Flashes.shock(g.add(0, 0.05, 0), UP, 0.4f, s * 1.5f, 0.5f, STEEL, PALE, 0.8f, 0.1f, 10, now + 5);
                    // Dust thrown out along the ring as it stops, all the way round.
                    // (Not for her: in her dark it would only be holes in the ring.)
                    for (int i = 0; i < (mine ? 0 : q(40)); i++) {
                        double a = Mth.TWO_PI * i / q(40);
                        Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a)), at = g.add(out.scale(s * 0.92));
                        ClientFx.add(level, at, out.scale(0.07).add(0, 0.03, 0), Sprite.SMOKE, GREY, 0.45f, 0.25f, 0.9f, 16 + RNG.nextInt(8));
                        if (i % 2 == 0) crumbs(level, at, out.scale(0.08), 1, 0.12);
                    }
                    Flashes.flash(pos.add(0, -0.1, 0), 0.7f, 0.1f, WHITE, 1f, 3, now + 5);
                });
                if (mine) ScreenEffects.shake(0.25f, 5);
            }
            case "miwa_abs_eyes" -> {
                dev.rick.jjk.client.render.BattoCircleRenderer.shut(p.entityId(), now + Math.round(s));
                if (mine) dev.rick.jjk.client.render.BattoDark.shut(now, Math.round(s));
                // Two heartbeats in the dark.
                sound("miwa_abs_pulse", pos, 1f, 0.8f);
                later(now + 10, () -> sound("miwa_abs_pulse", pos, 0.8f, 0.75f));
            }
            case "miwa_abs_store" -> {
                int cuts = (int) Math.round(dir.x), max = (int) Math.round(dir.y);
                dev.rick.jjk.client.render.BattoCircleRenderer.stored(p.entityId(), cuts, max, now);
                if (mine) ScreenEffects.shake(0.18f + 0.02f * cuts, 5);
                // A tick for each, climbing as they mount up.
                sound("miwa_abs_store", pos, 0.6f, 0.8f + 0.06f * cuts);
                if (cuts == dev.rick.jjk.config.JJKConfig.get().miwa.absGuardBreakCuts) {
                    sound("miwa_line", pos, 0.8f, 1.1f);
                    if (mine || near(mc, pos, 7)) ScreenEffects.shake(0.35f, 7);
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
                if (drawn) Flashes.flash(pos, 0.7f, 0.2f, WHITE, 0.9f, 3, now);
                victimFeedback(p, 0.3f);
            }
            case "miwa_bounce" -> {
                // A small beam or bolt batted back down the way it came (dir reaches all the way to whoever fired it).
                sound("miwa_parry", pos, 1f, 1.2f);
                if (drawn) {
                    Vec3 to = pos.add(dir);
                    // A white streak all the way back.
                    MiwaSpectacle.streak(pos, to, 0.2f, now, 9);
                    scrape(p.entityId(), () -> pos.add(d.scale(0.8)), d, 34, 1.0, 4, now);
                    Flashes.beam(pos, to, 0.09f, WHITE, 1f, 4, now);
                    Flashes.beam(pos, to, 0.32f, PALE, 0.4f, 6, now);
                    Flashes.flash(pos, 1.4f, 0.2f, WHITE, 1f, 4, now);
                }
                if (mine) {
                    ScreenEffects.shake(0.5f, 8);
                    ScreenEffects.fovPunch(0.035f);
                }
            }
            case "miwa_abs_warn" -> {
                // Everything goes still.
                sound("miwa_stance", pos, 1f, 0.7f);
                spend(p.entityId(), now);
                if (mine || near(mc, pos, 7)) ScreenEffects.tint(0x60000208, 7);
                sound("miwa_sheath", pos, 0.4f, 1.5f);
            }
            case "miwa_abs_dash" -> {
                spend(p.entityId(), now);
                dev.rick.jjk.client.render.BattoCircleRenderer.letGo(p.entityId());
                sound("miwa_step", pos, 1.1f, 0.75f);
                if (drawn) {
                    silhouette(level, feet(level, p, pos), 0.7f, 9);
                    Vec3 g = groundBelow(level, pos).add(0, 0.05, 0);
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
                    // Every stored cut goes out at once, each its own stroke of the ring.
                    for (int i = 0; i < 3; i++) {
                        double a = Mth.TWO_PI * i / 3;
                        MiwaSpectacle.drawCut(pos.add(0, -0.1 + 0.15 * i, 0), new Vec3(Math.cos(a), 0, Math.sin(a)), r, 0.12 * (i - 1), heavy, now, 9);
                    }
                    for (int i = 0; i < Math.min(cuts, q(12)); i++) {
                        double a = Mth.TWO_PI * (i + RNG.nextDouble() * 0.5) / Math.max(1, cuts);
                        Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
                        MiwaSpectacle.flurry(pos.add(out.scale(r * 0.6)).add(0, RNG.nextDouble() * 0.8 - 0.3, 0), 1, r * 0.45f, heavy, now + i / 4, 1);
                    }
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
                int carried = MiwaSpectacle.arrived(pos);
                if (carried >= 0) {
                    // Their own ultimate, come home.
                    sound("miwa_abs_shatter", pos, 1.3f, 0.8f);
                    sound("miwa_abs_release", pos, 1.2f, 0.8f);
                    if (drawn) {
                        Vec3 side = d.cross(UP).lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : d.cross(UP).normalize();
                        MiwaSpectacle.worldCut(pos, side.scale(0.55).add(0, 0.85, 0), 9, 2, true, now);
                        MiwaSpectacle.worldCut(pos, side.scale(0.8).add(0, -0.6, 0), 9, 2.5f, true, now + 1);
                        MiwaSpectacle.flurry(pos, 4 + carried, 3f, true, now + 2, 0.6f);
                        burstOpen(level, pos, pos.add(d.scale(5)), 5f, true, mc);
                        later(now + 4 + Math.round((4 + carried) * 0.6f), () -> burstOpen(level, pos, pos.add(d.scale(3)), 4f, true, mc));
                    }
                }
                if (mine || isAttackerClose(mc, pos) || carried >= 0 && near(mc, pos, 14)) {
                    ImpactFrames.play(carried >= 0 ? ImpactFrames.Style.NEGATIVE : ImpactFrames.Style.INK, carried >= 0 ? 1.6f : 0.8f);
                    ScreenEffects.shake(0.45f, 7);
                }
                victimFeedback(p, 0.9f);
            }
            case "miwa_abs_lock" -> {
                // The slow Perfect Draw begins (pos is the one she locked on, dir how far off): everything goes quiet.
                spend(p.entityId(), now);
                dev.rick.jjk.client.render.BattoCircleRenderer.letGo(p.entityId());
                MiwaStalk.begin(p.entityId(), now);
                Vec3 her = pos.subtract(dir);
                sound("miwa_stance", her, 1.1f, 0.6f);
                boolean them = near(mc, pos, 1.6);
                if (mine || them) {
                    later(now + 1, () -> dread(now + 1, 44));
                    later(now + 16, () -> ScreenEffects.shake(0.18f, 6));
                }
                later(now + 11, () -> sound("miwa_line", her, 0.9f, 1.25f));
                later(now + 16, () -> {
                    sound("miwa_perfect", mine || them ? pos : her, 0.7f, 0.6f);
                    sound("miwa_line", mine || them ? pos : her, 0.8f, 0.7f);
                });
                if (mine) MiwaCamera.stare(dir);
            }
            case "miwa_abs_drop" -> {
                MiwaStalk.drag(p.entityId(), now + 5);
                LANDING.put(p.entityId(), now + 14);
                if (mine) MiwaCamera.drop();
            }
            case "miwa_abs_walk" -> {
                // (Every other footfall, a heartbeat: on her screen and on theirs.)
                Vec3 them = pos.add(dir);
                WALKS.put(p.entityId(), new long[] {now, now + Math.round(s) + 2});
                if (mine) MiwaCamera.walk(Math.min(s, (float) ((dir.horizontalDistance() - 2.3) / dev.rick.jjk.config.JJKConfig.get().miwa.absWalkSpeed)));
                if (mine || near(mc, them, 1.6)) dread(now, Math.round(s) + 10);
            }
            case "miwa_abs_heavy" -> {
                // (The point stays in the ground until the cut rips it out.)
                WALKS.computeIfPresent(p.entityId(), (k, v) -> new long[] {v[0], now + Math.round(s) - 1});
                MiwaStalk.lift(p.entityId(), now, Math.round(s));
                sound("miwa_stance", pos, 1f, 0.85f);
                sound("miwa_draw", pos, 0.8f, 0.7f);
                later(now + 7, () -> {
                    Vec3[] steel = BladeTrail.edge(p.entityId());
                    if (!drawn || steel == null) return;
                    Vec3 at = steel[steel.length - 1];
                    MiwaSpectacle.shower(at, UP.add(d.scale(0.8)), 34, 0.6, 0.45, now + 7);
                    crumbs(level, at, d.scale(0.12), 16, 0.2);
                });
                if (mine) MiwaCamera.wind();
            }
            case "miwa_abs_heavy_cut" -> {
                stopTrail(p.entityId());
                sound("miwa_perfect", pos, 1.2f, 0.8f);
                sound("miwa_abs_release", pos, 1f, 0.85f);
                boolean gold = spent(p.entityId(), now) >= breakAt();
                if (drawn) {
                    MiwaSpectacle.drawCut(pos.add(0, 0.25, 0).add(d.scale(0.5)), d, s * 1.15f, Math.PI - 0.95, gold, now, 10);
                    // Up out of the ground on her right, through them and away over her left: the furrow it tore on the way.
                    Vec3 g = groundBelow(level, pos.add(d.scale(1.2))).add(0, 0.05, 0), side = d.cross(UP).normalize();
                    MiwaSpectacle.gash(g.add(side.scale(0.9)).subtract(d.scale(1.6)), g.add(d.scale(1.2)).add(side.scale(0.1)), 0.2f, gold, now, 34);
                    crumbs(level, g.add(d.scale(0.4)), d.scale(0.1), q(40), 0.2);
                    burst(level, g.add(d).add(0, 0.2, 0), q(14), 0.25, Sprite.SMOKE, GREY, 0.6f, 18);
                }
                if (mine || near(mc, pos, 9)) {
                    ScreenEffects.shake(0.9f, 11);
                    ScreenEffects.fovPunch(0.06f);
                }
            }
            case "miwa_abs_land" -> {
                // The one blow the whole ultimate was for, landing (s: how much of it). Everything stops; then the ground gives.
                sound("miwa_abs_land", pos, 1.8f, 1f);
                sound("miwa_abs_boom", pos, 1.8f, 0.9f);
                sound("miwa_cut", pos, 0.8f, 0.6f);
                boolean felt = mine || isAttackerClose(mc, pos) || near(mc, pos, 12);
                if (felt) {
                    ImpactFrames.play(ImpactFrames.Style.INK, 1.2f + 0.8f * s);
                    ScreenEffects.shake(1.5f * s, 18);
                    ScreenEffects.fovPunch(0.12f * s);
                    if (mine) ImpactFrames.slowMotion(Math.round(450 * s));
                } else if (near(mc, pos, 30)) ScreenEffects.shake(0.5f, 10);
                int hold = dev.rick.jjk.config.JJKConfig.get().miwa.absHitStop;
                if (drawn) {
                    Flashes.flash(pos, 4.5f * s, 0.5f, WHITE, 1f, 4, now);
                    MiwaSpectacle.shower(pos, d.add(0, 0.5, 0), Math.round(90 * s), 1.1, 0.8, now);
                }
                // As the hold lets go: out through the back of them and down into the earth.
                later(now + hold, () -> {
                    long t = now + hold;
                    sound("miwa_abs_boom", pos, 1.8f, 0.62f);
                    sound("miwa_abs_open", pos, 1.4f, 0.75f);
                    if (felt) ScreenEffects.shake(1.2f * s, 22);
                    if (!drawn) return;
                    Vec3 g = groundBelow(level, pos).add(0, 0.06, 0), side = d.cross(UP).normalize();
                    // (No rings: the cut, the earth and the flash carry it.) The blow driven out through their back, low and hard.
                    Flashes.flash(pos.add(d.scale(0.6)), 3.2f * s, 0.3f, WHITE, 0.9f, 4, t);
                    MiwaSpectacle.shower(pos, d.add(0, 0.25, 0), Math.round(70 * s), 1.5, 0.45, t);
                    for (int i = 0; i < q(26); i++) {
                        Vec3 v = d.scale(0.35 + 0.5 * RNG.nextDouble()).add(side.scale((RNG.nextDouble() - 0.5) * 0.35)).add(0, 0.05 + 0.12 * RNG.nextDouble(), 0);
                        ClientFx.add(level, g.add(d.scale(0.4)).add(0, 0.3 + 0.6 * RNG.nextDouble(), 0), v.scale(s), Sprite.SMOKE, GREY, 0.5f, 0.35f, 1.3f, 18 + RNG.nextInt(10));
                    }
                    // The cut goes on through the ground behind them, and splits to either side.
                    MiwaSpectacle.gash(g.subtract(d.scale(0.5)), g.add(d.scale(8 * s)), 0.42f, true, t, 60);
                    for (int i = 0; i < 6; i++) {
                        Vec3 from = g.add(d.scale(0.8 + i * 1.1 * s)), way = side.scale(i % 2 == 0 ? 1 : -1).add(d.scale(0.8)).normalize();
                        MiwaSpectacle.gash(from, from.add(way.scale(1.4 + RNG.nextDouble() * 1.6)), 0.16f, false, t + 1 + i / 2, 50);
                    }
                    for (int i = 0; i < 7; i++) {
                        Vec3 at = g.add(d.scale(i * 1.1 * s)).add(0, 0.1, 0);
                        long when = t + i / 2;
                        later(when, () -> {
                            crumbs(level, at, d.scale(0.12), q(26), 0.42);
                            burst(level, at.add(0, 0.3, 0), q(6), 0.16, Sprite.SMOKE, GREY, 1.1f, 26);
                        });
                    }
                    debris(level, g.add(0, 0.1, 0), q(46), 0.75);
                });
                victimFeedback(p, 1.4f);
            }
            case "miwa_abs_end" -> {
                dev.rick.jjk.client.render.BattoCircleRenderer.absoluteEnded(p.entityId());
                stopTrail(p.entityId());
                WALKS.remove(p.entityId());
                MiwaStalk.end(p.entityId(), now);
            }
            case "miwa_abs_shatter" -> {
                // (dir carries the cuts here: she has just been turned to face whoever sent it.)
                Entity her = level.getEntity(p.entityId());
                Vec3 ahead = her == null ? d : Vec3.directionFromRotation(0, her.getYRot());
                spend(p.entityId(), now);
                if (drawn) {
                    // Everything they had, stopped dead on her sword.
                    Vec3 hand = blade(level, p, pos.add(ahead.scale(0.9)));
                    scrape(p.entityId(), () -> pos.add(ahead.scale(1.4)).add(0, 1.25, 0), ahead, 60, 1.15, 5, now);
                    // It all turns on the blade.
                    glint(hand, 2.6f, now + 4);
                }
                if (mine || near(mc, pos, 14)) {
                    ScreenEffects.tint(0x96000208, 6);
                    if (mine) ImpactFrames.slowMotion(300);
                }
                if (mine) MiwaCamera.returned(pos, ahead);
                dev.rick.jjk.client.render.BattoCircleRenderer.letGo(p.entityId());
                sound("miwa_abs_shatter", pos, 1.4f, 1f);
                if (mine || isAttackerClose(mc, pos)) {
                    ImpactFrames.play(ImpactFrames.Style.INK, 0.8f);
                    ScreenEffects.shake(0.6f, 9);
                }
            }
            case "miwa_abs_return" -> {
                sound("miwa_abs_release", pos, 1.1f, 1.1f);
                if (drawn) {
                    scrape(p.entityId(), () -> pos, d, 40, 1.1, 2, now);
                    MiwaSpectacle.drawCut(pos.subtract(d.scale(1.2)), d, 4.2f, 0.75, true, now, 9);
                    debris(level, groundBelow(level, pos).add(0, 0.1, 0), q(14), 0.4);
                }
                if (mine || near(mc, pos, 10)) {
                    ScreenEffects.shake(0.8f, 11);
                    ScreenEffects.fovPunch(0.06f);
                }
            }
            case "miwa_return_slash" -> {
                // The slash flying back: a tall crescent, square to its flight, with a tail behind it.
                if (drawn) {
                    MiwaSpectacle.returning(p.entityId(), pos, d, spent(p.entityId(), now), now);
                    // The ground splits along under it.
                    Vec3 g = groundBelow(level, pos).add(0, 0.05, 0), b = groundBelow(level, pos.subtract(d.scale(2.2))).add(0, 0.05, 0);
                    if (g.distanceTo(pos) < 6) {
                        if (g.distanceToSqr(b) > 0.05) MiwaSpectacle.gash(b, g, 0.2f, true, now, 34);
                        debris(level, g.add(0, 0.1, 0), q(5), 0.35);
                    }
                }
            }
            // --- A beam on the blade ---
            case "miwa_deflect" -> {
                if (mine) dev.rick.jjk.client.render.BattoDark.lift(now + 14);
                sound("miwa_deflect", pos, 1.5f, 1f);
                if (drawn) {
                    float[] col = kind(s);
                    Vec3 on = BladeTrail.steel(p.entityId(), pos);
                    Vec3 at = on == null || on.distanceTo(pos) > 2.2 ? pos : on;
                    Flashes.flash(at, 2.4f, 0.4f, WHITE, 1f, 5, now);
                    Flashes.flash(at, 3.4f, 0.8f, col, 0.6f, 8, now);
                    scrape(p.entityId(), () -> pos, d.scale(-1), 60, 1.1, 5, now);
                }
                if (mine || isAttackerClose(mc, pos)) {
                    ImpactFrames.play(ImpactFrames.Style.NEGATIVE, 1.3f);
                    ScreenEffects.shake(1f, 12);
                    ScreenEffects.fovPunch(0.07f);
                }
            }
            case "miwa_beam_stop" -> dev.rick.jjk.client.clash.BeamClashClient.stop(p.entityId(), s, now + 8);
            case "miwa_deflect_tilt" -> {
                if (mine) dev.rick.jjk.client.render.BattoDark.lift(now + 8);
                dev.rick.jjk.client.render.MiwaDeflects.tilt(p.entityId(), pos, Math.round(s), (float) dir.x, (float) dir.y, dir.z, now);
                if (now % 6 == 0) sound("miwa_deflect_loop", pos, 0.9f, 0.95f + RNG.nextFloat() * 0.1f);
                if (drawn) {
                    // Ground off the edge where it bears on the steel, tick after tick, and thrown back past her.
                    Vec3 stand = feet(level, p, pos), ahead = pos.subtract(stand).multiply(1, 0, 1);
                    Vec3 back = ahead.lengthSqr() > 1e-3 ? ahead.normalize().scale(-1) : new Vec3(0, 0, 1);
                    Vec3 at = dev.rick.jjk.client.render.MiwaDeflects.contact(p.entityId(), pos), side = back.cross(UP);
                    MiwaSpectacle.shower(at, back.add(0, 0.55, 0).add(side.scale(now % 2 == 0 ? 0.7 : -0.7)), 24, 1.0, 0.45, now);
                    if (now % 2 == 0) MiwaSpectacle.shower(at, UP.add(side.scale((RNG.nextDouble() - 0.5) * 1.6)), 12, 0.7, 0.5, now);
                }
                if (mine) ScreenEffects.shake(0.32f, 3);
                else if (near(mc, pos, 8)) ScreenEffects.shake(0.15f, 3);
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
                    MiwaSpectacle.drawCut(pos.subtract(d.scale(1.2)), d, 4.2f, 0.7, false, now, 9);
                    scrape(p.entityId(), () -> pos, d, 50, 1.2, 4, now);
                }
                if (mine || near(mc, pos, 8)) {
                    ImpactFrames.play(ImpactFrames.Style.INK, 0.9f);
                    ScreenEffects.shake(0.8f, 10);
                    ScreenEffects.fovPunch(0.06f);
                }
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

    /** Whoever is walking someone down (entity id, {since, until}): the point grinding along behind her, a footfall every half stride. */
    private static final java.util.Map<Integer, long[]> WALKS = new java.util.HashMap<>();

    /** The light goes out of the world for {@code ticks}: hers and theirs. */
    private static long dreadFrom, dreadEnd;

    /** Whose point is on its way down, and until when it may still land: struck off the ground the moment it does. */
    private static final java.util.Map<Integer, Long> LANDING = new java.util.HashMap<>();

    private static void landing(Minecraft mc, long now) {
        LANDING.entrySet().removeIf(l -> {
            Entity her = mc.level.getEntity(l.getKey());
            if (her == null || now > l.getValue()) return true;
            Vec3 tip = MiwaStalk.carve(l.getKey(), now);
            if (tip == null) return false;
            Vec3 d = Vec3.directionFromRotation(0, her.getYRot());
            sound("miwa_parry", tip, 0.8f, 0.7f);
            Flashes.flash(tip, 0.7f, 0.1f, WHITE, 1f, 4, now);
            MiwaSpectacle.shower(tip, UP.subtract(d.scale(0.4)), 26, 0.45, 0.7, now);
            crumbs(mc.level, tip, d.scale(-0.05), q(16), 0.12);
            if (near(mc, tip, 10)) ScreenEffects.shake(0.25f, 5);
            return true;
        });
    }

    private static void dread(long now, int ticks) {
        dreadEnd = now + ticks;
        dreadFrom = now;
    }

    private static void walking(Minecraft mc, long now) {
        WALKS.entrySet().removeIf(w -> now > w.getValue()[1] || mc.level.getEntity(w.getKey()) == null);
        for (var w : WALKS.entrySet()) {
            Entity her = mc.level.getEntity(w.getKey());
            long t = now - w.getValue()[0];
            Vec3 tip = MiwaStalk.carve(w.getKey(), now), f = Vec3.directionFromRotation(0, her.getYRot());
            boolean drawn = her.position().distanceTo(mc.gameRenderer.mainCamera().position()) < 48;
            if (tip != null) {
                if (t % 5 == 0) sound("miwa_deflect_loop", tip, 0.34f, 0.62f + RNG.nextFloat() * 0.08f);
                if (drawn) {
                    MiwaSpectacle.shower(tip, UP.scale(0.55).subtract(f), 9, 0.34, 0.45, now);
                    if (t % 2 == 0) Flashes.flash(tip, 0.34f, 0.08f, WHITE, 0.9f, 3, now);
                    if (t % 2 == 0) crumbs(mc.level, tip, f.scale(-0.06), 1, 0.05);
                }
            }
            float hop = MiwaStalk.skipped(w.getKey(), now);
            Vec3[] steel = hop > 0 ? BladeTrail.edge(w.getKey()) : null;
            if (steel != null) {
                // It caught and is thrown clear: earth and a spray of sparks off the lip of the cut, and the ring of it.
                Vec3 at = steel[steel.length - 1];
                sound("miwa_parry", at, 0.22f + 0.2f * hop, 0.55f + 0.2f * hop);
                if (drawn) {
                    MiwaSpectacle.shower(at, UP.subtract(f.scale(0.7)), Math.round(18 * hop), 0.42, 0.5, now);
                    crumbs(mc.level, at, f.scale(-0.1), Math.round(9 * hop), 0.12);
                }
                if (near(mc, at, 8)) ScreenEffects.shake(0.1f + 0.12f * hop, 3);
            }
            if (t % 10 == 0 && now < w.getValue()[1]) {
                sound("miwa_step", her.position(), 0.9f, 0.6f);
                if (near(mc, her.position(), 9)) ScreenEffects.shake(0.12f + 0.012f * t / 2, 4);
            }
        }
    }

    private static void trail(int id, long now, int ticks) {
        TRAILS.put(id, now + ticks);
    }

    private static void stopTrail(int id) {
        TRAILS.remove(id);
    }

    /**
     * Steel meeting {@code thing}: sparks off the very point of her blade that touches it, {@code bursts} times, a tick or
     * two apart, following the sword as it moves; thrown off along the edge and away from what it stopped.
     */
    private static void scrape(int id, java.util.function.Supplier<Vec3> thing, Vec3 d, int n, double speed, int bursts, long now) {
        for (int k = 0; k < bursts; k++) {
            int b = k;
            // (From the next tick on: the blade is only on its way up as the blow lands.)
            long at = now + 1 + k + k / 2;
            later(at, () -> {
                Vec3 what = thing.get(), steel = BladeTrail.steel(id, what);
                Vec3 on = steel == null ? what : steel;
                Vec3 cut = BladeTrail.cutDirection(on, 2.5), off = on.subtract(what);
                Vec3 way = (cut == null ? d.cross(UP) : cut).normalize().scale(b % 2 == 0 ? 1 : -0.7)
                        .add(off.lengthSqr() < 1e-4 ? d.scale(0.4) : off.normalize().scale(0.35)).add(0, 0.4, 0);
                if (b == 0) {
                    Flashes.flash(on, 0.8f, 0.15f, WHITE, 1f, 4, at);
                    Flashes.flash(on, 0.5f, 0.2f, GOLD, 0.8f, 6, at);
                }
                MiwaSpectacle.shower(on, way, Math.round(n * (1 - 0.55f * b / bursts)), speed * (1 - 0.07 * b), 0.5, at);
            });
        }
    }

    /** What is hitting her: the nearest one's striking hand, or {@code or}. */
    private static Vec3 striker(Minecraft mc, int id, Vec3 or) {
        Entity her = mc.level == null ? null : mc.level.getEntity(id);
        if (her == null) return or;
        LivingEntity best = null;
        double bd = 5;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e == her || !(e instanceof LivingEntity le) || !le.isAlive()) continue;
            double x = e.distanceTo(her);
            if (x < bd) {
                bd = x;
                best = le;
            }
        }
        return best == null ? or : HandPos.of(best, 1f, true, 0.2f);
    }

    /** How many stored cuts she has just put into her sword, and when. */
    private static final java.util.Map<Integer, long[]> SPENT = new java.util.HashMap<>();

    private static void spend(int id, long now) {
        int cuts = BattoCircleRenderer.takeCuts(id);
        if (cuts > 0) SPENT.put(id, new long[] {cuts, now});
    }

    private static int spent(int id, long now) {
        long[] s = SPENT.get(id);
        return s == null || now < s[1] || now - s[1] > 160 ? 0 : (int) s[0];
    }

    private static int breakAt() {
        return dev.rick.jjk.config.JJKConfig.get().miwa.absGuardBreakCuts;
    }

    private static boolean near(Minecraft mc, Vec3 pos, double within) {
        return mc.player != null && mc.player.position().distanceTo(pos) < within;
    }

    /** Where her sword is (half way up it), or {@code or} if she can't be seen. */
    private static Vec3 blade(ClientLevel level, FxPayload p, Vec3 or) {
        return level.getEntity(p.entityId()) instanceof LivingEntity e
                ? HandPos.of(e, 1f, true, 0.3f).add(Vec3.directionFromRotation(0, e.yBodyRot).scale(0.35)) : or;
    }

    /** A four-pointed glint, a tick of light on steel. */
    private static void glint(Vec3 at, float size, long now) {
        Flashes.flash(at, size * 0.6f, 0.1f, WHITE, 1f, 4, now);
        for (int i = 0; i < 2; i++) {
            Flashes.beam(at, at.add(0, i == 0 ? size : -size, 0), 0.05f * size, WHITE, 1f, 4, now);
            double a = RNG.nextDouble() * Math.PI + i * Math.PI;
            Flashes.beam(at, at.add(Math.cos(a) * size * 0.7, 0, Math.sin(a) * size * 0.7), 0.04f * size, PALE, 1f, 4, now);
        }
    }

    /** The end of it: burst after burst of sparks, the ground thrown up. */
    private static void burstOpen(ClientLevel level, Vec3 at, Vec3 toward, float size, boolean gold, Minecraft mc) {
        long now = level.getGameTime();
        float[] col = gold ? GOLD : PALE;
        Vec3 g = groundBelow(level, at).add(0, 0.05, 0), d = toward.subtract(at).normalize();
        MiwaSpectacle.grind(at, d.add(0, 0.6, 0), 60, 0.25 * size, 4, now);
        Flashes.flash(at, size * 0.8f, 0.4f, WHITE, 1f, 5, now);
        sparks(level, at, d.add(0, 0.4, 0), q(34), 1.2, col, 0.12f, 13);
        debris(level, g.add(0, 0.1, 0), q(16), 0.45);
        burst(level, g.add(0, 0.2, 0), q(14), 0.3, Sprite.SMOKE, GREY, 0.6f, 20);
        sound("miwa_through", at, 1.1f, 0.8f);
        if (near(mc, at, 14)) ScreenEffects.shake(size > 4.5f ? 0.8f : 0.5f, 10);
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
        dev.rick.jjk.client.render.BattoDark.tick(mc);
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        TRAILS.entrySet().removeIf(t -> {
            Entity e = mc.level.getEntity(t.getKey());
            if (e == null || now > t.getValue() || t.getValue() - now > 40) return true;
            silhouette(mc.level, e.position(), 0.5f, 7);
            return false;
        });
        if (now >= dreadFrom && now < dreadEnd) ScreenEffects.tint(0x78000208, 6);
        landing(mc, now);
        walking(mc, now);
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
