package dev.rick.jjk.ryu;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.Ability;
import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.ability.AbilityContext;
import dev.rick.jjk.core.ability.AbilityInstance;
import dev.rick.jjk.core.ability.AbilitySlot;
import dev.rick.jjk.core.anim.Anim;
import dev.rick.jjk.util.Aim;
import dev.rick.jjk.core.combat.AttackTag;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.HitResult;
import dev.rick.jjk.core.combat.Knockback;
import dev.rick.jjk.core.combat.Statuses;
import dev.rick.jjk.core.fx.Fx;
import dev.rick.jjk.hakari.HakariCombat;
import dev.rick.jjk.util.Motion;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Second Helping (True Cannon 3, 15s). Aimed with the cursor: he homes in on someone within 19.5 blocks, follows them
 * wherever they go, into the air, over cover and through a dash, with melee i-frames; as he reaches them he turns a whole wheel over his own hips,
 * heels over head, into an axe kick (unblockable, bypasses ragdoll). On the ground it drives them into the floor and they
 * bounce skywards (12). In the air they lose their ragdoll cancel as he arrives, hang there for the wheel, and are kicked
 * straight down (6), then hit the floor (6). Someone who gets away from him during the wheel is missed. Landing it takes
 * 3s off Restyle. The finisher crushes them like jelly.
 */
public final class SecondHelpingAbility extends Ability {
    public static final String ID = "second_helping";
    /** The longest he chases them (ticks). */
    private static final int HOMING = 24;
    /** How far off the crosshair someone can be and still be picked (degrees), and what is too fast to wheel over (blocks a tick). */
    private static final double ASSIST = 20, DASHING = 0.6;

    public SecondHelpingAbility() {
        super(ID);
    }

    @Override
    public Kind kind() {
        return Kind.INSTANT;
    }

    @Override
    public boolean isTechnique() {
        return false;
    }

    @Override
    public int cooldown(AbilityCaster caster) {
        return RyuCombat.cfg().secondHelpingCooldown;
    }

