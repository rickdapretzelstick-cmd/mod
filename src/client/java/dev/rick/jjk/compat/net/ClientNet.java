package dev.rick.jjk.compat.net;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/** Client-side receiving and checks, in the 1.20.5+ shape: (payload, context with client() and player()). */
public final class ClientNet {
    private ClientNet() {}

    public record Context(LocalPlayer player) {
        public Minecraft client() {
            return Minecraft.getInstance();
        }
    }

    public interface Handler<T> {
        void receive(T payload, Context ctx);
    }

    public static <T extends CustomPacketPayload> void registerGlobalReceiver(CustomPacketPayload.Type<T> type, Handler<T> handler) {
        dev.rick.jjk.compat.net.ClientNet.registerGlobalReceiver(PayloadTypeRegistry.packetType(type),
                (packet, player, sender) -> handler.receive(packet, new Context(player)));
    }

    public static boolean canSend(CustomPacketPayload.Type<?> type) {
        return ClientPlayNetworking.canSend(PayloadTypeRegistry.packetType(type));
    }
}
