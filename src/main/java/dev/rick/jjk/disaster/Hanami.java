package dev.rick.jjk.disaster;

import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.Statuses;
import dev.rick.jjk.core.combat.Targeting;
import dev.rick.jjk.core.fx.Fx;
import dev.rick.jjk.disaster.Hazard.Blow;
import dev.rick.jjk.disaster.Hazard.Kind;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The woods. Nothing much gets through that hide, and it knows. Roots come for you along the ground, buds stick in you and drink, and where you
 * would like to rest there are flowers, which is worse. What it can't stand is its boughs being touched, the two that grow where eyes would be:
 * go for its face. Enough of that and one of them snaps ({@link #gauge} is how near that is), and it is on its feet only just.
 */
public class Hanami extends Disaster {
    private static final Blow ROOT = new Blow(7, 0.5, 0.75, 1.0f, "hanami_root"), LASH = new Blow(7, 1.1, 0.4, 1.1f, "hanami_lash"), BUD = new Blow(3, 0.2, 0.05, 0.5f, "hanami_bud"),
            BALL = new Blow(7, 0.9, 0.35, 1.0f, "hanami_ball"), ARM = new Blow(11, 2.3, 0.5, 1.7f, "hanami_arm"), TREE = new Blow(22, 1.6, 1.0, 2f, "hanami_tree"), NONE = new Blow(0, 0, 0, 0, "hanami_field");
    private int boughs = 2;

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
    protected void plans(ServerLevel level, LivingEntity who, double far) {
        int s = stage(), k = getRandom().nextInt(100);
        if (far < 4.2) {
            set(k < 60 ? Act.SWAT : Act.STOMP, k < 60 ? "" : "round");
            return;
        }
        if (far > 21) {
            glide(who.position().add(flat(position().subtract(who.position())).scale(9)));
            return;
        }
        String[] of = s == 1 ? new String[] {"lash", "buds", "balls", "near"} : new String[] {"lash", "lashes", "buds", "balls", "field", "round", "march", "near"};
        String w = of[getRandom().nextInt(of.length)];
        if (w.equals(lastWhat)) w = of[getRandom().nextInt(of.length)];
        switch (w) {
            case "lash" -> set(Act.CAST, w);
            case "lashes" -> set(Act.PUSH, w);
            case "buds", "march" -> set(Act.VOLLEY, w);
            case "balls" -> set(Act.SWEEP, w);
            case "field" -> set(Act.CAST, w);
            case "round" -> set(Act.STOMP, w);
            default -> {
                // (On a root, right up to you.)
                lastWhat = w;
                glide(who.position().add(flat(position().subtract(who.position())).scale(2.4)));
            }
        }
    }

    @Override
    protected void lands(ServerLevel level, LivingEntity who, int n) {
        switch (act()) {
            case CAST -> {
                if (what.equals("field")) {
                    // Somewhere pleasant to stand; and then its arm.
                    sets(level, Kind.FIELD, soon(who, 8), Vec3.ZERO, 5.5, NONE);
                    left = 8;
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
                for (int i = 0; i < 2 + stage(); i++) {
                    Vec3 at = soon(who, 14).add(Vec3.directionFromRotation(0, i * 360f / (2 + stage()) + getRandom().nextFloat() * 40).scale(i == 0 ? 0 : 3.4));
                    throwsAt(level, at, i % 2 == 0, 2.1, BALL);
                }
            }
            case STOMP -> {
                for (int r = 0; r < (stage() > 1 ? 2 : 1); r++) for (int i = 0; i < 7 + 3 * r; i++)
                    sets(level, Kind.COLUMN, position().add(Vec3.directionFromRotation(0, i * 360f / (7 + 3 * r)).scale(3.0 + 3.2 * r)), Vec3.ZERO, 1.25, ROOT);
            }
            case SWAT -> swings(level, 3.6, 0.1, ARM);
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
        // (What the flowers were for.)
        if (after && a == Act.WATCH) {
            after = false;
            super.set(Act.BEAM, Act.BEAM.ticks, "arm");
            return;
        }
        if (a == Act.SPENT || a == Act.DOWN) after = false;
        super.set(a, ticks, what);
    }

    @Override
    protected Blow beam() {
        return new Blow(3.2f, 0.6, 0.03, 0.5f, "hanami_beam");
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
