package dev.rick.jjk.client.mahito;

import dev.rick.jjk.client.ClientState;
import dev.rick.jjk.mahito.MahitoCharacter;
import dev.rick.jjk.mahito.SoulWheel;
import dev.rick.jjk.registry.ModAttachments;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/** Mahito's R: his wheel, open for as long as it is held. */
public final class SoulWheelKeys {
    private static int held;

    private SoulWheelKeys() {}

    public static boolean active() {
        return MahitoCharacter.ID.equals(ClientState.character) && !ClientState.usingTool();
    }

    public static SoulWheel wheel(LocalPlayer p) {
        SoulWheel w = p.getAttached(ModAttachments.SOUL_WHEEL);
        return w == null ? SoulWheel.NEW : w;
    }

    /** Every tick, with whether R is down. */
    public static void tick(Minecraft mc, boolean down) {
        held = down ? held + 1 : 0;
        if (held == 2) mc.gui.setScreen(new SoulWheelScreen());
    }
}
