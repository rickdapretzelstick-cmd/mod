package dev.rick.jjk.client.disaster;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.client.fx.ClientFx;
import dev.rick.jjk.client.fx.Voxels;
import dev.rick.jjk.client.render.Cubes;
import dev.rick.jjk.disaster.Act;
import dev.rick.jjk.disaster.Disaster;
import dev.rick.jjk.disaster.Element;
import dev.rick.jjk.disaster.Hazard;
import dev.rick.jjk.disaster.Hazard.Kind;
import dev.rick.jjk.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * What the three disasters set going ({@link Hazard}), in cubes: lava, roots, the sea. Where each is at any moment is the server's own reckoning, so
 * what is drawn is what hits. Each of them shows its place on the ground first.
 */
public final class DisasterFx {
    private static final int ROCK = 0x3A2A26, ROCK_DARK = 0x1E1412, LAVA = 0xFF8A1E, LAVA_HOT = 0xFFE27A, LAVA_DIM = 0xC8300A;
    private static final int BARK = 0x6A4A30, BARK_PALE = 0xA98258, BARK_DARK = 0x3A2818, MOSS = 0x5E9A3E;
    private static final int SEA = 0x3A92E0, SEA_PALE = 0x8AD4FA, SEA_DEEP = 0x1C5CB0, FOAM = 0xF0FCFF;
    private static final int[] PETALS = {0xFFB9D4, 0xFFFFFF, 0xFFE27A, 0xC7A6FF, 0xFF8FB8};

    /** One of them, going. */
    private static final class Going {
        final Kind kind;
        final Element e;
        final Vec3 at, way, dir, side;
        final float size, yaw;
        final int id, seed, lasts, over;
        final long since;
        /** How high the ground is along it, from where it began; every half a block. */
        final float[] floor;
        boolean gone;

        Going(ClientLevel level, Kind kind, Element e, Vec3 at, Vec3 way, float size, int id) {
            this.kind = kind;
            this.e = e;
            this.at = at;
            this.way = way;
            this.size = size;
            this.id = id;
            seed = id * 7919;
            since = level.getGameTime();
            dir = way.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : way.normalize();
            side = new Vec3(-dir.z, 0, dir.x).normalize();
            yaw = (float) Mth.atan2(dir.x, dir.z);
            lasts = Hazard.lasts(kind, way, size);
            // (What came out of the ground goes back into it, and doesn't just stop being there.)
            over = kind.wait + lasts + (kind == Kind.FLY ? 0 : kind == Kind.LINE ? 16 : kind == Kind.FALL ? 2 : 12);
            int n = kind == Kind.LINE || kind == Kind.WAVE ? Mth.ceil(way.length() * 2) + 2 : 1;
            floor = new float[n];
            for (int i = 0; i < n; i++) floor[i] = n == 1 ? 0 : (float) (Hazard.ground(level, at.add(dir.scale(i * 0.5)), 3, 5).y - at.y);
        }

        float floor(double along) {
            return floor[Mth.clamp((int) Math.round(along * 2), 0, floor.length - 1)];
        }

        float hash(int a, int b) {
            return Cubes.hash(a + seed, b);
        }
    }

    private static final List<Going> GOING = new ArrayList<>();
    private static final Random R = new Random();
    private static ClientLevel in;

    private DisasterFx() {}

    public static void clear() {
        GOING.clear();
        DisasterRenderer.clear();
    }

    static void sound(Level level, Vec3 at, String name, float volume, float pitch) {
        level.playLocalSound(at.x, at.y, at.z, ModSounds.get(name), SoundSource.HOSTILE, volume, pitch * (0.95f + 0.1f * R.nextFloat()), false);
    }

    // ---------------------------------------------------------------- told of it

    public static void play(String id, ClientLevel level, Vec3 pos, Vec3 dir, float s, int entity) {
        if (in != level) {
            GOING.clear();
            in = level;
        }
        String[] w = id.split("_");
        Element e = Element.valueOf(w[2].toUpperCase(java.util.Locale.ROOT));
        switch (w[1]) {
            case "burst" -> {
                for (Going g : GOING) if (g.id == entity && g.kind == Kind.FLY) g.gone = true;
                burst(level, e, pos, dir, s);
            }
            case "fell" -> fell(level, e, pos, s);
            case "gets" -> gets(e, pos, dir, s);
            case "palm" -> {
                for (int i = 0; i < 54; i++) Voxels.loose(pos, dir.scale(0.16 + 0.5 * R.nextDouble()).add(some(0.10)), 0.05f + 0.12f * R.nextFloat(), i % 3 == 0 ? 0xFFF6D0 : i % 3 == 1 ? LAVA_HOT : LAVA, 0x5A1206, 9 + R.nextInt(10), -0.004f, null);
                sound(level, pos, "fire_palm", 1.2f, 1);
                ClientFx.distanceShake(pos, 12, 0.5f);
            }
            case "rage" -> rage(level, e, pos, s);
            case "calm" -> {
                for (int i = 0; i < 3; i++) Voxels.loose(pos.add(some(0.6)), new Vec3(0, 0.02, 0), 0.03f, PETALS[R.nextInt(5)], 0xFFF6DC, 24, 0.001f, null);
            }
            case "snaps" -> {
                for (int i = 0; i < 46; i++) Voxels.chip(pos.add(some(0.12)), dir.scale(0.10).add(some(0.10)).add(0, 0.12 * R.nextDouble(), 0), 0.03f + 0.06f * R.nextFloat(), i % 3 == 0 ? BARK_PALE : i % 3 == 1 ? 0xE8C890 : BARK_DARK, 50 + R.nextInt(50));
                sound(level, pos, "bough_snap", 1.8f, 1);
                sound(level, pos, "hanami_cry", 1.5f, 0.9f);
                ClientFx.distanceShake(pos, 20, 0.7f);
            }
            case "sure" -> sure(level, e, pos, s);
            case "ends" -> {
                DisasterRenderer.ends(entity, e);
                sound(level, pos, e == Element.FIRE ? "lava_burst" : e == Element.WOOD ? "bloom" : "water_splash", 1.6f, 0.7f);
            }
            default -> {
                Kind k = Kind.valueOf(w[1].toUpperCase(java.util.Locale.ROOT));
                if (GOING.size() < 160) GOING.add(new Going(level, k, e, pos, dir, s, entity));
                starts(level, k, e, pos, s);
            }
        }
    }

    private static Vec3 some(double k) {
        return new Vec3(R.nextGaussian() * k, R.nextGaussian() * k, R.nextGaussian() * k);
    }

    private static String of(Element e, String fire, String wood, String water) {
        return e == Element.FIRE ? fire : e == Element.WOOD ? wood : water;
    }

    private static int pick(Element e) {
        return switch (e) {
            case FIRE -> R.nextInt(3) == 0 ? LAVA_HOT : R.nextBoolean() ? LAVA : LAVA_DIM;
            case WOOD -> R.nextInt(3) == 0 ? BARK_PALE : R.nextBoolean() ? BARK : BARK_DARK;
            case WATER -> R.nextInt(3) == 0 ? FOAM : R.nextBoolean() ? SEA_PALE : SEA;
        };
    }

