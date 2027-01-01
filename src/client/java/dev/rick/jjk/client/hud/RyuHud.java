package dev.rick.jjk.client.hud;

import dev.rick.jjk.client.ClientState;
import dev.rick.jjk.core.net.RyuPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;

/**
 * True Cannon's Overheat meter (JJS): a bar above his moves that fills as he discharges, running from cool blue through
 * orange to red; at 100% it flashes OVERHEATED (his discharges are shut off until he Restyles). Under Decadence it is
 * locked full and burns gold.
 */
public final class RyuHud {
    public static float heat = 0, shown = 0;
    public static boolean decadence;
    private static boolean known;

    private RyuHud() {}

    public static void apply(RyuPayload p) {
        if (p.heat() < 0) {
            // No longer True Cannon: his Decadence music stops with him.
            dev.rick.jjk.client.fx.ClientFx.stopSound("ryu_music");
            reset();
            return;
        }
        heat = p.heat();
        decadence = p.decadence();
        known = true;
    }

    public static void reset() {
        heat = shown = 0;
        decadence = false;
        known = false;
    }

    /** Where his heat begins, from the top of the screen (the list of moves keeps above it). */
    static int top() {
        return CombatHud.movesTop - (dev.rick.jjk.client.gear.CursedGear.rifleDrawn(Minecraft.getInstance().player) ? 40 : 18);
    }

    static boolean shows() {
        return "ryu".equals(ClientState.character) && known;
    }

    public static void render(GuiGraphicsExtractor g, Font font, Minecraft mc, int w, int h, float partial) {
        if (!"ryu".equals(ClientState.character) || !known || mc.level == null) return;
        shown += (heat - shown) * 0.2f;
        long now = mc.level.getGameTime();
        // Over his moves, out of the way of the fight (and over a drawn rifle's reserve, which has the same place).
        int bw = 108;
        float x = w - 7 - bw, y = top() + 4;
        float f = Mth.clamp(shown / 100f, 0, 1);
        boolean over = heat >= 99.9f;
        int to = decadence ? 0xFFFFB040 : f > 0.8f ? 0xFFFF3A2A : f > 0.5f ? 0xFFFF9A3A : 0xFF8AD8FF;
        if (over && !decadence && (now / 4) % 2 == 0) to = 0xFFFFFFFF;
        int color = to;
        HudShow.meter(g, x + bw / 2f, y + 3.5f, f, part -> Vox.bar(g, x, y, bw, 7, part, color));
        Vox.alpha = HudShow.words();
        // The 80% mark: firing Every Last Drop from here on awakens him.
        int mark = Math.round(x + bw * 0.8f);
        g.fill(mark, Math.round(y), mark + 1, Math.round(y) + 7, Vox.faded(0xA0FFFFFF));
        String label = decadence ? "DECADENCE" : over ? "OVERHEATED" : "OVERHEAT " + Math.round(shown) + "%";
        int col = decadence ? 0xFFFFD88A : over ? 0xFFFF5A4A : 0xFFD8ECFF;
        Vox.text(g, font, label, w - 7, y - 11, 0.9f, col, 1);
        Vox.alpha = 1;
    }
}
