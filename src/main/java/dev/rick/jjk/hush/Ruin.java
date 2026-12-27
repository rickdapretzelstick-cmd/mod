package dev.rick.jjk.hush;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.HoneycombItem;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** What a block is (the land's own, or somebody's), and what the Hush makes of it: always the same at the same spot (docs/THE_HUSH.md, 3). */
final class Ruin {
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final Map<Block, Boolean> LAND = new ConcurrentHashMap<>(), PLANT = new ConcurrentHashMap<>();
    private static final Map<Block, Optional<Block>> WORN = new ConcurrentHashMap<>(), STRIPPED = new ConcurrentHashMap<>();

    private Ruin() {}

    /** Kinds of difference between the world and what its seed alone makes. */
    enum Kind {
        NONE,
        /** Somebody's work beyond doubt. */
        MADE,
        /** The land's own stuff put where there was none; land that was there and isn't. */
        HEAPED, DUG,
        /** Trees, leaves and water, which come and go by themselves: somebody's only if there is something made close by. */
        MAYBE
    }

    // ---------------------------------------------------------------- telling land from work

    /** Things that grow, wither, freeze and melt: never compared. */
    static boolean plant(BlockState s) {
        return PLANT.computeIfAbsent(s.getBlock(), b -> {
            BlockState d = b.defaultBlockState();
            String n = name(b);
            return !(b instanceof CropBlock) && !(b instanceof BaseTorchBlock) && (b instanceof VegetationBlock || b instanceof GrowingPlantBlock || b instanceof MultifaceBlock || b instanceof SnowLayerBlock
                    || b instanceof BambooStalkBlock || b instanceof BambooSaplingBlock || b instanceof SugarCaneBlock || b instanceof CactusBlock || b instanceof CocoaBlock || b instanceof VineBlock
                    || b instanceof PointedDripstoneBlock || b instanceof AmethystClusterBlock || d.is(BlockTags.SAPLINGS) || d.is(BlockTags.FLOWERS) || d.is(BlockTags.ICE) || d.is(BlockTags.CORALS)
                    || d.is(BlockTags.WALL_CORALS) || d.is(BlockTags.CAVE_VINES) || n.equals("snow_block") || n.equals("powder_snow") || n.equals("sea_pickle") || n.equals("hanging_roots") || n.equals("turtle_egg")
                    || n.equals("bubble_column") || n.equals("sniffer_egg") || n.equals("frogspawn") || n.endsWith("moss_carpet") || n.endsWith("hanging_moss") || n.equals("spore_blossom") || n.contains("dripleaf")
                    || n.equals("cactus_flower") || n.equals("resin_clump") || n.equals("dried_ghast"));
        });
    }

    /** What the overworld's ground is made of. */
    static boolean land(BlockState s) {
        return LAND.computeIfAbsent(s.getBlock(), b -> {
            BlockState d = b.defaultBlockState();
            String n = name(b);
            return d.is(BlockTags.BASE_STONE_OVERWORLD) || ground(d) || d.is(BlockTags.SAND) || n.endsWith("_ore") || n.startsWith("infested_") || n.endsWith("coral_block")
                    || n.equals("terracotta") || java.util.List.of("white", "orange", "yellow", "brown", "red", "light_gray").stream().anyMatch(c -> n.equals(c + "_terracotta"))
                    || switch (n) {
                        case "gravel", "suspicious_sand", "suspicious_gravel", "clay", "sandstone", "red_sandstone", "calcite", "dripstone_block", "smooth_basalt", "amethyst_block", "budding_amethyst", "sculk", "sculk_catalyst",
                             "sculk_sensor", "sculk_shrieker", "magma_block", "obsidian", "bedrock", "pumpkin", "melon", "bee_nest", "brown_mushroom_block", "red_mushroom_block", "mushroom_stem", "raw_iron_block",
                             "raw_copper_block", "creaking_heart", "cobweb", "bone_block" -> true;
                        default -> false;
                    };
        });
    }

