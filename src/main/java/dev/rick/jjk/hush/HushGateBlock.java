package dev.rick.jjk.hush;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Every piece of a standing gate ({@link HushGates}); tools/gen_hush_assets.py draws them. The veil lets one through. */
public final class HushGateBlock extends Block {
    public enum Part implements StringRepresentable {
        FOOT, POST, JOINT, TIE, STRUT, BEAM, END_LEFT, END_RIGHT, VEIL, HEM, RING;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        boolean cloth() {
            return this == VEIL || this == HEM;
        }
    }

    public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);
    /** Which way the beam runs. */
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;

    HushGateBlock(BlockBehaviour.Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(PART, Part.POST).setValue(AXIS, Direction.Axis.X));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(PART, AXIS);
    }

    private static VoxelShape along(BlockState s, double x0, double y0, double z0, double x1, double y1, double z1) {
        return s.getValue(AXIS) == Direction.Axis.X ? Block.box(x0, y0, z0, x1, y1, z1) : Block.box(z0, y0, x0, z1, y1, x1);
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        return switch (s.getValue(PART)) {
            case FOOT -> Shapes.or(Block.box(2, 0, 2, 14, 5, 14), Block.box(4, 0, 4, 12, 16, 12));
            case POST -> Block.box(4, 0, 4, 12, 16, 12);
            case JOINT -> Shapes.or(Block.box(4, 0, 4, 12, 16, 12), along(s, 0, 4, 5, 16, 11, 11));
            case TIE -> along(s, 0, 4, 5, 16, 11, 11);
            case STRUT -> along(s, 4, 0, 6, 12, 16, 10);
            case BEAM, END_LEFT, END_RIGHT -> along(s, 0, 0, 2, 16, 12, 14);
            case VEIL, HEM -> along(s, 0, 0, 7, 16, 16, 9);
            case RING -> along(s, 2, 0, 7, 14, 14, 9);
        };
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        return s.getValue(PART).cloth() ? Shapes.empty() : getShape(s, l, p, c);
    }

    @Override
    protected VoxelShape getEntityInsideCollisionShape(BlockState s, BlockGetter l, BlockPos p, Entity e) {
        return s.getValue(PART).cloth() ? getShape(s, l, p, CollisionContext.empty()) : Shapes.empty();
    }

    @Override
    protected void entityInside(BlockState s, Level l, BlockPos p, Entity e, InsideBlockEffectApplier effects, boolean precise) {
        if (e instanceof ServerPlayer sp && s.getValue(PART).cloth()) HushGates.inVeil(sp);
    }
}
