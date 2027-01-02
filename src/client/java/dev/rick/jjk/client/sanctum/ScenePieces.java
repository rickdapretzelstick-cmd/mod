package dev.rick.jjk.client.sanctum;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.rick.jjk.client.fx.ClientFx;
import dev.rick.jjk.client.render.Glow;
import dev.rick.jjk.JJK;
import dev.rick.jjk.sanctum.Stage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;

/** Drawing and sounding a scene's things, in the place's own terms. */
final class ScenePieces {
    private ScenePieces() {}

    /** One block with the middle of its floor at {@code x, y, z}, lit as {@code lit} is. */
    static void block(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, BlockState state, double x, double y, double z, BlockPos lit) {
        Vec3 at = s.at(x, y + 0.5, z);
        MovingBlockRenderState m = new MovingBlockRenderState();
        m.randomSeedPos = BlockPos.ZERO;
        m.blockPos = lit;
        m.blockState = state;
        m.biome = level.getBiome(lit);
        m.cardinalLighting = level.cardinalLighting();
        m.lightEngine = level.getLightEngine();
        ps.pushPose();
        ps.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
        ps.rotate(new Quaternionf().rotationY((float) Math.toRadians(-s.yaw())));
        ps.translate(-0.5, -0.5, -0.5);
        c.submitMovingBlock(ps, m, 0);
        ps.popPose();
    }

    /** A bit of {@code state}, {@code size} blocks across, turned every way: what comes loose and flies about. */
    static void bit(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, BlockState state, Vec3 where, Quaternionfc turn, float size, BlockPos lit) {
        Vec3 at = s.at(where);
        MovingBlockRenderState m = new MovingBlockRenderState();
        m.randomSeedPos = BlockPos.ZERO;
        m.blockPos = lit;
        m.blockState = state;
        m.biome = level.getBiome(lit);
        m.cardinalLighting = level.cardinalLighting();
        m.lightEngine = level.getLightEngine();
        ps.pushPose();
        ps.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
        ps.rotate(turn);
        ps.scale(size, size, size);
        ps.translate(-0.5, -0.5, -0.5);
        c.submitMovingBlock(ps, m, 0);
        ps.popPose();
    }

    /** The point everything goes to (Gojo's Blue), {@code r} big, {@code in} grown so far, round the pose's origin. */
    static void blue(SubmitNodeCollector c, PoseStack ps, Quaternionf face, org.joml.Vector3f toCam, float r, float in, float t) {
        Glow.orb(c, ps, face, toCam, r, ClientFx.BLUE, 1.1f);
        Glow.sphere(c, ps, r * 0.35f, 0.05f, 0.1f, 0.35f, 0.7f, toCam, false);
        Glow.sphere(c, ps, r * 1.9f, 0.45f, 0.7f, 1f, 0.3f, toCam, true);
        for (int i = 0; i < 2; i++) {
            ps.pushPose();
            ps.rotate(Axis.XP.rotationDegrees(i == 0 ? 70 : -35));
            ps.rotate(Axis.ZP.rotationDegrees(i * 50));
            Glow.spiral(c, ps, 3, r * 6.5f * (2 - in), r * 0.6f, 0.9f, r * 0.3f, 0.5f, 0.75f, 1f, 0.5f, t * 0.35f + i);
            ps.popPose();
        }
    }

    /** A thing lying, standing or flying there, turned by {@code turn} (within the place), {@code size} blocks across. */
    static void item(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, ItemStack stack, Vec3 where, Quaternionfc turn, float size) {
        item(c, ps, cam, level, s, stack, where, turn, size, 0);
    }

    /** {@code mark}: what it goes into the silhouette buffer as (hush/HushLook.mark); 0: not at all. */
    static void item(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, ItemStack stack, Vec3 where, Quaternionfc turn, float size, int mark) {
        Vec3 at = s.at(where);
        ItemStackRenderState r = new ItemStackRenderState();
        Minecraft.getInstance().getItemModelResolver().updateForTopItem(r, stack, ItemDisplayContext.NONE, level, null, 0);
        int light = LightCoordsUtil.getLightCoords(level, BlockPos.containing(at.add(0, 0.3, 0)));
        ps.pushPose();
        ps.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
        ps.rotate(new Quaternionf().rotationY((float) Math.toRadians(-s.yaw())).mul(turn));
        ps.scale(size, size, size);
        r.submit(ps, c, light, OverlayTexture.NO_OVERLAY, mark);
        ps.popPose();
    }

    /** One of the scenes' own props, by its item model's name (tools/gen_sanctum_assets.py). */
    static ItemStack prop(String name) {
        ItemStack s = new ItemStack(Items.PAPER);
        s.set(DataComponents.ITEM_MODEL, JJK.id(name));
        return s;
    }

    static void play(ClientLevel level, Stage s, double x, double y, double z, SoundEvent e, float volume, float pitch) {
        Vec3 at = s.at(x, y, z);
        level.playLocalSound(at.x, at.y, at.z, e, SoundSource.RECORDS, volume, pitch, false);
    }

    /** A note of a scene's tune, right at the ear: {@code n} as a note block counts them. */
    static void note(ClientLevel level, Vec3 at, SoundEvent e, int n, float volume) {
        level.playLocalSound(at.x, at.y, at.z, e, SoundSource.RECORDS, volume, (float) Math.pow(2, (n - 12) / 12.0), false);
    }

    private static final net.minecraft.client.renderer.rendertype.RenderType LEAF = net.minecraft.client.renderer.rendertype.RenderTypes.entityCutout(JJK.id("textures/entity/sanctum/lesson_leaf.png"));

    /** A leaf, seen from both sides. */
    static void leaf(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stage s, Vec3 where, Quaternionfc turn, float size, int light, int color) {
        Vec3 at = s.at(where);
        ps.pushPose();
        ps.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
        ps.rotate(turn);
        c.submitCustomGeometry(ps, LEAF, (pose, b) -> {
            for (int j = 0; j < 8; j++) {
                int q = j < 4 ? j : 7 - j;
                float u = q == 0 || q == 3 ? 0 : 1, v = q < 2 ? 0 : 1;
                b.addVertex(pose, (u - 0.5f) * 2 * size, 0, (v - 0.5f) * 2 * size).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 1, 0);
            }
        });
        ps.popPose();
    }

    private static final net.minecraft.client.renderer.rendertype.RenderType SOLID = net.minecraft.client.renderer.rendertype.RenderTypes.entityCutout(JJK.id("textures/entity/sanctum/solids.png"));

    /** Something that can be cut, its own origin at {@code where}, turned by {@code turn} (within the place). */
    static void solid(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, Solid what, Vec3 where, Quaternionfc turn) {
        Vec3 at = s.at(where);
        int light = LightCoordsUtil.getLightCoords(level, BlockPos.containing(at.add(0, 0.6, 0)));
        ps.pushPose();
        ps.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
        ps.rotate(new Quaternionf().rotationY((float) Math.toRadians(-s.yaw())).mul(turn));
        c.submitCustomGeometry(ps, SOLID, (pose, b) -> what.put(pose, b, light));
        ps.popPose();
    }
}
