package dev.rick.jjk.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.JJK;
import dev.rick.jjk.client.anim.PoseKeys;
import dev.rick.jjk.client.sanctum.RestClient;
import dev.rick.jjk.rest.Mark;
import dev.rick.jjk.rest.Rest;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;

/** What a pedestal does to the arm that pulls: Sukuna's marks come up it while one holds on, and what is left of each time stays (tools/gen_rests.py). */
public class RestLayer<S extends HumanoidRenderState, M extends HumanoidModel<S>> extends RenderLayer<S, M> {
    private static final int FRAMES = 10;
    private static final RenderType[] UP = new RenderType[FRAMES], EDGE = new RenderType[FRAMES], SCARS = new RenderType[Mark.ALL];

    static {
        Arrays.setAll(UP, i -> RenderTypes.entityTranslucent(JJK.id("textures/entity/rest/finger_" + i + ".png")));
        Arrays.setAll(EDGE, i -> RenderTypes.entityTranslucentEmissive(JJK.id("textures/entity/rest/finger_glow_" + i + ".png")));
        Arrays.setAll(SCARS, i -> RenderTypes.entityTranslucent(JJK.id("textures/entity/rest/scar_" + (i + 1) + ".png")));
    }

    public RestLayer(RenderLayerParent<S, M> parent) {
        super(parent);
    }

    private static @Nullable RenderType scar(@Nullable Player p) {
        int n = p == null ? 0 : Math.min(Mark.ALL, Mark.of(p, Rest.FINGER).n());
        return n <= 0 ? null : SCARS[n - 1];
    }

    private static int frame(float up) {
        return Math.clamp((int) (up * FRAMES), 0, FRAMES - 1);
    }

    @Override
    public void submit(PoseStack ps, SubmitNodeCollector c, int light, S state, float yRot, float xRot) {
        Integer id = state.getData(PoseKeys.ENTITY);
        var level = Minecraft.getInstance().level;
        if (id == null || level == null || state.isInvisible || !(level.getEntity(id) instanceof Player p)) return;
        RenderType scar = scar(p);
        if (scar != null) c.order(1).submitModel(getParentModel(), state, ps, scar, light, OverlayTexture.NO_OVERLAY, -1, null, 0);
        float up = RestClient.up(id);
        if (up <= 0) return;
        c.order(2).submitModel(getParentModel(), state, ps, UP[frame(up)], light, OverlayTexture.NO_OVERLAY, -1, null, 0);
        c.order(3).submitModel(getParentModel(), state, ps, EDGE[frame(up)], 0xF000F0, OverlayTexture.NO_OVERLAY, -1, null, 0);
    }

    /** Your own, in first person. */
    public static void hand(PoseStack ps, SubmitNodeCollector c, int light, ModelPart arm) {
        Player me = Minecraft.getInstance().player;
        if (me == null) return;
        RenderType scar = scar(me);
        if (scar != null) c.order(1).submitModelPart(arm, ps, scar, light, OverlayTexture.NO_OVERLAY, null);
        float up = RestClient.up(me.getId());
        if (up <= 0) return;
        c.order(2).submitModelPart(arm, ps, UP[frame(up)], light, OverlayTexture.NO_OVERLAY, null);
        c.order(3).submitModelPart(arm, ps, EDGE[frame(up)], 0xF000F0, OverlayTexture.NO_OVERLAY, null);
    }
}
