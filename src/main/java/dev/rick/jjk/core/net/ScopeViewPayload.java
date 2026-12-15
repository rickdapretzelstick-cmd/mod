package dev.rick.jjk.core.net;

import dev.rick.jjk.JJK;
import dev.rick.jjk.compat.net.RegistryFriendlyByteBuf;
import dev.rick.jjk.compat.net.StreamCodec;
import dev.rick.jjk.compat.net.CustomPacketPayload;

/**
 * Server → a player at a mounted scope: looking through it ({@code on}), how far the anomaly has resolved for them
 * (0..1; 1 once revealed) and whether it is revealed (then the next use steps through).
 */
public record ScopeViewPayload(boolean on, float progress, boolean revealed, double ex, double ey, double ez) implements CustomPacketPayload {
    /** The view through the scope from its front lens at {@code (ex, ey, ez)} (all zero: no change of view). */
    public ScopeViewPayload(boolean on, float progress, boolean revealed) {
        this(on, progress, revealed, 0, 0, 0);
    }

    public static final Type<ScopeViewPayload> TYPE = new Type<>(JJK.id("scope_view"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScopeViewPayload> CODEC = StreamCodec.of((buf, p) -> {
        buf.writeBoolean(p.on);
        buf.writeFloat(p.progress);
        buf.writeBoolean(p.revealed);
        buf.writeDouble(p.ex);
        buf.writeDouble(p.ey);
        buf.writeDouble(p.ez);
    }, buf -> new ScopeViewPayload(buf.readBoolean(), buf.readFloat(), buf.readBoolean(), buf.readDouble(), buf.readDouble(), buf.readDouble()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