    private static int cold(Element e) {
        return e == Element.FIRE ? 0x3A0A06 : e == Element.WOOD ? BARK_DARK : SEA_DEEP;
    }

    private static void starts(ClientLevel level, Kind k, Element e, Vec3 at, float s) {
        switch (k) {
            case COLUMN -> sound(level, at, of(e, "lava_rumble", "root_creak", "water_swell"), 0.8f, 1);
            case LINE -> sound(level, at, of(e, "fire_run", "root_run", "water_wave"), 1.2f, 1);
            case FLY -> sound(level, at, e == Element.WOOD && s > 1.5f ? "wood_ball" : of(e, "ember_buzz", "bud_shot", "fish_throw"), 0.7f, 1);
            case RING -> sound(level, at, of(e, "fire_run", "root_run", "water_wave"), 1.3f, 0.8f);
            case WAVE -> sound(level, at, "water_wave", 1.7f, 0.9f);
            case FALL -> sound(level, at.add(0, 6, 0), of(e, "meteor_fall", "root_creak", "water_swell"), 3f, e == Element.WOOD ? 0.5f : 1);
            case FIELD -> sound(level, at, "bloom", 1.3f, 1);
        }
    }

    private static void burst(ClientLevel level, Element e, Vec3 at, Vec3 dir, float s) {
        int n = (int) (16 + 14 * s);
        for (int i = 0; i < n; i++) {
            Vec3 v = some(0.055 + 0.055 * s).subtract(dir.scale(0.06)).add(0, 0.05, 0);
            if (e == Element.WOOD || e == Element.WATER && i % 3 == 0 && s < 1.5f) Voxels.chip(at, v, 0.03f + 0.045f * R.nextFloat() * s, e == Element.WOOD ? pick(e) : i % 2 == 0 ? 0x8FB4C8 : 0xD8E6EA, 30 + R.nextInt(40));
            else Voxels.loose(at, v.scale(1.4), 0.04f + 0.07f * R.nextFloat() * s, pick(e), cold(e), 10 + R.nextInt(12), e == Element.FIRE ? 0.008f : 0.03f, null);
        }
        sound(level, at, e == Element.WOOD ? "wood_hit" : of(e, "ember_burst", "", "fish_bite"), 0.7f + 0.25f * s, 1);
        if (s > 1.5f) ClientFx.distanceShake(at, 10, 0.35f);
    }

    private static void gets(Element e, Vec3 at, Vec3 dir, float s) {
        for (int i = 0; i < 10 + 14 * s; i++) Voxels.loose(at.add(some(0.15)), dir.scale(0.14 * s).add(some(0.10)), 0.035f + 0.06f * R.nextFloat(), pick(e), cold(e), 9 + R.nextInt(9), e == Element.FIRE ? -0.003f : 0.025f, null);
    }

    private static void fell(ClientLevel level, Element e, Vec3 at, float s) {
        boolean all = s > 5;
        int n = all ? 420 : 150;
        for (int i = 0; i < n; i++) {
            double a = R.nextDouble() * Math.PI * 2, out = R.nextDouble();
            Vec3 o = new Vec3(Math.cos(a), 0, Math.sin(a)), v = o.scale((0.10 + 0.55 * R.nextDouble()) * (all ? 1.35 : 0.8)).add(0, (all ? 0.62 : 0.4) * (1 - out * 0.7) * R.nextDouble(), 0);
            float big = (all ? 0.14f : 0.07f) + (all ? 0.26f : 0.12f) * R.nextFloat() * R.nextFloat();
            if (i % 4 == 0 && e != Element.WATER) Voxels.chip(at.add(o.scale(s * 0.3 * out)).add(0, 0.3, 0), v, big, e == Element.FIRE ? i % 8 == 0 ? ROCK : ROCK_DARK : pick(e), 70 + R.nextInt(80));
            else Voxels.loose(at.add(o.scale(s * 0.3 * out)).add(0, 0.2, 0), v, big, pick(e), cold(e), 16 + R.nextInt(22), 0.02f, null);
        }
        // What goes out along the ground.
        int m = all ? 110 : 54;
        for (int i = 0; i < m; i++) {
            double a = Math.PI * 2 * i / m;
            Vec3 o = new Vec3(Math.cos(a), 0, Math.sin(a));
            Voxels.loose(at.add(o.scale(0.8)).add(0, 0.25, 0), o.scale((all ? 0.95 : 0.5) * (0.9 + 0.2 * R.nextDouble())), all ? 0.26f : 0.14f, e == Element.WATER ? FOAM : e == Element.FIRE ? 0xFFF6D0 : 0xD8C8A0, cold(e), all ? 14 : 10, 0, null);
        }
        sound(level, at, e == Element.WATER ? "water_splash" : "meteor_land", all ? 4f : 1.8f, e == Element.WOOD ? 1.2f : 1);
        if (e == Element.WOOD) sound(level, at, "bough_snap", 2.5f, 0.6f);
        ClientFx.distanceShake(at, all ? 60 : 22, all ? 1.6f : 0.8f);
    }

    private static void rage(ClientLevel level, Element e, Vec3 at, float s) {
        switch (e) {
            case FIRE -> {
                // Out of the top of his head.
                for (int i = 0; i < 230 * s; i++) Voxels.loose(at, new Vec3(R.nextGaussian() * 0.09, 0.35 + 0.75 * R.nextDouble(), R.nextGaussian() * 0.09), 0.06f + 0.15f * R.nextFloat() * s, pick(e), cold(e), 24 + R.nextInt(26), 0.03f, null, i / 16);
                for (int i = 0; i < 40; i++) Voxels.chip(at, new Vec3(R.nextGaussian() * 0.16, 0.35 + 0.5 * R.nextDouble(), R.nextGaussian() * 0.16), 0.06f + 0.10f * R.nextFloat(), i % 2 == 0 ? ROCK : ROCK_DARK, 90, i / 8);
                sound(level, at, "lava_burst", 2.6f, 0.75f);
            }
            case WOOD -> {
                for (int i = 0; i < 130; i++) {
                    double a = R.nextDouble() * Math.PI * 2;
                    Voxels.loose(at.add(Math.cos(a) * 0.8, 0.2, Math.sin(a) * 0.8), new Vec3(-Math.sin(a) * 0.22, 0.06 + 0.10 * R.nextDouble(), Math.cos(a) * 0.22), 0.05f + 0.05f * R.nextFloat(), i % 3 == 0 ? MOSS : PETALS[R.nextInt(5)], 0xE8D8B0, 30 + R.nextInt(30), 0.002f, at.add(0, 4, 0));
                }
                sound(level, at, "root_burst", 2f, 0.7f);
            }
            case WATER -> {
                for (int i = 0; i < 200; i++) {
                    double a = R.nextDouble() * Math.PI * 2;
                    Voxels.loose(at.add(Math.cos(a) * 0.9, 1.6 * R.nextDouble(), Math.sin(a) * 0.9), new Vec3(Math.cos(a) * 0.18 - Math.sin(a) * 0.2, 0.18 * R.nextDouble(), Math.sin(a) * 0.18 + Math.cos(a) * 0.2), 0.06f + 0.09f * R.nextFloat(), pick(e), cold(e), 18 + R.nextInt(16), 0.025f, null);
                }
                sound(level, at, "water_splash", 2.2f, 0.7f);
            }
        }
        ClientFx.distanceShake(at, 30, 1f);
    }

