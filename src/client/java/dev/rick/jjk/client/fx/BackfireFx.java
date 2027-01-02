package dev.rick.jjk.client.fx;

import dev.rick.jjk.registry.ModSounds;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.client.hud.GojoPresentation;
import dev.rick.jjk.client.particle.EnergyParticle.Sprite;
import dev.rick.jjk.client.render.Flashes;
import dev.rick.jjk.client.render.Glow;
import dev.rick.jjk.client.render.ShrineDomainRenderer;
import dev.rick.jjk.core.net.FxPayload;
import dev.rick.jjk.ryu.RyuCombat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import com.mojang.math.Axis;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static dev.rick.jjk.client.fx.ClientFx.*;

/**
 * The first awakening, gone wrong ({@code backfire/Backfire}), as it is seen: Sukuna loose, with his shrine in the open; Ryu's hair
 * smoking, then on fire, then burnt; everything there is, for Gojo; the reels that stop one short; the blade that won't come.
 */
public final class BackfireFx {
    private static final float[] ASH = {0.25f, 0.24f, 0.25f}, FIRE = YujiFx.FIRE, CORE = YujiFx.FIRE_CORE, INK = YujiFx.INK;
    private static final int SOOT = 0x2A2826, GREY = 0x6E6A68, PALE = 0xB8B4B0;

    /** Sukuna's: from when he has the body until it is taken back. */
    private static final class Out {
        Vec3 at, look;
        float radius;
        long start, shrine = -1, gone = Long.MAX_VALUE / 2;
    }

    /** Ryu's hair: when it came up (a Ryu the barber hasn't had yet has it only for this), when it began to smoke, when it caught, when it went out, and until when it stays burnt. */
    private static final class Hair {
        long grows, smokes, burns, out, until;
    }

    private static final class Reels {
        Vec3 at, look;
        long start;
        int[] stops;
        int dark;
        boolean fallen;
    }

    private record Later(long when, Runnable what) {}

    private static final Map<Integer, Out> OUT = new HashMap<>();
    private static final Map<Integer, Hair> HAIR = new HashMap<>();
    private static final Map<Integer, Reels> REELS = new HashMap<>();
    private static final List<Later> LATER = new ArrayList<>();
    /** Everything at once: until when, since when. For whoever's eyes this is only. */
    private static long allFrom = -1, allTo = -1, whiteTo = -1, darkTo = -1;
    private static ClientLevel in;

    private BackfireFx() {}

    private static void later(int ticks, Runnable what) {
        LATER.add(new Later(in.getGameTime() + ticks, what));
    }

    private static void say(int who, int in, int ticks, float side, String what) {
        later(in, () -> GojoPresentation.say(who, what, ticks, side));
    }

    private static void vanilla(ClientLevel level, Vec3 at, SoundEvent s, float volume, float pitch) {
        level.playLocalSound(at.x, at.y, at.z, s, SoundSource.PLAYERS, volume, pitch, false);
    }

    /** One bit of something: a cube, or with those off a soft one. */
    private static void bit(ClientLevel level, Vec3 at, Vec3 vel, float size, int from, int to, int life, float gravity) {
        if (Voxels.on()) Voxels.loose(at, vel, size, from, to, life, gravity, null);
        else add(level, at, vel, Sprite.SMOKE, new float[] {(from >> 16 & 255) / 255f, (from >> 8 & 255) / 255f, (from & 255) / 255f}, 0.8f, size * 1.6f, size * 0.6f, life).gravity(gravity);
    }

