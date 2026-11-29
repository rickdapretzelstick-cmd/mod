package dev.rick.jjk.gojo;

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
 *       him while the key is held, draining cursed energy. It never pulls players, other players' pets or bosses.</li>
 * </ul>
 */
public final class GojoUtilities {
    private GojoUtilities() {}

    /** A pull under way: ticks it has run, and whether the key was let go (a tap still runs the minimum). */
    private static final class Pull {
        final ServerPlayer player;
        int age;
        boolean released;

        Pull(ServerPlayer player) {
            this.player = player;
        }
    }

    private static final Map<UUID, Pull> PULLS = new HashMap<>();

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

    // --- Lapse Blue pull ---

    static boolean startPull(ServerPlayer player, AbilityCaster caster) {
        if (PULLS.containsKey(player.getUUID())) return false;
        if (!caster.spend(cfg().pullStartCost)) {
            player.sendOverlayMessage(Component.literal("Not enough cursed energy"));
            return false;
        }
        PULLS.put(player.getUUID(), new Pull(player));
        if (player.level() instanceof ServerLevel level) Fx.play(level, "blue_spawn", pullPoint(player), Vec3.ZERO, 0.35f, player.getId());
        return true;
    }

    public static boolean pulling(ServerPlayer player) {
        return PULLS.containsKey(player.getUUID());
    }

    public static void stop(ServerPlayer player) {
        PULLS.remove(player.getUUID());
    }

    /** Where the small Blue sits: a little in front of his hand. */
    static Vec3 pullPoint(ServerPlayer player) {
        return player.getEyePosition().add(player.getLookAngle().scale(1.6)).add(0, -0.45, 0);
    }

    public static void tick(MinecraftServer server) {
        if (PULLS.isEmpty()) return;
        PULLS.values().removeIf(pull -> pull.player.isRemoved() || !tickPull(pull.player, pull));
    }

    /** One tick of a pull; false when it's over. */
    static boolean tickPull(ServerPlayer player, Pull pull) {
        JJKConfig.Utility cfg = cfg();
        AbilityCaster caster = Casters.getOrNull(player);
        if (caster == null || !player.isAlive() || !dev.rick.jjk.progression.tool.kit.CursedKits.combatModeOff(player)) return false;
        if (!(player.level() instanceof ServerLevel level)) return false;
        pull.age++;
        if (pull.age > cfg.pullMaxTicks || (pull.released && pull.age >= cfg.pullMinTicks)) return false;
        if (!caster.spend(cfg.pullCostPerSecond / 20f)) {
            player.sendOverlayMessage(Component.literal("Out of cursed energy"));
            return false;
        }
        Vec3 center = pullPoint(player);
        double r = cfg.pullRadius;
        for (Entity e : level.getEntities(player, player.getBoundingBox().inflate(r), e -> pullable(player, e))) {
            Vec3 to = center.subtract(e.position().add(0, e.getBbHeight() * 0.5, 0));
            double d = to.length();
            if (d > r) continue;
            if (e instanceof ItemEntity || e instanceof ExperienceOrb) {
                // Loose things come all the way in (he picks them up as they arrive).
                dev.rick.jjk.util.Motion.set(e, to.normalize().scale(Math.min(cfg.pullSpeed, d * 0.35)));
            } else if (d > 2.5) {
                // Creatures are drawn in and stop short of him.
                Vec3 v = to.normalize().scale(Math.min(cfg.pullSpeed * 0.6, (d - 2.5) * 0.3));
                dev.rick.jjk.util.Motion.set(e, new Vec3(v.x, Math.max(e.getDeltaMovement().y, v.y * 0.5), v.z));
            }
        }
        if (pull.age % 8 == 1) Fx.play(level, "blue_spawn", center, Vec3.ZERO, 0.3f, player.getId());
        return true;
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
