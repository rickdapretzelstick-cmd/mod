package dev.rick.jjk.mahito;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.Ability;
import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.ability.AbilityContext;
import dev.rick.jjk.core.ability.AbilityInstance;
import dev.rick.jjk.core.anim.Anim;
import dev.rick.jjk.core.combat.AttackTag;
import dev.rick.jjk.core.combat.Hit;
import dev.rick.jjk.core.combat.HitResult;
import dev.rick.jjk.core.combat.Knockback;
import dev.rick.jjk.core.combat.Targeting;
import dev.rick.jjk.core.fx.Fx;
import dev.rick.jjk.core.hitbox.HitShape;
import dev.rick.jjk.core.hitbox.HitboxQuery;
import dev.rick.jjk.hakari.HakariCombat;
import dev.rick.jjk.registry.ModDamageTypes;
import dev.rick.jjk.util.Aim;
import dev.rick.jjk.util.Motion;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * 2 · Idle Transfiguration: a step in and an open palm on them. It spends the marks his hands have left, each worth more
 * damage; at three, anything that isn't a player or a boss is finished whatever it had left. Whoever the touch kills is
 * remade as what he has picked on the wheel ({@link SoulWheel}, held R). Somebody it doesn't kill is only hurt and slowed.
 */
public final class IdleTransfigurationAbility extends Ability {
    public static final String ID = "idle_transfiguration";

    public IdleTransfigurationAbility() {
        super(ID);
    }

    @Override
    public Kind kind() {
        return Kind.INSTANT;
    }

    @Override
    public float cost(AbilityCaster caster) {
        return JJKConfig.get().mahito.touchCost;
    }

    @Override
    public int cooldown(AbilityCaster caster) {
        return JJKConfig.get().mahito.touchCooldown;
    }

    @Override
    public @Nullable AbilityInstance activate(AbilityContext ctx) {
        return new Touch(this, ctx);
    }

    public static final class Touch extends AbilityInstance {
        @Nullable private final LivingEntity target;
        private final Vec3 dir;
        private boolean touched;

        Touch(Ability ability, AbilityContext ctx) {
            super(ability, ctx);
            JJKConfig.Mahito cfg = JJKConfig.get().mahito;
            target = Shapes.touching(user, () -> Aim.target(user, cfg.touchReach + cfg.touchStep, 25, ctx.targetHint()));
            Vec3 d = target == null ? HakariCombat.flat(user) : target.position().subtract(user.position()).multiply(1, 0, 1);
            dir = d.lengthSqr() < 1e-4 ? HakariCombat.flat(user) : d.normalize();
        }

        @Override
        public void start() {
            setPhase(0, JJKConfig.get().mahito.touchTick);
            if (target != null) HakariCombat.faceTowards(user, target.getBoundingBox().getCenter());
            Anim.play(user, "mahito_touch");
            Fx.play(level, "mahito_reach", user.position().add(0, 1.1, 0), dir, 1f, user.getId());
        }

        @Override
        public void tick() {
            JJKConfig.Mahito cfg = JJKConfig.get().mahito;
            boolean there = target != null && target.isAlive() && target.level() == level;
            if (age < cfg.touchTick) {
                if (there) HakariCombat.faceTowards(user, target.getBoundingBox().getCenter());
                double gap = there ? target.distanceTo(user) - target.getBbWidth() / 2 - 1.1 : cfg.touchStep;
                int left = cfg.touchTick - age;
                // The step comes late, and all at once.
                if (left == 3) Fx.play(level, "mahito_step", user.position().add(0, 1.1, 0), dir, 1f, user.getId());
                if (left <= 3 && gap > 0.1) HakariCombat.drive(user, dir, Math.min(cfg.touchStep / 3, gap / left));
                else plant();
                return;
            }
            plant();
            if (!touched) {
                touched = true;
                touch(cfg);
            }
            if (age >= cfg.touchTick + 10) finish();
        }

        private void plant() {
            Motion.set(user, new Vec3(0, Math.min(0, user.getDeltaMovement().y), 0));
        }

        private void touch(JJKConfig.Mahito cfg) {
            LivingEntity hit = Shapes.touching(user, () -> {
                Vec3 from = user.position().add(0, 1.1, 0);
                LivingEntity best = null;
                for (LivingEntity t : HitboxQuery.targets(user, HitShape.capsule(from, from.add(dir.scale(cfg.touchReach)), 0.6), 0.15, true)) {
                    if (t == user || !Targeting.canTarget(user, t)) continue;
                    // (One of his own only if he meant it.)
                    if (t == target) return t;
                    if (!Shapes.servant(user, t) && (best == null || t.distanceToSqr(user) < best.distanceToSqr(user))) best = t;
                }
                return best;
            });
            if (hit == null) {
                SoulMarks.clearAll(user);
                return;
            }
            int marks = SoulMarks.on(hit, user);
            SoulMarks.clear(hit);
            boolean own = Shapes.servant(user, hit);
            boolean ends = own || !(hit instanceof Player) && marks >= cfg.marks && hit.getMaxHealth() <= cfg.finishHealth;
            float damage = ends ? (hit.getMaxHealth() + hit.getAbsorptionAmount()) * 8 : cfg.touchDamage + cfg.markDamage * marks;
            Hit.Builder b = Hit.builder(user, ID).type(ModDamageTypes.TECHNIQUE).damage(damage).tag(AttackTag.MELEE, AttackTag.TECHNIQUE)
                    .origin(user.getEyePosition()).hitstun(cfg.touchStun).knockback(Knockback.HOLD).guardDamage(2).fx("mahito_touch", 1 + marks * 0.25f);
            if (ends) b.finisher().noComboScaling();
            HitResult r = Shapes.touching(user, () -> HakariCombat.hit(b.build(), hit));
            if (!r.connected()) return;
            Fx.play(level, "mahito_soul", hit.position().add(0, hit.getBbHeight() * 0.6, 0), dir, marks, hit.getId());
            boolean lives = Shapes.remade(user, hit);
            if (lives || hit.isDeadOrDying()) {
                if (!lives) Shapes.transfigure(user, hit);
                // He steps off to look at it (and doesn't have it all over his view).
                Vec3 off = user.position().subtract(hit.position()).multiply(1, 0, 1);
                if (off.lengthSqr() < 1e-4) off = user.getLookAngle().multiply(-1, 0, -1);
                user.setDeltaMovement(off.normalize().scale(cfg.stepOff).add(0, 0.16, 0));
                user.needsSync = true;
                if (user instanceof net.minecraft.server.level.ServerPlayer p) p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(p));
            }
            else hit.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.SLOWNESS, cfg.touchSlow + 20 * marks, 1, false, false), user);
        }

        @Override
        public float movementMultiplier() {
            return 0f;
        }
    }
}
