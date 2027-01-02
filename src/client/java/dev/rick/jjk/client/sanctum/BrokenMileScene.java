package dev.rick.jjk.client.sanctum;

import dev.rick.jjk.client.render.Pixels;
import dev.rick.jjk.client.fx.Puffs;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.rick.jjk.JJK;
import dev.rick.jjk.client.anim.AnimLibrary;
import dev.rick.jjk.client.anim.AnimPlayer;
import dev.rick.jjk.client.anim.Clip;
import dev.rick.jjk.client.anim.PoseFrame;
import dev.rick.jjk.client.render.Glow;
import dev.rick.jjk.client.render.RikaRenderer;
import dev.rick.jjk.firstdeath.Keepsakes;
import dev.rick.jjk.firstdeath.Thought;
import dev.rick.jjk.registry.ModSounds;
import dev.rick.jjk.sanctum.BrokenMile;
import dev.rick.jjk.sanctum.Script;
import dev.rick.jjk.sanctum.Stage;
import dev.rick.jjk.client.render.RikaScene;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;

import static dev.rick.jjk.sanctum.BrokenMile.*;

/**
 * What moves in "Lamps for the Bend": the lanterns, the van and its headlights, the ring on the road, Rika, and two shadows. Drawn, or
 * stood on this screen only: the road itself is never touched. The accident is not shown: there is a light, and then nothing.
 */
final class BrokenMileScene extends Scene {
    static final Scene IT = new BrokenMileScene();

    /** The van (tools/gen_van.py): its paint, and its lamps. */
    private static final RenderType PAINT = RenderTypes.entityCutout(JJK.id("textures/entity/sanctum/van.png")),
            SHINE = RenderTypes.entityTranslucentEmissive(JJK.id("textures/entity/sanctum/van_glow.png")),
            CUBES = RenderTypes.entityCutout(JJK.id("textures/entity/sanctum/voxel_van.png")),
            CUBES_SHINE = RenderTypes.entityTranslucentEmissive(JJK.id("textures/entity/sanctum/voxel_van_glow.png")),
            RIKA = RenderTypes.entityCutout(RikaRenderer.TEXTURE),
            SHADOW = RenderTypes.entityTranslucent(JJK.id("textures/entity/sanctum/two_shadows.png"));
    /** The lanterns, from the nearest to where they kneel outward; the third is the last one, across the road. */
    private static final int[][] LAMPS = {{-3, 0}, {-9, 0}, {-3, 9}, {3, 0}, {9, 0}, {15, 1}, {20, 5}, {25, 12}};
    /** How far over the stopped van leans (radians). */
    private static final float LEAN = 0.03f;
    /** Where the headlights' light has been put. */
    private final List<int[]> lit = new ArrayList<>();

    private BrokenMileScene() {}

    // ---------------------------------------------------------------- drawn

    @Override
    void render(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, float t) {
        Vec3 van = van(t);
        if (van != null) drawVan(c, ps, cam, level, s, van, vanTurn(t), t);
        if (t >= ROLL + 8 && t < FOUND - 2) {
            Vec3 at = ring(t), next = ring(t + 0.5f);
            float flat = flat(t), way = (float) Math.atan2(next.z - at.z, next.x - at.x), roll = (float) at.distanceTo(new Vec3(-11.2, 0, 6.6)) / 0.17f;
            if (t > ROLL + 82) roll = 30 + (t - ROLL - 82) * 0.45f * (1 - flat);
            if (t > ROLL + 138) way = 0.7f;
            Quaternionf turn = new Quaternionf().rotationY(-way).rotateX(flat * (float) Math.PI / 2).rotateZ(-roll);
            ScenePieces.item(c, ps, cam, level, s, new ItemStack(Keepsakes.of(Thought.YUTA)), at.add(0, 0.17 * (1 - flat) + 0.03, 0), turn, 0.42f);
        }
        if (t >= WAITS + 14 && t < SHADOWS) drawRika(c, ps, cam, s, t);
        if (t > SHADOWS + 16) shadows(c, ps, cam, s, Mth.clamp((t - SHADOWS - 20) / 50, 0, 1));
    }