    static void play(FxPayload p, Minecraft mc, ClientLevel level, Vec3 pos, Vec3 dir, float s, boolean mine, long now) {
        if (in != level) clear(level);
        int id = p.entityId();
        Vec3 d = dir.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : dir.normalize();
        switch (p.id()) {
            case "bf_start" -> {
                if (mine) BackfireCamera.start(Math.round(s), d);
                if (Math.round(s) == 1) {
                    Hair h = new Hair();
                    h.grows = now;
                    h.smokes = h.burns = h.out = h.until = now + 200;
                    HAIR.put(id, h);
                }
            }
            case "bf_stop" -> {
                if (mine) BackfireCamera.stop();
                Out o = OUT.get(id);
                if (o != null) o.gone = Math.min(o.gone, now);
                Hair h = HAIR.get(id);
                if (h != null && h.out > now) h.out = now;
                if (mine) allTo = -1;
            }

            // ------------------------------------------------ Sukuna
            case "bf_sukuna" -> {
                Out o = new Out();
                o.at = pos;
                o.look = d;
                o.radius = s;
                o.start = now;
                OUT.put(id, o);
                say(id, 62, 34, 1f, "AH...\nFRESH AIR.");
                say(id, 100, 40, -1f, "LET'S SEE\nWHAT\nBREAKS.");
                say(id, 182, 44, 1f, "MALEVOLENT\nSHRINE.");
                say(id, 352, 30, 1f, "OPEN.");
            }
            case "bf_cut" -> cut(level, pos, d, (float) dir.length(), s, now);
            case "bf_shrine" -> {
                Out o = OUT.get(id);
                if (o == null) return;
                o.shrine = now;
                o.gone = now + (long) s;
                follow("shrine_music", id, 3f);
                sound("shrine_splash", pos, 2.5f, 0.7f);
            }
            case "bf_shred" -> shred(level, pos, s, now);
            case "bf_flame" -> {
                stopSound("shrine_music");
                sound("open_explode", pos, 6f, 0.65f);
                sound("max_red_explosion", pos, 4f, 0.7f);
                double near = mc.gameRenderer.mainCamera().position().distanceTo(pos);
                if (Voxels.on()) Voxels.inferno(level, pos, s / 12f, near);
                Vec3 g = groundBelow(level, pos);
                for (int i = 0; i < q(120); i++) {
                    double a = RNG.nextDouble() * Mth.TWO_PI, r = Math.sqrt(RNG.nextDouble()) * s * 1.6;
                    add(level, g.add(Math.cos(a) * r, RNG.nextDouble() * 3, Math.sin(a) * r), new Vec3(Math.cos(a) * 0.1, 0.15 + RNG.nextDouble() * 0.35, Math.sin(a) * 0.1), Sprite.SMOKE, i % 3 == 0 ? INK : ASH, 0.8f, 3f, 5f, 90 + RNG.nextInt(60));
                }
            }
            case "bf_ruin" -> {
                Vec3 mid = pos.add(d.scale(18));
                for (int i = 0; i < q(16); i++) {
                    double a = RNG.nextDouble() * Mth.TWO_PI, r = Math.sqrt(RNG.nextDouble()) * s;
                    Vec3 at = i % 2 == 0 ? mid.add(gauss(5), -2, gauss(5)) : pos.add(Math.cos(a) * r, 0, Math.sin(a) * r);
                    add(level, at, new Vec3(gauss(0.01), 0.06 + RNG.nextDouble() * 0.08, gauss(0.01)), Sprite.SMOKE, i % 3 == 0 ? INK : ASH, 0.55f, 1.6f, 3.6f, 90);
                    if (i % 2 == 0) bit(level, at.add(gauss(3), 1, gauss(3)), new Vec3(gauss(0.03), 0.09 + RNG.nextDouble() * 0.08, gauss(0.03)), 0.1f, 0xFFC060, 0xA02000, 50, 0);
                }
            }
            case "bf_yuji" -> {
                sound("awaken_grab", pos, 1.6f, 0.8f);
                sound("divergent_charge", pos, 1.2f, 0.7f);
                say(id, 2, 20, 1f, "HM?");
                say(id, 26, 24, -1f, "GET...\nBACK...\nIN!");
                for (int k = 0; k < 4; k++) later(k * 9, () -> {
                    Entity e = level.getEntity(id);
                    if (e == null) return;
                    Vec3 c = e.position().add(0, 1.2, 0);
                    sparks(level, c, Vec3.ZERO, q(14), 0.35, YujiFx.CE, 0.1f, 14);
                    for (int i = 0; i < 4; i++) Flashes.bolt(c, c.add(randomUnit().scale(1.6)), 0.05f, YujiFx.CE_LIGHT, 1f, 5, level.getGameTime());
                });
                // Then only the wind, and what he sees when he looks up.
                say(id, 122, 32, 1f, "...NO.");
            }

            // ------------------------------------------------ Ryu
            case "bf_sputter" -> {
                sound("ryu_granite_fire_hard", pos, 1.6f, 0.75f + 0.5f * s);
                Vec3 end = pos.add(dir);
                Flashes.beam(pos, end, 1.3f * s, RyuFx.RYU, 0.95f, 4, now);
                Flashes.beam(pos, end, 0.6f * s, WHITE, 1f, 3, now);
                Flashes.flash(pos, 1.6f * s, 0.4f, RyuFx.RYU_LIGHT, 1f, 4, now);
                for (int i = 0; i < q(40); i++) bit(level, pos.add(dir.scale(RNG.nextDouble() * 0.7)).add(randomUnit().scale(0.5 * s)), d.scale(0.5 + RNG.nextDouble() * 0.8).add(randomUnit().scale(0.12)), 0.1f + 0.22f * RNG.nextFloat(),
                        i % 3 == 0 ? 0xF0FAFF : 0x62B4FF, 0x1440B8, 9 + RNG.nextInt(8), 0.01f);
                puff(level, pos, 5, 0.12);
            }
            case "bf_choke" -> {
                sound("ryu_granite_charge", pos, 1.2f, 0.45f);
                vanilla(level, pos, ModSounds.get("real_hiss"), 1.2f, 0.6f);
                puff(level, pos, 34, 0.22);
                for (int k : new int[] {9, 13, 17}) later(k, () -> {
                    Vec3 at = brow(level, id);
                    if (at != null) puff(level, at, 9, 0.16);
                });
                say(id, 30, 26, 1f, "...WHERE'S\nTHAT SMOKE\nFROM?");
            }
            case "bf_hair" -> {
                Hair h = HAIR.computeIfAbsent(id, k -> new Hair());
                h.smokes = now;
                h.burns = now + (long) dir.x;
                h.out = h.burns + (long) dir.y;
                h.until = h.out + (long) dir.z;
                HAIR.put(id, h);
            }
            case "bf_whoomp" -> {
                vanilla(level, pos, ModSounds.get("real_ignite"), 1.6f, 0.7f);
                sound("open_fire", pos, 1.2f, 1.2f);
                Flashes.flash(pos, 0.6f, 3.2f, FIRE, 1f, 8, now);
                for (int i = 0; i < q(60); i++) bit(level, pos.add(randomUnit().scale(0.3)), randomUnit().scale(0.18).add(0, 0.2, 0), 0.1f + 0.16f * RNG.nextFloat(), 0xFFF0B0, 0xD03000, 14 + RNG.nextInt(12), -0.004f);
                say(id, 0, 22, 1f, "THE HAIR!!");
            }
            case "bf_hot" -> GojoPresentation.say(id, switch (Math.round(s)) {
                case 0 -> "HOT!\nHOT! HOT!";
                case 1 -> "NOT\nTHE HAIR!";
                case 2 -> "PUT IT\nOUT!!";
                default -> "WATER!\nWHERE'S\nWATER?!";
            }, 20, s % 2 == 0 ? -1f : 1f);
            case "bf_doused" -> {
                Hair h = HAIR.get(id);
                if (h != null) {
                    long burnt = h.until - h.out;
                    h.out = now;
                    h.until = now + burnt;
                }
                vanilla(level, pos, ModSounds.get("real_hiss"), 1.4f, dir.x > 0 ? 1f : 0.8f);
                puff(level, pos, dir.x > 0 ? 46 : 26, 0.14);
                if (mine && s > 0) BackfireCamera.out(flatLook(level, id));
                if (s > 0) {
                    say(id, 38, 6, 1f, "TSS!");
                    say(id, 46, 26, -1f, "...NOBODY\nSAW THAT.");
                }
            }

            // ------------------------------------------------ Gojo
            case "bf_everything" -> {
                sound("infinity_on", pos, 2f, 0.7f);
                sound("max_charge", pos, 1.6f, 0.8f);
                say(id, 4, 26, 1f, "I CAN SEE\nALL OF IT.");
                say(id, 34, 22, -1f, "ALL OF\nIT--");
                everything(id, (int) s);
                if (mine) {
                    allFrom = now;
                    allTo = now + (long) s;
                }
            }
            case "bf_surge" -> {
                sound("infinity_ripple", pos, 2f, 1.3f - s * 0.07f);
                sound("kit_shockwave", pos, 1.2f, 1.2f);
                Flashes.airRing(pos, new Vec3(0, 1, 0), 0.6f, s, 0.5f, BLUE_LIGHT, 0.9f, 1f, 10, now);
                Flashes.ring(pos, 0.4f, s, WHITE, 0.8f, 9, now);
                for (int i = 0; i < q(46); i++) {
                    Vec3 out = randomUnit();
                    bit(level, pos.add(out.scale(0.9)), out.multiply(1, 0.4, 1).scale(0.12 * s), 0.12f + 0.12f * RNG.nextFloat(), 0xF0FAFF, 0x2C74F0, 10 + RNG.nextInt(8), 0);
                }
            }
            case "bf_white" -> {
                sound("infinity_off", pos, 2f, 0.6f);
                Flashes.flash(pos, 12f, 2f, WHITE, 1f, 16, now);
                Flashes.beam(pos.add(0, -1.6, 0), pos.add(0, 60, 0), 2.4f, BLUE_LIGHT, 0.9f, 16, now);
                if (mine) {
                    whiteTo = now + 26;
                    // The ringing in the ears.
                    vanilla(level, pos, ModSounds.get("real_bell_rings"), 0.9f, 2f);
                }
                say(id, 44, 40, 1f, "...TOO MUCH.");
            }

            // ------------------------------------------------ Yuta (the entity is Rika but for the blow)
            case "bf_who" -> {
                sound("rika_voice", pos, 1.4f, 0.75f);
                GojoPresentation.say(id, "WHO...\nARE YOU?", 34, 1f);
            }
            case "bf_roar" -> {
                sound("rika_voice", pos, 3f, 0.55f);
                sound("rika_summon", pos, 1.5f, 0.6f);
                GojoPresentation.say(id, "WHERE IS\nYUTA?!", 26, 1f);
                for (int k = 0; k < 5; k++) Flashes.shock(pos.add(d.scale(0.8)), d, 0.4f, 5f, 0.35f, PURPLE_LIGHT, 0.7f, 1f, 10, now + k * 3L);
                for (int i = 0; i < q(40); i++) bit(level, pos.add(d.scale(1)), d.scale(0.4 + RNG.nextDouble() * 0.5).add(randomUnit().scale(0.16)), 0.1f + 0.14f * RNG.nextFloat(), 0xF7B0FF, 0x500860, 16 + RNG.nextInt(10), 0.01f);
            }
            case "bf_struck" -> {
                sound("kit_hit_heavy", pos, 2f, 0.8f);
                sound("ground_impact", pos, 1.6f, 0.8f);
                Flashes.flash(pos, 1f, 4f, PURPLE_LIGHT, 1f, 7, now);
                impactStar(pos, d, 14, 3f, 0.12f, PURPLE_LIGHT, now);
                kickOff(level, pos, d, 1.6f, now);
                if (mine) ScreenEffects.flash(0x90F7B0FF, 8);
                say(id, 54, 34, 1f, "RIKA...\nIT'S ME.");
            }

            // ------------------------------------------------ Hakari
            case "bf_reels" -> {
                Reels r = new Reels();
                r.look = flatLook(level, id);
                r.at = pos.add(r.look.scale(3.4)).add(0, 3.0, 0);
                r.start = now;
                r.stops = new int[] {(int) dir.x, (int) dir.y, (int) dir.z};
                r.dark = Math.round(s);
                REELS.put(id, r);
                sound("gamble_spin", pos, 1.4f, 0.9f);
                sound("gamble_visual", pos, 1.2f, 1f);
                say(id, r.stops[1] + 6, 20, 1f, "COME ON...");
                say(id, r.stops[2] - 27, 22, 1f, "YES!!");
                say(id, r.stops[2] + 14, 24, -1f, "...HUH?");
            }
            case "bf_lights" -> {
                sound("idg_sealed", pos, 1.6f, 0.6f);
                vanilla(level, pos, ModSounds.get("real_glass"), 1f, 0.5f);
                if (mine) darkTo = now + 26;
            }

            // ------------------------------------------------ Miwa
            case "bf_draw" -> {
                sound("miwa_step", pos, 1.2f, 0.8f);
                later(6, () -> {
                    sound("miwa_sheath", pos, 1.5f, 1.4f);
                    sound("parry", pos, 1.2f, 0.7f);
                    Vec3 at = pos.add(d.scale(0.45));
                    Flashes.flash(at, 0.3f, 0.9f, WHITE, 1f, 5, level.getGameTime());
                    sparks(level, at, d, q(16), 0.3, new float[] {1f, 0.95f, 0.8f}, 0.06f, 10);
                });
                say(id, 12, 22, 1f, "IT...\nWON'T...");
            }
            case "bf_stuck" -> {
                sound("block", pos, 1f, 1.5f);
                Vec3 at = pos.add(d.scale(0.45));
                sparks(level, at, d, q(10), 0.24, new float[] {1f, 0.95f, 0.8f}, 0.05f, 9);
                Flashes.ring(at, 0.1f, 0.9f, WHITE, 0.6f, 5, now);
            }
            case "bf_home" -> {
                sound("miwa_m1_sheath", pos, 2f, 0.8f);
                Flashes.flash(pos.add(d.scale(0.4)), 0.2f, 0.7f, WHITE, 1f, 5, now);
                Flashes.ground(pos.add(0, -0.85, 0), 4f, 0.3f, WHITE, 0.5f, 14, now);
                say(id, 14, 34, -1f, "...SORRY.");
            }
            default -> {}
        }
    }

