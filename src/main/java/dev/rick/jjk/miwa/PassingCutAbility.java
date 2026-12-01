package dev.rick.jjk.miwa;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.Ability;
import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.ability.AbilityContext;
import dev.rick.jjk.core.ability.AbilityInstance;
import dev.rick.jjk.core.anim.Anim;
import dev.rick.jjk.core.combat.AttackTag;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.Knockback;
import dev.rick.jjk.core.combat.LaunchHeight;
import dev.rick.jjk.core.combat.Statuses;
import dev.rick.jjk.core.fx.Fx;
import dev.rick.jjk.gojo.TeleportAbility;
import dev.rick.jjk.hakari.HakariCombat;
import dev.rick.jjk.util.Aim;
import dev.rick.jjk.util.Motion;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;


/**
 * 3 · Passing Cut: she blasts past them at breakneck speed and stands behind them, untouchable on the way; the cut lands
 * a beat later, once she's already through. From the stance (on whoever is inside) it is unblockable and hits harder;
 * alone it reaches the crosshair target within 5 blocks and a guard stops it.
 */
public final class PassingCutAbility extends Ability {
    public static final String ID = "passing_cut";

    public PassingCutAbility() {
        super(ID);
    }

    @Override
    public Kind kind() {
        return Kind.INSTANT;
    }

    @Override
    public float cost(AbilityCaster caster) {
        return MiwaCombat.cfg().passingCost;
    }

    @Override
    public int cooldown(AbilityCaster caster) {
        return MiwaCombat.cfg().passingCooldown;
    }

    @Override
    public boolean isTechnique() {
        return false;
    }

    @Override
    public @Nullable String checkActivation(AbilityContext ctx) {
        return target(ctx) == null ? "no_target" : null;
    }

    @Nullable
    private static LivingEntity target(AbilityContext ctx) {
        return Aim.target(ctx.user(), MiwaCombat.cfg().passingRange, 14, ctx.targetHint());
    }

    @Override
    public @Nullable AbilityInstance activate(AbilityContext ctx) {
        LivingEntity t = target(ctx);
        return t == null ? null : new Instance(this, ctx, t, false);
    }

    static Instance stanceForm(AbilityContext ctx, LivingEntity target) {
        return new Instance(ctx.caster().character().ability(ctx.slot()), ctx, target, true);
    }

    public static final class Instance extends AbilityInstance {
        private final LivingEntity target;
        private final boolean full;
        private int cutAt = -1;
        private int endAt = -1;
        private Vec3 from = Vec3.ZERO;

        Instance(Ability ability, AbilityContext ctx, LivingEntity target, boolean full) {
            super(ability, ctx);
            this.target = target;
            this.full = full;
        }

        /** She has passed through (tests). */
        public boolean passed() {
            return cutAt >= 0;
        }

        /** Delayed slashes still to land (from the stance), and the line she passed along. */
        private int slashes;
        private Vec3 passDir = Vec3.ZERO;

        @Override
        public void start() {
            HakariCombat.faceTowards(user, target.getBoundingBox().getCenter());
            MiwaCombat.drawKatana(user);
            Anim.play(user, "miwa_passing_cut");
            setPhase(0, 4 + MiwaCombat.cfg().passingDelay + 8);
            Statuses.apply(user, CombatStatus.MELEE_ARMOR, 8);
            Statuses.apply(user, CombatStatus.BULLET_ARMOR, 8);
        }

        @Override
        public void tick() {
            JJKConfig.Miwa cfg = MiwaCombat.cfg();
            if (slashes > 0 && age > cutAt && (age - cutAt) % cfg.passingSlashInterval == 0) slash(cfg);
            if (endAt >= 0) {
                if (age >= endAt && slashes == 0) finish();
                Motion.set(user, new Vec3(0, Math.min(0, user.getDeltaMovement().y), 0));
                return;
            }
            if (cutAt < 0) {
                Motion.set(user, new Vec3(0, Math.min(0, user.getDeltaMovement().y), 0));
                if (age == 2) pass(cfg);
                return;
            }
            Motion.set(user, new Vec3(0, Math.min(0, user.getDeltaMovement().y), 0));
            if (age == cutAt) cut(cfg);
        }

