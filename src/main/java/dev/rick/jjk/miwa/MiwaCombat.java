package dev.rick.jjk.miwa;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.ability.AbilitySlot;
import dev.rick.jjk.core.ability.Casters;
import dev.rick.jjk.core.combat.AttackTag;
import dev.rick.jjk.core.combat.CombatEvents;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.Hit;
import dev.rick.jjk.core.combat.HitResult;
import dev.rick.jjk.core.combat.Statuses;
import dev.rick.jjk.core.combat.Targeting;
import dev.rick.jjk.core.fx.Fx;
import dev.rick.jjk.core.hitbox.HitShape;
import dev.rick.jjk.core.hitbox.HitboxQuery;
import dev.rick.jjk.entity.TechniqueEntity;
import dev.rick.jjk.hakari.HakariCombat;
import dev.rick.jjk.registry.ModDamageTypes;
import dev.rick.jjk.util.Motion;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** New Shadow Style's shared rules: her strikes, the katana and its sheath, the circle, and the cooldown refund. */
public final class MiwaCombat {
    private static boolean hooked;

    private MiwaCombat() {}

    public static JJKConfig.Miwa cfg() {
        return JJKConfig.get().miwa;
    }

    public static boolean finishable(LivingEntity target) {
        return dev.rick.jjk.core.combat.Duel.finishable(target, cfg().finisherThreshold);
    }

    /** A cut of hers: melee by default; {@code unblockable} skips guard. */
    public static Hit.Builder strike(LivingEntity user, String id, float damage, boolean unblockable) {
        Hit.Builder b = Hit.builder(user, id).type(ModDamageTypes.MELEE).damage(damage).tag(AttackTag.MELEE).origin(user.getEyePosition());
        if (unblockable) b.tag(AttackTag.UNBLOCKABLE);
        return b;
    }

    /** The katana comes out of its sheath (and stays out for a while before she sheathes it again). */
    public static void drawKatana(LivingEntity user) {
        if (MiwaState.of(user).sealed(user.level().getGameTime())) return;
        Statuses.apply(user, CombatStatus.KATANA, cfg().katanaHolsterTicks);
    }

    /** Who will slide the sword home on which game tick (a chain's last swing, or a lapsed chain's slide home). */
    private static final java.util.Map<LivingEntity, Long> M1_SHEATHE = new java.util.WeakHashMap<>();

    /** Mid-chain: where the last swing left the sword resting (its clip), and when it was swung (game tick). */
    private record Resting(String anim, long at) {}

    private static final java.util.Map<LivingEntity, Resting> RESTING = new java.util.WeakHashMap<>();

    /** Whether she is in an M1 chain right now (swinging, the sword resting between swings, or sliding it home). */
    public static boolean inChain(LivingEntity user) {
        return RESTING.containsKey(user) || M1_SHEATHE.containsKey(user);
    }

    /**
     * A katana M1. The chain's first swing draws the sword out of the scabbard (its sound); each swing comes to rest where
     * it ends, held there, and the next cuts on from it (tools/gen_miwa_anims.py m1_clips). The chain's last swing (the
     * finisher, the downslam, the uppercut and the special cuts) slides it home itself, sheathed on its 8th tick; a chain
     * left to lapse (the melee's chain reset) slides it home from wherever it rests (miwa_m1_sheathe_*). The sheathing
     * click plays as it goes home. A bite on the way through holds that much longer ({@link #bite}).
     */
    public static void katanaSwing(LivingEntity user) {
        boolean wasOut = dev.rick.jjk.core.combat.Combat.has(user, CombatStatus.KATANA);
        drawKatana(user);
        if (!(user.level() instanceof net.minecraft.server.level.ServerLevel level)) return;
        if (!wasOut) Fx.play(level, "miwa_m1_draw", user.position().add(0, 0.9, 0), HakariCombat.flat(user), 1f, user.getId());
        AbilityCaster c = Casters.getOrNull(user);
        var move = c == null ? null : dev.rick.jjk.core.combat.melee.MeleeSystem.currentMove(c);
        String anim = move == null ? "" : move.anim();
        long now = level.getGameTime();
        M1_SHEATHE.remove(user);
        RESTING.remove(user);
        if (anim.matches(".*_(light|air)_[123]")) RESTING.put(user, new Resting(anim, now));
        else M1_SHEATHE.put(user, now + 8);
    }