    private static Vec3 flatLook(ClientLevel level, int id) {
        Entity e = level.getEntity(id);
        return Vec3.directionFromRotation(0, e == null ? 0 : e.getYRot());
    }

    // ---------------------------------------------------------------- Sukuna's

    /** A cut from him to the edge of it, as high as the roofs: the line of it in the air first, then everything it went through. */
    private static void cut(ClientLevel level, Vec3 pos, Vec3 d, float length, float lean, long now) {
        sound("dismantle_finish", pos, 4f, 0.55f + RNG.nextFloat() * 0.15f);
        sound("dismantle_slash", pos.add(d.scale(length * 0.5)), 4f, 0.5f);
        sound("ground_impact", pos.add(d.scale(length * 0.6)), 3f, 0.7f);
        Vec3 side = new Vec3(-d.z, 0, d.x), up = new Vec3(0, 1, 0).add(side.scale(lean));
        Vec3 a = pos.add(d.scale(1.5)), b = pos.add(d.scale(length));
        // One edge of it runs along the ground, the other up through the sky, and between them it is a sheet.
        YujiFx.line(a, b, 0.5f, INK, 1f, 16, now);
        YujiFx.line(a, b, 0.2f, WHITE, 1f, 11, now);
        YujiFx.line(a, b.add(up.scale(17)), 0.45f, INK, 1f, 14, now + 1);
        YujiFx.line(a, b.add(up.scale(17)), 0.16f, WHITE, 1f, 9, now + 1);
        for (int i = 1; i <= 5; i++) YujiFx.line(a.add(d.scale(i * 2)), b.add(up.scale(i * 2.8)), 0.05f, WHITE, 0.7f, 7, now + i / 2);
        YujiFx.crescent(pos.add(d.scale(1.8)), d, 3f, 0.25f, WHITE, 1f, 6, now, lean);
        for (int i = 0; i < q(90); i++) {
            Vec3 at = pos.add(d.scale(3 + RNG.nextDouble() * (length - 3)));
            Vec3 g = groundBelow(level, at);
            int c = Voxels.colour(level, net.minecraft.core.BlockPos.containing(g.add(side.scale(i % 2 == 0 ? 2 : -2)).add(0, -0.6, 0)));
            bit(level, g.add(0, RNG.nextDouble() * 0.6, 0), side.scale(gauss(0.18)).add(d.scale(0.12)).add(0, 0.25 + RNG.nextDouble() * 0.55, 0), 0.15f + 0.45f * RNG.nextFloat() * RNG.nextFloat(), c, i % 3 == 0 ? SOOT : c, 34 + RNG.nextInt(26), 0.045f);
        }
    }

