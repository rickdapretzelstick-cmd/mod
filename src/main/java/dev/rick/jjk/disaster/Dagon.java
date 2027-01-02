package dev.rick.jjk.disaster;

import dev.rick.jjk.bearer.Blows;
import dev.rick.jjk.core.fx.Fx;
import dev.rick.jjk.disaster.Hazard.Blow;
import dev.rick.jjk.disaster.Hazard.Kind;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The sea. He hangs over the floor as if it were deep water, and there is always something more where that came from: fish with teeth, by
 * the dozen; walls of water; and himself, from above. That last is the one to wait for: he comes down where you were. If you aren't there any more
 * he is in the floor, on dry land, and heavy.
 */
public class Dagon extends Disaster {
    private static final Blow FISH = new Blow(3.2f, 0.35, 0.1, 0.6f, "dagon_fish"), SPOUT = new Blow(6.5f, 0.3, 1.1, 1.0f, "dagon_spout"), WAVE = new Blow(8, 1.6, 0.45, 1.2f, "dagon_wave"),
            WHIRL = new Blow(6, 0.9, 0.5, 1.0f, "dagon_whirl"), FIST = new Blow(11, 2.2, 0.5, 1.7f, "dagon_fist"), DIVE = new Blow(13, 1.8, 0.8, 1.8f, "dagon_dive"), SWARM = new Blow(4.5f, 0.5, 0.2, 0.9f, "dagon_swarm");
    private int swarm;
    private float wet;

    public Dagon(EntityType<? extends Dagon> type, Level level) {
        super(type, level);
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
        return 0.7;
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
        return amount * 0.9f;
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
    protected void plans(ServerLevel level, LivingEntity who, double far) {
        int s = stage(), k = getRandom().nextInt(100);
        if (wet > getMaxHealth() * 0.06f && !lastWhat.equals("dive") && far < 14) {
            wet = 0;
            set(Act.DIVE, "dive");
            return;
        }
        if (far < 4) {
            set(k < 55 ? Act.SWAT : k < 80 ? Act.STOMP : Act.DIVE, k < 55 ? "" : k < 80 ? "whirl" : "dive");
            return;
        }
        if (far > 21) {
            glide(who.position().add(flat(position().subtract(who.position())).scale(9)));
            return;
        }
        String[] of = s == 1 ? new String[] {"fish", "wave", "spout", "dive", "near"} : new String[] {"fish", "wave", "waves", "spouts", "dive", "torrent", "near"};
        String w = of[getRandom().nextInt(of.length)];
        if (w.equals(lastWhat)) w = of[getRandom().nextInt(of.length)];
        switch (w) {
            case "fish" -> set(Act.VOLLEY, w);
            case "wave", "waves" -> set(Act.PUSH, w);
            case "spout" -> set(Act.CAST, w);
            case "spouts" -> set(Act.SWEEP, w);
            case "dive" -> set(Act.DIVE, w);
            case "torrent" -> set(Act.BEAM, w);
            default -> {
                lastWhat = w;
                glide(who.position().add(flat(position().subtract(who.position())).scale(2.6)));
            }
        }
    }

    @Override
    protected void lands(ServerLevel level, LivingEntity who, int n) {
        switch (act()) {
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
            case SWAT -> swings(level, 3.5, 0.1, FIST);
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

    @Override
    protected Blow beam() {
        return new Blow(2.4f, 0.8, 0.02, 0.5f, "dagon_torrent");
    }
}
