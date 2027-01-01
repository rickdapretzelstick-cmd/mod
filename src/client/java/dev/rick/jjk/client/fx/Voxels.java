package dev.rick.jjk.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.rick.jjk.client.ClientState;
import dev.rick.jjk.client.render.Flashes;
import dev.rick.jjk.client.render.Glow;
import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.entity.HollowPurpleEntity;
import dev.rick.jjk.gojo.HollowPurpleAbility;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Gojo's Lapse Blue, Reversal Red and Hollow Purple built out of cubes instead of light. Only a look (each player's own,
 * {@code /jjkvoxels} swaps it with the ordinary one); the moves themselves are the same. Blue pulls: every cube goes in.
 * Red pushes: every cube goes out. Their MAX versions are the same, bigger: Blue a hole with a disc of cubes pouring into it,
 * Red a star that tears the ground up as it passes. Unlimited Purple is all of it at once.
 *
 * <p>The mass is a ball on a grid: a white core under a shell of near-black cubes that keeps breaking open and closing
 * over it, magenta along every crack. Blue is cubes spiralling in, Red is cubes being thrown out. What it erases comes
 * apart into cubes of its own colour, is dragged in and turns purple.
 */
public final class Voxels {
    private static final int MAX = 7500;
    private static final int WHITE = 0xFFF4FF, PINK = 0xFF9CFF, HOT = 0xFF38EB, MID = 0xA814B4, INK = 0x4A0650, DEEP = 0x1E0224;

    /** A ball's colours: its core, then its shell from the edge of a crack to the thick of it. */
    record Look(int core, int core2, int edge, int mid, int thick, int deep) {}

    private static final Look PURPLE = new Look(WHITE, PINK, HOT, MID, INK, DEEP);
    private static final Look BLUE = new Look(0xF0FAFF, 0xA8DCFF, 0x62B4FF, 0x2C74F0, 0x1440B8, 0x0A2070);
    private static final Look RED = new Look(0xFFF2E0, 0xFFC080, 0xFF7038, 0xF02818, 0xA80C10, 0x5A0408);
    private static final Look HEAT = new Look(0xFFFFFF, 0xFFF0D0, 0xFF7038, 0xFFC080, 0xFFE8C0, 0xFFFFFF);
    private static final Look HOLE = new Look(0x01020A, 0x050E2C, 0xB8E6FF, 0x3C8CFF, 0x0C2468, 0x050C2A);
    private static final Look COLD = new Look(0xFFFFFF, 0xE0F4FF, 0x62B4FF, 0xA8DCFF, 0xE8F8FF, 0xFFFFFF);
    private static final Look FLASH = new Look(0xFFFFFF, WHITE, HOT, PINK, 0xFFE0FF, 0xFFFFFF);

    /** One loose cube. It turns from one colour to the other as it ages, and shrinks away at the end. */
    static final class Bit {
        Vec3 pos, old, vel;
        final float size;
        final int from, to, life;
        int age;
        float gravity, drag = 0.94f;
        /** What drags it in, if anything. */
        Entity into;
        /** It has weight, and bounces off whatever is there. */
        boolean hard;
        /** Or where, winding round it as it goes in. */
        Vec3 sink;

        Bit(Vec3 pos, Vec3 vel, float size, int from, int to, int life, int delay) {
            this.pos = this.old = pos;
            this.vel = vel;
            this.size = size;
            this.from = from;
            this.to = to;
            this.life = life;
            this.age = -delay;
        }
    }

    /** A ball of cubes in the world: thrown open and coming apart, or ({@code in}) wound up and snapped shut. */
    private static final class Blast {
        final Vec3 at;
        final float reach;
        final int life, cells;
        final Look look, first;
        final boolean in;
        int age;

        Blast(Vec3 at, float reach, int life, int cells, Look look, Look first, boolean in, int delay) {
            this.age = -delay;
            this.at = at;
            this.reach = reach;
            this.life = life;
            this.cells = cells;
            this.look = look;
            this.first = first;
            this.in = in;
        }
    }

    private static final List<Bit> BITS = new ArrayList<>();
    private static final List<Blast> BLASTS = new ArrayList<>();
    private static ClientLevel in;

    private Voxels() {}

    public static boolean on() {
        return JJKConfig.get().client.voxels;
    }

