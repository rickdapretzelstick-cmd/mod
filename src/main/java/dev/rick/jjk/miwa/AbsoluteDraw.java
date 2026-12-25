package dev.rick.jjk.miwa;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.Ability;
import dev.rick.jjk.core.ability.AbilityContext;
import dev.rick.jjk.core.anim.Anim;
import dev.rick.jjk.core.combat.AttackTag;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.Knockback;
import dev.rick.jjk.core.combat.Statuses;
import dev.rick.jjk.util.Aim;
import dev.rick.jjk.util.Motion;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * 1 in Absolute Batto Circle · Perfect Draw, taken slowly. Whoever she is looking at when it is pressed is held where
 * they stand from then on (nothing they have gets them out of it): the light runs along her raised sword and her eyes
 * come up, the point drops to the ground, and she walks up to them dragging it. Then one heavy cut through any guard, and
 * every cut the circle earned after it, one by one. Only i-frames as it lands, or a wall between them, save them. It
 * spends every cut, landed or not.
 */
final class AbsoluteDraw extends AbsoluteSpend {
    static final String ID = "absolute_draw";
    /** How close she comes, how long the end of it is, and when into the glare she is brought nearer (her eyes fill the view). */
    private static final double STOP = 2.3;
    private static final int NEARER = 16, SETTLE = 13;
    @Nullable private final LivingEntity target;
    /** When (in ticks of the move) the point drops, the walk starts, the heavy cut is wound, it lands, and it is over. */
    private int dropAt, walkAt, heavyAt = -1, hitAt = -1, snapAt = -1;
    private float each;
    /** How far off she was when she started to walk. */
    private double from;

    AbsoluteDraw(Ability ability, AbilityContext ctx, @Nullable LivingEntity target) {
        super(ability, ctx, true);
        this.target = target;
    }

    /** Whom it would lock on to: whoever is under the crosshair (a little to either side counts), in sight and in range. */
    @Nullable
    static LivingEntity pick(AbilityContext ctx) {
        return Aim.target(ctx.user(), MiwaCombat.cfg().absDrawRange, 9, ctx.targetHint());
    }

    @Override
    public void start() {
        JJKConfig.Miwa cfg = MiwaCombat.cfg();
        if (target != null) face(target);
        dropAt = cfg.absGlareTicks;
        walkAt = dropAt + cfg.absDropTicks;
        Anim.play(user, "miwa_abs_glare");
        setPhase(0, walkAt + cfg.absWalkTicks + cfg.absHeavyWind);
        hold();
        // (The effects are told where they are: their own screen darkens too.)
        fx("miwa_abs_lock", center(), reachTo(), dropAt);
    }

    @Override
    public void tick() {
        JJKConfig.Miwa cfg = MiwaCombat.cfg();
        boolean there = valid(target);
        if (age >= 4 && (snapAt < 0 || age < snapAt + SETTLE)) MiwaCombat.drawKatana(user);
        if (there && (snapAt < 0 || age < snapAt)) hold();
        if (heavyAt < 0) {
            if (!there) {
                // Gone (dead, or out of this world): nothing left to walk to.
                plant();
                snapAt = heavyAt = hitAt = age;
                settle();
                return;
            }
            face(target);
            if (age < walkAt) {
                plant();
                if (age == Math.min(NEARER, dropAt - 1)) nearer(cfg.absWalkFrom);
                if (age == dropAt) {
                    Anim.play(user, "miwa_abs_drop");
                    fx("miwa_abs_drop", user.position().add(0, 0.1, 0), reachTo(), cfg.absDropTicks);
                }
                return;
            }
            if (age == walkAt) {
                from = target.position().subtract(user.position()).horizontalDistance();
                Anim.play(user, "miwa_abs_walk");
                fx("miwa_abs_walk", user.position().add(0, 0.1, 0), reachTo(), cfg.absWalkTicks);
            }
            if (!walk(cfg.absWalkSpeed) && age < walkAt + cfg.absWalkTicks) return;
            heavyAt = age;
            hitAt = age + cfg.absHeavyWind;
            // (Whatever kept her from getting there on foot, short of a wall.)
            arrive(target);
            plant();
            Anim.play(user, "miwa_abs_heavy");
            fx("miwa_abs_heavy", user.position().add(0, 1.0, 0), reachTo(), cfg.absHeavyWind);
            return;
        }
        plant();
        if (age < hitAt) {
            if (there) face(target);
            return;
        }
        if (age == hitAt) {
            strike(cfg, there);
            return;
        }
        if (snapAt < 0) {
            int n = age - hitAt - cfg.absCutWait;
            if (n >= 0 && n % cfg.absCutGap == 0 && n / cfg.absCutGap < cuts && landed && there) earned();
            if (!landed || !there || n >= (cuts - 1) * cfg.absCutGap) {
                snapAt = age + cfg.perfectSnapDelay;
                return;
            }
            return;
        }
        if (age == snapAt) snap(cfg);
        settle();
    }

    /** The sword home, and her out of it. */
    private void settle() {
        if (age == snapAt + 4) Anim.play(user, "miwa_abs_noto");
        if (age == snapAt + SETTLE) noto();
        if (age >= snapAt + SETTLE + 4) finish();
    }

    /** What the whole of it is worth: a fighter is left a sliver of a full bar, anything else takes it all. */
    static float damage(LivingEntity target, int cuts) {
        JJKConfig.Miwa cfg = MiwaCombat.cfg();
        float all = cfg.absDrawDamage + cuts * cfg.absCutDamage;
        boolean fighter = target instanceof net.minecraft.world.entity.player.Player || dev.rick.jjk.core.ability.Casters.active(target) != null;
        return fighter ? Math.min(all, target.getMaxHealth() * cfg.absDrawCap) : all;
    }

