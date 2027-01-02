package dev.rick.jjk.disaster;

import dev.rick.jjk.bearer.Blows;
import dev.rick.jjk.core.fx.Fx;
import dev.rick.jjk.disaster.Hazard.Blow;
import dev.rick.jjk.disaster.Hazard.Kind;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The sea. To begin with he is something that was never finished: a small thing under a sheet, that has fish come out of it. Hurt that enough and it tells
 * you who it is ({@link Act#EVOLVE}). From then on he hangs over the floor as if it were deep water and goes about in it as a fish does, which is to say that
 * you don't see him do it; and there is always something more where that came from: a shoal that goes round him, and bites whoever it is sent after; a
 * thing as long as a street; walls of water; and himself, from above. That last is the one to wait for: he comes down where you were. If you aren't
 * there any more he is in the floor, on dry land, and heavy.
 */
public class Dagon extends Disaster {
    private static final Blow FISH = new Blow(3.2f, 0.35, 0.1, 0.6f, "dagon_fish"), SPOUT = new Blow(6.5f, 0.3, 1.1, 1.0f, "dagon_spout"), WAVE = new Blow(8, 1.6, 0.45, 1.2f, "dagon_wave"),
            WHIRL = new Blow(6, 0.9, 0.5, 1.0f, "dagon_whirl"), FIST = new Blow(11, 2.2, 0.5, 1.7f, "dagon_fist"), DIVE = new Blow(13, 1.8, 0.8, 1.8f, "dagon_dive"), SWARM = new Blow(4.5f, 0.5, 0.2, 0.9f, "dagon_swarm"),
            TIDE = new Blow(20, 3.0, 0.9, 2.2f, "dagon_tide"), SHOAL = new Blow(4, 0.35, 0.16, 0.6f, "dagon_swarm"), DEEP = new Blow(19, 1.7, 1.3, 2.1f, "dagon_serpent"),
            SLAP = new Blow(5, 1.0, 0.3, 0.9f, "dagon_fist"), SWIM = new Blow(6.5f, 0.6, 0.15, 1.0f, "dagon_fist"), SERPENT = new Blow(12, 1.9, 0.8, 1.6f, "dagon_serpent"), PILLAR = new Blow(3, 1.1, 0.2, 0.8f, "dagon_spout");
    private static final EntityDimensions SMALL = EntityDimensions.scalable(1.15f, 2.0f).withEyeHeight(1.6f);
    private int swarm;
    private float wet;

    public Dagon(EntityType<? extends Dagon> type, Level level) {
        super(type, level);
        refreshDimensions();
    }

    @Override
    public Element element() {
        return Element.WATER;
    }

    @Override
    protected DisasterDomain domain() {
        return DisasterDomain.SKANDHA;
    }

    @Override
    public double hover() {
        return form() == 0 ? 0.55 : 0.7;
    }

    @Override
    public EntityDimensions getDefaultDimensions(Pose pose) {
        // (He isn't much to look at, at first.)
        return form() == 0 ? SMALL : super.getDefaultDimensions(pose);
    }

    @Override
    protected void turns(ServerLevel level, int stage) {
        if (form() == 0) set(Act.EVOLVE);
        else super.turns(level, stage);
    }

    @Override
    protected float takes(ServerLevel level, DamageSource source, @Nullable Entity by, float amount) {
        // Off the ground he gives way; struck while he comes down, he comes down somewhere else.
        if (act() == Act.DIVE && did > 8 && amount >= 4) {
            Fx.play(level, "dis_burst_water", getBoundingBox().getCenter(), new Vec3(0, -1, 0), 2, -2);
            spends(95);
            return amount * 1.3f;
        }
        wet += amount;
        // (What goes round him gets in the way of it, and so does the water.)
        return amount * (act() == Act.PILLAR && did > 8 ? 0.35f : about() > 0 ? 0.7f : 0.95f);
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        wet = Math.max(0, wet - 0.12f);
        // Every one of them he has, from all round you.
        if (swarm > 0 && level.getNearestPlayer(this, SEES) instanceof LivingEntity who && who.isAlive() && act() != Act.DOWN && tickCount % 3 == 0) {
            swarm--;
            Vec3 from = who.position().add(Vec3.directionFromRotation(0, getRandom().nextFloat() * 360).scale(10)).add(0, 3 + 3 * getRandom().nextDouble(), 0), at = soon(who, 10).add(0, 0.9, 0);
            sets(level, Kind.FLY, from, at.subtract(from), 1.1, SWARM);
        }
    }

    @Override
    protected boolean greats(ServerLevel level, LivingEntity who, double far) {
        if (form() == 0) return false;
        int n = great++ % 3;
        set(n == 0 ? Act.TIDE : n == 1 ? Act.DEEP : Act.SHOAL, "great");
        return true;
    }

    /** The sea, from behind him, over him, and as far as there is anything. */
    private void tide(ServerLevel level, Vec3 way) {
        Vec3 from = position().subtract(way.scale(9)), g = Hazard.ground(level, from, 4, 10);
        if (g == from) g = Hazard.ground(level, position(), 0.5, 8);
        sets(level, Kind.TIDE, g, way.scale(44), 18, TIDE);
    }

    @Override
    void dwells(ServerLevel level, Hazard h, LivingEntity e) {
        strikes(level, e, SHOAL, flat(e.position().subtract(Hazard.roams(h.at, h.way, h.age - h.kind.wait))).yRot(1.2f), false);
    }

    @Override
    protected void plans(ServerLevel level, LivingEntity who, double far) {
        int s = stage();
        if (form() == 0) {
            if (far < 3.6) {
                String w = other("slap", "whirl", "back");
                if (w.equals("back")) backs(who, 8);
                else set(w.equals("slap") ? Act.SWAT : Act.STOMP, w);
                return;
            }
            if (far > 18) {
                glide(who.position().add(flat(position().subtract(who.position())).scale(8)));
                return;
            }
            String w = other("spew", "spew", "wave", "spout", "side");
            switch (w) {
                case "spew" -> set(Act.SPEW, w);
                case "wave" -> set(Act.PUSH, w);
                case "spout" -> set(Act.CAST, w);
                default -> {
                    lastWhat = w;
                    glide(who.position().add(flat(position().subtract(who.position())).yRot(getRandom().nextBoolean() ? 1 : -1).scale(7)));
                }
            }
            return;
        }
        if (wet > getMaxHealth() * 0.06f && !lastWhat.equals("dive") && !lastWhat.equals("pillar") && far < 14) {
            wet = 0;
            boolean up = getRandom().nextBoolean();
            set(up ? Act.DIVE : Act.PILLAR, up ? "dive" : "pillar");
            return;
        }
        if (far < 4) {
            String w = other("arm", "swim", "swim", "whirl", "pillar", "back");
            if (w.equals("back")) backs(who, 8);
            else set(switch (w) { case "arm" -> Act.SWAT; case "swim" -> Act.SWIM; case "whirl" -> Act.STOMP; default -> Act.PILLAR; }, w);
            return;
        }
        if (far > 21) {
            glide(who.position().add(flat(position().subtract(who.position())).scale(9)));
            return;
        }
        String w = other("shoal", "fish", "wave", "waves", "spouts", "dive", "serpent", "swim");
        if (w.equals("shoal") && about() > 0) w = "serpent";
        switch (w) {
            case "shoal" -> set(Act.SWARM, w);
            case "fish" -> set(Act.VOLLEY, w);
            case "wave", "waves" -> set(Act.PUSH, w);
            case "spouts" -> set(Act.SWEEP, w);
            case "dive" -> set(Act.DIVE, w);
            case "serpent" -> set(Act.SERPENT, w);
            default -> set(Act.SWIM, w);
        }
    }

    private double side;

    @Override
    protected void works(ServerLevel level, LivingEntity who, Act a) {
        super.works(level, who, a);
        if (a == Act.SWIM) for (int i = 0; i < 3; i++) if (did == a.beats[i] - 7) {
            // Each time from another side, and never from before you.
            if (i == 0) side = Math.atan2(getZ() - who.getZ(), getX() - who.getX());
            side += (i == 0 ? 0.9 : 2.1) * ((getId() + turn() & 1) == 0 ? 1 : -1);
            slips(level, who.position().add(Math.cos(side) * 2.3, 0, Math.sin(side) * 2.3));
        }
        if (a == Act.PILLAR && did > 10 && did < a.lands && did % 9 == 0) for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(3.2, 1.5, 3.2), e -> e != this && e.isAlive()))
            if (e.position().subtract(position()).horizontalDistance() < 3.3) strikes(level, e, PILLAR, flat(e.position().subtract(position())), false);
    }

    @Override
    protected void lands(ServerLevel level, LivingEntity who, int n) {
        switch (act()) {
            case SWARM -> calls(level, 6 + 2 * stage(), 1.1, FISH);
            case SPEW -> {
                // Up out of him, and over.
                Vec3 from = position().add(0, getBbHeight() * 0.78, 0).add(facing().scale(0.9));
                for (int i = 0; i < 2; i++) {
                    Vec3 at = soon(who, 9).add(getRandom().nextGaussian() * 1.1, 0.9, getRandom().nextGaussian() * 1.1);
                    sets(level, Kind.FLY, from, at.subtract(from), 1.1, FISH);
                }
            }
            case SWIM -> swings(level, 3.3, 0.2, n == 2 ? FIST : SWIM);
            case SERPENT -> {
                Vec3 d = flat(soon(who, 12).subtract(position())), at = Hazard.ground(level, position().subtract(d.scale(2)), 2, 8);
                double far = Math.max(18, soon(who, 12).subtract(at).horizontalDistance() * 2);
                sets(level, Kind.SERPENT, at, d.scale(far), 1.0, SERPENT);
                if (stage() > 2) later(16, () -> sets(level, Kind.SERPENT, at.add(d.yRot(1.4f).scale(5)), flat(who.position().subtract(at.add(d.yRot(1.4f).scale(5)))).scale(22), 1.0, SERPENT));
            }
            case TIDE -> {
                Vec3 d = flat(who.position().subtract(position()));
                tide(level, d);
                // (And when he has nothing left to lose it doesn't come from one side only.)
                if (stage() > 2) later(64, () -> tide(level, flat(who.position().subtract(position()))));
            }
            case SHOAL -> {
                Vec3 d = flat(who.position().subtract(position()));
                sets(level, Kind.STORM, position(), d.scale(Math.max(8, who.distanceTo(this))), 4.2, SHOAL);
            }
            case DEEP -> {
                Vec3 at = soon(who, 16), d = flat(who.position().subtract(position())).yRot((getRandom().nextFloat() - 0.5f) * 1.2f);
                sets(level, Kind.LEAP, at, d.scale(20), 2.3, DEEP);
                if (stage() > 2) later(62, () -> sets(level, Kind.LEAP, soon(who, 16), d.yRot(1.7f).scale(20), 2.3, DEEP));
            }
            case PILLAR -> {
                Vec3 g = Hazard.ground(level, position(), 0.5, 8);
                Fx.play(level, "dis_pillarfall_water", g, Vec3.ZERO, 1, getId());
                // (One of them your way.)
                Vec3 you = flat(who.position().subtract(position()));
                for (int i = 0; i < 5; i++) {
                    Vec3 o = you.yRot(i * Mth.TWO_PI / 5);
                    sets(level, Kind.WAVE, g.add(o.scale(1.8)), o.scale(13), 2.6, WAVE);
                }
            }
            case EVOLVE -> {
                form(1);
                wet = 0;
                Vec3 g = Hazard.ground(level, position(), 0.5, 8);
                Fx.play(level, "dis_evolve_water", position(), facing(), 1, getId());
                sets(level, Kind.RING, g, Vec3.ZERO, 13, WHIRL);
            }
            case VOLLEY -> {
                for (int i = 0; i < 1 + stage(); i++) throwsAt(level, soon(who, 9).add(getRandom().nextGaussian() * 0.8, 0.9 + getRandom().nextGaussian() * 0.2, getRandom().nextGaussian() * 0.8), n % 2 == 0, 1.1, FISH);
            }
            case PUSH -> {
                Vec3 f = facing(), g = Hazard.ground(level, position(), 0.5, 8);
                if (what.equals("waves")) {
                    // Two of them, with room between them.
                    Vec3 side = new Vec3(-f.z, 0, f.x);
                    for (int i = -1; i <= 1; i += 2) sets(level, Kind.WAVE, g.add(f.scale(1.5)).add(side.scale(i * 4.6)), f.scale(24), 3.4, WAVE);
                } else sets(level, Kind.WAVE, g.add(f.scale(1.5)), f.scale(22), 3.6, WAVE);
            }
            case CAST -> sets(level, Kind.COLUMN, soon(who, 13), Vec3.ZERO, 2.1, SPOUT);
            case SWEEP -> {
                for (int i = 0; i < 6; i++) sets(level, Kind.COLUMN, soon(who, 12).add(i == 0 ? Vec3.ZERO : Vec3.directionFromRotation(0, i * 72 + getRandom().nextFloat() * 20).scale(3.6)), Vec3.ZERO, 1.5, SPOUT);
            }
            case STOMP -> sets(level, Kind.RING, Hazard.ground(level, position(), 0.5, 8), Vec3.ZERO, 11, WHIRL);
            case SWAT -> swings(level, form() == 0 ? 2.7 : 3.5, 0.1, form() == 0 ? SLAP : FIST);
            case DIVE -> {
                Vec3 at = Hazard.ground(level, position(), 0.8, 8);
                Blows.ground(level, this, at, Vec3.ZERO, 1.9f);
                Fx.play(level, "dis_fell_water", at, Vec3.ZERO, 3.4f, -2);
                // Whoever was under that; or nobody, and there he is.
                boolean any = false;
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(3, 1.5, 3), e -> e != this && e.isAlive()))
                    if (e.position().subtract(at).horizontalDistance() < 3.1) any |= strikes(level, e, DIVE, flat(e.position().subtract(at)), true);
                if (any) set(Act.LAUGH, 34, "");
                else spends(75);
            }
            case RAISE -> swarm = 34;
            case RAGE -> {
                Fx.play(level, "dis_rage_water", position(), Vec3.ZERO, 1, getId());
                sets(level, Kind.RING, Hazard.ground(level, position(), 0.5, 8), Vec3.ZERO, 12, WHIRL);
            }
            default -> {}
        }
    }
}