    /** Rika as she is everywhere else in the game ({@link RikaRenderer}), whole, in this scene's own two clips. */
    private static void drawRika(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stage s, float t) {
        Clip loom = AnimLibrary.get("mile_rika_loom"), bend = AnimLibrary.get("mile_rika_bend");
        if (loom == null || bend == null) return;
        AnimPlayer clips = new AnimPlayer();
        clips.play(loom, 1);
        clips.advance((Math.min(t, OPEN) - WAITS) * 50);
        if (t > OPEN) {
            clips.play(bend, 1);
            clips.advance((t - OPEN) * 50);
        }
        // (Newly cursed, she has the face he first sees her with: what is under it waits for Pure Love.)
        RikaScene.draw(c, ps, cam, -103, clips.sample(new PoseFrame()), s.at(rika(t)), s.yaw() + rikaYaw(t), 1, 0, t, RIKA, RIKA, LightCoordsUtil.FULL_BRIGHT, 0xFFFFFFFF);
    }

    private static void drawVan(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, Vec3 at, float turn, float t) {
        boolean cubes = dev.rick.jjk.client.fx.Voxels.on();
        SceneMesh m = SceneMesh.get(cubes ? "voxel_van" : "van");
        RenderType paint = cubes ? CUBES : PAINT, shine = cubes ? CUBES_SHINE : SHINE;
        BlockPos p = BlockPos.containing(s.at(at.add(0, 1.4, 0)));
        int light = LightCoordsUtil.pack(level.getBrightness(LightLayer.BLOCK, p), level.getBrightness(LightLayer.SKY, p));
        Vec3 o = s.at(at);
        // (It rocks on its springs, a little, when it has only just stopped.)
        float rock = t >= ROLL ? 0 : 0.012f * Mth.sin(t * 0.9f), spun = t >= ROLL ? 0 : t * 0.375f / 0.36f;
        ps.pushPose();
        ps.translate(o.x - cam.x, o.y - cam.y, o.z - cam.z);
        ps.rotate(new Quaternionf().rotationY((float) Math.toRadians(-s.yaw() - turn)).rotateX(t >= ROLL ? LEAN : 0).rotateZ(rock));
        c.submitCustomGeometry(ps, paint, (pose, b) -> m.put(pose, b, "van", SceneMesh.OUT, 0, false, 99, i -> light));
        c.submitCustomGeometry(ps, shine, (pose, b) -> {
            m.put(pose, b, "van", SceneMesh.LIT, 0, false, 99, i -> light);
        });
        // (Where one looks from, as the van has it.)
        double a = Math.toRadians(s.yaw() + turn), dx = cam.x - o.x, dz = cam.z - o.z;
        Vec3 eye = new Vec3(dx * Math.cos(a) + dz * Math.sin(a), cam.y - o.y, -dx * Math.sin(a) + dz * Math.cos(a));
        // (Not the game's lightning: that hides whatever light or shadow is drawn behind it later.)
        c.order(2).submitCustomGeometry(ps, Glow.ADDITIVE, (pose, b) -> beams(pose, Pixels.of(b, 0.28f, 0.3f), eye, t >= ROLL ? LEAN : 0));
        for (float x : new float[] {-1.45f, 1.5f}) for (int e = -1; e <= 1; e += 2) {
            ps.pushPose();
            ps.translate(x, 0.36f, e * 0.96f);
            ps.rotate(new Quaternionf().rotationZ(-spun));
            c.submitCustomGeometry(ps, paint, (pose, b) -> m.put(pose, b, "wheel", SceneMesh.OUT, 0, false, 99, i -> light));
            ps.popPose();
        }
        ps.popPose();
    }

