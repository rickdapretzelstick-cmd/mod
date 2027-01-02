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
            over = kind.wait + lasts + (kind == Kind.FLY ? 0 : kind == Kind.LINE ? 16 : kind == Kind.FALL || kind == Kind.SERPENT ? 2 : kind == Kind.JET || kind == Kind.BURR || kind == Kind.BLAST ? 8 : 12);
            int n = kind == Kind.LINE || kind == Kind.WAVE || kind == Kind.JET ? Mth.ceil(way.length() * 2) + 2 : 1;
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
            case FLAME, RIDE, WARD, PILLAR -> true;
            case CANNON -> t < act.lands + 4;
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
                case CANNON -> bud(pen, s, t);
                default -> drop(pen, s, t);
            }
        });
    }

    /** Roots, as thick as he is, rolling over one another, and it stands on the top of them. */
    private static void crest(Cubes.Pen pen, DisasterRenderer.State s, float t) {
        float up = (float) -s.under.y, yaw = s.yaw * Mth.DEG_TO_RAD, fx = -Mth.sin(yaw), fz = Mth.cos(yaw), sx = -fz, sz = fx;
        if (up < 0.15f) return;
        for (int w = 0; w < 7; w++) {
            float off = (w - 3) * 0.42f, seed = w * 1.9f;
            // Each goes up behind it, over under its feet, and down before it; and all of that keeps turning.
            for (int i = 0; i < 30; i++) {
                float k = i / 29f, run = Mth.lerp(k, -3.4f, 1.9f) , arch = Mth.sin((float) Math.pow(k, 0.75) * Mth.PI), h = -up + up * 0.96f * arch - 0.10f;
                float wob = Mth.sin(k * 7 - t * 0.9f + seed) * 0.16f, thick = 0.20f - 0.07f * Math.abs(k - 0.55f);
                int v = Mth.floor(i - t * 1.4f);
                pen.cube(fx * run + sx * (off + wob), h + 0.08f * Mth.cos(k * 9 - t + seed), fz * run + sz * (off + wob), thick, Cubes.hash(v * 7 + w, 101) < 0.16f ? MOSS : Cubes.hash(v * 7 + w, 102) < 0.5f ? BARK : Cubes.hash(v + w, 103) < 0.3f ? BARK_PALE : BARK_DARK);
            }
            // (Their ends reach out before it.)
            for (int j = 0; j < 5; j++) pen.cube(fx * (1.5f + 0.24f * j) + sx * off * 1.25f, -up * 0.55f + 0.24f * j * Mth.sin(t * 0.5f + seed), fz * (1.5f + 0.24f * j) + sz * off * 1.25f, 0.13f - 0.022f * j, j > 2 ? BARK_PALE : BARK);
        }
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
