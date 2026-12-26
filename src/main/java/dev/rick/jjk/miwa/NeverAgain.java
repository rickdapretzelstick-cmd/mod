package dev.rick.jjk.miwa;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.Ability;
import dev.rick.jjk.core.ability.AbilityContext;
import dev.rick.jjk.core.ability.Casters;
import dev.rick.jjk.core.anim.Anim;
import dev.rick.jjk.core.combat.AttackTag;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.HitResult;
import dev.rick.jjk.core.combat.Knockback;
import dev.rick.jjk.core.combat.Statuses;
import dev.rick.jjk.core.hitbox.HitShape;
import dev.rick.jjk.core.hitbox.HitboxQuery;
import dev.rick.jjk.hakari.HakariCombat;
import dev.rick.jjk.util.Destruction;
import dev.rick.jjk.util.Motion;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The one swing. A click and a beat of warning ({@code neverWind}); then she is at the far end of the line with the sword
 * out, and everyone the line crossed stands where they stood ({@code neverStill} ticks) before the cut opens on all of them
 * at once. Only not being on the line, or i-frames as she crosses it, saves them. A guard toward her softens a hasty one;
 * one she waited for goes through it. Then she looks at the sword for the last time and slides it home for good (the price:
 * {@link AbsoluteBattoAbility#over}).
 */
public final class NeverAgain extends MiwaMove {
    static final String ID = "never_again";
    private static final double STEP = 0.5;

    private final float power;
    private Vec3 from = Vec3.ZERO, dir = new Vec3(0, 0, 1);
    private boolean swung, opened;
    /** Whom the line crossed, and how much of it gets through to them. */
    private final Map<LivingEntity, Float> crossed = new LinkedHashMap<>();

    NeverAgain(Ability ability, AbilityContext ctx, float power) {
        super(ability, ctx);
        this.power = power;
        MiwaState.of(ctx.user()).spending = true;
    }

    /** How far it goes for a wait of {@code power} (0..1). */
    public static double reach(float power) {
        JJKConfig.Miwa cfg = MiwaCombat.cfg();
        return Mth.lerp(power, cfg.neverReachMin, cfg.neverReach);
    }

    /** What it does to {@code t}: a share of a fighter's max health, or a flat blow to anything else. */
    static float damage(LivingEntity user, LivingEntity t, float power) {
        JJKConfig.Miwa cfg = MiwaCombat.cfg();
        boolean fighter = t instanceof Player || Casters.active(t) != null;
        return fighter ? dev.rick.jjk.core.combat.Duel.max(user, t) * Mth.lerp(power, cfg.neverShareMin, cfg.neverShare) : Mth.lerp(power, cfg.neverDamageMin, cfg.neverDamage);
    }

    /**
     * The line she would take: from where she stands, flat along {@code dir}, up steps and down slopes, until a wall, a drop
     * she can't come back up from, or {@code reach}. (The clients draw it on the ground from the same walk.)
     */
    public static List<Vec3> path(Level level, LivingEntity user, Vec3 dir, double reach) {
        List<Vec3> out = new ArrayList<>();
        Vec3 at = user.position();
        AABB box = user.getBoundingBox().deflate(0.02, 0, 0.02).move(at.scale(-1));
        out.add(at);
        int footed = 0;
        for (double d = STEP; d <= reach + 1e-6; d += STEP) {
            Vec3 next = null;
            Vec3 flat = at.add(dir.scale(STEP));
            for (double up = 0; up <= 1.01; up += 0.5) {
                if (level.noCollision(user, box.move(flat.add(0, up + 0.02, 0)))) {
                    next = flat.add(0, up, 0);
                    break;
                }
            }
            if (next == null) break;
            // Down to the ground, if there is any within three blocks.
            boolean ground = false;
            Vec3 low = next;
            for (double down = 0; down <= 3; down += 0.125) {
                if (!level.noCollision(user, box.move(next.add(0, -down - 0.125, 0)))) {
                    low = next.add(0, -down, 0);
                    ground = true;
                    break;
                }
            }
            at = ground ? low : next;
            out.add(at);
            if (ground) footed = out.size() - 1;
        }
        while (out.size() > Math.max(1, footed + 1)) out.remove(out.size() - 1);
        return out;
    }

    @Override
    public void start() {
        from = user.position();
        dir = facing();
        Anim.play(user, "miwa_never");
        setPhase(0, MiwaCombat.cfg().neverWind + MiwaCombat.cfg().neverStill + MiwaCombat.cfg().neverLook);
        fx("miwa_never_wind", user.position().add(0, 0.9, 0), dir, power);
    }

    @Override
    public void tick() {
        JJKConfig.Miwa cfg = MiwaCombat.cfg();
        plant();
        if (age < cfg.neverWind) return;
        if (age == cfg.neverWind) swing(cfg);
        int open = cfg.neverWind + cfg.neverStill;
        if (age < open) {
            for (LivingEntity t : crossed.keySet()) hold(t);
            return;
        }
        if (age == open) open(cfg);
        if (age == open + 8) Anim.play(user, "miwa_never_look");
        if (age == open + 8 + LOOK_CLICK) noto();
        if (age >= open + cfg.neverLook) finish();
    }

    /** When in the look the sword is home (tools/gen_miwa_anims.py, miwa_never_look). */
    private static final int LOOK_CLICK = 20;

    private void swing(JJKConfig.Miwa cfg) {
        swung = true;
        from = user.position();
        List<Vec3> path = path(level, user, dir, reach(power));
        Vec3 end = path.get(path.size() - 1);
        boolean wall = path.size() * STEP < reach(power) - 0.1;
        List<Vec3> edge = new ArrayList<>(path);
        if (!wall) edge.add(end.add(dir.scale(1.5)));
        for (LivingEntity t : along(edge, cfg.neverHalfWidth)) {
            if (Combat.state(t).isEvading()) continue;
            crossed.put(t, softened(cfg, t));
        }
        MiwaCombat.drawKatana(user);
        // The black and the line first, on every screen it concerns: she is gone from one end and at the other behind it.
        fx("miwa_never_line", from.add(0, 1.1, 0), end.subtract(from), power);
        MiwaCombat.blink(user, end, user.getYRot());
        for (LivingEntity t : crossed.keySet()) {
            hold(t);
            fx("miwa_never_mark", t.getBoundingBox().getCenter(), dir, t.getId());
        }
        mow(path);
    }

    /** A guard turned toward where she came from lets a share of a hasty one through, and nothing of a full one is stopped. */
    private float softened(JJKConfig.Miwa cfg, LivingEntity t) {
        if (!Combat.isGuarding(t) || power >= cfg.neverBreak) return 1f;
        Vec3 look = t.getLookAngle().multiply(1, 0, 1), back = from.subtract(t.position()).multiply(1, 0, 1);
        return look.lengthSqr() > 1e-4 && back.lengthSqr() > 1e-4 && look.normalize().dot(back.normalize()) < -0.1 ? 1f : cfg.neverGuardShare;
    }

    private void hold(LivingEntity t) {
        if (!t.isAlive() || t.isRemoved()) return;
        Statuses.apply(t, CombatStatus.STOPPED, 3);
        Motion.set(t, Vec3.ZERO);
    }

    /** Everyone within {@code half} of the line. */
    private List<LivingEntity> along(List<Vec3> path, double half) {
        AABB box = new AABB(path.get(0), path.get(path.size() - 1));
        for (Vec3 p : path) box = box.minmax(new AABB(p, p));
        List<LivingEntity> out = new ArrayList<>();
        for (LivingEntity t : HitboxQuery.targets(user, HitShape.box(box.inflate(half + 1, 0, half + 1).expandTowards(0, 3, 0).expandTowards(0, -1.5, 0)), 0, false)) {
            if (t == user || !MiwaCombat.canTarget(user, t)) continue;
            double r = half + t.getBbWidth() / 2;
            for (Vec3 p : path) {
                double dx = t.getX() - p.x, dz = t.getZ() - p.z;
                if (dx * dx + dz * dz > r * r || t.getY() > p.y + 2.8 || t.getY() + t.getBbHeight() < p.y - 1) continue;
                out.add(t);
                break;
            }
        }
        return out;
    }

    /** The cut opens. */
    private void open(JJKConfig.Miwa cfg) {
        opened = true;
        Vec3 side = dir.cross(new Vec3(0, 1, 0));
        for (var e : crossed.entrySet()) {
            LivingEntity t = e.getKey();
            Statuses.remove(t, CombatStatus.STOPPED);
            if (!valid(t)) continue;
            boolean full = e.getValue() >= 1f;
            float dmg = damage(user, t, power) * e.getValue();
            var b = MiwaCombat.strike(user, ID, dmg, true).tag(AttackTag.HEAVY, AttackTag.OTG).origin(from.add(0, 1.2, 0)).noComboScaling()
                    .knockback(Knockback.set(dir.scale(full ? 0.35 : 0.2).add(0, full ? 0.22 : 0.05, 0))).hitstun(full ? 30 : 12).fx("miwa_never_hit", 1f + 0.8f * power);
            HitResult r = HakariCombat.hit(b.build(), t);
            if (!r.connected()) continue;
            landed = true;
            connectedWith.add(t);
            if (!t.isAlive()) {
                Motion.set(t, Vec3.ZERO);
                fx("miwa_split", t.position(), side, t.getId());
            }
            else if (full) Statuses.apply(t, CombatStatus.KNOCKDOWN, cfg.neverKnockdown);
        }
        fx("miwa_never_open", user.position().add(0, 1.0, 0), from.subtract(user.position()), landed ? power : -1f);
    }

    /** Grass, flowers, vines and leaves along the line come off with it. */
    private void mow(List<Vec3> path) {
        if (!Destruction.allowed(level)) return;
        Vec3 side = dir.cross(new Vec3(0, 1, 0));
        java.util.Set<BlockPos> seen = new java.util.HashSet<>();
        for (Vec3 p : path) for (int s = -1; s <= 1; s++) for (int y = 0; y <= 2; y++) {
            BlockPos at = BlockPos.containing(p.add(side.scale(s)).add(0, y + 0.1, 0));
            if (!seen.add(at)) continue;
            BlockState st = level.getBlockState(at);
            if (st.isAir() || !st.getFluidState().isEmpty() || st.is(BlockTags.CROPS)) continue;
            if (st.is(BlockTags.LEAVES) || st.is(BlockTags.FLOWERS) || st.is(BlockTags.REPLACEABLE_BY_TREES)) Destruction.destroy(level, at, 0.5f, user, ID);
        }
    }

    @Override
    public void end() {
        if (!opened) for (LivingEntity t : crossed.keySet()) Statuses.remove(t, CombatStatus.STOPPED);
        AbsoluteBattoAbility.over(caster, swung);
    }

    @Override
    public float movementMultiplier() {
        return 0f;
    }
}