    /** The slashes that never stop, over all he can reach. */
    private static void shred(ClientLevel level, Vec3 pos, float reach, long now) {
        sound("dismantle_slash", pos.add(gauss(reach * 0.4), 3, gauss(reach * 0.4)), 2.2f, 0.7f + RNG.nextFloat() * 0.5f);
        if (RNG.nextInt(3) == 0) sound("shrine_ring", pos.add(gauss(reach * 0.4), 2, gauss(reach * 0.4)), 1.6f, 0.8f + RNG.nextFloat() * 0.4f);
        if (RNG.nextInt(3) == 0) sound("ground_impact", pos.add(gauss(reach * 0.5), 0, gauss(reach * 0.5)), 2f, 0.6f + RNG.nextFloat() * 0.3f);
        for (int i = 0; i < Math.max(6, q(20)); i++) {
            double a = RNG.nextDouble() * Mth.TWO_PI, r = 4 + Math.sqrt(RNG.nextDouble()) * (reach - 4);
            Vec3 at = pos.add(Math.cos(a) * r, RNG.nextDouble() * RNG.nextDouble() * 17, Math.sin(a) * r);
            Vec3 way = randomUnit().multiply(1, 0.55, 1).normalize().scale(3 + RNG.nextDouble() * 6);
            boolean dark = i % 3 == 0;
            YujiFx.line(at.subtract(way), at.add(way), dark ? 0.2f : 0.11f, dark ? INK : WHITE, 1f, 3 + RNG.nextInt(3), now + RNG.nextInt(3));
        }
        for (int i = 0; i < q(26); i++) {
            double a = RNG.nextDouble() * Mth.TWO_PI, r = 5 + Math.sqrt(RNG.nextDouble()) * (reach - 5);
            Vec3 g = groundBelow(level, pos.add(Math.cos(a) * r, 2 + RNG.nextInt(5), Math.sin(a) * r));
            int c = Voxels.colour(level, net.minecraft.core.BlockPos.containing(g.add(0, -0.6, 0)));
            bit(level, g, new Vec3(gauss(0.14), 0.2 + RNG.nextDouble() * 0.5, gauss(0.14)), 0.16f + 0.5f * RNG.nextFloat() * RNG.nextFloat(), i % 6 == 0 ? 0x900810 : c, i % 4 == 0 ? SOOT : c, 26 + RNG.nextInt(22), 0.045f);
            if (i % 3 == 0) add(level, g, new Vec3(gauss(0.03), 0.05, gauss(0.03)), Sprite.SMOKE, ASH, 0.45f, 1.2f, 3f, 40);
        }
    }

