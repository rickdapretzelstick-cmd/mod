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
        return target.isAlive() && target.getHealth() <= target.getMaxHealth() * cfg().finisherThreshold;
    }

    /** A cut of hers: melee by default; {@code unblockable} skips guard. */
    public static Hit.Builder strike(LivingEntity user, String id, float damage, boolean unblockable) {
        Hit.Builder b = Hit.builder(user, id).type(ModDamageTypes.MELEE).damage(damage).tag(AttackTag.MELEE).origin(user.getEyePosition());
        if (unblockable) b.tag(AttackTag.UNBLOCKABLE);
        return b;
    }

    /** The katana comes out of its sheath (and stays out for a while before she sheathes it again). */
    public static void drawKatana(LivingEntity user) {
        Statuses.apply(user, CombatStatus.KATANA, cfg().katanaHolsterTicks);
    }

    /** Who has an M1's draw-cut out, and on which game tick it is slid home. */
    private static final java.util.Map<LivingEntity, Long> M1_SHEATHE = new java.util.WeakHashMap<>();
    /**
     * Who is mid-chain, holding the ready stance between swings (miwa_m1_ready), and until when (game tick): the combo
     * window after the last swing, unless the chain finishes or a move cuts in first.
     */
    private static final java.util.Map<LivingEntity, Long> READY = new java.util.WeakHashMap<>();

    /** Whether she is in an M1 chain right now (swinging, or holding the ready stance between swings). */
    public static boolean inChain(LivingEntity user) {
        return READY.containsKey(user) || M1_SHEATHE.containsKey(user);
    }

    /** Whose draw-cut out now ends a chain (only then does the sheathing click play: mid-chain it is silent). */
    private static final java.util.Set<LivingEntity> CHAIN_END = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    /**
     * A katana M1: every one is a draw-cut. The sword comes out of the scabbard with a short draw (its sound), and is
     * slid home on the clip's sheath tick (tools/gen_miwa_anims.py m1_clips: light cuts 6 ticks, the finisher and
     * specials 7), the click of the guard meeting the mouth only when the chain is over. A bite on the way through holds it out
     * that much longer ({@link #bite}); another swing before then draws it afresh.
     */
    public static void katanaSwing(LivingEntity user) {
        drawKatana(user);
        if (!(user.level() instanceof net.minecraft.server.level.ServerLevel level)) return;
        Fx.play(level, "miwa_m1_draw", user.position().add(0, 0.9, 0), HakariCombat.flat(user), 1f, user.getId());
        AbilityCaster c = Casters.getOrNull(user);
        var move = c == null ? null : dev.rick.jjk.core.combat.melee.MeleeSystem.currentMove(c);
        String anim = move == null ? "" : move.anim();
        int ticks = anim.matches(".*_(light|air)_[123]") ? 6 : 7;
        M1_SHEATHE.put(user, level.getGameTime() + ticks);
        READY.remove(user);
        // The finisher, the air chain's last cut and the special cuts end a chain; the rest are mid-chain.
        if (anim.matches(".*_(light_[123]|air_[12])")) CHAIN_END.remove(user);
        else CHAIN_END.add(user);
    }

    /** Slides home every M1 draw-cut that is due (unless an ability has taken the sword up since). */
    private static void tickSheathes(net.minecraft.server.MinecraftServer server) {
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
            if (CHAIN_END.remove(u)) {
                Fx.play(level, "miwa_m1_sheath", u.position().add(0, 0.9, 0), HakariCombat.flat(u), 1f, u.getId());
            } else if (u.onGround()) {
                // Mid-chain: the ready stance held dead still until the next swing, or until the chain lapses.
                dev.rick.jjk.core.anim.Anim.play(u, "miwa_m1_ready");
                READY.put(u, level.getGameTime() + Math.max(2, JJKConfig.get().melee.chainResetTicks - 6));
            }
        }
    }

    /** Lets go of the ready stance once the chain has lapsed or a move has cut in. */
    private static void tickReady(net.minecraft.server.MinecraftServer server) {
        if (READY.isEmpty()) return;
        for (var e : java.util.List.copyOf(READY.entrySet())) {
            LivingEntity u = e.getKey();
            AbilityCaster c = Casters.getOrNull(u);
            boolean over = u.isRemoved() || !u.isAlive() || !(u.level() instanceof net.minecraft.server.level.ServerLevel level)
                    || level.getGameTime() > e.getValue() || (c != null && c.cast() != null)
                    || dev.rick.jjk.core.combat.Combat.has(u, CombatStatus.HITSTUN);
            if (!over) continue;
            READY.remove(u);
            if (!u.isRemoved() && (c == null || c.cast() == null)) dev.rick.jjk.core.anim.Anim.play(u, "");
        }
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

    /** A thrown thing cut out of the air and sent back at whoever threw it. */
    public static void reflect(LivingEntity user, Entity e, @Nullable Entity shooter) {
        Vec3 v = e.getDeltaMovement();
        Vec3 back = shooter != null ? shooter.getBoundingBox().getCenter().subtract(e.position()) : v.scale(-1);
        double speed = Math.max(0.9, v.length() * 1.2);
        Motion.set(e, back.lengthSqr() < 1e-4 ? v.scale(-1) : back.normalize().scale(speed));
        if (e instanceof Projectile p) p.setOwner(user);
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
        caster.reduceCooldown(AbilitySlot.SKILL_2, MiwaCharacter.BASE, ticks);
    }

    /** Off-stance hits that land take time off the stance's cooldown. */
    static synchronized void hook() {
        if (hooked) return;
        hooked = true;
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(MiwaCombat::tickSheathes);
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(MiwaCombat::tickReady);
        CombatEvents.HIT_RESOLVED.add(r -> {
            if (!r.connected() || r.target() == r.hit().attacker) return;
            AbilityCaster c = Casters.getOrNull(r.hit().attacker);
            if (c == null || !(c.character() instanceof MiwaCharacter) || c.usingTool()) return;
            bite(r);
            if (c.cast() instanceof SimpleDomainAbility.Instance) return;
            refund(c, refundFor(r));
        });
    }

    /**
     * Every blow of hers that lands bites: the blade meets resistance, both held a beat (the knockback waits) while her
     * move strains, then it drives through. A blunt blow (the kick, the thrown scabbard) catches the same way without the
     * cut. The hold is per blow: light for M1 lights and flurry thrusts, longer for the heavier ones, longest for the
     * Perfect Draw and the buried thrust (their own hit-stops). {@code miwa_bite} / {@code miwa_bite_blunt} (on her id;
     * the scale is the hold in ticks) times the client's side.
     */
    private static void bite(HitResult r) {
        String fx = r.hit().impactFx;
        if (!fx.startsWith("miwa_") || !(r.target().level() instanceof net.minecraft.server.level.ServerLevel level)) return;
        if (r.outcome() != HitResult.Outcome.HIT && r.outcome() != HitResult.Outcome.GUARD_BROKEN) return;
        JJKConfig.Miwa cfg = cfg();
        int ticks = switch (fx) {
            case "miwa_kick_hit" -> cfg.kickBiteTicks;
            case "miwa_hit_light", "miwa_scabbard_hit" -> cfg.biteTicks;
            case "miwa_perfect_hit" -> cfg.perfectHitStop;
            case "miwa_bury" -> cfg.buryHitStop;
            // (Passing Cut's delayed slashes land with her already past them: nothing to bite.)
            case "miwa_slash_hit" -> 0;
            default -> cfg.heavyBiteTicks;
        };
        if (ticks <= 0) return;
        boolean blunt = fx.equals("miwa_kick_hit") || fx.equals("miwa_scabbard_hit");
        LivingEntity user = r.hit().attacker;
        dev.rick.jjk.core.fx.BlackFlash.hold(level, user, r.target(), ticks);
        // The swing is held in them that long: its noto comes that much later.
        M1_SHEATHE.computeIfPresent(user, (u, at) -> at + ticks);
        Vec3 at = r.target().getBoundingBox().getCenter();
        Fx.play(level, blunt ? "miwa_bite_blunt" : "miwa_bite", at, at.subtract(user.getEyePosition()), ticks, user.getId());
    }

    private static int refundFor(HitResult r) {
        JJKConfig.Miwa cfg = cfg();
        String src = r.hit().source;
        return switch (src) {
            case ScabbardAbility.ID, ScabbardAbility.RISING -> cfg.refundScabbard;
            case PassingCutAbility.ID -> cfg.refundPassing;
            // Every thrust of the flurry would add up: only the kick that ends it counts.
            case PiercingFlurryAbility.KICK -> cfg.refundFlurry;
            case PiercingFlurryAbility.ID, SimpleDomainAbility.ID -> 0;
            default -> r.hit().tags.contains(AttackTag.MELEE) ? cfg.refundM1 : 0;
        };
    }
}
