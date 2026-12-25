package dev.rick.jjk.client.fx;

import dev.rick.jjk.client.anim.HandPos;
import dev.rick.jjk.client.particle.EnergyParticle.Sprite;
import dev.rick.jjk.client.render.BattoCircleRenderer;
import dev.rick.jjk.client.render.Flashes;
import dev.rick.jjk.client.render.MiwaSpectacle;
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
                if (drawn) release(level, feet(level, p, pos.subtract(d.scale(2))), 3.6f, truly, now);
                if (truly) {
                    int cuts = spent(p.entityId(), now);
                    boolean gold = cuts >= breakAt();
                    if (drawn) {
                        // One line right across the world, dead still until the snap; then every cut she had kept, one after another.
                        Vec3 side = d.cross(UP).normalize();
                        MiwaSpectacle.worldCut(pos, side.add(0, 0.22, 0), cuts > 0 ? 13 : 9, 2, gold, now);
                        if (cuts > 0) {
                            MiwaSpectacle.flurry(pos, cuts, 2.6f, gold, now + 3, 0.75f);
                            for (int i = 0; i < cuts; i += 2) {
                                float pitch = 1.05f + 0.04f * i;
                                later(now + 3 + Math.round(i * 0.75f), () -> sound("miwa_swing", pos, 0.55f, pitch));
                            }
                            Vec3 far = pos.add(d.scale(1.5));
                            later(now + 4 + Math.round(cuts * 0.75f), () -> burstOpen(level, pos, far, 3.4f, gold, mc));
                        }
                        Vec3 g = groundBelow(level, pos).add(0, 0.05, 0);
                        MiwaSpectacle.gash(g.subtract(side.scale(4)), g.add(side.scale(4)), 0.13f, gold, now + 2, 26);
                    }
                    if (mine || near(mc, pos, 7)) ScreenEffects.tint(0x8C000208, 3);
                    if (mine) MiwaCamera.perfect(pos, cuts > 0);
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
                    clash(level, at, d, 1f, GOLD, now);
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
                    clash(level, pos, d, 0.85f, PALE, now);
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
                if (drawn) {
                    // What she turned aside, off her sword and round into its place in the ring.
                    Vec3 hand = blade(level, p, pos);
                    boolean gold = cuts >= breakAt();
                    MiwaSpectacle.store(p.entityId(), hand, cuts - 1, gold, now);
                    MiwaSpectacle.grind(hand, null, 24, 0.55, 3, now);
                    sparks(level, hand, UP, q(12), 0.75, gold ? GOLD : STEEL, 0.1f, 8);
                    later(now + MiwaSpectacle.FLIGHT, () -> {
                        Vec3 at = pos.add(Math.cos(Mth.TWO_PI * (cuts - 1) / max - Mth.HALF_PI) * (s - 0.16), 0, Math.sin(Mth.TWO_PI * (cuts - 1) / max - Mth.HALF_PI) * (s - 0.16));
                        Vec3 g = groundBelow(level, at.add(0, 0.3, 0)).add(0, 0.05, 0);
                        long t = now + MiwaSpectacle.FLIGHT;
                        Flashes.shock(g, UP, 0.1f, 1.1f, 0.08f, WHITE, gold ? GOLD : PALE, 1f, 0.02f, 6, t);
                        Flashes.flash(g.add(0, 0.5, 0), 0.9f, 0.2f, gold ? GOLD : PALE, 0.9f, 4, t);
                        for (int k = 0; k < 3; k++) MiwaSpectacle.shower(g.add(0, 0.2, 0), UP, 18 - 5 * k, 0.5, 0.7, t + k * 2);
                    });
                }
                if (mine) ScreenEffects.shake(0.18f + 0.02f * cuts, 5);
                // A tick for each, climbing as they mount up.
                sound("miwa_abs_store", pos, 0.6f, 0.8f + 0.06f * cuts);
                if (cuts == dev.rick.jjk.config.JJKConfig.get().miwa.absGuardBreakCuts) {
                    sound("miwa_line", pos, 0.8f, 1.1f);
                    if (drawn) {
                        // The whole ring takes: every sword in it turns gold at once.
                        Vec3 g = groundBelow(level, pos.add(0, 0.4, 0)).add(0, 0.05, 0);
                        Flashes.shock(g, UP, s * 0.3f, s * 1.3f, 0.2f, GOLD, GOLD, 1f, 0.02f, 9, now);
                        Flashes.shock(g, UP, s * 0.9f, s * 1.8f, 0.1f, WHITE, GOLD, 0.8f, 0.05f, 11, now + 2);
                        for (int i = 0; i < cuts; i++) {
                            double a = Mth.TWO_PI * i / max - Mth.HALF_PI;
                            Vec3 at = g.add(Math.cos(a) * (s - 0.16), 0, Math.sin(a) * (s - 0.16));
                            for (int k = 0; k < 3; k++) MiwaSpectacle.shower(at.add(0, 0.3, 0), UP, 12, 0.6, 0.6, now + i % 3 + k * 2);
                        }
                    }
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
                if (drawn) contact(level, pos, d, 1.1f, now);
                victimFeedback(p, 0.3f);
            }
            case "miwa_bounce" -> {
                // A small beam or bolt batted back down the way it came (dir reaches all the way to whoever fired it).
                sound("miwa_parry", pos, 1f, 1.2f);
                if (drawn) {
                    Vec3 to = pos.add(dir);
                    // A white streak all the way back.
                    MiwaSpectacle.streak(pos, to, 0.2f, now, 9);
                    clash(level, pos, d, 1.1f, PALE, now);
                    MiwaSpectacle.grind(to, d, 24, 0.7, 2, now + 1);
                    Flashes.beam(pos, to, 0.09f, WHITE, 1f, 4, now);
                    Flashes.beam(pos, to, 0.32f, PALE, 0.4f, 6, now);
                    Flashes.flash(pos, 1.4f, 0.2f, WHITE, 1f, 4, now);
                    sparks(level, pos, d, q(10), 0.6, STEEL, 0.08f, 6);
                }
                if (mine) {
                    ScreenEffects.shake(0.5f, 8);
                    ScreenEffects.fovPunch(0.035f);
                }
            }
            case "miwa_abs_warn" -> {
                // Everything goes still: the ring draws one breath in toward her.
                sound("miwa_stance", pos, 1f, 0.7f);
                spend(p.entityId(), now, 8);
                if (mine || near(mc, pos, 7)) ScreenEffects.tint(0x60000208, 7);
                sound("miwa_sheath", pos, 0.4f, 1.5f);
                if (drawn) {
                    float[] col = dir.x >= dev.rick.jjk.config.JJKConfig.get().miwa.absGuardBreakCuts ? GOLD : WHITE;
                    Vec3 g = groundBelow(level, pos.add(0, 0.3, 0)).add(0, 0.05, 0);
                    Flashes.ground(g, s, 0.4f, col, 0.9f, 8, now);
                    Flashes.shock(g, UP, s, 0.6f, 0.1f, col, PALE, 0.8f, 0.02f, 8, now);
                }
            }
            case "miwa_abs_dash" -> {
                spend(p.entityId(), now, 5);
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
                    // Every stored cut goes out at once, each its own stroke of the ring, and a crack in the ground under it.
                    for (int i = 0; i < 3; i++) {
                        double a = Mth.TWO_PI * i / 3;
                        MiwaSpectacle.drawCut(pos.add(0, -0.1 + 0.15 * i, 0), new Vec3(Math.cos(a), 0, Math.sin(a)), r, 0.12 * (i - 1), heavy, now, 9);
                    }
                    Vec3 floor = groundBelow(level, pos).add(0, 0.05, 0);
                    for (int i = 0; i < Math.min(cuts, q(12)); i++) {
                        double a = Mth.TWO_PI * (i + RNG.nextDouble() * 0.5) / Math.max(1, cuts);
                        Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
                        MiwaSpectacle.flurry(pos.add(out.scale(r * 0.6)).add(0, RNG.nextDouble() * 0.8 - 0.3, 0), 1, r * 0.45f, heavy, now + i / 4, 1);
                        MiwaSpectacle.gash(floor.add(out.scale(r * 0.25)), floor.add(out.scale(r)), 0.1f, heavy, now + 1, 24);
                        sparks(level, floor.add(out.scale(r * 0.8)), out.add(0, 0.6, 0), q(4), 0.8, heavy ? GOLD : STEEL, 0.1f, 9);
                    }
                    MiwaSpectacle.grind(pos, null, 50, 0.8, 3, now);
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
                // (dir carries the cuts here: she has just been turned to face whoever sent it.)
                Entity her = level.getEntity(p.entityId());
                Vec3 ahead = her == null ? d : Vec3.directionFromRotation(0, her.getYRot());
                spend(p.entityId(), now, 5);
                if (drawn) {
                    // Everything they had, stopped dead on her sword; the ground gives under it before it goes back.
                    Vec3 hand = blade(level, p, pos.add(ahead.scale(0.9)));
                    Vec3 floor = groundBelow(level, pos.add(0, 0.3, 0)).add(0, 0.05, 0);
                    MiwaSpectacle.grind(hand, ahead.scale(-0.6).add(0, 0.5, 0), 70, 1.1, 5, now);
                    for (int i = 0; i < 7; i++) {
                        double a = Mth.TWO_PI * i / 7 + RNG.nextDouble() * 0.5;
                        Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
                        MiwaSpectacle.gash(floor.add(out.scale(0.5)), floor.add(out.scale(3 + RNG.nextDouble() * 2.5)), 0.14f, true, now, 30);
                    }
                    debris(level, floor.add(0, 0.1, 0), q(26), 0.5);
                    sparks(level, hand, ahead, q(40), 1.2, GOLD, 0.13f, 12);
                    Flashes.shock(hand, ahead, 0.4f, 6f, 0.25f, WHITE, GOLD, 1f, 0.05f, 9, now);
                    // It all turns, and is drawn into the blade.
                    implode(level, hand, 4.5, q(40), GOLD, 0.13f, 6);
                    Flashes.shock(hand, ahead, 5f, 0.3f, 0.12f, GOLD, WHITE, 0.9f, 0.02f, 5, now + 1);
                    glint(hand, 2.6f, now + 4);
                }
                if (mine || near(mc, pos, 14)) {
                    ScreenEffects.tint(0x96000208, 6);
                    if (mine) ImpactFrames.slowMotion(300);
                }
                if (mine) MiwaCamera.returned(pos, ahead);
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
                    Flashes.flash(pos.add(ahead.scale(0.7)).add(0, 1.1, 0), 2.6f, 0.5f, WHITE, 1f, 5, now);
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
                    MiwaSpectacle.drawCut(pos.subtract(d.scale(1.2)), d, 4.2f, 0.75, true, now, 9);
                    for (int i = 0; i < 3; i++) Flashes.airRing(pos.add(d.scale(i * 1.4)), d, 0.6f, 3.4f - i * 0.6f, 0.2f, STEEL, 0.9f, 0.15f, 9, now + i);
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
                    // The ground splits along under it, throwing sparks and earth to both sides.
                    Vec3 g = groundBelow(level, pos).add(0, 0.05, 0), b = groundBelow(level, pos.subtract(d.scale(2.2))).add(0, 0.05, 0);
                    if (g.distanceTo(pos) < 6) {
                        if (g.distanceToSqr(b) > 0.05) MiwaSpectacle.gash(b, g, 0.2f, true, now, 34);
                        Vec3 side = d.cross(UP).lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : d.cross(UP).normalize();
                        for (int i = -1; i <= 1; i += 2) MiwaSpectacle.shower(g.add(0, 0.1, 0), side.scale(i).add(d.scale(-0.4)).add(0, 0.8, 0), 20, 0.9, 0.45, now);
                        debris(level, g.add(0, 0.1, 0), q(5), 0.35);
                    }
                    MiwaSpectacle.shower(pos, d.scale(-1), 26, 0.9, 0.9, now);
                    Flashes.airRing(pos.subtract(d.scale(1.5)), d, 0.8f, 3.2f, 0.12f, STEEL, 0.6f, 0f, 6, now);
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
                    MiwaSpectacle.grind(pos, null, 60, 1.0, 5, now);
                    debris(level, groundBelow(level, pos).add(0, 0.1, 0), q(18), 0.4);
                    burst(level, groundBelow(level, pos).add(0, 0.1, 0), q(14), 0.3, Sprite.SMOKE, GREY, 0.5f, 16);
                }
                if (mine || isAttackerClose(mc, pos)) {
                    ImpactFrames.play(ImpactFrames.Style.NEGATIVE, 1.3f);
                    ScreenEffects.shake(1f, 12);
                    ScreenEffects.fovPunch(0.07f);
                }
            }
            case "miwa_beam_stop" -> dev.rick.jjk.client.clash.BeamClashClient.stop(p.entityId(), s, now + 8);
            case "miwa_deflect_tilt" -> {
                dev.rick.jjk.client.render.MiwaDeflects.tilt(p.entityId(), (float) dir.x, (float) dir.y, dir.z, now);
                if (now % 6 == 0) sound("miwa_deflect_loop", pos, 0.9f, 0.95f + RNG.nextFloat() * 0.1f);
                if (drawn) {
                    sparks(level, pos, gaussian().normalize(), q(10), 1.0, now % 2 == 0 ? GOLD : STEEL, 0.11f, 9);
                    // Its force has to go somewhere: spark after spark ground off the blade, the ground scored back from her feet.
                    Vec3 stand = feet(level, p, pos), floor = groundBelow(level, stand.add(0, 0.3, 0)).add(0, 0.05, 0);
                    Vec3 at = pos.subtract(stand).multiply(1, 0, 1);
                    Vec3 back = at.lengthSqr() > 1e-3 ? at.normalize().scale(-1) : new Vec3(0, 0, 1);
                    Vec3 side = back.cross(UP);
                    MiwaSpectacle.shower(pos, back.scale(0.8).add(0, 0.7, 0), 22, 1.0, 0.7, now);
                    MiwaSpectacle.shower(pos, side.scale(now % 2 == 0 ? 1 : -1).add(0, 0.3, 0), 14, 0.9, 0.5, now);
                    if (now % 3 == 0) {
                        double lean = (RNG.nextDouble() - 0.5) * 1.7, len = 2.5 + RNG.nextDouble() * 3;
                        Vec3 out = back.add(side.scale(lean)).normalize();
                        MiwaSpectacle.gash(floor.add(out.scale(0.4)), floor.add(out.scale(len)), 0.11f, false, now, 26);
                        debris(level, floor.add(out.scale(1.2)).add(0, 0.1, 0), q(6), 0.35);
                        Flashes.shock(floor, UP, 0.5f, 3.6f, 0.1f, WHITE, kind(s), 0.7f, 0.02f, 7, now);
                    }
                    Flashes.flash(pos, 1.1f + RNG.nextFloat() * 0.5f, 0.4f, kind(s), 0.7f, 2, now);
                    Flashes.flash(pos, 0.5f, 0.2f, WHITE, 1f, 2, now);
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
                    if (drawn) Flashes.ripple(pos, d, 0.4f, 3.5f, kind(s), 0.9f, 7, now);
                }
                if (drawn) {
                    Vec3 end = pos.add(dir);
                    sparks(level, end, d.scale(-1), q(5), 0.7, kind(s), 0.12f, 8);
                    if (now % 2 == 0) MiwaSpectacle.shower(pos, d.add(0, 0.3, 0), 18, 1.1, 0.6, now);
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
                    MiwaSpectacle.drawCut(pos.subtract(d.scale(1.2)), d, 4.2f, 0.7, false, now, 9);
                    MiwaSpectacle.grind(pos, d, 60, 1.2, 4, now);
                    sparks(level, pos, d, q(18), 1.0, STEEL, 0.1f, 8);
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

    private static void trail(int id, long now, int ticks) {
        TRAILS.put(id, now + ticks);
    }

    private static void stopTrail(int id) {
        TRAILS.remove(id);
    }

    /** Something stopped by her sword: a white flare, burst after burst of sparks fanned off the edge, rings, the ground cracking under her. */
    private static void clash(ClientLevel level, Vec3 at, Vec3 d, float s, float[] col, long now) {
        MiwaSpectacle.grind(at, d.add(0, 0.35, 0), Math.round(36 * s), 0.85 * s, 4, now);
        MiwaSpectacle.shower(at, d.cross(UP), Math.round(14 * s), 0.8 * s, 0.4, now + 1);
        MiwaSpectacle.shower(at, UP.cross(d), Math.round(14 * s), 0.8 * s, 0.4, now + 1);
        sparks(level, at, d, q(Math.round(20 * s)), 1.0, GOLD, 0.11f, 9);
        sparks(level, at, d.cross(UP).add(0, 0.5, 0), q(Math.round(8 * s)), 0.9, STEEL, 0.1f, 8);
        sparks(level, at, d.cross(UP).scale(-1).add(0, 0.5, 0), q(Math.round(8 * s)), 0.9, STEEL, 0.1f, 8);
        Flashes.shock(at, d, 0.2f, 2.8f * s, 0.12f, WHITE, col, 1f, 0.04f, 7, now);
        Vec3 g = groundBelow(level, at).add(0, 0.05, 0);
        Flashes.shock(g, UP, 0.3f, 2.4f * s, 0.1f, WHITE, col, 0.8f, 0.02f, 7, now);
        for (int i = 0; i < 3; i++) {
            double a = RNG.nextDouble() * Mth.TWO_PI;
            Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
            MiwaSpectacle.gash(g, g.add(out.scale((1.1 + RNG.nextDouble() * 0.9) * s)), 0.07f, false, now, 18);
        }
        debris(level, g.add(0, 0.1, 0), q(Math.round(7 * s)), 0.3);
    }

    /** How many stored cuts she has just put into her sword, and when. */
    private static final java.util.Map<Integer, long[]> SPENT = new java.util.HashMap<>();

    private static void spend(int id, long now, float ticks) {
        int cuts = BattoCircleRenderer.takeCuts(id, now, ticks);
        if (cuts > 0) SPENT.put(id, new long[] {cuts, now});
    }

    private static int spent(int id, long now) {
        long[] s = SPENT.get(id);
        return s == null || now < s[1] || now - s[1] > 80 ? 0 : (int) s[0];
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

    /** The end of it: burst after burst of sparks, the ground thrown up, rings rolling out. */
    private static void burstOpen(ClientLevel level, Vec3 at, Vec3 toward, float size, boolean gold, Minecraft mc) {
        long now = level.getGameTime();
        float[] col = gold ? GOLD : PALE;
        Vec3 g = groundBelow(level, at).add(0, 0.05, 0), d = toward.subtract(at).normalize();
        MiwaSpectacle.grind(at, d.add(0, 0.6, 0), 60, 0.25 * size, 4, now);
        Flashes.flash(at, size * 0.8f, 0.4f, WHITE, 1f, 5, now);
        Flashes.shock(g, UP, 0.4f, size * 1.6f, 0.22f, WHITE, col, 1f, 0.02f, 9, now);
        Flashes.shock(at, d, 0.3f, size, 0.16f, WHITE, col, 1f, 0.12f, 8, now + 1);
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
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        BattoCircleRenderer.tick(mc.level, now);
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
