package dev.rick.jjk.miwa;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.Ability;
import dev.rick.jjk.core.ability.AbilityContext;
import dev.rick.jjk.core.anim.Anim;
import dev.rick.jjk.core.combat.AttackTag;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.Knockback;
import dev.rick.jjk.core.combat.Statuses;
import dev.rick.jjk.hakari.HakariCombat;
import dev.rick.jjk.util.Aim;
import dev.rick.jjk.util.Motion;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.Set;

/**
 * 1 in Batto Circle · Perfect Draw. A still beat in the stance (nothing moves but her eyes), then one short explosive
 * step and the fastest draw of her kit: a single horizontal cut. The slash appears after the movement, as a line hanging
 * where the blade went; a beat later it snaps and the cut lands on whoever it crossed (they are held where they were cut
 * until then). Then she recovers, and the sword goes home.
 * <p>Pressed within {@code perfectWindow} ticks of someone crossing into the circle, it is the true Perfect Draw on them: more
 * damage, unblockable, a knockdown and a longer hit-stop. If that leaves them nearly dead she isn't done: they are held where
 * they stand, the point drops into the ground beside her, and she rips it up out of the earth through them (the finisher). The
 * draw ends the stance.
 */
final class PerfectDrawAbility {
    static final String ID = "perfect_draw";

    private PerfectDrawAbility() {}

    static Ability create() {
        return new MiwaSkill(ID, c -> c.perfectCooldown, Instance::new);
    }

    static final class Instance extends MiwaMove {
        @Nullable private LivingEntity target;
        private int drawAt, snapAt = -1, endAt = -1;
        /** Who the draw cut, and which of them it cut as the true Perfect Draw (for the snap). */
        private final Set<Integer> trueCut = new HashSet<>();
        /** Who had just crossed into the circle when she pressed it (the read is the press; the cut lands after the step). */
        private final Set<Integer> fresh = new HashSet<>();
        private boolean anyTrue;
        /** The finisher: whom, and when it rips out of the ground. */
        @Nullable private LivingEntity last;
        private int ripAt = -1;

        Instance(Ability ability, AbilityContext ctx) {
            super(ability, ctx);
            JJKConfig.Miwa cfg = MiwaCombat.cfg();
            target = Aim.target(ctx.user(), cfg.perfectReach + cfg.perfectLunge, 16, ctx.targetHint());
        }

        /** Whether the last draw was a true Perfect Draw on anyone (tests). */
        boolean wasTrue() {
            return anyTrue;
        }

        @Override
        public void start() {
            JJKConfig.Miwa cfg = MiwaCombat.cfg();
            if (target != null) face(target);
            MiwaState st = MiwaState.of(user);
            long now = level.getGameTime();
            if (st.batto) for (int id : st.inside) if (st.fresh(id, now, cfg.perfectWindow)) fresh.add(id);
            // Drawing leaves the stance: the circle doesn't come back after the cut.
            BattoCircleAbility.end(caster, "draw");
            drawAt = cfg.perfectStill + 2;
            Anim.play(user, "miwa_batto_perfect");
            setPhase(0, drawAt + cfg.perfectEndTicks);
            // The still beat: the ring tightens around her hand on the hilt (tells the room something is coming).
            fx("miwa_perfect_still", user.position().add(0, 0.9, 0), facing(), cfg.perfectStill);
        }

        @Override
        public void tick() {
            JJKConfig.Miwa cfg = MiwaCombat.cfg();
            if (age < cfg.perfectStill) {
                plant();
                if (valid(target)) face(target);
                return;
            }
            // The step: two ticks, explosive, covering the gap to just inside the cut's reach (never past them).
            if (age < drawAt) {
                double gap = valid(target) ? Math.max(0, target.distanceTo(user) - 2.0) : cfg.perfectLunge * 0.5;
                drive(valid(target) ? toward(target) : facing(), Math.min(gap, cfg.perfectLunge) * 0.5);
                if (age == cfg.perfectStill) fx("miwa_perfect_step", user.position().add(0, 0.1, 0), facing(), 1f);
                return;
            }
            if (age == drawAt) draw(cfg);
            plant();
            if (ripAt >= 0 && age == ripAt + 5) Anim.play(user, "miwa_abs_noto");
            if (snapAt >= 0 && age == snapAt) snap(cfg);
            if (ripAt >= 0 && age <= ripAt) {
                rip(cfg);
                return;
            }
            if (endAt >= 0 && age == endAt - 8) noto();
            if (endAt >= 0 && age >= endAt) finish();
        }