    /** What its lamps throw: a pool on the wet road, a cone from each, a glare for whoever looks into them. All of it fades to nothing. */
    private static void beams(PoseStack.Pose p, VertexConsumer b, Vec3 eye, float lean) {
        for (int e = -1; e <= 1; e += 2) {
            Vec3 lamp = new Vec3(2.4, 0.78, e * 0.66), end = new Vec3(11, 0.35, e * 1.2);
            for (int i = 0; i < 9; i++) {
                double a = Math.PI * i / 9;
                Vec3 out = new Vec3(0, Math.sin(a), Math.cos(a));
                for (int side = -1; side <= 1; side += 2) fade(p, b, lamp, 0.10f, lamp.add(out.scale(0.14 * side)), end.add(out.x, out.y * 1.1 * side, out.z * 1.7 * side), end, 0);
            }
            for (int side = -1; side <= 1; side += 2) {
                // (One pool a hair above the other: level with each other they would flicker where they cross.)
                double y = e < 0 ? 0.025 : 0.04;
                Vec3 near = flatly(2.7, y, e * 0.6, lean), mid = flatly(6, y, e * 0.8, lean), far = flatly(12.5, y, e, lean);
                pool(p, b, side, near, 0.10f, flatly(2.7, y, e * 0.6 + side * 0.7, lean), flatly(6, y, e * 0.8 + side * 1.7, lean), mid, 0.34f);
                pool(p, b, side, mid, 0.34f, flatly(6, y, e * 0.8 + side * 1.7, lean), flatly(12.5, y, e + side * 2.3, lean), far, 0);
            }
            Vec3 to = eye.subtract(lamp).normalize(), right = to.cross(new Vec3(0, 1, 0)).normalize(), up = right.cross(to);
            // (Full on from in front, gone from the side.)
            float on = (float) Mth.clamp(to.x * 1.3, 0, 1);
            Vec3 at = lamp.add(to.scale(0.12));
            for (float[] ring : new float[][] {{0.32f, 0.95f}, {1.25f, 0.42f}}) for (int i = 0; i < 20; i++) {
                double a0 = Math.PI * 2 * i / 20, a1 = Math.PI * 2 * (i + 1) / 20;
                fade(p, b, at, ring[1] * on, at.add(right.scale(Math.cos(a0) * ring[0])).add(up.scale(Math.sin(a0) * ring[0])), at.add(right.scale(Math.cos(a1) * ring[0])).add(up.scale(Math.sin(a1) * ring[0])), at, ring[1] * on);
            }
        }
    }

    /** A point {@code y} over the road, as the van has it: the road doesn't lean when the van does. */
    private static Vec3 flatly(double x, double y, double z, float lean) {
        return new Vec3(x, y + z * Math.tan(lean), z);
    }

    /** The same lying on the road, seen from above only (its two sides would flicker through each other). */
    private static void pool(PoseStack.Pose p, VertexConsumer b, int side, Vec3 v0, float a0, Vec3 v1, Vec3 v2, Vec3 v3, float a3) {
        Vec3[] v = {v0, v1, v2, v3};
        float[] a = {a0, 0, 0, a3};
        for (int k = 0; k < 4; k++) {
            int i = side > 0 ? k : 3 - k;
            b.addVertex(p, (float) v[i].x, (float) v[i].y, (float) v[i].z).setColor(255, 240, 208, Math.round(255 * a[i]));
        }
    }

    /** Light added to what is there, seen from both sides: so bright at the first and last corner, none at the two between. */
    private static void fade(PoseStack.Pose p, VertexConsumer b, Vec3 v0, float a0, Vec3 v1, Vec3 v2, Vec3 v3, float a3) {
        Vec3[] v = {v0, v1, v2, v3};
        float[] a = {a0, 0, 0, a3};
        for (int k = 0; k < 8; k++) {
            int i = k < 4 ? k : 7 - k;
            b.addVertex(p, (float) v[i].x, (float) v[i].y, (float) v[i].z).setColor(255, 240, 208, Math.round(255 * a[i]));
        }
    }

