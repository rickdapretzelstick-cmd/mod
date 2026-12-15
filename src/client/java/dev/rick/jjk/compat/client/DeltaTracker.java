package dev.rick.jjk.compat.client;

/** 1.21+'s DeltaTracker: the frame's partial tick. */
public record DeltaTracker(float partialTick) {
    public float getGameTimeDeltaPartialTick(boolean ignoreFreeze) {
        return partialTick;
    }

    public float getGameTimeDeltaTicks() {
        return net.minecraft.client.Minecraft.getInstance().getDeltaFrameTime();
    }
}
