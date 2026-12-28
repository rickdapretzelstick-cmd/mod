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
    /** How far Sukuna's marks are over them, and how wide they smile (0..1). */
    public static final RenderStateDataKey<Float> MARKED = RenderStateDataKey.create(() -> "jjk:marked");
    /** How much there is of a pompadour (0: none; a little over 1, as it springs up). */
    /** How burnt that is (0..1); from 1 to 2 it is alight. */
    public static final RenderStateDataKey<Float> BURNT = RenderStateDataKey.create(() -> "jjk:burnt");
    public static final RenderStateDataKey<Float> POMPADOUR = RenderStateDataKey.create(() -> "jjk:pompadour");
    public static final int BLINDFOLD = 1, AWAKENED = 2, SUKUNA = 4, CURSED_PARTNERS = 8, KATANA = 16, STEEL_ARM = 32, NEW_SHADOW = 64, SCABBARD_OUT = 128, BLADE_HIDDEN = 256, SHEATHED_POSE = 512;
    /** Her hand has only the handle for a frame or two: the blade is going into the scabbard's mouth, or just out of it. */
    public static final int BLADE_BARE = 1024;
    /** Her sword is shut in its sheath for good (for now) and she has the whole of it in her fist. */
    public static final int SHEATH_HAND = 2048;
    /** 0..255 from this bit up: how far her sword is slid out of the scabbard (client/render/YutaGear.MIWA_SLIDE). */
    public static final int SLIDE_SHIFT = 16;

    private PoseKeys() {}
}