    /** It can't miss in there. */
    private static void sure(ClientLevel level, Element e, Vec3 at, float s) {
        switch (e) {
            case FIRE -> {
                for (int i = 0; i < 26 * s; i++) Voxels.loose(at.add(R.nextGaussian() * 0.35, -0.9, R.nextGaussian() * 0.35), new Vec3(0, 0.10 + 0.16 * R.nextDouble(), 0), 0.05f + 0.07f * R.nextFloat(), pick(e), cold(e), 10 + R.nextInt(8), 0, null);
                sound(level, at, "ember_burst", 0.6f, 1.2f);
            }
            case WOOD -> {
                for (int i = 0; i < 26 * s; i++) {
                    Vec3 o = some(1).normalize().scale(1.9);
                    Voxels.loose(at.add(o), o.cross(new Vec3(0, 1, 0)).scale(0.06), 0.045f + 0.04f * R.nextFloat(), i % 3 == 0 ? 0xFFF6C8 : 0xFFE27A, 0xFFFFFF, 10, 0, at);
                }
                sound(level, at, "bud_shot", 0.7f, 1.3f);
            }
            case WATER -> {
                // Out of nowhere, already biting.
                for (int i = 0; i < 3; i++) {
                    Vec3 from = at.add(Vec3.directionFromRotation(-20 + 40 * R.nextFloat(), 360 * R.nextFloat()).scale(2.6));
                    if (GOING.size() < 160) GOING.add(new Going(level, Kind.FLY, e, from, at.subtract(from), 0.8f, -1000 - R.nextInt(100000)));
                }
                sound(level, at, "fish_bite", 0.7f, 1.1f);
            }
        }
    }

    // ---------------------------------------------------------------- what is heard of them

    static void heard(Disaster e, DisasterRenderer.Kind kind, Act act, int t, Vec3 at) {
        Level level = e.level();
        Vec3 mouth = at.add(0, e.getBbHeight() * 0.85, 0);
        String laugh = switch (kind) { case JOGO -> "jogo_laugh"; case HANAMI -> "hanami_voice"; default -> "dagon_laugh"; }, cry = switch (kind) { case JOGO -> "jogo_rage"; case HANAMI -> "hanami_cry"; default -> "dagon_roar"; },
                hurt = switch (kind) { case JOGO -> "jogo_hurt"; case HANAMI -> "hanami_hurt"; default -> "dagon_hurt"; };
        switch (act) {
            case ENTER, TAUNT, LAUGH -> {
                if (t == 12) sound(level, mouth, laugh, act == Act.LAUGH ? 1.3f : 1.6f, 1);
            }
            case REEL -> {
                if (t == 0) sound(level, mouth, hurt, 1.1f, 1);
            }
            case SPENT -> {
                if (t == 2) sound(level, mouth, hurt, 1.4f, 0.85f);
                if (t == 40) sound(level, mouth, hurt, 0.7f, 0.75f);
            }
            case DOWN -> {
                if (t == 1) sound(level, mouth, cry, 1.5f, 0.72f);
            }
            case RAGE -> {
                if (t == 4) sound(level, mouth, cry, 2.2f, 1);
            }
            case RAISE -> {
                if (t == 2) sound(level, mouth, cry, 1.4f, 1.15f);
                if (t == 8) sound(level, mouth, of(e.element(), "lava_rumble", "root_creak", "water_swell"), 2f, 0.6f);
            }
            case SIGN -> {
                if (t == 15) sound(level, mouth, "open_clap", 1f, 0.8f);
            }
            case BEAM -> {
                if (t == 6) sound(level, mouth, "ryu_granite_charge", 1.1f, e.element() == Element.WOOD ? 1.2f : 0.85f);
                if (t == Act.BEAM.lands) {
                    sound(level, mouth, of(e.element(), "fire_stream", "bloom_beam", "water_torrent"), 2f, 1);
                    sound(level, mouth, "outburst_explosion", 0.9f, 0.8f);
                }
            }
            case SWAT, PALM -> {
                if (t == act.lands - 3) sound(level, mouth, "swing_heavy", 1.1f, kind == DisasterRenderer.Kind.JOGO ? 1.1f : 0.7f);
            }
            case SWEEP, PUSH, CAST -> {
                if (t == act.lands - 3) sound(level, mouth, "swing_heavy", 0.7f, 0.8f);
            }
            case STOMP -> {
                if (t == act.lands) {
                    sound(level, at, "ground_impact", 1.2f, 0.9f);
                    ClientFx.distanceShake(at, 16, 0.6f);
                }
            }
            case DIVE -> {
                if (t == 2) sound(level, mouth, "water_swell", 1.2f, 1.2f);
                if (t == Act.DIVE.lands - 3) sound(level, mouth, "surge_dash", 1.2f, 0.7f);
            }
            case GLIDE -> {
                if (t == 0) sound(level, at, kind == DisasterRenderer.Kind.DAGON ? "water_swell" : "side_dash", 0.7f, 0.9f);
            }
            default -> {}
        }
    }

    // ---------------------------------------------------------------- from one tick to the next

    public static void tick(Minecraft mc) {
        if (mc.level == null) {
            GOING.clear();
            return;
        }
        if (mc.isPaused()) return;
        if (in != mc.level) {
            GOING.clear();
            in = mc.level;
        }
        long now = mc.level.getGameTime();
        // In one of their domains: what there is to be heard in it, over and over.
        if (mc.player != null) for (var d : dev.rick.jjk.client.ClientState.DOMAINS.values()) {
            var of = dev.rick.jjk.disaster.DisasterDomain.of(d.definition);
            if (of == null || d.phase != dev.rick.jjk.core.domain.DomainInstance.Phase.ACTIVE.ordinal() || mc.player.position().distanceTo(d.center) > d.radius) continue;
            if ((now - d.phaseStartTick) % (of.element() == Element.FIRE ? 190 : of.element() == Element.WOOD ? 390 : 250) == 1) mc.level.playLocalSound(mc.player.getX(), mc.player.getEyeY(), mc.player.getZ(), ModSounds.get(of(of.element(), "coffin_ambient", "grove_ambient", "shore_ambient")), SoundSource.AMBIENT, 1, 1, false);
        }
        GOING.removeIf(g -> g.gone || now - g.since > g.over || now < g.since);
        for (Going g : GOING) sheds(mc.level, g, (int) (now - g.since));
    }