    // ---------------------------------------------------------------- Ryu's hair

    private static void puff(ClientLevel level, Vec3 at, int n, double speed) {
        for (int i = 0; i < q(n); i++) {
            Vec3 v = randomUnit().scale(speed * (0.3 + 0.7 * RNG.nextDouble()));
            bit(level, at.add(randomUnit().scale(0.15)), v.add(0, 0.05, 0), 0.12f + 0.2f * RNG.nextFloat(), i % 3 == 0 ? PALE : GREY, SOOT, 22 + RNG.nextInt(20), -0.003f);
        }
    }

    /** Where the front of their hair is. */
    private static Vec3 brow(ClientLevel level, int id) {
        return level.getEntity(id) instanceof LivingEntity e && !e.isRemoved() ? RyuCombat.pompadour(e) : null;
    }

    /** How much of a pompadour whoever has none of their own has just now (0..1). */
    public static float grown(int id, float partial) {
        Hair h = HAIR.isEmpty() ? null : HAIR.get(id);
        if (h == null || in == null) return 0;
        float t = in.getGameTime() + partial;
        return Math.min(Mth.clamp((t - h.grows) / 12f, 0, 1), Mth.clamp((h.until - t) / 30f, 0, 1));
    }

    /** How burnt their hair is (0..1), and how much of it is alight (1..2 on top): for {@link dev.rick.jjk.client.render.PompadourLayer}. */
    public static float burnt(int id, float partial) {
        Hair h = HAIR.isEmpty() ? null : HAIR.get(id);
        if (h == null || in == null) return 0;
        float t = in.getGameTime() + partial;
        if (t < h.smokes) return 0;
        if (t < h.burns) return 0.35f * Mth.clamp((t - h.smokes) / (h.burns - h.smokes), 0, 1);
        if (t < h.out) return 1 + Mth.clamp((t - h.burns) / 6f, 0.05f, 1);
        return Mth.clamp((h.until - t) / 100f, 0, 1);
    }

