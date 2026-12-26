package dev.rick.jjk.firstdeath;

import dev.rick.jjk.JJK;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client → server: the thought picked ({@code 0..5}), or {@link #SKIP} to go straight to the end of the scene. */
public record FirstDeathAnswerPayload(int thought) implements CustomPacketPayload {
    public static final int SKIP = -1;
    public static final Type<FirstDeathAnswerPayload> TYPE = new Type<>(JJK.id("first_death_answer"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FirstDeathAnswerPayload> CODEC = StreamCodec.of(
            (b, p) -> b.writeByte(p.thought), b -> new FirstDeathAnswerPayload(b.readByte()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