        private void draw(JJKConfig.Miwa cfg) {
            MiwaCombat.drawKatana(user);
            Vec3 f = facing();
            // The swing: the slash line hangs where the blade went (client: along the real blade path).
            fx("miwa_perfect", user.position().add(0, 1.0, 0), f, (float) cfg.perfectReach);
            cut(sweep(cfg.perfectReach, 3.4), t -> {
                boolean fresh = this.fresh.contains(t.getId());
                if (fresh) trueCut.add(t.getId());
                var b = MiwaCombat.strike(user, ID, fresh ? cfg.truePerfectDamage : cfg.perfectDamage, fresh)
                        .knockback(Knockback.HOLD).hitstun(cfg.perfectSnapDelay + (fresh ? 20 : 14)).guardDamage(fresh ? 0 : 16);
                return fresh ? b.tag(AttackTag.HEAVY).fx("miwa_perfect_hit", 1.4f).noComboScaling() : b.fx("miwa_draw_hit", 1.1f);
            });
            for (LivingEntity t : connectedWith) {
                if (trueCut.contains(t.getId())) anyTrue = true;
                // The cut line through each one it connected with (the snap comes along it).
                fx("miwa_line", t.getBoundingBox().getCenter(), MiwaCombat.toward(user, t).cross(new Vec3(0, 1, 0)), trueCut.contains(t.getId()) ? 1.4f : 1f);
            }
            if (landed) {
                // Hit-confirmed only: the camera's beat and the impact frame (client: MiwaCamera, MiwaFx).
                LivingEntity first = connectedWith.get(0);
                fx("miwa_perfect_confirm", first.getBoundingBox().getCenter(), f, anyTrue ? 1f : 0f);
                snapAt = age + cfg.perfectSnapDelay;
            }
            endAt = age + cfg.perfectEndTicks;
        }

        /** The line snaps: the cut's knockback lands (and the true draw's knockdown or finisher). */
        private void snap(JJKConfig.Miwa cfg) {
            for (LivingEntity t : connectedWith) {
                if (!t.isAlive() || t.isRemoved()) continue;
                boolean fresh = trueCut.contains(t.getId());
                Vec3 away = MiwaCombat.toward(user, t);
                fx(fresh ? "miwa_perfect_snap" : "miwa_snap", t.getBoundingBox().getCenter(), away.cross(new Vec3(0, 1, 0)), fresh ? 1.4f : 1f);
                if (fresh && last == null && MiwaCombat.finishable(t)) {
                    last = t;
                    ripAt = age + cfg.perfectRipWind;
                    // (The rip, the beat it takes to go through, and the way home from there.)
                    endAt = ripAt + 22;
                    setPhase(2, endAt - age);
                    face(t);
                    Anim.play(user, "miwa_abs_heavy");
                    fx("miwa_rip", user.position().add(0, 1.0, 0), facing(), cfg.perfectRipWind);
                    continue;
                }
                Motion.set(t, away.scale(fresh ? 0.6 : 0.45).add(0, fresh ? 0.25 : 0.15, 0));
                if (fresh) Statuses.apply(t, CombatStatus.KNOCKDOWN, cfg.perfectKnockdown);
            }
        }

        /** They are held, the point is in the ground; then it isn't. */
        private void rip(JJKConfig.Miwa cfg) {
            if (!valid(last)) return;
            if (age < ripAt) {
                Statuses.apply(last, CombatStatus.STOPPED, 3);
                Motion.set(last, Vec3.ZERO);
                face(last);
                return;
            }
            Statuses.remove(last, CombatStatus.STOPPED);
            fx("miwa_rip_cut", user.position().add(0, 1.0, 0), facing(), (float) cfg.perfectReach);
            if (last.distanceTo(user) > cfg.perfectReach + 1.5) return;
            HakariCombat.execute(user, last, ID, "miwa_finisher");
            if (!last.isAlive()) {
                // (It comes apart where it stands.)
                Motion.set(last, Vec3.ZERO);
                fx("miwa_split", last.position(), facing().cross(new Vec3(0, -1, 0)), last.getId());
            }
        }

        @Override
        public void end() {
            if (last != null && age < ripAt) Statuses.remove(last, CombatStatus.STOPPED);
        }

        @Override
        public float movementMultiplier() {
            return 0f;
        }
    }

}
