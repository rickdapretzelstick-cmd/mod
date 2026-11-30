package dev.rick.jjk.miwa;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.Ability;
import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.ability.AbilityContext;
import dev.rick.jjk.core.ability.AbilityInstance;
import dev.rick.jjk.core.ability.AbilitySlot;
import dev.rick.jjk.core.ability.Casters;
import dev.rick.jjk.core.anim.Anim;
import dev.rick.jjk.core.combat.AttackTag;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.HitResult;
import dev.rick.jjk.core.combat.Knockback;
import dev.rick.jjk.core.combat.Statuses;
import dev.rick.jjk.core.fx.Fx;
import dev.rick.jjk.hakari.HakariCombat;
import dev.rick.jjk.util.Motion;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 2 · Simple Domain (hold): the hub of Miwa's kit. She drops into the iai stance, rooted, and a circle etched on the
 * ground grows around her while cursed energy drains. Nothing is automatic:
 * <ul>
 *   <li>Release: one draw cuts everyone inside (stronger the smaller the circle). Released right as someone entered it,
 *       the Perfect Draw: double, unblockable, a knockdown, reaching high above her.</li>
 *   <li>1, 3 or 4 while holding: a branch (Rising Draw or Scabbard Lure, Passing Cut, Piercing Flurry).</li>
 *   <li>R while holding: the parry window. A blow caught in it is negated and staggers its attacker (then 1, 3 or 4 is
 *       free); a thrown thing is cut out of the air and sent back. A parry that catches nothing only costs R.</li>
 * </ul>
 * The cooldown starts when the stance ends, however it ends.
 */
public final class SimpleDomainAbility extends Ability {
    public static final String ID = "simple_domain";

    public SimpleDomainAbility() {
        super(ID);
    }

    @Override
    public Kind kind() {
        return Kind.HOLD;
    }

    @Override
    public float cost(AbilityCaster caster) {
        return MiwaCombat.cfg().stanceCost;
    }

    @Override
    public int cooldown(AbilityCaster caster) {
        return MiwaCombat.cfg().stanceCooldown;
    }

    @Override
    public boolean cooldownOnEnd() {
        return true;
    }

    @Override
    public @Nullable AbilityInstance activate(AbilityContext ctx) {
        return new Instance(this, ctx);
    }

    /** Her stance, if she is holding it (and hasn't drawn yet). */
    @Nullable
    public static Instance stance(LivingEntity user) {
        AbilityCaster c = Casters.getOrNull(user);
        return c != null && c.cast() instanceof Instance i && !i.isFinished() && !i.done() ? i : null;
    }

    /** The parry window is open right now. */
    static boolean parrying(LivingEntity user) {
        Instance i = stance(user);
        return i != null && i.parryOpen();
    }

    /** The parry caught something. */
    static void parried(LivingEntity user, @Nullable Entity attacker, @Nullable Entity direct, boolean thrown) {
        Instance i = stance(user);
        if (i != null) i.parry(attacker, direct, thrown);
    }

    public static final class Instance extends AbilityInstance {
        private final int mode;
        /** Who stood inside last tick, and when each one came in (this cast's age). */
        private Set<Integer> inside = new HashSet<>();
        private final Map<Integer, Integer> enteredAt = new HashMap<>();
        private double radius;
        private int parryUntil = -1;
        private int endAt = -1;
        private boolean perfect;
        /** The draw's targets and damage, kept for the snap a beat later. */
        private List<LivingEntity> drawn = List.of();
        private float drawDamage;
        private int snapAt = -1;

        Instance(Ability ability, AbilityContext ctx) {
            super(ability, ctx);
            mode = ctx.caster().mode();
            radius = MiwaCombat.cfg().radiusMin;
        }

        /** She drew (or parried, or branched): nothing more comes from the stance. */
        boolean done() {
            return endAt >= 0;
        }

        public double radius() {
            return radius;
        }

        /** The last draw was a Perfect Draw (tests). */
        public boolean wasPerfect() {
            return perfect;
        }

        boolean parryOpen() {
            return parryUntil >= 0 && age <= parryUntil && endAt < 0;
        }

