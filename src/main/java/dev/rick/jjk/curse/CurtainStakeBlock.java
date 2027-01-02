package dev.rick.jjk.curse;

import dev.rick.jjk.JJK;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The stake in the floor of B2F that holds the curtain up ({@link Lairs}). Nothing breaks it but whoever has beaten what guards it. */
public final class CurtainStakeBlock extends Block {
    public static final BooleanProperty BROKEN = BooleanProperty.create("broken");
    public static final Block BLOCK = register();
    private static final VoxelShape WHOLE = Block.box(4, 0, 4, 12, 24, 12), STUMP = Block.box(4, 0, 4, 12, 6, 12);

    private CurtainStakeBlock(BlockBehaviour.Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(BROKEN, false));
    }

    private static Block register() {
        ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, JJK.id("curtain_stake"));
        return Blocks.register(key, CurtainStakeBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(-1.0f, 3600000.0f).noLootTable()
                .noOcclusion().sound(SoundType.WOOD).pushReaction(PushReaction.IMMOVEABLE).lightLevel(s -> s.getValue(BROKEN) ? 0 : 4));
    }

    static void init() {}

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(BROKEN);
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        return s.getValue(BROKEN) ? STUMP : WHOLE;
    }

    @Override
    protected void attack(BlockState s, Level l, BlockPos p, Player who) {
        if (who instanceof ServerPlayer sp) Lairs.struck(sp, p, s);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player who, BlockHitResult hit) {
        if (s.getValue(BROKEN)) return InteractionResult.PASS;
        if (who instanceof ServerPlayer sp) Lairs.struck(sp, p, s);
        return InteractionResult.SUCCESS;
    }
}
