package dev.rick.jjk.gojo;

import dev.rick.jjk.registry.ModSounds;
import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.ability.AbilitySlot;
import dev.rick.jjk.core.ability.Casters;
import dev.rick.jjk.core.fx.Fx;
import dev.rick.jjk.core.utility.Utilities;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Gojo's techniques outside combat (Vanilla Minecraft mode).
 * <ul>
 *   <li><b>R, Limitless travel</b>: bends space to the block under the crosshair (up to {@code utility.travelRange})
 *       and stands him on it. Only where he fits, on solid ground; aimed at the sky or at a spot with no room, it
 *       fizzles and costs nothing. The height it gains is never fall damage.</li>
 *   <li><b>G, Lapse Blue pull</b> (hold): a small Blue in front of his hand draws loose items, experience and mobs to
 *       him while the key is held, draining cursed energy. It never pulls players, other players' pets or bosses.
 *       Items get a cinematic grab (docs/GOJO_ITEM_GRAB_PROMPT.md): they fly in and hang spinning in front of his face,
 *       and when he lets go (or a moment after the last arrives) his arm sweeps across, snatches them and pockets them.</li>
 * </ul>
 */
public final class GojoUtilities {
    private GojoUtilities() {}

    static JJKConfig.Utility cfg() {
        return JJKConfig.get().utility;
    }

    public static void register() {
        Utilities.register(GojoCharacter.ID, AbilitySlot.SKILL_5, new Utilities.Utility() {
            @Override
            public boolean press(ServerPlayer player, AbilityCaster caster) {
                return travel(player, caster);
            }

            @Override
            public int cooldown() {
                return cfg().travelCooldown;
            }
        });
        Utilities.register(GojoCharacter.ID, AbilitySlot.ULTIMATE, new Utilities.Utility() {
            @Override
            public boolean press(ServerPlayer player, AbilityCaster caster) {
                return startPull(player, caster);
            }

            @Override
            public void release(ServerPlayer player, AbilityCaster caster) {
                Pull pull = PULLS.get(player.getUUID());
                if (pull != null) pull.released = true;
            }

            @Override
            public int cooldown() {
                return cfg().pullCooldown;
            }
        });
    }

    // --- Limitless travel ---

    static boolean travel(ServerPlayer player, AbilityCaster caster) {
        if (!(player.level() instanceof ServerLevel level)) return false;
        Vec3 dest = travelSpot(player, cfg().travelRange);
        if (dest == null) {
            player.sendOverlayMessage(Component.literal("Nowhere to land"));
            return false;
        }
        if (!caster.spend(cfg().travelCost)) {
            player.sendOverlayMessage(Component.literal("Not enough cursed energy"));
            return false;
        }
        Vec3 from = player.position();
        Fx.play(level, "teleport_out", from.add(0, 1, 0), dest.subtract(from), 0.6f, player.getId());
        // Height the jump gives is never fall damage (only falling below where he left counts).
        dev.rick.jjk.core.combat.LaunchHeight.displaced(player, player.getY());
        player.teleportTo(level, dest.x, dest.y, dest.z, java.util.Set.of(), player.getYRot(), player.getXRot(), false);
        player.resetFallDistance();
        player.setDeltaMovement(Vec3.ZERO);
        Fx.play(level, "teleport_in", dest.add(0, 1, 0), dest.subtract(from), 0.6f, player.getId());
        return true;
    }

