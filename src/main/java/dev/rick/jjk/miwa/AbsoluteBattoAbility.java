package dev.rick.jjk.miwa;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.Ability;
import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.ability.AbilityContext;
import dev.rick.jjk.core.ability.AbilityInstance;
import dev.rick.jjk.core.ability.AbilitySlot;
import dev.rick.jjk.core.anim.Anim;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.Statuses;
import dev.rick.jjk.core.domain.DomainInstance;
import dev.rick.jjk.core.domain.DomainManager;
import dev.rick.jjk.core.fx.Fx;
import dev.rick.jjk.hakari.HakariCombat;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * G · Never Again (docs/MIWA_ULTIMATE_PROMPT.md). Her binding vow: one swing, for everything the sword has after it. Spends
 * the whole Awakening meter; she is never awakened.
 * <ol>
 *   <li>The vow ({@code absEnterTicks}): the sword goes home and the world goes quiet.</li>
 *   <li>The wait (up to {@code absTicks}): she stands on the draw and can only turn. Nothing that comes at her lands
 *       ({@link AbsoluteDefense}); an ultimate is sent back ({@link AbsoluteDeflect}, {@link AbsoluteReturn}) and the wait
 *       goes on. The longer she waits, the farther and the harder the swing.</li>
 *   <li>The swing (G again, or when the wait is over): {@link NeverAgain}.</li>
 *   <li>Or R while she waits: her domain in place of the swing ({@link StillMoonAbility}).</li>
 *   <li>The price of the swing: her sword stays shut in its sheath for {@code neverSealTicks}.</li>
 * </ol>
 * A grab during the wait breaks the vow. The wait is not a domain: it starts no clash, though it wards one off like her circle.
 */
public final class AbsoluteBattoAbility extends Ability {
    public static final String ID = "absolute_batto";
    /** When in the vow the sword is home (tools/gen_miwa_anims.py, miwa_vow). */
    static final int VOW_CLICK = 20;

    public AbsoluteBattoAbility() {
        super(ID);
    }

    @Override
    public Kind kind() {
        return Kind.INSTANT;
    }

    @Override
    public float awakeningCost(AbilityCaster caster) {
        return MiwaState.of(caster.owner).absolute ? 0 : caster.maxAwakening();
    }

    @Override
    public boolean isTechnique() {
        return false;
    }

    /** (G while it is up is the swing: {@link MiwaCharacter#interceptInput}.) */
    @Override
    public @Nullable String checkActivation(AbilityContext ctx) {
        return MiwaState.of(ctx.user()).absolute ? "already_active" : null;
    }

    @Override
    public @Nullable AbilityInstance activate(AbilityContext ctx) {
        return new Enter(this, ctx);
    }

    /** The vow: it guards her from the first tick. */
    static final class Enter extends MiwaMove {
        Enter(Ability ability, AbilityContext ctx) {
            super(ability, ctx);
        }

        @Override
        public void start() {
            JJKConfig.Miwa cfg = MiwaCombat.cfg();
            MiwaState s = MiwaState.of(user);
            long now = level.getGameTime();
            if (!s.batto) s.battoSince = now;
            s.batto = true;
            s.absolute = true;
            s.spending = false;
            s.inside.clear();
            s.enteredAt.clear();
            s.parryUntil = -1;
            s.freeUntil = -1;
            s.sentBack = null;
            s.absSince = now + cfg.absEnterTicks;
            s.absUntil = s.absSince + cfg.absTicks;
            Statuses.apply(user, CombatStatus.BATTO, 20);
            Statuses.apply(user, CombatStatus.ABSOLUTE_BATTO, 20);
            // (The clip has the blade in her hand until it slides home.)
            MiwaCombat.drawKatana(user);
            Anim.play(user, "miwa_vow");
            setPhase(0, cfg.absEnterTicks);
            fx("miwa_abs_start", user.position().add(0, 0.9, 0), facing(), (float) cfg.absRadius);
            caster.markDirty();
        }

        @Override
        public void tick() {
            plant();
            if (age == VOW_CLICK) MiwaCombat.sheathe(user);
            if (age >= MiwaCombat.cfg().absEnterTicks) finish();
        }

        @Override
        public float movementMultiplier() {
            return 0f;
        }
    }

    // --- While it is up ---

    /** The live domain someone else has her in, if any (forming and clashing ones count: they will be). */
    @Nullable
    static DomainInstance domain(LivingEntity user) {
        if (!(user.level() instanceof ServerLevel level)) return null;
        DomainInstance best = null;
        for (DomainInstance d : DomainManager.at(level, user.getBoundingBox().getCenter())) {
            if (d.owner == user || !dev.rick.jjk.core.combat.Targeting.canTarget(d.owner, user)) continue;
            if (best == null || d.phase() == DomainInstance.Phase.ACTIVE) best = d;
        }
        return best;
    }

