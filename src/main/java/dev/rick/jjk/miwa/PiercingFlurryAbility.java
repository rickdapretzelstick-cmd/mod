package dev.rick.jjk.miwa;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.Ability;
import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.ability.AbilityContext;
import dev.rick.jjk.core.ability.AbilityInstance;
import dev.rick.jjk.core.anim.Anim;
import dev.rick.jjk.core.combat.AttackTag;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.HitResult;
import dev.rick.jjk.core.combat.Knockback;
import dev.rick.jjk.core.combat.Statuses;
import dev.rick.jjk.core.fx.Fx;
import dev.rick.jjk.hakari.HakariCombat;
import dev.rick.jjk.util.Aim;
import dev.rick.jjk.util.Motion;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * 4 · Piercing Thrust (kept under its first id, piercing_flurry): she draws into a coil, the sword drawn back level past
 * her hip, gathers, and explodes into one long lunging thrust that drives the blade in to the hilt. It stays lodged in
 * them a beat, both locked, the blade grinding; then her knee comes up, her foot plants on their chest and she kicks
 * them off the blade, ripping it out, into a long knockdown; and sheathes with a click. From the stance: more damage,
 * more guard broken and a longer launch; alone: a lighter version.
 */
public final class PiercingFlurryAbility extends Ability {
    public static final String ID = "piercing_flurry";
    public static final String KICK = "piercing_flurry_kick";

    public PiercingFlurryAbility() {
        super(ID);
    }

    @Override
    public Kind kind() {
        return Kind.INSTANT;
    }

    @Override
    public float cost(AbilityCaster caster) {
        return MiwaCombat.cfg().flurryCost;
    }

    @Override
    public int cooldown(AbilityCaster caster) {
        return MiwaCombat.cfg().flurryCooldown;
    }

    @Override
    public boolean isTechnique() {
        return false;
    }

    @Override
    public @Nullable AbilityInstance activate(AbilityContext ctx) {
        return new Instance(this, ctx, Aim.target(ctx.user(), 5.0, 14, ctx.targetHint()), false);
    }

    static Instance stanceForm(AbilityContext ctx, LivingEntity target) {
        return new Instance(ctx.caster().character().ability(ctx.slot()), ctx, target, true);
    }

    public static final class Instance extends AbilityInstance {
        private final boolean full;
        @Nullable private LivingEntity target;
        private int thrustAt, lodgedUntil = -1, kickAt = -1, sheatheAt = -1, endAt = -1;
        /** Who the blade is lodged in (until the kick rips it out). */
        @Nullable private LivingEntity lodgedIn;
        /** Kicked off the blade and still in the air: the landing is a long knockdown. */
        @Nullable private LivingEntity kicked;

        Instance(Ability ability, AbilityContext ctx, @Nullable LivingEntity target, boolean full) {
            super(ability, ctx);
            this.target = target;
            this.full = full;
        }

        @Override
        public void start() {
            JJKConfig.Miwa cfg = MiwaCombat.cfg();
            if (target != null) HakariCombat.faceTowards(user, target.getBoundingBox().getCenter());
            MiwaCombat.drawKatana(user);
            Anim.play(user, "miwa_flurry");
            thrustAt = cfg.thrustWindup;
            setPhase(0, cfg.thrustWindup + cfg.lodgeTicks + 20);
        }

        @Override
        public void tick() {
            JJKConfig.Miwa cfg = MiwaCombat.cfg();
            if (kicked != null && age > kickAt + 2 && kicked.onGround()) {
                if (kicked.isAlive()) Statuses.apply(kicked, CombatStatus.KNOCKDOWN, cfg.kickKnockdown);
                kicked = null;
            }
            if (endAt >= 0) {
                if (age >= endAt) finish();
                return;
            }
            // The coil: rooted, turning to keep them in front of the point.
            if (age < thrustAt - 1) {
                Motion.set(user, new Vec3(0, Math.min(0, user.getDeltaMovement().y), 0));
                if (target != null && target.isAlive()) HakariCombat.faceTowards(user, target.getBoundingBox().getCenter());
                return;
            }
            // The lunge: she launches in the tick before the point arrives.
            if (age == thrustAt - 1) lunge(cfg);
            if (age == thrustAt) thrust(cfg);
            if (age > thrustAt) Motion.set(user, new Vec3(0, Math.min(0, user.getDeltaMovement().y), 0));
            if (age > thrustAt && age < lodgedUntil) lodged();
            // Her knee comes up and her foot onto their chest (the kick clip); the kick lands three ticks later.
            if (age == lodgedUntil) {
                Anim.play(user, "miwa_flurry_kick");
                sheatheAt = age + 11;
                setPhase(2, 18);
            }
            if (age == kickAt) kick(cfg);
            if (age == sheatheAt) {
                MiwaCombat.sheathe(user);
                Fx.play(level, "miwa_sheath", user.position().add(0, 0.9, 0), HakariCombat.flat(user), 1f, user.getId());
                endAt = age + 10;
            }
        }