        @Override
        public void start() {
            JJKConfig.Miwa cfg = MiwaCombat.cfg();
            // Iai: the sword goes back in its sheath before the draw.
            MiwaCombat.sheathe(user);
            Anim.play(user, "miwa_stance");
            setPhase(0, cfg.stanceMaxTicks);
            Fx.play(level, "miwa_stance_start", user.position().add(0, 0.9, 0), HakariCombat.flat(user), (float) radius, user.getId());
            // Whoever already stands inside when she plants her feet didn't enter: they don't make a Perfect Draw.
            for (LivingEntity e : track(cfg)) inside.add(e.getId());
        }

        private List<LivingEntity> track(JJKConfig.Miwa cfg) {
            return MiwaCombat.inCircle(user, radius, cfg.drawHeight, cfg.perfectHeight);
        }

        @Override
        public void tick() {
            JJKConfig.Miwa cfg = MiwaCombat.cfg();
            if (endAt >= 0) {
                Motion.set(user, new Vec3(0, Math.min(0, user.getDeltaMovement().y), 0));
                if (snapAt >= 0 && age >= snapAt) snap(cfg);
                if (age >= endAt) finish();
                return;
            }
            // Rooted: her feet stay planted (falling still falls).
            Motion.set(user, new Vec3(0, Math.min(0, user.getDeltaMovement().y), 0));
            if (age > 1 && !caster.drain(cfg.stanceDrainPerSecond / 20f)) {
                draw(cfg);
                return;
            }
            radius = cfg.radiusMin + (cfg.radiusMax - cfg.radiusMin) * Math.min(1.0, age / (double) Math.max(1, cfg.growTicks));
            if (age % 2 == 0) Fx.play(level, "miwa_circle", user.position(), HakariCombat.flat(user), (float) radius, user.getId());
            Set<Integer> now = new HashSet<>();
            for (LivingEntity e : track(cfg)) {
                now.add(e.getId());
                if (!inside.contains(e.getId())) {
                    enteredAt.put(e.getId(), age);
                    // The circle answers whoever crosses it: a ripple where they came in, the ring lit for the timing.
                    Vec3 dir = MiwaCombat.toward(user, e);
                    Fx.play(level, "miwa_cross", user.position().add(dir.scale(radius)), dir, (float) radius, user.getId());
                }
            }
            inside = now;
            // A parry that caught nothing: R waits its short cooldown, and the stance carries on.
            if (parryUntil >= 0 && age > parryUntil) {
                parryUntil = -1;
                caster.startCooldown(AbilitySlot.SKILL_5, mode, cfg.parryWhiffCooldown);
                Anim.play(user, "miwa_stance");
                Fx.play(level, "miwa_parry_whiff", user.position().add(0, 1.1, 0), HakariCombat.flat(user), 1f, user.getId());
            }
            if (!held || age >= cfg.stanceMaxTicks) draw(cfg);
        }

        /** Someone came into the circle within the Perfect Draw's window. */
        private boolean freshEntry(JJKConfig.Miwa cfg) {
            for (Map.Entry<Integer, Integer> e : enteredAt.entrySet()) {
                if (inside.contains(e.getKey()) && age - e.getValue() <= cfg.perfectWindow) return true;
            }
            return false;
        }

        /** Release: the draw. */
        private void draw(JJKConfig.Miwa cfg) {
            perfect = freshEntry(cfg);
            double k = (radius - cfg.radiusMin) / Math.max(1e-3, cfg.radiusMax - cfg.radiusMin);
            drawDamage = (float) (cfg.drawDamageMax + (cfg.drawDamageMin - cfg.drawDamageMax) * k);
            if (perfect) drawDamage *= cfg.perfectMultiplier;
            drawn = MiwaCombat.inCircle(user, radius, cfg.drawHeight, perfect ? cfg.perfectHeight : cfg.drawHeight);
            MiwaCombat.drawKatana(user);
            Anim.play(user, perfect ? "miwa_perfect_draw" : "miwa_draw");
            setPhase(perfect ? 2 : 1, 14);
            Vec3 at = user.position().add(0, 1.0, 0);
            Fx.play(level, perfect ? "miwa_perfect" : "miwa_draw", at, HakariCombat.flat(user), (float) radius, user.getId());
            // The draw lays a cut line through everyone it crossed; the cut itself lands a beat later, on the snap.
            for (LivingEntity t : drawn) {
                Vec3 across = MiwaCombat.toward(user, t).cross(new Vec3(0, 1, 0));
                Fx.play(level, "miwa_line", t.getBoundingBox().getCenter(), across, perfect ? 1.4f : 1f, user.getId());
            }
            snapAt = age + (perfect ? cfg.perfectSnapDelay : cfg.drawSnapDelay);
            endAt = snapAt + 12;
        }

