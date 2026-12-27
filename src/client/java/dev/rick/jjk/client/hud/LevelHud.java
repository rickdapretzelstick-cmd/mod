package dev.rick.jjk.client.hud;

import dev.rick.jjk.client.ClientState;
import dev.rick.jjk.core.ability.AbilitySlot;
import dev.rick.jjk.progression.level.LevelPayload;
import dev.rick.jjk.progression.level.Levels;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;

/** A survival fighter's level: which keys are still shut, a thin bar toward the next one, and a word when one opens. */
public final class LevelHud {
    private static LevelPayload now = new LevelPayload("", 0, 0, true);
    private static long openedAt = Long.MIN_VALUE / 2;
    private static String title = "", line = "";

    private LevelHud() {}

    public static void apply(LevelPayload p) {
        LevelPayload was = now;
        now = p;
        var mc = Minecraft.getInstance();
        if (mc.level == null || p.level() == 0 || !p.fighter().equals(was.fighter())) return;
        if (p.level() == was.level() && p.proven() == was.proven()) return;
        if (p.level() < was.level()) return;
        for (AbilitySlot s : AbilitySlot.values()) {
            if (Levels.needed(s) != p.level() || locked(s)) continue;
            say(mc, "LEVEL " + p.level(), CombatHud.nameOf(ClientState.abilityIn(s)) + " unlocked");
            return;
        }
        if (p.level() == Levels.TOP) say(mc, "LEVEL " + p.level(), "Win one big fight to unlock your ultimate");
    }

    private static void say(Minecraft mc, String t, String l) {
        title = t;
        line = l;
        openedAt = mc.level.getGameTime();
    }

    public static boolean locked(AbilitySlot slot) {
        int need = Levels.needed(slot);
        return now.level() > 0 && need > 0 && !ClientState.usingTool() && (now.level() < need || need == Levels.TOP && !now.proven());
    }

    static String why(AbilitySlot slot) {
        return now.level() < Levels.needed(slot) ? "LV " + Levels.needed(slot) : "BIG FIGHT";
    }

    static void draw(GuiGraphicsExtractor g, Font font, Minecraft mc, int w, int h, float partial) {
        if (now.level() == 0 || ClientState.usingTool()) return;
        if (now.level() < Levels.TOP) {
            // Under the move column, out of the way: the level, and how far to the next.
            int bw = 40, x = w - 6 - bw, y = h - 14;
            CombatHud.smallText(g, font, "LV " + now.level(), x - 12, y - 1, 0.75f, 0xFFE8EEF8, true);
            g.fill(x - 1, y - 1, x + bw + 1, y + 4, 0xC0000000);
            g.fill(x, y, x + Math.round(bw * now.share()), y + 3, 0xFFE8EEF8);
        }
        float age = mc.level.getGameTime() - openedAt + partial;
        if (age < 0 || age > 80) return;
        int a = Math.round(Mth.clamp(age < 5 ? age / 5 : (80 - age) / 20, 0, 1) * 255) << 24;
        if (a == 0) return;
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(w / 2f, h / 4f);
        pose.scale(2f, 2f);
        g.centeredText(font, title, 0, 0, a | 0xFFFFFF);
        pose.popMatrix();
        g.centeredText(font, line, w / 2, Math.round(h / 4f) + 22, a | 0xFFE08A);
    }
}
