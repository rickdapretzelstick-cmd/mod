package dev.rick.jjk.compat.client;

import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Fabric's 1.21.6+ HUD element registry over 1.20.1's HudRenderCallback. Added elements draw after vanilla's HUD, in
 * order. Of vanilla's elements only the crosshair can be replaced (GuiCrosshairMixin asks {@link #crosshairAllowed});
 * replacing any other is a pass-through here.
 */
public final class HudElementRegistry {
    @FunctionalInterface
    public interface HudElement {
        void extractRenderState(GuiGraphicsExtractor g, DeltaTracker delta);
    }

    private static final List<HudElement> LAST = new ArrayList<>();
    private static Function<HudElement, HudElement> crosshair;
    private static boolean registered;

    private HudElementRegistry() {}

    public static void addLast(ResourceLocation id, HudElement e) {
        LAST.add(e);
        if (!registered) {
            registered = true;
            HudRenderCallback.EVENT.register((gg, partial) -> {
                GuiGraphicsExtractor g = new GuiGraphicsExtractor(gg);
                DeltaTracker d = new DeltaTracker(partial);
                for (HudElement el : LAST) el.extractRenderState(g, d);
            });
        }
    }

    public static void replaceElement(ResourceLocation id, Function<HudElement, HudElement> replacement) {
        if (id.equals(VanillaHudElements.CROSSHAIR)) crosshair = replacement;
    }

    /** Whether vanilla's crosshair draws this frame (its replacement drew "vanilla" or not). */
    public static boolean crosshairAllowed(net.minecraft.client.gui.GuiGraphics gg, float partial) {
        if (crosshair == null) return true;
        boolean[] drew = {false};
        crosshair.apply((g, d) -> drew[0] = true).extractRenderState(new GuiGraphicsExtractor(gg), new DeltaTracker(partial));
        return drew[0];
    }
}