    /** On the road before them, long: theirs, and the one hand in hand with it. */
    private static void shadows(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stage s, float in) {
        Vec3 o = s.at(KNEES.x, 0.07, KNEES.z);
        float wide = 2.3f, x0 = -0.352f * wide, x1 = x0 + wide, z0 = -0.06f, z1 = z0 + 4.3f * (0.5f + 0.5f * in);
        int color = Math.round(235 * in) << 24 | 0xFFFFFF;
        ps.pushPose();
        ps.translate(o.x - cam.x, o.y - cam.y, o.z - cam.z);
        ps.rotate(new Quaternionf().rotationY((float) Math.toRadians(-s.yaw())));
        c.order(1).submitCustomGeometry(ps, SHADOW, (p, b) -> {
            float[][] q = {{x0, z0, 0, 1}, {x0, z1, 0, 0}, {x1, z1, 1, 0}, {x1, z0, 1, 1}};
            for (float[] v : q) b.addVertex(p, v[0], 0, v[1]).setColor(color).setUv(v[2], v[3]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(p, 0, 1, 0);
        });
        ps.popPose();
    }

    // ---------------------------------------------------------------- stood and sounded, tick by tick

    private static void lamp(ClientLevel level, Stage s, int i, boolean on) {
        int x = LAMPS[i][0], z = LAMPS[i][1];
        BlockState b = SanctumClient.there(level, s, x, 1, z);
        if (b.hasProperty(BlockStateProperties.LIT)) SanctumClient.set(level, s, x, 1, z, b.setValue(BlockStateProperties.LIT, on));
        // (And a glow about it, so that a small lamp on a dark road is worth the walk.)
        for (int dz : new int[] {-1, 1}) if (SanctumClient.there(level, s, x, 2, z + dz).isAir()) SanctumClient.set(level, s, x, 2, z + dz, on ? Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 13) : null);
    }

    private static void light(ClientLevel level, Stage s, int i) {
        lamp(level, s, i, true);
        ScenePieces.play(level, s, LAMPS[i][0], 1.3, LAMPS[i][1], ModSounds.get("real_ignite"), 0.5f, 1.25f);
        ScenePieces.play(level, s, LAMPS[i][0], 1.3, LAMPS[i][1], ModSounds.get("real_latch"), 0.8f, 1);
    }

