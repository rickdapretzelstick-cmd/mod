package dev.rick.jjk.client.mixin.hush;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import dev.rick.jjk.client.hush.HushLook;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;

/** A post effect's numbers are fixed when it is loaded; the Hush's block of them ({@code HushLens}) is this frame's camera. */
@Mixin(net.minecraft.client.renderer.PostPass.class)
public abstract class HushLensMixin {
    @Shadow @Final private Map<String, GpuBuffer> customUniforms;
    @Unique private GpuBuffer jjk$loaded;

    @Inject(method = "addToFrame", at = @At("HEAD"))
    private void jjk$look(CallbackInfo ci) {
        if (!customUniforms.containsKey("HushLens")) return;
        GpuBuffer was = customUniforms.put("HushLens", HushLook.lens());
        if (jjk$loaded == null) jjk$loaded = was;
    }

    /** (Only what this pass made itself is its to close.) */
    @Inject(method = "close", at = @At("HEAD"))
    private void jjk$back(CallbackInfo ci) {
        if (jjk$loaded != null) customUniforms.put("HushLens", jjk$loaded);
    }
}
