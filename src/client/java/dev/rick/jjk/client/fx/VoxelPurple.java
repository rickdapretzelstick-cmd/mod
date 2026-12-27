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
 * An experiment: Hollow Purple built out of cubes instead of light. Only a look (each player's own, {@code /jjkpurple}
 * swaps it with the ordinary one); the move itself is the same.
 *
 * <p>The mass is a ball on a grid: a white core under a shell of near-black cubes that keeps breaking open and closing
 * over it, magenta along every crack. Blue is cubes spiralling in, Red is cubes being thrown out. What it erases comes
 * apart into cubes of its own colour, is dragged in and turns purple.
 */
public final class VoxelPurple {
    private static final int MAX = 6000;
    private static final int WHITE = 0xFFF4FF, PINK = 0xFF9CFF, HOT = 0xFF38EB, MID = 0xA814B4, INK = 0x4A0650, DEEP = 0x1E0224;

    /** A ball's colours: its core, then its shell from the edge of a crack to the thick of it. */
    private record Look(int core, int core2, int edge, int mid, int thick, int deep) {}

    private static final Look PURPLE = new Look(WHITE, PINK, HOT, MID, INK, DEEP);
    private static final Look BLUE = new Look(0xF0FAFF, 0xA8DCFF, 0x62B4FF, 0x2C74F0, 0x1440B8, 0x0A2070);
    private static final Look RED = new Look(0xFFF2E0, 0xFFC080, 0xFF7038, 0xF02818, 0xA80C10, 0x5A0408);
    private static final Look FLASH = new Look(0xFFFFFF, WHITE, HOT, PINK, 0xFFE0FF, 0xFFFFFF);

    /** One loose cube. It turns from one colour to the other as it ages, and shrinks away at the end. */
    private static final class Bit {
        Vec3 pos, old, vel;
        final float size;
        final int from, to, life;
        int age;
        float gravity, drag = 0.94f;
        /** What drags it in, if anything. */
        Entity into;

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

    /** The last blast: a ball of block-sized cubes thrown open. */
    private static final class Blast {
        final Vec3 at;
        final float reach;
        int age;

        Blast(Vec3 at, float reach) {
            this.at = at;
            this.reach = reach;
        }
    }

    private static final List<Bit> BITS = new ArrayList<>();
    private static final List<Blast> BLASTS = new ArrayList<>();
    private static ClientLevel in;

    private VoxelPurple() {}

    public static boolean on() {
        return JJKConfig.get().client.voxelPurple;
    }