    /** Where he would stand: on top of the block under the crosshair, or beside the face it shows; null if nowhere. */
    @Nullable
    public static Vec3 travelSpot(ServerPlayer player, double range) {
        ServerLevel level = (ServerLevel) player.level();
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(range));
        BlockHitResult hit = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (hit.getType() != HitResult.Type.BLOCK) return null;
        // Looking at a block's side: on top of it if there's room (what "stand where I'm looking" means for a ledge or a
        // pillar). Otherwise the air beside the face, then a little lower (a wall: drop to its foot) or higher.
        if (hit.getDirection().getAxis().isHorizontal() && fits(player, level, hit.getBlockPos().above())) {
            return Vec3.atBottomCenterOf(hit.getBlockPos().above());
        }
        BlockPos face = hit.getBlockPos().relative(hit.getDirection());
        int[] offsets = {0, -1, -2, -3, 1, 2};
        for (int dy : offsets) {
            BlockPos at = face.above(dy);
            if (fits(player, level, at)) return Vec3.atBottomCenterOf(at);
        }
        return null;
    }

    private static boolean fits(ServerPlayer player, ServerLevel level, BlockPos at) {
        if (!level.hasChunkAt(at) || !level.getWorldBorder().isWithinBounds(at) || at.getY() <= level.getMinY()) return false;
        BlockPos below = at.below();
        if (level.getBlockState(below).getCollisionShape(level, below).isEmpty()) return false;
        AABB box = player.getDimensions(Pose.STANDING).makeBoundingBox(Vec3.atBottomCenterOf(at));
        return level.noCollision(player, box);
    }

    // --- Lapse Blue pull (and its cinematic item grab: docs/GOJO_ITEM_GRAB_PROMPT.md) ---

    /** Snatch timing (ticks from its start): the fist closes on the items here; the pocket follows on the client. */
    public static final int SNATCH_CONTACT = 6, SNATCH_TICKS = 8, POCKET_TICKS = 12;
    /** Holding on with everything arrived: the snatch comes on its own after this long. */
    static final int AUTO_SNATCH = 15;

    /** A pull under way: the items it holds (flying in or hovering), and where the snatch is. */
    private static final class Pull {
        final ServerPlayer player;
        final java.util.List<ItemEntity> items = new java.util.ArrayList<>();
        final java.util.Set<Integer> arrived = new java.util.HashSet<>();
        int age;
        int lastArrival;
        int snatch = -1;
        boolean released;

        Pull(ServerPlayer player) {
            this.player = player;
        }
    }

    private static final Map<UUID, Pull> PULLS = new HashMap<>();

    static boolean startPull(ServerPlayer player, AbilityCaster caster) {
        if (PULLS.containsKey(player.getUUID())) return false;
        if (!caster.spend(cfg().pullStartCost)) {
            player.sendOverlayMessage(Component.literal("Not enough cursed energy"));
            return false;
        }
        PULLS.put(player.getUUID(), new Pull(player));
        dev.rick.jjk.core.anim.Anim.play(player, "blue_cast");
        send(player, dev.rick.jjk.core.net.GojoGrabPayload.REACH, java.util.List.of());
        if (player.level() instanceof ServerLevel level) Fx.play(level, "blue_spawn", pullPoint(player), Vec3.ZERO, 0.08f, player.getId());
        return true;
    }

    public static boolean pulling(ServerPlayer player) {
        return PULLS.containsKey(player.getUUID());
    }

    /** Ends a pull at once (disconnect): anything it held falls again. */
    public static void stop(ServerPlayer player) {
        Pull pull = PULLS.remove(player.getUUID());
        if (pull != null) letGo(pull);
    }

    /** The items a pull holds, flying or hovering (tests). */
    public static java.util.List<ItemEntity> held(ServerPlayer player) {
        Pull pull = PULLS.get(player.getUUID());
        return pull == null ? java.util.List.of() : java.util.List.copyOf(pull.items);
    }

    /** Where the small Blue sits: a little in front of his hand. */
    static Vec3 pullPoint(ServerPlayer player) {
        return player.getEyePosition().add(player.getLookAngle().scale(1.6)).add(0, -0.45, 0);
    }

    /** Where held item {@code i} hangs: just in front of his face, the cluster spread a little round its centre. */
    public static Vec3 hoverPoint(ServerPlayer player, int i) {
        Vec3 look = player.getLookAngle();
        Vec3 right = look.cross(new Vec3(0, 1, 0));
        right = right.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : right.normalize();
        Vec3 up = right.cross(look).normalize();
        Vec3 c = player.getEyePosition().add(look.scale(0.9)).add(up.scale(-0.12));
        if (i == 0) return c;
        double a = i * 2.4, r = 0.16 + 0.03 * Math.min(i, 6);
        return c.add(right.scale(Math.cos(a) * r)).add(up.scale(Math.sin(a) * r * 0.7));
    }

    public static void tick(MinecraftServer server) {
        // /tick freeze stops the pull with everything else (the server tick event keeps firing while frozen).
        if (PULLS.isEmpty() || !server.tickRateManager().runsNormally()) return;
        PULLS.values().removeIf(pull -> {
            if (!pull.player.isRemoved() && tickPull(pull.player, pull)) return false;
            letGo(pull);
            if (pull.snatch < 0) send(pull.player, dev.rick.jjk.core.net.GojoGrabPayload.END, java.util.List.of());
            return true;
        });
    }

    /** One tick of a pull; false when it's over (held items are then let go by the caller). */
    static boolean tickPull(ServerPlayer player, Pull pull) {
        JJKConfig.Utility cfg = cfg();
        AbilityCaster caster = Casters.getOrNull(player);
        if (caster == null || !player.isAlive() || !dev.rick.jjk.progression.tool.kit.CursedKits.combatModeOff(player)) return false;
        if (!(player.level() instanceof ServerLevel level)) return false;
        pull.age++;
        pull.items.removeIf(e -> !e.isAlive());
        if (pull.snatch >= 0) return tickSnatch(player, pull, level);

        boolean flying = pull.items.size() > pull.arrived.size();
        if (pull.age > cfg.pullMaxTicks || (pull.released && pull.age >= cfg.pullMinTicks && !flying)) {
            // Let go (or out of time): snatch whatever hangs there; with nothing, it's simply over.
            if (pull.items.isEmpty()) return false;
            beginSnatch(player, pull);
            return true;
        }
        if (!caster.spend(cfg.pullCostPerSecond / 20f)) {
            player.sendOverlayMessage(Component.literal("Out of cursed energy"));
            if (pull.items.isEmpty()) return false;
            beginSnatch(player, pull);
            return true;
        }
        Vec3 center = pullPoint(player);
        double r = cfg.pullRadius;
        for (Entity e : level.getEntities(player, player.getBoundingBox().inflate(r), e -> pullable(player, e))) {
            Vec3 to = center.subtract(e.position().add(0, e.getBbHeight() * 0.5, 0));
            double d = to.length();
            if (d > r) continue;
            if (e instanceof ItemEntity item) {
                // Taken up: it flies in and hangs in front of his face (no gravity, vanilla pickup off) until the snatch.
                if (!pull.released && !pull.items.contains(item)) {
                    pull.items.add(item);
                    item.setNoGravity(true);
                    item.setNeverPickUp();
                }
            } else if (e instanceof ExperienceOrb) {
                // Experience comes straight in.
                dev.rick.jjk.util.Motion.set(e, to.normalize().scale(Math.min(cfg.pullSpeed, d * 0.35)));
            } else if (d > 2.5) {
                // Creatures are drawn in and stop short of him.
                Vec3 v = to.normalize().scale(Math.min(cfg.pullSpeed * 0.6, (d - 2.5) * 0.3));
                dev.rick.jjk.util.Motion.set(e, new Vec3(v.x, Math.max(e.getDeltaMovement().y, v.y * 0.5), v.z));
            }
        }
        steerHeld(player, pull);
        if (!pull.items.isEmpty() && pull.items.size() == pull.arrived.size() && pull.age - pull.lastArrival >= AUTO_SNATCH) {
            beginSnatch(player, pull);
        }
        return true;
    }

    /** Flies each held item to its spot in the cluster, then keeps it there (it follows his gaze, easing). */
    static void steerHeld(ServerPlayer player, Pull pull) {
        for (int i = 0; i < pull.items.size(); i++) {
            ItemEntity item = pull.items.get(i);
            Vec3 to = hoverPoint(player, i).subtract(item.position());
            double d = to.length();
            if (!pull.arrived.contains(item.getId()) && d < 0.25) {
                pull.arrived.add(item.getId());
                pull.lastArrival = pull.age;
            }
            Vec3 v = pull.arrived.contains(item.getId())
                    ? to.scale(0.5)
                    : to.normalize().scale(Math.min(cfg().pullSpeed, Math.max(0.12, d * 0.4)));
            dev.rick.jjk.util.Motion.set(item, v);
        }
    }

    static void beginSnatch(ServerPlayer player, Pull pull) {
        pull.snatch = 0;
        java.util.List<ItemStack> stacks = new java.util.ArrayList<>();
        for (ItemEntity e : pull.items) stacks.add(e.getItem().copy());
        send(player, dev.rick.jjk.core.net.GojoGrabPayload.SNATCH, stacks);
    }

    /** The snatch: the items held still in front of him until the fist closes on them, then into his inventory. */
    static boolean tickSnatch(ServerPlayer player, Pull pull, ServerLevel level) {
        pull.snatch++;
        if (pull.snatch < SNATCH_CONTACT) {
            steerHeld(player, pull);
            return true;
        }
        if (pull.snatch == SNATCH_CONTACT) {
            for (ItemEntity e : pull.items) {
                if (!e.isAlive()) continue;
                ItemStack stack = e.getItem().copy();
                e.discard();
                if (!player.getInventory().add(stack) && !stack.isEmpty()) {
                    // No room: what's left drops at his feet.
                    ItemEntity drop = new ItemEntity(level, player.getX(), player.getY() + 0.3, player.getZ(), stack);
                    drop.setDefaultPickUpDelay();
                    level.addFreshEntity(drop);
                }
            }
            pull.items.clear();
            pull.arrived.clear();
            level.playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.get("real_click"),
                    net.minecraft.sounds.SoundSource.PLAYERS, 0.5f, 1.4f);
        }
        // Over once the pocket has had its time (no new pull meanwhile).
        return pull.snatch < SNATCH_TICKS + POCKET_TICKS;
    }

    /** Whatever a pull still holds falls again, pickable as normal. */
    static void letGo(Pull pull) {
        for (ItemEntity e : pull.items) {
            if (!e.isAlive()) continue;
            e.setNoGravity(false);
            e.setPickUpDelay(10);
        }
        pull.items.clear();
        pull.arrived.clear();
    }

    static void send(ServerPlayer player, int phase, java.util.List<ItemStack> items) {
        if (net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.canSend(player, dev.rick.jjk.core.net.GojoGrabPayload.TYPE)) {
            net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(player, new dev.rick.jjk.core.net.GojoGrabPayload(phase, items));
        }
    }

    static boolean pullable(ServerPlayer player, Entity e) {
        if (!e.isAlive() || e.isSpectator() || e instanceof Player || e instanceof ArmorStand) return false;
        if (e instanceof ItemEntity || e instanceof ExperienceOrb) return true;
        if (!(e instanceof LivingEntity living)) return false;
        // Bosses stay put; so do other players' pets.
        if (living.getMaxHealth() > 100) return false;
        if (e instanceof OwnableEntity pet && pet.getOwnerReference() != null && !pet.getOwnerReference().getUUID().equals(player.getUUID())) return false;
        return true;
    }
}
