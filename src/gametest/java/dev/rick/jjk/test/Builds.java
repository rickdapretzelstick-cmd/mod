package dev.rick.jjk.test;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;

/** Things somebody might build, for the Hush to make ruins of (HushRuinTests, HushClientTest). */
final class Builds {
    private Builds() {}

    private static void set(ServerLevel l, BlockPos p, BlockState s) {
        l.setBlock(p, s, Block.UPDATE_CLIENTS);
    }

    /** One small house, 9 by 7, its floor at the height of {@code o}, its door to the north: a chest of diamonds inside, and a block of them. */
    static void house(ServerLevel l, BlockPos o) {
        for (int x = -1; x <= 9; x++) for (int z = -3; z <= 7; z++) for (int y = 1; y <= 9; y++) set(l, o.offset(x, y, z), Blocks.AIR.defaultBlockState());
        for (int x = 0; x < 9; x++) for (int z = 0; z < 7; z++) {
            for (int y = 1; y <= 4; y++) set(l, o.offset(x, -y, z), Blocks.STONE_BRICKS.defaultBlockState());
            boolean edge = x == 0 || x == 8 || z == 0 || z == 6, corner = (x == 0 || x == 8) && (z == 0 || z == 6);
            set(l, o.offset(x, 0, z), (edge ? Blocks.COBBLESTONE : Blocks.SPRUCE_PLANKS).defaultBlockState());
            for (int y = 1; y <= 4; y++) if (edge) {
                boolean window = y == 2 || y == 3;
                window &= z == 0 || z == 6 ? x == 2 || x == 6 : z == 3;
                set(l, o.offset(x, y, z), corner ? Blocks.OAK_LOG.defaultBlockState() : y == 1 ? Blocks.COBBLESTONE.defaultBlockState() : window ? Blocks.GLASS.defaultBlockState() : Blocks.OAK_PLANKS.defaultBlockState());
            }
            set(l, o.offset(x, 5, z), Blocks.OAK_PLANKS.defaultBlockState());
        }
        for (int x = -1; x < 10; x++) for (int k = 0; k < 4; k++) {
            set(l, o.offset(x, 5 + k, k - 1), Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH).setValue(StairBlock.HALF, Half.BOTTOM));
            set(l, o.offset(x, 5 + k, 7 - k), Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH).setValue(StairBlock.HALF, Half.BOTTOM));
            if (k == 3) set(l, o.offset(x, 8, 3), Blocks.DARK_OAK_PLANKS.defaultBlockState());
            if ((x == 0 || x == 8) && k > 0) for (int z = k; z <= 6 - k; z++) set(l, o.offset(x, 5 + k, z), Blocks.OAK_PLANKS.defaultBlockState());
        }
        BlockState door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH);
        set(l, o.offset(4, 1, 0), door);
        set(l, o.offset(4, 2, 0), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        set(l, o.offset(4, 0, -1), Blocks.STONE_BRICK_SLAB.defaultBlockState());
        for (int x = 2; x <= 6; x += 4) set(l, o.offset(x, 3, 1), Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, Direction.SOUTH));
        set(l, o.offset(1, 1, 5), Blocks.CHEST.defaultBlockState());
        for (int i = 0; i < 27; i++) ((Container) l.getBlockEntity(o.offset(1, 1, 5))).setItem(i, new ItemStack(Items.DIAMOND, 64));
        set(l, o.offset(2, 1, 5), Blocks.DIAMOND_BLOCK.defaultBlockState());
        set(l, o.offset(3, 1, 5), Blocks.CRAFTING_TABLE.defaultBlockState());
        set(l, o.offset(4, 1, 5), Blocks.FURNACE.defaultBlockState().setValue(FurnaceBlock.LIT, true));
        set(l, o.offset(4, 4, 3), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        BlockState bed = Blocks.BED.red().defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH);
        set(l, o.offset(7, 1, 4), bed);
        set(l, o.offset(7, 1, 5), bed.setValue(BedBlock.PART, BedPart.HEAD));
        for (int z = -3; z < 0; z++) set(l, o.offset(4, 0, z - (z == -1 ? 1 : 0)), Blocks.COBBLESTONE.defaultBlockState());
        for (int x = -1; x <= 9; x++) if (x != 4) set(l, o.offset(x, 1, -3), Blocks.OAK_FENCE.defaultBlockState().setValue(FenceBlock.EAST, x < 9 && x != 3).setValue(FenceBlock.WEST, x > -1 && x != 5));
        set(l, o.offset(4, 1, -3), Blocks.OAK_FENCE_GATE.defaultBlockState());
    }

    /** A base {@code n} by {@code n}: floors, walls every eight blocks, three storeys. */
    static void base(ServerLevel l, BlockPos o, int n) {
        for (int x = 0; x < n; x++) for (int z = 0; z < n; z++) for (int y = 0; y <= 12; y++) {
            boolean floor = y % 4 == 0, wall = x % 8 == 0 || z % 8 == 0;
            set(l, o.offset(x, y, z), floor ? Blocks.STONE_BRICKS.defaultBlockState() : wall ? (y % 4 == 2 && (x + z) % 3 == 0 ? Blocks.GLASS : Blocks.SPRUCE_PLANKS).defaultBlockState() : Blocks.AIR.defaultBlockState());
        }
    }
}