    /** What comes off it as it goes. */
    private static void sheds(ClientLevel level, Going g, int a) {
        int t = a - g.kind.wait;
        switch (g.kind) {
            case COLUMN -> {
                if (t < 0) {
                    if (R.nextInt(2) == 0) {
                        double an = R.nextDouble() * Math.PI * 2, r = g.size * R.nextDouble();
                        Vec3 p = g.at.add(Math.cos(an) * r, 0.05, Math.sin(an) * r);
                        if (g.e == Element.FIRE) Voxels.loose(p, new Vec3(0, 0.05 + 0.05 * R.nextDouble(), 0), 0.04f, LAVA_HOT, LAVA_DIM, 12, 0, null);
                        else if (g.e == Element.WOOD) Voxels.chip(p, new Vec3(R.nextGaussian() * 0.03, 0.12, R.nextGaussian() * 0.03), 0.05f, R.nextBoolean() ? BARK_DARK : 0x5A4A32, 24);
                        else Voxels.loose(p, new Vec3(-Math.sin(an) * 0.08, 0.02, Math.cos(an) * 0.08), 0.04f, FOAM, SEA_PALE, 12, 0, null);
                    }
                    return;
                }
                if (t == 0) {
                    sound(level, g.at, of(g.e, "lava_burst", "root_burst", "water_spout"), 1.3f, 1.1f);
                    ClientFx.distanceShake(g.at, 9, 0.3f);
                    for (int i = 0; i < 26; i++) {
                        double an = R.nextDouble() * Math.PI * 2;
                        Vec3 o = new Vec3(Math.cos(an), 0, Math.sin(an));
                        if (g.e == Element.WATER) Voxels.loose(g.at.add(o.scale(g.size * 0.7)).add(0, 0.2, 0), o.scale(0.16).add(0, 0.12 + 0.12 * R.nextDouble(), 0), 0.06f + 0.06f * R.nextFloat(), FOAM, SEA_PALE, 16, 0.03f, null);
                        else Voxels.chip(g.at.add(o.scale(g.size * 0.7)).add(0, 0.2, 0), o.scale(0.10 + 0.08 * R.nextDouble()).add(0, 0.14 + 0.16 * R.nextDouble(), 0), 0.05f + 0.09f * R.nextFloat(), g.e == Element.FIRE ? i % 2 == 0 ? ROCK : ROCK_DARK : pick(g.e), 40 + R.nextInt(40));
                    }
                }
                if (t < g.lasts && g.e != Element.WOOD) for (int i = 0; i < 5; i++) {
                    Vec3 o = new Vec3(R.nextGaussian(), 0, R.nextGaussian()).scale(0.06);
                    Voxels.loose(g.at.add(o.x * 3, Math.min(Hazard.COLUMN_HIGH, t * 1.4) * (0.6 + 0.4 * R.nextDouble()), o.z * 3), o.add(0, 0.12, 0), 0.07f + 0.10f * R.nextFloat(), pick(g.e), cold(g.e), 14 + R.nextInt(14), 0.035f, null);
                }
            }
            case LINE, WAVE -> {
                if (t < 0 || t > g.lasts) return;
                double fast = g.kind == Kind.LINE ? Hazard.LINE_FAST : Hazard.WAVE_FAST, along = Math.min(g.way.length(), t * fast);
                for (int i = 0; i < (g.kind == Kind.WAVE ? 9 : 3); i++) {
                    double off = (R.nextDouble() * 2 - 1) * g.size;
                    Vec3 p = g.at.add(g.dir.scale(along + 0.3)).add(g.side.scale(off)).add(0, g.floor(along) + 0.15, 0);
                    if (g.e == Element.WOOD) Voxels.chip(p, g.dir.scale(0.06).add(some(0.04)).add(0, 0.14, 0), 0.05f + 0.06f * R.nextFloat(), R.nextBoolean() ? 0x5A4A32 : BARK_DARK, 30 + R.nextInt(20));
                    else Voxels.loose(p, g.dir.scale(0.16).add(some(0.05)).add(0, 0.10 + 0.12 * R.nextDouble(), 0), 0.05f + 0.10f * R.nextFloat(), pick(g.e), cold(g.e), 10 + R.nextInt(8), g.e == Element.FIRE ? -0.003f : 0.03f, null);
                }
            }
            case RING -> {
                if (t < 0 || t > g.lasts) return;
                for (int i = 0; i < 7; i++) {
                    double an = R.nextDouble() * Math.PI * 2, r = t * Hazard.RING_FAST;
                    Voxels.loose(g.at.add(Math.cos(an) * r, 0.5, Math.sin(an) * r), new Vec3(Math.cos(an) * 0.2, 0.10 * R.nextDouble(), Math.sin(an) * 0.2), 0.05f + 0.07f * R.nextFloat(), pick(g.e), cold(g.e), 9 + R.nextInt(6), 0.02f, null);
                }
            }
            case FLY -> {
                Vec3 p = Hazard.flies(g.e, g.at, g.way, g.id, Math.min(1, t / (double) g.lasts));
                if (g.e == Element.FIRE) for (int i = 0; i < 2; i++) Voxels.loose(p.add(some(0.08)), some(0.01), 0.03f + 0.04f * R.nextFloat(), i == 0 ? LAVA_HOT : LAVA, 0x5A1206, 7 + R.nextInt(6), -0.002f, null);
                else if (g.e == Element.WATER) Voxels.loose(p.add(some(0.1)), some(0.01), 0.03f + 0.03f * R.nextFloat(), R.nextBoolean() ? FOAM : SEA_PALE, SEA, 7 + R.nextInt(5), 0.01f, null);
                else if (R.nextInt(2) == 0) Voxels.loose(p.add(some(0.15)), some(0.01), 0.03f, R.nextBoolean() ? MOSS : BARK_PALE, BARK_DARK, 10, 0.02f, null);
            }
            case FALL -> {
                if (a >= g.kind.wait) return;
                Vec3 p = falls(g, a);
                for (int i = 0; i < 12; i++) {
                    Vec3 o = some(1).normalize().scale(g.size * 0.4);
                    if (g.e == Element.FIRE) Voxels.loose(p.add(o).add(0, g.size * 0.15, 0), new Vec3(0, 0.25, 0).add(some(0.05)), 0.20f + 0.26f * R.nextFloat(), i % 3 == 0 ? 0x3A2A26 : pick(g.e), i % 3 == 0 ? 0x6E6660 : 0x3A0A06, 16 + R.nextInt(14), 0, null);
                    else if (i < 5) Voxels.loose(p.add(o), some(0.05), 0.08f + 0.10f * R.nextFloat(), pick(g.e), cold(g.e), 18, 0.02f, null);
                }
                // (And everything under it knows.)
                if (a > 20 && R.nextInt(2) == 0) {
                    double an = R.nextDouble() * Math.PI * 2, r = g.size * Math.sqrt(R.nextDouble());
                    Voxels.loose(g.at.add(Math.cos(an) * r, 0.1, Math.sin(an) * r), new Vec3(0, 0.10, 0), 0.06f, 0x8C847C, 0x4A4440, 20, 0, null);
                }
                if (a % 10 == 0) ClientFx.distanceShake(g.at, 40, 0.12f + 0.3f * a / g.kind.wait);
            }
            case FIELD -> {
                if (t > 0 && t < g.lasts && R.nextInt(2) == 0) {
                    double an = R.nextDouble() * Math.PI * 2, r = g.size * Math.sqrt(R.nextDouble());
                    Voxels.loose(g.at.add(Math.cos(an) * r, 0.3, Math.sin(an) * r), new Vec3(R.nextGaussian() * 0.01, 0.018, R.nextGaussian() * 0.01), 0.03f, PETALS[R.nextInt(5)], 0xFFF6DC, 50, -0.0003f, null);
                }
            }
        }
    }

    /** Where what comes out of the sky is. */
    private static Vec3 falls(Going g, float a) {
        float q = Mth.clamp(a / g.kind.wait, 0, 1), high = (1 - q * q * (0.35f + 0.65f * q)) * 46 + g.size * 0.2f;
        return g.at.add(high * 0.28 * Math.sin(g.seed), high, high * 0.28 * Math.cos(g.seed));
    }

