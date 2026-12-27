package dev.rick.jjk.client.hud;

import dev.rick.jjk.client.ClientState;
import dev.rick.jjk.client.cinematic.CinematicPanels;
import dev.rick.jjk.core.net.DomainPayload;
import dev.rick.jjk.miwa.StillMoon;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;

/** The screen side of standing in Moon on Still Water: the dark closing in as it forms, and its one rule, told once. */
public final class StillMoonOverlay {
    private StillMoonOverlay() {}

    public static void render(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || dev.rick.jjk.client.clash.ClashClient.playing()) return;
        for (ClientState.Domain d : ClientState.DOMAINS.values()) {
            if (!StillMoon.ID.equals(d.definition) || d.center == null) continue;
            if (mc.player.getEyePosition().distanceTo(d.center) > d.radius + 0.5) continue;
            float age = mc.level.getGameTime() - d.phaseStartTick + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
            int w = g.guiWidth(), h = g.guiHeight();
            if (d.phase == DomainPayload.FORMING) {
                float p = Mth.clamp(age / Math.max(1, d.formationTicks), 0, 1);
                ShrineOverlay.vignette(g, w, h, 0xFF000000, 0.3f + 0.6f * p, 0.5f + 0.4f * p);
            } else if (d.phase == DomainPayload.ACTIVE) {
                ShrineOverlay.vignette(g, w, h, 0xFF000208, 0.3f, 0.35f);
                if (d.ownerId == mc.player.getId()) continue;
                float a = Mth.clamp(age / 8f, 0, 1) * Mth.clamp((64 - age) / 14f, 0, 1);
                if (a > 0.02f) {
                    CinematicPanels.labelCentered(g, mc.font, "Move, and you are cut.", w / 2f, h * 0.6f, 1.6f, 0xE4ECFF, a);
                }
            }
        }
    }
}
