package dev.rick.jjk.client.sanctum;

import com.mojang.blaze3d.vertex.PoseStack;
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

    /** A thing lying, standing or flying there, turned by {@code turn} (within the place), {@code size} blocks across. */
    static void item(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, ItemStack stack, Vec3 where, Quaternionfc turn, float size) {
        Vec3 at = s.at(where);
        ItemStackRenderState r = new ItemStackRenderState();
        Minecraft.getInstance().getItemModelResolver().updateForTopItem(r, stack, ItemDisplayContext.NONE, level, null, 0);
        int light = LightCoordsUtil.getLightCoords(level, BlockPos.containing(at.add(0, 0.3, 0)));
        ps.pushPose();
        ps.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
        ps.rotate(new Quaternionf().rotationY((float) Math.toRadians(-s.yaw())).mul(turn));
        ps.scale(size, size, size);
        r.submit(ps, c, light, OverlayTexture.NO_OVERLAY, 0);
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
}