    /** When it was still a road, and nothing had gone into its rail. */
    private static void before(ClientLevel level, Stage s) {
        for (int x = -18; x <= -11; x++) for (int z = -3; z <= 4; z++) for (int y = 0; y <= 3; y++) if (!SanctumClient.there(level, s, x, y, z).isAir()) SanctumClient.set(level, s, x, y, z, Blocks.AIR.defaultBlockState());
        BlockState rail = Blocks.IRON_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.FACING, Direction.fromYRot(180 + s.yaw())).setValue(TrapDoorBlock.OPEN, true);
        for (int x = -18; x <= -11; x++) SanctumClient.set(level, s, x, 0, 0, rail);
        BlockState tar = Blocks.CONCRETE.gray().defaultBlockState();
        for (int x = -26; x <= 26; x++) for (int z = 0; z <= 25; z++) {
            if (Math.abs(z - road(x)) > 5.2) continue;
            BlockState top = SanctumClient.there(level, s, x, -1, z), on = SanctumClient.there(level, s, x, 0, z);
            if (top.is(Blocks.COARSE_DIRT) || top.is(Blocks.MOSS_BLOCK) || top.is(Blocks.DYED_TERRACOTTA.black()) || top.is(Blocks.CRACKED_DEEPSLATE_TILES)) SanctumClient.set(level, s, x, -1, z, tar);
            if (on.is(Blocks.SHORT_GRASS) || on.is(Blocks.FERN)) SanctumClient.set(level, s, x, 0, z, Blocks.AIR.defaultBlockState());
        }
    }

    private void headlights(ClientLevel level, Stage s, float t) {
        for (int[] p : lit) SanctumClient.set(level, s, p[0], 1, p[1], null);
        lit.clear();
        Vec3 van = van(t);
        if (van == null) return;
        double a = Math.toRadians(vanTurn(t));
        for (int i = 0; i < 4; i++) {
            double d = 3.2 + i * 2.2;
            int x = Mth.floor(van.x + d * Math.cos(a) + 0.5), z = Mth.floor(van.z + d * Math.sin(a) + 0.5);
            if (Math.abs(x) > 26 || z > 24 || !SanctumClient.there(level, s, x, 1, z).isAir()) continue;
            SanctumClient.set(level, s, x, 1, z, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 15 - i * 2));
            lit.add(new int[] {x, z});
        }
    }

    @Override
    void tick(ClientLevel level, Stage s, int was, int t) {
        if (at(was, t, 0)) {
            lit.clear();
            before(level, s);
            for (int i = 0; i < LAMPS.length; i++) lamp(level, s, i, i > 2);
        }
        if (at(was, t, 38)) light(level, s, 1);
        if (at(was, t, 42)) light(level, s, 0);
        if (at(was, t, RUN + 48)) light(level, s, 2);
        if (t >= BEND && t < GLARE + 20 || at(was, t, ROLL)) headlights(level, s, t);
        // After: every light on the road is out, and the van is in the rail.
        if (at(was, t, ROLL)) {
            for (int i = 0; i < LAMPS.length; i++) lamp(level, s, i, false);
            for (int x = -18; x <= -12; x++) for (int z = -3; z <= 0; z++) for (int y = 0; y <= 3; y++) SanctumClient.set(level, s, x, y, z, null);
        }
        // All of them; and further down the bend than there ever were any.
        for (int i = 0; i < LAMPS.length; i++) if (at(was, t, TAKEN + 4 + i * 7)) {
            lamp(level, s, i, true);
            ScenePieces.play(level, s, LAMPS[i][0], 1.3, LAMPS[i][1], ModSounds.get("real_latch"), 1.3f, 0.8f + i * 0.06f);
            ScenePieces.note(level, ear(), ModSounds.get("real_note_chime"), TUNE[i], 0.5f);
        }
        sounds(level, s, was, t);
        var rnd = level.getRandom();
        if (t >= WAITS + 6 && t < SHADOWS) {
            Vec3 d = t < WAITS + 16 ? new Vec3(-3.8, 0, 3.9) : rika(t);
            for (int i = 0; i < 4; i++) {
                Vec3 at = s.at(d.x + rnd.nextGaussian() * 0.45, 0.1 + rnd.nextFloat() * (i < 2 ? 0.2 : 2.6 + Math.min(0, d.y)), d.z + rnd.nextGaussian() * 0.4);
                Puffs.add(level, i == 0 ? ParticleTypes.SMOKE : new DustParticleOptions(rnd.nextInt(6) == 0 ? 0xB06A94 : 0x14101E, 1.3f), at.x, at.y, at.z, 0, 0.02, 0);
            }
        }
        if (t >= TAKEN + 4) for (int i = 0; i < 3; i++) {
            Vec3 at = s.at(-5 + rnd.nextGaussian() * 7, 3 + rnd.nextFloat() * 4, 4 + rnd.nextGaussian() * 5);
            Puffs.add(level, ParticleTypes.CHERRY_LEAVES, at.x, at.y, at.z, 0, -0.02, 0);
        }
    }

    private static Vec3 ear() {
        return Minecraft.getInstance().gameRenderer.mainCamera().position();
    }

    private static final int[] TUNE = {6, 10, 13, 18, 17, 13, 15, 22};

    private static void sounds(ClientLevel level, Stage s, int was, int t) {
        Vec3 h = BrokenMile.SCRIPT.hero(t), w = her(t);
        if ((t < 26 || t >= 52 && t < 78) && t % 8 == 0) ScenePieces.play(level, s, h.x, 0, h.z, ModSounds.get("real_step_stone"), 0.35f, 1);
        if (t >= RUN && t < RUN + 34 && t % 4 == 0 || t >= CROSS && t < CROSS + 18 && t % 5 == 0) ScenePieces.play(level, s, w.x, 0, w.z, ModSounds.get("real_step_earth"), 0.6f, 1.2f);
        if (t >= KNEEL && t < KNEEL + 16 && t % 4 == 0) ScenePieces.play(level, s, h.x, 0, h.z, ModSounds.get("real_step_earth"), 0.8f, 0.9f);
        // Their tune, small, while there are two of them. It stops in the middle.
        if (t < CROSS && t % 10 == 0) {
            ScenePieces.note(level, ear(), ModSounds.get("real_note_chime"), TUNE[t / 10 % TUNE.length], 0.3f);
            if (t % 40 == 0) ScenePieces.note(level, ear(), ModSounds.get("real_note_keys"), TUNE[t / 40 % 4] - 5, 0.35f);
        }
        // The engine, nearer; the horn; the tyres. One sound.
        if (t >= BEND && t < HIT && t % 4 == 0) {
            float k = (t - BEND) / (float) (HIT - BEND);
            Vec3 v = van(Math.min(t, GLARE + 17));
            ScenePieces.play(level, s, v.x, 1, v.z, ModSounds.get("real_drone"), 0.5f + k, 0.6f + 0.3f * k);
        }
        if (at(was, t, CROSS + 8) || at(was, t, CROSS + 20)) for (int n : new int[] {6, 10}) ScenePieces.note(level, ear(), ModSounds.get("real_note_bass"), n, 0.7f);
        if (t >= GLARE + 6 && t < HIT && t % 5 == 0) ScenePieces.play(level, s, 0, 1, 4.5, ModSounds.get("real_slide_stone"), 1.3f, 1.9f);
        if (at(was, t, HIT)) ScenePieces.play(level, s, -4, 1, 4, ModSounds.get("real_bell"), 1.6f, 0.5f);
        // The ring: quicker as it comes down.
        if (t >= ROLL + 8 && t < ROLL + 146) {
            int gap = t < ROLL + 82 ? 7 : t < ROLL + 110 ? 5 : t < ROLL + 130 ? 3 : 2;
            Vec3 r = ring(t);
            if (t % gap == 0) ScenePieces.play(level, s, r.x, 0, r.z, ModSounds.get("real_shimmer"), 0.7f, 1.7f);
        }
        if (at(was, t, ROLL + 146)) ScenePieces.play(level, s, RING.x, 0, RING.z, ModSounds.get("real_shimmer"), 1, 1.8f);
        if (at(was, t, FOUND - 2)) ScenePieces.play(level, s, RING.x, 0, RING.z, ModSounds.get("real_shimmer"), 1, 1.2f);
        // What waits: two beats, and again.
        if (t >= WAITS + 10 && t < TAKEN && (t % 34 == 0 || t % 34 == 7)) ScenePieces.play(level, s, -3.8, 1, 3.9, ModSounds.get("real_heart"), 0.9f, 0.7f);
        if (at(was, t, WAITS + 14)) ScenePieces.play(level, s, -3.8, 1, 3.9, ModSounds.get("rika_summon"), 1, 0.8f);
        if (at(was, t, TAKEN + 6)) ScenePieces.play(level, s, -3.8, 2, 3.9, ModSounds.get("rika_voice"), 0.8f, 1);
        if (at(was, t, TAKEN)) ScenePieces.play(level, s, -4.6, 1, 3.9, ModSounds.get("real_shimmer"), 1.4f, 0.6f);
        if (t >= TAKEN + 64 && t < END - 20 && t % 14 == 0) {
            int n = TUNE[(t - TAKEN) / 14 % TUNE.length];
            ScenePieces.note(level, ear(), ModSounds.get("real_note_chime"), n, 0.4f);
            ScenePieces.note(level, ear(), ModSounds.get("real_note_keys"), n - 5, 0.4f);
        }
    }

    // ---------------------------------------------------------------- the people, the hours, the shots

    private static final List<Script.Cue> HER = List.of(new Script.Cue(0, "line_stroll"), new Script.Cue(26, "mile_light"), new Script.Cue(54, "line_stroll"), new Script.Cue(74, "line_wait"),
            new Script.Cue(GIVE, "mile_take"), new Script.Cue(RUN, "mile_skip"), new Script.Cue(RUN + 34, "mile_light"), new Script.Cue(CROSS, "mile_skip"), new Script.Cue(CROSS + 18, "mile_turned"));

    @Override
    List<Person> people() {
        return List.of(new Person("mile_her", true, BrokenMile::her, BrokenMile::herYaw, HER, t -> t >= GIVE + 53 && t < RUN + 4 ? hers() : ItemStack.EMPTY));
    }

    private static ItemStack hers() {
        return new ItemStack(Keepsakes.of(Thought.YUTA));
    }

    @Override
    ItemStack holding(float t) {
        return t >= FOUND - 2 || t >= GIVE + 15 && t < GIVE + 53 ? hers() : ItemStack.EMPTY;
    }

    @Override
    long hour(float t) {
        return t < HIT ? 12900 : 18000;
    }

    @Override
    Sky sky(float t) {
        if (t < HIT) {
            // (The last of the daylight goes while they stand there.)
            return t < RUN ? new Sky(0xE58C78, 0x3B4274, 0xFFC0A8, 0.52f) : new Sky(0xA8667A, 0x262C54, 0xC8A4C0, 0.4f);
        }
        return t < TAKEN ? new Sky(0x222A44, 0x0A0D1C, 0x9CAAD8, 0.42f) : new Sky(0x2A2140, 0x0B0C1E, 0xB0A6D8, 0.44f);
    }

    @Override
    float rain(float t) {
        if (t < HIT) return Mth.clamp((t - 30) / 200, 0, 0.4f);
        return t < WAITS ? 0.6f : 0.6f * (1 - Mth.clamp((t - OPEN) / 60, 0, 1));
    }

    private static Vec3 v(double x, double y, double z) {
        return new Vec3(x, y, z);
    }

    @Override
    void shots(SanctumCamera.Cut cut) {
        // Dusk. A lantern each; then face to face, and his hand, and hers.
        cut.to(56, 56, k -> cut.f(v(-12.9 + 0.5 * k, 1.75, 0.95), v(-5.2, 1.15, -1.0)));
        cut.to(GIVE, 48, k -> cut.f(v(-5.7, 1.65, 2.5 - 0.3 * k), v(-5.7, 1.3, -1.3)));
        cut.to(GIVE + 54, 44, k -> cut.f(v(-5.2, 1.6, 0.35 - 0.1 * k), v(-5.75, 1.25, -1.3)));
        cut.to(RUN, 46, k -> cut.f(v(-7.1, 1.75, -0.5 + 0.1 * k), v(-4.95, 1.5, -1.3)));
        // "One more!"
        cut.to(BEND + 4, 56, k -> cut.f(v(-7.7 + 0.2 * k, 1.95, -2.7), v(-4.4 + 0.6 * k, 1.05, 3 + 3 * k)));
        cut.to(GLARE - 6, 52, k -> cut.f(v(-9.6 + 0.6 * k, 0.75, 5.6), v(4, 1.15, 5.4)));
        cut.to(HIT, 44, k -> cut.f(v(-4.75, 1.6, 3.2 - 0.6 * k), v(-5.35, 1.5, 0.7)));
        // Nothing; and out of nothing, the ring.
        cut.to(ROLL, 50, k -> cut.f(v(-3.6, 0.35, 1.5), v(-8, 0.1, 5)));
        cut.to(ROLL + 92, 46, k -> {
            Vec3 r = ring(SanctumClient.now());
            return cut.f(v(-4.0, 0.36, 1.7), r.add(0, 0.12, 0));
        });
        cut.to(KNEEL, 40, k -> cut.f(v(-4.75 - 0.1 * k, 0.62 - 0.1 * k, 1.9), RING.add(0.1, 0.05, 0)));
        // To it. From behind: there is only him.
        cut.to(KNEEL + 52, 58, k -> cut.f(v(-0.9 - 0.7 * k, 1.8 - 0.2 * k, 1.6), v(-6.4, 0.75, 3.0)));
        cut.to(WAITS, 42, k -> cut.f(v(-7.5 + 0.25 * k, 0.6, 1.75), v(-5.35, 0.75, 3.1)));
        // Behind him she stands up.
        cut.to(OPEN, 58, k -> cut.f(v(-9.3 - 0.5 * k, 0.7, 2.3), v(-4.6, 0.95 + 0.85 * k, 3.5)));
        cut.to(TAKEN - 44, 50, k -> cut.f(v(-8.4, 1.35, 4.9 + 0.2 * k), v(-4.6, 1.35, 3.8)));
        cut.to(TAKEN + 10, 38, k -> cut.f(v(-8.0 + 0.2 * k, 1.05, 4.3), v(-4.9, 1.0, 3.85)));
        // Every lantern on the road.
        cut.to(SHADOWS, 62, k -> {
            double e = k * k * (3 - 2 * k);
            return cut.f(v(-8.6 - 2.4 * e, 1.3 + 5.6 * e, 4.4 + 1.6 * e), v(-4.2 + 6 * e, 1.5 - 0.6 * e, 2.6 + 1.6 * e));
        });
        // Two shadows.
        cut.to(END, 50, k -> cut.f(v(-4.75, 2.7 + 0.5 * k, 9.3), v(-4.75, 0.55, 4.0)));
    }

    // ---------------------------------------------------------------- over it

    private static final int HERS = 0xFFFF8A80;

    @Override
    Voice voice(int color) {
        return color == HERS ? new Voice("soft", 1.4f, 0.16f) : super.voice(color);
    }

    @Override
    List<Line> lines() {
        return List.of(
                new Line(58, GIVE - 2, "That's the whole row. Nearly.", HERS),
                new Line(GIVE + 18, GIVE + 52, "So you always find your way back.", YOU),
                new Line(GIVE + 60, GIVE + 82, "...Always?", HERS),
                new Line(GIVE + 84, GIVE + 106, "Always.", YOU),
                new Line(RUN + 4, RUN + 40, "Wait here! There's one more!", HERS),
                new Line(OPEN + 4, OPEN + 40, "You came back.", YOU));
    }

    /** It is black for as long as one holds one's breath. */
    @Override
    float black(float t) {
        if (t >= HIT && t < ROLL + 6) return 1;
        if (t >= ROLL + 6 && t < ROLL + 30) return 1 - (t - ROLL - 6) / 24;
        float b = Math.max(0, 1 - t / 10);
        b = Math.max(b, 0.7f * (1 - Math.abs(t - SHADOWS) / 6));
        return Math.max(b, Mth.clamp((t - END + 14) / 14, 0, 1));
    }

    /** The light fills everything. */
    @Override
    void hud(GuiGraphicsExtractor g, Font font, float t, int w, int h) {
        if (t < GLARE || t >= HIT) return;
        float k = (t - GLARE) / (HIT - GLARE);
        g.fill(0, 0, w, h, SanctumHud.tint(k * k * k, 0xFFF8E6));
    }
}
