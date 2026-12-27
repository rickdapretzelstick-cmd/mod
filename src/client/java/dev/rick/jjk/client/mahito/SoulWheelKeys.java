package dev.rick.jjk.client.mahito;

import dev.rick.jjk.client.ClientState;
import dev.rick.jjk.client.input.InputHandler;
import dev.rick.jjk.mahito.MahitoCharacter;
import dev.rick.jjk.mahito.SoulWheel;
import dev.rick.jjk.mahito.SoulWheelPayload;
import dev.rick.jjk.registry.ModAttachments;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/** Mahito's R: a tap is the touch, held it opens the wheel, and twice quickly keeps the last creature he transfigured. */
public final class SoulWheelKeys {
    /** How long it is held before the wheel opens, and how soon the second press has to follow the first. */
    private static final int HOLD = 5, TWICE = 6;
    private static int held = -1, sinceTap = 100;

    private SoulWheelKeys() {}

    public static boolean active() {
        return MahitoCharacter.ID.equals(ClientState.character) && !ClientState.usingTool();
    }

    public static SoulWheel wheel(LocalPlayer p) {
        SoulWheel w = p.getAttached(ModAttachments.SOUL_WHEEL);
        return w == null ? SoulWheel.NEW : w;
    }

    /** Every tick, with whether R is down and whether it was struck since the last. */
    public static void tick(Minecraft mc, LocalPlayer player, boolean down, boolean struck, boolean canAct) {
        sinceTap++;
        if (!canAct) {
            held = -1;
            return;
        }
        if (down) {
            if (held < 0) held = 0;
            if (++held > HOLD) {
                held = -100000;
                mc.gui.setScreen(new SoulWheelScreen());
            }
            return;
        }
        boolean tapped = held > 0 || held < 0 && struck && held > -1000;
        held = -1;
        if (!tapped) return;
        if (sinceTap <= TWICE && wheel(player).canKeep()) {
            ClientPlayNetworking.send(new SoulWheelPayload(SoulWheelPayload.KEEP, 0));
            sinceTap = 100;
            return;
        }
        sinceTap = 0;
        InputHandler.tap(player, dev.rick.jjk.core.ability.AbilitySlot.SKILL_5);
    }
}
