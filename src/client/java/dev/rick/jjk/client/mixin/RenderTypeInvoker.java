package dev.rick.jjk.client.mixin;

import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Opens {@code RenderType.create} (package-private), so the mod can make a render type of its own (see Glow). */
@Mixin(RenderType.class)
public interface RenderTypeInvoker {
    @Invoker("create")
    static RenderType jjk$create(String name, RenderSetup setup) {
        throw new AssertionError();
    }
}