    private static void hair(ClientLevel level, int id, Hair h, long now) {
        if (!(level.getEntity(id) instanceof LivingEntity e) || e.isInvisible()) return;
        Vec3 tip = RyuCombat.pompadour(e), back = e.getEyePosition().add(0, 0.34, 0);
        boolean own = e == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson();
        if (now < h.smokes) return;
        if (now < h.burns) {
            // More of it all the time.
            float k = (now - h.smokes) / (float) (h.burns - h.smokes);
            for (int i = 0; i < 1 + (int) (3 * k); i++) if (RNG.nextFloat() < 0.35f + k) {
                bit(level, back.lerp(tip, RNG.nextDouble()), new Vec3(gauss(0.012), 0.05 + 0.04 * RNG.nextDouble(), gauss(0.012)), 0.07f + 0.12f * k * RNG.nextFloat(), k > 0.6f ? GREY : PALE, SOOT, 26 + RNG.nextInt(18), -0.002f);
            }
            if (k > 0.7f && now % 3 == 0) bit(level, tip, new Vec3(gauss(0.03), 0.08, gauss(0.03)), 0.05f, 0xFFD070, 0xC02800, 12, 0.004f);
        } else if (now < h.out) {
            for (int i = 0; i < 5; i++) {
                Vec3 at = back.lerp(tip, RNG.nextDouble()).add(gauss(0.1), 0.04, gauss(0.1));
                if (own && i > 1) break;
                bit(level, at, new Vec3(gauss(0.015), 0.07 + 0.08 * RNG.nextDouble(), gauss(0.015)).add(e.getDeltaMovement().multiply(-0.2, 0, -0.2)), 0.1f + 0.15f * RNG.nextFloat(), i % 3 == 0 ? 0xFFF4B8 : 0xFFA828, i % 2 == 0 ? 0xD02800 : 0x701000, 9 + RNG.nextInt(8), -0.004f);
            }
            if (now % 2 == 0) bit(level, tip.add(0, 0.4, 0), new Vec3(gauss(0.02), 0.11, gauss(0.02)), 0.2f + 0.1f * RNG.nextFloat(), SOOT, GREY, 34, -0.002f);
            if (now % 3 == 0) Flashes.flash(back.lerp(tip, 0.6).add(0, 0.2, 0), 1.0f + RNG.nextFloat() * 0.4f, FIRE, 4, now);
            if (now % 14 == 0) vanilla(level, tip, ModSounds.get("real_fire"), 1.6f, 1.1f);
        } else if (now % (now < h.out + 160 ? 4 : 14) == 0) {
            bit(level, back.lerp(tip, 0.4 + 0.6 * RNG.nextDouble()), new Vec3(gauss(0.008), 0.04, gauss(0.008)), 0.08f, GREY, SOOT, 34, -0.001f);
        }
    }

    // ---------------------------------------------------------------- everything

    /** From every side, all of it into one head; more and more of it. */
    private static void everything(int id, int ticks) {
        for (int t = 0; t < ticks; t += 2) {
            float k = t / (float) ticks;
            later(t, () -> {
                Entity e = in.getEntity(id);
                if (e == null) return;
                Vec3 head = e.getEyePosition();
                long now = in.getGameTime();
                for (int i = 0; i < q((int) (6 + 26 * k)); i++) {
                    Vec3 out = randomUnit(), at = head.add(out.scale(5 + 9 * RNG.nextDouble()));
                    if (Voxels.on()) Voxels.loose(at, out.cross(new Vec3(0, 1, 0)).scale(0.2), 0.08f + 0.14f * RNG.nextFloat(), i % 3 == 0 ? 0xFFFFFF : 0x9CD8FF, 0xFFFFFF, 22, 0, head);
                    else add(in, at, out.scale(-0.4), Sprite.GLOW, BLUE_LIGHT, 1f, 0.2f, 0.05f, 16);
                    if (i % 4 == 0) Flashes.beam(at, head.add(out.scale(0.5)), 0.03f + 0.03f * k, i % 8 == 0 ? WHITE : BLUE_LIGHT, 0.7f, 4, now);
                }
                Flashes.flash(head, 0.6f + 1.4f * k, WHITE, 4, now);
            });
            if (t % 8 == 0) later(t, () -> {
                Entity e = in.getEntity(id);
                if (e != null) sound("infinity_ripple", e.getEyePosition(), 0.6f + k, 0.8f + 1.1f * k);
            });
        }
    }