    private void strike(JJKConfig.Miwa cfg, boolean there) {
        if (there && target.distanceTo(user) <= 3.6 && clear(target)) {
            // The heavy cut its own share, each earned cut its part of the rest.
            float all = damage(target, cuts), heavy = Math.min(all, cfg.absDrawDamage);
            each = cuts == 0 ? 0 : (all - heavy) / cuts;
            cutOne(target, 4.0, t -> MiwaCombat.strike(user, ID, heavy, true).tag(AttackTag.HEAVY, AttackTag.OTG).noComboScaling()
                    .knockback(Knockback.HOLD).hitstun(20).fx("miwa_abs_heavy_hit", 1.6f));
        }
        fx("miwa_abs_heavy_cut", user.position().add(0, 1.0, 0), facing(), (float) cfg.perfectReach);
        if (landed) {
            fx("miwa_perfect_confirm", center(), facing(), 1f);
            fx("miwa_abs_land", center(), facing(), 1f);
        }
    }

    /** One of the cuts the circle earned. */
    private void earned() {
        if (each <= 0.01f) return;
        nextCut();
        cutOne(target, 4.0, t -> MiwaCombat.strike(user, ID, each, true).tag(AttackTag.OTG).noComboScaling()
                .knockback(Knockback.HOLD).hitstun(20).fx("miwa_abs_cut_hit", 0.7f));
    }

    private void snap(JJKConfig.Miwa cfg) {
        if (target != null) Statuses.remove(target, CombatStatus.STOPPED);
        if (!landed || target == null || !target.isAlive() || target.isRemoved()) return;
        Vec3 away = MiwaCombat.toward(user, target);
        fx("miwa_perfect_snap", center(), away.cross(new Vec3(0, 1, 0)), 1.6f);
        Motion.set(target, away.scale(0.7).add(0, 0.3, 0));
        Statuses.apply(target, CombatStatus.KNOCKDOWN, cfg.absKnockdown);
    }

    @Override
    public void end() {
        if (target != null && snapAt < 0) Statuses.remove(target, CombatStatus.STOPPED);
        super.end();
    }

    /** They stay exactly where they are (in the air, they come down first): from the moment they can be touched at all. */
    private void hold() {
        if (!valid(target) || Combat.state(target).isEvading()) return;
        Statuses.apply(target, CombatStatus.STOPPED, 4);
        Motion.set(target, new Vec3(0, target.onGround() ? 0 : -0.45, 0));
    }

    private Vec3 center() {
        return target == null ? user.position() : target.getBoundingBox().getCenter();
    }

    /** From her to them (a client effect reads its target from this). */
    private Vec3 reachTo() {
        return target == null ? facing() : target.position().subtract(user.position());
    }

    /** One slow step toward them. True once she stands in front of them. */
    private boolean walk(double speed) {
        Vec3 to = target.position().subtract(user.position());
        double gap = to.horizontalDistance() - STOP, left = from - STOP - (age - walkAt + 1) * speed;
        if (left <= 0 && gap <= 0.15) {
            plant();
            return true;
        }
        // (Held to the pace: a player's own client carries a push on a little, and lag eats some, so each step makes up the
        // difference with where she should be by now.)
        Vec3 dir = MiwaCombat.toward(user, target).scale(Math.clamp(gap - Math.max(0, left), 0, speed * 2));
        // (A step up is taken as one; down, she just comes down.)
        boolean step = user.horizontalCollision && user.onGround();
        Motion.set(user, dir.add(0, step ? 0.42 : Math.min(-0.08, user.getDeltaMovement().y), 0));
        return false;
    }

    /** From far off she is suddenly not: {@code from} blocks away, on the ground, in the open, on the line between them. */
    private void nearer(double from) {
        if (user.distanceTo(target) <= from + 0.5 || !clear(target)) return;
        Vec3 back = MiwaCombat.toward(target, user);
        for (double d = from; d >= STOP + 0.5; d -= 0.75) {
            Vec3 at = footing(target.position().add(back.scale(d)));
            if (at == null) continue;
            MiwaCombat.blink(user, at, user.getYRot());
            face(target);
            return;
        }
    }

    /** Somewhere she can stand within two blocks above or below {@code at}, with the way to them clear, or null. */
    @Nullable
    private Vec3 footing(Vec3 at) {
        AABB box = user.getBoundingBox().move(at.subtract(user.position()));
        for (int i = 0; i <= 8; i++) {
            // (Level with them first, then half a block up, half a block down, ...)
            double dy = (i + 1) / 2 * 0.5 * (i % 2 == 0 ? -1 : 1);
            AABB b = box.move(0, dy, 0);
            if (!level.noCollision(user, b.deflate(0.01)) || level.noCollision(user, b.move(0, -0.55, 0))) continue;
            Vec3 p = at.add(0, dy, 0);
            BlockPos head = BlockPos.containing(p.add(0, user.getEyeHeight(), 0));
            if (!level.getFluidState(head).isEmpty()) continue;
            Vec3 eye = p.add(0, user.getEyeHeight(), 0);
            if (level.clip(new net.minecraft.world.level.ClipContext(eye, target.getBoundingBox().getCenter(), net.minecraft.world.level.ClipContext.Block.COLLIDER,
                    net.minecraft.world.level.ClipContext.Fluid.NONE, user)).getType() == net.minecraft.world.phys.HitResult.Type.MISS) return p;
        }
        return null;
    }
}