        /** The beat after the draw: every line it laid snaps, and the cut lands. */
        private void snap(JJKConfig.Miwa cfg) {
            snapAt = -1;
            for (LivingEntity t : drawn) {
                if (!t.isAlive()) continue;
                Vec3 away = MiwaCombat.toward(user, t);
                Fx.play(level, perfect ? "miwa_perfect_snap" : "miwa_snap", t.getBoundingBox().getCenter(), away.cross(new Vec3(0, 1, 0)),
                        perfect ? 1.4f : 1f, user.getId());
                var b = MiwaCombat.strike(user, ID, drawDamage, perfect).tag(AttackTag.AREA, AttackTag.OTG);
                if (perfect) {
                    if (MiwaCombat.finishable(t)) {
                        HakariCombat.execute(user, t, ID, "miwa_finisher");
                        continue;
                    }
                    b.knockback(Knockback.set(away.scale(0.6).add(0, 0.25, 0))).hitstun(20)
                            .status(CombatStatus.KNOCKDOWN, cfg.perfectKnockdown).fx("miwa_perfect_hit", 1.4f).noComboScaling();
                } else {
                    b.knockback(Knockback.set(away.scale(0.45).add(0, 0.15, 0))).hitstun(14).fx("miwa_draw_hit", 1f);
                }
                var r = HakariCombat.hit(b.build(), t);
                // The Perfect Draw's hit-stop: both of them caught in the cut for a moment.
                if (perfect && r.connected()) dev.rick.jjk.core.fx.BlackFlash.hold(level, user, t, cfg.perfectHitStop);
            }
        }

        /** R in the stance: the parry window opens (R must be ready). */
        boolean pressParry() {
            if (endAt >= 0 || parryUntil >= 0) return false;
            if (!caster.isReady(AbilitySlot.SKILL_5)) return false;
            parryUntil = age + MiwaCombat.cfg().parryTicks;
            Anim.play(user, "miwa_parry_ready");
            Fx.play(level, "miwa_parry_ready", user.position().add(0, 1.1, 0), HakariCombat.flat(user), 1f, user.getId());
            return true;
        }

        /** Something landed in the parry window. */
        void parry(@Nullable Entity attacker, @Nullable Entity direct, boolean thrown) {
            if (!parryOpen()) return;
            JJKConfig.Miwa cfg = MiwaCombat.cfg();
            parryUntil = -1;
            caster.startCooldown(AbilitySlot.SKILL_5, mode, cfg.parryCooldown);
            MiwaCombat.drawKatana(user);
            Anim.play(user, "miwa_parry");
            setPhase(3, 8);
            Vec3 at = user.position().add(0, 1.2, 0);
            if (thrown) {
                if (direct != null && !(direct instanceof LivingEntity)) MiwaCombat.reflect(user, direct, attacker);
                Fx.play(level, "miwa_reflect", direct != null ? direct.position() : at, HakariCombat.flat(user), 1f, user.getId());
            } else {
                Fx.play(level, "miwa_parry", at, HakariCombat.flat(user), 1f, user.getId());
                if (attacker instanceof LivingEntity a) {
                    Statuses.apply(a, CombatStatus.GUARD_BROKEN, cfg.parryStagger);
                    Motion.set(a, MiwaCombat.toward(user, a).scale(0.35).add(0, 0.1, 0));
                    MiwaState s = MiwaState.of(user);
                    s.freeUntil = level.getGameTime() + cfg.freeWindow;
                    s.freeTarget = a;
                }
            }
            Statuses.apply(user, CombatStatus.MELEE_ARMOR, 8);
            Statuses.apply(user, CombatStatus.BULLET_ARMOR, 8);
            endAt = age + 8;
        }

        /** Everyone inside right now (the branches' targets). */
        List<LivingEntity> insideNow() {
            JJKConfig.Miwa cfg = MiwaCombat.cfg();
            return MiwaCombat.inCircle(user, radius, cfg.drawHeight, cfg.perfectHeight);
        }

        @Override
        public float movementMultiplier() {
            return 0f;
        }

        @Override
        public void end() {
            Fx.play(level, "miwa_stance_end", user.position().add(0, 0.9, 0), HakariCombat.flat(user), 1f, user.getId());
        }
    }
}
