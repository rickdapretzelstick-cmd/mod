package dev.rick.jjk.client.mahito;

import dev.rick.jjk.client.hud.Vox;
import dev.rick.jjk.client.input.InputHandler;
import dev.rick.jjk.core.ability.AbilitySlot;
import dev.rick.jjk.mahito.Shapes;
import dev.rick.jjk.mahito.SoulWheel;
import dev.rick.jjk.mahito.SoulWheelPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * What the next one becomes. Open for as long as R is held: point at a creature and let go. The four on top are always
 * there; the four below are the ones he has kept, and the last one he transfigured waits in a free place there: let go on it to
 * keep it. A right click forgets one. The game goes on behind it.
 */
public class SoulWheelScreen extends Screen {
    private final Map<String, LivingEntity> shown = new HashMap<>();
    private int over = -1, age;
    private boolean moved;
    private double startX = -1, startY;

    public SoulWheelScreen() {
        super(Component.literal("Idle Transfiguration"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {}

    private SoulWheel wheel() {
        return minecraft.player == null ? SoulWheel.NEW : SoulWheelKeys.wheel(minecraft.player);
    }

    private float ring() {
        return Math.min(92, height * 0.34f);
    }

    /** Where a place on the wheel is: the fixed four across the top, the kept four across the bottom. */
    public float[] at(int i) {
        float a = Mth.PI * (-1 + (i < 4 ? i + 0.5f : 7.5f - (i - 4) + 0f) / 4f);
        return new float[] {width / 2f + Mth.cos(a) * ring() * 1.12f, height / 2f + Mth.sin(a) * ring()};
    }

    private boolean middle(double mx, double my) {
        return Math.abs(mx - width / 2.0) < 48 && my > height / 2.0 - 12 && my < height / 2.0 + 40;
    }

    private int pointed(double mx, double my) {
        double dx = mx - width / 2.0, dy = my - height / 2.0;
        if (middle(mx, my)) return -1;
        int best = -1;
        double most = -2;
        for (int i = 0; i < SoulWheel.SIZE; i++) {
            float[] p = at(i);
            double x = p[0] - width / 2.0, y = p[1] - height / 2.0, dot = (x * dx + y * dy) / Math.hypot(x, y) / Math.hypot(dx, dy);
            if (dot > most) {
                most = dot;
                best = i;
            }
        }
        return best;
    }

    @Override
    public void tick() {
        age++;
        if (minecraft.player == null || !minecraft.player.isAlive() || !SoulWheelKeys.active()) onClose();
    }

    @Nullable
    private LivingEntity creature(String id) {
        return shown.computeIfAbsent(id, k -> {
            EntityType<?> type = Shapes.type(k);
            if (type == null || !(type.create(minecraft.level, EntitySpawnReason.LOAD) instanceof LivingEntity e)) return null;
            // (Never in the world, but drawing asks for an id.)
            e.setId(-7000 - shown.size());
            return e;
        });
    }

    private static String name(String id) {
        EntityType<?> type = Shapes.type(id);
        return type == null ? "" : Component.translatable(type.getDescriptionId()).getString();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
        if (startX < 0) {
            startX = mouseX;
            startY = mouseY;
        }
        if (Math.hypot(mouseX - startX, mouseY - startY) > 4) moved = true;
        SoulWheel w = wheel();
        over = moved ? pointed(mouseX, mouseY) : -1;
        g.fill(0, 0, width, height, 0x58000000);
        float in = Mth.clamp((age + partial) / 3f, 0, 1);
        in = 1 - (1 - in) * (1 - in);
        float cx = width / 2f, cy = height / 2f;
        for (int i = 0; i < SoulWheel.SIZE; i++) {
            float[] p = at(i);
            float x = Mth.lerp(in, cx, p[0]), y = Mth.lerp(in, cy, p[1]);
            String id = w.at(i);
            // The last one he transfigured waits in the first free place (and goes wherever he puts it).
            boolean waits = w.canKeep() && id.isEmpty() && i == (over >= 0 && w.at(over).isEmpty() ? over : w.free());
            if (waits) id = w.last();
            boolean empty = id.isEmpty(), hover = i == over && !empty, now = i == w.chosen();
            // A patch of himself for each: lit under the one chosen, gone grey where there is nothing, standing up under the pointer.
            float size = 54 * in, lift = hover ? 4 : 0;
            if (in < 1) {
                g.pose().pushMatrix();
                g.pose().translate(x, y);
                g.pose().scale(in, in);
                Vox.button(g, "mahito", 'x', empty || waits ? Vox.Face.OFF : now ? Vox.Face.HOT : Vox.Face.ON, i, 0, 0, age + partial);
                g.pose().popMatrix();
            } else Vox.button(g, "mahito", 'x', empty || waits && !hover ? Vox.Face.OFF : now ? Vox.Face.HOT : Vox.Face.ON, i, x, y - lift, age + partial);
            y -= lift;
            if (empty) {
                Vox.text(g, font, "+", x, y - 9, 2, 0xFF8C96A0, 0);
                continue;
            }
            LivingEntity e = creature(id);
            if (e == null) continue;
            // Each at a size that fills its place, whatever creature it is.
            float room = (hover ? 40 : 34) * in, big = Math.max(e.getBbHeight(), e.getBbWidth() * 1.25f);
            int scale = Math.max(4, Math.round(room / Math.max(0.35f, big))), half = Math.round(size / 2);
            InventoryScreen.extractEntityInInventoryFollowsMouse(g, Math.round(x) - half, Math.round(y) - half, Math.round(x) + half, Math.round(y) + half,
                    scale, 0.0625f, x - 30, y - 6, e);
            if (waits) {
                float beat = 1 + 0.12f * Mth.sin((age + partial) * 0.35f);
                Vox.text(g, font, "+", x + size * 0.3f, y - size * 0.42f, 1.7f * beat, 0xFFFFFFFF, 0);
            }
        }
        String id = w.at(over >= 0 && !w.at(over).isEmpty() ? over : w.chosen());
        boolean free = over >= 0 && w.at(over).isEmpty();
        Vox.text(g, font, free ? w.canKeep() ? "Keep " + name(w.last()) : "Empty" : name(id), cx, cy - 8, 1.3f, 0xFF000000 | Vox.PAPER, 0);
        String under = free ? w.canKeep() ? "let go to keep it here" : "transfigure something new first" : over >= SoulWheel.ALWAYS.size() ? "right click: forget" : over < 0 ? "chosen" : "";
        Vox.text(g, font, under, cx, cy + 6, 0.75f, 0xC0000000 | Vox.PAPER, 0);
        if (w.canKeep() && w.free() < 0) Vox.text(g, font, "Right click a kept one to make room for " + name(w.last()), cx, 14, 0.95f, 0xFF000000 | Vox.PAPER, 0);
        // What happens to a player: a click in the middle turns it round.
        boolean mid = middle(mouseX, mouseY);
        Vox.text(g, font, w.kills() ? "Players die" : "Players live on as it", cx, cy + 20, 0.95f, w.kills() ? 0xFF000000 | Vox.RED : mid ? 0xFFFFFFFF : 0xE0000000 | Vox.PAPER, 0);
        Vox.text(g, font, "click here to change", cx, cy + 31, 0.65f, (mid ? 0xE0000000 : 0x80000000) | Vox.PAPER, 0);
    }

    private void choose(int i) {
        SoulWheel w = wheel();
        if (i >= 0 && w.at(i).isEmpty()) {
            if (w.canKeep()) ClientPlayNetworking.send(new SoulWheelPayload(SoulWheelPayload.KEEP, i));
        } else if (i >= 0 && i != w.chosen()) ClientPlayNetworking.send(new SoulWheelPayload(SoulWheelPayload.PICK, i));
    }

    @Override
    public boolean keyReleased(KeyEvent e) {
        if (InputHandler.key(AbilitySlot.SKILL_5).matches(e)) {
            choose(over);
            onClose();
            return true;
        }
        return super.keyReleased(e);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        if (InputHandler.key(AbilitySlot.SKILL_5).matchesMouse(e)) {
            choose(over);
            onClose();
            return true;
        }
        return super.mouseReleased(e);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
        int i = pointed(e.x(), e.y());
        if (e.button() == 1) {
            if (i >= SoulWheel.ALWAYS.size()) ClientPlayNetworking.send(new SoulWheelPayload(SoulWheelPayload.FORGET, i));
            return true;
        }
        if (e.button() == 0 && i < 0) {
            ClientPlayNetworking.send(new SoulWheelPayload(SoulWheelPayload.MERCY, 0));
            return true;
        }
        if (e.button() == 0) {
            choose(i);
            return true;
        }
        return super.mouseClicked(e, twice);
    }
}
