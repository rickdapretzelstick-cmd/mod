package dev.rick.jjk.compat;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** 1.20.1 keys attribute modifiers by UUID, not by id: a stable UUID per id keeps the mod's id-based code working. */
public final class Attr {
    private Attr() {}

    public static UUID uuid(ResourceLocation id) {
        return UUID.nameUUIDFromBytes(id.toString().getBytes(StandardCharsets.UTF_8));
    }

    public static AttributeModifier mod(ResourceLocation id, double amount, AttributeModifier.Operation op) {
        return new AttributeModifier(uuid(id), id.toString(), amount, op);
    }

    public static boolean has(AttributeInstance a, ResourceLocation id) {
        return a.getModifier(uuid(id)) != null;
    }
}