    // ---------------------------------------------------------------- what there is to be seen

    public static void render(SubmitNodeCollector c, PoseStack ps, Vec3 cam, float partial) {
        if (GOING.isEmpty() || in == null) return;
        long now = in.getGameTime();
        for (Going g : GOING) {
            if (g.gone || g.at.distanceToSqr(cam) > 110 * 110) continue;
            float a = now - g.since + partial;
            ps.pushPose();
            ps.translate(g.at.x - cam.x, g.at.y - cam.y, g.at.z - cam.z);
            Cubes.draw(c, ps, pen -> {
                switch (g.kind) {
                    case COLUMN -> column(pen, g, a);
                    case LINE -> line(pen, g, a);
                    case FLY -> fly(pen, g, a);
                    case RING -> ring(pen, g, a);
                    case WAVE -> wave(pen, g, a);
                    case FALL -> fall(pen, g, a);
                    case FIELD -> field(pen, g, a);
                }
            });
            ps.popPose();
        }
    }

    /** Where it is going to be: its edge, and something closing in on the middle as the time runs out. */
    private static void mark(Cubes.Pen pen, Going g, float q) {
        int edge = of(g.e, LAVA, 0x9CDC68, SEA_PALE), in = of(g.e, LAVA_HOT, 0xF0E0A8, FOAM);
        float up = Math.min(1, q * 5);
        int n = Math.max(14, Math.round(g.size * 15));
        for (int i = 0; i < n; i++) {
            float an = Mth.TWO_PI * i / n + q * 0.8f;
            float h = 0.055f * up * (i % 2 == 0 ? 1.25f : 0.8f) * (1 + 0.04f * g.size);
            pen.cube(Mth.cos(an) * g.size, 0.05f, Mth.sin(an) * g.size, h, i % 3 == 0 ? in : edge);
        }
        float r = g.size * (1 - q);
        int m = Math.max(5, Math.round(r * 10));
        for (int i = 0; i < m; i++) {
            float an = Mth.TWO_PI * i / m - q * 2;
            pen.cube(Mth.cos(an) * r, 0.045f, Mth.sin(an) * r, 0.045f * up, in);
        }
    }

    private static int of(Element e, int fire, int wood, int water) {
        return e == Element.FIRE ? fire : e == Element.WOOD ? wood : water;
    }

    private static void column(Cubes.Pen pen, Going g, float a) {
        float t = a - g.kind.wait, off = Mth.clamp((a - g.kind.wait - g.lasts) / 12, 0, 1);
        if (t < 0) mark(pen, g, Mth.clamp(a / g.kind.wait, 0, 1));
        if (g.e == Element.WOOD) {
            roots(pen, g, 0, 0, 0, g.size, t, g.lasts, 7, 2.9f);
            return;
        }
        boolean fire = g.e == Element.FIRE;
        float grown = Mth.clamp(a / (g.kind.wait - 2f), 0, 1) * (1 - off), cone = g.size * (fire ? 0.95f : 0.2f) * grown;
        if (fire) {
            // A mountain of its own, as high as your hip, with a mouth in it.
            int rows = Math.max(3, Math.round(g.size * 3.4f));
            for (int y = 0; y < rows; y++) {
                float k = y / (float) rows, r = g.size * (1 - 0.66f * k) * (0.5f + 0.5f * grown);
                int n = Math.max(6, Math.round(Mth.TWO_PI * r / 0.27f));
                for (int i = 0; i < n; i++) {
                    float an = Mth.TWO_PI * (i + 0.5f * (y & 1)) / n, hh = g.hash(y * 97 + i, 3), rr = r * (0.94f + 0.12f * hh);
                    boolean vein = g.hash(i * 7 / n * 31 + (y >> 1), 5) < 0.20f + 0.35f * (t >= 0 ? 1 : a / g.kind.wait);
                    pen.cube(Mth.cos(an) * rr, cone * k + 0.02f, Mth.sin(an) * rr, 0.145f * Math.min(1, grown * 1.6f), vein ? hh < 0.5f ? LAVA : LAVA_DIM : hh < 0.55f ? ROCK : ROCK_DARK);
                }
            }
            float m = g.size * 0.30f;
            for (int i = 0; i < 9; i++) pen.cube((i % 3 - 1) * m * 0.7f, cone * 0.9f, (i / 3 - 1) * m * 0.7f, m * 0.4f * grown, g.hash(i + (int) (a * 0.3f), 9) < 0.5f ? LAVA_HOT : LAVA);
        } else if (t < 0) {
            // Going round and round.
            for (int i = 0; i < 46; i++) {
                float h = g.hash(i, 1), r = g.size * (0.15f + 0.85f * h), an = g.hash(i, 2) * Mth.TWO_PI + a * (0.34f - 0.18f * h);
                pen.cube(Mth.cos(an) * r, 0.06f + 0.25f * (1 - h) * grown, Mth.sin(an) * r, (0.05f + 0.07f * g.hash(i, 3)) * grown, i % 4 == 0 ? FOAM : i % 2 == 0 ? SEA_PALE : SEA);
            }
        }
        if (t < 0 || off > 0.8f) return;
        // And out of it, straight up.
        float top = (float) Math.min(Hazard.COLUMN_HIGH, t * 1.9f + 0.4f) * (1 - off), thin = Mth.clamp((g.lasts + 5 - t) / 6, 0, 1), wide = g.size * (fire ? 0.36f : 0.52f), step = fire ? 0.27f : 0.30f;
        for (float y = cone; y < top; y += step) {
            float k = (y - cone) / Math.max(0.5f, top - cone), r = wide * thin * (fire ? 1 - 0.35f * k + 0.5f * k * k : 0.8f + 0.55f * k * k);
            int row = Math.round(y / step), n = Math.max(4, Math.round(Mth.TWO_PI * r / 0.30f));
            for (int i = 0; i < n; i++) {
                // (It runs up through itself.)
                float h = g.hash(i * 13 + Mth.floor(row - t * 2.2f), 7), an = Mth.TWO_PI * i / n + row * 0.35f + t * (fire ? 0.12f : 0.3f), rr = r * (0.75f + 0.4f * h);
                int rgb = fire ? h < 0.25f ? 0xFFFBE0 : h < 0.55f ? LAVA_HOT : h < 0.85f ? LAVA : LAVA_DIM : k > 0.78f || h < 0.2f ? FOAM : h < 0.6f ? SEA_PALE : SEA;
                pen.cube(Mth.cos(an) * rr, y, Mth.sin(an) * rr, 0.10f + 0.085f * h, rgb);
            }
        }
    }

