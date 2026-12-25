package dev.rick.jjk.miwa;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.Ability;
import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.ability.AbilityContext;
import dev.rick.jjk.core.ability.AbilityInstance;
import dev.rick.jjk.core.ability.AbilitySlot;
import dev.rick.jjk.core.anim.Anim;
import dev.rick.jjk.core.combat.AttackTag;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.Hit;
import dev.rick.jjk.core.combat.Knockback;
import dev.rick.jjk.core.combat.Statuses;
import dev.rick.jjk.core.domain.DomainInstance;
import dev.rick.jjk.core.domain.DomainManager;
import dev.rick.jjk.core.fx.Fx;
import dev.rick.jjk.hakari.HakariCombat;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * G · Absolute Batto Circle (docs/MIWA_ULTIMATE_PROMPT.md). Spends the whole Awakening meter; she is never awakened. For a
 * few seconds nothing that crosses the ring touches her ({@link AbsoluteDefense}), and everything she turns aside is a
 * cut kept back. The cuts are spent exactly once, by one of:
 * <ul>
 *   <li>the release (G again, or when it runs out: {@link AbsoluteRelease});</li>
 *   <li>Perfect Draw, locked on from afar ({@link AbsoluteDraw});</li>
 *   <li>an ultimate beam caught on her blade and turned ({@link AbsoluteDeflect});</li>
 *   <li>any other ultimate taken whole and sent back ({@link AbsoluteReturn}).</li>
 * </ul>
 * Inside an enemy domain its time is the domain's: the ring closes in as the domain runs out, and it is released just before
 * the domain closes. It is not a domain itself: it starts no clash.
 */
public final class AbsoluteBattoAbility extends Ability {
    public static final String ID = "absolute_batto";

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

    /** (G while it is up is the release: {@link MiwaCharacter#interceptInput}.) */
    @Override
    public @Nullable String checkActivation(AbilityContext ctx) {
        return MiwaState.of(ctx.user()).absolute ? "already_active" : null;
    }

    @Override
    public @Nullable AbilityInstance activate(AbilityContext ctx) {
        return new Enter(this, ctx);
    }

    /** The click that sets the ring: it holds from the first tick. */
    static final class Enter extends MiwaMove {
        Enter(Ability ability, AbilityContext ctx) {
            super(ability, ctx);
        }

        @Override
        public void start() {
            JJKConfig.Miwa cfg = MiwaCombat.cfg();
            MiwaState s = MiwaState.of(user);
            long now = level.getGameTime();
            MiwaCombat.sheathe(user);
            if (!s.batto) s.battoSince = now;
            s.batto = true;
            s.absolute = true;
            s.spending = false;
            s.cuts = 0;
            s.pressure = 0;
            s.drawnOn.clear();
            s.enteredAt.clear();
            s.parryUntil = -1;
            s.freeUntil = -1;
            s.sentBack = null;
            s.absUntil = now + cfg.absEnterTicks + cfg.absTicks;
            s.absSince = now + cfg.absEnterTicks;
            s.eyesShutUntil = -1;
            s.absDomain = -1;
            s.absRadius = cfg.absRadius;
            DomainInstance d = domain(user);
            if (d != null) enterDomain(s, d);
            // Whoever is already inside when it is set didn't cross it.
            s.inside = ids(MiwaCombat.inCircle(user, s.absRadius, cfg.circleBelow, cfg.circleAbove));
            Statuses.apply(user, CombatStatus.BATTO, 20);
            Statuses.apply(user, CombatStatus.ABSOLUTE_BATTO, 20);
            caster.resetSlot(AbilitySlot.SKILL_1, MiwaCharacter.BATTO);
            Anim.play(user, "miwa_abs_enter");
            setPhase(0, cfg.absEnterTicks);
            fx("miwa_abs_start", user.position().add(0, 0.9, 0), facing(), (float) s.absRadius);
            caster.markDirty();
        }

