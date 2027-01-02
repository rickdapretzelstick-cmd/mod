package dev.rick.jjk.client.disaster;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.client.bearer.Phasing;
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
            over = kind.wait + lasts + (kind == Kind.FLY ? 0 : kind == Kind.LINE ? 16 : kind == Kind.FALL || kind == Kind.SERPENT ? 2 : kind == Kind.BOMB ? 0 : kind == Kind.LEAP ? 4 : kind == Kind.VINE ? 52 : kind == Kind.CAGE ? 16 : kind == Kind.MOUNT || kind == Kind.STORM || kind == Kind.TIDE ? 16 : kind == Kind.JET || kind == Kind.BURR || kind == Kind.BLAST ? 8 : 12);
            int n = kind == Kind.LINE || kind == Kind.WAVE || kind == Kind.JET || kind == Kind.TIDE ? Mth.ceil(way.length() * 2) + 2 : 1;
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

    /** Those that hang about one of them till it is their turn; and what somebody has on them that is about to go off. */
    private record Round(int id, Element e, int n, long since) {}

    private record Brand(int id, long since, int lasts) {}

    private static final List<Round> ROUND = new ArrayList<>();
    private static final List<Brand> BRANDS = new ArrayList<>();
    private static final List<Going> GOING = new ArrayList<>();
    private static final Random R = new Random();
    private static ClientLevel in;

    private DisasterFx() {}

    public static void clear() {
        GOING.clear();
            ROUND.clear();
            BRANDS.clear();
        DisasterRenderer.clear();
    }

    static void sound(Level level, Vec3 at, String name, float volume, float pitch) {
        level.playLocalSound(at.x, at.y, at.z, ModSounds.get(name), SoundSource.HOSTILE, volume, pitch * (0.95f + 0.1f * R.nextFloat()), false);
    }

    // ---------------------------------------------------------------- told of it

    public static void play(String id, ClientLevel level, Vec3 pos, Vec3 dir, float s, int entity) {
        if (in != level) {
            GOING.clear();
            ROUND.clear();
            BRANDS.clear();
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
            case "bombed" -> {
                for (Going g : GOING) if (g.id == entity && g.kind == Kind.BOMB) g.gone = true;
                for (int i = 0; i < 34; i++) {
                    Vec3 v = some(1).normalize().scale(0.12 + 0.28 * R.nextDouble()).add(0, 0.16, 0);
                    if (i % 3 == 0) Voxels.chip(pos.add(0, 0.3, 0), v, 0.08f + 0.12f * R.nextFloat(), i % 2 == 0 ? ROCK : ROCK_DARK, 50 + R.nextInt(40));
                    else Voxels.loose(pos.add(0, 0.3, 0), v, 0.09f + 0.14f * R.nextFloat(), pick(e), cold(e), 12 + R.nextInt(14), 0.014f, null);
                }
                sound(level, pos, "lava_burst", 1.5f, 1);
                ClientFx.distanceShake(pos, 13, 0.5f);
            }
            case "slams" -> {
                for (int i = 0; i < 70; i++) {
                    double a = R.nextDouble() * Math.PI * 2;
                    Vec3 o = new Vec3(Math.cos(a), 0, Math.sin(a));
                    if (i % 2 == 0) Voxels.chip(pos.add(o.scale(0.8 * R.nextDouble())).add(0, 0.3, 0), o.scale(0.12 + 0.3 * R.nextDouble()).add(0, 0.14 + 0.24 * R.nextDouble(), 0), 0.08f + 0.14f * R.nextFloat(), i % 6 == 0 ? MOSS : i % 4 == 0 ? pick(e) : 0x6A6460, 50 + R.nextInt(50));
                    else Voxels.loose(pos.add(0, 0.2, 0), o.scale(0.35 + 0.15 * R.nextDouble()), 0.15f, 0xC8BC9C, 0x6E6250, 12 + R.nextInt(6), 0, null);
                }
                sound(level, pos, "ground_impact", 1.7f, 0.8f);
                sound(level, pos, "wood_hit", 1.8f, 0.55f);
                ClientFx.distanceShake(pos, 20, 0.9f);
            }
            case "crushed" -> {
                Vec3 mid = pos.add(0, 1.8, 0);
                for (int i = 0; i < 260; i++) {
                    Vec3 o = some(1).normalize();
                    Voxels.chip(mid.add(o.scale(1.6)), o.scale(0.10 + 0.42 * R.nextDouble()).add(0, 0.14, 0), 0.07f + 0.15f * R.nextFloat(), i % 7 == 0 ? MOSS : pick(e), 50 + R.nextInt(70));
                }
                sound(level, mid, "wood_shut", 3f, 0.7f);
                sound(level, mid, "bough_snap", 2.6f, 0.6f);
                ClientFx.distanceShake(pos, 34, 1.6f);
            }
            case "gets" -> gets(e, pos, dir, s);
            case "palm" -> {
                for (int i = 0; i < 54; i++) Voxels.loose(pos, dir.scale(0.16 + 0.5 * R.nextDouble()).add(some(0.10)), 0.05f + 0.12f * R.nextFloat(), i % 3 == 0 ? 0xFFF6D0 : i % 3 == 1 ? LAVA_HOT : LAVA, 0x5A1206, 9 + R.nextInt(10), -0.004f, null);
                sound(level, pos, "fire_palm", 1.2f, 1);
                ClientFx.distanceShake(pos, 12, 0.5f);
            }
            case "rage" -> rage(level, e, pos, s);
            case "orbit" -> {
                ROUND.removeIf(x -> x.id == entity);
                ROUND.add(new Round(entity, e, Math.round(s), level.getGameTime()));
                sound(level, pos, e == Element.FIRE ? "lava_burst" : "water_spout", 1.2f, 1.25f);
                sound(level, pos.add(0, 2, 0), e == Element.FIRE ? "ember_buzz" : "fish_throw", 1.4f, 0.8f);
            }
            case "orbitend" -> ROUND.removeIf(x -> x.id == entity);
            case "brand" -> {
                BRANDS.removeIf(x -> x.id == entity);
                BRANDS.add(new Brand(entity, level.getGameTime(), Math.round(s)));
                for (int i = 0; i < 30; i++) Voxels.loose(pos.add(some(0.2)), dir.scale(0.1).add(some(0.09)), 0.04f + 0.05f * R.nextFloat(), pick(e), cold(e), 10 + R.nextInt(8), -0.003f, null);
                sound(level, pos, "brand_hiss", 1.6f, 1);
            }
            case "brandoff" -> {
                BRANDS.removeIf(x -> x.id == entity);
                for (int i = 0; i < 24; i++) Voxels.loose(pos.add(some(0.25)), new Vec3(0, 0.07, 0).add(some(0.05)), 0.05f + 0.06f * R.nextFloat(), 0x8C8884, 0x3A3634, 18 + R.nextInt(12), -0.001f, null);
                sound(level, pos, "ember_burst", 0.7f, 1.6f);
            }
            case "wardbreak", "wardopen" -> {
                // Every one of those roots, in pieces.
                boolean broken = w[1].equals("wardbreak");
                for (int i = 0; i < 190; i++) {
                    Vec3 o = new Vec3(R.nextGaussian(), R.nextGaussian() * 0.9, R.nextGaussian()).normalize();
                    Voxels.chip(pos.add(o.x * 1.5, broken ? o.y * 1.6 : 1.6 + o.y * 1.6, o.z * 1.5), o.scale(broken ? 0.10 + 0.14 * R.nextDouble() : 0.3 + 0.4 * R.nextDouble()).add(0, 0.1, 0), 0.06f + 0.11f * R.nextFloat(), i % 5 == 0 ? MOSS : pick(e), 50 + R.nextInt(60));
                }
                sound(level, pos, "bough_snap", 2f, broken ? 1.1f : 0.7f);
                sound(level, pos, broken ? "hanami_hurt" : "root_burst", 2f, broken ? 0.8f : 0.6f);
                ClientFx.distanceShake(pos, 24, broken ? 0.7f : 1.1f);
            }
            case "unveil" -> {
                // (That cloth, in strips; it takes its time coming down.)
                for (int i = 0; i < 90; i++) Voxels.loose(pos.add(some(0.4)), dir.scale(-0.05).add(some(0.13)).add(-dir.z * 0.1, 0.10, dir.x * 0.1), 0.05f + 0.08f * R.nextFloat(), i % 4 == 0 ? 0xC8C4B8 : 0xF6F4EC, 0xD8D4C8, 40 + R.nextInt(40), 0.007f, null);
                sound(level, pos, "cloth_rip", 2f, 1);
                sound(level, pos, "hanami_cry", 1.6f, 1.1f);
                ClientFx.distanceShake(pos, 18, 0.5f);
            }
            case "thud" -> {
                for (int i = 0; i < 24 * s; i++) Voxels.chip(pos, dir.scale(0.16 * s).add(some(0.11)).add(0, 0.06, 0), 0.03f + 0.05f * R.nextFloat(), pick(e), 24 + R.nextInt(20));
                sound(level, pos, "wood_hit", 1.2f * s, 0.9f);
            }
            case "pillarfall" -> {
                for (int i = 0; i < 260; i++) {
                    double a = R.nextDouble() * Math.PI * 2;
                    Vec3 o = new Vec3(Math.cos(a), 0, Math.sin(a));
                    Voxels.loose(pos.add(o.scale(2.4 + 0.6 * R.nextDouble())).add(0, 4.5 * R.nextDouble(), 0), o.scale(0.15 + 0.35 * R.nextDouble()).add(0, 0.12 * R.nextDouble(), 0), 0.09f + 0.14f * R.nextFloat(), pick(e), cold(e), 16 + R.nextInt(16), 0.045f, null);
                }
                sound(level, pos, "water_splash", 2.6f, 0.75f);
                sound(level, pos, "water_wave", 2f, 0.8f);
                ClientFx.distanceShake(pos, 32, 1.1f);
            }
            case "evolve" -> {
                DisasterRenderer.sheds(entity);
                for (int i = 0; i < 280; i++) {
                    Vec3 o = some(1).normalize();
                    Voxels.loose(pos.add(o.scale(1.5)).add(0, 1.3, 0), o.scale(0.25 + 0.5 * R.nextDouble()).add(0, 0.12, 0), 0.08f + 0.14f * R.nextFloat(), pick(e), cold(e), 18 + R.nextInt(20), 0.035f, null);
                }
                sound(level, pos, "dagon_born", 3f, 1);
                sound(level, pos, "water_splash", 2.4f, 0.8f);
                ClientFx.distanceShake(pos, 44, 1.5f);
            }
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
            case FIELD -> sound(level, at, e == Element.FIRE ? "lava_rumble" : "bloom", 1.3f, 1);
            case JET -> sound(level, at, "lava_rumble", 0.9f, 1.3f);
            case BURR -> sound(level, at, "root_creak", 1.1f, 1.5f);
            case SERPENT -> sound(level, at, "water_swell", 2f, 0.7f);
            case BLAST -> sound(level, at, "flower_cannon", 3.5f, 1);
            case MOUNT -> sound(level, at, "lava_rumble", 3f, 0.6f);
            case BOMB -> sound(level, at, "ember_burst", 1.4f, 0.6f);
            case VINE -> sound(level, at, "root_creak", 1.3f, 0.7f);
            case CAGE -> sound(level, at, "root_run", 2.4f, 0.6f);
            case TIDE -> {
                sound(level, at, "water_swell", 4f, 0.5f);
                sound(level, at, "water_torrent", 3f, 0.6f);
            }
            case STORM -> sound(level, at, "water_torrent", 2.6f, 1.2f);
            case LEAP -> sound(level, at, "water_swell", 3.4f, 0.45f);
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
            case COMBO, SWIM, SWAT, PALM -> {
                for (int b : act.beats) if (t == b - 3) sound(level, mouth, "swing_heavy", 1.1f, (kind == DisasterRenderer.Kind.JOGO ? 1.1f : 0.7f) + (b == act.beats[0] ? 0 : 0.1f));
                if (act == Act.SWIM && t == act.beats[2] - 4) sound(level, mouth, cry, 1f, 1.2f);
            }
            case JETS -> {
                if (t == act.lands) sound(level, mouth, "finger_snap", 1.6f, 1);
            }
            case FLAME -> {
                if (t == 2) sound(level, mouth, "lava_rumble", 1f, 1.3f);
                if (t == act.lands) sound(level, mouth, "fire_stream", 2f, 1.1f);
            }
            case SPEW -> {
                if (t == 4) sound(level, mouth, "dagon_laugh", 1f, 1.5f);
                for (int b : act.beats) if (t == b) sound(level, mouth, "fish_throw", 1.3f, 0.8f);
            }
            case SERPENT -> {
                if (t == act.lands) sound(level, mouth, "serpent_cry", 2.2f, 1);
            }
            case PILLAR -> {
                if (t == 4) sound(level, at, "water_swell", 2f, 0.7f);
                if (t == 10) sound(level, at, "water_torrent", 1.8f, 0.8f);
            }
            case EVOLVE -> {
                if (t == 3) sound(level, mouth, hurt, 1.6f, 1.4f);
                if (t == 12 || t == 30) sound(level, mouth, "water_swell", 1.8f, t == 12 ? 0.9f : 0.65f);
                if (t == act.lands + 8) sound(level, mouth, cry, 2f, 0.8f);
            }
            case WARD -> {
                if (t == 4) sound(level, at, "wood_shut", 2f, 1);
                if (t == act.lands - 14) sound(level, at, "root_creak", 1.8f, 0.7f);
            }
            case RIDE -> {
                if (t == act.lands) sound(level, at, "root_burst", 1.8f, 0.8f);
                if (t == act.lands + 2 || t == act.lands + 20) sound(level, at, "root_run", 1.8f, 0.8f);
            }
            case UNVEIL -> {
                if (t == 18) sound(level, mouth, "root_creak", 1f, 1.3f);
            }
            case CANNON -> {
                if (t == 6) sound(level, mouth, "bloom", 2f, 0.7f);
                if (t == 10 || t == 34) sound(level, mouth, "root_creak", 1.6f, t == 10 ? 0.9f : 0.65f);
                if (t == act.lands - 12) sound(level, mouth, "hanami_voice", 1.6f, 1.2f);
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
            case PYRE -> {
                if (t == 3) sound(level, mouth, "lava_rumble", 2.4f, 0.8f);
                if (t == 30) sound(level, mouth, "fire_jet", 1.6f, 0.6f);
                if (t == act.lands - 6) sound(level, mouth, cry, 2.2f, 1.1f);
            }
            case ERUPT -> {
                if (t == 12) sound(level, mouth, "swing_heavy", 1.4f, 0.7f);
                if (t == 15) {
                    sound(level, at, "ground_impact", 2f, 0.7f);
                    ClientFx.distanceShake(at, 24, 1f);
                }
                if (t == 42) sound(level, mouth, laugh, 1.8f, 0.9f);
            }
            case FOREST -> {
                for (int b : act.beats) if (t == b - 2) sound(level, mouth, "swing_heavy", 0.9f, 0.6f);
                if (t == 4) sound(level, mouth, "hanami_voice", 1.8f, 0.8f);
            }
            case CRUSH -> {
                if (t == 8) sound(level, mouth, "hanami_voice", 1.6f, 0.9f);
                if (t == 20 || t == 38 || t == 54) sound(level, mouth, "root_creak", 1.8f, 0.9f - t * 0.006f);
                if (t == 61) sound(level, mouth, "open_clap", 1.6f, 0.6f);
            }
            case TIDE -> {
                if (t == 6) sound(level, mouth, laugh, 1.5f, 0.8f);
                if (t == 61) sound(level, mouth, cry, 3f, 0.75f);
            }
            case SHOAL -> {
                if (t == act.lands - 2) sound(level, mouth, cry, 2.2f, 1);
            }
            case DEEP -> {
                if (t == 23 || t == 32) sound(level, at, "water_swell", 1.4f, 0.6f);
                if (t == 57) sound(level, mouth, cry, 2.4f, 0.9f);
            }
            case DIVE -> {
                if (t == 2) sound(level, mouth, "water_swell", 1.2f, 1.2f);
                if (t == Act.DIVE.lands - 3) sound(level, mouth, "surge_dash", 1.2f, 0.7f);
            }
            default -> {}
        }
    }

    // ---------------------------------------------------------------- from one tick to the next

    public static void tick(Minecraft mc) {
        if (mc.level == null) {
            GOING.clear();
            ROUND.clear();
            BRANDS.clear();
            return;
        }
        if (mc.isPaused()) return;
        if (in != mc.level) {
            GOING.clear();
            ROUND.clear();
            BRANDS.clear();
            in = mc.level;
        }
        long now = mc.level.getGameTime();
        // In one of their domains: what there is to be heard in it, over and over.
        if (mc.player != null) for (var d : dev.rick.jjk.client.ClientState.DOMAINS.values()) {
            var of = dev.rick.jjk.disaster.DisasterDomain.of(d.definition);
            if (of == null || d.phase != dev.rick.jjk.core.domain.DomainInstance.Phase.ACTIVE.ordinal() || mc.player.position().distanceTo(d.center) > d.radius) continue;
            if ((now - d.phaseStartTick) % (of.element() == Element.FIRE ? 190 : of.element() == Element.WOOD ? 390 : 250) == 1) mc.level.playLocalSound(mc.player.getX(), mc.player.getEyeY(), mc.player.getZ(), ModSounds.get(of(of.element(), "coffin_ambient", "grove_ambient", "shore_ambient")), SoundSource.AMBIENT, 1, 1, false);
        }
        ROUND.removeIf(x -> !(mc.level.getEntity(x.id) instanceof Disaster d) || d.down() || now - x.since > Hazard.goes(x.e, x.n - 1));
        BRANDS.removeIf(b -> now - b.since > b.lasts || mc.level.getEntity(b.id) == null);
        for (Brand b : BRANDS) burns(mc.level, b, (int) (now - b.since));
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
            case JET -> {
                Vec3 end = g.at.add(g.way);
                if (t < 0) {
                    if (R.nextInt(2) == 0) Voxels.loose(g.at.add(some(0.2)), g.dir.scale(0.12).add(some(0.02)), 0.05f, LAVA_HOT, LAVA_DIM, 12, 0, null);
                    return;
                }
                if (t == 0) {
                    sound(level, g.at, "fire_jet", 1.6f, 1);
                    ClientFx.distanceShake(g.at, 9, 0.4f);
                    for (int i = 0; i < 20; i++) Voxels.chip(g.at, g.dir.scale(0.2).add(some(0.12)).add(0, 0.1, 0), 0.05f + 0.07f * R.nextFloat(), i % 2 == 0 ? ROCK : ROCK_DARK, 40);
                }
                if (t < g.lasts) for (int i = 0; i < 6; i++) Voxels.loose(g.at.lerp(end, R.nextDouble()).add(some(0.3)), g.dir.scale(0.3).add(some(0.05)).add(0, 0.06, 0), 0.06f + 0.10f * R.nextFloat(), pick(g.e), cold(g.e), 9 + R.nextInt(8), -0.004f, null);
            }
            case BURR -> {
                if (t != 0) return;
                sound(level, g.at, "bud_shot", 1.5f, 0.7f);
                sound(level, g.at, "root_burst", 1.2f, 1.4f);
                for (int i = 0; i < 24; i++) Voxels.chip(g.at, some(0.16), 0.04f + 0.05f * R.nextFloat(), pick(g.e), 30 + R.nextInt(20));
            }
            case SERPENT -> {
                double far = g.way.length();
                if (t < 0) return;
                // Where it comes up, where it goes down, and what runs off it.
                for (int i = 0; i < 2; i++) {
                    double q = (t + i * 0.5) * Hazard.SERPENT_FAST;
                    for (double at : new double[] {q, q - Hazard.SERPENT_LONG}) {
                        if (at < 0.6 || at > far) continue;
                        Vec3 a1 = Hazard.winds(g.at, g.way, g.id, at - 0.5), b1 = Hazard.winds(g.at, g.way, g.id, at);
                        if (a1.y > g.at.y == b1.y > g.at.y) continue;
                        for (int n = 0; n < 34; n++) {
                            double an = R.nextDouble() * Math.PI * 2;
                            Voxels.loose(new Vec3(b1.x, g.at.y + 0.1, b1.z).add(Math.cos(an) * 0.9, 0, Math.sin(an) * 0.9), new Vec3(Math.cos(an) * 0.18, 0.16 + 0.26 * R.nextDouble(), Math.sin(an) * 0.18), 0.07f + 0.10f * R.nextFloat(), pick(g.e), cold(g.e), 16 + R.nextInt(10), 0.045f, null);
                        }
                        sound(level, b1, "water_spout", 1.8f, 0.8f);
                        ClientFx.distanceShake(b1, 14, 0.6f);
                    }
                }
                for (int i = 0; i < 5; i++) {
                    double at = t * Hazard.SERPENT_FAST - Hazard.SERPENT_LONG * R.nextDouble();
                    if (at < 0 || at > far) continue;
                    Vec3 p = Hazard.winds(g.at, g.way, g.id, at);
                    if (p.y > g.at.y) Voxels.loose(p.add(some(0.5)), some(0.03), 0.05f + 0.05f * R.nextFloat(), FOAM, SEA_PALE, 14, 0.04f, null);
                }
            }
            case MOUNT -> {
                double an = R.nextDouble() * Math.PI * 2, r = g.size * Math.sqrt(R.nextDouble());
                if (t < 0) {
                    // The floor of the place comes to the boil.
                    for (int i = 0; i < 2; i++) Voxels.loose(g.at.add(Math.cos(an + i) * r, 0.1, Math.sin(an + i) * r), new Vec3(0, 0.08 + 0.16 * R.nextDouble(), 0), 0.06f + 0.06f * R.nextFloat(), pick(g.e), cold(g.e), 16, 0, null);
                    if (a % 9 == 0) ClientFx.distanceShake(g.at, 30, 0.2f + 0.5f * a / g.kind.wait);
                    return;
                }
                Vec3 top = g.at.add(0, g.size * Hazard.MOUNT_HIGH * 0.9, 0);
                if (t == 0) {
                    sound(level, g.at, "meteor_land", 3.5f, 0.8f);
                    sound(level, top, "lava_burst", 3f, 0.6f);
                    ClientFx.distanceShake(g.at, 50, 2f);
                    for (int i = 0; i < 170; i++) {
                        double w = R.nextDouble() * Math.PI * 2;
                        Vec3 o = new Vec3(Math.cos(w), 0, Math.sin(w));
                        if (i % 3 != 0) Voxels.chip(g.at.add(o.scale(g.size * R.nextDouble())).add(0, 1, 0), o.scale(0.10 + 0.35 * R.nextDouble()).add(0, 0.35 + 0.5 * R.nextDouble(), 0), 0.12f + 0.2f * R.nextFloat(), i % 2 == 0 ? ROCK : ROCK_DARK, 80 + R.nextInt(50));
                        else Voxels.loose(top, o.scale(0.25 * R.nextDouble()).add(0, 0.5 + 0.7 * R.nextDouble(), 0), 0.16f + 0.2f * R.nextFloat(), pick(g.e), cold(g.e), 26 + R.nextInt(20), 0.03f, null);
                    }
                }
                if (t >= g.lasts) return;
                for (int i = 0; i < 4; i++) Voxels.loose(top.add(some(0.4)), new Vec3(R.nextGaussian() * 0.07, 0.34 + 0.30 * R.nextDouble(), R.nextGaussian() * 0.07), 0.10f + 0.14f * R.nextFloat(), pick(g.e), cold(g.e), 18 + R.nextInt(14), 0.026f, null);
                // (And what stands over it.)
                for (int i = 0; i < 2; i++) Voxels.loose(top.add(some(0.7)).add(0, 1, 0), new Vec3(0.05, 0.22 + 0.1 * R.nextDouble(), 0.02).add(some(0.03)), 0.30f + 0.30f * R.nextFloat(), i == 0 ? 0x4A403C : 0x2C2624, 0x8A827C, 46 + R.nextInt(24), -0.0006f, null);
                if (t % 30 == 10) sound(level, top, "lava_burst", 2.2f, 0.75f);
                if (t % 40 == 0) sound(level, g.at, "lava_rumble", 2.2f, 0.7f);
                if (t % 15 == 0) ClientFx.distanceShake(g.at, 24, 0.35f);
            }
            case BOMB -> {
                Vec3 p = Hazard.lobs(g.at, g.way, t / (double) Hazard.BOMB_FOR);
                for (int i = 0; i < 2; i++) Voxels.loose(p.add(some(0.15)), some(0.02), 0.09f + 0.09f * R.nextFloat(), i == 0 ? pick(g.e) : 0x3A2E2A, i == 0 ? cold(g.e) : 0x7A726C, 12 + R.nextInt(8), 0, null);
            }
            case VINE -> {
                if (t < 0) {
                    if (R.nextInt(2) == 0) Voxels.chip(g.at.add(some(g.size * 0.5).multiply(1, 0, 1)), new Vec3(0, 0.10 + 0.1 * R.nextDouble(), 0), 0.08f, R.nextBoolean() ? 0x6A6460 : BARK_DARK, 26);
                    return;
                }
                if (t == 0) {
                    // What it comes up through goes up with it.
                    for (int i = 0; i < 40; i++) Voxels.chip(g.at.add(some(g.size * 0.5)), some(0.10).add(0, 0.25 + 0.35 * R.nextDouble(), 0), 0.09f + 0.16f * R.nextFloat(), i % 3 == 0 ? pick(g.e) : i % 3 == 1 ? 0x6A6460 : 0x54402C, 50 + R.nextInt(40));
                    sound(level, g.at, "root_burst", 2f, 0.65f);
                    ClientFx.distanceShake(g.at, 16, 0.55f);
                }
                if (t < g.lasts) {
                    Vec3 p = Hazard.vine(g.at, g.way, g.id, Hazard.reaches(t));
                    for (int i = 0; i < 3; i++) Voxels.loose(p.add(some(g.size * 0.5)), some(0.05), 0.05f + 0.06f * R.nextFloat(), i == 0 ? PETALS[R.nextInt(5)] : MOSS, 0xE8D8B0, 24 + R.nextInt(20), 0.006f, null);
                }
                if (t == g.lasts + 34) sound(level, g.at, "root_run", 0.9f, 0.7f);
            }
            case CAGE -> {
                if (t >= 0) return;
                double an = R.nextDouble() * Math.PI * 2;
                for (int i = 0; i < 3; i++) Voxels.chip(g.at.add(Math.cos(an + i * 2) * g.size, 0.1, Math.sin(an + i * 2) * g.size), new Vec3(0, 0.12 + 0.15 * R.nextDouble(), 0), 0.07f + 0.08f * R.nextFloat(), i == 0 ? 0x6A6460 : pick(g.e), 30);
                if (a % 12 == 6) sound(level, g.at, "root_creak", 1.8f, 1.1f - 0.5f * a / g.kind.wait);
                if (t == -14) sound(level, g.at, "root_run", 2f, 0.9f);
                if (a % 6 == 0) ClientFx.distanceShake(g.at, 16, 0.15f + 0.45f * a / g.kind.wait);
            }
            case TIDE -> {
                float m = Mth.clamp(t, 0, g.lasts) * (float) Hazard.TIDE_FAST;
                Vec3 mid = g.at.add(g.dir.scale(m)).add(0, g.floor(m), 0);
                if (a % 5 == 0) ClientFx.distanceShake(mid, 48, t < 0 ? 0.15f + 0.5f * a / g.kind.wait : 0.9f);
                if (t == 0) {
                    sound(level, mid, "water_wave", 4f, 0.5f);
                    sound(level, mid, "water_torrent", 4f, 0.7f);
                } else if (t > 0 && t % 16 == 0 && t < g.lasts) sound(level, mid, "water_wave", 3.4f, 0.6f);
                for (int i = 0; i < (t < 0 ? 10 : 26); i++) {
                    double off = (R.nextDouble() * 2 - 1) * g.size, high = Hazard.tide(g.id, g.size, off) * (t < 0 ? a / (double) g.kind.wait : 1);
                    if (high < 1) continue;
                    Vec3 p = mid.add(g.side.scale(off));
                    // Off the top of it, and in front of its foot; and before it goes, all of it toward it.
                    if (t < 0) Voxels.loose(p.add(g.dir.scale(4 + 8 * R.nextDouble())).add(0, 0.15, 0), g.dir.scale(-0.45), 0.10f, FOAM, SEA_PALE, 14, 0, null);
                    else if (i % 2 == 0) Voxels.loose(p.add(g.dir.scale(1.8)).add(0, high, 0), g.dir.scale(0.5 + 0.3 * R.nextDouble()).add(some(0.06)).add(0, 0.08, 0), 0.10f + 0.16f * R.nextFloat(), FOAM, SEA_PALE, 16 + R.nextInt(14), 0.03f, null);
                    else Voxels.loose(p.add(g.dir.scale(1)).add(0, 0.3, 0), g.dir.scale(0.6).add(some(0.08)).add(0, 0.18 * R.nextDouble(), 0), 0.12f + 0.16f * R.nextFloat(), FOAM, 0xFFFFFF, 10 + R.nextInt(10), 0.02f, null);
                }
            }
            case STORM -> {
                Vec3 m = Hazard.roams(g.at, g.way, Math.max(0, t));
                for (int i = 0; i < 6; i++) {
                    double an = R.nextDouble() * Math.PI * 2, r = g.size * (0.7 + 0.5 * R.nextDouble());
                    Voxels.loose(m.add(Math.cos(an) * r, 7 * R.nextDouble(), Math.sin(an) * r), new Vec3(-Math.sin(an) * 0.4, 0.05, Math.cos(an) * 0.4), 0.06f + 0.08f * R.nextFloat(), pick(g.e), cold(g.e), 10 + R.nextInt(8), 0.01f, null);
                }
                if (a % 20 == 0 && t < g.lasts) sound(level, m, "water_torrent", 1.8f, 1.3f);
                if (t > 0 && a % 7 == 0 && t < g.lasts) sound(level, m, "fish_bite", 1.1f, 0.8f + 0.4f * R.nextFloat());
                if (a % 8 == 0) ClientFx.distanceShake(m, 14, 0.25f);
            }
            case LEAP -> {
                if (t < 0) {
                    double an = R.nextDouble() * Math.PI * 2, r = (g.size + 1.5) * R.nextDouble();
                    for (int i = 0; i < 3; i++) Voxels.loose(g.at.add(Math.cos(an + i * 2) * r, 0.1, Math.sin(an + i * 2) * r), new Vec3(0, 0.05 + 0.2 * R.nextDouble() * a / g.kind.wait, 0), 0.06f + 0.08f * R.nextFloat(), FOAM, SEA_PALE, 16, 0.01f, null);
                    if (a % 7 == 0) ClientFx.distanceShake(g.at, 26, 0.15f + 0.6f * a / g.kind.wait);
                    return;
                }
                if (t == 1) {
                    sound(level, g.at, "serpent_cry", 4f, 0.6f);
                    sound(level, g.at, "water_splash", 3.4f, 0.55f);
                    ClientFx.distanceShake(g.at, 50, 2f);
                    for (int i = 0; i < 260; i++) {
                        double an = R.nextDouble() * Math.PI * 2, out = 0.05 + 0.3 * R.nextDouble();
                        if (i % 4 == 0) Voxels.chip(g.at.add(some(1.5)).add(0, 0.6, 0), new Vec3(Math.cos(an) * out, 0.4 + 0.5 * R.nextDouble(), Math.sin(an) * out), 0.14f + 0.2f * R.nextFloat(), i % 8 == 0 ? 0x6A6460 : 0x4E4844, 80);
                        else Voxels.loose(g.at.add(Math.cos(an) * 2, 0.3, Math.sin(an) * 2), new Vec3(Math.cos(an) * out, 0.35 + 0.75 * R.nextDouble(), Math.sin(an) * out), 0.12f + 0.2f * R.nextFloat(), pick(g.e), cold(g.e), 26 + R.nextInt(18), 0.04f, null);
                    }
                }
                // What runs off something that size.
                double head = t * Hazard.LEAP_FAST, all = Hazard.leap(g.way);
                for (int i = 0; i < 12; i++) {
                    double q = head - Hazard.LEAP_LONG * R.nextDouble();
                    if (q < 0 || q > all) continue;
                    Vec3 p = Hazard.leaps(g.at, g.way, q);
                    if (p.y > g.at.y) Voxels.loose(p.add(some(g.size * 0.5)), some(0.04), 0.09f + 0.10f * R.nextFloat(), FOAM, SEA_PALE, 20, 0.05f, null);
                }
            }
            case BLAST -> {
                if (a != 0) return;
                Vec3 end = g.at.add(g.way);
                ClientFx.distanceShake(g.at, 40, 1.5f);
                for (int i = 0; i < 240; i++) {
                    double q = R.nextDouble();
                    Vec3 out = some(1).cross(g.dir).normalize();
                    Voxels.loose(g.at.lerp(end, q).add(out.scale(0.8)), out.scale(0.06 + 0.12 * R.nextDouble()).add(g.dir.scale(0.25)), 0.05f + 0.07f * R.nextFloat(), i % 4 == 0 ? MOSS : PETALS[R.nextInt(5)], 0xFFF6DC, 30 + R.nextInt(40), 0.004f, null, (int) (q * 3));
                }
                for (int i = 0; i < 80; i++) {
                    Vec3 o = some(1).normalize().subtract(g.dir.scale(0.7));
                    if (i % 2 == 0) Voxels.chip(end, o.scale(0.3).add(0, 0.15, 0), 0.08f + 0.12f * R.nextFloat(), i % 4 == 0 ? 0x6E6E76 : pick(g.e), 60);
                    else Voxels.loose(end, o.scale(0.4), 0.12f + 0.14f * R.nextFloat(), 0xFFFFF0, 0xFFB9D4, 14 + R.nextInt(10), 0, null);
                }
                sound(level, end, "meteor_land", 1.6f, 1.3f);
            }
            case FIELD -> {
                if (g.e == Element.FIRE) {
                    if (t > 0 && t < g.lasts && R.nextInt(2) == 0) {
                        double an = R.nextDouble() * Math.PI * 2, r = g.size * Math.sqrt(R.nextDouble());
                        Voxels.loose(g.at.add(Math.cos(an) * r, 0.1, Math.sin(an) * r), new Vec3(0, 0.05 + 0.08 * R.nextDouble(), 0), 0.03f + 0.05f * R.nextFloat(), pick(g.e), cold(g.e), 14, 0.002f, null);
                    }
                    if (t > 0 && t % 40 == 20 && t < g.lasts) sound(level, g.at, "lava_rumble", 0.5f, 1.2f);
                    return;
                }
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
        if (in == null) return;
        long now = in.getGameTime();
        for (Round x : ROUND) {
            if (!(in.getEntity(x.id) instanceof Disaster d)) continue;
            Vec3 at = d.getPosition(partial);
            if (at.distanceToSqr(cam) > 110 * 110) continue;
            float t = now - x.since + partial;
            ps.pushPose();
            ps.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
            Cubes.draw(c, ps, pen -> {
                for (int i = 0; i < x.n; i++) {
                    if (t < i * 1.5f || t > Hazard.goes(x.e, i)) continue;
                    Vec3 p = Hazard.orbits(x.e, Vec3.ZERO, d.getBbHeight(), i, x.n, t), q = Hazard.orbits(x.e, Vec3.ZERO, d.getBbHeight(), i, x.n, t + 0.5f);
                    // (The next of them has already seen you.)
                    boolean next = Hazard.goes(x.e, i) - t < 8 && d.watched() != null;
                    creature(pen, x.e, x.id * 7919 + i * 31, p, next ? d.watched().getEyePosition(partial).subtract(at.add(p)).normalize() : q.subtract(p).normalize(), t + i * 3, next ? 1.25f : 1);
                }
            });
            ps.popPose();
        }
        for (Brand b : BRANDS) {
            var e = in.getEntity(b.id);
            if (e == null) continue;
            Vec3 at = e.getPosition(partial);
            float q = Mth.clamp((now - b.since + partial) / b.lasts, 0, 1);
            ps.pushPose();
            ps.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
            Cubes.draw(c, ps, pen -> brand(pen, e.getBbHeight(), q, now + partial));
            ps.popPose();
        }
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
                    case FIELD -> {
                        if (g.e == Element.FIRE) pool(pen, g, a);
                        else field(pen, g, a);
                    }
                    case JET -> jet(pen, g, a);
                    case BURR -> burr(pen, g, a);
                    case SERPENT -> serpent(pen, g, a);
                    case BLAST -> blast(pen, g, a);
                    case MOUNT -> mount(pen, g, a);
                    case BOMB -> bomb(pen, g, a);
                    case VINE -> vine(pen, g, a, (float) g.at.distanceTo(cam));
                    case CAGE -> cage(pen, g, a);
                    case TIDE -> tide(pen, g, a);
                    case STORM -> storm(pen, g, a);
                    case LEAP -> leap(pen, g, a);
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
        if (g.e != Element.WOOD) {
            creature(pen, g.e, g.id, p, f, a, Math.min(1, 0.5f + a / 4));
            // (Too fast for it to be only in the one place.)
            for (int i = 1; i <= 7; i++) {
                double back = k - i * 0.35 * Hazard.FLY_FAST / Math.max(1, g.way.length());
                if (back < 0) break;
                Vec3 w = Hazard.flies(g.e, g.at, g.way, g.id, back).subtract(g.at);
                pen.cube((float) w.x, (float) w.y, (float) w.z, 0.11f * (1 - i / 8f), of(g.e, i < 3 ? LAVA_HOT : LAVA, 0, i < 3 ? FOAM : SEA_PALE));
            }
            return;
        }
        Body b = body(pen, p, f, Math.min(1, a / 2));
        switch (g.e) {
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
            default -> {}
        }
    }

    private static Body body(Cubes.Pen pen, Vec3 p, Vec3 f, float in) {
        Vec3 s = new Vec3(-f.z, 0, f.x).normalize(), u = s.cross(f);
        float px = (float) p.x, py = (float) p.y, pz = (float) p.z;
        return (x, y, z, h, rgb) -> pen.cube(px + (float) (f.x * x + u.x * y + s.x * z) * in, py + (float) (f.y * x + u.y * y + s.y * z) * in, pz + (float) (f.z * x + u.z * y + s.z * z) * in, h * in, rgb);
    }

    /** One of those that bite: an insect, or a fish. */
    private static void creature(Cubes.Pen pen, Element e, int seed, Vec3 p, Vec3 f, float a, float in) {
        Body b = body(pen, p, f, in);
        switch (e) {
            case FIRE -> {
                // An insect, all mouth, that is on fire inside.
                float beat = Mth.sin(a * 3.4f + seed), m = 1.15f;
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
            case WATER -> {
                // A fish. The front half of it is mouth.
                float m = 0.9f + 0.5f * Cubes.hash(1 + seed, 41), wag = a * 1.5f + seed;
                int back = Cubes.hash(2 + seed, 41) < 0.5f ? 0x3A5E86 : 0x6A3A52;
                for (int i = 0; i < 8; i++) {
                    float side = Mth.sin(wag - i * 0.6f) * 0.013f * i, h = (i < 2 ? 0.10f : 0.13f - 0.014f * (i - 2)) * m;
                    b.cube(-i * 0.105f * m, 0.045f * m, side, h, back);
                    b.cube(-i * 0.105f * m, -0.05f * m, side, h * 0.92f, i < 2 ? 0x8A1622 : 0xD8E6EA);
                }
                float open = 0.05f + 0.05f * Mth.abs(Mth.sin(a * 0.9f + seed));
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
            default -> {}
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

    /** Lava, where it has stopped: black on top, and not for long. */
    private static void pool(Cubes.Pen pen, Going g, float a) {
        float end = g.kind.wait + g.lasts, up = Mth.clamp(a / g.kind.wait, 0, 1) * (1 - Mth.clamp((a - end) / 10, 0, 1)), cell = 0.30f;
        int n = Mth.ceil(g.size / cell);
        for (int x = -n; x <= n; x++) for (int z = -n; z <= n; z++) {
            float d = Mth.sqrt(x * x + z * z) * cell, v = g.hash(x * 57 + z, 90), edge = g.size * up * (0.82f + 0.18f * Mth.sin(Mth.atan2(z, x) * 3 + g.seed));
            if (d > edge) continue;
            float hot = Mth.sin(x * 1.1f + a * 0.05f + v) * Mth.cos(z * 1.3f - a * 0.04f) + v * 0.8f;
            boolean crust = hot < 0.05f + 0.35f * Math.max(0, (a - end * 0.5f) / end);
            pen.cube(x * cell, crust ? 0.05f : 0.01f + 0.03f * Mth.sin(a * 0.2f + v * 6), z * cell, cell * 0.49f, crust ? v < 0.5f ? ROCK : ROCK_DARK : hot > 0.9f ? LAVA_HOT : hot > 0.4f ? LAVA : LAVA_DIM);
        }
    }

    /** Fire under pressure, from there, that way: tongues of it, that get longer and wider and come apart. */
    private static void pours(Cubes.Pen pen, Vec3 from, Vec3 d, float far, float narrow, float wide, float t, int seed) {
        Vec3 s = new Vec3(-d.z, 0, d.x).normalize(), u = s.cross(d);
        for (float q = 0.1f; q < far; q += 0.34f) {
            float k = q / far, r = Mth.lerp(k, narrow, wide), flow = q - t * 1.5f;
            int n = Math.max(3, Math.round(Mth.TWO_PI * r / (0.30f + 0.20f * k)));
            for (int i = 0; i < n; i++) {
                float h = Cubes.hash(Mth.floor(flow / 0.34f) * 31 + i * 7, seed);
                if (h < 0.55f * k * k) continue;
                float an = Mth.TWO_PI * (i + h * 0.8f) / n + q * 0.5f, rr = r * (0.55f + 0.5f * Cubes.hash(i + Mth.floor(flow) * 13, seed + 1)) * (0.9f + 0.18f * Mth.sin(t * 0.9f + q * 1.3f + i));
                float y = Mth.cos(an) * rr, z = Mth.sin(an) * rr;
                int rgb = h > 0.93f ? 0x5A4A44 : k < 0.28f ? h < 0.5f ? 0xFFFBE0 : LAVA_HOT : k < 0.7f ? h < 0.45f ? LAVA_HOT : LAVA : h < 0.5f ? LAVA : LAVA_DIM;
                pen.cube((float) (from.x + d.x * q + u.x * y + s.x * z), (float) (from.y + d.y * q + u.y * y + s.y * z), (float) (from.z + d.z * q + u.z * y + s.z * z), (0.09f + 0.13f * k) * (0.7f + 0.5f * h), rgb);
            }
            if (k < 0.55f) pen.cube((float) (from.x + d.x * q), (float) (from.y + d.y * q), (float) (from.z + d.z * q), 0.16f * (1 - k), 0xFFFBE0);
        }
    }

    /** A little mountain on its side, in the middle of nothing; and what it was for. */
    private static void jet(Cubes.Pen pen, Going g, float a) {
        float t = a - g.kind.wait, in = Mth.clamp(a / 9, 0, 1) * (1 - Mth.clamp((t - g.lasts) / 7, 0, 1)), far = (float) g.way.length();
        Body b = body(pen, Vec3.ZERO, g.dir, in);
        for (int ring = 0; ring < 5; ring++) {
            float k = ring / 4f, r = Mth.lerp(k, 0.95f, 0.42f);
            int n = Math.round(Mth.TWO_PI * r / 0.25f);
            for (int i = 0; i < n; i++) {
                float an = Mth.TWO_PI * (i + 0.5f * (ring & 1)) / n, v = g.hash(ring * 40 + i, 91);
                b.cube(-0.65f + 0.75f * k, Mth.cos(an) * r * (0.92f + 0.16f * v), Mth.sin(an) * r * (0.92f + 0.16f * v), 0.145f, v < 0.16f + 0.3f * a / g.kind.wait ? v < 0.1f ? LAVA_HOT : LAVA : v < 0.6f ? ROCK : ROCK_DARK);
            }
        }
        for (int i = 0; i < 9; i++) b.cube(-0.05f, (i % 3 - 1) * 0.2f, (i / 3 - 1) * 0.2f, 0.12f, g.hash(i + (int) (a * 0.4f), 92) < 0.5f ? LAVA_HOT : LAVA);
        if (t < 0) {
            // Along the floor, as far as it is going to go.
            float q = a / g.kind.wait;
            for (float s = 0.6f; s < far; s += 0.42f) for (int m = -1; m <= 1; m += 2) {
                boolean lit = s < far * q;
                pen.cube((float) (g.dir.x * s + g.side.x * g.size * m), g.floor(s) + 0.05f, (float) (g.dir.z * s + g.side.z * g.size * m), lit ? 0.075f : 0.045f, lit ? LAVA_HOT : LAVA_DIM);
            }
            return;
        }
        if (t < g.lasts) pours(pen, g.dir.scale(0.1), g.dir, Math.min(far, 1.5f + t * 2.6f), 0.28f, g.size, t, g.seed);
    }

    /** A ball of wood, about as large as a head; and then it is all points. */
    private static void burr(Cubes.Pen pen, Going g, float a) {
        float t = a - g.kind.wait, in = Mth.clamp(a / 7, 0, 1), back = Mth.clamp((t - 7) / 10, 0, 1), close = Mth.clamp(1 + t / 9, 0, 1);
        float shake = t < 0 ? close * close * 0.05f : 0, x0 = shake * Mth.sin(a * 3.1f), y0 = 0.10f * Mth.sin(a * 0.2f + g.id) * (t < 0 ? 1 : 0), z0 = shake * Mth.cos(a * 2.7f), r0 = 0.44f * in * (1 - 0.35f * close * (t < 0 ? 1 : 0)) * (1 - back);
        for (int i = 0; i < 90 && back < 1; i++) {
            float y = 1 - 2 * (i + 0.5f) / 90, r = Mth.sqrt(1 - y * y), an = i * 2.39996f + a * 0.05f, v = g.hash(i, 93), x = Mth.cos(an) * r, z = Mth.sin(an) * r, band = Mth.sin(x * 7 + y * 9 + z * 5);
            pen.cube(x0 + x * r0, y0 + y * r0, z0 + z * r0, 0.085f * in, band > 0.5f ? BARK_PALE : v < 0.15f ? MOSS : v < 0.6f ? BARK : BARK_DARK);
        }
        if (t < 0) {
            // (As far as it will reach, and not an inch more.)
            int n = Math.round(g.size * 14);
            for (int i = 0; i < n; i++) {
                float an = Mth.TWO_PI * i / n + a * 0.03f;
                pen.cube(Mth.cos(an) * g.size, -1.62f, Mth.sin(an) * g.size, 0.05f * in * (i % 2 == 0 ? 1.3f : 0.8f), i % 2 == 0 ? 0xF0E0A8 : 0x9CDC68);
            }
        }
        if (close <= 0) return;
        float out = t < 0 ? 0.16f * close : (1 - (1 - Mth.clamp(t / 2, 0, 1)) * (1 - Mth.clamp(t / 2, 0, 1))) * (1 - back);
        for (int i = 0; i < 34; i++) {
            float y = 1 - 2 * (i + 0.5f) / 34, r = Mth.sqrt(1 - y * y), an = i * 2.39996f, len = g.size * out * (0.75f + 0.3f * g.hash(i, 94)), x = Mth.cos(an) * r, z = Mth.sin(an) * r;
            int parts = Math.max(2, Math.round(len / 0.17f));
            for (int p = 0; p <= parts; p++) {
                float q = p / (float) parts, d = r0 * 0.8f + len * q, h = 0.095f * (1 - 0.85f * q);
                pen.cube(x0 + x * d, y0 + y * d, z0 + z * d, h, q > 0.72f ? 0xE8D8B0 : g.hash(i * 20 + p, 95) < 0.5f ? BARK : BARK_PALE);
            }
        }
    }

    /** As long as a street; in and out of the ground. */
    private static void serpent(Cubes.Pen pen, Going g, float a) {
        float t = a - g.kind.wait, far = (float) g.way.length();
        double head = t * Hazard.SERPENT_FAST;
        // Rings on the floor, where it is going to be out of it.
        for (float s = (float) Math.max(0, head); s < far; s += 0.55f) {
            Vec3 p = Hazard.winds(Vec3.ZERO, g.way, g.id, s);
            if (p.y < 0) continue;
            float show = Mth.clamp(a * 2.6f - s, 0, 4) / 4;
            for (int m = -1; m <= 1; m++) pen.cube((float) (p.x + g.side.x * m * (0.5 + 0.25 * Mth.sin(a * 0.4f + s))), 0.05f, (float) (p.z + g.side.z * m * 0.6), 0.07f * show, m == 0 ? SEA_PALE : FOAM);
        }
        if (t < 0) return;
        float long_ = (float) Hazard.SERPENT_LONG + 1.5f;
        for (float back = 0; back < long_; back += 0.26f) {
            double s = head - back;
            if (s < 0 || s > far) continue;
            Vec3 p = Hazard.winds(Vec3.ZERO, g.way, g.id, s), f = Hazard.winds(Vec3.ZERO, g.way, g.id, s + 0.2).subtract(p).normalize();
            if (p.y < -0.9) continue;
            float k = back / long_, r = k < 0.1f ? 0.62f + 1.6f * k : 0.78f * (1 - (k - 0.1f) * (k - 0.1f) * 1.1f);
            Body b = body(pen, p, f, 1);
            int n = Math.max(6, Math.round(Mth.TWO_PI * r / 0.30f)), seg = Math.round((float) s / 0.26f);
            for (int i = 0; i < n; i++) {
                // (0: along its back.)
                float an = Mth.TWO_PI * i / n, y = Mth.cos(an), v = g.hash(seg * 17 + i, 96);
                boolean under = y < -0.35f;
                b.cube(0, y * r, Mth.sin(an) * r, 0.17f, under ? seg % 2 == 0 ? 0xE8EEE6 : 0xC4D2D0 : (seg + i) % 5 == 0 ? 0x6FC6D8 : y > 0.75f ? 0x16385C : v < 0.5f ? 0x24587E : 0x1E4A70);
            }
            // (What stands up along it.)
            if (back > 0.8f && seg % 2 == 0) for (int i = 0; i < 4; i++) b.cube(-0.09f * i, r + 0.13f * i, 0, 0.10f * (1 - 0.16f * i), i == 3 ? 0xF0FCFF : 0x58B8D8);
            if (back > 0.01f) continue;
            // Its head: mostly mouth, and it is open.
            float open = 0.35f + 0.12f * Mth.sin(a * 0.8f);
            for (int j = 0; j < 6; j++) for (int i = -2; i <= 2; i++) {
                float x = 0.15f + 0.24f * j, w = i * 0.24f * (1 - 0.09f * j), h = 0.16f - 0.008f * j;
                b.cube(x, 0.30f + open * (0.4f + 0.14f * j), w, h, (i + j) % 3 == 0 ? 0x2E6A92 : 0x1E4A70);
                b.cube(x * 0.94f, -0.28f - open * (0.35f + 0.14f * j), w, h, 0xC4D2D0);
                b.cube(x * 0.8f, 0.08f, w * 0.7f, 0.10f, 0x7A1626);
                if (Math.abs(i) == 2 || j == 5) {
                    b.cube(x + 0.06f, 0.13f + open * (0.3f + 0.14f * j), w, 0.055f, 0xFFFFFF);
                    b.cube(x + 0.06f, -0.12f - open * (0.25f + 0.14f * j), w, 0.055f, 0xFFFFFF);
                }
            }
            for (int m = -1; m <= 1; m += 2) {
                b.cube(0.45f, 0.62f + open * 0.4f, m * 0.44f, 0.12f, 0xFFE27A);
                b.cube(0.54f, 0.64f + open * 0.4f, m * 0.49f, 0.055f, 0x101418);
                for (int i = 0; i < 6; i++) b.cube(-0.1f - 0.17f * i, 0.5f + 0.16f * i, m * (0.45f + 0.13f * i), 0.10f - 0.012f * i, i > 3 ? FOAM : 0x58B8D8);
            }
        }
    }

    /** All of what was in that flower: light, roots wound about it, and petals. Once. */
    private static void blast(Cubes.Pen pen, Going g, float a) {
        float far = (float) g.way.length(), k = Mth.clamp(a / 13, 0, 1), open = (a < 1 ? 0.6f + 0.6f * a : 1.2f) * (1 - k) * (1 - k * 0.4f), front = Math.min(far, 8 + a * 22);
        Body b = body(pen, Vec3.ZERO, g.dir, 1);
        for (float s = 0; s < front; s += 0.42f) {
            float r = g.size * 0.78f * open * (1 + 0.12f * Mth.sin(s * 0.9f - a * 2)) * Math.min(1, 0.35f + s * 0.3f);
            int n = Math.max(3, Math.round(Mth.TWO_PI * r / 0.55f)), row = Math.round(s / 0.42f);
            for (int i = 0; i < n && r > 0.05f; i++) {
                float an = Mth.TWO_PI * i / n + row * 0.5f + a * 0.7f, v = g.hash(row * 11 + i, 97);
                b.cube(s, Mth.cos(an) * r, Mth.sin(an) * r, 0.20f * Math.min(1, open + 0.2f), v < 0.45f ? 0xFFFFF4 : v < 0.7f ? 0xFFF0B0 : PETALS[(int) (v * 4.99f)]);
            }
            // Three roots, round and round it; and they stay longest.
            float live = 1 - Mth.clamp((a - 5) / 10, 0, 1);
            for (int w = 0; w < 3; w++) {
                float an = w * 2.094f + s * 0.55f - a * 0.25f, rr = g.size * (0.95f + 0.25f * Mth.sin(s * 0.4f + w));
                b.cube(s, Mth.cos(an) * rr, Mth.sin(an) * rr, 0.15f * live, row % 5 == 0 ? MOSS : row % 2 == 0 ? BARK : BARK_PALE);
            }
        }
        // A flower of it, every so often along the way, opening.
        for (int f = 0; f * 5 + 2 < front; f++) {
            float s = f * 5 + 2, age = a - s / 22;
            if (age < 0) continue;
            float r = g.size * (1 + 0.42f * age), h = 0.16f * (1 - Mth.clamp(age / 9, 0, 1));
            for (int p = 0; p < 6; p++) for (int i = 0; i < 4; i++) for (int m = -1; m <= 1; m++) {
                float an = p * 1.047f + f * 0.4f + m * 0.16f * Mth.sin(i * 0.9f + 0.4f);
                b.cube(s - 0.1f * i, Mth.cos(an) * r * (0.6f + 0.16f * i), Mth.sin(an) * r * (0.6f + 0.16f * i), h, i == 0 ? 0xFFE27A : PETALS[f % 2 == 0 ? 0 : 1]);
            }
        }
    }

    /** His hand, where it was; and it is getting brighter. */
    private static void brand(Cubes.Pen pen, float high, float q, float now) {
        float beat = 0.6f + 0.4f * Mth.sin(q * q * 70), y = high * 0.72f;
        for (int i = 0; i < 9; i++) {
            float an = i * 0.698f + now * (0.05f + 0.25f * q), r = 0.72f - 0.34f * q * beat;
            pen.cube(Mth.cos(an) * r, y + 0.14f * Mth.sin(an * 2 + now * 0.1f), Mth.sin(an) * r, 0.035f + 0.06f * q * beat, i % 3 == 0 ? LAVA_HOT : i % 3 == 1 ? LAVA : LAVA_DIM);
        }
    }

    private static void burns(ClientLevel level, Brand b, int t) {
        var e = level.getEntity(b.id);
        if (e == null) return;
        float q = t / (float) b.lasts;
        for (int i = 0; i < 1 + 3 * q; i++) Voxels.loose(e.position().add(R.nextGaussian() * 0.3, e.getBbHeight() * 0.7, R.nextGaussian() * 0.3), new Vec3(0, 0.05 + 0.08 * q, 0), 0.03f + 0.05f * R.nextFloat(), pick(Element.FIRE), 0x3A0A06, 10, 0, null);
        // (Quicker and quicker.)
        int every = Math.max(2, Math.round(9 * (1 - q)));
        if (t % every == 0) sound(level, e.position(), "ember_burst", 0.3f + 0.5f * q, 1.3f + 0.7f * q);
    }

    // ---------------------------------------------------------------- what one of them is in the middle of

    /** It was there, and is here: what it does to everything between. */
    static void slipped(Disaster e, Level level, Phasing it, Vec3 from, Vec3 to) {
        Element el = e.element();
        double far = from.distanceTo(to);
        int n = (int) Math.min(150, 9 * far);
        for (int i = 0; i < n && it.along(0) != null; i++) {
            double q = (i + R.nextDouble()) / n;
            Vec3 p = it.along(q), d = it.along(Math.min(1, q + 0.03)).subtract(it.along(Math.max(0, q - 0.03)));
            d = d.lengthSqr() < 1e-8 ? it.way() : d.normalize();
            Vec3 s = new Vec3(-d.z, 0, d.x);
            int late = (int) (q * 2);
            switch (el) {
                // What he went on; and it goes on burning there.
                case FIRE -> {
                    for (int m = -1; m <= 1; m += 2) Voxels.loose(p.add(s.scale(0.18 * m)).add(0, 0.08, 0), d.scale(-0.05).add(some(0.02)).add(0, 0.03 + 0.07 * R.nextDouble(), 0), 0.07f + 0.09f * R.nextFloat(), i % 3 == 0 ? 0xFFFBE0 : pick(el), cold(el), 12 + R.nextInt(14), -0.002f, null, late);
                }
                case WOOD -> {
                    double w = Math.sin(q * far * 1.3) * 0.35;
                    Voxels.chip(p.add(s.scale(w)).add(0, 0.12, 0), d.scale(0.06).add(0, 0.10 + 0.08 * R.nextDouble(), 0), 0.07f + 0.08f * R.nextFloat(), i % 4 == 0 ? MOSS : pick(el), 26 + R.nextInt(18), late);
                    if (i % 4 == 0) Voxels.loose(p.add(some(0.4)).add(0, 1.3, 0), d.scale(0.05).add(some(0.02)), 0.04f, PETALS[R.nextInt(5)], 0xFFF6DC, 40, 0.002f, null, late);
                }
                // A ribbon of it, wound round where he was.
                case WATER -> {
                    double an = q * far * 2.2 + (i % 2) * Math.PI;
                    Voxels.loose(p.add(s.scale(Math.cos(an) * 0.75)).add(0, 1.3 + Math.sin(an) * 0.75, 0), d.scale(0.12).add(s.scale(-Math.sin(an) * 0.03)).add(0, Math.cos(an) * 0.03, 0), 0.08f + 0.07f * R.nextFloat(), i % 3 == 0 ? FOAM : pick(el), cold(el), 11 + R.nextInt(9), 0.012f, null, late);
                }
            }
        }
        sound(level, from, "side_dash", 0.9f, el == Element.WOOD ? 0.7f : 1.1f);
        sound(level, to, of(el, "fire_jet", "root_burst", "water_spout"), 1f, 1.35f);
    }

    /** What comes off its hands while they are too fast to be seen. */
    static void swept(Disaster e, DisasterRenderer.Kind kind, Vec3 at, Vec3 right, Vec3 left) {
        for (Vec3 h : new Vec3[] {right, left}) for (int i = 0; i < 3; i++)
            Voxels.loose(at.add(h).add(some(0.10)), some(0.03), 0.035f + 0.05f * R.nextFloat(), pick(e.element()), cold(e.element()), 6 + R.nextInt(5), 0.004f, null);
    }

    /** With {@code ps} where it stands. */
    static void about(SubmitNodeCollector c, PoseStack ps, DisasterRenderer.State s) {
        float t = s.into;
        Act act = s.act;
        boolean has = switch (act) {
            case FLAME, RIDE, WARD, PILLAR, PYRE, PRESS -> true;
            case CANNON -> t < act.lands + 4 || s.beam > 0;
            case EVOLVE -> t < act.lands;
            default -> false;
        };
        if (!has) return;
        Cubes.draw(c, ps, pen -> {
            switch (act) {
                case FLAME -> {
                    if (t > act.lands && t < Disaster.FLAMED + 3) pours(pen, s.right, s.aim.add(0, -0.13, 0).normalize(), (float) Math.min(Disaster.FLAME_FAR, 1 + (t - act.lands) * 1.6f) * Mth.clamp((Disaster.FLAMED + 3 - t) / 3, 0, 1), 0.10f, 2.1f, t, s.id);
                }
                case RIDE -> crest(pen, s, t);
                case WARD -> shell(pen, s, t);
                case PILLAR -> walls(pen, s, t);
                case CANNON -> {
                    bud(pen, s, t);
                    if (s.beam > 0) bloom(pen, s.left.add(s.aim.scale(0.4)), s.aim, s.beam, t, s.id);
                }
                case PYRE -> {
                    if (t < act.lands) ball(pen, s, t / act.lands, t);
                    if (s.beam > 0) blaze(pen, s.right.add(s.left).scale(0.5).add(s.aim.scale(0.25)), s.aim, s.beam, t, s.id);
                }
                case PRESS -> {
                    if (s.beam <= 0) return;
                    if (s.kind == DisasterRenderer.Kind.JOGO) blaze(pen, s.right.add(s.left).scale(0.5).add(s.aim.scale(0.25)), s.aim, s.beam, t, s.id);
                    else bloom(pen, s.left.add(s.aim.scale(0.4)), s.aim, s.beam, t, s.id);
                }
                default -> drop(pen, s, t);
            }
        });
    }

    /** A whole wood of them, each as thick as it is, rolling over one another; and it stands on the top of that. */
    private static void crest(Cubes.Pen pen, DisasterRenderer.State s, float t) {
        float up = (float) -s.under.y, yaw = s.yaw * Mth.DEG_TO_RAD, fx = -Mth.sin(yaw), fz = Mth.cos(yaw), sx = -fz, sz = fx, big = Mth.clamp(up / 2.3f, 0.5f, 2.4f);
        if (up < 0.15f) return;
        for (int w = 0; w < 13; w++) {
            float off = (w - 6) * 0.30f * big, seed = w * 1.9f, lie = Cubes.hash(w, 107), tall = 1 - 0.30f * Math.abs(w - 6) / 6f - (w % 2 == 0 ? 0 : 0.14f);
            // Each goes up behind it, over under its feet, and down before it; and all of that keeps turning.
            for (int i = 0; i < 34; i++) {
                float k = i / 33f, run = Mth.lerp(k, -3.6f - lie, 1.9f + 0.5f * lie) * big, arch = Mth.sin((float) Math.pow(k, 0.75) * Mth.PI), h = -up + up * 0.97f * arch * tall - 0.16f * big;
                float wob = Mth.sin(k * 8 - t * 0.8f + seed) * 0.20f * big, thick = (0.19f - 0.07f * Math.abs(k - 0.55f)) * (0.6f + 0.6f * big) * (0.8f + 0.5f * lie);
                int v = Mth.floor(i - t * 1.4f);
                float tone = Cubes.hash(v * 7 + w, 102), x = fx * run + sx * (off + wob), z = fz * run + sz * (off + wob), y = h + 0.10f * big * Mth.cos(k * 9 - t + seed);
                pen.cube(x, y, z, thick, Cubes.hash(v * 7 + w, 101) < 0.16f ? MOSS : tone < 0.45f ? BARK : tone < 0.62f ? BARK_PALE : BARK_DARK);
                // (In leaf, and in flower.)
                if (Math.floorMod(v, 6) == 0) leaf(pen, x, y + thick, z, seed + v, 0.16f * big, Math.floorMod(v, 18) == 0);
            }
            // Their ends reach out before it, and they know where you are.
            for (int j = 0; j < 9; j++) {
                float q = j / 8f, r = (1.7f + 1.5f * q) * big;
                pen.cube(fx * r + sx * off * (1.15f + 0.3f * q), -up * (0.75f - 0.45f * lie) + big * 0.9f * q * Mth.sin(t * 0.45f + seed), fz * r + sz * off * (1.15f + 0.3f * q), 0.16f * big * (1 - 0.85f * q), j > 5 ? BARK_PALE : j % 2 == 0 ? BARK : BARK_DARK);
            }
        }
        // And what they turn over as they go.
        for (int i = 0; i < 30; i++) {
            float v = Cubes.hash(i + Mth.floor(t * 0.7f) * 31, 108), a = (Cubes.hash(i, 109) - 0.5f) * 4.6f * big, r = (1.6f + 1.2f * v) * big;
            pen.cube(fx * r + sx * a, -up + 0.25f + 0.9f * v, fz * r + sz * a, 0.13f + 0.16f * v, i % 3 == 0 ? 0x6A6460 : i % 3 == 1 ? 0x54402C : BARK_DARK);
        }
    }

    /** Two leaves, or a flower. */
    private static void leaf(Cubes.Pen pen, float x, float y, float z, float turn, float h, boolean flower) {
        float c = Mth.cos(turn), s = Mth.sin(turn);
        if (!flower) {
            for (int m = -1; m <= 1; m += 2) for (int i = 1; i <= 2; i++) pen.cube(x + c * h * 0.9f * i * m, y + h * 0.25f * i, z + s * h * 0.9f * i * m, h * (0.62f - 0.16f * i), i == 1 ? MOSS : 0x8CCB5C);
            return;
        }
        int rgb = PETALS[Math.floorMod((int) (turn * 3), 5)];
        for (int i = 0; i < 5; i++) pen.cube(x + Mth.cos(turn + i * 1.257f) * h, y + h * 0.3f, z + Mth.sin(turn + i * 1.257f) * h, h * 0.52f, rgb);
        pen.cube(x, y + h * 0.5f, z, h * 0.42f, 0xFFD75E);
    }

    // ---------------------------------------------------------------- what it is called a disaster for

    /** Between his hands: first a spark, and then it is as large as his head, and everything that will burn goes to it. */
    private static void ball(Cubes.Pen pen, DisasterRenderer.State s, float q, float t) {
        if (q < 0.08f) return;
        Vec3 m = s.right.add(s.left).scale(0.5).add(s.aim.scale(0.15));
        float r = 0.10f + 0.52f * q * q * (1 + 0.10f * Mth.sin(t * 2.3f) * q), x = (float) m.x, y = (float) m.y, z = (float) m.z;
        int n = 30 + Math.round(60 * q);
        for (int i = 0; i < n; i++) {
            float w = 1 - 2 * (i + 0.5f) / n, rr = Mth.sqrt(1 - w * w), an = i * 2.39996f + t * 0.35f, v = Cubes.hash(i + Mth.floor(t) * 3, 120);
            pen.cube(x + Mth.cos(an) * rr * r, y + w * r, z + Mth.sin(an) * rr * r, 0.05f + 0.10f * q * (0.6f + 0.6f * v), v < 0.35f ? 0xFFFBE0 : v < 0.7f ? LAVA_HOT : LAVA);
        }
        for (int i = 0; i < 46; i++) {
            // (Round and in, from as far off as his feet.)
            float v = Cubes.hash(i, 121), in = 1 - ((t * (0.035f + 0.03f * v) + v * 7) % 1), an = i * 2.4f + in * 4, far = r + 2.6f * in * q;
            pen.cube(x + Mth.cos(an) * far, y + (v - 0.6f) * 2.2f * in, z + Mth.sin(an) * far, (0.03f + 0.07f * (1 - in)) * (0.4f + q), in < 0.3f ? 0xFFFBE0 : in < 0.6f ? LAVA_HOT : LAVA);
        }
        boolean set = t > s.act.lands - 7;
        for (int i = 0; i < 46; i++) {
            float on = 1.5f + i * 0.85f, w = set ? 0.12f : 0.5f * (1.3f - q), an = on * 0.7f + t * 0.4f;
            pen.cube(x + (float) s.aim.x * on + Mth.cos(an) * w, y + (float) s.aim.y * on, z + (float) s.aim.z * on + Mth.sin(an) * w, 0.03f + 0.025f * q, set ? 0xFFFBE0 : LAVA);
        }
    }

    /**
     * All the fire he has. Nothing about it is straight: a white-hot throat that jumps about, three ropes of lava wound round it, and out of
     * those roll great clots of fire that swell, go red, and go to smoke, the further the larger; and where it meets something it piles up.
     */
    private static void blaze(Cubes.Pen pen, Vec3 from, Vec3 d, float far, float t, int seed) {
        Body b = body(pen, from, d, 1);
        float step = 0.32f;
        for (float q = 0; q < far; q += step) {
            float open = 0.34f + Math.min(1.25f, q * 0.11f), jump = 0.16f * Math.min(1, q * 0.2f), jy = jump * Mth.sin(q * 0.8f - t * 1.9f), jz = jump * Mth.cos(q * 0.63f - t * 1.6f);
            int row = Mth.floor((q - t * 1.9f) / step);
            for (int i = 0; i < 5; i++) {
                float an = i * 1.257f + row * 0.8f, v = Cubes.hash(row * 5 + i, seed + 1);
                b.cube(q, jy + Mth.cos(an) * open * 0.36f, jz + Mth.sin(an) * open * 0.36f, 0.11f + 0.10f * open * (0.7f + 0.5f * v), v < 0.2f ? 0xFFD05A : 0xFFFBE0);
            }
            for (int w = 0; w < 5; w++) {
                float an = w * 1.257f + q * 0.62f - t * 1.15f, rr = open * (0.84f + 0.20f * Mth.sin(q * 1.1f - t * 1.3f + w * 2)), v = Cubes.hash(row * 5 + w, seed);
                b.cube(q, jy + Mth.cos(an) * rr, jz + Mth.sin(an) * rr, 0.11f + 0.09f * open * (0.6f + 0.7f * v), v < 0.14f ? 0xFFD05A : v < 0.48f ? 0xFF9A2E : LAVA);
            }
        }
        // Tongues off it: each leans back along it, up, and in, until there is nothing left of its end.
        float lasts = far / 1.35f;
        int n = Math.round(Math.min(230, 30 + far * 5));
        for (int i = 0; i < n; i++) {
            float v = Cubes.hash(i, seed + 2), age = (t * 1.35f / far + i / (float) n * 7.3f) % 1, q = age * far, an = i * 2.4f + age * lasts * 0.16f * (i % 2 == 0 ? 1 : -1);
            float rr = 0.30f + Math.min(1.5f, q * 0.13f), h = (0.11f + Math.min(0.15f, q * 0.012f)) * (0.7f + 0.6f * v), lick = (0.7f + 1.1f * v) * Math.min(1, 0.3f + q * 0.1f), burns = v * 0.7f + age * 0.9f;
            for (int k = 0; k < 5; k++) {
                float e = k / 4f, r = rr + lick * e * (1 - 0.35f * e), w = an + 0.35f * e * Mth.sin(t * 0.9f + i);
                int rgb = e < 0.2f ? q < 5 ? 0xFFD05A : 0xFF9A2E : e < 0.5f ? LAVA : e < 0.8f ? 0xE0480E : burns < 0.8f ? LAVA_DIM : 0x4A1A12;
                b.cube(q - lick * 1.5f * e * e, Mth.cos(w) * r + 0.5f * e * e * lick, Mth.sin(w) * r, h * (1.15f - 0.9f * e), rgb);
            }
        }
        // And what has burnt: it rolls up off the far half of it, black.
        for (int i = 0; i < 46; i++) {
            float v = Cubes.hash(i, seed + 5), age = (t * (0.03f + 0.02f * v) + v * 11) % 1, q = far * (0.25f + 0.75f * Cubes.hash(i, seed + 6)) + age * 3, an = i * 2.4f;
            b.cube(q, 1.0f + 3.4f * age + 0.4f * Mth.cos(an), (1.0f + age) * Mth.sin(an), (0.10f + 0.24f * Mth.sin(age * Mth.PI)) * (0.6f + 0.6f * v), age < 0.18f ? LAVA_DIM : age < 0.55f ? 0x2E2523 : 0x5A504C);
        }
        // Where it has to stop: it goes out to all sides, and back.
        for (int i = 0; i < 130; i++) {
            float an = i * 2.4f, v = Cubes.hash(i, seed + 3), age = (t * 0.11f + v * 5) % 1, rr = (0.5f + 3.6f * age) * (0.6f + 0.7f * v);
            b.cube(far - 1.9f * age * age, Mth.cos(an) * rr, Mth.sin(an) * rr, (0.25f - 0.16f * age) * (0.7f + 0.5f * v), age < 0.25f ? 0xFFFBE0 : age < 0.5f ? LAVA_HOT : age < 0.8f ? LAVA : LAVA_DIM);
        }
        // What blows back at him past his hands.
        for (int i = 0; i < 22; i++) {
            float an = i * 0.3927f + t * 0.9f, age = (t * 0.17f + Cubes.hash(i, seed + 4)) % 1;
            b.cube(0.5f - 1.9f * age, Mth.cos(an) * (0.4f + 1.1f * age), Mth.sin(an) * (0.4f + 1.1f * age), 0.09f * (1 - age), age < 0.4f ? LAVA_HOT : LAVA);
        }
    }

    /** What was in that flower, and goes on coming: light, in petals; roots that run along the outside of it; and it flowers all the way. */
    private static void bloom(Cubes.Pen pen, Vec3 from, Vec3 d, float far, float t, int seed) {
        Body b = body(pen, from, d, 1);
        for (float q = 0; q < far; q += 0.34f) {
            // Light, and nothing in it: white, and at the edge as warm as the sun is through a leaf; it goes along it in beats.
            float beat = Mth.sin(q * 0.55f - t * 1.5f), open = Math.min(0.95f, 0.22f + q * 0.26f) * (1 + 0.14f * beat);
            int n = Math.max(5, Math.round(open * 11));
            for (int i = 0; i < n; i++) {
                float an = Mth.TWO_PI * i / n + q * 0.4f;
                b.cube(q, Mth.cos(an) * open, Mth.sin(an) * open, 0.17f, beat > 0.55f ? 0xFFFFFF : beat > -0.3f ? 0xFFFBE4 : 0xFFEFB4);
            }
        }
        // Three roots that have grown the length of it, and go on turning; they are in leaf.
        for (int w = 0; w < 3; w++) for (float q = 0.3f; q < far; q += 0.20f) {
            float an = w * 2.094f + q * 0.42f - t * 0.16f, rr = 1.42f * Math.min(1, 0.25f + q * 0.25f) * (1 + 0.13f * Mth.sin(q * 0.5f - t * 0.3f + w * 2)), y = Mth.cos(an) * rr, z = Mth.sin(an) * rr;
            int k = Math.round(q / 0.20f);
            b.cube(q, y, z, 0.20f - 0.05f * Mth.sin(q * 1.3f + w), k % 9 < 2 ? BARK_PALE : k % 9 < 6 ? BARK : BARK_DARK);
            if (k % 11 == 0) for (int l = 1; l < 4; l++) b.cube(q + 0.12f * l, y * (1 + 0.13f * l), z * (1 + 0.13f * l), 0.15f - 0.025f * l, l == 1 ? 0x5E8A3A : MOSS);
        }
        for (int f = 0; f < far / 5; f++) {
            float q = (f * 5 + t * 1.1f) % far, age = (t * 0.045f + f * 0.37f) % 1, r = 1.2f + 1.9f * age, h = 0.19f * (1 - age);
            for (int p = 0; p < 6; p++) for (int i = 0; i < 4; i++) for (int m = -1; m <= 1; m++) {
                float an = p * 1.047f + f * 0.4f + m * 0.16f * Mth.sin(i * 0.9f + 0.4f);
                b.cube(q - 0.1f * i, Mth.cos(an) * r * (0.6f + 0.16f * i), Mth.sin(an) * r * (0.6f + 0.16f * i), h, i == 0 ? 0xFFE27A : PETALS[f % 5]);
            }
        }
        for (int i = 0; i < 60; i++) {
            float an = i * 2.4f, v = Cubes.hash(i, seed + 3), age = (t * 0.09f + v * 5) % 1, rr = (0.5f + 3.0f * age) * (0.7f + 0.6f * v);
            b.cube(far - 1.4f * age * age, Mth.cos(an) * rr, Mth.sin(an) * rr, (0.30f - 0.18f * age) * (0.7f + 0.5f * v), age < 0.3f ? 0xFFFFF4 : PETALS[i % 5]);
        }
    }

    /** What that does to everything near it, once a tick. */
    static void poured(Disaster e, Level level, DisasterRenderer.Kind kind, Vec3 at, Vec3 hands, Vec3 d, float far, int t) {
        boolean fire = kind == DisasterRenderer.Kind.JOGO;
        if (t == 1) {
            sound(level, at.add(hands), fire ? "fire_jet" : "flower_cannon", 3.6f, fire ? 0.55f : 1);
            if (fire) sound(level, at.add(hands), "meteor_land", 1.8f, 1.3f);
            ClientFx.distanceShake(at, 50, 1.7f);
        }
        if (t % 22 == 2) sound(level, at.add(d.scale(far * 0.4)), fire ? "fire_stream" : "root_run", 3f, fire ? 0.75f : 0.6f);
        if (t % 4 == 0) {
            ClientFx.distanceShake(at, 20, 0.5f);
            ClientFx.distanceShake(at.add(d.scale(far)), 16, 0.5f);
        }
        for (int i = 0; i < 9; i++) {
            Vec3 p = at.add(hands).add(d.scale(far * R.nextDouble())).add(some(0.8));
            if (fire) Voxels.loose(p, d.scale(0.25).add(some(0.05)).add(0, 0.10 * R.nextDouble(), 0), 0.07f + 0.12f * R.nextFloat(), i % 4 == 0 ? 0x4A3E3A : pick(Element.FIRE), i % 4 == 0 ? 0x8A827C : 0x3A0A06, 14 + R.nextInt(16), -0.004f, null);
            else Voxels.loose(p, d.scale(0.14).add(some(0.05)), 0.05f + 0.07f * R.nextFloat(), i % 3 == 0 ? MOSS : PETALS[R.nextInt(5)], 0xFFF6DC, 26 + R.nextInt(26), 0.004f, null);
        }
        Vec3 end = at.add(hands).add(d.scale(far));
        for (int i = 0; i < 4; i++) Voxels.chip(end, some(0.2).subtract(d.scale(0.25)).add(0, 0.2, 0), 0.08f + 0.14f * R.nextFloat(), i % 2 == 0 ? 0x6E6E76 : fire ? ROCK_DARK : pick(Element.WOOD), 50);
        // It has shoved him back: his heels plough it up.
        boolean slides = e.act() != Act.PRESS && t < 16;
        Vec3 back = new Vec3(-d.x, 0, -d.z).normalize(), side = new Vec3(-back.z, 0, back.x);
        for (int i = 0; i < (slides ? 10 : 2); i++) Voxels.chip(at.add(side.scale((i % 2 == 0 ? 0.35 : -0.35) + 0.1 * R.nextGaussian())).add(back.scale(0.35)).add(0, 0.08, 0), back.scale(slides ? 0.22 : 0.10).add(some(0.05)).add(0, 0.10 + 0.08 * R.nextDouble(), 0), 0.05f + 0.07f * R.nextFloat(), i % 3 == 0 ? 0x54402C : 0x6A6460, 34 + R.nextInt(20));
    }

    /** Where there was a floor there is a mountain, and it is open at the top. */
    private static void mount(Cubes.Pen pen, Going g, float a) {
        float t = a - g.kind.wait, q = Mth.clamp(a / g.kind.wait, 0, 1), grown = t < 0 ? 0.13f * q * q * (1 + 0.15f * Mth.sin(a * 2.2f)) : Math.min(1, 0.13f + 0.87f * (1 - (1 - Mth.clamp(t / 7, 0, 1)) * (1 - Mth.clamp(t / 7, 0, 1))) * (1 + 0.06f * Mth.sin(Mth.clamp(t / 12, 0, 1) * 9)));
        grown *= 1 - Mth.clamp((t - g.lasts) / 14, 0, 1);
        if (t < 0) {
            mark(pen, g, q);
            // It opens from the middle.
            for (int c = 0; c < 9; c++) {
                float an = c * 0.698f + g.hash(c, 130);
                for (float r = 0.3f; r < g.size * Math.min(1, q * 1.5f); r += 0.34f) {
                    an += (g.hash(c * 40 + (int) (r * 3), 131) - 0.5f) * 0.28f;
                    pen.cube(Mth.cos(an) * r, 0.05f + 0.05f * q, Mth.sin(an) * r, 0.07f + 0.10f * q * (1 - r / g.size), g.hash((int) (r * 3) + c + Mth.floor(a * 0.4f), 132) < 0.5f ? LAVA_HOT : LAVA);
                }
            }
        }
        if (grown < 0.01f) return;
        float high = g.size * (float) Hazard.MOUNT_HIGH * grown, step = 0.60f, open = g.size * 0.17f;
        int rings = Math.round(g.size / step);
        for (int j = 0; j <= rings; j++) {
            float r = g.size - j * step;
            if (r < open) break;
            float k = (g.size - r) / g.size, y = high * (float) Math.pow(k, 1.18) * 1.08f;
            int n = Math.round(Mth.TWO_PI * r / 0.66f);
            for (int i = 0; i < n; i++) {
                float an = Mth.TWO_PI * (i + 0.5f * (j & 1)) / n, v = g.hash(j * 60 + i, 133), ridge = Mth.sin(an * 7 + g.seed) * 0.5f + Mth.sin(an * 13 + j * 0.35f) * 0.3f;
                // Down between its ridges it runs.
                float run = Math.abs(Mth.sin(an * 2.5f + 0.5f * Mth.sin(j * 0.6f + g.seed)));
                boolean lava = run < 0.10f + 0.10f * k;
                int rgb = lava ? g.hash(i + Mth.floor(j + t * 0.35f) * 17, 134) < 0.45f ? LAVA_HOT : LAVA : v < 0.06f ? LAVA_DIM : v < 0.5f ? ROCK : ROCK_DARK;
                float rr = r + ridge * 0.4f * (1 - k) + (lava ? -0.14f : 0);
                pen.cube(Mth.cos(an) * rr, y + 0.14f * v, Mth.sin(an) * rr, 0.37f + 0.05f * v, rgb);
            }
        }
        float top = high * 0.9f;
        for (int i = 0; i < 26; i++) {
            float v = g.hash(i, 135), an = i * 2.4f, r = open * 1.1f * Mth.sqrt(v);
            pen.cube(Mth.cos(an) * r, top - 0.1f + 0.2f * Mth.sin(a * 0.4f + i), Mth.sin(an) * r, 0.30f, g.hash(i + Mth.floor(a * 0.5f), 136) < 0.5f ? 0xFFFBE0 : LAVA_HOT);
        }
        if (t < 2 || t > g.lasts) return;
        // A fountain of it, standing in its mouth.
        for (int i = 0; i < 70; i++) {
            float v = g.hash(i, 137), age = (t * (0.035f + 0.02f * v) + v * 9) % 1, an = i * 2.4f, out = age * (0.8f + 2.6f * g.hash(i, 138)), y = top + (4.2f + 4 * v) * 4 * age * (1 - age) * 0.9f - 1.8f * age;
            pen.cube(Mth.cos(an) * out, y, Mth.sin(an) * out, 0.24f * (1 - 0.6f * age), age < 0.25f ? 0xFFFBE0 : age < 0.6f ? LAVA_HOT : age < 0.85f ? LAVA : LAVA_DIM);
        }
    }

    private static void bomb(Cubes.Pen pen, Going g, float a) {
        float k = Mth.clamp(a / Hazard.BOMB_FOR, 0, 1), t = a * 0.3f, ct = Mth.cos(t), st = Mth.sin(t);
        Vec3 p = Hazard.lobs(Vec3.ZERO, g.way, k);
        for (int i = 0; i < 40; i++) {
            float y = 1 - 2 * (i + 0.5f) / 40, r = Mth.sqrt(1 - y * y), an = i * 2.39996f, x = Mth.cos(an) * r, z = Mth.sin(an) * r, v = g.hash(i, 140);
            pen.cube((float) p.x + (x * ct - y * st) * 0.5f, (float) p.y + (x * st + y * ct) * 0.5f, (float) p.z + z * 0.5f, 0.17f, v < 0.3f ? LAVA_HOT : v < 0.5f ? LAVA : v < 0.8f ? ROCK : ROCK_DARK);
        }
        for (int i = 1; i < 9; i++) {
            float b = k - i * 0.022f;
            if (b < 0) break;
            Vec3 w = Hazard.lobs(Vec3.ZERO, g.way, b);
            pen.cube((float) w.x, (float) w.y, (float) w.z, 0.36f * (1 - i / 9f), i < 3 ? LAVA_HOT : i < 6 ? LAVA : LAVA_DIM);
        }
        // (That is where.)
        float gx = (float) g.way.x, gy = (float) g.way.y + 0.06f, gz = (float) g.way.z, r = g.size * (1.25f - 0.25f * k);
        for (int i = 0; i < 26; i++) {
            float an = Mth.TWO_PI * i / 26 + a * 0.05f;
            pen.cube(gx + Mth.cos(an) * r, gy, gz + Mth.sin(an) * r, 0.05f + 0.05f * k, i % 2 == 0 ? LAVA_HOT : LAVA);
        }
    }

    /** One of them: a trunk of several that have grown round one another, in leaf, with a flower here and there; it narrows, and its end is a claw. */
    private static void vine(Cubes.Pen pen, Going g, float a, float off) {
        float t = a - g.kind.wait, far = (float) g.way.length();
        if (t < 0) {
            float q = a / g.kind.wait;
            // The blocks it is under lift, and part.
            for (int i = 0; i < 16; i++) {
                float an = i * 2.4f, v = g.hash(i, 150), r = g.size * 1.3f * Mth.sqrt(v);
                pen.cube(Mth.cos(an) * r, 0.5f * q * q * (1 - r / (g.size * 1.5f)), Mth.sin(an) * r, 0.16f + 0.12f * v, v < 0.3f ? MOSS : v < 0.65f ? BARK : 0x54402C);
            }
            // And where it means to come down.
            float gx = (float) g.way.x, gy = (float) g.way.y + 0.06f, gz = (float) g.way.z, r = g.size * 2.1f;
            int n = Math.round(r * 11);
            for (int i = 0; i < n; i++) {
                float an = Mth.TWO_PI * i / n + a * 0.06f, h = i % 2 == 0 ? 0.08f : 0.05f;
                pen.cube(gx + Mth.cos(an) * r * (1.4f - 0.4f * q), gy, gz + Mth.sin(an) * r * (1.4f - 0.4f * q), h, i % 2 == 0 ? 0xF0E0A8 : 0x9CDC68);
            }
            return;
        }
        float back = Mth.clamp((t - g.lasts - 30) / 22, 0, 1), reach = (float) Hazard.reaches(t) * (1 - back * back), step = off > 34 ? 0.54f : 0.38f, whole = (4 + far * 0.55f) * 1.7f + far * 0.5f;
        int parts = Math.round(whole * reach / step);
        Vec3 was = Hazard.vine(Vec3.ZERO, g.way, g.id, 0);
        for (int i = 0; i <= parts; i++) {
            float k = i * step / whole;
            if (k > reach) break;
            Vec3 p = Hazard.vine(Vec3.ZERO, g.way, g.id, k), f = Hazard.vine(Vec3.ZERO, g.way, g.id, k + 0.01).subtract(p).normalize();
            Body b = body(pen, p, f, 1);
            // (Its end thins out wherever it has got to.)
            float end = Mth.clamp((reach - k) * whole / 3.2f, 0.12f, 1), th = g.size * (1 - 0.42f * k) * end, sway = back > 0 ? 0 : 0.05f * Mth.sin(a * 0.8f + i * 0.4f);
            for (int w = 0; w < 6; w++) {
                // (Three thick and three thin, and they go round one another.)
                float an = w * 1.047f + i * 0.17f, v = g.hash(i * 7 + w, 151), rr = th * (w % 2 == 0 ? 0.56f : 0.74f);
                b.cube(sway, Mth.cos(an) * rr, Mth.sin(an) * rr, th * (w % 2 == 0 ? 0.36f + 0.07f * v : 0.20f + 0.05f * v), v < 0.10f ? MOSS : w == 1 ? BARK_PALE : w % 2 == 0 ? v < 0.6f ? BARK : 0x4A3220 : BARK_DARK);
            }
            float an = -i * 0.55f;
            b.cube(0, Mth.cos(an) * th * 1.0f, Mth.sin(an) * th * 1.0f, th * 0.13f + 0.03f, 0x5E8A3A);
            if (i % 4 == 1) {
                float w = g.hash(i, 152) * 6;
                leaf(pen, (float) p.x + Mth.cos(w) * th * 0.9f, (float) p.y + th * 0.75f, (float) p.z + Mth.sin(w) * th * 0.9f, w, 0.30f * Math.min(1, t / 8) * end, i % 12 == 1);
            } else if (i % 4 == 3) for (int j = 0; j < 3; j++) b.cube(0.12f * j, Mth.cos(an * 2) * th * (1 + 0.25f * j), Mth.sin(an * 2) * th * (1 + 0.25f * j), th * (0.20f - 0.05f * j), 0xE0CFA0);
            was = p;
        }
        // Three claws of it, open until it is there.
        if (back <= 0) {
            Vec3 f = Hazard.vine(Vec3.ZERO, g.way, g.id, Math.min(1, reach + 0.01)).subtract(Hazard.vine(Vec3.ZERO, g.way, g.id, reach - 0.01)).normalize();
            Body b = body(pen, was, f, 1);
            for (int w = 0; w < 3; w++) for (int j = 0; j < 6; j++) {
                float an = w * 2.094f + 0.5f, out = g.size * (0.15f + 0.9f * Mth.sin(j * 0.5f));
                b.cube(j * 0.26f * g.size, Mth.cos(an) * out, Mth.sin(an) * out, g.size * (0.21f - 0.03f * j), j > 3 ? 0xE8D8B0 : j % 2 == 0 ? BARK : BARK_PALE);
            }
        }
        // What it has pushed up round it.
        for (int i = 0; i < 18; i++) {
            float an = i * 0.349f, v = g.hash(i, 153), r = g.size * (1.15f + 0.45f * v);
            pen.cube(Mth.cos(an) * r, 0.10f + 0.3f * v * (1 - back), Mth.sin(an) * r, 0.24f + 0.16f * v, v < 0.35f ? 0x6A6460 : v < 0.7f ? 0x54402C : MOSS);
        }
    }

    /** All round you they come up, and over, and across one another; and then they pull. */
    private static void cage(Cubes.Pen pen, Going g, float a) {
        float t = a - g.kind.wait, grow = Mth.clamp(a / 30, 0, 1), pull = Mth.clamp(1 + t / 13, 0, 1), over = Mth.clamp((t - g.lasts) / 14, 0, 1), shut = Mth.lerp(pull * pull * pull, 1, 0.31f);
        float R0 = g.size * shut, H = g.size * 1.35f * Mth.lerp(pull * pull * pull, 1, 0.52f), shake = pull > 0 && t < 0 ? 0.07f : 0;
        if (t < 0) mark(pen, g, Mth.clamp(a / g.kind.wait, 0, 1));
        for (int s = 0; s < 20; s++) {
            float way = s % 2 == 0 ? 1 : -1, a0 = s * 0.314f, late = Mth.clamp(grow * 1.35f - 0.35f * g.hash(s, 160), 0, 1);
            int n = 26;
            for (int i = 0; i < n * late * (1 - over); i++) {
                float k = i / (float) n, an = a0 + way * k * (0.7f + 1.3f * pull) + shake * Mth.sin(a * 2.7f + s), r = R0 * Mth.cos(k * 1.53f) + 0.12f * Mth.sin(k * 9 + s), y = H * Mth.sin(k * 1.53f), v = g.hash(s * 40 + i, 161), h = (0.34f - 0.13f * k) * Mth.lerp(pull, 1, 0.95f) * (s % 4 == 0 ? 1.3f : 1);
                float x = Mth.cos(an) * r, z = Mth.sin(an) * r;
                pen.cube(x, y, z, h, v < 0.16f ? MOSS : v < 0.32f ? BARK_PALE : v < 0.68f ? BARK : BARK_DARK);
                // (Thorns, and all of them on the inside.)
                if (i % 4 == 2) for (int j = 1; j <= 2; j++) pen.cube(x * (1 - 0.06f * j), y * (1 - 0.05f * j), z * (1 - 0.06f * j), h * (0.55f - 0.15f * j), 0xE8D8B0);
                if (i % 7 == 5) leaf(pen, x * 1.06f, y + h, z * 1.06f, an, 0.24f, s % 5 == 0);
            }
        }
        // Bands, drawing in.
        if (grow >= 1 && over <= 0) for (int j = 1; j <= 3; j++) {
            float k = j * 0.24f, r = R0 * Mth.cos(k * 1.53f) * 1.03f, y = H * Mth.sin(k * 1.53f), in = Mth.clamp((a - 24 - j * 3) / 9, 0, 1);
            int n = Math.round(Mth.TWO_PI * r / 0.42f);
            for (int i = 0; i < n * in; i++) pen.cube(Mth.cos(i * Mth.TWO_PI / n + j) * r, y + 0.14f * Mth.sin(i * 0.9f), Mth.sin(i * Mth.TWO_PI / n + j) * r, 0.23f, i % 5 == 0 ? MOSS : i % 2 == 0 ? BARK : BARK_PALE);
        }
    }

    /** As high as a house. It hollows, it hangs over, there is something in it; and there is the one place where it is low. */
    private static void tide(Cubes.Pen pen, Going g, float a) {
        float t = a - g.kind.wait, m = Mth.clamp(t, 0, g.lasts) * (float) Hazard.TIDE_FAST, up = Mth.clamp(a / g.kind.wait, 0, 1), over = Mth.clamp((t - g.lasts) / 14, 0, 1), step = 0.62f;
        up = up * up * (3 - 2 * up) * (1 - over * over);
        float dx = (float) g.dir.x, dz = (float) g.dir.z, sx = (float) g.side.x, sz = (float) g.side.z, y0 = g.floor(m), lean = Mth.clamp((t + 12) / 20, 0.15f, 1);
        int w = Math.round(g.size / step);
        for (int i = -w; i <= w; i++) {
            float off = i * step, whole = (float) Hazard.tide(g.id, g.size, off), tall = whole * up * (0.96f + 0.05f * Mth.sin(i * 0.55f + a * 0.28f) + 0.03f * Mth.sin(i * 1.3f - a * 0.4f));
            int rows = Math.max(1, Math.round(tall / step));
            for (int j = 0; j <= rows; j++) {
                float q = j / (float) rows, v = g.hash(i * 19 + Mth.floor(j - a * 0.75f), 60), full = whole / (float) Hazard.TIDE_HIGH;
                float f = m + full * (-2.3f * Mth.sin(q * 2.5f) + 4.4f * lean * q * q * q);
                boolean crest = q > 0.90f || rows < 3;
                // Streaks run up it; it is nearly black at its foot, and the light comes through it near the top.
                int rgb = crest ? v < 0.75f ? FOAM : 0xFFFFFF : Math.floorMod(i * 5 + Mth.floor(j * 0.5f - a * 0.35f), 11) == 0 ? SEA_PALE : q > 0.70f ? v < 0.5f ? SEA_PALE : SEA : q > 0.3f ? v < 0.75f ? SEA : SEA_DEEP : v < 0.3f ? SEA : SEA_DEEP;
                pen.cube(dx * f + sx * off, y0 + 0.1f + q * tall, dz * f + sz * off, 0.33f, rgb);
                // (Its back.)
                if (q < 0.93f && (i + j) % 2 == 0) {
                    float e = f - 1.1f - 2.6f * (1 - q) * full;
                    pen.cube(dx * e + sx * off, y0 + q * tall * 0.95f, dz * e + sz * off, 0.42f, v < 0.2f ? SEA : SEA_DEEP);
                }
                // Its top comes down off it in lumps.
                if (crest && rows > 6) for (int d = 1; d <= 3; d++) {
                    float fall = (a * 0.11f + g.hash(i * 3 + d, 170)) % 1;
                    pen.cube(dx * (f + 0.5f + 1.1f * fall) + sx * off, y0 + tall - fall * fall * tall * 0.45f, dz * (f + 0.5f + 1.1f * fall) + sz * off, 0.30f * (1 - 0.6f * fall), d == 1 ? 0xFFFFFF : FOAM);
                }
            }
            float v = g.hash(i + Mth.floor(a) * 31, 61);
            if (whole > 1) for (int j = 0; j < 2; j++) pen.cube(dx * (m + 0.8f + 0.9f * v + 0.6f * j) + sx * off, y0 + 0.15f + 0.5f * v * (1 - j), dz * (m + 0.8f + 0.9f * v + 0.6f * j) + sz * off, (0.30f - 0.1f * j) * up, j == 0 ? 0xFFFFFF : FOAM);
            // And the sea it is the front of.
            for (int j = 1; j <= 7; j++) {
                float b = m - 2.4f - 1.5f * j, h = (0.62f - 0.07f * j) * up;
                if (i % 2 != 0 && j > 2) continue;
                pen.cube(dx * b + sx * off, y0 + h * 0.5f + 0.12f * Mth.sin(i * 0.5f + j + a * 0.3f), dz * b + sz * off, Math.max(0.1f, h), g.hash(i * 7 + j + Mth.floor(a * 0.4f), 62) < 0.16f ? FOAM : j < 4 ? SEA : SEA_PALE);
            }
        }
        // Somebody lives in it.
        for (int i = 0; i < 12; i++) {
            float off = (g.hash(i, 171) * 2 - 1) * g.size * 0.8f, high = (float) Hazard.tide(g.id, g.size, off) * up;
            if (high < 4) continue;
            float y = high * (0.25f + 0.4f * g.hash(i, 172)) + 0.4f * Mth.sin(a * 0.15f + i), swim = Mth.sin(a * 0.07f + i * 2) * 1.4f, f = m + high / 11 * -1.35f;
            creature(pen, Element.WATER, g.seed + i * 13, new Vec3(dx * f + sx * (off + swim), y0 + y, dz * f + sz * (off + swim)), g.dir.add(g.side.scale(Mth.cos(a * 0.07f + i * 2) * 0.5f)).normalize(), a + i * 5, 1.5f);
        }
    }

    /** Every fish there is, and all of them going the same way round. */
    private static void storm(Cubes.Pen pen, Going g, float a) {
        float t = a - g.kind.wait, in = Mth.clamp(a / g.kind.wait, 0, 1), out = Mth.clamp((t - g.lasts) / 14, 0, 1);
        Vec3 m = Hazard.roams(Vec3.ZERO, g.way, Mth.clamp(t, 0, g.lasts));
        float mx = (float) m.x, my = (float) m.y, mz = (float) m.z;
        int n = Math.round(300 * in * (1 - out));
        for (int i = 0; i < n; i++) {
            float v = g.hash(i, 180), u = g.hash(i, 181), high = 8.5f * ((u + a * (0.004f + 0.004f * v)) % 1), r = g.size * (0.55f + 0.55f * v) * (0.72f + 0.055f * high) * (1 + 0.8f * (1 - in) + 1.6f * out), fast = 0.15f + 0.09f * (1 - v), an = i * 2.4f + a * fast;
            float x = mx + Mth.cos(an) * r, y = my + 0.4f + high + 0.25f * Mth.sin(a * 0.3f + i), z = mz + Mth.sin(an) * r, dx = -Mth.sin(an), dz = Mth.cos(an);
            if (i % 18 == 0) {
                creature(pen, Element.WATER, g.seed + i, new Vec3(x, y, z), new Vec3(dx, 0.05, dz), a + i, 1.7f);
                continue;
            }
            float s = 0.13f + 0.09f * u, wag = Mth.sin(a * 1.4f + i) * s * 0.5f;
            int back = i % 3 == 0 ? 0x3A5E86 : i % 3 == 1 ? 0x6A3A52 : 0x2C6E8E;
            pen.cube(x, y, z, s, back);
            pen.cube(x + dx * s * 1.3f, y - s * 0.2f, z + dz * s * 1.3f, s * 0.8f, i % 2 == 0 ? 0xD8E6EA : 0x8A1622);
            pen.cube(x - dx * s * 1.5f + dz * wag, y, z - dz * s * 1.5f - dx * wag, s * 0.62f, back);
            pen.cube(x - dx * s * 2.5f + dz * wag * 2, y + s * 0.3f, z - dz * s * 2.5f - dx * wag * 2, s * 0.45f, 0xC8D8DE);
        }
        // The water they have brought.
        for (int w = 0; w < 6; w++) for (int i = 0; i < 40; i++) {
            float k = i / 40f, an = w * 1.047f + k * 5 - a * 0.20f, r = g.size * (0.62f + 0.55f * k) * (1 + 0.8f * (1 - in) + out);
            if (k > in || out >= 1) break;
            pen.cube(mx + Mth.cos(-an) * r, my + 0.2f + 9 * k, mz + Mth.sin(-an) * r, 0.34f * (1 - 0.5f * k) * (1 - out), i % 4 == 0 ? FOAM : i % 2 == 0 ? SEA_PALE : SEA);
        }
        // (As far as they will bite.)
        for (int i = 0; i < 54; i++) pen.cube(mx + Mth.cos(i * 0.1164f + a * 0.06f) * g.size, my + 0.06f, mz + Mth.sin(i * 0.1164f + a * 0.06f) * g.size, 0.07f * (1 - out), i % 2 == 0 ? FOAM : SEA_PALE);
    }

    /** It is as long as a train, and it was underneath you. */
    private static void leap(Cubes.Pen pen, Going g, float a) {
        float t = a - g.kind.wait, R0 = g.size * 0.92f;
        if (t < 3) {
            // A shadow, from a long way down; and eyes in it.
            float q = Mth.clamp(a / g.kind.wait, 0, 1), r = (g.size + 1.2f) * (0.25f + 0.75f * q);
            mark(pen, new float[] {r, q}, a);
            int n = Math.round(r / 0.5f);
            for (int x = -n; x <= n; x++) for (int z = -n; z <= n; z++) {
                float d = Mth.sqrt(x * x + z * z) * 0.5f, v = g.hash(x * 41 + z, 190);
                if (d > r - 0.5f * v) continue;
                pen.cube(x * 0.5f, -0.20f + 0.10f * q * Mth.sin(a * 0.6f + d * 2), z * 0.5f, 0.25f, d > r * 0.8f ? v < 0.5f ? SEA : SEA_PALE : v < 0.12f ? SEA : 0x0A1626);
            }
            for (int m = -1; m <= 1; m += 2) for (int i = 0; i < 4; i++) pen.cube(m * r * 0.34f + (i % 2) * 0.3f, 0.07f, r * 0.1f + (i / 2) * 0.3f, 0.16f * q, 0xFFE27A);
        }
        // Where it will come down.
        float gx = (float) g.way.x, gz = (float) g.way.z;
        if (t > 0 && t * Hazard.LEAP_FAST < Hazard.leap(g.way)) for (int i = 0; i < 60; i++) {
            float an = i * 0.1047f - a * 0.05f;
            pen.cube(gx + Mth.cos(an) * 5.5f, 0.08f, gz + Mth.sin(an) * 5.5f, 0.10f, i % 2 == 0 ? FOAM : SEA_PALE);
        }
        if (t < 0) return;
        double head = t * Hazard.LEAP_FAST, all = Hazard.leap(g.way);
        float step = 0.44f;
        for (float back = 0; back < Hazard.LEAP_LONG; back += step) {
            double q = head - back;
            if (q < 0 || q > all) continue;
            Vec3 p = Hazard.leaps(Vec3.ZERO, g.way, q), f = Hazard.leaps(Vec3.ZERO, g.way, q + 0.3).subtract(p).normalize();
            if (p.y < -R0) continue;
            float k = back / (float) Hazard.LEAP_LONG, r = k < 0.08f ? R0 * (0.80f + 2.5f * k) : R0 * (1 - 0.94f * (float) Math.pow((k - 0.08f) / 0.92f, 1.7)), wag = Mth.sin(back * 0.35f - a * 0.3f) * 0.45f * k;
            Body b = body(pen, p, f, 1);
            int n = Math.max(6, Math.round(Mth.TWO_PI * r / 0.52f)), seg = Math.round(back / step);
            for (int i = 0; i < n; i++) {
                float an = Mth.TWO_PI * (i + 0.5f * (seg & 1)) / n, y = Mth.cos(an), v = g.hash(seg * 17 + i, 191);
                boolean under = y < -0.3f;
                b.cube(0, y * r, Mth.sin(an) * r + wag, 0.28f, under ? seg % 3 == 0 ? 0xC4D2D0 : 0xE8EEE6 : seg % 7 == 0 && y > 0.1f ? 0x6FC6D8 : y > 0.72f ? 0x102C4A : v < 0.5f ? 0x1E4A70 : 0x24587E);
            }
            // Sails along its back; a pair of fins as wide as a room.
            if (seg % 2 == 0 && back > 2 && k < 0.95f) for (int i = 0; i < 5; i++) b.cube(-0.20f * i, r + 0.26f * i * (1.3f - k), wag, 0.20f * (1 - 0.14f * i), i == 4 ? 0xF0FCFF : i % 2 == 0 ? 0x58B8D8 : 0x3A90B8);
            if (seg == 12 || seg == 13 || seg == 14 || seg == 30 || seg == 31) for (int m = -1; m <= 1; m += 2) for (int i = 0; i < 9; i++)
                b.cube(-0.26f * i, 0.5f * Mth.sin(a * 0.25f + i * 0.3f) * i * 0.28f - 0.2f, m * (r + 0.33f * i) + wag, 0.25f * (1 - 0.07f * i), i > 6 ? 0xF0FCFF : i % 3 == 0 ? 0x1E4A70 : 0x58B8D8);
            if (k > 0.93f) for (int m = -1; m <= 1; m += 2) for (int i = 1; i < 7; i++) b.cube(-0.25f * i, m * 0.30f * i, wag, 0.22f, i > 4 ? 0xF0FCFF : 0x3A90B8);
            if (seg != 0) continue;
            // Its head. It is nearly all mouth, and there are two rows of teeth in that.
            float open = (0.42f + 0.16f * Mth.sin(a * 0.45f)) * (head > all * 0.7 ? 0.5f : 1);
            for (int j = 0; j <= 12; j++) {
                float x = 0.1f + 0.30f * j, wide = R0 * (1 - 0.0036f * j * j), rise = open * x * 0.62f;
                int c = Math.round(wide / 0.27f);
                for (int i = -c; i <= c; i++) {
                    float z = i * 0.27f, dome = Mth.sqrt(Math.max(0, 1 - (z / wide) * (z / wide))), v = g.hash(j * 31 + i, 192);
                    b.cube(x, 0.30f + rise + dome * R0 * 0.62f * (1 - 0.035f * j), z, 0.19f, v < 0.14f ? 0x6FC6D8 : v < 0.55f ? 0x1E4A70 : 0x16385C);
                    b.cube(x * 0.97f, -0.20f - rise - dome * R0 * 0.52f * (1 - 0.035f * j), z, 0.19f, v < 0.5f ? 0xE8EEE6 : 0xC4D2D0);
                    b.cube(x * 0.94f, 0.20f + rise, z * 0.9f, 0.15f, 0x7A1626);
                    b.cube(x * 0.92f, -0.12f - rise, z * 0.9f, 0.15f, v < 0.5f ? 0x8A1E30 : 0x7A1626);
                    if ((Math.abs(i) == c || j == 12) && (i + j) % 2 == 0) for (int d = 0; d < 3; d++) {
                        b.cube(x, 0.10f + rise - 0.13f * d, z * 0.96f, 0.10f - 0.026f * d, 0xFFFFFF);
                        b.cube(x * 0.97f, -0.02f - rise + 0.13f * d, z * 0.96f, 0.10f - 0.026f * d, 0xFFFFFF);
                    }
                }
            }
            for (int i = 0; i < 20; i++) b.cube(0.1f, (g.hash(i, 193) - 0.5f) * open * 2, (g.hash(i, 194) - 0.5f) * R0 * 1.4f, 0.30f, 0x16060A);
            for (int m = -1; m <= 1; m += 2) {
                for (int i = 0; i < 9; i++) b.cube(1.35f + (i % 3 - 1) * 0.17f, R0 * 0.62f + open * 0.8f + (i / 3 - 1) * 0.17f, m * R0 * 0.80f, 0.12f, i == 4 ? 0x101418 : 0xFFE27A);
                for (int h = 0; h < 3; h++) for (int i = 0; i < 9; i++) b.cube(-0.2f - 0.28f * i, R0 * (0.9f - 0.35f * h) + 0.20f * i, m * (R0 * 0.72f + 0.19f * i * (0.6f + 0.4f * h)), 0.20f - 0.017f * i, i > 6 ? FOAM : i % 2 == 0 ? 0x58B8D8 : 0x3A90B8);
            }
        }
    }

    private static void mark(Cubes.Pen pen, float[] rq, float a) {
        int n = Math.round(rq[0] * 14);
        for (int i = 0; i < n; i++) pen.cube(Mth.cos(Mth.TWO_PI * i / n + a * 0.04f) * rq[0], 0.07f, Mth.sin(Mth.TWO_PI * i / n + a * 0.04f) * rq[0], 0.06f + 0.07f * rq[1], i % 2 == 0 ? FOAM : SEA_PALE);
    }

    /** Shut. */
    private static void shell(Cubes.Pen pen, DisasterRenderer.State s, float t) {
        float in = Mth.clamp((t - 3) / 15, 0, 1);
        if (in <= 0 || t > Act.WARD.lands) return;
        float tight = Mth.clamp((t - Act.WARD.lands + 16) / 16, 0, 1), r0 = 1.55f - 0.14f * tight, high = s.whole + 0.55f;
        for (int w = 0; w < 12; w++) {
            float way = w % 2 == 0 ? 1 : -1, a0 = w * 0.5236f;
            int n = 30;
            for (int i = 0; i < n * in; i++) {
                float k = i / (float) n, r = r0 * Mth.sqrt(Math.max(0.01f, 1 - (float) Math.pow(Math.abs(k * 1.9f - 0.85f), 2.6) * 0.9f)), an = a0 + way * k * 2.5f + tight * 0.1f * Mth.sin(t * 2 + w);
                float v = Cubes.hash(w * 40 + i, 104);
                pen.cube(Mth.cos(an) * r, (float) s.under.y + k * high, Mth.sin(an) * r, 0.17f - 0.05f * k, v < 0.18f ? MOSS : v < 0.34f ? BARK_PALE : v < 0.7f ? BARK : BARK_DARK);
                // (It has buds on it: when they are open, so is that.)
                if (i % 9 == 4) {
                    float h = 0.05f + 0.10f * tight + 0.02f * Mth.sin(t * 0.3f + w);
                    pen.cube(Mth.cos(an) * (r + 0.18f), (float) s.under.y + k * high, Mth.sin(an) * (r + 0.18f), h, tight > 0.5f ? 0xFF6A9A : 0xFFB9D4);
                }
            }
        }
    }

    /** Eight of them, round him, going round; and then over they go. */
    private static void walls(Cubes.Pen pen, DisasterRenderer.State s, float t) {
        float up = Mth.clamp((t - 7) / 26, 0, 1), fall = Mth.clamp((t - Act.PILLAR.lands) / 7, 0, 1);
        if (up <= 0 || fall >= 1) return;
        up = (1 - (1 - up) * (1 - up)) * (1 - fall);
        float high = 5.4f * up, y0 = (float) s.under.y;
        for (int w = 0; w < 8; w++) {
            float a0 = w * 0.7854f + t * 0.055f;
            for (float y = 0; y < high; y += 0.36f) {
                float k = y / 5.4f, rr = 2.55f + 0.25f * Mth.sin(t * 0.2f + w) + fall * 2.5f * k, an = a0 + 0.5f * k, thick = 0.46f + 0.10f * Mth.sin(y * 2 - t * 0.5f + w) + (y < 0.5f ? 0.25f : 0);
                float cx = Mth.cos(an) * rr, cz = Mth.sin(an) * rr;
                int row = Mth.floor(y / 0.36f - t * 0.8f);
                for (int i = 0; i < 7; i++) {
                    float a1 = i * 0.8976f + y * 1.3f, v = Cubes.hash(row * 9 + i + w * 70, 105);
                    pen.cube(cx + Mth.cos(a1) * thick, y0 + y, cz + Mth.sin(a1) * thick, 0.185f, y > high - 0.5f || v < 0.15f ? FOAM : v < 0.5f ? SEA_PALE : v < 0.8f ? SEA : SEA_DEEP);
                }
            }
        }
        mark(pen, 3.3f, Mth.clamp(t / Act.PILLAR.lands, 0, 1), y0);
    }

    private static void mark(Cubes.Pen pen, float r, float q, float y) {
        for (int i = 0; i < 46; i++) {
            float an = Mth.TWO_PI * i / 46;
            pen.cube(Mth.cos(an) * r, y + 0.05f, Mth.sin(an) * r, 0.06f + 0.04f * q, i % 3 == 0 ? FOAM : SEA_PALE);
        }
    }

    /** What is opening in its palm; and what has hold of the floor. */
    private static void bud(Cubes.Pen pen, DisasterRenderer.State s, float t) {
        float q = Mth.clamp((t - 10) / (Act.CANNON.lands - 10), 0, 1), gone = Mth.clamp((t - Act.CANNON.lands) / 4, 0, 1);
        if (q <= 0) return;
        float size = (0.15f + 0.85f * q * (q > 0.9f ? 0.75f : 1)) * (1 - gone);
        Body b = body(pen, s.left.add(s.aim.scale(0.35)), s.aim, 1);
        // Rows of petals, each opening after the last.
        for (int row = 0; row < 3; row++) {
            float open = Mth.clamp(q * 2.2f - row * 0.45f, 0, 1), lie = Mth.lerp(open, 0.25f, 1.25f - 0.22f * row);
            for (int p = 0; p < 7; p++) {
                float an = p * 0.8976f + row * 0.45f + t * 0.02f * (row % 2 == 0 ? 1 : -1);
                for (int i = 1; i <= 5; i++) {
                    float l = size * (0.24f * i) * (1 - 0.18f * row), out = Mth.sin(lie) * l, on = Mth.cos(lie) * l;
                    int m = i > 1 && i < 5 ? 1 : 0;
                    for (int j = -m; j <= m; j++) b.cube(on, Mth.cos(an + j * 0.17f) * out, Mth.sin(an + j * 0.17f) * out, size * 0.085f, i == 5 ? 0xFFFFFF : row == 1 ? 0xFF8FB8 : row == 2 ? 0xFFE27A : 0xFFB9D4);
                }
            }
        }
        for (int i = 0; i < 20; i++) {
            float y = 1 - 2 * (i + 0.5f) / 20, r = Mth.sqrt(1 - y * y), an = i * 2.39996f + t * 0.3f, rr = size * 0.22f * (1 + 0.15f * Mth.sin(t * 1.7f));
            b.cube(size * 0.28f + y * rr, Mth.cos(an) * r * rr, Mth.sin(an) * r * rr, size * 0.085f, i % 3 == 0 ? 0xFFF0B0 : 0xFFFFF4);
        }
        // Where it is going. (It stops following you a moment before.)
        boolean set = t > Act.CANNON.lands - 7;
        for (int i = 0; i < 42 && gone <= 0; i++) {
            float x = 1.2f + i * 0.8f, an = x * 0.5f - t * 0.25f, rr = Mth.lerp(q, 1.5f, set ? 0.15f : 0.5f);
            for (int w = 0; w < 2; w++) b.cube(x, Mth.cos(an + w * Mth.PI) * rr, Mth.sin(an + w * Mth.PI) * rr, 0.035f + 0.02f * q, set ? 0xFFF0B0 : w == 0 ? 0x9CDC68 : 0xFFB9D4);
        }
        for (int i = 0; i < 9; i++) {
            float an = i * 0.698f, k = Math.min(1, q * 3);
            for (int j = 0; j < 7; j++) {
                float r = (1.7f - 0.2f * j) * k;
                pen.cube(Mth.cos(an + j * 0.07f) * r, (float) s.under.y + 0.06f + 0.05f * j * j * 0.5f * k, Mth.sin(an + j * 0.07f) * r, 0.09f, j % 3 == 0 ? MOSS : j % 2 == 0 ? BARK : BARK_DARK);
            }
        }
    }

    /** A drop of the sea, as large as a room, and he is in it. */
    private static void drop(Cubes.Pen pen, DisasterRenderer.State s, float t) {
        float in = Mth.clamp((t - 6) / 30, 0, 1), beat = 0.05f * Mth.sin(t * (0.4f + 0.02f * t)) * in, r0 = 2.1f - 0.25f * Mth.clamp((t - 36) / 10, 0, 1);
        int n = Math.round(330 * in);
        for (int i = 0; i < n; i++) {
            float v = Cubes.hash(i, 106), y = 1 - 2 * (i + 0.5f) / 330, r = Mth.sqrt(1 - y * y), an = i * 2.39996f + t * (0.05f + 0.10f * v);
            // (You can see him in it: it is only its skin, and not much of that.)
            if (v < 0.35f) continue;
            float rr = r0 + beat + 0.08f * Mth.sin(an * 3 + t * 0.3f);
            pen.cube((float) s.body.x + Mth.cos(an) * r * rr, (float) s.body.y - y * rr, (float) s.body.z + Mth.sin(an) * r * rr, 0.06f + 0.06f * v, v > 0.85f ? FOAM : v > 0.6f ? SEA_PALE : SEA);
        }
    }
}