    /** Each tick ({@link BattoCircleAbility#tick}): what the wait is worth by now, and running out. */
    static void tick(AbilityCaster caster, ServerLevel level) {
        LivingEntity user = caster.owner;
        MiwaState s = MiwaState.of(user);
        JJKConfig.Miwa cfg = MiwaCombat.cfg();
        long now = level.getGameTime();
        Statuses.apply(user, CombatStatus.BATTO, 10);
        Statuses.apply(user, CombatStatus.ABSOLUTE_BATTO, 10);
        if (s.spending) {
            // Her hands are full: the wait stands still.
            s.absSince++;
            s.absUntil++;
            return;
        }
        if (now % 4 == 0 && now >= s.absSince) {
            Fx.play(level, "miwa_abs_state", user.position(), new Vec3(s.patience(now), NeverAgain.reach(s.patience(now)), 0), (float) cfg.absRadius, user.getId());
        }
        if (now >= s.absUntil && (caster.cast() == null || caster.cast().isFinished())) swing(caster);
    }

    /** G again, or the end of the wait: the one swing. */
    static boolean swing(AbilityCaster caster) {
        LivingEntity user = caster.owner;
        MiwaState s = MiwaState.of(user);
        if (!s.absolute || s.spending || !(user.level() instanceof ServerLevel level) || level.getGameTime() < s.absSince) return false;
        Ability a = caster.character() == null ? null : caster.character().ability(AbilitySlot.ULTIMATE, MiwaCharacter.BATTO);
        if (a == null) return false;
        caster.begin(new NeverAgain(a, new AbilityContext(caster, user, level, AbilitySlot.ULTIMATE, 0, 0, null), s.patience(level.getGameTime())));
        return true;
    }

    /** Her hands are free again: back to waiting. */
    static void resume(LivingEntity user) {
        MiwaState s = MiwaState.of(user);
        s.spending = false;
        if (s.absolute && user.isAlive() && user.level() instanceof ServerLevel level) {
            Fx.play(level, "miwa_abs_resume", user.position().add(0, 0.9, 0), HakariCombat.flat(user), (float) MiwaCombat.cfg().absRadius, user.getId());
        }
    }

    /** The ultimate is over, and the stance with it. If she swung, the sword stays home. */
    static void over(AbilityCaster caster, boolean swung) {
        LivingEntity user = caster.owner;
        MiwaState s = MiwaState.of(user);
        if (!s.absolute) return;
        clear(user);
        BattoCircleAbility.end(caster, "spent");
        if (swung && user.isAlive()) seal(caster);
    }

    /** Drops the ultimate's own state. */
    static void clear(LivingEntity user) {
        MiwaState s = MiwaState.of(user);
        s.absolute = false;
        s.spending = false;
        Statuses.remove(user, CombatStatus.ABSOLUTE_BATTO);
        if (user.level() instanceof ServerLevel level) {
            Fx.play(level, "miwa_abs_end", user.position().add(0, 0.1, 0), HakariCombat.flat(user), 1f, user.getId());
        }
    }

    // --- The price ---

    static final AbilitySlot[] SWORD = {AbilitySlot.SKILL_1, AbilitySlot.SKILL_2, AbilitySlot.SKILL_3, AbilitySlot.SKILL_4, AbilitySlot.SKILL_5};

    /** No sword: nothing but the sheath, her guard and her feet until it is over. */
    private static void seal(AbilityCaster caster) {
        seal(caster, MiwaCombat.cfg().neverSealTicks);
    }

    public static void seal(AbilityCaster caster, int ticks) {
        if (ticks <= 0) return;
        LivingEntity user = caster.owner;
        MiwaCombat.sheathe(user);
        MiwaState.of(user).sealedUntil = user.level().getGameTime() + ticks;
        Statuses.apply(user, CombatStatus.SWORD_SEALED, ticks);
        for (AbilitySlot slot : SWORD) caster.startCooldown(slot, MiwaCharacter.BASE, ticks);
        caster.markDirty();
    }

    /** Each tick (MiwaCharacter#tick): the sword is hers again. */
    static void tickSeal(AbilityCaster caster) {
        LivingEntity user = caster.owner;
        MiwaState s = MiwaState.of(user);
        if (s.sealedUntil < 0 || s.sealed(user.level().getGameTime())) return;
        s.sealedUntil = -1;
        Statuses.remove(user, CombatStatus.SWORD_SEALED);
        if (!(user.level() instanceof ServerLevel level) || !user.isAlive()) return;
        if (caster.cast() == null && !caster.melee.isCommitted() && !dev.rick.jjk.core.combat.Combat.actionsLocked(user)) Anim.play(user, "miwa_unseal");
        Fx.play(level, "miwa_unseal", user.position().add(0, 0.9, 0), HakariCombat.flat(user), 1f, user.getId());
    }

    static Set<Integer> ids(List<LivingEntity> es) {
        Set<Integer> out = new HashSet<>();
        for (LivingEntity e : es) out.add(e.getId());
        return out;
    }
}