    /** The slide home for a lapsed chain, from where the given swing left the sword. */
    private static String sheatheClip(String anim) {
        if (anim.endsWith("light_1")) return "miwa_m1_sheathe_1";
        if (anim.endsWith("light_2")) return "miwa_m1_sheathe_2";
        if (anim.endsWith("air_1")) return "miwa_m1_sheathe_air_1";
        if (anim.endsWith("air_3")) return "miwa_m1_sheathe_air_3";
        return "miwa_m1_sheathe_3";   // light_3 and air_2 both rest over the left shoulder
    }

    /** The sword goes home {@code ticks} from now on its own (a move that let her go before its noto), unless she uses it first. */
    static void sheatheIn(LivingEntity user, int ticks) {
        M1_SHEATHE.put(user, user.level().getGameTime() + ticks);
    }

    /** Slides the sword home when it is due, and starts the slide home for chains that have lapsed. */
    private static void tickSheathes(net.minecraft.server.MinecraftServer server) {
        if (!RESTING.isEmpty()) {
            for (var e : java.util.List.copyOf(RESTING.entrySet())) {
                LivingEntity u = e.getKey();
                AbilityCaster c = Casters.getOrNull(u);
                if (u.isRemoved() || !(u.level() instanceof net.minecraft.server.level.ServerLevel level) || (c != null && c.cast() != null)) {
                    RESTING.remove(u);
                    continue;
                }
                if (level.getGameTime() - e.getValue().at() <= JJKConfig.get().melee.chainResetTicks) continue;
                RESTING.remove(u);
                if (!dev.rick.jjk.core.combat.Combat.has(u, CombatStatus.KATANA)) continue;
                dev.rick.jjk.core.anim.Anim.play(u, sheatheClip(e.getValue().anim()));
                M1_SHEATHE.put(u, level.getGameTime() + 4);
            }
        }
        if (M1_SHEATHE.isEmpty()) return;
        for (var e : java.util.List.copyOf(M1_SHEATHE.entrySet())) {
            LivingEntity u = e.getKey();
            if (u.isRemoved() || !(u.level() instanceof net.minecraft.server.level.ServerLevel level)) {
                M1_SHEATHE.remove(u);
                continue;
            }
            if (level.getGameTime() < e.getValue()) continue;
            M1_SHEATHE.remove(u);
            AbilityCaster c = Casters.getOrNull(u);
            if (c != null && c.cast() != null) continue;
            if (!dev.rick.jjk.core.combat.Combat.has(u, CombatStatus.KATANA)) continue;
            sheathe(u);
            Fx.play(level, "miwa_m1_sheath", u.position().add(0, 0.9, 0), HakariCombat.flat(u), 1f, u.getId());
        }
    }

    /** Her guard is the drawn blade: out of the scabbard as it goes up. */
    public static void guardUp(LivingEntity user) {
        boolean wasOut = dev.rick.jjk.core.combat.Combat.has(user, CombatStatus.KATANA);
        RESTING.remove(user);
        M1_SHEATHE.remove(user);
        // (After Never Again the sword stays home: the sheath is her guard.)
        if (MiwaState.of(user).sealed(user.level().getGameTime())) return;
        drawKatana(user);
        if (!wasOut && user.level() instanceof net.minecraft.server.level.ServerLevel level) {
            Fx.play(level, "miwa_m1_draw", user.position().add(0, 0.9, 0), HakariCombat.flat(user), 1f, user.getId());
        }
    }

    /** Her guard comes down: the sword goes home, or stays in her hand until she has her balance back if it was broken. */
    public static void guardDown(LivingEntity user) {
        long now = user.level().getGameTime();
        if (dev.rick.jjk.core.combat.Combat.has(user, CombatStatus.GUARD_BROKEN)) {
            M1_SHEATHE.put(user, now + JJKConfig.get().guard.guardBreakStun);
            return;
        }
        dev.rick.jjk.core.anim.Anim.play(user, "miwa_guard_down");
        M1_SHEATHE.put(user, now + 4);
    }

