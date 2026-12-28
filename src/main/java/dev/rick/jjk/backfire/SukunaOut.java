package dev.rick.jjk.backfire;

import dev.rick.jjk.core.ability.Ability;
import dev.rick.jjk.core.ability.AbilityContext;
import dev.rick.jjk.core.anim.Anim;
import dev.rick.jjk.core.combat.AttackTag;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.Knockback;
import dev.rick.jjk.core.combat.Targeting;
import dev.rick.jjk.core.fx.Fx;
import dev.rick.jjk.hakari.HakariCombat;
import dev.rick.jjk.util.Crater;
import dev.rick.jjk.util.Destruction;
import dev.rick.jjk.util.Motion;
import dev.rick.jjk.yuji.YujiCombat;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * Yuji's: Sukuna gets out, and for as long as he has the body nobody is safe round it (the Shibuya Incident is the measure). Great
 * cuts through everything first, one after another, for the fun of it; then his shrine, with no walls to it, and all that stands
 * within its reach goes to pieces from the inside out; then "Open", at what is left. Then something takes hold of him from inside.
 *
 * <p>Every block goes through {@link Destruction} and so comes back exactly as it was, whoever built it and whatever was in it. What
 * could not come back is left alone: he only kills players and monsters. Animals, villagers and pets come down softly and unhurt.
 */
final class SukunaOut extends Backfire.Broken {
    static final String SOURCE = "sukuna_out";
    /** What happens when: he has it; the first cut; the shrine; the last pieces; the flame; it is loose; it lands; Yuji; his knees. */
    static final int OUT = 10, LAUGH = 34, CUTS = 96, CUT_EVERY = 9, CUT_COUNT = 8, SHRINE = 176, SHRED = 206, OPEN = 330, AIM = 352, LOOSE = 376, LANDS = 384, BACK = 428, FREE = 476, END = 584;
    private final Vec3 look;
    private final int radius = Backfire.cfg().sukunaRadius;
    private final ArrayDeque<BlockPos> cuts = new ArrayDeque<>();
    /** The columns round him, the near ones mostly first. */
    private final List<BlockPos> columns = new ArrayList<>();
    private int column, down, low;
    private final BlockPos feet;
    private Vec3 at;

    SukunaOut(Ability ability, AbilityContext ctx) {
        super(ability, ctx);
        look = HakariCombat.flat(user);
        feet = user.blockPosition();
        at = user.position();
    }

    @Override
    int length() {
        return END;
    }

    @Override
    String after() {
        return "He's back in. What did he do?";
    }

    @Override
    void begin() {
        hold(FREE);
        Anim.play(user, "sukuna_faint");
        fx("sukuna_start", 1f);
        fx("bf_sukuna", user.position(), look, radius);
    }

    @Override
    void step() {
        still();
        if (age == OUT) {
            caster.enterAwakening();
            Anim.play(user, "sukuna_takeover");
            fx("sukuna_awaken", 50f);
            Fx.shake(level, at, 60, 1.0f, 20);
            Fx.flash(level, at, 48, 0x90A00010, 10);
        }
        if (age == LAUGH) Anim.play(user, "bf_sukuna_laugh");
        if (age >= CUTS && age < CUTS + CUT_EVERY * CUT_COUNT) {
            int n = (age - CUTS) / CUT_EVERY, t = (age - CUTS) % CUT_EVERY;
            if (t == 0) Anim.play(user, "dismantle_swing", 1.5f);
            if (t == 3) greatCut(n);
        }
        if (age == SHRINE) {
            Anim.play(user, "shrine_sign");
            fx("shrine_charge", 1f);
            fx("bf_shrine", at, look, LANDS - SHRINE);
        }
        if (age == SHRED - 6) Anim.play(user, "bf_sukuna_lord");
        if (age == SHRED) {
            sound("shrine_expand", 3f);
            Fx.shake(level, at, radius * 2, 1.4f, 24);
            Fx.flash(level, at, radius * 1.5f, 0xA0600008, 12);
            plan();
        }
        if (age >= SHRED && age < OPEN + 10) shred();
        if (age == OPEN) {
            Anim.play(user, "open_draw");
            sound("open_hands", 1.5f);
        }
        if (age == AIM) {
            Anim.play(user, "open_aim");
            sound("open_arrow", 2f);
        }
        if (age == LOOSE) {
            Anim.play(user, "open_release");
            fx("open_fire", user.getEyePosition().add(look), look, 1f);
        }
        if (age == LANDS) flame();
        if (age > LANDS && age < END && (age - LANDS) % 10 == 0) fx("bf_ruin", at, look, radius);
        if (age == BACK) {
            Anim.play(user, "bf_yuji_back");
            fx("bf_yuji", 1f);
        }
        if (age == FREE) {
            shut();
            fx("sukuna_end", 1f);
        }
        // (Budgeted by Destruction itself: what doesn't fit into a tick goes into the next.)
        if (Destruction.allowed(level)) while (!cuts.isEmpty() && !Destruction.budgetExhausted(level)) wreck(cuts.poll());
    }

