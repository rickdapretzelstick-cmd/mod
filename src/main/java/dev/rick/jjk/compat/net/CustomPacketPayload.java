package dev.rick.jjk.compat.net;

import net.fabricmc.fabric.api.networking.v1.FabricPacket;
import net.fabricmc.fabric.api.networking.v1.PacketType;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

/** A payload: written and read by the codec it was registered with (PayloadTypeRegistry). */
public interface CustomPacketPayload extends FabricPacket {
    Type<? extends CustomPacketPayload> type();

    @Override
    default PacketType<?> getType() {
        return PayloadTypeRegistry.packetType(type());
    }

    @Override
    default void write(FriendlyByteBuf buf) {
        PayloadTypeRegistry.encode(this, RegistryFriendlyByteBuf.wrap(buf));
    }

    record Type<T extends CustomPacketPayload>(ResourceLocation id) {}
}
