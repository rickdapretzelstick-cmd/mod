package dev.rick.jjk.rest;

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
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** What an item rests on ({@link Rest}). Nothing breaks it. Whoever takes hold of what is on it has begun to pull ({@link Pulls}). */
public final class RestBlock extends Block {
    /** How high its top is: what lies on it lies there. */
    public static final double TOP = 15 / 16.0;
    private static final VoxelShape SHAPE = Shapes.or(Block.box(1, 0, 1, 15, 4, 15), Block.box(3, 4, 3, 13, 11, 13), Block.box(1, 11, 1, 15, 15, 15));
    /** Whose it is, by what it is made of: {@link Rest}'s order. */
    public static final IntegerProperty LOOK = IntegerProperty.create("look", 0, 5);
    public static final Block BLOCK = register();

    private RestBlock(BlockBehaviour.Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(LOOK, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(LOOK);
    }

    private static Block register() {
        ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, JJK.id("sealed_pedestal"));
        return Blocks.register(key, RestBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(-1.0f, 3600000.0f).noLootTable()
                .noOcclusion().sound(SoundType.STONE).pushReaction(PushReaction.IMMOVEABLE).lightLevel(s -> 5));
    }

    static void init() {}

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        return SHAPE;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player who, BlockHitResult hit) {
        if (who instanceof ServerPlayer sp) Pulls.take(sp, p);
        // (Nothing swings: it is a grip, and it is kept.)
        return InteractionResult.CONSUME;
    }
}
