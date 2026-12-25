package dev.rick.jjk.miwa;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.Ability;
import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.ability.AbilityContext;
import dev.rick.jjk.core.ability.AbilityInstance;
import dev.rick.jjk.core.ability.AbilitySlot;
import dev.rick.jjk.core.ability.Casters;
import dev.rick.jjk.core.anim.Anim;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.Statuses;
import dev.rick.jjk.util.Motion;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

/**
 * R in Batto Circle · the parry. A short window ({@code parryTicks}) with the blade a finger out of the sheath: a blow
 * caught in it is negated and staggers whoever threw it, and for a moment 1, 3 or 4 is free against them (MiwaCharacter);
 * a thrown thing is cut out of the air and sent back. A window that catches nothing costs only R's short cooldown; a
 * catch, its long one. The stance stays up either way. (Defense: {@link MiwaDefenses.Parry}.)
 */
final class BattoParryAbility extends Ability {
    static final String ID = "batto_parry";

    BattoParryAbility() {
        super(ID);
    }

    @Override
    public Kind kind() {
        return Kind.INSTANT;
    }

    /** Set by the outcome (whiff or catch). */
    @Override
    public int cooldown(AbilityCaster caster) {
        return 0;
    }

    @Override
    public boolean isTechnique() {
        return false;
    }

    @Override
    public @Nullable String checkActivation(AbilityContext ctx) {
        MiwaState s = MiwaState.of(ctx.user());
        // In the ultimate everything is parried already.
        return !s.batto ? "no_stance" : s.absolute ? "locked" : null;
    }

    @Override
    public @Nullable AbilityInstance activate(AbilityContext ctx) {
        return new Instance(this, ctx);
    }

    /** The window is open right now. */
    static boolean open(LivingEntity user) {
        MiwaState s = MiwaState.of(user);
        return s.batto && user.level().getGameTime() < s.parryUntil;
    }

    /** Something landed in the window. */
    static void caught(LivingEntity user, @Nullable Entity attacker, @Nullable Entity direct, boolean thrown) {
        AbilityCaster c = Casters.getOrNull(user);
        if (c != null && c.cast() instanceof Instance i) i.caught(attacker, direct, thrown);
    }

    static final class Instance extends AbilityInstance {
        private int endAt = -1;

        Instance(Ability ability, AbilityContext ctx) {
            super(ability, ctx);
        }

        @Override
        public void start() {
            JJKConfig.Miwa cfg = MiwaCombat.cfg();
            MiwaState.of(user).parryUntil = level.getGameTime() + cfg.parryTicks;
            Anim.play(user, "miwa_parry_ready");
            setPhase(0, cfg.parryTicks + 6);
            dev.rick.jjk.core.fx.Fx.play(level, "miwa_parry_ready", user.position().add(0, 1.1, 0), dev.rick.jjk.hakari.HakariCombat.flat(user), 1f, user.getId());
        }

        @Override
        public void tick() {
            JJKConfig.Miwa cfg = MiwaCombat.cfg();
            Motion.set(user, new net.minecraft.world.phys.Vec3(0, Math.min(0, user.getDeltaMovement().y), 0));
            if (endAt >= 0) {
                if (age >= endAt) finish();
                return;
            }
            if (age >= cfg.parryTicks) {
                // Caught nothing: R waits its short cooldown; she settles back into the stance.
                MiwaState.of(user).parryUntil = -1;
                caster.startCooldown(AbilitySlot.SKILL_5, MiwaCharacter.BATTO, cfg.parryWhiffCooldown);
                // (Released: the stance the client draws from the status shows through again.)
                Anim.play(user, "");
                dev.rick.jjk.core.fx.Fx.play(level, "miwa_parry_whiff", user.position().add(0, 1.1, 0), dev.rick.jjk.hakari.HakariCombat.flat(user), 1f, user.getId());
                endAt = age + 4;
            }
        }

        void caught(@Nullable Entity attacker, @Nullable Entity direct, boolean thrown) {
            if (endAt >= 0) return;
            JJKConfig.Miwa cfg = MiwaCombat.cfg();
            MiwaState s = MiwaState.of(user);
            s.parryUntil = -1;
            caster.startCooldown(AbilitySlot.SKILL_5, MiwaCharacter.BATTO, cfg.parryCooldown);
            MiwaCombat.drawKatana(user);
            Anim.play(user, "miwa_parry");
            setPhase(1, 8);
            var at = user.position().add(0, 1.2, 0);
            var f = dev.rick.jjk.hakari.HakariCombat.flat(user);
            if (thrown) {
                if (direct != null && !(direct instanceof LivingEntity)) MiwaCombat.reflect(user, direct, attacker);
                dev.rick.jjk.core.fx.Fx.play(level, "miwa_reflect", direct != null ? direct.position() : at, f, 1f, user.getId());
            } else {
                dev.rick.jjk.core.fx.Fx.play(level, "miwa_parry", at, f, 1f, user.getId());
                if (attacker instanceof LivingEntity a) {
                    Statuses.apply(a, CombatStatus.GUARD_BROKEN, cfg.parryStagger);
                    Motion.set(a, MiwaCombat.toward(user, a).scale(0.35).add(0, 0.1, 0));
                    s.freeUntil = level.getGameTime() + cfg.freeWindow;
                    s.freeTarget = a;
                }
            }
            Statuses.apply(user, CombatStatus.MELEE_ARMOR, 8);
            Statuses.apply(user, CombatStatus.BULLET_ARMOR, 8);
            endAt = age + 8;
        }

        @Override
        public void end() {
            // Interrupted with the window open: it closes with the instance (never a parry without its answer).
            MiwaState.of(user).parryUntil = -1;
        }

        @Override
        public float movementMultiplier() {
            return 0f;
        }
    }
}
