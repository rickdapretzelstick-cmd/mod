package dev.rick.jjk.compat.net;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Server-side receiving and checks, in the 1.20.5+ shape: (payload, context with player() and server()). */
public final class ServerNet {
    private ServerNet() {}

    public record Context(ServerPlayer player) {
        public MinecraftServer server() {
            return player.getServer();
        }
    }

    public interface Handler<T> {
        void receive(T payload, Context ctx);
    }

    public static <T extends CustomPacketPayload> void registerGlobalReceiver(CustomPacketPayload.Type<T> type, Handler<T> handler) {
        dev.rick.jjk.compat.net.ServerNet.registerGlobalReceiver(PayloadTypeRegistry.packetType(type),
                (packet, player, sender) -> handler.receive(packet, new Context(player)));
    }

    public static boolean canSend(ServerPlayer player, CustomPacketPayload.Type<?> type) {
        return ServerPlayNetworking.canSend(player, PayloadTypeRegistry.packetType(type));
    }
}
