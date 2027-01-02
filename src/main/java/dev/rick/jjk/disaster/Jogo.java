package dev.rick.jjk.disaster;

import dev.rick.jjk.disaster.Hazard.Blow;
import dev.rick.jjk.disaster.Hazard.Kind;
import dev.rick.jjk.core.combat.Targeting;
import dev.rick.jjk.core.fx.Fx;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The volcano. He keeps his hands to himself and lets the ground burn you: insects out of his crater that hang about him screaming until it is their
 * turn, mouths that open in the floor and in the walls beside you, lava that stays where it ran. When he does come it is past you, too fast to see, and
 * his hand has been on your shoulder ({@link Act#TOUCH}): what that leaves on you goes off, unless he is made to think of something else first.
 * And he can't take being hit: every blow makes him hotter ({@link #gauge}), until it goes off, out of the top of his head and both his ears.
 * After that there is nothing in him for a while. So: get at him, make him lose his temper, be out of the way when he does, and go back in.
 */
public class Jogo extends Disaster {
    private static final Blow EMBER = new Blow(4.5f, 0.5, 0.2, 0.7f, "jogo_ember"), MOUTH = new Blow(7, 0.4, 0.9, 1.0f, "jogo_volcano"), LAVA = new Blow(6, 0.6, 0.35, 0.9f, "jogo_lava"),
            RUN = new Blow(7, 0.9, 0.4, 1.0f, "jogo_fire"), PALM = new Blow(9, 1.9, 0.5, 1.4f, "jogo_palm"), METEOR = new Blow(26, 2.2, 0.8, 2f, "jogo_meteor"),
            TOUCH = new Blow(11, 1.3, 0.55, 1.4f, "jogo_touch"), JET = new Blow(7, 1.3, 0.3, 1.0f, "jogo_volcano"), FLAME = new Blow(2.6f, 0.25, 0.03, 0.5f, "jogo_flame"), POOL = new Blow(1.6f, 0, 0, 0.3f, "jogo_lava"),
            PYRE = new Blow(5.4f, 0.55, 0.06, 0.6f, "jogo_pyre"), MOUNT = new Blow(13, 1.5, 1.25, 1.8f, "jogo_volcano"), SLOPE = new Blow(3, 0.9, 0.3, 0.6f, "jogo_lava"), BOMB = new Blow(8, 0.9, 0.5, 1.2f, "jogo_volcano");
    /** When the last of that fire is out of him. */
    public static final int PYRED = 130;
    /** How long it takes what his hand left to go off. */
    public static final int BRAND = 34;
    private int near, brand;
    @Nullable private LivingEntity branded;

    public Jogo(EntityType<? extends Jogo> type, Level level) {
        super(type, level);
    }

    @Override
    public Element element() {
        return Element.FIRE;
    }

    @Override
    protected DisasterDomain domain() {
        return DisasterDomain.COFFIN;
    }

    @Override
    protected float takes(ServerLevel level, DamageSource source, @Nullable Entity by, float amount) {
        // (That takes some attention, and now you have it.)
        if (branded != null && amount >= 3) {
            Fx.play(level, "dis_brandoff_fire", branded.getBoundingBox().getCenter(), Vec3.ZERO, 1, branded.getId());
            branded = null;
        }
        if (act() != Act.RAGE) gauge(gauge() + amount / (getMaxHealth() * 0.11f));
        return amount;
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (branded != null && --brand <= 0) {
            LivingEntity e = branded;
            branded = null;
            if (e.isAlive() && !down()) {
                Fx.play(level, "dis_burst_fire", e.getBoundingBox().getCenter(), new Vec3(0, 1, 0), 2.6f, -2);
                // (And whoever is standing by them has some of it.)
                for (LivingEntity o : level.getEntitiesOfClass(LivingEntity.class, e.getBoundingBox().inflate(1.5), o -> o != this && o.isAlive())) strikes(level, o, TOUCH, flat(o.position().subtract(position())), false);
            }
        }
        if (act().idle() && tickCount % 20 == 0) gauge(gauge() - 0.01f);
        // (As soon as what he is at is done with.)
        if (minds() && gauge() >= 1 && act() != Act.RAGE && act() != Act.SPENT && act() != Act.DOWN && act() != Act.RAISE && act() != Act.SIGN && (act().idle() || left < 8 || act() == Act.REEL)) does(Act.RAGE, "blows");
        if (act() == Act.RAGE && what.equals("blows") && left == 1) {
            gauge(0);
            spends(95);
        }
    }

    @Override
    protected boolean greats(ServerLevel level, LivingEntity who, double far) {
        int n = great++ % (stage() > 1 ? 3 : 2);
        // (From somewhere he can see you burn.)
        if (n == 0 && far < 9) slips(level, who.position().add(flat(position().subtract(who.position())).scale(13)));
        set(n == 0 ? Act.PYRE : n == 1 ? Act.ERUPT : Act.RAISE, "great");
        return true;
    }

    @Override
    void goesOn(ServerLevel level, Hazard h, int t) {
        Vec3 top = h.at.add(0, h.size * Hazard.MOUNT_HIGH * 0.9, 0);
        if (t > 6 && t < 136 && t % 7 == 0) {
            // One in three is for somebody.
            LivingEntity who = t % 21 == 0 && watched() instanceof LivingEntity e ? e : null;
            Vec3 to = who != null ? soon(who, 16) : h.at.add(Vec3.directionFromRotation(0, getRandom().nextFloat() * 360).scale(h.size + 1 + 9 * getRandom().nextDouble()));
            sets(level, Kind.BOMB, top, Hazard.ground(level, to, 4, 12).subtract(top), 2.2, BOMB);
        }
        if (t == 16 || t == 62 || t == 108) for (int i = 0; i < 5; i++) {
            Vec3 d = Vec3.directionFromRotation(0, t * 3 + i * 72);
            sets(level, Kind.LINE, h.at.add(d.scale(h.size * 0.7)), d.scale(13), 1.2, RUN);
        }
    }

    @Override
    protected double lifts(Act a) {
        // (For that he goes up, on what comes out of the soles of his boots.)
        return a == Act.RAISE ? 5.5 : 0;
    }

    @Override
    protected void plans(ServerLevel level, LivingEntity who, double far) {
        int s = stage(), k = getRandom().nextInt(100);
        if (far < 4) {
            // (He has no great love of being this near to anybody.)
            if (++near > 2 || k < 25) {
                near = 0;
                Vec3 away = flat(position().subtract(who.position())).yRot((getRandom().nextFloat() - 0.5f) * 2);
                glide(position().add(away.scale(9)));
                return;
            }
            String w = s == 1 ? other("palm", "palm", "ring") : other("palm", "flame", "touch", "ring");
            set(switch (w) { case "palm" -> Act.PALM; case "flame" -> Act.FLAME; case "touch" -> Act.TOUCH; default -> Act.STOMP; }, w);
            return;
        }
        near = 0;
        if (far > 20) {
            glide(who.position().add(flat(position().subtract(who.position())).scale(10)));
            return;
        }
        String[] of = s == 1 ? new String[] {"embers", "mouth", "jets", "touch", "side"} : new String[] {"embers", "mouths", "chase", "run", "ring", "jets", "touch", "flame", "side"};
        String w = other(of);
        // (Not while there are some out already.)
        if (w.equals("embers") && about() > 0) w = s == 1 ? "jets" : "touch";
        switch (w) {
            case "embers" -> set(Act.SWARM, w);
            case "mouth" -> set(Act.CAST, w);
            case "mouths" -> set(Act.SWEEP, w);
            case "jets" -> set(Act.JETS, w);
            case "touch" -> set(Act.TOUCH, w);
            case "chase" -> set(Act.VOLLEY, w);
            case "run" -> set(Act.PUSH, w);
            case "ring" -> set(Act.STOMP, w);
            case "flame" -> {
                // (From close by, or not at all.)
                slips(level, who.position().add(flat(position().subtract(who.position())).scale(5)));
                set(Act.FLAME, w);
            }
            default -> {
                Vec3 d = position().subtract(who.position()).multiply(1, 0, 1).yRot((getRandom().nextBoolean() ? 1 : -1) * 0.9f);
                lastWhat = w;
                glide(who.position().add(d.normalize().scale(8)));
            }
        }
    }

    private int turnsTo = 1;
    private float middle;

    @Override
    protected void works(ServerLevel level, LivingEntity who, Act a) {
        super.works(level, who, a);
        if (a == Act.PYRE) pours(level, who, a.lands, PYRED, () -> new DisasterBeam(this, level, "jogo", 2.0, PYRE));
        if (a != Act.FLAME) return;
        if (did == 1) turnsTo = getRandom().nextBoolean() ? 1 : -1;
        if (did < a.lands - 5) {
            Vec3 d = who.position().subtract(position());
            middle = (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG);
            aims(0, middle - turnsTo * FLAME_FROM, 180);
            return;
        }
        if (did < a.lands || did > FLAMED) return;
        aims(0, middle + turnsTo * FLAME_FROM * (2 * (did - a.lands) / (float) (FLAMED - a.lands) - 1), 180);
        if (did % 4 != 0) return;
        Vec3 from = position().add(0, getBbHeight() * 0.55, 0), aim = aim();
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(FLAME_FAR), e -> e != this && e.isAlive())) {
            Vec3 d = e.getBoundingBox().getCenter().subtract(from);
            double off = Math.toDegrees(Math.acos(Mth.clamp(flat(d).dot(aim), -1, 1))), wide = FLAME_WIDE + Math.toDegrees(e.getBbWidth() / 2 / Math.max(1, d.horizontalDistance()));
            if (d.horizontalDistance() > Math.min(FLAME_FAR, clear(from, flat(d)) + 0.5) || Math.abs(d.y) > 2.2 || off > wide) continue;
            strikes(level, e, FLAME, flat(d), false);
        }
    }

    @Override
    void dwells(ServerLevel level, Hazard h, LivingEntity e) {
        if (h.kind == Kind.MOUNT) strikes(level, e, SLOPE, flat(e.position().subtract(h.at)), false);
        else if (e.getY() - h.at.y < 0.6) strikes(level, e, POOL, flat(e.position().subtract(h.at)), false);
    }

    /** A mouth beside where they will be, facing them: in the wall there, if there is one. */
    private void jet(ServerLevel level, LivingEntity who, float round) {
        Vec3 at = Hazard.ground(level, soon(who, 12), 2, 6).add(0, 1.0, 0), out = Vec3.directionFromRotation(0, round);
        double far = Math.min(6, clear(at, out) - 0.1);
        sets(level, Kind.JET, at.add(out.scale(far)), out.scale(-far - 5), 0.8, JET);
    }

    @Override
    protected void lands(ServerLevel level, LivingEntity who, int n) {
        switch (act()) {
            case SWARM -> calls(level, 4 + 2 * stage(), 1.9, EMBER);
            case TOUCH -> {
                if (n == 0) {
                    // Past them, and he has his back to them already.
                    Vec3 on = flat(who.position().subtract(position()));
                    if (!slips(level, who.position().add(on.scale(1.9)))) slips(level, who.position().subtract(on.scale(1.7)));
                    setYRot((float) (Mth.atan2(-on.x, on.z) * Mth.RAD_TO_DEG));
                    return;
                }
                LivingEntity e = level.getNearestEntity(LivingEntity.class, net.minecraft.world.entity.ai.targeting.TargetingConditions.forNonCombat().ignoreLineOfSight().range(3.4), this, getX(), getY(), getZ(), getBoundingBox().inflate(3.4));
                if (who.distanceTo(this) < 3.4) e = who;
                if (e == null || !Targeting.canTarget(this, e)) return;
                branded = e;
                brand = BRAND;
                Fx.play(level, "dis_brand_fire", e.getBoundingBox().getCenter(), facing(), BRAND, e.getId());
            }
            case JETS -> {
                int k = 1 + stage();
                float a = getRandom().nextFloat() * 360;
                for (int i = 0; i < k; i++) {
                    float turn = a + i * 360f / k + 25 * (getRandom().nextFloat() - 0.5f);
                    if (i == 0) jet(level, who, turn);
                    else later(7 * i, () -> jet(level, who, turn));
                }
            }
            // One after the other, each where you were about to be.
            case VOLLEY -> sets(level, Kind.COLUMN, soon(who, 16 + 2 * n), Vec3.ZERO, 1.5, MOUTH);
            case CAST -> sets(level, Kind.COLUMN, soon(who, 12), Vec3.ZERO, 1.9, MOUTH);
            case SWEEP -> {
                // A row of them, across the way you are going.
                Vec3 d = flat(who.position().subtract(position())), side = new Vec3(-d.z, 0, d.x), at = soon(who, 14);
                for (int i = -2; i <= 2; i++) sets(level, Kind.COLUMN, at.add(side.scale(i * 2.9)).add(d.scale(Math.abs(i) * -0.8)), Vec3.ZERO, 1.35, MOUTH);
            }
            case PUSH -> {
                int k = stage() > 2 ? 2 : 1;
                for (int i = -k; i <= k; i++) {
                    Vec3 at = position().add(facing().scale(1.2)), way = facing().yRot(i * 0.42f).scale(19);
                    sets(level, Kind.LINE, at, way, 1.2, RUN);
                    // And where it ran it stays, here and there.
                    double q = 0.35 + 0.5 * getRandom().nextDouble();
                    later((int) (19 * q / Hazard.LINE_FAST), () -> sets(level, Kind.FIELD, at.add(way.scale(q)), Vec3.ZERO, 2.1, POOL));
                }
            }
            case STOMP -> {
                sets(level, Kind.RING, position(), Vec3.ZERO, 13, LAVA);
                if (stage() > 1) for (int i = 0; i < 5; i++) {
                    Vec3 o = Vec3.directionFromRotation(0, i * 72 + getRandom().nextFloat() * 30).scale(4.5 + 4 * getRandom().nextDouble());
                    sets(level, Kind.COLUMN, position().add(o), Vec3.ZERO, 1.3, MOUTH);
                }
            }
            case PALM -> {
                swings(level, 3.1, 0.35, PALM);
                Fx.play(level, "dis_palm_fire", position().add(facing().scale(1.3)).add(0, 1.3, 0), facing(), 1, getId());
            }
            case ERUPT -> sets(level, Kind.MOUNT, soon(who, 14), Vec3.ZERO, 9.5, MOUNT);
            case RAISE -> {
                Vec3 at = soon(who, 30);
                sets(level, Kind.FALL, at, Vec3.ZERO, 11, METEOR);
                // What is left of it goes everywhere; and where it came down it burns.
                later(Kind.FALL.wait + 1, () -> {
                    Vec3 g = Hazard.ground(level, at, 3, 8);
                    for (int i = 0; i < 9; i++) sets(level, Kind.BOMB, g.add(0, 1, 0), Hazard.ground(level, g.add(Vec3.directionFromRotation(0, i * 40).scale(9 + 7 * getRandom().nextDouble())), 4, 10).subtract(g.add(0, 1, 0)), 1.9, BOMB);
                    for (int i = 0; i < 3; i++) sets(level, Kind.FIELD, g.add(Vec3.directionFromRotation(0, i * 120).scale(3)), Vec3.ZERO, 3, POOL);
                });
            }
            case RAGE -> {
                Fx.play(level, "dis_rage_fire", position().add(0, getBbHeight(), 0), facing(), what.equals("blows") ? 1.6f : 1, getId());
                sets(level, Kind.RING, position(), Vec3.ZERO, 9, LAVA);
                if (!what.equals("blows")) return;
                // What goes up comes down.
                for (int i = 0; i < 10; i++) {
                    Vec3 o = Vec3.directionFromRotation(0, i * 36 + getRandom().nextFloat() * 20).scale(Mth.lerp(getRandom().nextDouble(), 2.5, 11));
                    sets(level, Kind.COLUMN, position().add(o), Vec3.ZERO, 1.4, MOUTH);
                }
            }
            default -> {}
        }
    }
}
