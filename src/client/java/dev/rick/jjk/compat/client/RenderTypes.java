package dev.rick.jjk.compat.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/** 1.21.9+'s RenderTypes factory over 1.20.1's RenderType (a subclass only to reach its protected state shards). */
public final class RenderTypes extends RenderType {
    private RenderTypes() {
        super("jjk_unused", DefaultVertexFormat.POSITION, VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
    }

    public static RenderType entityCutout(ResourceLocation tex) {
        return RenderType.entityCutout(tex);
    }

    public static RenderType entityCutoutNoCull(ResourceLocation tex) {
        return RenderType.entityCutoutNoCull(tex);
    }

    public static RenderType entityTranslucent(ResourceLocation tex) {
        return RenderType.entityTranslucent(tex);
    }

    public static RenderType endPortal() {
        return RenderType.endPortal();
    }

    public static RenderType endGateway() {
        return RenderType.endGateway();
    }

    public static RenderType lightning() {
        return RenderType.lightning();
    }

    public static RenderType debugQuads() {
        return RenderType.debugQuads();
    }

    /** Vanilla's lightning (position + colour, additive) but writing no depth: light on top never hides anything. */
    public static final RenderType GLOW = create("jjk_glow", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1 << 16, false, true,
            CompositeState.builder()
                    .setShaderState(RENDERTYPE_LIGHTNING_SHADER)
                    .setWriteMaskState(COLOR_WRITE)
                    .setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setOutputState(WEATHER_TARGET)
                    .createCompositeState(false));
}
