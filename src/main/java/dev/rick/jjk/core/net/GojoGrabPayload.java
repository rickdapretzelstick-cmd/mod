package dev.rick.jjk.core.net;

import dev.rick.jjk.JJK;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Server → the player pulling: where Gojo's cinematic item grab is (docs/GOJO_ITEM_GRAB_PROMPT.md). REACH: the pull
 * began (the arm rises and reaches out). SNATCH: the sweep began; {@code items} are what the fist closes on (drawn in
 * it on the way to the pocket). END: the pull was cancelled before a snatch (the arm drops away).
 */
public record GojoGrabPayload(int phase, List<ItemStack> items) implements CustomPacketPayload {
    public static final int REACH = 0, SNATCH = 1, END = 2;
    public static final Type<GojoGrabPayload> TYPE = new Type<>(JJK.id("gojo_grab"));
    public static final StreamCodec<RegistryFriendlyByteBuf, GojoGrabPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, GojoGrabPayload::phase, ItemStack.OPTIONAL_LIST_STREAM_CODEC, GojoGrabPayload::items, GojoGrabPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
