package dev.rick.jjk.yuta;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.ability.AbilitySlot;
import dev.rick.jjk.core.ability.Casters;
import dev.rick.jjk.core.fx.Fx;
import dev.rick.jjk.core.utility.Utilities;
import dev.rick.jjk.core.world.BlockSnapshots;
import dev.rick.jjk.progression.tool.kit.CursedKits;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.BlastFurnaceMenu;
import net.minecraft.world.inventory.BrewingStandMenu;
import net.minecraft.world.inventory.CartographyTableMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.inventory.FurnaceMenu;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.inventory.LoomMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.inventory.SmokerMenu;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlastFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.entity.SmokerBlockEntity;
import net.minecraft.world.level.block.piston.MovingPistonBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.piston.PistonHeadBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Yuta's utility kit in Vanilla mode (docs/RIKA_CARRY_PROMPT.md): Rika lifts any block he could break (and the hardest
 * ones too, but never an unbreakable one) out of the world into her arms and puts it down where he looks (R), and the
 * block keeps working while she holds it: G opens it, as a chest, a crafting table, a furnace's slots, his ender chest.
 *
 * <p>The block's data travels with it as a live block entity she holds (out of the world: it never ticks, so a furnace
 * pauses). Every menu onto it is valid only while she still holds it, so the block in her arms is the only copy until it
 * is back in the world, and on every way out (death, logging out, Combat Mode, another character, Rika gone, the
 * server stopping) she sets it down by him, or, with nowhere to put it, it drops as its item with its contents.
 */
public final class RikaCarry {
    private RikaCarry() {}

    /** Ticks a block takes to fly between the world and her arms. */
    public static final int FLY_TICKS = 10;

    /** One block of what she carries: where it sits from the first, what it is, and its live data (null: none). */
    record Part(BlockPos offset, BlockState state, @Nullable BlockEntity live) {}

    static final class Carry {
        final List<Part> parts;
        /** Which way he faced when she lifted it (it is put down turned by however far he has turned since). */
        final float yaw;
        final RikaEntity rika;
        final ServerPlayer player;
        final long liftedAt;
        /** Setting down: where, turned how, and since when (or null while held). */
        @Nullable BlockPos placeAt;
        Rotation placeRot = Rotation.NONE;
        long placeStart;

        Carry(List<Part> parts, float yaw, RikaEntity rika, ServerPlayer player, long liftedAt) {
            this.parts = parts;
            this.yaw = yaw;
            this.rika = rika;
            this.player = player;
            this.liftedAt = liftedAt;
        }

        Part first() {
            return parts.get(0);
        }
    }

    private static final Map<UUID, Carry> CARRIES = new HashMap<>();

    private static JJKConfig.Utility cfg() {
        return JJKConfig.get().utility;
    }

    public static void register() {
        Utilities.register(YutaCharacter.ID, AbilitySlot.SKILL_5, new Utilities.Utility() {
            @Override
            public boolean press(ServerPlayer player, AbilityCaster caster) {
                return CARRIES.containsKey(player.getUUID()) ? setDown(player) : lift(player, caster);
            }

            @Override
            public int cooldown() {
                return cfg().rikaCarryCooldown;
            }
        });
        Utilities.register(YutaCharacter.ID, AbilitySlot.ULTIMATE, new Utilities.Utility() {
            @Override
            public boolean press(ServerPlayer player, AbilityCaster caster) {
                return open(player);
            }

            @Override
            public int cooldown() {
                return 4;
            }
        });
    }

    /** What she holds for this player (tests), or null. */
    @Nullable
    public static BlockState carried(ServerPlayer player) {
        Carry c = CARRIES.get(player.getUUID());
        return c == null ? null : c.first().state();
    }

    /** The live block entity she holds for this player (tests), or null. */
    @Nullable
    public static BlockEntity carriedData(ServerPlayer player) {
        Carry c = CARRIES.get(player.getUUID());
        return c == null ? null : c.first().live();
    }

