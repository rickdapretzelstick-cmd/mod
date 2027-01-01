package dev.rick.jjk.client.hud;

import dev.rick.jjk.client.ClientState;
import dev.rick.jjk.client.CombatMode;
import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.Nullable;

/**
 * The combat HUD coming and going. Turning Combat Mode on or off, or becoming somebody else, plays the character's own
 * entrance or exit ({@link HudStyle}). It runs on the real clock, and waits while a screen is open (so a switch made in the
 * settings is seen once they are closed).
 */
public final class HudShow {
    /** How long an exit takes, in seconds. */
    private static final float OUT = 0.55f;
    private static boolean shown;
    /** How far into the entrance or exit, 0 to 1 (1: over). */
    private static float at = 1;
    private static String who = "";
    private static long last;
    /** For a test: held at this point of the entrance or exit, or -1. */
    public static float hold = -1;
    /** For a film, whose pictures take longer to draw than to watch: the seconds from one to the next, or 0. */
    public static float step;

    private HudShow() {}

    /** Moves the clock on. Whether there is anything to draw. */
    static boolean frame(Minecraft mc) {
        long now = System.nanoTime();
        float dt = step > 0 ? step : Math.min(0.05f, (now - last) / 1e9f);
        last = now;
        if (!ClientState.hasCharacter()) {
            reset();
            return false;
        }
        boolean on = CombatMode.enabled();
        boolean waiting = mc.gui.screen() != null;
        if (on && shown && !who.equals(ClientState.character)) at = 0;
        else if (on != shown && !waiting) {
            // (Turned round halfway, it goes back from about there.)
            at = 1 - at;
            shown = on;
        }
        who = ClientState.character;
        if (!waiting && at < 1) at = Math.min(1, at + dt / (shown ? style().entrance() : OUT));
        return shown || moving();
    }

    /** Gone, without a show: there is no character any more. */
    public static void reset() {
        shown = false;
        at = 1;
        who = "";
    }

    /** Whether it is still coming or going. */
    public static boolean moving() {
        return hold >= 0 || at < 1;
    }

    /** Whether it is on its way out, with Combat Mode already off. */
    public static boolean leaving() {
        return !shown && moving();
    }

    static boolean entering() {
        return shown;
    }

    static float progress() {
        return hold >= 0 ? hold : at;
    }

    static HudStyle style() {
        return HudStyle.of(ClientState.character);
    }

    /** One move's place in its row. */
    record Spot(int index, int count, float cx, float cy, float left, float right) {
        float middle() {
            return (left + right) / 2;
        }
    }

    /** Draws one move, wherever its entrance or exit has it just now. */
    static void slot(net.minecraft.client.gui.GuiGraphicsExtractor g, Spot spot, Runnable body) {
        if (!moving()) body.run();
        else style().slot(g, spot, progress(), shown, body);
        Vox.alpha = 1;
    }

    /** Draws what is written on a button: {@code real}, unless its reel is still turning. */
    static void face(net.minecraft.client.gui.GuiGraphicsExtractor g, Spot spot, float size, Runnable real, java.util.function.Consumer<String> other) {
        if (!moving()) real.run();
        else style().face(g, spot, progress(), shown, size, real, other);
    }

    /** What the entrance or exit draws over a whole row. */
    static void row(net.minecraft.client.gui.GuiGraphicsExtractor g, @Nullable Spot spot) {
        if (spot != null && moving()) style().row(g, spot, progress(), shown);
        Vox.alpha = 1;
    }

    /** Lettering and small things: there once the rest is, gone before it. */
    static float words() {
        if (!moving()) return 1;
        float p = progress();
        return net.minecraft.util.Mth.clamp(shown ? (p - 0.7f) / 0.3f : 1 - p / 0.25f, 0, 1);
    }

    /** Draws a meter, {@code body} given how much of it to fill. */
    static void meter(net.minecraft.client.gui.GuiGraphicsExtractor g, float cx, float cy, float frac, java.util.function.Consumer<Float> body) {
        if (!moving()) body.accept(frac);
        else style().meter(g, cx, cy, progress(), shown, frac, body);
        Vox.alpha = 1;
    }
}