    @Override
    public @Nullable AbilityInstance activate(AbilityContext ctx) {
        LivingEntity target = Aim.target(ctx.user(), RyuCombat.cfg().secondHelpingRange, ASSIST, ctx.targetHint());
        return new AbilityInstance(this, ctx) {
            private Vec3 dir = HakariCombat.flat(user);
            private boolean air;
            /** Where they were a tick ago, and how they are really moving (a player's own velocity is not known here). */
            private @Nullable Vec3 was;
            private Vec3 going = Vec3.ZERO;
            /** When he reached them, when their fall ends, when he is done. */
            private int wheelAt = -1, fallAt = -1, endAt = -1, bounceAt = -1;

            @Override
            public void start() {
                if (target == null) {
                    // Nobody to treat himself to: a hop, nothing more.
                    Anim.play(user, "ryu_second_helping_whiff");
                    Motion.set(user, new Vec3(user.getDeltaMovement().x, 0.5, user.getDeltaMovement().z));
                    endAt = 12;
                    return;
                }
                Vec3 flat = target.position().subtract(user.position()).multiply(1, 0, 1);
                if (flat.lengthSqr() > 0.25) dir = flat.normalize();
                Anim.play(user, "ryu_second_helping");
                Fx.play(level, "second_helping_lock", target.getBoundingBox().getCenter(), Vec3.ZERO, 1f, user.getId());
                Statuses.apply(user, CombatStatus.MELEE_ARMOR, HOMING + RyuCombat.cfg().secondHelpingKickTick);
                setPhase(0, HOMING);
            }

            /**
             * Where he wheels from ({@code in} 0: far and high enough that his head clears theirs as he goes over) and where
             * he kicks from ({@code in} 1: a leg's length off, his hips level with the top of their head, so the heel comes
             * down on it).
             */
            private Vec3 stand(double in) {
                return target.position().add(0, target.getBbHeight() * (0.74 - 0.08 * in), 0)
                        .subtract(dir.scale(1.3 - 0.75 * in + target.getBbWidth() / 4));
            }

            /** Exactly where the wheel starts, facing them: what follows has to land on them, on every screen. */
            private void arrive() {
                Vec3 at = stand(0);
                Motion.set(user, Vec3.ZERO);
                HakariCombat.faceTowards(user, user.getEyePosition().add(dir));
                if (!level.noCollision(user, user.getBoundingBox().move(at.subtract(user.position())))) at = user.position();
                if (user instanceof net.minecraft.server.level.ServerPlayer p) p.teleportTo(level, at.x, at.y, at.z, java.util.Set.of(), user.getYRot(), user.getXRot(), false);
                else user.teleportTo(at.x, at.y, at.z);
            }

            @Override
            public void tick() {
                JJKConfig.Ryu cfg = RyuCombat.cfg();
                if (endAt >= 0) {
                    if (age == bounceAt && target.isAlive() && !Combat.state(target).isEvading()) Motion.set(target, new Vec3(0, 1.15, 0));
                    if (age >= endAt) finish();
                    return;
                }
                if (target == null || !target.isAlive() || target.level() != level) {
                    finish();
                    return;
                }
                Vec3 now = target.position();
                // (A jump of several blocks is a teleport, not a direction.)
                going = was == null || was.distanceToSqr(now) > 9 ? Vec3.ZERO : now.subtract(was);
                was = now;
                if (wheelAt < 0) {
                    Vec3 flat = target.position().subtract(user.position()).multiply(1, 0, 1);
                    // (Not from close by: a player's position is known a moment late, and he would turn round on the spot.)
                    if (flat.lengthSqr() > 6) dir = flat.normalize();
                    Vec3 to = stand(0).subtract(user.position());
                    double dist = to.length();
                    // Someone mid-dash on the ground would slide out from under the wheel: he stays on them until it is spent.
                    boolean dashing = going.horizontalDistance() > DASHING && !Combat.isAirborne(target);
                    if ((dist > 1.4 || dashing) && age < HOMING) {
                        // To where they are heading, slowing as he gets there, or a moment's delay carries a player clean through them.
                        Vec3 v = to.scale(Math.min(0.45, 2.2 / Math.max(0.01, dist))).add(going.x, Math.max(going.y, -0.5), going.z);
                        // Something in the way: up over it.
                        if (!level.noCollision(user, user.getBoundingBox().move(v.x, 0, v.z).move(0, Math.max(0, v.y), 0))) v = new Vec3(v.x, Math.max(v.y, 0.7), v.z);
                        Motion.set(user, v);
                        HakariCombat.faceTowards(user, target.getEyePosition());
                        return;
                    }
                    wheelAt = age;
                    if (dist <= 3) arrive();
                    air = Combat.isAirborne(target);
                    if (air) Statuses.apply(target, CombatStatus.TRUE_RAGDOLL, 30);
                    Anim.play(user, "ryu_second_helping_wheel");
                    Fx.play(level, "ryu_wheel", user.position().add(0, 0.9, 0), dir, cfg.secondHelpingKickTick, user.getId());
                }
                int k = age - wheelAt;
                if (k < cfg.secondHelpingKickTick) {
                    // The wheel: he stays on them, and someone caught in the air hangs there for it.
                    boolean near = target.position().distanceTo(user.position()) <= cfg.secondHelpingReach;
                    if (air && near) Motion.set(target, Vec3.ZERO);
                    // Head over heels first, then in under his own legs as they come round, and there before the heel falls.
                    Vec3 to = stand(k >= cfg.secondHelpingKickTick - 3 ? 1 : 0).subtract(user.position()).add(going.x, 0, going.z);
                    Motion.set(user, near ? to.scale(Math.min(0.6, 0.6 / Math.max(0.01, to.length()))) : new Vec3(0, -0.1, 0));
                    HakariCombat.faceTowards(user, user.getEyePosition().add(dir));
                    return;
                }
                if (k == cfg.secondHelpingKickTick) {
                    if (target.position().distanceTo(user.position()) > cfg.secondHelpingReach) {
                        Fx.play(level, "ryu_second_helping_whiff", user.position().add(0, 1, 0), dir, 1f, user.getId());
                        endAt = age + 12;
                        return;
                    }
                    HitResult r;
                    if (RyuCombat.finishable(target)) {
                        r = RyuCombat.execute(user, target, ID, "second_helping_finisher");
                        endAt = age + 12;
                    } else if (air) {
                        // The heel comes down through them: straight to the floor.
                        r = HakariCombat.hit(RyuCombat.strike(user, ID, cfg.secondHelpingAirKick, true).tag(AttackTag.OTG)
                                .knockback(Knockback.set(new Vec3(0, -1.9, 0))).hitstun(24).status(CombatStatus.SPIKED, 24)
                                .fx(RyuCombat.hitFx("ryu_helping_air", true), 1.3f).build(), target);
                        Motion.set(user, Vec3.ZERO);
                        fallAt = age + 1;
                    } else {
                        r = HakariCombat.hit(RyuCombat.strike(user, ID, cfg.secondHelpingDamage, true).tag(AttackTag.OTG)
                                .knockback(Knockback.HOLD).hitstun(30).status(CombatStatus.LAUNCHED, 30)
                                .fx(RyuCombat.hitFx("ryu_helping_hit", true), 1.4f).build(), target);
                        endAt = age + 12;
                        Motion.set(user, new Vec3(0, -0.6, 0));
                    }
                    Fx.shake(level, target.position(), 24, 0.9f, 10);
                    if (!r.connected()) {
                        endAt = age + 12;
                        return;
                    }
                    // The heel drives them into the floor first; they come up off it a moment later.
                    if (!air && target.isAlive()) bounceAt = age + 3;
                    if (!air) Fx.play(level, "ryu_slam_ground", target.position(), Vec3.ZERO, 1f, user.getId());
                    refundRestyle(cfg.secondHelpingRestyleRefund);
                    return;
                }
                // He hangs a moment over the kick, then comes down after them (not past them).
                if (!user.onGround()) Motion.set(user, new Vec3(0, age < fallAt + 2 ? 0 : -1.0, 0));
                if (age > fallAt && (target.onGround() || age >= fallAt + 14)) {
                    // The floor.
                    Fx.play(level, "ryu_slam_ground", target.position(), Vec3.ZERO, 1f, user.getId());
                    HakariCombat.hit(RyuCombat.strike(user, ID, cfg.secondHelpingAirImpact, true).tag(AttackTag.OTG)
                            .knockback(Knockback.HOLD).hitstun(24).fx(RyuCombat.hitFx("none", true), 1.2f).build(), target);
                    Fx.shake(level, target.position(), 24, 0.8f, 10);
                    endAt = age + 8;
                }
            }

            private void refundRestyle(int ticks) {
                for (AbilitySlot s : AbilitySlot.values()) {
                    if (caster.ability(s) instanceof RestyleAbility && caster.cooldown(s) > 0) {
                        caster.startCooldown(s, Math.max(1, caster.cooldown(s) - ticks));
                    }
                }
            }

            @Override
            public float movementMultiplier() {
                return 0f;
            }
        };
    }
}
