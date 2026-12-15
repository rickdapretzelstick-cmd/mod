package dev.rick.jjk.compat.net;

import net.fabricmc.fabric.api.networking.v1.PacketType;

import java.util.HashMap;
import java.util.Map;

/** Registers each payload's codec, as 1.20.5+ Fabric API's PayloadTypeRegistry does, and makes its PacketType. */
public final class PayloadTypeRegistry {
    private record Entry(PacketType<?> packet, StreamCodec<? super RegistryFriendlyByteBuf, ?> codec) {}

    private static final Map<CustomPacketPayload.Type<?>, Entry> ENTRIES = new HashMap<>();
    private static final PayloadTypeRegistry INSTANCE = new PayloadTypeRegistry();

    private PayloadTypeRegistry() {}

    public static PayloadTypeRegistry serverboundPlay() {
        return INSTANCE;
    }

    public static PayloadTypeRegistry clientboundPlay() {
        return INSTANCE;
    }

    public <T extends CustomPacketPayload> void register(CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec) {
        PacketType<T> packet = PacketType.create(type.id(), buf -> codec.decode(RegistryFriendlyByteBuf.wrap(buf)));
        ENTRIES.put(type, new Entry(packet, codec));
    }

    @SuppressWarnings("unchecked")
    public static <T extends CustomPacketPayload> PacketType<T> packetType(CustomPacketPayload.Type<T> type) {
        Entry e = ENTRIES.get(type);
        if (e == null) throw new IllegalStateException("Payload not registered: " + type.id());
        return (PacketType<T>) e.packet();
    }

    @SuppressWarnings("unchecked")
    static void encode(CustomPacketPayload payload, RegistryFriendlyByteBuf buf) {
        Entry e = ENTRIES.get(payload.type());
        if (e == null) throw new IllegalStateException("Payload not registered: " + payload.type().id());
        ((StreamCodec<RegistryFriendlyByteBuf, CustomPacketPayload>) e.codec()).encode(buf, payload);
    }
}
