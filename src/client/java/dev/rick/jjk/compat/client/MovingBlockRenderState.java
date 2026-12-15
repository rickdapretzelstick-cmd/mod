package dev.rick.jjk.compat.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** 1.21.9+'s block-model render state (a block drawn anywhere, lit as if at blockPos). */
public class MovingBlockRenderState {
    public BlockPos blockPos = BlockPos.ZERO, randomSeedPos = BlockPos.ZERO;
    public BlockState blockState = Blocks.AIR.defaultBlockState();
    public Object cardinalLighting;
    public Object lightEngine;
    public Holder<Biome> biome;

    /** 0..15, as the level would light this block (override to light it some other way). */
    public int getBrightness(LightLayer layer, BlockPos pos) {
        var level = Minecraft.getInstance().level;
        return level == null ? 15 : level.getBrightness(layer, pos);
    }

    public int getRawBrightness(BlockPos pos, int darken) {
        return Math.max(getBrightness(LightLayer.BLOCK, pos), getBrightness(LightLayer.SKY, pos) - darken);
    }

    public int packedLight() {
        return LightTexture.pack(getBrightness(LightLayer.BLOCK, blockPos), getBrightness(LightLayer.SKY, blockPos));
    }
}