    /** Roots, out of the ground and back into it: {@code n} of them about there. */
    private static void roots(Cubes.Pen pen, Going g, float x, float y, float z, float wide, float t, int stays, int n, float high) {
        for (int i = 0; i < n; i++) {
            float late = g.hash(i, 20) * 2.5f, k = t - late;
            if (k < 0) {
                // Only the ends of them, yet.
                if (k > -9) pen.cube(x + Mth.cos(i * 2.4f) * wide * 0.6f, y + 0.06f, z + Mth.sin(i * 2.4f) * wide * 0.6f, 0.08f * (1 + k / 9), BARK);
                continue;
            }
            float up = k < 2.5f ? 1 - (1 - k / 2.5f) * (1 - k / 2.5f) : 1 - Mth.clamp((t - stays) / 9, 0, 1);
            if (up <= 0.02f) continue;
            float an = i * 2.4f + g.hash(i, 21), r0 = wide * (0.25f + 0.6f * g.hash(i, 22)), tall = high * (0.65f + 0.75f * g.hash(i, 23)) * up, thick = 0.13f + 0.10f * g.hash(i, 24), lean = (g.hash(i, 25) - 0.35f) * 0.9f, turn = g.hash(i, 26) * 6;
            int parts = Mth.clamp(Math.round(tall / 0.19f), 2, 22);
            for (int p = 0; p <= parts; p++) {
                float q = p / (float) parts, h = thick * (1 - 0.82f * q), w = Mth.sin(q * 5 + turn) * 0.16f, out = r0 + lean * q * q * tall * 0.5f;
                float px = x + Mth.cos(an) * out - Mth.sin(an) * w, pz = z + Mth.sin(an) * out + Mth.cos(an) * w, py = y + q * tall;
                float s = g.hash(i * 31 + p, 27);
                pen.cube(px, py, pz, h, q > 0.85f ? BARK_PALE : s < 0.2f ? MOSS : s < 0.6f ? BARK : BARK_DARK);
                // (A thorn.)
                if (p % 4 == 2) pen.cube(px + Mth.cos(an + p) * h * 1.3f, py + h * 0.4f, pz + Mth.sin(an + p) * h * 1.3f, h * 0.45f, BARK_PALE);
            }
        }
    }

    private static void line(Cubes.Pen pen, Going g, float a) {
        float t = a - g.kind.wait, far = (float) g.way.length(), front = Math.min(far, t * (float) Hazard.LINE_FAST);
        float dx = (float) g.dir.x, dz = (float) g.dir.z, sx = (float) g.side.x, sz = (float) g.side.z;
        // The crack runs on ahead of it.
        float ahead = Math.min(far, a * 1.5f * (float) Hazard.LINE_FAST + 1);
        for (int i = 0; i < ahead * 3; i++) {
            float s = i / 3f;
            if (s < front - 1) continue;
            float w = (g.hash(i / 2, 30) - 0.5f) * 0.5f;
            pen.cube(dx * s + sx * w, g.floor(s) + 0.03f, dz * s + sz * w, 0.06f, of(g.e, i % 3 == 0 ? LAVA_HOT : LAVA, i % 3 == 0 ? 0x9CDC68 : BARK_DARK, SEA_PALE));
        }
        if (t < 0) return;
        if (g.e == Element.WOOD) {
            for (int i = 0; i * 1.15f < front; i++) {
                float s = i * 1.15f, k = t - s / (float) Hazard.LINE_FAST;
                if (k < 0 || k > 22) continue;
                float up = k < 2 ? k / 2 : 1 - Mth.clamp((k - 8) / 8, 0, 1);
                if (up <= 0) continue;
                // Each comes up and goes over, the way they are all going.
                float lie = (g.hash(i, 31) - 0.5f) * g.size * 1.1f, high = (1.5f + 1.0f * g.hash(i, 32)) * up, len = 1.9f, y = g.floor(s), thick = 0.17f + 0.07f * g.hash(i, 33);
                for (int p = 0; p <= 13; p++) {
                    float q = p / 13f, h = thick * (1 - 0.7f * q), y2 = Mth.sin(q * 2.3f) * high, f = s - 0.5f + q * len, w = lie + Mth.sin(q * 4 + i) * 0.14f, v = g.hash(i * 17 + p, 34);
                    pen.cube(dx * f + sx * w, y + y2, dz * f + sz * w, h, q > 0.86f ? BARK_PALE : v < 0.2f ? MOSS : v < 0.6f ? BARK : BARK_DARK);
                }
                for (int p = 0; p < 2; p++) {
                    float w = lie + (p == 0 ? -0.45f : 0.45f), h = 0.9f * up * (0.6f + 0.6f * g.hash(i, 35 + p));
                    for (int j = 0; j < 5; j++) pen.cube(dx * (s + j * 0.07f) + sx * w, y + h * j / 4, dz * (s + j * 0.07f) + sz * w, 0.10f * (1 - j * 0.18f), j > 3 ? BARK_PALE : BARK);
                }
            }
            return;
        }
        boolean fire = g.e == Element.FIRE;
        for (int i = 0; i * 0.42f < front; i++) {
            float s = i * 0.42f, k = t - s / (float) Hazard.LINE_FAST;
            if (k > 15) continue;
            float burn = k < 3 ? 1 : 1 - (k - 3) / 12, y = g.floor(s);
            for (int j = -1; j <= 1; j++) {
                float w = (j + (g.hash(i * 3 + j, 36) - 0.5f) * 0.7f) * g.size * 0.55f, tall = (j == 0 ? 2.1f : 1.3f) * burn * (0.7f + 0.3f * Mth.sin(a * 0.9f + i * 1.7f + j));
                int n = Math.max(1, Math.round(tall / 0.28f));
                for (int p = 0; p < n; p++) {
                    float q = p / (float) n, v = g.hash(i * 11 + j + Mth.floor(p - a * 0.8f) * 7, 37);
                    pen.cube(dx * (s + Mth.sin(a * 0.7f + p + i) * 0.06f) + sx * w, y + 0.1f + p * 0.28f, dz * (s + Mth.cos(a * 0.6f + p + i) * 0.06f) + sz * w, (0.17f - 0.10f * q) * (0.5f + 0.5f * burn),
                            fire ? q < 0.25f ? v < 0.5f ? 0xFFFBE0 : LAVA_HOT : q < 0.65f ? v < 0.5f ? LAVA_HOT : LAVA : v < 0.6f ? LAVA : LAVA_DIM : v < 0.3f ? FOAM : v < 0.7f ? SEA_PALE : SEA);
                }
            }
        }
    }