        private void lunge(JJKConfig.Miwa cfg) {
            if (target == null || !target.isAlive()) target = HakariCombat.firstInFront(user, cfg.thrustReach, 1.6, 2.2);
            Vec3 f = target != null ? MiwaCombat.toward(user, target) : HakariCombat.flat(user);
            double gap = target != null ? Math.max(0, target.distanceTo(user) - 1.4) : 1.2;
            // Covers the gap to just short of them (the blade's length does the rest), never past.
            HakariCombat.drive(user, f, Math.min(gap, cfg.thrustReach) * 0.55);
            Fx.play(level, "miwa_thrust", user.getEyePosition().add(0, -0.35, 0).add(f.scale(0.6)), f, 1.4f, user.getId());
        }

        /** The point arrives: driven in to the hilt, and lodged there. */
        private void thrust(JJKConfig.Miwa cfg) {
            setPhase(1, cfg.lodgeTicks + 4);
            LivingEntity t = target;
            if (t == null || !t.isAlive() || t.distanceTo(user) > cfg.thrustReach) {
                // A miss: she recovers out of the lunge and sheathes.
                Anim.play(user, "");
                sheatheAt = age + 8;
                return;
            }
            Vec3 f = MiwaCombat.toward(user, t);
            pin(t, f);
            HitResult r = HakariCombat.hit(MiwaCombat.strike(user, ID, full ? cfg.impaleDamage : cfg.impaleShortDamage, false)
                    .guardDamage(full ? cfg.impaleGuardDamage : cfg.impaleShortGuardDamage)
                    .knockback(Knockback.HOLD).hitstun(cfg.lodgeTicks + 8).status(CombatStatus.GRABBED, cfg.lodgeTicks + 3)
                    .fx("miwa_bury", 1.3f).build(), t);
            if (!r.connected()) {
                Anim.play(user, "");
                sheatheAt = age + 8;
                return;
            }
            // (Both held there by the bite, for buryHitStop: MiwaCombat#bite.)
            Statuses.apply(user, CombatStatus.MELEE_ARMOR, cfg.lodgeTicks + 4);
            lodgedIn = t;
            lodgedUntil = age + cfg.lodgeTicks;
            kickAt = lodgedUntil + 3;
        }

        /** Keeps them on the end of the blade, just in front of her. */
        private void pin(LivingEntity t, Vec3 f) {
            Vec3 at = user.position().add(f.scale(1.35));
            Vec3 d = at.subtract(t.position());
            Motion.set(t, new Vec3(d.x * 0.6, Math.min(0, t.getDeltaMovement().y), d.z * 0.6));
        }

        /** The blade lodged in them: they stay pinned on the end of it while it grinds (a shudder every few ticks). */
        private void lodged() {
            LivingEntity t = lodgedIn;
            if (t == null || !t.isAlive()) return;
            Vec3 f = HakariCombat.flat(user);
            pin(t, f);
            if ((age - thrustAt) % 3 == 0) Fx.play(level, "miwa_lodge", t.getBoundingBox().getCenter(), f, 1f, user.getId());
        }

        /** Her foot on their chest: the blade ripped out of them as they are kicked off it. */
        private void kick(JJKConfig.Miwa cfg) {
            LivingEntity t = lodgedIn;
            lodgedIn = null;
            if (t == null || !t.isAlive() || t.distanceTo(user) > 3.8) return;
            Vec3 f = MiwaCombat.toward(user, t);
            Fx.play(level, "miwa_kick", t.getBoundingBox().getCenter(), f, full ? 1.5f : 1.2f, user.getId());
            // The blade comes out as the kick's bite lets go (its scale: ticks until then).
            Fx.play(level, "miwa_dislodge", t.getBoundingBox().getCenter(), f.scale(-1), cfg.kickBiteTicks, user.getId());
            if (full && MiwaCombat.finishable(t)) {
                HakariCombat.execute(user, t, KICK, "miwa_finisher");
                return;
            }
            double launch = full ? cfg.kickLaunch : cfg.kickShortLaunch;
            HakariCombat.hit(MiwaCombat.strike(user, KICK, cfg.kickDamage, false).tag(AttackTag.HEAVY)
                    .knockback(Knockback.set(f.scale(launch).add(0, 0.4, 0))).hitstun(26)
                    .status(CombatStatus.LAUNCHED, 22)
                    .fx("miwa_kick_hit", full ? 1.5f : 1.2f).noComboScaling().build(), t);
            kicked = t;
        }

        @Override
        public float movementMultiplier() {
            return 0f;
        }
    }
}
