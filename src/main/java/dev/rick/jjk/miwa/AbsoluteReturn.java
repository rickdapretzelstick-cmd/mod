package dev.rick.jjk.miwa;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.Ability;
import dev.rick.jjk.core.ability.AbilityContext;
import dev.rick.jjk.core.ability.AbilityInstance;
import dev.rick.jjk.core.anim.Anim;
import dev.rick.jjk.core.combat.AttackTag;
import dev.rick.jjk.core.combat.Knockback;
import dev.rick.jjk.core.fx.Fx;
import dev.rick.jjk.hakari.HakariCombat;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * An ultimate no blade could turn, taken whole: the circle shatters round it, and a slash carries most of it (and every cut)
 * back to whoever sent it, following them until it finds them.
 */
final class AbsoluteReturn extends AbsoluteSpend {
    static final String ID = "absolute_return";
    private static final int CUT_AT = 5;
    private final LivingEntity sender;
    private final float taken;

    AbsoluteReturn(Ability ability, AbilityContext ctx, LivingEntity sender, float taken) {
        super(ability, ctx, false);
        this.sender = sender;
        this.taken = taken;
    }

    @Override
    public void start() {
        face(sender);
        Anim.play(user, "miwa_abs_return");
        setPhase(0, 24);
        fx("miwa_abs_shatter", user.position().add(0, 0.1, 0), new Vec3(cuts, 0, 0), (float) MiwaState.of(user).absRadius);
    }

    @Override
    public void tick() {
        plant();
        if (age == CUT_AT) {
            MiwaCombat.drawKatana(user);
            Vec3 from = user.position().add(0, 1.2, 0).add(facing().scale(1.2));
            fx("miwa_abs_return", from, facing(), 1f);
            JJKConfig.Miwa cfg = MiwaCombat.cfg();
            caster.addOverlay(new Slash(ability, new AbilityContext(caster, user, level, dev.rick.jjk.core.ability.AbilitySlot.ULTIMATE, 0, 0, sender),
                    from, sender, taken * cfg.absReturnShare, cuts));
        }
        if (age == 18) noto();
        if (age >= 24) finish();
    }

    /** The slash on its way back. Nothing in the world stops it. */
    static final class Slash extends AbilityInstance {
        private Vec3 at;
        private final LivingEntity to;
        private final float base;
        private final int cuts;

        Slash(Ability ability, AbilityContext ctx, Vec3 at, LivingEntity to, float base, int cuts) {
            super(ability, ctx);
            this.at = at;
            this.to = to;
            this.base = base;
            this.cuts = cuts;
        }

        @Override
        public boolean exclusive() {
            return false;
        }

        @Override
        public boolean uninterruptible() {
            return true;
        }

        @Override
        public void tick() {
            JJKConfig.Miwa cfg = MiwaCombat.cfg();
            if (!MiwaCombat.canTarget(user, to) || to.level() != level || age > cfg.absReturnTicks) {
                finish();
                return;
            }
            Vec3 d = to.getBoundingBox().getCenter().subtract(at);
            double speed = Math.min(d.length(), cfg.absReturnSpeed);
            Vec3 dir = d.lengthSqr() < 1e-6 ? HakariCombat.flat(user) : d.normalize();
            at = at.add(dir.scale(speed));
            Fx.play(level, "miwa_return_slash", at, dir, 1f, user.getId());
            if (d.length() - speed > 0.8) return;
            HakariCombat.hit(MiwaCombat.strike(user, ID, AbsoluteBattoAbility.damage(to, base, cuts), true).tag(AttackTag.PROJECTILE, AttackTag.OTG)
                    .origin(at.subtract(dir.scale(2))).noComboScaling().hitstun(26).knockback(Knockback.directional(dir, 1.0, 0.4))
                    .fx("miwa_abs_hit", 1.6f).build(), to);
            finish();
        }
    }
}