    /** Soils, which turn into one another. */
    private static boolean ground(BlockState s) {
        return s.is(BlockTags.DIRT) || s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.PODZOL) || s.is(Blocks.MYCELIUM) || s.is(Blocks.MUD) || s.is(BlockTags.MOSS_BLOCKS);
    }

    private static boolean tree(BlockState s) {
        return s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS) && !name(s.getBlock()).startsWith("stripped_");
    }

    private static boolean fluid(BlockState s) {
        return s.getBlock() instanceof LiquidBlock;
    }

    /** How {@code now}, in the world, differs from {@code seed}, what the seed alone makes. */
    static Kind compare(BlockState now, BlockState seed) {
        if (now == seed || now.is(seed.getBlock())) return Kind.NONE;
        boolean gone = now.isAir() || plant(now), none = seed.isAir() || plant(seed);
        if (gone && none) return Kind.NONE;
        if (gone || fluid(now)) {
            if (none || fluid(seed) || tree(seed)) return Kind.MAYBE;
            return Kind.DUG;
        }
        if (tree(now)) return Kind.MAYBE;
        if (land(now)) return none || fluid(seed) ? Kind.HEAPED : Kind.NONE;
        return Kind.MADE;
    }

    private static String name(Block b) {
        Identifier id = BuiltInRegistries.BLOCK.getKey(b);
        return id.getPath();
    }

    // ---------------------------------------------------------------- what years do to it

    /** A number from 0 to 1 that belongs to the spot ({@code salt}: a different one for each use). */
    static float chance(int x, int y, int z, int salt) {
        long h = x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL ^ y * 0x165667B19E3779F9L ^ salt * 0x27D4EB2F165667C5L;
        h = (h ^ h >>> 32) * 0xD6E8FEB86659FD93L;
        h = (h ^ h >>> 32) * 0xD6E8FEB86659FD93L;
        return ((h ^ h >>> 32) & 0xFFFFFF) / (float) 0x1000000;
    }

    /** One block in eight is gone, more in some places than in others. */
    private static boolean lost(int x, int y, int z) {
        float patch = chance(x >> 2, y >> 2, z >> 2, 1);
        return chance(x, y, z, 2) < 0.125f * (patch < 0.5f ? 0.4f : patch < 0.85f ? 1.2f : 2.55f);
    }

    /** What is left of {@code s} there; air if nothing. */
    static BlockState age(BlockState s, int x, int y, int z) {
        if (fluid(s)) return s.getFluidState().is(net.minecraft.tags.FluidTags.LAVA) ? AIR : s;
        Block b = s.getBlock();
        String n = name(b);
        if (dead(b, n) || lost(x, y, z)) return AIR;
        float r = chance(x, y, z, 3);
        if ((n.contains("glass")) && r < 0.8f) return AIR;
        if ((n.endsWith("_carpet") || n.endsWith("_bed") || n.endsWith("banner") || b instanceof CropBlock || n.startsWith("potted_") || n.endsWith("candle")) && r < 0.5f) return AIR;
        // Every light is out.
        if (s.hasProperty(BlockStateProperties.LIT)) s = s.setValue(BlockStateProperties.LIT, false);
        if (s.hasProperty(BlockStateProperties.RESPAWN_ANCHOR_CHARGES)) s = s.setValue(BlockStateProperties.RESPAWN_ANCHOR_CHARGES, 0);
        if (b == Blocks.JACK_O_LANTERN) return Blocks.CARVED_PUMPKIN.withPropertiesOf(s);
        if (s.getLightEmission() > 0) return AIR;
        if (s.hasProperty(BlockStateProperties.POWERED)) s = s.setValue(BlockStateProperties.POWERED, false);
        // Whatever opens stands open.
        if (b instanceof DoorBlock || b instanceof FenceGateBlock || b instanceof TrapDoorBlock && r < 0.7f) return s.setValue(BlockStateProperties.OPEN, true);
        // Stone cracks and greens, copper goes, bark comes off, boards break.
        BlockState old = HoneycombItem.WAX_OFF_BY_BLOCK.get().getOrDefault(b, b).withPropertiesOf(s);
        for (int i = 0; i < 4; i++) {
            Optional<Block> next = WeatheringCopper.getNext(old.getBlock());
            if (next.isEmpty()) break;
            old = next.get().withPropertiesOf(old);
        }
        s = old;
        Optional<Block> worn = WORN.computeIfAbsent(b, k -> named("cracked_" + n).or(() -> named("mossy_" + n)));
        if (r < 0.45f) {
            if (b == Blocks.STONE_BRICKS && r < 0.2f) return Blocks.MOSSY_STONE_BRICKS.defaultBlockState();
            if (worn.isPresent()) return worn.get().withPropertiesOf(s);
            Optional<Block> bare = STRIPPED.computeIfAbsent(b, k -> k.defaultBlockState().is(BlockTags.LOGS) ? named("stripped_" + n) : Optional.empty());
            if (bare.isPresent()) return bare.get().withPropertiesOf(s);
        }
        if (n.endsWith("_planks") && r < 0.2f) {
            String wood = n.substring(0, n.length() - 7);
            float q = chance(x, y, z, 4);
            Optional<Block> part = named(wood + (r < 0.13f ? "_stairs" : "_slab"));
            if (part.isPresent()) {
                BlockState p = part.get().defaultBlockState();
                if (p.hasProperty(StairBlock.FACING)) return p.setValue(StairBlock.FACING, Direction.from2DDataValue((int) (q * 4))).setValue(StairBlock.HALF, q * 8 % 2 < 1 ? Half.TOP : Half.BOTTOM);
                return p.setValue(SlabBlock.TYPE, q < 0.6f ? SlabType.BOTTOM : SlabType.TOP);
            }
        }
        return s;
    }

    /** Things that would go on doing something, or that nobody may have: not there at all. */
    private static boolean dead(Block b, String n) {
        return b instanceof BaseTorchBlock || b instanceof BaseFireBlock || b instanceof RedstoneWireBlock || b instanceof DiodeBlock || b instanceof ObserverBlock || b instanceof TntBlock || b instanceof SpawnerBlock
                || b instanceof GameMasterBlock || b instanceof net.minecraft.world.level.block.piston.MovingPistonBlock || b instanceof net.minecraft.world.level.block.piston.PistonHeadBlock || b instanceof net.minecraft.world.level.block.piston.PistonBaseBlock
                || b instanceof LightBlock || b instanceof BarrierBlock || b instanceof StructureVoidBlock || b == Blocks.REDSTONE_BLOCK || b == Blocks.DRAGON_EGG || b == Blocks.SCULK_SHRIEKER || b == Blocks.SCULK_SENSOR
                || b == Blocks.CALIBRATED_SCULK_SENSOR || b.defaultBlockState().is(BlockTags.PORTALS) || n.equals("trial_spawner") || n.equals("vault") || n.startsWith("end_portal") || n.equals("hush_gate");
    }

    private static Optional<Block> named(String path) {
        return BuiltInRegistries.BLOCK.getOptional(Identifier.withDefaultNamespace(path));
    }
}
