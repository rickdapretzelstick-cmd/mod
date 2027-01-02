package dev.rick.jjk.client.hud;

import dev.rick.jjk.core.character.Characters;
import dev.rick.jjk.firstdeath.Thought;
import dev.rick.jjk.hush.HushPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.List;
import java.util.Locale;

/** Who do you want to become? Everybody there is, where that is to be had and how far off; the one picked is where the Hush leads ({@code hush/Seek}). */
public class SeekScreen extends Screen {
    private final List<HushPayload.Ask.One> ones;
    private final String now;
    private final long opened = System.currentTimeMillis();
    private int hovered = -1, last = -1;

    public SeekScreen(HushPayload.Ask ask) {
        super(Component.literal("Who do you want to become?"));
        ones = ask.ones();
        now = ask.now();
    }

    @Override
    protected void init() {
        addRenderableWidget(new VoxButton(() -> "plain", width / 2 - 75, height - 24, 150, Component.literal("Take me to the nearest"), b -> {
            int best = nearest();
            if (best >= 0) pick(best);
        }));
    }

    private int nearest() {
        int best = -1;
        for (int i = 0; i < ones.size(); i++) if (!ones.get(i).gone() && (best < 0 || ones.get(i).far() < ones.get(best).far())) best = i;
        return best;
    }

    private void pick(int i) {
        if (ones.get(i).gone()) return;
        ClientPlayNetworking.send(new HushPayload.Pick(ones.get(i).id()));
        onClose();
    }

    /** The colour of the lights that lead there: what one looks for. */
    private static int light(String id) {
        for (Thought t : Thought.values()) if (t.id.equals(id)) return t.color;
        return 0xFFFFFF;
    }

    private int cardW() {
        return Mth.clamp((width - 12) / Math.max(1, ones.size()) - 5, 44, 62);
    }

    private int cardX(int i) {
        int pitch = cardW() + 5;
        return width / 2 - (ones.size() * pitch - 5) / 2 + i * pitch;
    }

    private static final int TOP = 44, HIGH = 60;

    /** Where a card is (GUI coordinates), or null. */
    public int[] cardCenter(String id) {
        for (int i = 0; i < ones.size(); i++) if (ones.get(i).id().equals(id)) return new int[] {cardX(i) + cardW() / 2, TOP + HIGH / 2};
        return null;
    }

    private int cardAt(double mx, double my) {
        for (int i = 0; i < ones.size(); i++) if (mx >= cardX(i) && mx < cardX(i) + cardW() && my >= TOP && my < TOP + HIGH) return i;
        return -1;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int i = cardAt(event.x(), event.y());
        if (i < 0) return super.mouseClicked(event, doubleClick);
        pick(i);
        return true;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        g.fillGradient(0, 0, width, height, 0xA0080810, 0xC8101018);
        hovered = cardAt(mouseX, mouseY);
        if (hovered >= 0) last = hovered;
        float time = (System.currentTimeMillis() - opened) / 50f;
        Vox.text(g, font, "WHO DO YOU WANT TO BECOME?", width / 2f, 10, 1.5f, 0xFF000000 | Vox.PAPER, 0);
        Vox.text(g, font, "Pick one, and follow the lights in their colour to their story.", width / 2f, 27, 1, 0xFFC4C6D0, 0);
        for (int i = 0; i < ones.size(); i++) card(g, i, time);
        int shown = last;
        for (int i = 0; shown < 0 && i < ones.size(); i++) if (ones.get(i).id().equals(now)) shown = i;
        about(g, shown < 0 ? Math.max(0, nearest()) : shown, time);
        super.extractRenderState(g, mouseX, mouseY, a);
    }

    private void card(GuiGraphicsExtractor g, int i, float time) {
        var o = ones.get(i);
        float in = Mth.clamp((time - i * 1.2f) / 5f, 0, 1), fall = (1 - in) * (1 - in);
        if (in <= 0) return;
        boolean hover = hovered == i && !o.gone(), current = o.id().equals(now);
        int accent = o.gone() ? 0x6A6C74 : light(o.id()), x = cardX(i), w = cardW(), y = TOP - Math.round(fall * 40) - (hover ? 3 : 0);
        Vox.box(g, x, y, x + w, y + HIGH - 2, 0xFF000000 | Vox.shade(accent, hover || current ? 0.42f : 0.2f), current ? 0xFF000000 | accent : hover ? 0xFFE8E8EE : 0xFF4A4D5A);
        Vox.face(g, HudStyle.of(o.id()).id, false, x + w / 2f, y + 20, o.gone() ? 0xFF50525A : -1);
        String name = Characters.get(o.id()).displayName();
        name = name.substring(name.lastIndexOf(' ') + 1);
        Vox.text(g, font, name, x + w / 2f, y + HIGH - 23, Vox.width(font, name) > w - 6 ? 0.6f : 1, o.gone() ? 0xFF8A8C94 : 0xFFFFFFFF, 0);
        String far = o.gone() ? "taken" : o.far() + " blocks";
        Vox.text(g, font, far, x + w / 2f, y + HIGH - 12, Vox.width(font, far) > w - 6 ? 0.75f : 1, o.gone() ? 0xFF8A8C94 : 0xFF000000 | accent, 0);
    }

    private void about(GuiGraphicsExtractor g, int i, float time) {
        var o = ones.get(i);
        var c = Characters.get(o.id());
        String set = HudStyle.of(o.id()).id;
        int accent = 0xFF000000 | light(o.id()), w = Math.min(400, width - 20), x = width / 2 - w / 2, y = TOP + HIGH + 6, h = Math.max(48, Math.min(112, height - 32 - y));
        Vox.panel(g, set, x, y, w, h);
        int text = x + 12;
        if (h >= 82) {
            Vox.face(g, set, true, x + 46, y + h / 2f, o.gone() ? 0xFF50525A : -1);
            text = x + 88;
        }
        Vox.text(g, font, c.displayName().toUpperCase(Locale.ROOT), text, y + 9, 1.5f, 0xFFFFFFFF, -1);
        Vox.text(g, font, o.gone() ? "Somebody in this world has this already" : o.place() + ", " + o.far() + " blocks away", text, y + 24, 1, o.gone() ? 0xFFC4C6D0 : accent, -1);
        int ly = y + 37;
        for (var line : font.split(Component.literal(c.description()), x + w - 12 - text)) {
            if (ly + 8 > y + h - 8) break;
            g.text(font, line, text, ly, 0xFFD4D6E0, true);
            ly += 10;
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