    private static void fly(Cubes.Pen pen, Going g, float a) {
        double k = Mth.clamp(a / g.lasts, 0, 1);
        Vec3 p = Hazard.flies(g.e, g.at, g.way, g.id, k).subtract(g.at), q = Hazard.flies(g.e, g.at, g.way, g.id, Math.min(1.02, k + 0.02)).subtract(g.at);
        Vec3 f = q.distanceToSqr(p) < 1e-8 ? g.dir : q.subtract(p).normalize();
        Vec3 s = new Vec3(-f.z, 0, f.x).normalize(), u = s.cross(f);
        float in = Math.min(1, a / 2);
        float px = (float) p.x, py = (float) p.y, pz = (float) p.z;
        Body b = (x, y, z, h, rgb) -> pen.cube(px + (float) (f.x * x + u.x * y + s.x * z), py + (float) (f.y * x + u.y * y + s.y * z), pz + (float) (f.z * x + u.z * y + s.z * z), h * in, rgb);
        switch (g.e) {
            case FIRE -> {
                // An insect, all mouth, that is on fire inside.
                float beat = Mth.sin(a * 3.4f + g.id), m = 1.15f;
                for (int i = 0; i < 6; i++) b.cube(-i * 0.10f * m, Mth.sin(a * 1.1f - i) * 0.02f, 0, (0.13f - 0.014f * i) * m, i % 2 == 0 ? 0x2A1210 : LAVA_DIM);
                b.cube(0.12f * m, 0, 0, 0.115f * m, LAVA);
                b.cube(0.20f * m, 0, 0, 0.065f * m, 0xFFFBE0);
                for (int i = 0; i < 5; i++) {
                    float an = i * 1.257f;
                    b.cube(0.22f * m, Mth.cos(an) * 0.12f, Mth.sin(an) * 0.12f, 0.035f, 0xE8DCC0);
                }
                for (int w = -1; w <= 1; w += 2) for (int i = 1; i <= 3; i++) b.cube(-0.10f - 0.03f * i, 0.08f + beat * 0.09f * i, w * (0.06f + 0.10f * i), 0.06f - 0.008f * i, i == 1 ? 0xFFC070 : 0xFF9A48);
                for (int w = -1; w <= 1; w += 2) b.cube(0.12f, 0.11f, w * 0.08f, 0.035f, 0x0C0606);
            }
            case WOOD -> {
                if (g.size > 1.5f) {
                    // A knot of it, as big as a barrel, turning over.
                    float t = a * 0.35f, ct = Mth.cos(t), st = Mth.sin(t);
                    int n = 150;
                    for (int i = 0; i < n; i++) {
                        float y = 1 - 2 * (i + 0.5f) / n, r = Mth.sqrt(1 - y * y), an = i * 2.39996f, x = Mth.cos(an) * r, z = Mth.sin(an) * r, v = g.hash(i, 40), band = Mth.sin(x * 7 + z * 5 + y * 9);
                        float rr = 0.56f + (band > 0.55f ? 0.07f : 0) + 0.03f * v;
                        b.cube((x * ct - y * st) * rr, (x * st + y * ct) * rr, z * rr, 0.085f, band > 0.55f ? BARK_PALE : v < 0.14f ? MOSS : v < 0.6f ? BARK : BARK_DARK);
                    }
                } else {
                    // A bud, with a good many little teeth on it.
                    for (int i = 0; i < 4; i++) b.cube(-i * 0.09f, 0, 0, 0.10f - 0.018f * i, i == 0 ? 0xC8E89A : MOSS);
                    b.cube(0.10f, 0, 0, 0.055f, 0xFF8FB8);
                    for (int i = 0; i < 6; i++) b.cube(0.02f, Mth.cos(i * 1.047f + a) * 0.13f, Mth.sin(i * 1.047f + a) * 0.13f, 0.03f, 0xF0E8C0);
                }
            }
            case WATER -> {
                // A fish. The front half of it is mouth.
                float m = 0.9f + 0.5f * g.hash(1, 41), wag = a * 1.5f + g.id;
                int back = g.hash(2, 41) < 0.5f ? 0x3A5E86 : 0x6A3A52;
                for (int i = 0; i < 8; i++) {
                    float side = Mth.sin(wag - i * 0.6f) * 0.013f * i, h = (i < 2 ? 0.10f : 0.13f - 0.014f * (i - 2)) * m;
                    b.cube(-i * 0.105f * m, 0.045f * m, side, h, back);
                    b.cube(-i * 0.105f * m, -0.05f * m, side, h * 0.92f, i < 2 ? 0x8A1622 : 0xD8E6EA);
                }
                float open = 0.05f + 0.05f * Mth.abs(Mth.sin(a * 0.9f + g.id));
                for (int w = -1; w <= 1; w++) for (int i = 0; i < 2; i++) {
                    b.cube((0.12f + 0.05f * i) * m, (0.06f + open) * m, w * 0.06f * m, 0.026f * m, 0xFFFFFF);
                    b.cube((0.12f + 0.05f * i) * m, (-0.05f - open) * m, w * 0.06f * m, 0.026f * m, 0xFFFFFF);
                }
                b.cube(0.06f * m, (0.11f + open) * m, 0, 0.07f * m, back);
                b.cube(0.06f * m, (-0.10f - open) * m, 0, 0.06f * m, 0xC8D8DE);
                for (int w = -1; w <= 1; w += 2) b.cube(0.0f, 0.10f * m, w * 0.10f * m, 0.032f * m, 0xFFE27A);
                float tail = Mth.sin(wag - 5) * 0.10f;
                for (int i = -1; i <= 1; i += 2) for (int j = 1; j < 3; j++) b.cube((-0.80f - 0.07f * j) * m, i * 0.07f * j * m, tail * (1 + 0.3f * j), 0.045f * m, back);
                b.cube(-0.3f * m, 0.20f * m, 0, 0.05f * m, back);
            }
        }
    }

    private interface Body {
        void cube(float x, float y, float z, float half, int rgb);
    }

    private static void ring(Cubes.Pen pen, Going g, float a) {
        float t = a - g.kind.wait, r = Math.max(0.6f, t * (float) Hazard.RING_FAST), over = Mth.clamp((a - g.kind.wait - g.lasts) / 6, 0, 1), up = Math.min(1, a / 5) * (1 - over);
        if (up <= 0) return;
        int n = Math.min(210, Math.round(Mth.TWO_PI * r / 0.34f));
        boolean fire = g.e != Element.WATER;
        for (int i = 0; i < n; i++) {
            float an = Mth.TWO_PI * i / n, c = Mth.cos(an), s = Mth.sin(an), v = g.hash(i * 5 + Mth.floor(t), 50), high = (float) Hazard.RING_HIGH * up * (0.75f + 0.35f * Mth.sin(i * 0.9f + t * 0.8f));
            // Its front, leaning; its crest; and what it leaves behind it.
            pen.cube(c * r, high * 0.35f, s * r, 0.20f * up, fire ? v < 0.5f ? LAVA : LAVA_DIM : v < 0.5f ? SEA : SEA_DEEP);
            pen.cube(c * (r + 0.12f), high * 0.85f, s * (r + 0.12f), 0.15f * up, fire ? v < 0.5f ? 0xFFFBE0 : LAVA_HOT : v < 0.6f ? FOAM : SEA_PALE);
            if (i % 2 == 0 && r > 1.2f) pen.cube(c * (r - 0.55f), 0.10f, s * (r - 0.55f), 0.13f * up, fire ? v < 0.4f ? LAVA : ROCK : SEA);
            if (i % 3 == 0 && r > 2) pen.cube(c * (r - 1.1f - 0.5f * v), 0.05f, s * (r - 1.1f - 0.5f * v), 0.09f * up, fire ? v < 0.3f ? LAVA_DIM : ROCK_DARK : v < 0.4f ? FOAM : SEA_PALE);
        }
    }