    /** The click of the sword going home. */
    public static void sheathe(LivingEntity user) {
        Statuses.remove(user, CombatStatus.KATANA);
    }

    /**
     * Everyone inside her circle: within {@code radius} horizontally (from her feet to the edge of their body), from
     * {@code below} under her feet to {@code above} over them.
     */
    public static List<LivingEntity> inCircle(LivingEntity user, double radius, double below, double above) {
        Vec3 c = user.position();
        AABB box = new AABB(c.x - radius - 1, c.y - below, c.z - radius - 1, c.x + radius + 1, c.y + above + 0.01, c.z + radius + 1);
        List<LivingEntity> out = new ArrayList<>();
        for (LivingEntity e : HitboxQuery.targets(user, HitShape.box(box), 0, false)) {
            if (e == user) continue;
            double dx = e.getX() - c.x, dz = e.getZ() - c.z;
            double reach = radius + e.getBbWidth() * 0.5;
            if (dx * dx + dz * dz <= reach * reach) out.add(e);
        }
        return out;
    }

    /** The one her branch goes after: the crosshair target if it's inside, else the nearest inside. */
    @Nullable
    public static LivingEntity pick(List<LivingEntity> inside, @Nullable Entity hint) {
        if (hint instanceof LivingEntity le && inside.contains(le)) return le;
        return inside.isEmpty() ? null : inside.get(0);
    }

    private static final List<java.util.Map.Entry<Entity, Vec3>> RETURNING = new ArrayList<>();

    private static void tickReturning(net.minecraft.server.MinecraftServer server) {
        for (var r : RETURNING) if (!r.getKey().isRemoved()) Motion.set(r.getKey(), r.getValue());
        RETURNING.clear();
    }

    /** A thrown thing cut out of the air and sent back at whoever threw it. */
    public static void reflect(LivingEntity user, Entity e, @Nullable Entity shooter) {
        Vec3 v = e.getDeltaMovement();
        Vec3 back = shooter != null ? shooter.getBoundingBox().getCenter().subtract(e.position()) : v.scale(-1);
        double speed = Math.max(0.9, v.length() * 1.2);
        Motion.set(e, back.lengthSqr() < 1e-4 ? v.scale(-1) : back.normalize().scale(speed));
        if (e instanceof Projectile p) {
            p.setOwner(user);
            // An arrow that did no damage kills its own speed right after this: sent on its way once its tick is over.
            RETURNING.add(java.util.Map.entry(e, e.getDeltaMovement()));
        }
        if (e instanceof TechniqueEntity te) te.setOwner(user);
    }

    /** Straight from her to them, flat. */
    public static Vec3 toward(LivingEntity from, LivingEntity to) {
        Vec3 d = to.position().subtract(from.position());
        Vec3 f = new Vec3(d.x, 0, d.z);
        return f.lengthSqr() < 1e-4 ? HakariCombat.flat(from) : f.normalize();
    }

    /**
     * Moves her to {@code dest} facing {@code yaw}. A player is teleported with the view turned; anything else is moved in
     * place (the level teleport would recreate a non-player entity, leaving its caster behind).
     */
    public static void blink(LivingEntity user, Vec3 dest, float yaw) {
        if (user instanceof net.minecraft.server.level.ServerPlayer sp) {
            sp.teleportTo(sp.level(), dest.x, dest.y, dest.z, java.util.Set.of(), yaw, sp.getXRot(), false);
            return;
        }
        user.teleportTo(dest.x, dest.y, dest.z);
        user.setYRot(yaw);
        user.setYHeadRot(yaw);
        user.setYBodyRot(yaw);
    }

    public static boolean canTarget(LivingEntity user, @Nullable LivingEntity t) {
        return t != null && t.isAlive() && Targeting.canTarget(user, t);
    }

