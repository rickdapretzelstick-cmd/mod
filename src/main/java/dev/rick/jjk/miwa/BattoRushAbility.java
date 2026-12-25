package dev.rick.jjk.miwa;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.Ability;
import dev.rick.jjk.core.ability.AbilityContext;
import dev.rick.jjk.core.anim.Anim;
import dev.rick.jjk.core.combat.AttackTag;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.Knockback;
import dev.rick.jjk.hakari.HakariCombat;
import dev.rick.jjk.util.Aim;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 4 in Batto Circle · Batto Rush, the stance spent on one committed attack. Five phases:
 * <ol>
 *   <li>Preparation ({@code rushPrep} ticks): she sinks deep in the circle, the hilt turned out: a held, readable pose.</li>
 *   <li>Burst: she accelerates at them (her body travels: an afterimage trails her), never a teleport.</li>
 *   <li>Three cuts at {@code rushCutTicks}, each from a different side: she passes them on one side, cuts across from
 *       the other, and comes round behind; her feet carry her round a target that moves (each tick's goal is measured
 *       from where they are now). Each cut strikes each target once.</li>
 *   <li>The finisher at {@code rushFinisherTick}: planted on their far side, a wide horizontal cut through them, with
 *       the hit-stop.</li>
 *   <li>The reaction: she lowers the blade and slides it home; only as it clicks ({@code rushDelay} ticks later) do the
 *       cuts open on them all at once, the delayed damage and the big knockback.</li>
 * </ol>
 * If the first cut doesn't connect (dodged, blocked, parried) the rush breaks off into its recovery. The camera, the
 * impact frame and the delayed reaction are keyed to cuts the server resolved as hits, never to the press. Pressing it
 * ends Batto Circle (its cooldown starts).
 */
final class BattoRushAbility {
    static final String ID = "batto_rush";
    static final String FINAL = "batto_rush_final";
    static final String REACTION = "batto_rush_reaction";

    /** Where each cut and the finisher is drawn from, as an angle round the target from the side she started on. */
    private static final double[] ANGLES = {65, -110, 145, 180};

    private BattoRushAbility() {}

    static Ability create() {
        return new MiwaSkill(ID, c -> c.rushCooldown, Instance::new) {
            /** It spends the stance: not while the ultimate is holding it. */
            @Override
            public String checkActivation(dev.rick.jjk.core.ability.AbilityContext ctx) {
                return MiwaState.of(ctx.user()).absolute ? "locked" : super.checkActivation(ctx);
            }
        };
    }

    static final class Instance extends MiwaMove {
        @Nullable private LivingEntity target;
        /** From the target toward where she started (the orbit's zero). */
        private Vec3 back = Vec3.ZERO;
        private int cuts;
        private int endAt = -1;
        /** Who the finisher connected with (the delayed reaction lands on them). */
        private final List<LivingEntity> finished = new ArrayList<>();
        private boolean reacted;

        Instance(Ability ability, AbilityContext ctx) {
            super(ability, ctx);
            target = Aim.target(ctx.user(), MiwaCombat.cfg().rushRange, 16, ctx.targetHint());
        }

        @Override
        public void start() {
            JJKConfig.Miwa cfg = MiwaCombat.cfg();
            if (target != null) face(target);
            // The stance is spent on the rush.
            BattoCircleAbility.end(caster, "rush");
            Anim.play(user, "miwa_rush_prep");
            setPhase(0, cfg.rushEndTicks);
            fx("miwa_rush_prep", user.position().add(0, 0.9, 0), facing(), cfg.rushPrep);
        }

        @Override
        public void tick() {
            JJKConfig.Miwa cfg = MiwaCombat.cfg();
            int[] at = cfg.rushCutTicks;
            if (endAt >= 0) {
                if (!reacted && age == cfg.rushFinisherTick + cfg.rushDelay && !finished.isEmpty()) react(cfg);
                plant();
                if (age >= endAt) finish();
                return;
            }
            if (age < cfg.rushPrep) {
                plant();
                if (valid(target)) face(target);
                return;
            }
            if (age == cfg.rushPrep) {
                setPhase(1, cfg.rushFinisherTick - cfg.rushPrep);
                MiwaCombat.drawKatana(user);
                back = valid(target) ? MiwaCombat.toward(target, user) : facing().scale(-1);
                Anim.play(user, "miwa_rush_1");
            }
            // The burst and the passes: each tick, toward this cut's point round where they are now.
            int next = cuts < 3 ? at[cuts] : cfg.rushFinisherTick;
            Vec3 goal = goal(cuts);
            Vec3 d = goal.subtract(user.position());
            double len = Math.sqrt(d.x * d.x + d.z * d.z);
            int left = Math.max(1, next - age);
            if (len > 0.05) drive(d, Math.min(2.2, len / left));
            else plant();
            if (valid(target)) face(target);
            fx("miwa_rush_trail", user.position().add(0, 1.0, 0), d, (float) Math.min(2.2, len / left));
            if (cuts < 3 && age == next - 3 && cuts > 0) Anim.play(user, "miwa_rush_" + (cuts + 1));
            if (cuts == 3 && age == next - 3) Anim.play(user, "miwa_rush_finish");
            if (age == next) {
                if (cuts < 3) pass(cfg);
                else finisher(cfg);
            }
        }