    public static void init() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, ctx) -> {
            // The second is what it was called while only Purple had it.
            for (String name : new String[] {"jjkvoxels", "jjkpurple"}) dispatcher.register(ClientCommands.literal(name).executes(c -> {
                JJKConfig.get().client.voxels = !on();
                JJKConfig.save();
                c.getSource().sendFeedback(Component.literal("Voxels: " + (on() ? "on" : "off")));
                return 1;
            }));
        });
    }

    // ---------------------------------------------------------------- what happens

    /** The server's word on Hollow Purple, in cubes. False: nothing of ours, the ordinary effect plays. */
    static boolean play(String id, ClientLevel level, Vec3 pos, Vec3 dir, float s, boolean mine, int entity) {
        Minecraft mc = Minecraft.getInstance();
        double near = mc.player == null ? 999 : mc.player.position().distanceTo(pos);
        Random r = new Random();
        switch (id) {
            case "purple_blue" -> {
                ClientFx.sound("purple_form", pos, 0.9f, 0.8f);
                ClientFx.follow("purple_music", entity, 3f);
            }
            case "purple_red" -> ClientFx.sound("purple_form", pos, 0.9f, 1.25f);
            case "purple_fusion" -> {
                ClientFx.sound("purple_collision", pos, 1.3f, 1f);
                ClientFx.sound("purple_fusion", pos, 1.2f, 1f);
                if (mine) ScreenEffects.shake(0.25f, 14);
            }
            case "purple_charged" -> {
                ClientFx.sound("infinity_hold", pos, 1f, 0.5f);
                // The two have become one: what is left of them is thrown off.
                for (int i = 0; i < 90; i++) {
                    Vec3 d = way(r);
                    add(new Bit(pos.add(d.scale(0.3)), d.scale(0.1 + 0.22 * r.nextDouble()), 0.05f + 0.05f * r.nextFloat(),
                            i % 3 == 0 ? BLUE.edge : i % 3 == 1 ? RED.edge : WHITE, i % 2 == 0 ? HOT : INK, 12 + r.nextInt(10), 0));
                }
                if (near < 10) ScreenEffects.flash(0x60E020C8, 8);
                if (mine) ScreenEffects.fovPunch(-0.05f);
            }
            case "purple_fire" -> {
                ClientFx.sound("purple_fire", pos, 3f, 1f);
                float big = s / 3.2f;
                long now = level.getGameTime();
                Flashes.flash(pos, 6f * big, 1.5f, ClientFx.WHITE, 1f, 6, now);
                Flashes.flash(pos, 11f * big, 4f, ClientFx.PURPLE, 0.7f, 12, now);
                Flashes.beam(pos, pos.add(dir.scale(34)), 2f * big, ClientFx.PURPLE_LIGHT, 0.8f, 9, now);
                // Square shock rings down the line of fire, one behind the other.
                for (int k = 0; k < 4; k++) ring(pos.add(dir.scale(1 + k * 3.0)), dir, s * (0.5f + 0.12f * k), 0.32 - 0.05 * k, 40, 0.34f, k == 0 ? WHITE : HOT, INK, 14, k * 2, r);
                for (int i = 0; i < 80; i++) {
                    Vec3 v = dir.scale(0.7 + r.nextDouble() * 1.2).add(way(r).scale(0.35));
                    add(new Bit(pos, v, 0.14f + 0.2f * r.nextFloat(), i % 3 == 0 ? WHITE : HOT, INK, 12 + r.nextInt(10), 0));
                }
                if (near < 14) ScreenEffects.flash(0x80E020C8, 14);
                if (mine) {
                    ScreenEffects.fovPunch(0.14f);
                    ScreenEffects.shake(0.9f, 16);
                }
            }
            case "purple_trail" -> {
                if (r.nextInt(6) == 0) ClientFx.sound("purple_travel", pos, 2f, 0.9f + 0.2f * r.nextFloat());
                ring(pos, dir, s * 0.95f, 0.1, 36, 0.3f, HOT, DEEP, 16, 0, r);
            }
            case "purple_hit" -> {
                for (int i = 0; i < 40; i++) add(fall(new Bit(pos, way(r).scale(0.2 + 0.35 * r.nextDouble()).add(dir.scale(0.2)), 0.1f + 0.14f * r.nextFloat(),
                        i % 3 == 0 ? WHITE : HOT, INK, 14 + r.nextInt(12), 0), 0.02f));
            }
            case "purple_end" -> {
                ClientFx.sound("purple_end", pos, 4f, 1f);
                ClientFx.sound("max_red_explosion", pos, 2.5f, 0.75f);
                nova(level, pos, s / 3.2f, near, r);
                ClientFx.distanceShake(pos, 70, 0.6f);
                if (near < 40) ScreenEffects.impact(4);
            }
            default -> {
                return id.startsWith("blue_") || id.startsWith("max_blue_") ? blue(id, level, pos, dir, s, mine, entity, r) : red(id, level, pos, dir, s, mine, r);
            }
        }
        return true;
    }

    /** Lapse Blue: everything goes in. */
    private static boolean blue(String id, ClientLevel level, Vec3 pos, Vec3 dir, float s, boolean mine, int entity, Random r) {
        long now = level.getGameTime();
        switch (id) {
            case "blue_cast" -> {
                ClientFx.sound("blue_cast", pos, 0.8f, 1f);
                Vec3 at = pos.add(dir.scale(0.8));
                for (int i = 0; i < 26; i++) add(sink(new Bit(at.add(way(r).scale(0.7 + 0.6 * r.nextDouble())), Vec3.ZERO, 0.04f + 0.05f * r.nextFloat(), BLUE.mid, BLUE.core, 12, i / 6), at));
            }
            case "blue_spawn" -> {
                float k = s / 0.7f;
                ClientFx.sound("blue_spawn", pos, 1.2f, 1f);
                if (mine && s > 0.65f && s < 0.75f) ScreenEffects.flash(0x7070D0FF, 7);
                Flashes.flash(pos, 2.6f * k, 0.6f * k, ClientFx.BLUE, 0.7f, 14, now);
                // It opens within arm's reach: small enough in Gojo's own eyes to see who is in it.
                BLASTS.add(new Blast(pos, (mine && net.minecraft.client.Minecraft.getInstance().options.getCameraType().isFirstPerson() ? 0.42f : 0.75f) * k, 15, 9, BLUE, BLUE, true, 0));
                // From all round, winding in; and the ground under it with them.
                for (int i = 0; i < 130 * Math.min(1, k); i++) {
                    Vec3 d = way(r);
                    add(sink(new Bit(pos.add(new Vec3(d.x, d.y * 0.6, d.z).scale((2 + 3 * r.nextDouble()) * k)), Vec3.ZERO, (0.07f + 0.13f * r.nextFloat()) * Math.min(1, k + 0.3f),
                            i % 4 == 0 ? BLUE.core : i % 4 == 1 ? BLUE.edge : BLUE.mid, BLUE.core2, 20, r.nextInt(9)), pos));
                }
                if (k > 0.5f) for (int i = 0; i < 46; i++) {
                    Bit b = clod(level, pos, 1 + 3.5 * r.nextDouble() * k, r, BLUE.edge, 24, r.nextInt(8));
                    if (b != null) add(sink(b, pos));
                }
                if (mine) ScreenEffects.fovPunch(-0.03f);
            }
            case "blue_hit" -> {
                for (int i = 0; i < 14; i++) add(sink(new Bit(pos.add(way(r).scale(1.3)), Vec3.ZERO, 0.06f + 0.08f * r.nextFloat(), BLUE.edge, BLUE.core, 10, 0), pos));
            }
            case "max_blue_cast" -> {
                ClientFx.sound("max_blue_wind", pos, 1.6f, 1f);
                Vec3 at = pos.add(dir.scale(1.2));
                for (int i = 0; i < 120; i++) add(sink(new Bit(at.add(way(r).scale(1.8 + 2.4 * r.nextDouble())), Vec3.ZERO, 0.07f + 0.1f * r.nextFloat(), i % 3 == 0 ? BLUE.core : BLUE.edge, BLUE.core,
                        18, r.nextInt(12)), at));
                for (int i = 0; i < 50; i++) {
                    Bit b = clod(level, pos, 1.5 + 4 * r.nextDouble(), r, BLUE.edge, 26, r.nextInt(10));
                    if (b != null) add(sink(b, at));
                }
                if (mine) ScreenEffects.fovPunch(-0.06f);
            }
            case "max_blue_spawn" -> {
                ClientFx.sound("max_blue_absorb", pos, 3f, 1f);
                ClientFx.sound("max_blue_hum", pos, 3f, 1f);
                Vec3 core = pos.add(0, 0.5, 0);
                Flashes.flash(core, 14f, 2f, ClientFx.BLUE, 0.8f, 18, now);
                // The world caves in on one point: great hoops of cubes falling shut, and everything between with them.
                for (int k = 0; k < 4; k++) {
                    Vec3 up = k == 0 ? new Vec3(0, 1, 0) : new Vec3(way(r).x, 1.2, way(r).z).normalize();
                    ring(core, up, 17 - 2 * k, -0.95, 90, 0.42f, k % 2 == 0 ? BLUE.core : BLUE.edge, BLUE.mid, 13, 4 * k, r);
                }
                for (int i = 0; i < 380; i++) {
                    Vec3 d = way(r);
                    add(sink(new Bit(core.add(new Vec3(d.x, d.y * 0.55, d.z).scale(6 + 10 * r.nextDouble())), Vec3.ZERO, 0.14f + 0.3f * r.nextFloat(), i % 4 == 0 ? BLUE.core : i % 4 == 1 ? BLUE.edge : BLUE.mid,
                            BLUE.core2, 32, r.nextInt(14)), core));
                }
                for (int i = 0; i < 140; i++) {
                    Bit b = clod(level, pos, 2 + 14 * r.nextDouble(), r, BLUE.mid, 34, r.nextInt(12));
                    if (b != null) add(sink(b, core));
                }
                ClientFx.distanceShake(pos, 50, 0.6f);
            }
            // Blue's finisher borrows this one: crushed in what it tore loose. (The MAX's own is much bigger.)
            case "max_blue_collapse" -> {
                if (level.getEntity(entity) instanceof dev.rick.jjk.entity.BlueEntity) {
                    collapse(level, pos.add(0, 0.5, 0), s / 5, r);
                    return true;
                }
                ClientFx.sound("max_blue_collapse", pos, 4f, 0.8f);
                Flashes.flash(pos, 1f, 6f, ClientFx.BLUE_LIGHT, 0.9f, 8, now + 9);
                BLASTS.add(new Blast(pos, 1.6f, 14, 11, BLUE, BLUE, true, 0));
                for (int i = 0; i < 120; i++) {
                    Bit b = clod(level, pos, 1 + 5 * r.nextDouble(), r, BLUE.mid, 16, r.nextInt(3));
                    if (b != null) add(sink(b, pos));
                }
                for (int i = 0; i < 150; i++) add(fall(new Bit(pos, way(r).scale(0.3 + 0.7 * r.nextDouble()), 0.1f + 0.2f * r.nextFloat(), i % 3 == 0 ? BLUE.core : BLUE.edge, BLUE.deep,
                        16 + r.nextInt(16), 12), 0.04f));
                ClientFx.distanceShake(pos, 24, 0.6f);
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    /** Blue MAX shutting: crushed to the core, and then it all comes back out ({@code k}: 1 for the end of it, less where it only takes a life). */
    private static void collapse(ClientLevel level, Vec3 core, float k, Random r) {
        long now = level.getGameTime();
        ClientFx.sound("max_blue_collapse", core, 4f, 0.8f);
        for (int i = 0; i < 2; i++) ring(core, i == 0 ? new Vec3(0, 1, 0) : new Vec3(0.8, 0.5, 0).normalize(), 13 * k, -2.4 * k, 80, 0.4f, BLUE.core, BLUE.edge, 5, 0, r);
        Flashes.flash(core, 5f * k, 17f * k, ClientFx.WHITE, 1f, 9, now + 5);
        Flashes.flash(core, 17f * k, 8f * k, ClientFx.BLUE, 0.7f, 22, now + 8);
        BLASTS.add(new Blast(core, 9.5f * k, 34, 15, BLUE, COLD, false, 5));
        for (int i = 0; i < 260 * k; i++) add(fall(new Bit(core, way(r).scale((0.4 + 1.2 * r.nextDouble()) * Math.sqrt(k)), 0.16f + 0.34f * r.nextFloat() * k, i % 3 == 0 ? BLUE.core : BLUE.edge, i % 2 == 0 ? BLUE.thick : BLUE.deep,
                20 + r.nextInt(26), 5), 0.04f));
        ring(core, new Vec3(0, 1, 0), 2 * k, 1.7 * k, 110, 0.6f * k, BLUE.core, BLUE.thick, 17, 5, r);
        wave(level, core, 0.85f * k, r, BLUE.core, BLUE.edge, BLUE.deep);
        ClientFx.distanceShake(core, 60, 0.8f);
    }

    /** Reversal Red: everything goes out. */
    private static boolean red(String id, ClientLevel level, Vec3 pos, Vec3 dir, float s, boolean mine, Random r) {
        long now = level.getGameTime();
        switch (id) {
            case "red_charge" -> {
                ClientFx.sound("red_charge", pos, 0.9f, 1f);
                for (int i = 0; i < 44; i++) add(sink(new Bit(pos.add(way(r).scale(0.9 + 0.7 * r.nextDouble())), Vec3.ZERO, 0.04f + 0.06f * r.nextFloat(), i % 2 == 0 ? 0xFFFFFF : RED.core2,
                        RED.mid, 14, i / 6), pos));
            }
            case "max_red_charge" -> {
                ClientFx.sound("max_red_charge", pos, 1.8f, 1f);
                for (int i = 0; i < 150; i++) add(sink(new Bit(pos.add(way(r).scale(1.6 + 2 * r.nextDouble())), Vec3.ZERO, 0.07f + 0.1f * r.nextFloat(), i % 2 == 0 ? 0xFFFFFF : RED.core2, RED.mid, 18, r.nextInt(16)), pos));
            }
            case "max_red_fire" -> {
                ClientFx.sound("max_red_fire", pos, 2.5f, 1f);
                Flashes.flash(pos, 6f, 1.2f, ClientFx.WHITE, 1f, 5, now);
                Flashes.flash(pos, 9f, 3f, ClientFx.RED, 0.8f, 11, now);
                Flashes.beam(pos, pos.add(dir.scale(24)), 1.1f, ClientFx.ORANGE, 0.8f, 8, now);
                for (int k = 0; k < 5; k++) ring(pos.add(dir.scale(1 + 2.4 * k)), dir, 0.9f + 0.25f * k, 0.36 - 0.04 * k, 44, 0.28f, k % 2 == 0 ? RED.core : RED.edge, RED.thick, 13, k, r);
                for (int i = 0; i < 160; i++) add(new Bit(pos, dir.scale(0.4 + 1.7 * r.nextDouble()).add(way(r).scale(0.42)), 0.1f + 0.2f * r.nextFloat(), i % 3 == 0 ? RED.core : RED.edge, RED.thick, 11 + r.nextInt(12), 0));
                if (mine) {
                    ScreenEffects.shake(0.7f, 12);
                    ScreenEffects.fovPunch(0.1f);
                }
            }
            case "red_full" -> {
                ClientFx.sound("red_compress", pos, 0.9f, 1f);
                spray(pos, 40, 0.3, 0.1f, 14, r);
            }
            case "red_fire", "red_pointblank" -> {
                ClientFx.sound("red_compress", pos, 0.7f, 1.3f);
                ClientFx.sound("red_fire", pos, 1.2f, 1f);
                Flashes.flash(pos, 1.8f * s, 0.4f, ClientFx.RED, 1f, 5, now);
                Flashes.flash(pos, 0.8f * s, 0.2f, ClientFx.WHITE, 1f, 3, now);
                // Square rings down the barrel, and a cone of cubes blown out of it.
                for (int k = 0; k < 3; k++) ring(pos.add(dir.scale(0.6 + 1.1 * k)), dir, 0.35f * s, 0.2 - 0.04 * k, 22, 0.13f, k == 0 ? RED.core : RED.edge, RED.thick, 9, k, r);
                for (int i = 0; i < 60; i++) add(new Bit(pos, dir.scale(0.3 + 0.9 * r.nextDouble()).add(way(r).scale(0.22)), 0.06f + 0.1f * r.nextFloat(), i % 3 == 0 ? RED.core : RED.edge, RED.thick,
                        8 + r.nextInt(8), 0));
                if (mine) {
                    ScreenEffects.shake(0.35f, 6);
                    ScreenEffects.fovPunch(0.04f);
                }
            }
            case "red_hit" -> spray(pos, 26, 0.45, 0.12f, 16, r);
            case "red_fizzle" -> {
                ClientFx.sound("infinity_off", pos, 0.6f, 1.4f);
                for (int i = 0; i < 24; i++) add(fall(new Bit(pos, way(r).scale(0.08), 0.05f + 0.06f * r.nextFloat(), RED.mid, RED.deep, 14 + r.nextInt(8), 0), 0.03f));
            }
            case "red_explosion", "red_amplified", "max_red_explosion" -> {
                boolean amp = id.equals("red_amplified");
                boolean max = id.startsWith("max_");
                ClientFx.sound(id, pos, max ? 5f : 2.5f, amp ? 0.9f : 1f);
                if (max) ClientFx.sound("red_amplified", pos, 3f, 0.8f);
                Flashes.flash(pos, 1.5f * s, 6f * s, ClientFx.WHITE, 1f, 6, now);
                Flashes.flash(pos, 6f * s, 2.5f * s, amp ? ClientFx.PURPLE : ClientFx.RED, 0.8f, 16, now + 3);
                BLASTS.add(new Blast(pos, 3.6f * s, 26, 13, amp ? PURPLE : RED, amp ? FLASH : HEAT, false, 0));
                spray(pos, 170, 0.85 * Math.sqrt(s), 0.24f * (float) Math.sqrt(s), 30, r);
                // Flat out along the ground: it is a push. The ground goes with it.
                Vec3 ground = ClientFx.groundBelow(level, pos);
                if (pos.y - ground.y < 5 * s) {
                    for (int k = 0; k < 2; k++) ring(ground.add(0, 0.3, 0), new Vec3(0, 1, 0), 0.8f * s, 0.95 - 0.3 * k, 64, 0.34f, k == 0 ? RED.core : RED.edge, RED.deep, 15, 2 * k, r);
                    for (int w = 1; w < 7; w++) {
                        int n = 7 + 5 * w;
                        for (int i = 0; i < n; i++) {
                            double a = Mth.TWO_PI * (i + r.nextDouble() * 0.6) / n, d = w * 0.95 * s;
                            Vec3 g = ClientFx.groundBelow(level, new Vec3(pos.x + Math.cos(a) * d, pos.y + 0.5, pos.z + Math.sin(a) * d));
                            if (Math.abs(g.y - ground.y) > 4 || bare(level, g)) continue;
                            BlockPos b = BlockPos.containing(g.add(0, -0.5, 0));
                            int c = colour(level, b);
                            add(fall(new Bit(g.add(0, 0.1, 0), new Vec3(Math.cos(a), 0, Math.sin(a)).scale(0.12 + 0.03 * w).add(0, 0.4 - 0.03 * w, 0), 0.5f - 0.04f * w,
                                    w % 2 == 0 ? RED.edge : c, w % 2 == 0 ? RED.deep : RED.mid, 22, w), 0.05f));
                        }
                    }
                }
                ClientFx.distanceShake(pos, max ? 80 : 30 * s, max ? 0.8f : 0.3f);
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private static void spray(Vec3 pos, int n, double speed, float size, int life, Random r) {
        for (int i = 0; i < n; i++) add(fall(new Bit(pos, way(r).scale(speed * (0.35 + 0.65 * r.nextDouble())), size * (0.4f + r.nextFloat()), i % 4 == 0 ? RED.core : i % 4 == 1 ? RED.core2 : RED.edge,
                i % 2 == 0 ? RED.thick : RED.deep, life / 2 + r.nextInt(life), 0), 0.03f));
    }

    static int colour(ClientLevel level, BlockPos b) {
        int c = level.getBlockState(b).getMapColor(level, b).col;
        return c == 0 ? 0x808080 : c;
    }

    /** Nothing there to tear up. */
    private static boolean bare(ClientLevel level, Vec3 ground) {
        return level.getBlockState(BlockPos.containing(ground.add(0, -0.5, 0))).isAir();
    }

    /** A cube of the ground so far from under {@code round}, or none where there is no ground near. */
    static Bit clod(ClientLevel level, Vec3 round, double away, Random r, int to, int life, int delay) {
        double a = r.nextDouble() * Mth.TWO_PI;
        Vec3 g = ClientFx.groundBelow(level, round.add(Math.cos(a) * away, 0.5, Math.sin(a) * away));
        if (round.y - g.y > 6 || bare(level, g)) return null;
        return new Bit(g, new Vec3(0, 0.12, 0), 0.1f + 0.22f * r.nextFloat(), colour(level, BlockPos.containing(g.add(0, -0.5, 0))), to, life, delay);
    }

    static Bit sink(Bit b, Vec3 where) {
        b.sink = where;
        return b;
    }

    /** A purple mass going off: white, then a ball of cubes, the ground in waves, a pillar, embers. {@code k}: 1 for the smallest Hollow Purple. */
    private static void nova(ClientLevel level, Vec3 pos, float k, double near, Random r) {
        long now = level.getGameTime();
        // The light in it is the ordinary one's: a white-out, the glow after it, and a beam up the middle of the pillar.
        Flashes.flash(pos, 4f * k, 34f * k, ClientFx.WHITE, 1f, 9, now);
        Flashes.flash(pos, 34f * k, 20f * k, ClientFx.PURPLE, 0.6f, 40, now + 5);
        Vec3 foot = ClientFx.groundBelow(level, pos);
        Flashes.beam(foot, foot.add(0, 110 * k, 0), 5f * k, ClientFx.PURPLE_LIGHT, 0.9f, 34, now + 1);
        if (near < 110) ScreenEffects.flash(0x90FFE8FF, 14);
        BLASTS.add(new Blast(pos, 20f * k, (int) Math.min(84, 48 + 26 * Math.max(0, k - 1.4f)), k > 1.8f ? 22 : 17, PURPLE, FLASH, false, 0));
        for (int i = 0; i < 420; i++) {
            Vec3 d = way(r);
            add(fall(new Bit(pos.add(d.scale(2 * k)), new Vec3(d.x, Math.abs(d.y) * 1.1 + 0.15, d.z).scale(0.5 + 1.1 * r.nextDouble()), 0.2f + 0.5f * r.nextFloat() * r.nextFloat(),
                    i % 4 == 0 ? WHITE : i % 4 == 1 ? PINK : HOT, i % 2 == 0 ? INK : DEEP, 34 + r.nextInt(34), r.nextInt(3)), 0.045f));
        }
        wave(level, pos, k, r, WHITE, HOT, INK);
        Vec3 ground = ClientFx.groundBelow(level, pos);
        // The sky above it: a pillar that goes up and up, and a great ring thrown flat out of its waist.
        for (int i = 0; i < 900; i++) {
            double a = r.nextDouble() * Mth.TWO_PI, d = Math.sqrt(r.nextDouble()) * 6 * k, h = r.nextDouble();
            add(new Bit(ground.add(Math.cos(a) * d, h * 6, Math.sin(a) * d), new Vec3(Math.cos(a) * 0.02, 1.4 + 4.6 * h, Math.sin(a) * 0.02), (0.7f + 1.3f * r.nextFloat()) * k,
                    i % 3 == 0 ? HOT : i % 3 == 1 ? PINK : WHITE, i % 2 == 0 ? INK : MID, 26 + r.nextInt(26), 2 + r.nextInt(8)));
        }
        for (int w = 0; w < 3; w++) ring(pos.add(0, 1, 0), new Vec3(0, 1, 0), 3 * k, 2.3 - 0.5 * w, 120, 0.9f * k, w == 0 ? WHITE : HOT, INK, 26, 3 * w, r);
        // And when it is over, embers.
        for (int i = 0; i < 160; i++) {
            Vec3 d = way(r).scale(13 * k * Math.cbrt(r.nextDouble()));
            Bit ember = new Bit(pos.add(d.x, Math.abs(d.y) * 0.6, d.z), new Vec3(0, 0.05 + 0.06 * r.nextDouble(), 0), 0.12f + 0.14f * r.nextFloat(), i % 3 == 0 ? WHITE : HOT, MID, 50 + r.nextInt(40), 26 + r.nextInt(20));
            ember.drag = 1;
            add(ember);
        }
    }

    /** Sukuna's flame, let go with nobody to hold it back: a ball of fire, a pillar under it, the ground in waves, and a cloud that stands there. */
    static void inferno(ClientLevel level, Vec3 pos, float k, double near) {
        Random r = new Random();
        long now = level.getGameTime();
        final int core = 0xFFF6D0, gold = 0xFFB830, hot = 0xFF6A18, ember = 0xB82400, soot = 0x241814;
        Vec3 foot = ClientFx.groundBelow(level, pos);
        Flashes.flash(pos, 4f * k, 32f * k, ClientFx.WHITE, 1f, 9, now);
        Flashes.flash(pos, 30f * k, 18f * k, YujiFx.FIRE, 0.7f, 40, now + 5);
        Flashes.beam(foot, foot.add(0, 90 * k, 0), 6f * k, YujiFx.FIRE, 0.9f, 34, now + 1);
        BLASTS.add(new Blast(pos.add(0, 3 * k, 0), 15f * k, 66, 20, RED, HEAT, false, 0));
        for (int i = 0; i < 520; i++) {
            Vec3 d = way(r);
            add(fall(new Bit(pos.add(d.scale(2 * k)), new Vec3(d.x, Math.abs(d.y) * 1.2 + 0.15, d.z).scale(0.5 + 1.2 * r.nextDouble()), 0.25f + 0.6f * r.nextFloat() * r.nextFloat(),
                    i % 4 == 0 ? core : i % 4 == 1 ? gold : hot, i % 2 == 0 ? soot : ember, 40 + r.nextInt(40), r.nextInt(3)), 0.045f));
        }
        wave(level, pos, k, r, core, hot, soot);
        for (int i = 0; i < 1000; i++) {
            double a = r.nextDouble() * Mth.TWO_PI, d = Math.sqrt(r.nextDouble()) * 5 * k, h = r.nextDouble();
            add(new Bit(foot.add(Math.cos(a) * d, h * 6, Math.sin(a) * d), new Vec3(Math.cos(a) * 0.02, 1.0 + 3.2 * h, Math.sin(a) * 0.02), (0.7f + 1.4f * r.nextFloat()) * k,
                    i % 3 == 0 ? gold : i % 3 == 1 ? hot : core, i % 2 == 0 ? soot : ember, 30 + r.nextInt(30), 2 + r.nextInt(10)));
        }
        // What stands over it afterwards, its head rolling out.
        for (int i = 0; i < 700; i++) {
            double a = r.nextDouble() * Mth.TWO_PI, d = (3 + 9 * Math.sqrt(r.nextDouble())) * k, y = (24 + 7 * r.nextDouble() * (1 - d / (13 * k))) * k;
            Bit b = new Bit(foot.add(Math.cos(a) * d * 0.4, y * 0.7, Math.sin(a) * d * 0.4), new Vec3(Math.cos(a) * d * 0.035, 0.16 + 0.12 * r.nextDouble(), Math.sin(a) * d * 0.035), (0.9f + 1.5f * r.nextFloat()) * k,
                    i % 4 == 0 ? gold : i % 4 == 1 ? hot : ember, i % 2 == 0 ? soot : 0x4A3A34, 70 + r.nextInt(50), 14 + r.nextInt(16));
            b.drag = 0.965f;
            add(b);
        }
        for (int w = 0; w < 3; w++) ring(pos.add(0, 1, 0), new Vec3(0, 1, 0), 3 * k, 2.2 - 0.5 * w, 120, 0.9f * k, w == 0 ? core : hot, soot, 26, 3 * w, r);
    }

    /** Cubes hopping out of the ground, ring after ring, further and further out. */
    private static void wave(ClientLevel level, Vec3 pos, float k, Random r, int light, int hot, int dark) {
        for (int w = 2; w < 15; w++) {
            int n = 10 + w * 5;
            for (int i = 0; i < n; i++) {
                double a = Mth.TWO_PI * (i + r.nextDouble() * 0.6) / n, d = w * 1.35 * k;
                Vec3 at = new Vec3(pos.x + Math.cos(a) * d, pos.y, pos.z + Math.sin(a) * d);
                Vec3 g = ClientFx.groundBelow(level, at);
                // Over a drop there is no ground to come out of.
                if (Math.abs(g.y - pos.y) > 9 * Math.max(1, k) || bare(level, g)) continue;
                add(fall(new Bit(g.add(0, 0.1, 0), new Vec3(Math.cos(a) * 0.05, 0.34 - 0.012 * w, Math.sin(a) * 0.05), (0.75f - 0.025f * w) * Math.max(1, k * 0.7f), w % 3 == 0 ? light : hot, dark,
                        15, w), 0.045f));
            }
        }
    }

    static void ring(Vec3 at, Vec3 dir, float radius, double speed, int n, float size, int from, int to, int life, int delay, Random r) {
        Vec3 u = dir.cross(Math.abs(dir.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize(), v = dir.cross(u);
        for (int i = 0; i < n; i++) {
            double a = Mth.TWO_PI * i / n;
            Vec3 out = u.scale(Math.cos(a)).add(v.scale(Math.sin(a)));
            add(new Bit(at.add(out.scale(radius)), out.scale(speed * (0.8 + 0.4 * r.nextDouble())), size * (0.6f + 0.7f * r.nextFloat()), from, to, life + r.nextInt(5), delay));
        }
    }

    static Bit fall(Bit b, float gravity) {
        b.gravity = gravity;
        b.drag = 0.97f;
        return b;
    }

    static void add(Bit b) {
        if (BITS.size() < MAX) BITS.add(b);
    }

    /** A cube on its own, for whoever wants one: {@code sink} is where it goes, if it is going anywhere. */
    public static void loose(Vec3 at, Vec3 vel, float size, int from, int to, int life, float gravity, Vec3 sink) {
        loose(at, vel, size, from, to, life, gravity, sink, 0);
    }

    /** As above, {@code delay} ticks from now. */
    public static void loose(Vec3 at, Vec3 vel, float size, int from, int to, int life, float gravity, Vec3 sink, int delay) {
        Bit b = new Bit(at, vel, size, from, to, life, delay);
        b.gravity = gravity;
        b.sink = sink;
        add(b);
    }

    /** A piece of something, thrown: it falls, bounces, rolls, lies there, and is gone. */
    public static void chip(Vec3 at, Vec3 vel, float size, int color, int life) {
        chip(at, vel, size, color, life, 0);
    }

    public static void chip(Vec3 at, Vec3 vel, float size, int color, int life, int delay) {
        Bit b = new Bit(at, vel, size, color, color, life, delay);
        b.hard = true;
        b.gravity = 0.045f;
        b.drag = 0.985f;
        add(b);
    }

    private static boolean solid(ClientLevel level, Vec3 p) {
        BlockPos at = BlockPos.containing(p);
        var shape = level.getBlockState(at).getCollisionShape(level, at);
        if (shape.isEmpty()) return false;
        for (var box : shape.toAabbs()) if (box.contains(p.x - at.getX(), p.y - at.getY(), p.z - at.getZ())) return true;
        return false;
    }

    /** One way after the other: whichever is stopped is turned back, and the rest of it loses some. */
    private static void thrown(ClientLevel level, Bit b) {
        b.vel = b.vel.scale(b.drag).add(0, -b.gravity, 0);
        Vec3 p = b.pos, v = b.vel;
        double h = b.size / 2;
        if (solid(level, p.add(v.x + Math.signum(v.x) * h, 0, 0))) v = new Vec3(-v.x * 0.45, v.y, v.z * 0.8);
        else p = p.add(v.x, 0, 0);
        if (solid(level, p.add(0, 0, v.z + Math.signum(v.z) * h))) v = new Vec3(v.x * 0.8, v.y, -v.z * 0.45);
        else p = p.add(0, 0, v.z);
        if (solid(level, p.add(0, v.y + Math.signum(v.y) * h, 0))) {
            // (On the floor it stops a little sooner each time, and then lies there.)
            boolean rests = v.y < 0 && v.y > -0.10;
            if (v.y < 0) {
                double top = p.y;
                for (int i = 0; i < 6 && !solid(level, new Vec3(p.x, top - h - 0.03, p.z)); i++) top -= 0.03;
                p = new Vec3(p.x, top, p.z);
            }
            v = rests ? new Vec3(v.x * 0.5, 0, v.z * 0.5) : new Vec3(v.x * 0.68, -v.y * 0.42, v.z * 0.68);
        } else p = p.add(0, v.y, 0);
        b.pos = p;
        b.vel = v;
    }

    /** A mass of it in Ryu's blue (or her pink), {@code radius} big, round the pose's origin: a white core under a shell that keeps cracking. */
    public static void mass(SubmitNodeCollector c, PoseStack ps, float radius, float t, boolean love) {
        c.submitCustomGeometry(ps, Glow.SOLID, (pose, buf) -> ball(pose, buf, radius * (1 + 0.04f * Mth.sin(t * 2.3f)), 8, t * 1.3f, 5, love ? VoxelBeams.LOVE : VoxelBeams.DROP, 0.35f, 0.74f, 0.12f));
    }

    static Vec3 way(Random r) {
        double y = r.nextDouble() * 2 - 1, a = r.nextDouble() * Mth.TWO_PI, q = Math.sqrt(1 - y * y);
        return new Vec3(Math.cos(a) * q, y, Math.sin(a) * q);
    }

    public static void tick(Minecraft mc) {
        if (mc.level != in) {
            BITS.clear();
            BLASTS.clear();
            VoxelJackpot.stop();
            in = mc.level;
        }
        if (mc.level == null) return;
        BLASTS.removeIf(b -> ++b.age > b.life);
        BITS.removeIf(b -> {
            b.old = b.pos;
            if (++b.age <= 0) return false;
            if (b.into instanceof dev.rick.jjk.entity.BlueEntity && !b.into.isRemoved()) {
                Vec3 to = b.into.position().add(0, 0.5, 0).subtract(b.pos);
                double d = to.length();
                if (d < 1.4) return true;
                Vec3 in = to.scale(1 / d);
                b.vel = b.vel.scale(0.8).add(in.scale(0.04 + 0.9 / (d + 4))).add(new Vec3(-in.z, 0, in.x).scale(0.1));
                if (b.vel.length() > d) return true;
            } else if (b.into != null && !b.into.isRemoved()) {
                Vec3 to = b.into.position().add(0, 0.75, 0).subtract(b.pos);
                if (to.lengthSqr() < 1.5) return true;
                b.vel = b.vel.scale(0.7).add(to.normalize().scale(0.35 + 0.06 * b.age)).add(b.into.getDeltaMovement().scale(0.25));
            } else if (b.sink != null) {
                Vec3 to = b.sink.subtract(b.pos);
                double d = to.length();
                if (d < 0.3) return true;
                Vec3 in = to.scale(1 / d);
                b.vel = b.vel.scale(0.72).add(in.scale(0.05 + 0.025 * b.age)).add(new Vec3(-in.z, 0, in.x).scale(0.09));
                if (b.vel.length() > d) b.vel = in.scale(d * 0.8);
            } else if (b.hard) {
                thrown(mc.level, b);
                return b.age > b.life;
            } else {
                b.vel = b.vel.scale(b.drag).add(0, -b.gravity, 0);
                if (b.gravity > 0 && b.vel.y < 0) {
                    BlockPos under = BlockPos.containing(b.pos.add(0, b.vel.y - b.size / 2, 0));
                    if (!mc.level.getBlockState(under).getCollisionShape(mc.level, under).isEmpty()) b.vel = new Vec3(b.vel.x * 0.55, -b.vel.y * 0.3, b.vel.z * 0.55);
                }
            }
            b.pos = b.pos.add(b.vel);
            return b.age > b.life;
        });
        if (!on()) return;
        VoxelBeams.tick(mc.level);
        VoxelJackpot.tick(mc.level);
        for (var cast : ClientState.CASTS.entrySet()) {
            Entity e = mc.level.getEntity(cast.getKey());
            int phase = cast.getValue().phase();
            if (e == null) continue;
            switch (cast.getValue().ability()) {
                case HollowPurpleAbility.ID -> {
                    if (phase == HollowPurpleAbility.PHASE_FUSION || phase == HollowPurpleAbility.PHASE_CHARGED) heave(mc, e, phase == HollowPurpleAbility.PHASE_CHARGED, PURPLE, 0x280038);
                }
                case "max_blue" -> {
                    if (phase == 0) heave(mc, e, false, BLUE, 0x001038);
                }
                case "max_red" -> heave(mc, e, mc.level.getGameTime() - cast.getValue().startTick() > JJKConfig.get().maxRed.charge / 2, RED, 0x380400);
                default -> {}
            }
        }
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof HollowPurpleEntity p) flying(mc.level, p);
            else if (e instanceof dev.rick.jjk.entity.RedEntity p) shot(mc.level, p, p.scale());
            else if (e instanceof dev.rick.jjk.entity.BlueEntity p && p.scale() >= 3 && !p.isCollapsing()) drain(mc.level, p);
        }
    }

    /** While he makes it: the ground round him comes up in cubes, harder the further along he is, and the light goes. */
    private static void heave(Minecraft mc, Entity user, boolean held, Look look, int dark) {
        Random r = new Random();
        for (int i = 0; i < (held ? 16 : 7); i++) {
            double a = r.nextDouble() * Mth.TWO_PI, d = 2 + 5 * r.nextDouble();
            Vec3 g = ClientFx.groundBelow(mc.level, user.position().add(Math.cos(a) * d, 1.2, Math.sin(a) * d));
            if (bare(mc.level, g)) continue;
            BlockPos b = BlockPos.containing(g.add(0, -0.5, 0));
            int c = mc.level.getBlockState(b).getMapColor(mc.level, b).col;
            Bit bit = new Bit(g, new Vec3(-Math.sin(a) * 0.06, 0.08 + 0.1 * r.nextDouble(), Math.cos(a) * 0.06), 0.08f + 0.2f * r.nextFloat() * r.nextFloat(), c == 0 ? 0x808080 : c, i % 3 == 0 ? look.core2 : look.edge, 22 + r.nextInt(12), 0);
            bit.gravity = -0.004f;
            bit.drag = 1;
            add(bit);
        }
        if (mc.player != null && mc.player.distanceTo(user) < 12) {
            ScreenEffects.tint((held ? 0x50000000 : 0x30000000) | dark, 3);
            if (held && user == mc.player) ScreenEffects.shake(0.18f, 3);
        }
    }

    /** Blue MAX, open: the ground comes up in pieces and pours in from all round, for as long as it is there. */
    private static void drain(ClientLevel level, Entity e) {
        Random r = new Random();
        Vec3 core = e.position().add(0, 0.5, 0);
        for (int i = 0; i < 12; i++) {
            Bit b = clod(level, core.add(0, 0.5, 0), 3 + 12 * r.nextDouble(), r, BLUE.edge, 40, 0);
            if (b == null) continue;
            b.into = e;
            add(b);
        }
        for (int i = 0; i < 14; i++) {
            Vec3 d = way(r);
            Bit b = new Bit(core.add(new Vec3(d.x, d.y * 0.5, d.z).scale(8 + 8 * r.nextDouble())), Vec3.ZERO, 0.12f + 0.22f * r.nextFloat(), i % 3 == 0 ? BLUE.core : BLUE.mid, BLUE.core2, 40, 0);
            b.into = e;
            add(b);
        }
    }

    /** Red in flight: cubes blown off it on every side, and off the ground it passes over. */
    private static void shot(ClientLevel level, Entity e, float scale) {
        Vec3 v = e.getDeltaMovement(), at = e.position().add(0, 0.3, 0);
        if (v.lengthSqr() < 1e-4) return;
        Random r = new Random();
        float k = (float) Math.sqrt(scale);
        for (int i = 0; i < 26 * k; i++) {
            Vec3 p = at.subtract(v.scale(r.nextDouble())), d = way(r).scale(k);
            add(new Bit(p.add(d.scale(0.2)), d.scale(0.05 + 0.1 * r.nextDouble()), (0.08f + 0.14f * r.nextFloat()) * k, i % 4 == 0 ? RED.core : i % 4 == 1 ? RED.core2 : RED.edge, i % 2 == 0 ? RED.thick : RED.deep,
                    (int) ((7 + r.nextInt(9)) * k), 0));
        }
        Vec3 side = new Vec3(-v.z, 0, v.x).normalize();
        for (int i = 0; i < 8 * scale; i++) {
            Vec3 p = at.subtract(v.scale(r.nextDouble()));
            Vec3 g = ClientFx.groundBelow(level, p);
            if (p.y - g.y > 2.5 + k || bare(level, g)) break;
            Vec3 out = side.scale(i % 2 == 0 ? 1 : -1);
            add(fall(new Bit(g.add(out.scale(0.4)), out.scale((0.14 + 0.12 * r.nextDouble()) * k).add(0, (0.16 + 0.14 * r.nextDouble()) * k, 0), (0.12f + 0.16f * r.nextFloat()) * k,
                    colour(level, BlockPos.containing(g.add(0, -0.5, 0))), RED.mid, 14 + r.nextInt(8), 0), 0.045f));
        }
    }

    /** In flight: its shell wears off behind it, and what stands in its way comes apart into it. */
    private static void flying(ClientLevel level, HollowPurpleEntity e) {
        Vec3 v = e.getDeltaMovement(), at = e.position().add(0, 0.75, 0);
        if (v.lengthSqr() < 1e-4) return;
        Random r = new Random();
        Vec3 dir = v.normalize();
        float s = e.scale();
        for (int i = 0; i < 46; i++) {
            Vec3 d = way(r);
            add(new Bit(at.add(d.scale(s * (0.35 + 0.6 * r.nextDouble()))), d.scale(0.03).subtract(dir.scale(0.05)), 0.16f + 0.42f * r.nextFloat() * s / 4,
                    i % 5 == 0 ? WHITE : i % 5 < 3 ? HOT : MID, i % 2 == 0 ? INK : DEEP, 9 + r.nextInt(16), 0));
        }
        for (int i = 0; i < 50; i++) {
            Vec3 p = at.add(dir.scale(s * 0.5 + 5 * r.nextDouble())).add(way(r).scale(s * 1.25));
            BlockPos b = BlockPos.containing(p);
            BlockState st = level.getBlockState(b);
            if (st.isAir() || !st.getFluidState().isEmpty()) continue;
            int c = st.getMapColor(level, b).col;
            Bit bit = new Bit(Vec3.atCenterOf(b).add(way(r).scale(0.3)), new Vec3(0, 0.15, 0), 0.22f + 0.3f * r.nextFloat(), c == 0 ? 0x808080 : c, HOT, 16, 0);
            bit.into = e;
            add(bit);
        }
    }

    // ---------------------------------------------------------------- how it looks

    /** Loose cubes and blasts. */
    public static void render(SubmitNodeCollector c, PoseStack ps, Vec3 cam, float partial) {
        for (Blast b : BLASTS) {
            if (b.age < 0) continue;
            float t = (b.age + partial) * 48 / b.life, grow = 1 - (float) Math.pow(1 - Math.min(1, t / 9f), 3), gone = Mth.clamp((t - 10) / 36f, 0, 1);
            float rad = b.reach * (0.15f + 0.85f * grow) * (1 + 0.12f * gone);
            if (b.in) rad = b.reach * Math.min(1, t / 12) * (t > 38 ? Math.max(0.02f, 1 - (t - 38) / 10) : 1);
            float size = rad;
            // From inside it there would only be a wall of cubes: the flash does that job.
            if (cam.distanceTo(b.at) < rad * 1.15) continue;
            ps.pushPose();
            ps.translate(b.at.x - cam.x, b.at.y - cam.y, b.at.z - cam.z);
            int n = b.cells;
            float open = b.in ? 0.4f : t < 5 ? 3f : Mth.lerp(gone, 0.55f, -2.6f);
            Look look = t < 5 && !b.in ? b.first : b.look;
            c.submitCustomGeometry(ps, Glow.SOLID, (pose, buf) -> ball(pose, buf, size, n, t * (b.in ? 1.4f : 0.6f), 7, look, open, b.in ? 0.75f : gone < 0.35f ? 0.8f * (1 - gone * 2.2f) : 0));
            ps.popPose();
        }
        if (on()) VoxelJackpot.render(c, ps, cam, partial);
        if (on()) VoxelAura.render(c, ps, cam, partial);
        if (BITS.isEmpty()) return;
        float room = dev.rick.jjk.client.clash.ClashFocus.active() ? dev.rick.jjk.client.clash.ClashFocus.ROOM : 1.2f;
        ps.pushPose();
        c.submitCustomGeometry(ps, Glow.SOLID, (pose, buf) -> {
            for (Bit b : BITS) {
                // (A piece of something holds on till it is its turn.)
                if (b.age < 0 && !b.hard) continue;
                float k = Mth.clamp((b.age + partial) / b.life, 0, 1), h = b.size / 2 * Math.min(1, (1 - k) * (b.hard ? 5 : 2.2f));
                if (h < 0.004f) continue;
                Vec3 p = b.old.lerp(b.pos, partial);
                // Small when it comes past the eye: nothing blocks the view.
                h *= (float) (b.hard ? Mth.clamp((p.distanceTo(cam) - 0.45) / 0.9, 0, 1) : Mth.clamp((p.distanceTo(cam) - room) / 5, 0, 1));
                if (h < 0.004f) continue;
                cube(pose, buf, (float) (p.x - cam.x), (float) (p.y - cam.y), (float) (p.z - cam.z), h, mix(b.from, b.to, b.gravity < 0 ? Math.min(1, k * 5) : k), 63);
            }
        });
        ps.popPose();
    }

    /** The mass in flight, round the pose's origin. */
    public static void flight(SubmitNodeCollector c, PoseStack ps, org.joml.Quaternionf camRot, Vec3 going, float radius, float t) {
        float r = radius * Math.min(1.1f, 0.45f + t * 0.14f);
        Glow.halo(c, ps, camRot, r * 3.2f, 1f, 0.22f, 0.92f, 0.45f);
        mass(c, ps, r, 15, t, 5, 9);
        if (going.lengthSqr() > 1e-4) crown(c, ps, going.normalize(), r, r / 11, t, Math.min(1, t / 7f), PURPLE);
    }

    /** A ring of cubes stood up behind the mass, square on to where it is going, and the star of rays through it ({@code k}: how far out it has come). */
    private static void crown(SubmitNodeCollector c, PoseStack ps, Vec3 dir, float r, float cell, float t, float k, Look look) {
        Vec3 u = dir.cross(Math.abs(dir.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize(), v = dir.cross(u);
        c.submitCustomGeometry(ps, Glow.SOLID, (pose, buf) -> {
            int n = 72;
            for (int ring = 0; ring < 2; ring++) {
                float d = r * (ring == 0 ? 2.1f : 2.75f) * k, turn = t * (ring == 0 ? 0.05f : -0.035f);
                for (int i = 0; i < n; i++) {
                    // Broken into arcs, that run round it.
                    if (ring == 1 && i % 12 > 6) continue;
                    float a = Mth.TWO_PI * i / n + turn, beat = 0.75f + 0.45f * Mth.sin(i * 0.52f - t * 0.6f);
                    spot(pose, buf, u, v, dir, Mth.cos(a) * d, Mth.sin(a) * d, -r * 0.3f, cell * (ring == 0 ? 0.62f : 0.4f) * beat, i % 6 == 0 ? look.core : beat > 0.9f ? look.edge : look.mid);
                }
            }
            for (int ray = 0; ray < 8; ray++) {
                float a = Mth.TWO_PI * ray / 8 + t * 0.02f, far = (ray % 2 == 0 ? 3.7f : 2.5f) * k * (0.9f + 0.1f * Mth.sin(t * 0.9f + ray));
                for (int i = 0; i < 16; i++) {
                    float q = i / 15f, d = r * Mth.lerp(q, 1.05f, Math.max(1.05f, far));
                    spot(pose, buf, u, v, dir, Mth.cos(a) * d, Mth.sin(a) * d, -r * 0.3f, cell * 0.75f * (1 - 0.8f * q), q < 0.3f ? look.core : q < 0.6f ? look.core2 : look.edge);
                }
            }
        });
    }

    private static void spot(PoseStack.Pose pose, VertexConsumer buf, Vec3 u, Vec3 v, Vec3 w, float a, float b, float c, float half, int rgb) {
        cube(pose, buf, (float) (u.x * a + v.x * b + w.x * c), (float) (u.y * a + v.y * b + w.y * c), (float) (u.z * a + v.z * b + w.z * c), half, rgb, 63);
    }

    private static void mass(SubmitNodeCollector c, PoseStack ps, float r, int n, float t, long seed, int bolts) {
        c.submitCustomGeometry(ps, Glow.SOLID, (pose, buf) -> {
            ball(pose, buf, r, n, t, seed, PURPLE, 0.35f, 0.78f);
            float cell = r / n;
            // Bits of it circling, on two tilted rings.
            for (int i = 0; i < 44; i++) {
                boolean two = i % 2 == 0;
                float a = i * 2.39996f + t * (two ? 0.22f : -0.17f), d = r * (1.22f + 0.1f * (i * 7 % 5));
                float x = Mth.cos(a) * d, z = Mth.sin(a) * d, y = (two ? x : -z) * 0.5f;
                cube(pose, buf, snap(x, cell), snap(y, cell), snap(z, cell), cell * (0.3f + 0.07f * (i % 5)), i % 3 == 0 ? WHITE : i % 3 == 1 ? HOT : INK, 63);
            }
            Random rnd = new Random(seed * 31 + (long) (t / 2));
            for (int i = 0; i < bolts; i++) bolt(pose, buf, rnd, r, cell, WHITE, HOT);
        });
    }

    /** What he holds before it is let go, by phase; drawn in the world. */
    public static void held(SubmitNodeCollector c, PoseStack ps, Vec3 cam, org.joml.Quaternionf camRot, int phase, float phaseAge, float t, Vec3 left, Vec3 right, Vec3 front, Vec3 look) {
        JJKConfig.Purple cfg = JJKConfig.get().purple;
        // Through his own eyes it is all much nearer: smaller there, so that he sees past it.
        float eye = front.subtract(look.scale(1.3)).distanceTo(cam) < 0.6 ? 0.6f : 1;
        switch (phase) {
            case HollowPurpleAbility.PHASE_BLUE -> orb(c, ps, cam, camRot, left, eye * (0.06f + 0.2f * Math.min(1, phaseAge / cfg.blueFormTicks)), t, true);
            case HollowPurpleAbility.PHASE_RED -> {
                orb(c, ps, cam, camRot, left, eye * 0.26f, t, true);
                orb(c, ps, cam, camRot, right, eye * (0.06f + 0.2f * Math.min(1, phaseAge / cfg.redFormTicks)), t, false);
            }
            case HollowPurpleAbility.PHASE_FUSION -> {
                float f = Mth.clamp(phaseAge / cfg.fusionTicks, 0, 1), ease = f * f * (3 - 2 * f);
                Vec3 a = left.lerp(front, ease), b = right.lerp(front, ease);
                float made = Mth.clamp((ease - 0.45f) / 0.55f, 0, 1), rest = eye * 0.26f * (1 - 0.75f * made);
                orb(c, ps, cam, camRot, a, rest, t, true);
                orb(c, ps, cam, camRot, b, rest, t, false);
                // They come apart into each other: two streams of cubes that meet in the middle and are purple there.
                at(ps, cam, front, () -> c.submitCustomGeometry(ps, Glow.SOLID, (pose, buf) -> {
                    for (int i = 0; i < 70; i++) {
                        float k = (t * 0.09f + i * 0.618f) % 1f;
                        Vec3 p = (i % 2 == 0 ? a : b).subtract(front).scale(1 - k);
                        float w = 0.16f * Mth.sin(k * Mth.PI), q = i * 2.4f + t * 0.4f;
                        cube(pose, buf, snap((float) p.x + Mth.cos(q) * w, 0.045f), snap((float) p.y + Mth.sin(q) * w, 0.045f), snap((float) p.z + Mth.sin(q * 1.3f) * w, 0.045f),
                                0.014f + 0.014f * k, mix(i % 2 == 0 ? BLUE.edge : RED.edge, i % 3 == 0 ? WHITE : HOT, k * k), 63);
                    }
                }));
                if (made > 0) at(ps, cam, front, () -> mass(c, ps, 0.3f * made, 8, t, 3, 2));
            }
            case HollowPurpleAbility.PHASE_CHARGED -> {
                float g = Math.min(1f, phaseAge / Math.max(1, cfg.maxHoldTicks));
                float r = (0.36f + 0.34f * g) * (eye < 1 ? 0.75f : 1);
                at(ps, cam, front.add(look.scale(r * 0.7)), () -> {
                    Glow.halo(c, ps, camRot, r * 3.4f, 1f, 0.22f, 0.92f, 0.28f);
                    mass(c, ps, r, 10, t, 3, 4 + Math.round(5 * g));
                    crown(c, ps, look, r, r / 9, t, Math.min(1, phaseAge / 6f), PURPLE);
                });
            }
            default -> {}
        }
    }

    /** The shot itself, round the pose's origin: never still, never quite round, lashing out. */
    public static void redShot(SubmitNodeCollector c, PoseStack ps, org.joml.Quaternionf camRot, Vec3 going, float scale, float t, double near) {
        // The MAX is bigger than he is: it opens up as it leaves him, or he would see nothing else.
        // ({@code near}: how far off the camera is, which it never swallows.)
        float r = Math.min((float) near * 0.3f, 0.44f * scale * (scale > 2 ? Mth.clamp(0.3f + t / 7, 0, 1) : 1) * (1 + 0.1f * Mth.sin(t * 2.9f)));
        if (r < 0.03f) return;
        int n = scale > 2 ? 13 : 8;
        Glow.halo(c, ps, camRot, r * 4f, 1f, 0.25f, 0.12f, 0.4f);
        if (n > 8 && going.lengthSqr() > 1e-4) crown(c, ps, going.normalize(), r, r / 10, t, Math.min(1, t / 4), RED);
        c.submitCustomGeometry(ps, Glow.SOLID, (pose, buf) -> {
            ball(pose, buf, r, n, -t * 2.2f, 13, RED, 0.05f, 0.78f);
            Random rnd = new Random(31 + (long) (t / 1.5f));
            for (int i = 0; i < n; i++) bolt(pose, buf, rnd, r, r / n * 0.9f, RED.core, RED.edge);
            // Square shocks peeling off its nose and falling behind.
            Vec3 w = going.lengthSqr() < 1e-4 ? new Vec3(0, 1, 0) : going.normalize(), u = w.cross(Math.abs(w.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize(), v = w.cross(u);
            for (int k = 0; k < 3; k++) {
                float q = (t * 0.22f + k / 3f) % 1f, d = r * (1.2f + 2f * q);
                for (int i = 0; i < 24; i++) {
                    float a = Mth.TWO_PI * i / 24 + t * 0.1f;
                    spot(pose, buf, u, v, w, Mth.cos(a) * d, Mth.sin(a) * d, r * (0.9f - 4.5f * q), r * 0.11f * (1 - q), i % 4 == 0 ? RED.core : RED.edge);
                }
            }
        });
    }

    /** Blue MAX in the world, round the pose's origin ({@code k}: 0 gone, 1 there): a hole, bright along its cracks, and what is pouring into it. */
    public static void hole(SubmitNodeCollector c, PoseStack ps, org.joml.Quaternionf camRot, float scale, float t, float k) {
        float r = 0.46f * scale * k;
        if (r < 0.05f) return;
        Glow.halo(c, ps, camRot, r * 5.5f, 0.25f, 0.5f, 1f, 0.4f);
        c.submitCustomGeometry(ps, Glow.SOLID, (pose, buf) -> {
            ball(pose, buf, r, 13, t * 1.3f, 11, HOLE, 0.5f, 0.8f);
            Random rnd = new Random(77 + (long) (t / 2));
            for (int i = 0; i < 4; i++) bolt(pose, buf, rnd, r, r / 13, BLUE.core, BLUE.edge);
            float cs = Mth.cos(0.32f), sn = Mth.sin(0.32f);
            // The disc, tilted: cubes winding in along it, white by the time they reach the edge.
            for (int i = 0; i < 620; i++) {
                float q = (t * 0.011f + i * 0.61803f) % 1f, d = r * (1.2f + 3.6f * (1 - q) * (1 - q)), a = (i % 3) * 2.0944f + (i * 0.377f % 1f) * 1.3f + q * 7.5f + t * 0.06f;
                float x = Mth.cos(a) * d, z = Mth.sin(a) * d, y = ((i * 0.7548f) % 1f - 0.5f) * r * 0.35f * (1 - q);
                cube(pose, buf, x * cs - y * sn, x * sn + y * cs, z, r * (0.035f + 0.035f * (i % 4) / 3f) * Math.min(1, q * 6), q > 0.8f ? BLUE.core : q > 0.5f ? BLUE.core2 : i % 3 == 0 ? BLUE.edge : BLUE.mid, 63);
            }
            // And a hoop of light standing over it, the disc bent up behind the hole.
            for (int i = 0; i < 80; i++) {
                float a = Mth.TWO_PI * i / 80 + t * 0.12f, d = r * 1.32f;
                cube(pose, buf, -Mth.cos(a) * d * sn, Mth.cos(a) * d * cs, Mth.sin(a) * d, r * 0.055f * (0.8f + 0.4f * Mth.sin(i * 0.9f + t)), i % 5 == 0 ? BLUE.core2 : BLUE.core, 63);
            }
        });
    }

    /** Either MAX in his hands as it winds up. */
    public static void maxHeld(SubmitNodeCollector c, PoseStack ps, Vec3 cam, org.joml.Quaternionf camRot, Vec3 where, Vec3 look, float g, float t, boolean blue, boolean own) {
        float r = (0.12f + (blue ? 0.42f : 0.34f) * g) * (own ? 0.7f : 1);
        if (blue) at(ps, cam, where, () -> hole(c, ps, camRot, r / 0.46f, t * 1.6f, 1));
        else {
            orb(c, ps, cam, camRot, where, r, t, false);
            at(ps, cam, where, () -> crown(c, ps, look, r, r / 7, t * 1.5f, g, RED));
        }
    }

    // ---------------------------------------------------------------- Unlimited Purple

    /** Blue MAX shot through with Red MAX. */
    static void nukeStart(Vec3 at, float radius, Random r) {
        for (int i = 0; i < 420; i++) {
            Vec3 d = way(r);
            add(new Bit(at.add(d), d.scale(0.5 + 1.6 * r.nextDouble()), 0.25f + 0.5f * r.nextFloat(), i % 3 == 0 ? BLUE.edge : i % 3 == 1 ? RED.edge : WHITE, i % 2 == 0 ? HOT : INK, 18 + r.nextInt(18), 0));
        }
        for (int i = 0; i < 3; i++) ring(at, way(r), 2, radius / 16.0 - 0.4 * i, 130, 0.9f, i == 0 ? WHITE : i == 1 ? RED.edge : BLUE.edge, HOT, 20, 2 * i, r);
    }

    /** Each tick of its fuse ({@code u}: how far through, 0 to 1): the ground all round comes up and goes in, faster and faster, and it starts to spit. */
    static void nukeTick(ClientLevel level, Vec3 at, float radius, float core, long t, float u, float end) {
        Random r = new Random();
        for (int i = 0; i < 12 + 20 * u + 14 * end; i++) {
            double a = r.nextDouble() * Mth.TWO_PI, d = radius * (0.12 + 0.75 * Math.sqrt(r.nextDouble()));
            Vec3 g = ClientFx.groundBelow(level, at.add(Math.cos(a) * d, 1, Math.sin(a) * d));
            if (bare(level, g)) continue;
            add(sink(new Bit(g, new Vec3(0, 0.4, 0), 0.3f + 0.7f * r.nextFloat(), colour(level, BlockPos.containing(g.add(0, -0.5, 0))), HOT, 46, 0), at));
        }
        // It cannot hold itself: jets burst out of its side, in purple and in the blue and red it was made of, closer and closer together.
        if (u < 0.15f || end > 0.75f || t % Math.max(2, Math.round(12 - 11 * u)) != 0) return;
        Vec3 out = way(r);
        if (out.y < -0.2) out = new Vec3(out.x, -out.y, out.z);
        int kind = r.nextInt(4), to = kind == 0 ? BLUE.edge : kind == 1 ? RED.edge : HOT;
        Vec3 from = at.add(out.scale(core * 2.4));
        for (int i = 0; i < 34 + 40 * u; i++) add(new Bit(from, out.scale((0.5 + 1.7 * r.nextDouble()) * (0.7 + u)).add(way(r).scale(0.16)), 0.2f + 0.45f * r.nextFloat(), i % 3 == 0 ? WHITE : to, kind == 0 ? BLUE.deep : kind == 1 ? RED.deep : INK,
                12 + r.nextInt(12), 0));
        ring(from, out, core * 0.6f, 0.5 + 0.5 * u, 40, 0.35f, WHITE, to, 9, 0, r);
        Flashes.flash(from, core * 1.2f, core * 3, kind == 0 ? ClientFx.BLUE : kind == 1 ? ClientFx.RED : ClientFx.PURPLE_LIGHT, 0.7f, 5, level.getGameTime());
        ClientFx.distanceShake(at, radius * 2.5f, 0.15f + 0.4f * u);
    }

    /**
     * The mass, and the shell of cubes over all it is going to erase; at the end the shell comes down on it. It is going
     * wrong from the start ({@code u}): it shudders and bulges, splits along its cracks, and the shell breaks up.
     */
    static void nuke(SubmitNodeCollector c, PoseStack ps, org.joml.Quaternionf camRot, float core, float radius, float down, float t, float u, float end, long seed, Vec3 eye) {
        // Its beats: each a swell and a gasp, quicker as it goes.
        float beat = Mth.sin(t * 0.25f + t * u * 0.55f), swell = beat > 0 ? beat * beat * beat : 0.4f * beat;
        float r = core * (3 + 1.8f * u) * (1 + 0.32f * u * swell), wild = 0.12f + 0.5f * u * (1 - 0.6f * end), spin = t * (1 + 2.5f * u);
        Random jolt = new Random(seed + (long) (t * 1.5f));
        float throwing = r * 0.13f * u;
        Glow.halo(c, ps, camRot, r * (5 + 1.5f * u * swell), 1f, 0.22f + 0.3f * u, 0.92f, 0.5f);
        ps.pushPose();
        ps.translate((jolt.nextFloat() - 0.5f) * 2 * throwing, (jolt.nextFloat() - 0.5f) * 2 * throwing, (jolt.nextFloat() - 0.5f) * 2 * throwing);
        c.submitCustomGeometry(ps, Glow.SOLID, (pose, buf) -> {
            lens = eye;
            int n = 17;
            ball(pose, buf, r * (1 + wild), n, spin, seed & 1023, PURPLE, 0.45f - 1.1f * u, 0.72f, wild);
            // What it was made of, coming apart again inside it.
            Random rnd = new Random(seed * 31 + (long) (t / 2));
            int bolts = 8 + (int) (20 * u);
            for (int i = 0; i < bolts; i++) {
                int kind = rnd.nextInt(5);
                boolean great = i < 2 + 7 * u;
                bolt(pose, buf, rnd, r * 0.95f, great ? r / 5.5f : r / 14, WHITE, kind == 0 ? BLUE.edge : kind == 1 ? RED.edge : HOT);
            }
            lens = null;
        });
        ps.popPose();
        // The rings that hold it, slipping off their axes.
        float slip = 0.9f * u * u;
        crown(c, ps, new Vec3(Mth.sin(spin * 0.21f) * slip, 1, Mth.cos(spin * 0.17f) * slip).normalize(), r * (1.1f + 0.4f * end), r / 9, spin, Math.min(1, t / 8), PURPLE);
        crown(c, ps, new Vec3(Mth.cos(spin * 0.05f), 0.25 + slip * Mth.sin(spin * 0.19f), Mth.sin(spin * 0.05f)).normalize(), r * 1.25f, r / 11, -spin, Math.min(1, t / 12), PURPLE);
        float shut = end * end, shell = Mth.lerp(shut, radius * Math.min(1, t / 10), r * 1.5f);
        long tick = (long) (t / 2);
        c.submitCustomGeometry(ps, Glow.SOLID, (pose, buf) -> {
            lens = eye;
            int n = 1500;
            for (int i = 0; i < n; i++) {
                float y = 1 - 2 * (i + 0.5f) / n, q = Mth.sqrt(1 - y * y), a = i * 2.39996f + t * 0.012f;
                // In patches it drops out, or jumps off the round.
                float torn = noise((int) ((y + 1) * 5), Math.floorMod((int) (i * 2.39996f / Mth.TWO_PI * 12 % 12), 12), tick);
                if (torn < 0.5f * u * (1 - end)) continue;
                float at = shell * (1 + (torn > 1 - 0.4f * u ? (torn - 0.8f) * 0.9f * u : 0) + 0.035f * u * Mth.sin(y * 14 + spin * 0.9f));
                if (y * at < down) continue;
                float wave = Mth.sin(y * 9 - spin * 0.35f) * Mth.sin(a * 3 + t * 0.1f);
                float half = Mth.lerp(shut, 0.28f + 0.3f * Math.max(0, wave), 0.42f);
                cube(pose, buf, Mth.cos(a) * q * at, y * at, Mth.sin(a) * q * at, half, end > 0 ? mix(i % 5 == 0 ? HOT : MID, i % 7 == 0 ? HOT : DEEP, end)
                        : torn > 1 - 0.1f * u ? BLUE.edge : torn > 1 - 0.2f * u ? RED.edge : wave > 0.5f ? WHITE : i % 3 == 0 ? HOT : MID, 63);
            }
            // The line on the ground, jumping.
            for (int i = 0; i < 260 && end <= 0; i++) {
                float a = Mth.TWO_PI * i / 260 + t * 0.01f, h = 0.35f + 0.25f * Mth.sin(i * 0.7f + spin * 0.4f) + 2.2f * u * Math.max(0, noise(i / 6, 77, tick) - 0.6f);
                cube(pose, buf, Mth.cos(a) * shell * 0.97f, down + h, Mth.sin(a) * shell * 0.97f, h, i % 4 == 0 ? WHITE : HOT, 63);
            }
            lens = null;
        });
    }

    /** 0 to 1, always the same for the same three. */
    static float noise(int a, int b, long c) {
        long h = a * 73856093L ^ b * 19349663L ^ c * 83492791L;
        h = (h ^ h >>> 13) * 0x5bd1e995L;
        return ((h ^ h >>> 15) & 0xFFFF) / 65535f;
    }

    static void nukeEnd(ClientLevel level, Vec3 at, float radius, double near) {
        nova(level, at, radius / 22, near, new Random());
    }

    /** Red on the finger as it winds up. */
    public static void redHeld(SubmitNodeCollector c, PoseStack ps, Vec3 cam, org.joml.Quaternionf camRot, Vec3 tip, float charge, float t, boolean own) {
        orb(c, ps, cam, camRot, tip, (0.06f + 0.16f * charge) * (own ? 0.7f : 1), t, false);
    }

    /**
     * Lapse Blue in his hands: on the finger, then ({@code phase} 1) where he drags them to, in front of him, then (2) the
     * two hoops of cubes they hang in.
     */
    public static void blueHeld(SubmitNodeCollector c, PoseStack ps, Vec3 cam, org.joml.Quaternionf camRot, Vec3 tip, Vec3 hold, int phase, float phaseAge, float t, boolean own) {
        if (phase <= 0) {
            orb(c, ps, cam, camRot, tip, (0.05f + 0.11f * Math.min(1, t / 5)) * (own ? 0.7f : 1), t, true);
            return;
        }
        float in = Math.min(1, phaseAge / 5), k = phase == 1 ? 1.9f - 0.6f * in : 1.3f - 0.25f * in;
        if (phase == 1) orb(c, ps, cam, camRot, hold, 0.34f * in, t, true);
        // Kicked out of them: they fly open.
        float gone = phase == 1 ? 0 : Mth.clamp((phaseAge - JJKConfig.get().gojo.blueSuspendTicks) / 5f, 0, 1);
        if (gone >= 1) return;
        float wide = k * (1 + 1.6f * gone);
        at(ps, cam, hold, () -> {
            Glow.halo(c, ps, camRot, 2f, 0.3f, 0.6f, 1f, 0.22f);
            c.submitCustomGeometry(ps, Glow.SOLID, (pose, buf) -> {
                for (int hoop = 0; hoop < 3; hoop++) {
                    float tilt = hoop == 0 ? 0.35f : hoop == 1 ? -0.7f : 1.35f, cs = Mth.cos(tilt), sn = Mth.sin(tilt), d = wide * (1 - 0.1f * hoop);
                    for (int i = 0; i < 34; i++) {
                        float a = Mth.TWO_PI * i / 34 + t * (hoop == 1 ? -0.3f : 0.26f), x = Mth.cos(a) * d, z = Mth.sin(a) * d, beat = 0.6f + 0.5f * Mth.sin(i * 0.74f + t * 0.5f);
                        cube(pose, buf, x, z * sn, z * cs, (0.055f * beat + 0.012f) * (own ? 0.55f : 1) * (1 - gone), i % 7 == 0 ? BLUE.core : beat > 0.8f ? BLUE.edge : BLUE.mid, 63);
                    }
                }
            });
        });
    }

    /** Blue (cubes winding in) or Red (cubes thrown out). */
    private static void orb(SubmitNodeCollector c, PoseStack ps, Vec3 cam, org.joml.Quaternionf camRot, Vec3 where, float r, float t, boolean blue) {
        at(ps, cam, where, () -> {
            Glow.halo(c, ps, camRot, r * 2.6f, blue ? 0.3f : 1f, blue ? 0.6f : 0.2f, blue ? 1f : 0.12f, 0.3f);
            c.submitCustomGeometry(ps, Glow.SOLID, (pose, buf) -> {
                int n = 6;
                float cell = r / n;
                // Red never holds its shape: it shakes on its own grid.
                float shake = blue ? 0 : cell * 0.5f * Mth.sin((int) (t * 1.5f) * 2.7f);
                ball(pose, buf, r * (blue ? 1 : 1 + 0.08f * Mth.sin(t * 2.9f)), n, blue ? t : -t * 1.6f, blue ? 11 : 13, blue ? BLUE : RED, blue ? 0.5f : 0.1f, 0.7f);
                for (int i = 0; i < 40; i++) {
                    float k = (t * (blue ? 0.045f : 0.08f) + i * 0.618f) % 1f, y = 1 - 2 * ((i * 0.381f + 0.01f) % 1f), q = Mth.sqrt(1 - y * y);
                    float far = blue ? 3f - 2 * k : 1 + 1.9f * k, a = i * 2.39996f + (blue ? k * k * 5 : (int) (t / 3) * 1.1f);
                    float half = cell * (blue ? 0.25f + 0.3f * k : 0.6f * (1 - k));
                    cube(pose, buf, snap(Mth.cos(a) * q * far * r + shake, cell), snap(y * far * r * (blue ? 0.6f : 1), cell), snap(Mth.sin(a) * q * far * r, cell), half,
                            blue ? mix(BLUE.mid, BLUE.core, k) : mix(RED.core2, RED.mid, k), 63);
                }
            });
        });
    }

    private static void at(PoseStack ps, Vec3 cam, Vec3 where, Runnable what) {
        ps.pushPose();
        ps.translate(where.x - cam.x, where.y - cam.y, where.z - cam.z);
        what.run();
        ps.popPose();
    }

    private static float snap(float v, float cell) {
        return Math.round(v / cell) * cell;
    }

    /** Lightning, a cube at a time, one step along one axis at each. */
    private static void bolt(PoseStack.Pose pose, VertexConsumer buf, Random rnd, float r, float cell, int light, int spark) {
        Vec3 d = way(rnd);
        float step = cell * 0.8f;
        float[] p = {snap((float) d.x * r, step), snap((float) d.y * r, step), snap((float) d.z * r, step)};
        double[] w = {d.x, d.y, d.z};
        int n = 18 + rnd.nextInt(16);
        for (int i = 0; i < n; i++) {
            cube(pose, buf, p[0], p[1], p[2], step * 0.62f * (1 - 0.55f * i / n), i % 4 == 3 ? spark : light, 63);
            double pick = rnd.nextDouble() * (Math.abs(w[0]) + Math.abs(w[1]) + Math.abs(w[2]));
            int axis = pick < Math.abs(w[0]) ? 0 : pick < Math.abs(w[0]) + Math.abs(w[1]) ? 1 : 2;
            // Now and then it jumps aside.
            if (rnd.nextInt(4) == 0) axis = rnd.nextInt(3);
            p[axis] += w[axis] >= 0 ? step : -step;
        }
    }

    /**
     * A ball of cubes {@code n} to its radius: a shell with cracks running over it ({@code open}: how much of the shell is
     * there, from about 3 whole to -3 none) round a core {@code core} of the radius wide.
     */
    private static void ball(PoseStack.Pose pose, VertexConsumer buf, float radius, int n, float t, long seed, Look look, float open, float core) {
        ball(pose, buf, radius, n, t, seed, look, open, core, 0);
    }

    /** As that, out of shape: lobes swelling and sinking all over it, by {@code wild} of the size it should be ({@code radius} is as far as they get). */
    static void ball(PoseStack.Pose pose, VertexConsumer buf, float radius, int n, float t, long seed, Look look, float open, float core, float wild) {
        int m = n + 1, side = 2 * m + 1;
        int[] cells = new int[side * side * side];
        float inner = n * core, thick = Math.min(n - 1.6f, n * 0.8f), f = 4.4f / n;
        for (int x = -n; x <= n; x++) {
            for (int y = -n; y <= n; y++) {
                // The cracks wind round it, each height at its own pace.
                float turn = t * 0.09f + y * f * 0.35f, cs = Mth.cos(turn), sn = Mth.sin(turn);
                for (int z = -n; z <= n; z++) {
                    float d = Mth.sqrt(x * x + y * y + z * z);
                    if (d > n + 0.3f) continue;
                    if (wild > 0 && d > 0.5f) {
                        float a = x / d, b = y / d, c = z / d;
                        float lobe = (Mth.sin(a * 3.1f + t * 0.23f + seed) + Mth.sin(b * 4.3f - t * 0.31f + c * 2) + Mth.sin(c * 3.7f + t * 0.19f - a * 2.6f)) / 2.2f;
                        d *= (1 + wild) / (1 + wild * Mth.clamp(lobe, -1, 1));
                        if (d > n + 0.3f) continue;
                    }
                    int col = 0;
                    if (d <= inner) col = d < inner - 1.5f ? look.core : (x * 7 + y * 13 + z * 5 + (int) (t / 3) & 3) == 0 ? look.core2 : look.core;
                    else if (d >= thick) {
                        float u = (x * cs - z * sn) * f, w = (x * sn + z * cs) * f, v = y * f;
                        float is = open + Mth.sin(u * 1.7f + seed) * 1.1f + Mth.sin(v * 2.3f - t * 0.11f + u) * 0.8f + Mth.sin(w * 1.9f + v * 1.3f + t * 0.07f) * 0.9f;
                        // The very outside is only there where the shell is thick: a ragged edge.
                        if (d > n - 0.7f) is -= 0.55f;
                        if (is > 0) col = is < 0.3f ? look.edge : is < 0.62f ? look.mid : (x * 3 + y * 5 + z * 11 & 3) == 0 ? look.deep : is < 1.6f ? look.thick : look.deep;
                    }
                    if (col != 0) cells[((x + m) * side + y + m) * side + z + m] = 0xFF000000 | col;
                }
            }
        }
        float cell = radius / n;
        int[] by = {side, -side, side * side, -side * side, 1, -1};
        for (int x = -n; x <= n; x++) {
            for (int y = -n; y <= n; y++) {
                for (int z = -n; z <= n; z++) {
                    int i = ((x + m) * side + y + m) * side + z + m, faces = 0;
                    if (cells[i] == 0) continue;
                    for (int k = 0; k < 6; k++) if (cells[i + by[k]] == 0) faces |= 1 << k;
                    if (faces != 0) cube(pose, buf, x * cell, y * cell, z * cell, cell / 2, cells[i], faces);
                }
            }
        }
    }

    public static int mix(int a, int b, float k) {
        int r = (int) Mth.lerp(k, a >> 16 & 255, b >> 16 & 255), g = (int) Mth.lerp(k, a >> 8 & 255, b >> 8 & 255), l = (int) Mth.lerp(k, a & 255, b & 255);
        return r << 16 | g << 8 | l;
    }

    /** How lit each side is: up, down, east, west, south, north. */
    private static final float[] LIT = {1f, 0.62f, 0.78f, 0.78f, 0.9f, 0.9f};

    /** While something is drawn that may well be all round the camera: where that is, from its middle. Cubes shrink away from it. */
    private static Vec3 lens;
    /** And how far off the pose's origin what is being drawn stands. */
    private static float sx, sy, sz;

    /** Draws with the camera {@code from} there. */
    static void seen(Vec3 from, Runnable what) {
        lens = from;
        try {
            what.run();
        } finally {
            lens = null;
        }
    }

    /** Draws that far off. */
    static void shifted(float x, float y, float z, Runnable what) {
        sx = x;
        sy = y;
        sz = z;
        try {
            what.run();
        } finally {
            sx = sy = sz = 0;
        }
    }

    static void cube(PoseStack.Pose pose, VertexConsumer buf, float x, float y, float z, float h, int rgb, int faces) {
        x += sx;
        y += sy;
        z += sz;
        if (lens != null) {
            float d = Mth.sqrt((float) lens.distanceToSqr(x, y, z)) - 1.5f;
            if (d < 0) return;
            h = Math.min(h, d * 0.07f);
        }
        float a = x - h, b = x + h, c = y - h, d = y + h, e = z - h, f = z + h;
        for (int k = 0; k < 6; k++) {
            if ((faces >> k & 1) == 0) continue;
            // What glows is lit nearly the same all round.
            float bright = Math.max(rgb >> 16 & 255, rgb & 255) / 255f * (rgb >> 8 & 255) / 255f, lit = Mth.lerp(bright * 0.6f, LIT[k], 1f);
            int col = 0xFF000000 | (int) ((rgb >> 16 & 255) * lit) << 16 | (int) ((rgb >> 8 & 255) * lit) << 8 | (int) ((rgb & 255) * lit);
            switch (k) {
                case 0 -> quad(pose, buf, col, a, d, e, a, d, f, b, d, f, b, d, e);
                case 1 -> quad(pose, buf, col, a, c, e, b, c, e, b, c, f, a, c, f);
                case 2 -> quad(pose, buf, col, b, c, e, b, d, e, b, d, f, b, c, f);
                case 3 -> quad(pose, buf, col, a, c, e, a, c, f, a, d, f, a, d, e);
                case 4 -> quad(pose, buf, col, a, c, f, b, c, f, b, d, f, a, d, f);
                default -> quad(pose, buf, col, a, c, e, a, d, e, b, d, e, b, c, e);
            }
        }
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer buf, int col, float... p) {
        for (int i = 0; i < 12; i += 3) buf.addVertex(pose, p[i], p[i + 1], p[i + 2]).setColor(col);
    }
}