        /** Through them: from in front to behind, in one blink of speed. */
        private void pass(JJKConfig.Miwa cfg) {
            from = user.position();
            Vec3 dir = MiwaCombat.toward(user, target);
            Vec3 dest = target.position().add(dir.scale(target.getBbWidth() * 0.5 + 2.0));
            if (!user.level().noCollision(user, user.getDimensions(user.getPose()).makeBoundingBox(dest))) {
                Vec3 behind = TeleportAbility.behindSpot(user, target);
                dest = behind != null ? behind : from;
            }
            Vec3 look = target.getBoundingBox().getCenter().subtract(dest.add(0, user.getEyeHeight(), 0));
            float yaw = (float) (Mth.atan2(look.z, look.x) * Mth.RAD_TO_DEG) - 90f;
            LaunchHeight.displaced(user, user.getY());
            MiwaCombat.blink(user, dest, yaw);
            Fx.play(level, "miwa_pass", from.add(0, 1.0, 0), dest.subtract(from), (float) dest.distanceTo(from), user.getId());
            Statuses.apply(user, CombatStatus.MELEE_ARMOR, 6);
            Statuses.apply(user, CombatStatus.BULLET_ARMOR, 6);
            cutAt = age + cfg.passingDelay;
            setPhase(1, cfg.passingDelay + 8);
        }

        /** The beat after: the cut catches up with them (from the stance, the first of a multislash). */
        private void cut(JJKConfig.Miwa cfg) {
            endAt = age + 8;
            if (!target.isAlive() || target.distanceTo(user) > 7) return;
            Vec3 dir = target.position().subtract(from);
            Vec3 flat = new Vec3(dir.x, 0, dir.z);
            passDir = flat = flat.lengthSqr() < 1e-4 ? HakariCombat.flat(user) : flat.normalize();
            Fx.play(level, "miwa_pass_cut", target.getBoundingBox().getCenter(), flat, full ? 1.3f : 1f, user.getId());
            if (full && MiwaCombat.finishable(target)) {
                HakariCombat.execute(user, target, ID, "miwa_finisher");
                return;
            }
            if (full && cfg.passingSlashes > 0) {
                // The opening cut holds them there for the slashes that follow.
                float open = Math.max(1f, cfg.passingDamage - cfg.passingSlashes * cfg.passingSlashDamage);
                HakariCombat.hit(MiwaCombat.strike(user, ID, open, true).tag(AttackTag.OTG).knockback(Knockback.HOLD)
                        .hitstun(cfg.passingSlashes * cfg.passingSlashInterval + 10).fx("miwa_pass_hit", 1.3f).build(), target);
                slashes = cfg.passingSlashes;
                endAt = age + cfg.passingSlashes * cfg.passingSlashInterval + 8;
                setPhase(2, cfg.passingSlashes * cfg.passingSlashInterval + 8);
                return;
            }
            HakariCombat.hit(MiwaCombat.strike(user, ID, full ? cfg.passingDamage : cfg.passingShortDamage, full).tag(AttackTag.OTG)
                    .knockback(Knockback.set(flat.scale(-0.35).add(0, 0.12, 0))).hitstun(full ? 20 : 14)
                    .fx("miwa_pass_hit", full ? 1.3f : 1f).build(), target);
        }

        /** One of the delayed slashes snapping across them; the last is a cross cut that sends them off. */
        private void slash(JJKConfig.Miwa cfg) {
            slashes--;
            boolean last = slashes == 0;
            if (!target.isAlive() || target.distanceTo(user) > 8) {
                slashes = 0;
                return;
            }
            int k = cfg.passingSlashes - slashes;
            Fx.play(level, last ? "miwa_multislash_last" : "miwa_multislash", target.getBoundingBox().getCenter(), passDir, k, user.getId());
            var b = MiwaCombat.strike(user, ID, cfg.passingSlashDamage, false).tag(AttackTag.OTG).noComboScaling().fx("miwa_slash_hit", 1f);
            if (last) b.knockback(Knockback.set(passDir.scale(-0.55).add(0, 0.25, 0))).hitstun(22);
            else b.knockback(Knockback.HOLD).hitstun(cfg.passingSlashInterval * (slashes + 1) + 8);
            HakariCombat.hit(b.build(), target);
        }

        @Override
        public float movementMultiplier() {
            return 0f;
        }
    }
}
