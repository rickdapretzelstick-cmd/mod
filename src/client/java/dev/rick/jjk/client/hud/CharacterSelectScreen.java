package dev.rick.jjk.client.hud;

import dev.rick.jjk.client.ClientState;
import dev.rick.jjk.core.character.Characters;
import dev.rick.jjk.core.character.JJKCharacter;
import dev.rick.jjk.core.net.CharacterSelectPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The one character select screen: everybody in a row, and under them whoever is pointed at, in a frame of their own cubes, with
 * their name, what they do and a piece of their HUD. It is built from the character's own identity (name, title, description)
 * and set ({@link Vox}; the portraits are {@code textures/gui/portrait/<id>.png}, cut out of cubes), so adding a character never
 * means touching this screen. The server decides whether the switch is allowed (neutral state only) and
 * says why not. Where switching is free (Creative, or progression off) the first is <b>No kit</b>: an ordinary
 * person, no cursed technique.
 */
public class CharacterSelectScreen extends Screen {
    @Nullable private final Screen parent;
    /** Everybody, in order; a null entry is No kit. */
    private final List<@Nullable JJKCharacter> characters = new ArrayList<>();
    private int hovered = -1;
    private long pickedAt;
    private long openedAt;

    public CharacterSelectScreen(@Nullable Screen parent) {
        super(Component.literal("Choose Your Sorcerer"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        characters.clear();
        // Any character can be picked; being nobody in particular is an option too.
        characters.add(null);
        for (String id : Characters.ids()) characters.add(Characters.get(id));
        openedAt = System.currentTimeMillis();
        addRenderableWidget(new VoxButton(() -> setOf(shown()), width / 2 - 60, height - 25, 120, Component.literal("Done"), b -> onClose()));
    }

    /** A place in the row, and the row: as wide as there is room for, in two rows if it must be. */
    private int cardW() {
        return Mth.clamp((width - 12) / characters.size() - 4, 38, 48);
    }

    private int perRow() {
        return Math.max(1, Math.min(characters.size(), (width - 8) / (cardW() + 4)));
    }

    private int cardH() {
        return 50;
    }

    private int cardX(int i) {
        int row = i / perRow(), many = Math.min(perRow(), characters.size() - row * perRow()), pitch = cardW() + 4;
        return width / 2 - (many * pitch - 4) / 2 + i % perRow() * pitch;
    }

    private int cardY(int i) {
        return 28 + i / perRow() * (cardH() + 5);
    }

    /** Whoever the big frame is about: the one pointed at, or the one just picked, or oneself. */
    private int shown() {
        if (hovered >= 0) return hovered;
        for (int i = 0; i < characters.size(); i++) if (idOf(characters.get(i)).equals(ClientState.character)) return i;
        return 0;
    }

    private String setOf(int i) {
        return characters.get(i) == null ? "plain" : HudStyle.of(characters.get(i).id).id;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int i = cardAt(event.x(), event.y());
        if (i >= 0) {
            String id = idOf(characters.get(i));
            if (!id.equals(ClientState.character)) ClientPlayNetworking.send(new CharacterSelectPayload(id));
            pickedAt = System.currentTimeMillis();
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    /** Where a character's card is (GUI coordinates), or null. */
    public int @Nullable [] cardCenter(String id) {
        for (int i = 0; i < characters.size(); i++) {
            if (idOf(characters.get(i)).equals(id)) return new int[] {cardX(i) + cardW() / 2, cardY(i) + cardH() / 2};
        }
        return null;
    }

    /** A card's character id ("" for the No kit card). */
    private static String idOf(@Nullable JJKCharacter c) {
        return c == null ? "" : c.id;
    }

    private int cardAt(double mx, double my) {
        for (int i = 0; i < characters.size(); i++) {
            int x = cardX(i), y = cardY(i);
            if (mx >= x && mx < x + cardW() && my >= y && my < y + cardH()) return i;
        }
        return -1;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        g.fillGradient(0, 0, width, height, 0xB0080810, 0xD0101018);
        hovered = cardAt(mouseX, mouseY);
        float time = (System.currentTimeMillis() - openedAt) / 50f;
        Vox.text(g, font, "CHOOSE YOUR SORCERER", width / 2f, 8, 1.5f, 0xFF000000 | Vox.PAPER, 0);
        for (int i = 0; i < characters.size(); i++) place(g, i, time);
        about(g, shown(), time);
        super.extractRenderState(g, mouseX, mouseY, a);
    }

    /** One of the row: a block with their face on it, standing up under the pointer and lit if it is oneself. */
    private void place(GuiGraphicsExtractor g, int i, float time) {
        JJKCharacter c = characters.get(i);
        boolean current = idOf(c).equals(ClientState.character), hover = hovered == i;
        // They drop in, one after another.
        float in = Mth.clamp((time - i * 1.2f) / 5f, 0, 1), fall = (1 - in) * (1 - in);
        if (in <= 0) return;
        int accent = c == null ? 0xB8B8C4 : HudStyle.of(c.id).accent;
        int x = cardX(i), w = cardW(), y = cardY(i) - Math.round(fall * 40) - (hover ? 3 : 0);
        int edge = current ? 0xFF000000 | accent : hover ? 0xFFE8E8EE : 0xFF4A4D5A;
        Vox.box(g, x, y, x + w, y + cardH() - 2, 0xFF000000 | Vox.shade(accent, hover || current ? 0.42f : 0.2f), edge);
        Vox.face(g, setOf(i), false, x + w / 2f, y + 20, -1);
        String name = c == null ? "No kit" : shorter(c.displayName());
        Vox.text(g, font, name, x + w / 2f, y + cardH() - 13, Vox.width(font, name) > w - 6 ? 0.6f : 1, hover || current ? 0xFFFFFFFF : 0xFFC4C6D0, 0);
    }

    /** What they go by: the last of a longer name there is no room for. */
    private static String shorter(String name) {
        return name.substring(name.lastIndexOf(' ') + 1);
    }

    private void about(GuiGraphicsExtractor g, int i, float time) {
        JJKCharacter c = characters.get(i);
        String set = setOf(i);
        int accent = 0xFF000000 | (c == null ? 0xB8B8C4 : HudStyle.of(c.id).accent);
        int w = Math.min(400, width - 20), x = width / 2 - w / 2, y = cardY(characters.size() - 1) + cardH() + 5, h = Math.max(48, Math.min(150, height - 32 - y));
        Vox.panel(g, set, x, y, w, h);
        int left = x + 12, text = left;
        if (h >= 82) {
            Vox.face(g, set, true, left + 34, y + h / 2f, -1);
            text = left + 76;
        }
        int room = x + w - 12 - text;
        boolean current = idOf(c).equals(ClientState.character);
        String tag = current ? "SELECTED" : hovered == i ? "CLICK TO PLAY" : "";
        float beat = 0.8f + 0.2f * Mth.sin(time * 0.25f);
        boolean just = System.currentTimeMillis() - pickedAt < 400;
        if (!tag.isEmpty()) Vox.text(g, font, tag, x + w - 12, y + 10 - (just ? 2 : 0), 1, current ? accent : 0xFF000000 | Vox.shade(0xFFFFFF, beat), 1);
        Vox.text(g, font, (c == null ? "No kit" : c.displayName()).toUpperCase(java.util.Locale.ROOT), text, y + 9, 1.5f, 0xFFFFFFFF, -1);
        Vox.text(g, font, c == null ? "No technique" : c.title(), text, y + 23, 1, accent, -1);
        // A piece of their HUD, where there is room for it under what is said of them.
        boolean hud = c != null && h >= 104 && room >= 190;
        int ly = y + 36, end = y + h - (hud ? 34 : 10);
        for (var line : font.split(Component.literal(c == null ? "No cursed technique: plain Minecraft combat and no JJK moves." : c.description()), room)) {
            if (ly + 8 > end) break;
            g.text(font, line, text, ly, 0xFFD4D6E0, true);
            ly += 10;
        }
        if (hud) {
            float fill = 0.5f + 0.5f * Mth.sin(time * 0.05f);
            Vox.meter(g, set, "meter", text + 94, y + h - 20, fill, 0, time);
        }
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }
}
