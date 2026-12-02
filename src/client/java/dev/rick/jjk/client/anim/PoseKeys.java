package dev.rick.jjk.client.anim;

import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;

public final class PoseKeys {
    public static final RenderStateDataKey<PoseFrame> FRAME = RenderStateDataKey.create(() -> "jjk:pose");
    /** Visual state flags (blindfold / awakened). */
    public static final RenderStateDataKey<Integer> VISUAL = RenderStateDataKey.create(() -> "jjk:visual");
    /** 0..1: how far the blindfold has been pulled down (during the awakening animation). */
    public static final RenderStateDataKey<Float> BLINDFOLD_OFF = RenderStateDataKey.create(() -> "jjk:blindfold_off");
    /** The entity a humanoid render state was extracted from (so the model can record where its hands ended up). */
    public static final RenderStateDataKey<Integer> ENTITY = RenderStateDataKey.create(() -> "jjk:entity");
    public static final int BLINDFOLD = 1, AWAKENED = 2, SUKUNA = 4, CURSED_PARTNERS = 8, KATANA = 16, STEEL_ARM = 32, NEW_SHADOW = 64, SCABBARD_OUT = 128, BLADE_HIDDEN = 256, SHEATHED_POSE = 512;

    private PoseKeys() {}
}