        @Override
        public void tick() {
            plant();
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

    private static void enterDomain(MiwaState s, DomainInstance d) {
        s.absDomain = d.id;
        s.absDomainTotal = Math.max(1, d.remaining());
    }

    /** One more cut kept back (never past the cap, never once they are being spent). */
    static void store(LivingEntity user) {
        MiwaState s = MiwaState.of(user);
        if (!s.absolute || s.spending || s.cuts >= MiwaCombat.cfg().absMaxCuts) return;
        s.cuts++;
        if (user.level() instanceof ServerLevel level) {
            Fx.play(level, "miwa_abs_store", user.position().add(0, 0.1, 0), new Vec3(s.cuts, MiwaCombat.cfg().absMaxCuts, 0), (float) s.absRadius, user.getId());
        }
    }

    /** Each tick ({@link BattoCircleAbility#tick}): the ring's size and time, the pressure, who crosses, and running out. */
    static void tick(AbilityCaster caster, ServerLevel level) {
        LivingEntity user = caster.owner;
        MiwaState s = MiwaState.of(user);
        JJKConfig.Miwa cfg = MiwaCombat.cfg();
        long now = level.getGameTime();
        Statuses.apply(user, CombatStatus.BATTO, 10);
        Statuses.apply(user, CombatStatus.ABSOLUTE_BATTO, 10);
        if (s.spending) return;
        // Every so often she closes her eyes and only listens: for that long she has lost sight of them.
        long up = now - s.absSince, open = cfg.absEyesEvery - cfg.absEyesShut;
        if (up >= open && (up - open) % cfg.absEyesEvery == 0 && cfg.absEyesShut > 0) {
            s.eyesShutUntil = now + cfg.absEyesShut;
            Fx.play(level, "miwa_abs_eyes", user.getEyePosition(), HakariCombat.flat(user), cfg.absEyesShut, user.getId());
        }
        DomainInstance d = domain(user);
        float left;
        boolean out;
        if (d != null) {
            if (s.absDomain != d.id) enterDomain(s, d);
            left = Mth.clamp(d.remaining() / (float) s.absDomainTotal, 0f, 1f);
            // Out in time to reach its owner before it closes.
            out = d.phase() == DomainInstance.Phase.ACTIVE && d.remaining() <= cfg.absReleasePrep + cfg.absDashTicks + 4;
            s.absRadius = Mth.lerp(left, cfg.absRadiusMin, cfg.absRadius);
            if (d.phase() == DomainInstance.Phase.ACTIVE && ++s.pressure >= cfg.absPressureTicks) {
                s.pressure = 0;
                store(user);
            }
        } else {
            s.absDomain = -1;
            left = Mth.clamp((s.absUntil - now) / (float) cfg.absTicks, 0f, 1f);
            out = now >= s.absUntil;
            s.absRadius = cfg.absRadius;
        }
        Set<Integer> nowInside = new HashSet<>();
        for (LivingEntity t : MiwaCombat.inCircle(user, s.absRadius, cfg.circleBelow, cfg.circleAbove)) {
            nowInside.add(t.getId());
            if (s.inside.contains(t.getId()) || now - s.drawnOn.getOrDefault(t.getId(), -10000L) < cfg.absAutoTicks) continue;
            s.drawnOn.put(t.getId(), now);
            drawOn(caster, level, t);
        }
        s.inside = nowInside;
        if (now % 4 == 0) {
            Fx.play(level, "miwa_abs_state", user.position(), new Vec3(s.cuts, s.absRadius, left), d != null ? 1f : 0f, user.getId());
        }
        // (A draw-cut already under way finishes first.)
        if (out && !(caster.cast() instanceof MiwaMove && now < s.absUntil + 40)) release(caster);
        else if (out && d != null) release(caster);
    }

    /** Someone crossed the ring: the blade is out, through them and home again before they know it. */
    private static void drawOn(AbilityCaster caster, ServerLevel level, LivingEntity t) {
        LivingEntity user = caster.owner;
        Vec3 dir = MiwaCombat.toward(user, t);
        Fx.play(level, "miwa_cross", user.position().add(dir.scale(MiwaState.of(user).absRadius)), dir, (float) MiwaState.of(user).absRadius, user.getId());
        if (caster.cast() == null) {
            HakariCombat.faceTowards(user, t.getBoundingBox().getCenter());
            Anim.play(user, "miwa_abs_cut");
        }
        Fx.play(level, "miwa_abs_cut", t.getBoundingBox().getCenter(), dir, 1f, user.getId());
        HakariCombat.hit(MiwaCombat.strike(user, "absolute_cut", MiwaCombat.cfg().absAutoDamage, false).hitstun(8)
                .knockback(Knockback.directional(dir, 0.35, 0.1)).fx("miwa_abs_cut_hit", 0.9f).build(), t);
        store(user);
    }

    /** G again, or time: the cuts go out at once. */
    static boolean release(AbilityCaster caster) {
        LivingEntity user = caster.owner;
        MiwaState s = MiwaState.of(user);
        if (!s.absolute || s.spending || !(user.level() instanceof ServerLevel level)) return false;
        Ability a = caster.character() == null ? null : caster.character().ability(AbilitySlot.ULTIMATE, MiwaCharacter.BATTO);
        if (a == null) return false;
        caster.begin(new AbsoluteRelease(a, new AbilityContext(caster, user, level, AbilitySlot.ULTIMATE, 0, 0, null)));
        return true;
    }

    // --- Spending the cuts ---

    /** A blow that spends the cuts: a base and so much for each, never more than a share of their max health. */
    static float damage(LivingEntity target, float base, int cuts) {
        JJKConfig.Miwa cfg = MiwaCombat.cfg();
        return Math.min(base + cuts * cfg.absCutDamage, target.getMaxHealth() * cfg.absCap);
    }

    static Hit.Builder blow(LivingEntity user, LivingEntity target, String id, float base, int cuts) {
        return MiwaCombat.strike(user, id, damage(target, base, cuts), false).tag(AttackTag.HEAVY, AttackTag.OTG).noComboScaling();
    }

    /**
     * The ultimate is over. Inside someone's domain her ordinary circle is still round her, at full time ({@code keep});
     * otherwise the stance ends with it.
     */
    static void over(AbilityCaster caster, boolean keep) {
        LivingEntity user = caster.owner;
        MiwaState s = MiwaState.of(user);
        if (!s.absolute) return;
        clear(user);
        if (!(user.level() instanceof ServerLevel level)) return;
        Fx.play(level, "miwa_abs_end", user.position().add(0, 0.1, 0), HakariCombat.flat(user), 1f, user.getId());
        if (keep && user.isAlive() && domain(user) != null) {
            JJKConfig.Miwa cfg = MiwaCombat.cfg();
            s.battoUntil = level.getGameTime() + cfg.battoMaxTicks;
            s.inside = ids(MiwaCombat.inCircle(user, cfg.battoRadius, cfg.circleBelow, cfg.circleAbove));
            s.enteredAt.clear();
            Fx.play(level, "miwa_batto_start", user.position().add(0, 0.9, 0), HakariCombat.flat(user), (float) cfg.battoRadius, user.getId());
            caster.markDirty();
        } else {
            BattoCircleAbility.end(caster, "spent");
        }
    }

    /** Drops the ultimate's own state (the cuts are lost). */
    static void clear(LivingEntity user) {
        MiwaState s = MiwaState.of(user);
        s.absolute = false;
        s.spending = false;
        s.cuts = 0;
        s.drawnOn.clear();
        Statuses.remove(user, CombatStatus.ABSOLUTE_BATTO);
    }

    static Set<Integer> ids(List<LivingEntity> es) {
        Set<Integer> out = new HashSet<>();
        for (LivingEntity e : es) out.add(e.getId());
        return out;
    }
}