        /** Cut {@code i}'s point: round the target from the side she started on (straight ahead if there's no target). */
        private Vec3 goal(int i) {
            if (!valid(target)) return user.position().add(facing().scale(1.5));
            double a = Math.toRadians(ANGLES[i]);
            Vec3 o = new Vec3(back.x * Math.cos(a) - back.z * Math.sin(a), 0, back.x * Math.sin(a) + back.z * Math.cos(a));
            return target.position().add(o.scale(i == 3 ? 1.9 : 1.5));
        }

        private void pass(JJKConfig.Miwa cfg) {
            nextCut();
            int i = cuts++;
            fx("miwa_rush_cut", user.position().add(0, 1.0, 0), facing(), i + 1);
            boolean before = landed;
            int hold = cfg.rushFinisherTick + cfg.rushDelay - age + 6;
            cut(sweep(2.9, 3.0), t -> MiwaCombat.strike(user, ID, cfg.rushCutDamage, false).guardDamage(8)
                    .knockback(Knockback.HOLD).hitstun(hold).fx("miwa_rush_hit", 1f));
            if (!before && landed) {
                LivingEntity t = firstConnected();
                if (t != null) {
                    target = t;
                    fx("miwa_rush_confirm", t.getBoundingBox().getCenter(), facing(), 0f);
                }
            }
            if (i == 0 && !landed) {
                // Broke off: the first cut found nothing that took it.
                Anim.play(user, "miwa_crosscut_recover");
                endAt = age + 16;
                reacted = true;
            }
        }

        private void finisher(JJKConfig.Miwa cfg) {
            nextCut();
            cuts = 4;
            setPhase(2, cfg.rushEndTicks - age);
            Vec3 f = facing();
            fx("miwa_rush_finish", user.position().add(0, 1.0, 0), f, 1f);
            cut(sweep(3.4, 3.6), t -> MiwaCombat.strike(user, FINAL, cfg.rushFinisherDamage, false).tag(AttackTag.HEAVY).guardDamage(24)
                    .knockback(Knockback.HOLD).hitstun(cfg.rushDelay + 8).fx("miwa_rush_finish_hit", 1.4f).noComboScaling());
            for (LivingEntity t : connectedWith) {
                if (t.isAlive() && t.distanceTo(user) < 5) finished.add(t);
            }
            if (!finished.isEmpty()) fx("miwa_rush_confirm", finished.get(0).getBoundingBox().getCenter(), f, 1f);
            endAt = cfg.rushEndTicks;
        }

        /** The noto clicks, and the cuts open on them. */
        private void react(JJKConfig.Miwa cfg) {
            reacted = true;
            noto();
            for (LivingEntity t : finished) {
                if (!t.isAlive() || t.isRemoved() || t.level() != user.level()) continue;
                Vec3 away = MiwaCombat.toward(user, t);
                fx("miwa_rush_reaction", t.getBoundingBox().getCenter(), away, 1f);
                if (MiwaCombat.finishable(t)) {
                    HakariCombat.execute(user, t, REACTION, "miwa_finisher");
                    continue;
                }
                HakariCombat.hit(MiwaCombat.strike(user, REACTION, cfg.rushDelayedDamage, true).tag(AttackTag.HEAVY)
                        .knockback(Knockback.directional(away, 1.3, 0.45)).hitstun(20).status(CombatStatus.KNOCKDOWN, 30)
                        .fx("miwa_rush_reaction_hit", 1.5f).noComboScaling().build(), t);
            }
        }

        @Override
        public void end() {
            // Stunned after the finisher landed: the cuts were made, they still open (a dead swordswoman's don't).
            if (!reacted && !finished.isEmpty() && user.isAlive()) react(MiwaCombat.cfg());
        }

        @Override
        public float movementMultiplier() {
            return 0f;
        }
    }
}