    public static boolean isSettingDown(ServerPlayer player) {
        Carry c = CARRIES.get(player.getUUID());
        return c != null && c.placeAt != null;
    }

    // ---------------------------------------------------------------- lifting

    /** Whether Rika may lift this block at all (whoever asks). */
    public static boolean liftable(ServerLevel level, BlockPos pos, BlockState state) {
        if (state.isAir() || state.getBlock() instanceof LiquidBlock || state.is(BlockTags.FIRE)) return false;
        // Unbreakable: bedrock, barriers, portal frames, command and structure blocks, light blocks...
        if (state.getDestroySpeed(level, pos) < 0) return false;
        Block b = state.getBlock();
        if (b instanceof MovingPistonBlock || b instanceof PistonHeadBlock) return false;
        if (b instanceof PistonBaseBlock && state.getValue(BlockStateProperties.EXTENDED)) return false;
        return level.isInWorldBounds(pos);
    }

    /** The other half of a two-part block (a door, a bed, a tall plant, a double chest), or null. */
    @Nullable
    static BlockPos otherHalf(BlockPos pos, BlockState state) {
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
            return state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER ? pos.above() : pos.below();
        }
        if (state.getBlock() instanceof BedBlock && state.hasProperty(BlockStateProperties.BED_PART)) {
            Direction f = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
            return state.getValue(BlockStateProperties.BED_PART) == BedPart.FOOT ? pos.relative(f) : pos.relative(f.getOpposite());
        }
        if (state.getBlock() instanceof ChestBlock && state.hasProperty(ChestBlock.TYPE) && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            return pos.relative(ChestBlock.getConnectedDirection(state));
        }
        return null;
    }

    /** A block-break permission check fired at other mods (protection, logging), still waiting for its outcome. */
    private record BreakCheck(BlockPos pos, BlockState state, @Nullable BlockEntity be) {}

    /**
     * Asks other mods whether the player may break this block, the way a real break does. Every check that passes is
     * left open in {@code open} and must be closed with {@link #close} (AFTER once lifted, CANCELED if not), exactly as a
     * real break pairs its events: mods count them (world restoration does), and an unclosed check left them thinking a
     * player was still mid-break forever.
     */
    private static boolean mayBreak(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state, List<BreakCheck> open) {
        if (!player.mayBuild() || !level.mayInteract(player, pos)) return false;
        BlockEntity be = level.getBlockEntity(pos);
        boolean ok = PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(level, player, pos, state, be);
        if (ok) open.add(new BreakCheck(pos, state, be));
        else PlayerBlockBreakEvents.CANCELED.invoker().onBlockBreakCanceled(level, player, pos, state, be);
        return ok;
    }

    /** Closes every open check: AFTER if the blocks were lifted ({@code done}), else CANCELED. */
    private static void close(ServerPlayer player, ServerLevel level, List<BreakCheck> open, boolean done) {
        for (BreakCheck b : open) {
            if (done) PlayerBlockBreakEvents.AFTER.invoker().afterBlockBreak(level, player, b.pos(), b.state(), b.be());
            else PlayerBlockBreakEvents.CANCELED.invoker().onBlockBreakCanceled(level, player, b.pos(), b.state(), b.be());
        }
        open.clear();
    }

    static boolean lift(ServerPlayer player, AbilityCaster caster) {
        if (!(player.level() instanceof ServerLevel level)) return false;
        BlockHitResult hit = look(player, level, cfg().rikaCarryReach, ClipContext.Block.OUTLINE);
        if (hit == null) return false;
        BlockPos pos = hit.getBlockPos();
        BlockState state = level.getBlockState(pos);
        List<BreakCheck> open = new ArrayList<>();
        if (!liftable(level, pos, state) || !mayBreak(player, level, pos, state, open)) {
            close(player, level, open, false);
            refuse(player, "Rika can't lift that");
            return false;
        }
        List<BlockPos> at = new ArrayList<>(List.of(pos));
        BlockPos other = otherHalf(pos, state);
        if (other != null && level.getBlockState(other).is(state.getBlock())) {
            BlockState os = level.getBlockState(other);
            if (!liftable(level, other, os) || !mayBreak(player, level, other, os, open)) {
                close(player, level, open, false);
                refuse(player, "Rika can't lift that");
                return false;
            }
            at.add(other);
        }
        if (!caster.spend(cfg().rikaCarryCost)) {
            close(player, level, open, false);
            refuse(player, "Not enough cursed energy");
            return false;
        }
        RikaEntity rika = YutaCombat.summonRika(player);
        if (rika == null) {
            close(player, level, open, false);
            return false;
        }
        boolean lifted = liftAt(player, level, rika, at);
        close(player, level, open, lifted);
        return lifted;
    }

    /** Takes the blocks at {@code at} (the first is the one aimed at) into Rika's arms. */
    static boolean liftAt(ServerPlayer player, ServerLevel level, RikaEntity rika, List<BlockPos> at) {
        BlockPos origin = at.get(0);
        List<Part> parts = new ArrayList<>();
        // Copy every part first (a loot chest is filled now, as opening it would), then empty it so nothing spills.
        for (BlockPos p : at) {
            BlockState st = level.getBlockState(p);
            BlockEntity be = level.getBlockEntity(p);
            if (be instanceof RandomizableContainerBlockEntity rc) rc.unpackLootTable(player);
            CompoundTag tag = BlockSnapshots.blockEntity(level, p, st);
            BlockEntity live = tag == null ? null : BlockEntity.loadStatic(p, st, tag);
            parts.add(new Part(p.subtract(origin), st, live));
            if (be instanceof Container c) c.clearContent();
        }
        // Then take them all out without side effects (a door's other half must not pop off first), and let the
        // neighbours know (a torch on its side falls, redstone updates).
        for (BlockPos p : at) {
            BlockState left = level.getFluidState(p).createLegacyBlock();
            level.removeBlockEntity(p);
            dev.rick.jjk.core.world.BlockSnapshots.setQuiet(level, p, left.isAir() ? Blocks.AIR.defaultBlockState() : left, BlockSnapshots.EXACT);
        }
        for (int i = 0; i < at.size(); i++) level.updateNeighborsAt(at.get(i), parts.get(i).state().getBlock());

        BlockState first = parts.get(0).state();
        level.playSound(null, origin, first.getSoundType().getBreakSound(), SoundSource.BLOCKS, 1f, 0.8f);
        Fx.play(level, "rika_carry", Vec3.atCenterOf(origin), Vec3.ZERO, 1f, rika.getId());
        Carry c = new Carry(parts, player.getYRot(), rika, player, level.getGameTime());
        CARRIES.put(player.getUUID(), c);
        showIn(c);
        rika.fly(RikaEntity.FLY_IN, origin);
        rika.faceToward(Vec3.atCenterOf(origin));
        return true;
    }

    /** What Rika shows in her arms: the block, and a double chest's other side beside it. */
    private static void showIn(Carry c) {
        BlockState first = c.first().state();
        BlockState second = Blocks.AIR.defaultBlockState();
        Direction dir = null;
        if (c.parts.size() > 1 && first.getBlock() instanceof ChestBlock) {
            Part p = c.parts.get(1);
            second = p.state();
            dir = p.offset().equals(net.minecraft.core.BlockPos.ZERO) ? Direction.UP : Direction.getNearest(p.offset().getX(), p.offset().getY(), p.offset().getZ());
        }
        c.rika.carry(first, second, dir);
    }

    // ---------------------------------------------------------------- setting down

    static boolean setDown(ServerPlayer player) {
        Carry c = CARRIES.get(player.getUUID());
        if (c == null || c.placeAt != null || !(player.level() instanceof ServerLevel level)) return false;
        if (level.getGameTime() - c.liftedAt < FLY_TICKS) return false;
        BlockHitResult hit = look(player, level, cfg().rikaCarryReach, ClipContext.Block.OUTLINE);
        if (hit == null) return false;
        BlockPos target = level.getBlockState(hit.getBlockPos()).canBeReplaced() ? hit.getBlockPos() : hit.getBlockPos().relative(hit.getDirection());
        Rotation rot = turn(c.yaw, player.getYRot());
        if (!fits(player, level, c, target, rot)) {
            refuse(player, "No room");
            return false;
        }
        c.placeAt = target;
        c.placeRot = rot;
        c.placeStart = level.getGameTime();
        c.rika.fly(RikaEntity.FLY_OUT, target);
        c.rika.faceToward(Vec3.atCenterOf(target));
        // (Anything open onto it closes on its own now: its menu is valid only while she holds it.)
        return true;
    }

    /** How the block is turned when put down: by however far he has turned since she lifted it, to the nearest quarter. */
    static Rotation turn(float fromYaw, float toYaw) {
        int q = Math.floorMod(Math.round(Mth.wrapDegrees(toYaw - fromYaw) / 90f), 4);
        return switch (q) {
            case 1 -> Rotation.CLOCKWISE_90;
            case 2 -> Rotation.CLOCKWISE_180;
            case 3 -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        };
    }

    /** Whether every part fits at {@code target}: replaceable space, nobody in it, allowed to build there. */
    private static boolean fits(@Nullable ServerPlayer player, ServerLevel level, Carry c, BlockPos target, Rotation rot) {
        for (Part part : c.parts) {
            BlockPos p = target.offset(part.offset().rotate(rot));
            if (!level.isInWorldBounds(p) || !level.getBlockState(p).canBeReplaced()) return false;
            if (player != null && (!player.mayBuild() || !level.mayInteract(player, p))) return false;
            BlockState st = part.state().rotate(rot);
            if (!level.isUnobstructed(st, p, CollisionContext.empty())) return false;
        }
        return true;
    }

    /** Puts what she carries into the world at {@code target}, turned by {@code rot}, with all its data. */
    private static void place(ServerLevel level, Carry c, BlockPos target, Rotation rot) {
        List<BlockPos> placed = new ArrayList<>();
        for (Part part : c.parts) {
            BlockPos p = target.offset(part.offset().rotate(rot));
            BlockState st = part.state().rotate(rot);
            if (st.hasProperty(BlockStateProperties.WATERLOGGED)) st = st.setValue(BlockStateProperties.WATERLOGGED, level.getFluidState(p).is(Fluids.WATER));
            CompoundTag tag = part.live() == null ? null : part.live().saveWithFullMetadata();
            BlockSnapshots.place(level, p, st, tag);
            placed.add(p);
        }
        // Now that every part is in, it joins up with what's around it (fences, panes, walls) and tells its neighbours.
        for (BlockPos p : placed) {
            BlockState st = level.getBlockState(p);
            BlockState shaped = Block.updateFromNeighbourShapes(st, level, p);
            if (shaped != st && !shaped.isAir()) level.setBlock(p, shaped, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            level.updateNeighborsAt(p, st.getBlock());
        }
        BlockState first = level.getBlockState(target);
        level.playSound(null, target, first.getSoundType().getPlaceSound(), SoundSource.BLOCKS, 1f, 0.9f);
        Fx.play(level, "rika_carry", Vec3.atCenterOf(target), Vec3.ZERO, 1f, c.rika.getId());
    }

    /** Ends the carry: she lets go (her arms empty, she looks his way again). */
    private static void release(Carry c) {
        if (!c.rika.isRemoved()) {
            c.rika.carry(Blocks.AIR.defaultBlockState(), Blocks.AIR.defaultBlockState(), null);
            c.rika.fly(RikaEntity.FLY_NONE, BlockPos.ZERO);
            c.rika.faceToward(null);
        }
    }

    /**
     * She can't keep holding it: put down at the nearest free spot by the player (unturned), or, with nowhere to put it,
     * dropped there as its items with its contents. Nothing is lost.
     */
    static void putDownSafely(ServerLevel level, Carry c, Vec3 near) {
        BlockPos base = BlockPos.containing(near);
        for (int r = 0; r <= 4; r++) {
            for (int dy = 0; dy <= 2; dy++) {
                for (int dx = -r; dx <= r; dx++) {
                    for (int dz = -r; dz <= r; dz++) {
                        if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                        BlockPos p = base.offset(dx, dy, dz);
                        if (fits(null, level, c, p, Rotation.NONE)) {
                            place(level, c, p, Rotation.NONE);
                            release(c);
                            return;
                        }
                    }
                }
            }
        }
        for (Part part : c.parts) drop(level, part, near);
        release(c);
    }

    /** A part as its item (one per block: a door's or bed's second half adds none) and its contents, at {@code at}. */
    private static void drop(ServerLevel level, Part part, Vec3 at) {
        BlockState st = part.state();
        boolean secondHalf = st.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && st.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER
                || st.hasProperty(BlockStateProperties.BED_PART) && st.getValue(BlockStateProperties.BED_PART) == BedPart.HEAD;
        ItemStack item = secondHalf ? ItemStack.EMPTY : new ItemStack(st.getBlock().asItem());
        BlockEntity be = part.live();
        if (be instanceof ShulkerBoxBlockEntity || st.getBlock() instanceof ShulkerBoxBlock) {
            // A shulker box keeps its contents inside it, as when broken.
            if (be != null && !item.isEmpty()) net.minecraft.world.item.BlockItem.setBlockEntityData(item, be.getType(), be.saveWithoutMetadata());
        } else if (be instanceof Container ct) {
            for (int i = 0; i < ct.getContainerSize(); i++) {
                ItemStack s = ct.getItem(i);
                if (!s.isEmpty()) Containers.dropItemStack(level, at.x, at.y, at.z, s.copy());
            }
            ct.clearContent();
        }
        if (!item.isEmpty()) Containers.dropItemStack(level, at.x, at.y, at.z, item);
    }

    // ---------------------------------------------------------------- every tick

    public static void tick(MinecraftServer server) {
        if (CARRIES.isEmpty()) return;
        Iterator<Map.Entry<UUID, Carry>> it = CARRIES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Carry> e = it.next();
            Carry c = e.getValue();
            ServerPlayer player = c.player.isRemoved() || c.player.hasDisconnected() ? null : c.player;
            ServerLevel level = player != null ? (ServerLevel) player.level() : (ServerLevel) c.rika.level();
            if (false) continue;
            long now = level.getGameTime();
            // Can she keep holding it? (He's here, alive, still Yuta, in Vanilla mode, and she's still out.)
            AbilityCaster caster = player == null ? null : Casters.getOrNull(player);
            boolean keep = player != null && player.isAlive() && !player.isRemoved() && !c.rika.isRemoved() && caster != null
                    && caster.character() != null && YutaCharacter.ID.equals(caster.character().id) && CursedKits.combatModeOff(player)
                    && c.rika.level() == player.level();
            if (!keep) {
                putDownSafely(level, c, player != null ? player.position() : c.rika.position());
                it.remove();
                continue;
            }
            if (c.rika.fly() == RikaEntity.FLY_IN && now - c.rika.flyStart() >= FLY_TICKS) {
                c.rika.fly(RikaEntity.FLY_NONE, BlockPos.ZERO);
                c.rika.faceToward(null);
            }
            if (c.placeAt != null && now - c.placeStart >= FLY_TICKS) {
                // The spot may have filled while it flew: then she keeps it.
                if (fits(player, level, c, c.placeAt, c.placeRot)) {
                    place(level, c, c.placeAt, c.placeRot);
                    release(c);
                    it.remove();
                } else {
                    c.placeAt = null;
                    c.rika.fly(RikaEntity.FLY_NONE, BlockPos.ZERO);
                    c.rika.faceToward(null);
                    refuse(player, "No room");
                }
            }
        }
    }

    /** He left, or the server is stopping: she puts it down by him now. */
    public static void stop(ServerPlayer player) {
        Carry c = CARRIES.remove(player.getUUID());
        if (c != null) putDownSafely((ServerLevel) player.level(), c, player.position());
    }

    public static void stopAll(MinecraftServer server) {
        for (UUID id : List.copyOf(CARRIES.keySet())) {
            Carry c = CARRIES.remove(id);
            putDownSafely((ServerLevel) c.player.level(), c, c.player.position());
        }
    }

    // ---------------------------------------------------------------- using what she holds

    /** Whether a menu onto what she holds is still valid: she still holds that same block and he's near her. */
    static boolean holds(Player player, Carry c) {
        return CARRIES.get(player.getUUID()) == c && c.placeAt == null && !c.rika.isRemoved() && player.isAlive()
                && player.distanceToSqr(c.rika) < 40 * 40;
    }

    /** A container seen through Rika's arms: everything passes through, but it's only valid while she holds it. */
    record Guard(Container inner, Player owner, Carry carry) implements Container {
        public int getContainerSize() {
            return inner.getContainerSize();
        }

        public boolean isEmpty() {
            return inner.isEmpty();
        }

        public ItemStack getItem(int slot) {
            return inner.getItem(slot);
        }

        public ItemStack removeItem(int slot, int count) {
            return inner.removeItem(slot, count);
        }

        public ItemStack removeItemNoUpdate(int slot) {
            return inner.removeItemNoUpdate(slot);
        }

        public void setItem(int slot, ItemStack stack) {
            inner.setItem(slot, stack);
        }

        public int getMaxStackSize() {
            return inner.getMaxStackSize();
        }

        public void setChanged() {
            inner.setChanged();
        }

        public boolean stillValid(Player player) {
            return holds(player, carry);
        }

        public boolean canPlaceItem(int slot, ItemStack stack) {
            return inner.canPlaceItem(slot, stack);
        }

        public void clearContent() {
            inner.clearContent();
        }
    }

    static boolean open(ServerPlayer player) {
        Carry c = CARRIES.get(player.getUUID());
        if (c == null) {
            refuse(player, "Rika isn't holding anything");
            return false;
        }
        if (c.placeAt != null || !(player.level() instanceof ServerLevel level)) return false;
        BlockState st = c.first().state();
        Block b = st.getBlock();
        BlockEntity be = c.first().live();
        // A workstation's menu: its own, with the player's spot as its place (anything left in it comes back to him).
        ContainerLevelAccess here = ContainerLevelAccess.create(level, player.blockPosition());
        MenuFactory f = null;
        if (b == Blocks.ENDER_CHEST) {
            f = (id, inv) -> ChestMenu.threeRows(id, inv, new Guard(player.getEnderChestInventory(), player, c));
        } else if (b == Blocks.CRAFTING_TABLE) {
            f = (id, inv) -> new CraftingMenu(id, inv, here) {
                @Override
                public boolean stillValid(Player p) {
                    return holds(p, c);
                }
            };
        } else if (st.is(BlockTags.ANVIL)) {
            f = (id, inv) -> new AnvilMenu(id, inv, here) {
                @Override
                public boolean stillValid(Player p) {
                    return holds(p, c);
                }
            };
        } else if (b == Blocks.STONECUTTER) {
            f = (id, inv) -> new StonecutterMenu(id, inv, here) {
                @Override
                public boolean stillValid(Player p) {
                    return holds(p, c);
                }
            };
        } else if (b == Blocks.LOOM) {
            f = (id, inv) -> new LoomMenu(id, inv, here) {
                @Override
                public boolean stillValid(Player p) {
                    return holds(p, c);
                }
            };
        } else if (b == Blocks.GRINDSTONE) {
            f = (id, inv) -> new GrindstoneMenu(id, inv, here) {
                @Override
                public boolean stillValid(Player p) {
                    return holds(p, c);
                }
            };
        } else if (b == Blocks.CARTOGRAPHY_TABLE) {
            f = (id, inv) -> new CartographyTableMenu(id, inv, here) {
                @Override
                public boolean stillValid(Player p) {
                    return holds(p, c);
                }
            };
        } else if (b == Blocks.SMITHING_TABLE) {
            f = (id, inv) -> new SmithingMenu(id, inv, here) {
                @Override
                public boolean stillValid(Player p) {
                    return holds(p, c);
                }
            };
        } else if (b == Blocks.ENCHANTING_TABLE) {
            f = (id, inv) -> new EnchantmentMenu(id, inv, here) {
                @Override
                public boolean stillValid(Player p) {
                    return holds(p, c);
                }
            };
        } else if (be instanceof Container ct) {
            Container g = new Guard(ct, player, c);
            if (be instanceof AbstractFurnaceBlockEntity) {
                // (Out of the world it can't burn: its slots, paused, until it's put down.)
                if (be instanceof BlastFurnaceBlockEntity) f = (id, inv) -> new BlastFurnaceMenu(id, inv, g, new SimpleContainerData(4));
                else if (be instanceof SmokerBlockEntity) f = (id, inv) -> new SmokerMenu(id, inv, g, new SimpleContainerData(4));
                else f = (id, inv) -> new FurnaceMenu(id, inv, g, new SimpleContainerData(4));
            } else if (be instanceof BrewingStandBlockEntity) {
                f = (id, inv) -> new BrewingStandMenu(id, inv, g, new SimpleContainerData(2));
            } else if (be instanceof ShulkerBoxBlockEntity) {
                f = (id, inv) -> new ShulkerBoxMenu(id, inv, g);
            } else if (be instanceof HopperBlockEntity && ct.getContainerSize() == 5) {
                f = (id, inv) -> new HopperMenu(id, inv, g);
            } else if (c.parts.size() > 1 && c.parts.get(1).live() instanceof Container other && ct.getContainerSize() == 27
                    && other.getContainerSize() == 27) {
                // A double chest: both halves, as one.
                Container both = new CompoundContainer(g, new Guard(other, player, c));
                f = (id, inv) -> ChestMenu.sixRows(id, inv, both);
            } else if (ct.getContainerSize() == 9) {
                f = (id, inv) -> new DispenserMenu(id, inv, g);
            } else if (ct.getContainerSize() == 27) {
                f = (id, inv) -> ChestMenu.threeRows(id, inv, g);
            } else if (ct.getContainerSize() == 54) {
                f = (id, inv) -> ChestMenu.sixRows(id, inv, g);
            }
        }
        if (f == null) {
            player.displayClientMessage(Component.literal("Rika is holding ").append(b.getName()), true);
            return false;
        }
        MenuFactory factory = f;
        player.openMenu(new SimpleMenuProvider((id, inv, p) -> factory.create(id, inv), b.getName()));
        return true;
    }

    @FunctionalInterface
    interface MenuFactory {
        AbstractContainerMenu create(int id, Inventory inv);
    }

    // ---------------------------------------------------------------- helpers

    @Nullable
    private static BlockHitResult look(ServerPlayer player, ServerLevel level, double reach, ClipContext.Block shape) {
        Vec3 eye = player.getEyePosition();
        BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(player.getLookAngle().scale(reach)), shape, ClipContext.Fluid.NONE, player));
        return hit.getType() == HitResult.Type.BLOCK ? hit : null;
    }

    private static void refuse(ServerPlayer player, String why) {
        player.displayClientMessage(Component.literal(why), true);
        player.level().playSound(null, player.blockPosition(), SoundEvents.CHAIN_PLACE, SoundSource.PLAYERS, 0.4f, 0.6f);
    }
}
