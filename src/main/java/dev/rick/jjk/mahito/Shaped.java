package dev.rick.jjk.mahito;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;

import java.util.UUID;

/** On a body Mahito made out of somebody: whose work it is, and whether it fights for him (a beast, a monster) or not (a cow). */
public record Shaped(UUID by, boolean serves) {
    public static final Codec<Shaped> CODEC = RecordCodecBuilder.create(i -> i.group(
            UUIDUtil.CODEC.fieldOf("by").forGetter(Shaped::by),
            Codec.BOOL.fieldOf("serves").forGetter(Shaped::serves)).apply(i, Shaped::new));
}