    // ---------------------------------------------------------------- each tick

    private static void clear(ClientLevel level) {
        OUT.clear();
        HAIR.clear();
        REELS.clear();
        LATER.clear();
        allFrom = allTo = whiteTo = darkTo = -1;
        BackfireCamera.stop();
        in = level;
    }

    public static void tick(Minecraft mc) {
        if (mc.level != in) clear(mc.level);
        if (in == null) return;
        long now = in.getGameTime();
        for (int i = 0; i < LATER.size(); i++) if (LATER.get(i).when <= now) LATER.remove(i--).what.run();
        OUT.values().removeIf(o -> now > o.gone + 30 || now > o.start + 700);
        HAIR.values().removeIf(h -> now > h.until);
        REELS.values().removeIf(r -> now > r.start + r.dark + 12);
        Vec3 eye = mc.player == null ? Vec3.ZERO : mc.player.position();
        for (Out o : OUT.values()) {
            double far = eye.distanceTo(o.at);
            if (now > o.gone || far > o.radius * 2.2) continue;
            // The light goes out of the day, and it is red.
            ScreenEffects.tint(o.shrine >= 0 ? 0x4A300004 : 0x2C300004, 6);
            for (int i = 0; i < q(4); i++) bit(in, eye.add(gauss(9), 6 + RNG.nextDouble() * 4, gauss(9)), new Vec3(gauss(0.02), -0.05, gauss(0.02)), 0.05f, i % 3 == 0 ? 0xC02010 : GREY, SOOT, 60, 0);
            if (o.shrine >= 0 && now % 4 == 0) ScreenEffects.shake(0.55f, 8);
        }
        HAIR.forEach((id, h) -> hair(in, id, h, now));
        REELS.forEach((id, r) -> reels(id, r, now));
        if (now < allTo) {
            float k = (now - allFrom) / (float) (allTo - allFrom);
            ScreenEffects.tint((int) (200 * k * k) << 24 | 0xDDF2FF, 3);
            ScreenEffects.fovHold(0.16f * k);
            if (now % 3 == 0) ScreenEffects.shake(0.55f + 0.5f * k, 5);
        }
        if (now < whiteTo) ScreenEffects.tint(0xFFFFFFFF, 4);
        if (now < darkTo) ScreenEffects.tint(0xF0000000, 4);
        BackfireCamera.tick(mc);
    }

    // ---------------------------------------------------------------- in the world

    public static void render(SubmitNodeCollector c, PoseStack ps, Vec3 cam, float partial) {
        if (in == null) return;
        float time = in.getGameTime() + partial;
        for (Out o : OUT.values()) {
            if (o.shrine < 0) continue;
            // It comes up out of the ground behind him, and goes down into the flame.
            float up = Mth.clamp((time - o.shrine) / 24f, 0, 1), down = Mth.clamp((time - o.gone) / 14f, 0, 1);
            up = 1 - (1 - up) * (1 - up) * (1 - up);
            if (down >= 1) continue;
            Vec3 at = o.at.subtract(o.look.scale(11));
            ps.pushPose();
            ps.translate(at.x - cam.x, at.y - cam.y - 16 * (1 - up) - 16 * down, at.z - cam.z);
            ps.rotate(Axis.YP.rotationDegrees(180 - (float) Math.toDegrees(Math.atan2(-o.look.x, o.look.z))));
            ps.scale(0.85f, 0.85f, 0.85f);
            ShrineDomainRenderer.standing(c, ps, in, at);
            ps.popPose();
        }
        for (Reels r : REELS.values()) if (!r.fallen) reels(c, ps, cam, r, time - r.start);
    }

    // ---------------------------------------------------------------- the reels

    /** A digit a line, five across and seven down. */
    private static final String[] DIGITS = {
            "01110100011001110101110011000101110", "00100011000010000100001000010001110", "01110100010000100010001000100011111", "11111000100010000010000011000101110", "00010001100101010010111110001000010",
            "11111100001111000001000011000101110", "00110010001000011110100011000101110", "11111000010001000100010000100001000", "01110100011000101110100011000101110", "01110100011000101111000010001001100"};
    private static final float CELL = 0.17f;

    /** What reel {@code i} shows {@code t} ticks in: where it is between one number and the next (they count down). */
    private static float shows(Reels r, int i, float t) {
        int stop = r.stops[i];
        if (i < 2) return t >= stop ? 7 : 7 + (stop - t) * 0.9f;
        // The last one slows; it is on the seven; it stays there long enough to be believed. And then it isn't.
        int seven = stop - 30;
        if (t < seven) return 7 + (float) Math.pow(seven - t, 1.25) * 0.28f;
        return t < stop ? 7 : 7 - Mth.clamp((t - stop) / 3f, 0, 1);
    }

