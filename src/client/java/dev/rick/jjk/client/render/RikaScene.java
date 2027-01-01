package dev.rick.jjk.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.rick.jjk.JJK;
import dev.rick.jjk.client.anim.PoseFrame;
import dev.rick.jjk.client.model.BbModel;
import dev.rick.jjk.client.model.BbModels;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Rika where no entity is her: in the scenes, and looming over a domain. Whichever Rika the game has, a scene has too, in the
 * scene's own poses; the voxel one with her hair hanging as it does everywhere, and her face as far open as the scene says.
 */
public final class RikaScene {
    private static final Identifier VOXEL = JJK.id("textures/entity/rika_voxel.png");
    private static final RenderType WHOLE = RenderTypes.entityCutout(VOXEL), THIN = RenderTypes.entityTranslucent(VOXEL);

    private RikaScene() {}

    /** How far open she is that many ticks after her face began to split. */
    public static float opened(float ticks) {
        return RikaForm.opened(ticks);
    }

    /**
     * @param id    the scene's own number for her, below nothing (an entity never has one): her hair is kept by it
     * @param where her feet, in the world; {@code yaw} the way she faces; {@code size} times as big as in a fight
     * @param open  0 the apparition's face, 1 all of her (the voxel one only)
     * @param whole what the old model is drawn with, solid, and {@code thin} see-through
     */
    public static void draw(SubmitNodeCollector c, PoseStack ps, Vec3 cam, int id, @Nullable PoseFrame frame, Vec3 where, float yaw, float size, float open, float time,
                            RenderType whole, RenderType thin, int light, int color) {
        boolean voxel = RikaRenderer.voxel(), solid = color >>> 24 >= 253;
        BbModel model = BbModels.get(voxel ? "rika_voxel" : "rika");
        if (model == null) return;
        float scale = RikaRenderer.SCALE * size;
        BbModel.Posing under = RikaRenderer.posing(frame), pose = voxel ? RikaHair.over(id, where, yaw, scale, RikaForm.shown(open, id, under, time, 0, 0), time) : under;
        ps.pushPose();
        ps.translate(where.x - cam.x, where.y - cam.y, where.z - cam.z);
        ps.rotate(Axis.YP.rotationDegrees(180 - yaw));
        ps.scale(scale, scale, scale);
        c.submitCustomGeometry(ps, voxel ? solid ? WHOLE : THIN : solid ? whole : thin, (p, b) -> model.render(p, b, pose, light, color, OverlayTexture.NO_OVERLAY, true));
        ps.popPose();
    }
}
