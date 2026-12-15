package dev.rick.jjk.compat;

import dev.rick.jjk.JJK;
import dev.rick.jjk.compat.net.CustomPacketPayload;
import dev.rick.jjk.compat.net.RegistryFriendlyByteBuf;
import dev.rick.jjk.compat.net.StreamCodec;
import net.minecraft.world.entity.player.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A player's movement keys as the server last heard them. 1.21.2+ sends these to the server for every player; 1.20.1
 * only does while riding, so the client sends them itself (one byte, only when they change).
 */
public record MoveInput(boolean forward, boolean backward, boolean left, boolean right, boolean jump, boolean shift) {
    public static final MoveInput EMPTY = new MoveInput(false, false, false, false, false, false);
    private static final Map<UUID, MoveInput> LAST = new ConcurrentHashMap<>();

    public static MoveInput of(Player p) {
        return LAST.getOrDefault(p.getUUID(), EMPTY);
    }

    public static void set(Player p, int bits) {
        LAST.put(p.getUUID(), fromBits(bits));
    }

    public static void forget(Player p) {
        LAST.remove(p.getUUID());
    }

    public int bits() {
        return (forward ? 1 : 0) | (backward ? 2 : 0) | (left ? 4 : 0) | (right ? 8 : 0) | (jump ? 16 : 0) | (shift ? 32 : 0);
    }

    public static MoveInput fromBits(int b) {
        return new MoveInput((b & 1) != 0, (b & 2) != 0, (b & 4) != 0, (b & 8) != 0, (b & 16) != 0, (b & 32) != 0);
    }

    /** Client → server: the movement keys changed. */
    public record Payload(int bits) implements CustomPacketPayload {
        public static final Type<Payload> TYPE = new Type<>(JJK.id("move_input"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Payload> CODEC =
                StreamCodec.of((buf, p) -> buf.writeByte(p.bits), buf -> new Payload(buf.readByte()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
