package dev.rick.jjk.disaster;

import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.Statuses;
import dev.rick.jjk.core.combat.Targeting;
import dev.rick.jjk.core.fx.Fx;
import dev.rick.jjk.disaster.Hazard.Blow;
import dev.rick.jjk.disaster.Hazard.Kind;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The woods. It is in no hurry and it isn't angry with you. Nothing much gets through that hide, and it knows. Roots come for you along the ground, and it
 * comes on top of them ({@link Act#RIDE}); balls of wood hang in the air by you and are all points the next moment; and where you would like to rest there
 * are flowers, which is worse. Pressed, it shuts itself up in roots ({@link Act#WARD}): break that before it opens, or be somewhere else when it does.
 * What it can't stand is its boughs being touched, the two that grow where eyes would be: go for its face. Enough of that and one of them snaps
 * ({@link #gauge} is how near that is), and it is on its feet only just. At the last it takes the cloth off its left arm, and that is for one thing.
 */
public class Hanami extends Disaster {
    private static final Blow ROOT = new Blow(7, 0.5, 0.75, 1.0f, "hanami_root"), LASH = new Blow(7, 1.1, 0.4, 1.1f, "hanami_lash"), BUD = new Blow(3, 0.2, 0.05, 0.5f, "hanami_bud"),
            BALL = new Blow(7, 0.9, 0.35, 1.0f, "hanami_ball"), ARM = new Blow(11, 2.3, 0.5, 1.7f, "hanami_arm"), TREE = new Blow(22, 1.6, 1.0, 2f, "hanami_tree"), NONE = new Blow(0, 0, 0, 0, "hanami_field"),
            JAB = new Blow(5.5f, 0.35, 0.05, 0.8f, "hanami_arm"), RIDE = new Blow(14, 2.0, 0.9, 1.9f, "hanami_ride"), BURR = new Blow(7.5f, 1.0, 0.35, 1.0f, "hanami_ball"), CANNON = new Blow(10f, 0.9, 0.12, 0.9f, "hanami_cannon"), VINE = new Blow(12, 1.5, 0.7, 1.7f, "hanami_vine"), CRUSH = new Blow(24, 1.2, 1.1, 2f, "hanami_crush");
    /** When the last of that is out of its arm. */
    public static final int CANNONED = 90;
    private int boughs = 2;
    /** What it has had to put up with lately; and what its shell has. */
    private float worn, shell;

    public Hanami(EntityType<? extends Hanami> type, Level level) {
        super(type, level);
    }

    @Override
    public Element element() {
        return Element.WOOD;
    }

    @Override
    protected DisasterDomain domain() {
        return DisasterDomain.SEA_OF_LIGHT;
    }

    /** Whether somebody striking it from there means its face. */
    private boolean face(@Nullable Entity by) {
        if (!(by instanceof LivingEntity e)) return false;
        Vec3 eye = e.getEyePosition(), head = position().add(0, getBbHeight() * 0.90, 0), d = head.subtract(eye);
        // (From behind there is only the back of its head.)
        if (facing().dot(flat(d)) > 0.3) return false;
        Vec3 look = e.getLookAngle();
        double along = d.dot(look);
        return along > 0 && d.subtract(look.scale(along)).length() < 0.52;
    }

    @Override
    protected float takes(ServerLevel level, DamageSource source, @Nullable Entity by, float amount) {
        if (act() == Act.WARD && did > 8) {
            shell += amount;
            if (shell > getMaxHealth() * 0.055f) {
                Fx.play(level, "dis_wardbreak_wood", position().add(0, getBbHeight() * 0.5, 0), facing(), 1, getId());
                spends(85);
            }
            return amount * 0.12f;
        }
        worn += amount;
        if (!face(by)) return amount * 0.6f;
        amount *= 1.15f;
        if (act() == Act.DOWN || act() == Act.SPENT) return amount;
        gauge(gauge() + amount / (getMaxHealth() * 0.085f));
        if (gauge() >= 1) {
            gauge(0);
            boughs = Math.max(0, boughs - 1);
            Fx.play(level, "dis_snaps_wood", position().add(0, getBbHeight() * 0.95, 0), facing(), 1, getId());
            spends(105);
        }
        return amount;
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        worn = Math.max(0, worn - 0.10f);
    }

    @Override
    protected void plans(ServerLevel level, LivingEntity who, double far) {
        int s = stage();
        if (worn > getMaxHealth() * 0.075f && !lastWhat.equals("ward")) {
            worn = shell = 0;
            set(Act.WARD, "ward");
            return;
        }
        if (far < 4.2) {
            String w = s == 1 ? other("arm", "combo", "round", "back") : other("combo", "combo", "arm", "round", "back");
            if (w.equals("back")) backs(who, 8);
            else set(switch (w) { case "arm" -> Act.SWAT; case "combo" -> Act.COMBO; default -> Act.STOMP; }, w);
            return;
        }
        if (far > 21) {
            glide(who.position().add(flat(position().subtract(who.position())).scale(9)));
            return;
        }
        String[] of = s == 1 ? new String[] {"lash", "buds", "burrs", "ride", "near"} : new String[] {"lash", "lashes", "buds", "burrs", "balls", "field", "ride", "march", "near"};
        String w = other(of);
        switch (w) {
            case "lash", "field" -> set(Act.CAST, w);
            case "lashes" -> set(Act.PUSH, w);
            case "buds", "march" -> set(Act.VOLLEY, w);
            case "burrs", "balls" -> set(Act.SWEEP, w);
            case "ride" -> set(Act.RIDE, w);
            default -> {
                // (On a root, right up to you; and there it has both arms.)
                lastWhat = w;
                slips(level, who.position().add(flat(position().subtract(who.position())).scale(2.3)));
                set(Act.COMBO, w);
            }
        }
    }

    @Override
    protected void turns(ServerLevel level, int stage) {
        // It had better take you somewhat seriously: that is what the cloth comes off for.
        if (stage == 2 && form() == 0) {
            set(Act.UNVEIL);
            great = 3;
        } else super.turns(level, stage);
    }

    @Override
    protected boolean greats(ServerLevel level, LivingEntity who, double far) {
        int n = great++ % (form() > 0 ? 4 : 3);
        set(n == 0 ? Act.FOREST : n == 1 ? Act.CRUSH : n == 2 ? Act.RIDE : Act.CANNON, "great");
        return true;
    }

    /** One of them: from so far off to one side of somebody, and down on them. */
    private void vine(ServerLevel level, LivingEntity who, float round, double off, double thick, double ahead) {
        Vec3 to = Hazard.ground(level, soon(who, ahead), 3, 8), from = Hazard.ground(level, to.add(Vec3.directionFromRotation(0, round).scale(off)), 4, 8);
        sets(level, Kind.VINE, from, to.subtract(from), thick, VINE);
    }

    @Override
    protected void last(ServerLevel level, LivingEntity who, boolean first) {
        // (Hurt that much all at once it hasn't got round to it.)
        if (form() == 0) set(Act.UNVEIL);
        else set(Act.CANNON);
    }

    /** How far round it everything that is alive gives up its life to that arm; and how much of that it takes to fill it. */
    public static final int DRAWS = 13;
    private static final int PLENTY = 130;
    private float drawn = 1;

    /** How full the last one was. */
    public float drawn() {
        return drawn;
    }

    /** From none of it (on bare rock it has only itself) to all it can hold. */
    private float alive(ServerLevel level) {
        int n = 0;
        BlockPos at = blockPosition();
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-DRAWS, -3, -DRAWS), at.offset(DRAWS, 5, DRAWS))) {
            if (p.distToCenterSqr(getX(), p.getY() + 0.5, getZ()) > DRAWS * DRAWS) continue;
            var s = level.getBlockState(p);
            if (s.is(BlockTags.LEAVES) || s.is(BlockTags.SMALL_FLOWERS) || s.is(BlockTags.SAPLINGS) || s.is(Blocks.SHORT_GRASS) || s.is(Blocks.FERN) || s.is(Blocks.MOSS_CARPET)
                    || (s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.MOSS_BLOCK) || s.is(Blocks.PODZOL)) && !level.getBlockState(p.above()).isSolidRender()) if (++n >= PLENTY) return 1;
        }
        return n / (float) PLENTY;
    }

    /** Out of the flower on its shoulder, not out of its hand. */
    @Override
    public Vec3 palms(Vec3 at, Vec3 aim) {
        if (act() != Act.CANNON && act() != Act.PRESS) return super.palms(at, aim);
        Vec3 d = flat(aim);
        return at.add(0, getBbHeight() * 0.86, 0).add(d.scale(0.45)).add(d.z * 0.28, 0, -d.x * 0.28);
    }

    @Override
    protected void works(ServerLevel level, LivingEntity who, Act a) {
        super.works(level, who, a);
        if (a == Act.CANNON) {
            if (did == 2) drawn = alive(level);
            float k = 0.6f + 0.5f * drawn;
            pours(level, who, a.lands, CANNONED, () -> new DisasterBeam(this, level, "hanami", 1.7, new Blow(CANNON.damage() * k, CANNON.push(), CANNON.up(), CANNON.weight(), CANNON.source())));
        }
        if (a == Act.RIDE && did == a.lands) runs = flat(who.position().subtract(position()));
        if (a == Act.RIDE && did > a.lands && did < a.ticks - 12) {
            // (It can turn that; not much.)
            Vec3 d = flat(who.position().subtract(position()));
            if (d.dot(runs) > 0.3) runs = flat(runs.add(d.scale(0.11)));
            setYRot((float) (Mth.atan2(-runs.x, runs.z) * Mth.RAD_TO_DEG));
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(3.1, 8, 3.1), e -> e != this && e.isAlive() && !ran.contains(e))) {
                if (e.getY() > getY() + 1) continue;
                ran.add(e);
                strikes(level, e, RIDE, flat(runs.add(flat(e.position().subtract(position())).scale(0.5))), false);
            }
        } else ran.clear();
    }

    private Vec3 runs = new Vec3(0, 0, 1);
    private final java.util.Set<Entity> ran = new java.util.HashSet<>();

    @Override
    protected Vec3 rides() {
        return runs.scale(0.82 * Math.min(1, (did - Act.RIDE.lands) / 4.0));
    }

    @Override
    protected double lifts(Act a) {
        return a == Act.RIDE && did > 6 && did < a.ticks - 28 ? 7 : 0;
    }

    @Override
    protected void lands(ServerLevel level, LivingEntity who, int n) {
        switch (act()) {
            case CAST -> {
                // Somewhere pleasant to stand; and then it is behind you.
                if (what.equals("field")) {
                    sets(level, Kind.FIELD, soon(who, 8), Vec3.ZERO, 5.5, NONE);
                    after = true;
                } else for (int i = 0; i < stage(); i++) sets(level, Kind.LINE, position().add(facing().scale(1.3)), flat(soon(who, 9).subtract(position())).yRot((i == 0 ? 0 : i == 1 ? 0.35f : -0.35f)).scale(20), 1.1, LASH);
            }
            case PUSH -> {
                for (int i = -2; i <= 2; i++) sets(level, Kind.LINE, position().add(facing().scale(1.3)), facing().yRot(i * 0.34f).scale(18), 1.0, LASH);
            }
            case VOLLEY -> {
                if (what.equals("march")) sets(level, Kind.COLUMN, soon(who, 15 + n), Vec3.ZERO, 1.5, ROOT);
                else for (int i = 0; i < (stage() > 1 ? 2 : 1); i++) throwsAt(level, soon(who, 8).add(getRandom().nextGaussian() * 0.5, 1, getRandom().nextGaussian() * 0.5), n % 2 == 0, 0.9, BUD);
            }
            case SWEEP -> {
                int k = 2 + stage();
                float turn = getRandom().nextFloat() * 360;
                for (int i = 0; i < k; i++) {
                    Vec3 o = Vec3.directionFromRotation(0, turn + i * 360f / k);
                    if (what.equals("balls")) {
                        throwsAt(level, soon(who, 14).add(o.scale(i == 0 ? 0 : 3.4)), i % 2 == 0, 2.1, BALL);
                        continue;
                    }
                    Runnable one = () -> sets(level, Kind.BURR, Hazard.ground(level, soon(who, 14), 2, 6).add(o.scale(2.4)).add(0, 1.7, 0), Vec3.ZERO, 2.7, BURR);
                    if (i == 0) one.run();
                    else later(9 * i, one);
                }
            }
            case STOMP -> {
                for (int r = 0; r < (stage() > 1 ? 2 : 1); r++) for (int i = 0; i < 7 + 3 * r; i++)
                    sets(level, Kind.COLUMN, position().add(Vec3.directionFromRotation(0, i * 360f / (7 + 3 * r)).scale(3.0 + 3.2 * r)), Vec3.ZERO, 1.25, ROOT);
            }
            case SWAT -> swings(level, 3.6, 0.1, ARM);
            case COMBO -> {
                boolean got = swings(level, 3.5, 0.2, n == 2 ? ARM : JAB);
                // (The last of them goes on through the ground.)
                if (n == 2) for (int i = 0; i < 3; i++) sets(level, Kind.COLUMN, position().add(facing().scale(3.2 + 2.3 * i)), Vec3.ZERO, 1.2, ROOT);
                if (got) Fx.play(level, "dis_thud_wood", position().add(facing().scale(1.8)).add(0, 1.5, 0), facing(), n == 2 ? 1.4f : 0.8f, getId());
            }
            case RIDE -> Fx.play(level, "dis_rage_wood", position(), Vec3.ZERO, 0.5f, getId());
            case WARD -> {
                Fx.play(level, "dis_wardopen_wood", position(), Vec3.ZERO, 1, getId());
                for (int r = 0; r < 2; r++) for (int i = 0; i < 8 + 4 * r; i++) sets(level, Kind.COLUMN, position().add(Vec3.directionFromRotation(0, i * 360f / (8 + 4 * r)).scale(3.0 + 3.2 * r)), Vec3.ZERO, 1.3, ROOT);
            }
            case UNVEIL -> {
                form(1);
                Fx.play(level, "dis_unveil_wood", position().add(0, getBbHeight() * 0.7, 0), facing(), 1, getId());
            }
            case FOREST -> {
                // Every time it moves its arms: some for you, and the rest because it can.
                float turn = getRandom().nextFloat() * 360;
                int k = 2 + stage();
                for (int i = 0; i < k; i++) vine(level, who, turn + i * 360f / k, 10 + 3 * getRandom().nextDouble(), i == 0 ? 1.25 : 0.95, 16);
                for (int i = 0; i < 2; i++) {
                    Vec3 o = position().add(Vec3.directionFromRotation(0, getRandom().nextFloat() * 360).scale(6 + 10 * getRandom().nextDouble()));
                    sets(level, Kind.VINE, o, Vec3.directionFromRotation(0, getRandom().nextFloat() * 360).scale(9 + 5 * getRandom().nextDouble()), 1.1, VINE);
                }
            }
            case CRUSH -> {
                sets(level, Kind.CAGE, soon(who, 12), Vec3.ZERO, 6.5, CRUSH);
                // (And should you have got out of it, which you will have on one side or the other:)
                if (stage() > 1) later(Kind.CAGE.wait + 2, () -> vine(level, who, getYRot(), 11, 1.2, 14));
            }
            case RAISE -> sets(level, Kind.FALL, soon(who, 30), Vec3.ZERO, 8, TREE);
            case RAGE -> {
                Fx.play(level, "dis_rage_wood", position(), Vec3.ZERO, 1, getId());
                for (int i = 0; i < 9; i++) sets(level, Kind.COLUMN, position().add(Vec3.directionFromRotation(0, i * 40).scale(3.2)), Vec3.ZERO, 1.25, ROOT);
            }
            default -> {}
        }
    }

    private boolean after;

    @Override
    public void set(Act a, int ticks, String what) {
        Act was = act();
        if (a == Act.SPENT || a == Act.DOWN) after = false;
        // (What the flowers were for.)
        if (after && a == Act.WATCH && level() instanceof ServerLevel level && watched() instanceof LivingEntity who) {
            after = false;
            slips(level, who.position().subtract(Vec3.directionFromRotation(0, who.getYRot()).scale(2.2)));
            super.set(Act.SWAT, Act.SWAT.ticks, "arm");
            return;
        }
        super.set(a, ticks, what);
        // It fires once, and then it has to do without for a while.
        if (was == Act.CANNON && a == Act.WATCH) spends(95);
    }

    /** Among flowers nobody feels much like fighting. */
    @Override
    void dwells(ServerLevel level, Hazard h, LivingEntity e) {
        if (!Targeting.canTarget(this, e)) return;
        e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 16, 2, false, false, false));
        Fx.play(level, "dis_calm_wood", e.getEyePosition(), Vec3.ZERO, 1, e.getId());
    }

    @Override
    protected boolean strikes(ServerLevel level, LivingEntity e, Blow b, Vec3 dir, boolean hand) {
        boolean went = super.strikes(level, e, b, dir, hand);
        if (went && b == BUD) {
            // (It has roots already. It likes cursed energy.)
            e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 50, 1, false, false, false));
            var c = dev.rick.jjk.core.ability.Casters.getOrNull(e);
            if (c != null) c.spend(Math.min(c.energy(), c.maxEnergy() * 0.06f));
            heal(getMaxHealth() * 0.004f);
        }
        return went;
    }
}