    public static void init() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, ctx) -> dispatcher.register(ClientCommands.literal("jjkpurple").executes(c -> {
            JJKConfig.get().client.voxelPurple = !on();
            JJKConfig.save();
            c.getSource().sendFeedback(Component.literal("Hollow Purple: " + (on() ? "voxels (test)" : "the usual one")));
            return 1;
        })));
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
                float k = s / 3.2f;
                long now = level.getGameTime();
                // The light in it is the ordinary one's: a white-out, the glow after it, and a beam up the middle of the pillar.
                Flashes.flash(pos, 4f * k, 34f * k, ClientFx.WHITE, 1f, 9, now);
                Flashes.flash(pos, 34f * k, 20f * k, ClientFx.PURPLE, 0.6f, 40, now + 5);
                Vec3 foot = ClientFx.groundBelow(level, pos);
                Flashes.beam(foot, foot.add(0, 110 * k, 0), 5f * k, ClientFx.PURPLE_LIGHT, 0.9f, 34, now + 1);
                if (near < 110) ScreenEffects.flash(0x90FFE8FF, 14);
                BLASTS.add(new Blast(pos, 20f * k));
                for (int i = 0; i < 420; i++) {
                    Vec3 d = way(r);
                    add(fall(new Bit(pos.add(d.scale(2 * k)), new Vec3(d.x, Math.abs(d.y) * 1.1 + 0.15, d.z).scale(0.5 + 1.1 * r.nextDouble()), 0.2f + 0.5f * r.nextFloat() * r.nextFloat(),
                            i % 4 == 0 ? WHITE : i % 4 == 1 ? PINK : HOT, i % 2 == 0 ? INK : DEEP, 34 + r.nextInt(34), r.nextInt(3)), 0.045f));
                }
                wave(level, pos, k, r);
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
                ClientFx.distanceShake(pos, 70, 0.6f);
                if (near < 40) ScreenEffects.impact(4);
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    /** Cubes hopping out of the ground, ring after ring, further and further out. */
    private static void wave(ClientLevel level, Vec3 pos, float k, Random r) {
        for (int w = 2; w < 15; w++) {
            int n = 10 + w * 5;
            for (int i = 0; i < n; i++) {
                double a = Mth.TWO_PI * (i + r.nextDouble() * 0.6) / n, d = w * 1.35 * k;
                Vec3 at = new Vec3(pos.x + Math.cos(a) * d, pos.y, pos.z + Math.sin(a) * d);
                Vec3 g = ClientFx.groundBelow(level, at);
                // Over a drop there is no ground to come out of.
                if (Math.abs(g.y - pos.y) > 9) continue;
                add(fall(new Bit(g.add(0, 0.1, 0), new Vec3(Math.cos(a) * 0.05, 0.34 - 0.012 * w, Math.sin(a) * 0.05), 0.75f - 0.025f * w, w % 3 == 0 ? WHITE : HOT, INK,
                        15, w), 0.045f));
            }
        }
    }

    private static void ring(Vec3 at, Vec3 dir, float radius, double speed, int n, float size, int from, int to, int life, int delay, Random r) {
        Vec3 u = dir.cross(Math.abs(dir.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize(), v = dir.cross(u);
        for (int i = 0; i < n; i++) {
            double a = Mth.TWO_PI * i / n;
            Vec3 out = u.scale(Math.cos(a)).add(v.scale(Math.sin(a)));
            add(new Bit(at.add(out.scale(radius)), out.scale(speed * (0.8 + 0.4 * r.nextDouble())), size * (0.6f + 0.7f * r.nextFloat()), from, to, life + r.nextInt(5), delay));
        }
    }

    private static Bit fall(Bit b, float gravity) {
        b.gravity = gravity;
        b.drag = 0.97f;
        return b;
    }

    private static void add(Bit b) {
        if (BITS.size() < MAX) BITS.add(b);
    }

    private static Vec3 way(Random r) {
        double y = r.nextDouble() * 2 - 1, a = r.nextDouble() * Mth.TWO_PI, q = Math.sqrt(1 - y * y);
        return new Vec3(Math.cos(a) * q, y, Math.sin(a) * q);
    }

    public static void tick(Minecraft mc) {
        if (mc.level != in) {
            BITS.clear();
            BLASTS.clear();
            in = mc.level;
        }
        if (mc.level == null) return;
        BLASTS.removeIf(b -> ++b.age > 48);
        BITS.removeIf(b -> {
            b.old = b.pos;
            if (++b.age <= 0) return false;
            if (b.into != null && !b.into.isRemoved()) {
                Vec3 to = b.into.position().add(0, 0.75, 0).subtract(b.pos);
                if (to.lengthSqr() < 1.5) return true;
                b.vel = b.vel.scale(0.7).add(to.normalize().scale(0.35 + 0.06 * b.age)).add(b.into.getDeltaMovement().scale(0.25));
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
        for (var cast : ClientState.CASTS.entrySet()) {
            if (cast.getValue().ability().equals(HollowPurpleAbility.ID) && mc.level.getEntity(cast.getKey()) instanceof Entity e) heave(mc, e, cast.getValue().phase());
        }
        for (Entity e : mc.level.entitiesForRendering()) if (e instanceof HollowPurpleEntity p) flying(mc.level, p);
    }

    /** While he makes it: the ground round him comes up in cubes, harder the further along he is, and the light goes. */
    private static void heave(Minecraft mc, Entity user, int phase) {
        if (phase < HollowPurpleAbility.PHASE_FUSION || phase > HollowPurpleAbility.PHASE_CHARGED) return;
        Random r = new Random();
        boolean held = phase == HollowPurpleAbility.PHASE_CHARGED;
        for (int i = 0; i < (held ? 16 : 7); i++) {
            double a = r.nextDouble() * Mth.TWO_PI, d = 2 + 5 * r.nextDouble();
            Vec3 g = ClientFx.groundBelow(mc.level, user.position().add(Math.cos(a) * d, 1.2, Math.sin(a) * d));
            BlockPos b = BlockPos.containing(g.add(0, -0.5, 0));
            int c = mc.level.getBlockState(b).getMapColor(mc.level, b).col;
            Bit bit = new Bit(g, new Vec3(-Math.sin(a) * 0.06, 0.08 + 0.1 * r.nextDouble(), Math.cos(a) * 0.06), 0.08f + 0.2f * r.nextFloat() * r.nextFloat(), c == 0 ? 0x808080 : c, i % 3 == 0 ? PINK : HOT, 22 + r.nextInt(12), 0);
            bit.gravity = -0.004f;
            bit.drag = 1;
            add(bit);
        }
        if (mc.player != null && mc.player.distanceTo(user) < 12) {
            ScreenEffects.tint(held ? 0x50280038 : 0x30280038, 3);
            if (held && user == mc.player) ScreenEffects.shake(0.18f, 3);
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
            float t = b.age + partial, grow = 1 - (float) Math.pow(1 - Math.min(1, t / 9f), 3), gone = Mth.clamp((t - 10) / 36f, 0, 1);
            float rad = b.reach * (0.15f + 0.85f * grow) * (1 + 0.12f * gone);
            // From inside it there would only be a wall of cubes: the flash does that job.
            if (cam.distanceTo(b.at) < rad * 1.15) continue;
            ps.pushPose();
            ps.translate(b.at.x - cam.x, b.at.y - cam.y, b.at.z - cam.z);
            int n = 17;
            float open = t < 5 ? 3f : Mth.lerp(gone, 0.55f, -2.6f);
            Look look = t < 5 ? FLASH : PURPLE;
            c.submitCustomGeometry(ps, Glow.SOLID, (pose, buf) -> ball(pose, buf, rad, n, t * 0.6f, 7, look, open, gone < 0.35f ? 0.8f * (1 - gone * 2.2f) : 0));
            ps.popPose();
        }
        if (BITS.isEmpty()) return;
        ps.pushPose();
        c.submitCustomGeometry(ps, Glow.SOLID, (pose, buf) -> {
            for (Bit b : BITS) {
                if (b.age < 0) continue;
                float k = Mth.clamp((b.age + partial) / b.life, 0, 1), h = b.size / 2 * Math.min(1, (1 - k) * 2.2f);
                if (h < 0.004f) continue;
                Vec3 p = b.old.lerp(b.pos, partial);
                // Small when it comes past the eye: nothing blocks the view.
                h *= (float) Mth.clamp((p.distanceTo(cam) - 1.2) / 5, 0, 1);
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
        if (going.lengthSqr() > 1e-4) crown(c, ps, going.normalize(), r, r / 11, t, Math.min(1, t / 7f));
    }

    /** A ring of cubes stood up behind the mass, square on to where it is going, and the star of rays through it ({@code k}: how far out it has come). */
    private static void crown(SubmitNodeCollector c, PoseStack ps, Vec3 dir, float r, float cell, float t, float k) {
        Vec3 u = dir.cross(Math.abs(dir.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize(), v = dir.cross(u);
        c.submitCustomGeometry(ps, Glow.SOLID, (pose, buf) -> {
            int n = 72;
            for (int ring = 0; ring < 2; ring++) {
                float d = r * (ring == 0 ? 2.1f : 2.75f) * k, turn = t * (ring == 0 ? 0.05f : -0.035f);
                for (int i = 0; i < n; i++) {
                    // Broken into arcs, that run round it.
                    if (ring == 1 && i % 12 > 6) continue;
                    float a = Mth.TWO_PI * i / n + turn, beat = 0.75f + 0.45f * Mth.sin(i * 0.52f - t * 0.6f);
                    spot(pose, buf, u, v, dir, Mth.cos(a) * d, Mth.sin(a) * d, -r * 0.3f, cell * (ring == 0 ? 0.62f : 0.4f) * beat, i % 6 == 0 ? WHITE : beat > 0.9f ? HOT : MID);
                }
            }
            for (int ray = 0; ray < 8; ray++) {
                float a = Mth.TWO_PI * ray / 8 + t * 0.02f, far = (ray % 2 == 0 ? 3.7f : 2.5f) * k * (0.9f + 0.1f * Mth.sin(t * 0.9f + ray));
                for (int i = 0; i < 16; i++) {
                    float q = i / 15f, d = r * Mth.lerp(q, 1.05f, Math.max(1.05f, far));
                    spot(pose, buf, u, v, dir, Mth.cos(a) * d, Mth.sin(a) * d, -r * 0.3f, cell * 0.75f * (1 - 0.8f * q), q < 0.3f ? WHITE : q < 0.6f ? PINK : HOT);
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
            for (int i = 0; i < bolts; i++) bolt(pose, buf, rnd, r, cell);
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
                    crown(c, ps, look, r, r / 9, t, Math.min(1, phaseAge / 6f));
                });
            }
            default -> {}
        }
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
    private static void bolt(PoseStack.Pose pose, VertexConsumer buf, Random rnd, float r, float cell) {
        Vec3 d = way(rnd);
        float step = cell * 0.8f;
        float[] p = {snap((float) d.x * r, step), snap((float) d.y * r, step), snap((float) d.z * r, step)};
        double[] w = {d.x, d.y, d.z};
        int n = 18 + rnd.nextInt(16);
        for (int i = 0; i < n; i++) {
            cube(pose, buf, p[0], p[1], p[2], step * 0.62f * (1 - 0.55f * i / n), i % 4 == 3 ? HOT : WHITE, 63);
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

    private static int mix(int a, int b, float k) {
        int r = (int) Mth.lerp(k, a >> 16 & 255, b >> 16 & 255), g = (int) Mth.lerp(k, a >> 8 & 255, b >> 8 & 255), l = (int) Mth.lerp(k, a & 255, b & 255);
        return r << 16 | g << 8 | l;
    }

    /** How lit each side is: up, down, east, west, south, north. */
    private static final float[] LIT = {1f, 0.62f, 0.78f, 0.78f, 0.9f, 0.9f};

    private static void cube(PoseStack.Pose pose, VertexConsumer buf, float x, float y, float z, float h, int rgb, int faces) {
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
