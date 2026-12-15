/**
 * The 1.20.1 port's stand-ins for the 1.20.5+ payload API the 26.3 mod is written against (CustomPacketPayload,
 * StreamCodec, ByteBufCodecs, RegistryFriendlyByteBuf, PayloadTypeRegistry), built on Fabric API 1.20.1's FabricPacket /
 * PacketType, so the payload classes stay as they are on the main line. Handlers run on the game thread, as in 26.3.
 */
package dev.rick.jjk.compat.net;