    /** Takes time off the stance's cooldown (an off-stance hit). */
    static void refund(AbilityCaster caster, int ticks) {
        if (ticks <= 0) return;
        caster.reduceCooldown(AbilitySlot.SKILL_5, MiwaCharacter.BASE, ticks);
    }


    /** Off-stance hits that land take time off the stance's cooldown. */
    static synchronized void hook() {
        if (hooked) return;
        hooked = true;
        // Her circle, either of them, is a Simple Domain: what a domain does to those inside it doesn't reach her.
        dev.rick.jjk.core.domain.DomainWards.register((e, d) -> MiwaState.of(e).batto);
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(MiwaCombat::tickSheathes);
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(MiwaCombat::tickReturning);
        CombatEvents.HIT_RESOLVED.add(r -> {
            if (!r.connected() || r.target() == r.hit().attacker) return;
            AbilityCaster c = Casters.getOrNull(r.hit().attacker);
            if (c == null || !(c.character() instanceof MiwaCharacter) || c.usingTool()) return;
            bite(r);
            // In the stance its cooldown isn't running: nothing to take off.
            MiwaState s = MiwaState.of(r.hit().attacker);
            if (s.batto || s.sealed(r.hit().attacker.level().getGameTime())) return;
            refund(c, refundFor(r));
        });
    }

    /**
     * Every blow of hers that lands bites: the blade meets resistance, both held a beat (the knockback waits) while her
     * move strains, then it drives through. The hold is per blow: light for M1 lights and the first two beats, heavier
     * for the heavy cuts, longest for the true Perfect Draw and Batto Rush's finisher (their hit-stops). Batto Rush's
     * passing cuts and its delayed reaction don't bite (she is already moving past them). {@code miwa_bite} (on her id;
     * the scale is the hold in ticks) times the client's side.
     */
    private static void bite(HitResult r) {
        String fx = r.hit().impactFx;
        if (!fx.startsWith("miwa_") || !(r.target().level() instanceof net.minecraft.server.level.ServerLevel level)) return;
        if (r.outcome() != HitResult.Outcome.HIT && r.outcome() != HitResult.Outcome.GUARD_BROKEN) return;
        JJKConfig.Miwa cfg = cfg();
        int ticks = switch (fx) {
            // (Sent back from afar; and the one swing has its own stillness.)
            case "miwa_abs_hit", "miwa_never_hit" -> 0;
            case "miwa_hit_light", "miwa_cross_hit", "miwa_moon_hit" -> cfg.biteTicks;
            case "miwa_perfect_hit" -> cfg.perfectHitStop;
            case "miwa_rush_finish_hit" -> cfg.rushHitStop;
            case "miwa_rush_hit", "miwa_rush_reaction_hit", "miwa_thrust_hit" -> 0;
            default -> cfg.heavyBiteTicks;
        };
        if (ticks <= 0) return;
        LivingEntity user = r.hit().attacker;
        dev.rick.jjk.core.fx.BlackFlash.hold(level, user, r.target(), ticks);
        // The swing is held in them that long: its noto comes that much later.
        M1_SHEATHE.computeIfPresent(user, (u, at) -> at + ticks);
        Vec3 at = r.target().getBoundingBox().getCenter();
        Fx.play(level, "miwa_bite", at, at.subtract(user.getEyePosition()), ticks, user.getId());
    }

    /** How much an off-stance hit takes off Batto Circle's cooldown (a move's last blow counts, not every cut). */
    private static int refundFor(HitResult r) {
        JJKConfig.Miwa cfg = cfg();
        return switch (r.hit().source) {
            case ThreeBeatAbility.FINAL -> cfg.refundBeat;
            case PiercingAdvanceAbility.ID -> cfg.refundAdvance;
            case EveningMoonAbility.ID -> cfg.refundMoon;
            case CrosscutPursuitAbility.FINAL -> cfg.refundCrosscut;
            case ThreeBeatAbility.ID, CrosscutPursuitAbility.ID -> 0;
            default -> r.hit().tags.contains(AttackTag.MELEE) ? cfg.refundM1 : 0;
        };
    }
}