    private static void reels(int id, Reels r, long now) {
        int t = (int) (now - r.start);
        for (int i = 0; i < 3; i++) if (t < r.stops[i] && Mth.floor(shows(r, i, t)) != Mth.floor(shows(r, i, t + 1)) && (i == 2 || t % 3 == 0)) sound("gamble_spin", r.at, 0.25f, 1.4f + 0.2f * i);
        if (t == r.stops[2] - 30) sound("gamble_stop", r.at, 1.6f, 1.2f);
        if (t == r.stops[2]) sound("rhythm_tick", r.at, 2f, 0.6f);
        for (int i = 0; i < 2; i++) if (t == r.stops[i] || i == 1 && t == r.stops[2] - 30) {
            Flashes.flash(at(r, i == 1 && t != r.stops[1] ? 2 : i), 0.8f, 2f, new float[] {1f, 0.85f, 0.3f}, 0.8f, 6, now);
        }
        if (t < r.dark || r.fallen) return;
        // The lights go: they drop out of the air.
        r.fallen = true;
        Vec3 side = new Vec3(-r.look.z, 0, r.look.x);
        for (int i = 0; i < 3; i++) for (int y = 0; y < 9; y++) for (int x = 0; x < 7; x++) {
            Vec3 p = at(r, i).add(side.scale((x - 3) * CELL)).add(0, (4 - y) * CELL, 0);
            bit(in, p, new Vec3(gauss(0.03), gauss(0.03), gauss(0.03)), CELL, (x + y) % 3 == 0 ? 0x6A1A44 : 0x2A1020, 0x100810, 40 + RNG.nextInt(20), 0.04f);
        }
    }

    private static Vec3 at(Reels r, int i) {
        return r.at.add(new Vec3(-r.look.z, 0, r.look.x).scale((i - 1) * 1.45));
    }

    private static void reels(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Reels r, float t) {
        // Read the right way round from either side.
        boolean front = cam.subtract(r.at).dot(r.look) < 0;
        float grow = Mth.clamp(t / 8f, 0, 1), drop = t > r.stops[2] ? 0.12f * Mth.sin(Mth.clamp((t - r.stops[2]) / 6f, 0, 1) * Mth.PI) : 0;
        ps.pushPose();
        ps.translate(r.at.x - cam.x, r.at.y - cam.y - drop, r.at.z - cam.z);
        ps.rotate(Axis.YP.rotationDegrees((front ? 0 : 180) - (float) Math.toDegrees(Math.atan2(-r.look.x, r.look.z))));
        ps.scale(grow, grow, grow);
        boolean lost = t >= r.stops[2] + 2;
        // Failing: they flicker before they go.
        boolean lit = !lost || t < r.dark - 14 || ((int) t * 7919 & 3) == 0;
        c.submitCustomGeometry(ps, Glow.SOLID, (pose, buf) -> {
            for (int i = 0; i < 3; i++) {
                float x0 = (1 - i) * 1.45f, at = shows(r, i, t);
                boolean seven = t >= (i < 2 ? r.stops[i] : r.stops[2] - 30) && !(i == 2 && lost);
                // The frame: lights running round it.
                for (int y = 0; y < 9; y++) for (int x = 0; x < 7; x++) {
                    boolean edge = x == 0 || x == 6 || y == 0 || y == 8;
                    int run = Math.floorMod(x + y - (int) (t / 2), 4);
                    int col = !edge ? 0x14060F : !lit ? 0x301020 : lost ? (run == 0 ? 0x8A2030 : 0x4A1020) : run == 0 ? 0xFFE890 : seven ? 0xFFB020 : 0xF03090;
                    Voxels.cube(pose, buf, x0 + (3 - x) * CELL, (4 - y) * CELL, edge ? 0.02f : 0.12f, CELL * 0.5f, col, 63);
                }
                // The number going by, and the one after it.
                int whole = Mth.floor(at);
                float off = at - whole;
                for (int k = 0; k < 2; k++) {
                    String d = DIGITS[Math.floorMod(whole + k, 10)];
                    boolean six = i == 2 && lost;
                    int col = !lit ? 0x40202C : six ? 0xD8E0F0 : Math.floorMod(whole + k, 10) == 7 ? (seven && (int) (t / 3) % 2 == 0 ? 0xFFFFFF : 0xFFD040) : 0xFFFFFF;
                    for (int n = 0; n < 35; n++) {
                        if (d.charAt(n) == '0') continue;
                        float y = 3 - n / 5 + (off - k) * 8;
                        if (Math.abs(y) > 3.4f) continue;
                        Voxels.cube(pose, buf, x0 + (2 - n % 5) * CELL, y * CELL, -0.02f, CELL * 0.48f, col, 63);
                    }
                }
            }
        });
        ps.popPose();
    }
}