    private boolean wreck(BlockPos p) {
        return !level.getBlockState(p).isAir() && Destruction.destroy(level, p, 60f, user, SOURCE);
    }

    // ---------------------------------------------------------------- the great cuts

    /** One straight through everything from his hand to the edge of it, up to the roofs and a trench in the ground. */
    private void greatCut(int n) {
        double a = (n % 2 == 0 ? 1 : -1) * (0.12 + 0.36 * n);
        Vec3 dir = look.yRot((float) a), side = new Vec3(-dir.z, 0, dir.x);
        // It leans: what stood in its way slides off itself.
        double lean = (n % 3 - 1) * 0.5;
        fx("bf_cut", user.position().add(0, 1.2, 0), dir.scale(radius), (float) lean);
        Fx.shake(level, at, radius * 1.5, 1.1f, 9);
        for (int d = 2; d <= radius; d++) for (int y = 16; y >= -2; y--) {
            Vec3 p = at.add(dir.scale(d)).add(side.scale(lean * y));
            if (y < 0 && y < -1 - (d % 3 == 0 ? 1 : 0)) continue;
            BlockPos b = BlockPos.containing(p.x, feet.getY() + y, p.z);
            cuts.add(b);
            if (d % 2 == 0) cuts.add(b.offset(Math.abs(dir.x) > 0.7 ? 0 : 1, 0, Math.abs(dir.x) > 0.7 ? 1 : 0));
        }
        for (LivingEntity t : around(radius)) {
            Vec3 to = t.position().subtract(at);
            double along = to.dot(dir);
            if (along < 0 || to.subtract(dir.scale(along)).horizontalDistance() > 1.8 + t.getBbWidth() / 2) continue;
            strike(t, Backfire.cfg().sukunaCutDamage, Knockback.set(dir.scale(0.9).add(0, 0.45, 0)), "dismantle_hit");
        }
    }

    // ---------------------------------------------------------------- the shrine

    private void plan() {
        for (int x = -radius; x <= radius; x++) for (int z = -radius; z <= radius; z++) {
            int d2 = x * x + z * z;
            // (He keeps the ground he stands on.)
            if (d2 <= radius * radius && d2 > 9) columns.add(feet.offset(x, 0, z));
        }
        java.util.Random r = new java.util.Random(feet.asLong());
        java.util.Map<BlockPos, Double> when = new java.util.HashMap<>();
        for (BlockPos p : columns) when.put(p, Math.sqrt(p.distSqr(feet)) / radius + r.nextDouble() * 0.45);
        columns.sort(java.util.Comparator.comparingDouble(when::get));
        down = 0;
    }

    /** How far down the ground is cut up there. */
    private int depth(BlockPos p) {
        // (In great ragged bites, and here and there right down.)
        double bite = Math.sin(p.getX() * 0.37 + p.getZ() * 0.11) + Math.sin(p.getZ() * 0.43 - p.getX() * 0.17) + Math.sin((p.getX() + p.getZ()) * 0.23);
        int rough = (int) ((p.asLong() * 0x9E3779B97F4A7C15L) >>> 62);
        return (int) Math.max(0, Math.round(1.1 + bite * 0.8)) + (rough == 0 ? 1 : 0);
    }

