package dev.rick.jjk.registry;

import dev.rick.jjk.JJK;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/**
 * Domain structure blocks. They only ever exist while a domain is active and are always restored away afterwards.
 * Unbreakable, blast-proof, immovable and lootless so nothing can tunnel through a domain barrier.
 */
public final class ModBlocks {
    public static final Block DOMAIN_BARRIER = register("domain_barrier", 3);
    public static final Block DOMAIN_FLOOR = register("domain_floor", 7);
    /** Idle Death Gamble: an endless white room (floor and walls the same flat, self-lit white). */
    public static final Block IDG_BARRIER = register("idg_barrier", 15);
    public static final Block IDG_FLOOR = register("idg_floor", 12);
    /** Malevolent Shrine: a black void over a shallow pool of blood. */
    public static final Block SHRINE_BARRIER = register("shrine_barrier", 0);
    public static final Block SHRINE_FLOOR = register("shrine_floor", 10);
    /** The shrine itself: what makes it solid. Never seen; the client draws the shrine. */
    public static final Block SHRINE_SOLID = registerUnseen("shrine_solid");
    /** Authentic Mutual Love: a pale stone platform under a black sky. */
    public static final Block AML_BARRIER = register("aml_barrier", 0);
    public static final Block AML_FLOOR = register("aml_floor", 9);

    /** Moon on Still Water: black, still water under nothing. */
    public static final Block MOON_BARRIER = register("moon_barrier", 0);
    public static final Block MOON_FLOOR = register("moon_floor", 14);

    /** What the disasters' domains are made of: the inside of a volcano, a meadow, a beach. */
    public static final Block COFFIN_BARRIER = register("coffin_barrier", 4), COFFIN_FLOOR = register("coffin_floor", 9);
    public static final Block GROVE_BARRIER = register("grove_barrier", 13), GROVE_FLOOR = register("grove_floor", 12);
    public static final Block SHORE_BARRIER = register("shore_barrier", 14), SHORE_FLOOR = register("shore_floor", 13);

    // Model-only blocks: never placed in the world, only drawn by renderers (Hakari's doors and balls, and the trains and
    // seven-segment counters inside his domain),
    // so his techniques are made of real Minecraft block models and textures.
    public static final Block SHUTTER_PANEL = register("shutter_panel", 0);
    public static final Block GAMBLE_DOOR = register("gamble_door", 0);
    public static final Block PACHINKO_BALL = register("pachinko_ball", 0);
    public static final PropBlock IDG_PROP = registerProp();

    private ModBlocks() {}

    private static Block register(String name, int light) {
        ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, JJK.id(name));
        return Blocks.register(key, BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(-1.0f, 3600000.0f).noLootTable()
                .lightLevel(s -> light).pushReaction(PushReaction.IMMOVEABLE));
    }

    private static Block registerUnseen(String name) {
        ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, JJK.id(name));
        return Blocks.register(key, UnseenBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.NONE).strength(-1.0f, 3600000.0f).noLootTable()
                .noOcclusion().isSuffocating((s, l, p) -> false).pushReaction(PushReaction.IMMOVEABLE));
    }

    /** Solid, and not drawn. */
    public static final class UnseenBlock extends Block {
        public UnseenBlock(BlockBehaviour.Properties p) {
            super(p);
        }

        @Override
        protected net.minecraft.world.level.block.RenderShape getRenderShape(net.minecraft.world.level.block.state.BlockState s) {
            return net.minecraft.world.level.block.RenderShape.INVISIBLE;
        }
    }

    private static PropBlock registerProp() {
        ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, JJK.id("idg_prop"));
        return (PropBlock) Blocks.register(key, PropBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(-1.0f, 3600000.0f)
                .noLootTable().lightLevel(s -> 15).pushReaction(PushReaction.IMMOVEABLE));
    }

    public static boolean isDomainBlock(net.minecraft.world.level.block.state.BlockState s) {
        return s.is(DOMAIN_BARRIER) || s.is(DOMAIN_FLOOR) || s.is(IDG_BARRIER) || s.is(IDG_FLOOR) || s.is(SHRINE_BARRIER) || s.is(SHRINE_FLOOR) || s.is(SHRINE_SOLID)
                || s.is(AML_BARRIER) || s.is(AML_FLOOR) || s.is(MOON_BARRIER) || s.is(MOON_FLOOR)
                || s.is(COFFIN_BARRIER) || s.is(COFFIN_FLOOR) || s.is(GROVE_BARRIER) || s.is(GROVE_FLOOR) || s.is(SHORE_BARRIER) || s.is(SHORE_FLOOR);
    }

    /** A prop drawn inside Idle Death Gamble: {@link #TRAIN_CAR}, {@link #LED_SEGMENT} or {@link #KIOSK}. */
    public static final class PropBlock extends Block {
        public static final int TRAIN_CAR = 0, LED_SEGMENT = 1, KIOSK = 2;
        public static final net.minecraft.world.level.block.state.properties.IntegerProperty PART =
                net.minecraft.world.level.block.state.properties.IntegerProperty.create("part", 0, 2);

        public PropBlock(BlockBehaviour.Properties p) {
            super(p);
            registerDefaultState(stateDefinition.any().setValue(PART, 0));
        }

        @Override
        protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<Block, net.minecraft.world.level.block.state.BlockState> b) {
            b.add(PART);
        }
    }

    public static void init() {}
}