    private static void wave(Cubes.Pen pen, Going g, float a) {
        float t = a - g.kind.wait, m = Mth.clamp(t, 0, g.lasts) * (float) Hazard.WAVE_FAST, up = Mth.clamp((a + 1) / (g.kind.wait + 1), 0, 1), over = Mth.clamp((a - g.kind.wait - g.lasts) / 10, 0, 1);
        up *= up * (1 - over);
        float dx = (float) g.dir.x, dz = (float) g.dir.z, sx = (float) g.side.x, sz = (float) g.side.z, y0 = g.floor(m), step = 0.38f;
        int w = Math.round(g.size / step);
        for (int i = -w; i <= w; i++) {
            float off = i * step, k = Math.abs(off) / g.size, tall = (float) Hazard.WAVE_HIGH * (1 - 0.5f * k) * up * (0.93f + 0.09f * Mth.sin(i * 0.8f + a * 0.5f));
            int rows = Math.max(1, Math.round(tall / step));
            for (int j = 0; j <= rows; j++) {
                float q = j / (float) rows, v = g.hash(i * 19 + Mth.floor(j - a * 0.9f), 60);
                // It hollows out, and then its top comes over.
                float f = m - 0.55f * Mth.sin(q * 2.6f) + 1.0f * q * q * q;
                pen.cube(dx * f + sx * off, y0 + 0.1f + q * tall, dz * f + sz * off, 0.20f, q > 0.86f ? v < 0.8f ? FOAM : SEA_PALE : q > 0.62f ? v < 0.5f ? SEA_PALE : SEA : v < 0.14f ? SEA_PALE : v < 0.6f ? SEA : SEA_DEEP);
                if (q < 0.72f && (i + j) % 2 == 0) pen.cube(dx * (f - 0.5f - q * 0.1f) + sx * off, y0 + 0.1f + q * tall * 0.9f, dz * (f - 0.5f) + sz * off, 0.22f, SEA_DEEP);
            }
            // Foam at its foot, and the water it is drawn out of.
            float v = g.hash(i + Mth.floor(a) * 31, 61);
            pen.cube(dx * (m + 0.35f + 0.25f * v) + sx * off, y0 + 0.08f, dz * (m + 0.35f + 0.25f * v) + sz * off, 0.13f * up, FOAM);
            for (int j = 1; j <= 3; j++) pen.cube(dx * (m - 0.6f - 0.75f * j) + sx * off * (1 - 0.06f * j), y0 + 0.16f - 0.04f * j, dz * (m - 0.6f - 0.75f * j) + sz * off * (1 - 0.06f * j), (0.24f - 0.05f * j) * up, g.hash(i * 7 + j + Mth.floor(a * 0.5f), 62) < 0.22f ? FOAM : j == 1 ? SEA : SEA_PALE);
        }
    }

    private static void fall(Cubes.Pen pen, Going g, float a) {
        if (a > g.kind.wait + 1) return;
        float q = Mth.clamp(a / g.kind.wait, 0, 1);
        mark(pen, g, q);
        // Its shadow, before anything else of it.
        float sh = g.size * (0.3f + 0.55f * q);
        int s = Mth.ceil(sh / 0.5f);
        for (int x = -s; x <= s; x++) for (int z = -s; z <= s; z++) {
            float d = Mth.sqrt(x * x + z * z) * 0.5f;
            float v = g.hash(x * 41 + z, 70);
            if (d > sh - 0.9f * v) continue;
            // (Flat, and whole: one shape on the ground. What is under fire begins to glow.)
            pen.cube(x * 0.5f, -0.21f, z * 0.5f, 0.25f, g.e != Element.FIRE ? v < 0.3f ? 0x1B2415 : 0x141A10 : v * 3.2f < q * q ? v < 0.1f * q ? LAVA : LAVA_HOT : v < 0.6f ? 0x1A0E0C : 0x2A1510);
        }
        Vec3 p = falls(g, a).subtract(g.at);
        float r = g.size * 0.44f, t = a * 0.05f, ct = Mth.cos(t), st = Mth.sin(t), cell = 0.62f;
        int n = Math.round(4 * Mth.PI * r * r / (cell * cell) * 1.15f);
        for (int i = 0; i < n; i++) {
            float y = 1 - 2 * (i + 0.5f) / n, rr = Mth.sqrt(1 - y * y), an = i * 2.39996f, x = Mth.cos(an) * rr, z = Mth.sin(an) * rr, v = g.hash(i, 71);
            float lump = 0.92f + 0.16f * Mth.sin(x * 5 + 1) * Mth.cos(z * 4 + y * 3) + 0.05f * v, crack = Math.abs(Mth.sin(x * 4.2f + y * 3.1f) + Mth.cos(z * 4.6f - y * 2.4f));
            int rgb = g.e == Element.FIRE ? crack < 0.20f ? 0xFFF0B0 : crack < 0.42f ? LAVA : y < -0.45f ? v < 0.5f ? LAVA_HOT : LAVA : v < 0.55f ? ROCK : ROCK_DARK
                    : crack < 0.35f ? BARK_PALE : v < 0.18f ? MOSS : v < 0.6f ? BARK : BARK_DARK;
            float xx = x * ct - z * st, zz = x * st + z * ct;
            pen.cube((float) p.x + xx * r * lump, (float) p.y + y * r * lump, (float) p.z + zz * r * lump, cell * 0.56f, rgb);
        }
        if (g.e != Element.WOOD) return;
        // The roots it was torn out by.
        for (int i = 0; i < 9; i++) {
            float an = i * 2.4f, ty = g.hash(i, 72) * 1.4f - 0.5f;
            for (int j = 0; j < 9; j++) {
                float l = r * (0.9f + 0.13f * j), w = an + Mth.sin(j * 0.6f + i) * 0.22f;
                pen.cube((float) p.x + Mth.cos(w) * l, (float) p.y + (ty * r * 0.6f) + j * 0.22f, (float) p.z + Mth.sin(w) * l, 0.27f - 0.024f * j, j > 7 ? BARK_PALE : BARK);
            }
        }
    }

    private static void field(Cubes.Pen pen, Going g, float a) {
        float end = g.kind.wait + g.lasts;
        if (a < g.kind.wait) mark(pen, g, a / g.kind.wait);
        int n = Math.round(g.size * g.size * 3.4f);
        for (int i = 0; i < n; i++) {
            float r = g.size * Mth.sqrt(g.hash(i, 80)), an = g.hash(i, 81) * Mth.TWO_PI, up = Mth.clamp((a - r * 1.6f) / 9, 0, 1) * (1 - Mth.clamp((a - end + 4 * g.hash(i, 82)) / 10, 0, 1));
            if (up <= 0) continue;
            float x = Mth.cos(an) * r, z = Mth.sin(an) * r, tall = (0.24f + 0.26f * g.hash(i, 83)) * up, sway = Mth.sin(a * 0.07f + x + z) * 0.05f, h = 0.05f + 0.022f * g.hash(i, 84);
            pen.cube(x, tall * 0.3f, z, 0.022f, MOSS);
            pen.cube(x + sway * 0.5f, tall * 0.7f, z, 0.022f, 0x7ECB60);
            int rgb = PETALS[(int) (g.hash(i, 85) * 4.99f)];
            float open = h * 1.15f * up;
            pen.cube(x + sway + open, tall, z, h * 0.62f * up, rgb);
            pen.cube(x + sway - open, tall, z, h * 0.62f * up, rgb);
            pen.cube(x + sway, tall, z + open, h * 0.62f * up, rgb);
            pen.cube(x + sway, tall, z - open, h * 0.62f * up, rgb);
            pen.cube(x + sway, tall + 0.015f, z, h * 0.5f * up, rgb == 0xFFE27A ? 0xC8783A : 0xFFD75E);
        }
    }
}
