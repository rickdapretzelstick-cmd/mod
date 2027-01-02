package dev.rick.jjk.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

import java.util.function.Supplier;

/** A button that is a slab of a fighter's own cubes: it comes up and lights when pointed at (always 20 high). */
public class VoxButton extends Button {
    private final Supplier<String> set;

    public VoxButton(Supplier<String> set, int x, int y, int w, Component text, OnPress press) {
        super(x, y, w, 20, text, press, DEFAULT_NARRATION);
        this.set = set;
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
        boolean up = active && isHoveredOrFocused();
        int y = getY() - (up ? 1 : 0);
        Vox.slab(g, set.get(), !active ? Vox.Face.OFF : up ? Vox.Face.HOT : Vox.Face.ON, getX(), y, getWidth());
        var font = Minecraft.getInstance().font;
        int color = 0xFF000000 | (active ? up ? 0xFFFFFF : Vox.PAPER : 0x8C8884);
        // What comes after the colon is the setting: it stands out.
        String text = getMessage().getString();
        int colon = text.indexOf(": ") + 2;
        float x = getX() + getWidth() / 2f;
        if (colon < 2 || !active) {
            Vox.text(g, font, text, x, y + 5, 1, color, 0);
            return;
        }
        String value = text.substring(colon);
        float wide = font.width(text) - 1;
        Vox.text(g, font, text.substring(0, colon), x - wide / 2, y + 5, 1, color, -1);
        boolean off = value.equals("OFF") || value.equals("VANILLA");
        Vox.text(g, font, value, x + wide / 2, y + 5, 1, off ? 0xFF9A9AA4 : 0xFF000000 | HudStyle.of(set.get().replace("_awake", "")).accent, 1);
    }
}