    /** From the top of each column to the ground and into it, the near ones first, as fast as it can be done. */
    private void shred() {
        int t = age - SHRED;
        // Never ahead of where the slashes have got to.
        int upTo = (int) Math.min(columns.size(), columns.size() * (t + 2L) / (OPEN - SHRED - 8));
        if (Destruction.allowed(level)) {
            Destruction.Scan scan = new Destruction.Scan(level);
            int looked = 0;
            while (column < upTo && !Destruction.budgetExhausted(level) && looked < 6000) {
                BlockPos c = columns.get(column);
                // (Where the land falls away, down to it there too.)
                int top = 34, ground = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, c.getX(), c.getZ()) - feet.getY();
                if (down == 0) low = Math.max(-24, Math.min(0, ground)) - depth(c);
                for (; down <= top - low; down++, looked++) {
                    BlockPos p = c.above(top - down);
                    var s = scan.state(p);
                    if (s == null || s.isAir()) continue;
                    if (Destruction.budgetExhausted(level)) break;
                    Destruction.destroy(level, p, 60f, user, SOURCE);
                }
                if (down <= top - low) break;
                down = 0;
                column++;
            }
        }
        if (t % 3 == 0) fx("bf_shred", at, look, radius * Mth.clamp((t + 12) / 90f, 0.25f, 1f));
        if (t % 12 == 0) {
            double reach = radius * Mth.clamp((t + 12) / 90.0, 0.25, 1);
            for (LivingEntity e : around(reach)) {
                fx("shrine_slash", e.getBoundingBox().getCenter(), Vec3.ZERO, 1f);
                strike(e, Backfire.cfg().sukunaShrineDamage, Knockback.NONE, "dismantle_hit");
            }
        }
        if (t % 20 == 0) Fx.shake(level, at, radius * 1.4, 0.7f, 20);
    }

    // ---------------------------------------------------------------- the flame

    private void flame() {
        double r = Backfire.cfg().sukunaFlameRadius;
        Vec3 to = at.add(look.scale(r + 5));
        // dir.z is the pillar's radius, the scale the blast's: as Open's own is drawn.
        fx("open_pillar", to, new Vec3(0, 1, r * 0.45), radius);
        fx("bf_flame", to, look, (float) r);
        Fx.shake(level, to, radius * 3, 2f, 40);
        Fx.flash(level, to, radius * 2.5f, 0xE0FFB060, 16);
        Crater.start(level, user, to, r, 60f, Backfire.cfg().sukunaFlameBlocks, "jjk:open");
        for (LivingEntity t : around(radius)) {
            double d = t.position().distanceTo(to);
            strike(t, (float) Mth.lerp(Mth.clamp(d / radius, 0, 1), Backfire.cfg().sukunaFlameDamage, 6), Knockback.radial(to, 1.4, 0.7), "open_hit");
            if (d < r * 1.5) t.igniteForSeconds(4);
        }
    }

    // ---------------------------------------------------------------- who

    /** Everybody he is out to kill within {@code reach} of where he stands. The rest are set down gently. */
    private List<LivingEntity> around(double reach) {
        List<LivingEntity> out = new ArrayList<>();
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(reach, 30, reach), e -> e != user && e.isAlive() && e.distanceToSqr(at) < reach * reach + 900)) {
            if (Math.hypot(e.getX() - at.x, e.getZ() - at.z) > reach) continue;
            if (e instanceof Player || e instanceof Enemy && !e.hasCustomName() || e instanceof dev.rick.jjk.entity.TrainingDummy) {
                if (Targeting.canTarget(user, e)) out.add(e);
            } else {
                e.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 300, 0, true, false));
                e.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 300, 4, true, false));
                e.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 300, 0, true, false));
            }
        }
        return out;
    }

    private void strike(LivingEntity t, float damage, Knockback k, String fx) {
        HakariCombat.hit(YujiCombat.slash(user, SOURCE, damage).tag(AttackTag.UNBLOCKABLE, AttackTag.AREA, AttackTag.ULTIMATE).origin(at)
                .noComboScaling().knockback(k).hitstun(8).fx(fx, 1f).build(), t);
    }
}
