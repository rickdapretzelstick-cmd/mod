package dev.rick.jjk.compat.client;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;

/** 26.x's colour families (Blocks.CONCRETE.pick(colour)) as 1.20.1's one block per colour. */
public final class DyedBlocks {
    private DyedBlocks() {}

    public static final Family CONCRETE = new Family("concrete"), DYED_TERRACOTTA = new Family("terracotta"), WOOL = new Family("wool");

    public record Family(String suffix) {
        public Block pick(DyeColor c) {
            return BuiltInRegistries.BLOCK.get(new ResourceLocation("minecraft", c.getName() + "_" + suffix));
        }
    }
}
