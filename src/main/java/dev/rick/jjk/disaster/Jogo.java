package dev.rick.jjk.disaster;

import dev.rick.jjk.disaster.Hazard.Blow;
import dev.rick.jjk.disaster.Hazard.Kind;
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
 * The volcano. He keeps his hands in his sleeves and lets the ground burn you: insects that burst, mouths that open in whatever you stand on,
 * lava along the floor. And he can't take being hit: every blow makes him hotter ({@link #gauge}), until it goes off, out of the top of his head.
 * After that there is nothing in him for a while. So: get at him, make him lose his temper, be out of the way when he does, and go back in.
 */
public class Jogo extends Disaster {
    private static final Blow EMBER = new Blow(4.5f, 0.5, 0.2, 0.7f, "jogo_ember"), MOUTH = new Blow(7, 0.4, 0.9, 1.0f, "jogo_volcano"), LAVA = new Blow(6, 0.6, 0.35, 0.9f, "jogo_lava"),
            RUN = new Blow(7, 0.9, 0.4, 1.0f, "jogo_fire"), PALM = new Blow(9, 1.9, 0.5, 1.4f, "jogo_palm"), METEOR = new Blow(26, 2.2, 0.8, 2f, "jogo_meteor");
    private int near;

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
        if (act() != Act.RAGE) gauge(gauge() + amount / (getMaxHealth() * 0.11f));
        return amount;
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (act().idle() && tickCount % 20 == 0) gauge(gauge() - 0.01f);
        // (As soon as what he is at is done with.)
        if (minds() && gauge() >= 1 && act() != Act.RAGE && act() != Act.SPENT && act() != Act.DOWN && act() != Act.RAISE && act() != Act.SIGN && (act().idle() || left < 8 || act() == Act.REEL)) does(Act.RAGE, "blows");
        if (act() == Act.RAGE && what.equals("blows") && left == 1) {
            gauge(0);
            spends(95);
        }
    }

    @Override
    protected void plans(ServerLevel level, LivingEntity who, double far) {
        int s = stage(), k = getRandom().nextInt(100);
        if (far < 4) {
            // (He has no great love of being this near to anybody.)
            if (++near > 2 || k < 25) {
                near = 0;
                Vec3 away = flat(position().subtract(who.position()));
                away = away.yRot((getRandom().nextFloat() - 0.5f) * 2);
                glide(position().add(away.scale(9)));
                return;
            }
            set(k < 65 ? Act.PALM : Act.STOMP, k < 65 ? "" : "ring");
            return;
        }
        near = 0;
        if (far > 20) {
            glide(who.position().add(flat(position().subtract(who.position())).scale(10)));
            return;
        }
        String[] of = s == 1 ? new String[] {"embers", "mouth", "mouths", "side"} : new String[] {"embers", "mouths", "chase", "run", "ring", "side", "stream"};
        String w = of[getRandom().nextInt(of.length)];
        if (w.equals(lastWhat)) w = of[getRandom().nextInt(of.length)];
        switch (w) {
            case "embers" -> set(Act.VOLLEY, w);
            case "mouth" -> set(Act.CAST, w);
            case "mouths" -> set(Act.SWEEP, w);
            case "chase" -> set(Act.VOLLEY, w);
            case "run" -> set(Act.PUSH, w);
            case "ring" -> set(Act.STOMP, w);
            case "stream" -> set(Act.BEAM, w);
            default -> {
                Vec3 d = position().subtract(who.position()).multiply(1, 0, 1).yRot((getRandom().nextBoolean() ? 1 : -1) * 0.9f);
                lastWhat = w;
                glide(who.position().add(d.normalize().scale(8)));
            }
        }
    }

    @Override
    protected void lands(ServerLevel level, LivingEntity who, int n) {
        switch (act()) {
            case VOLLEY -> {
                if (what.equals("chase")) {
                    // One after the other, each where you were about to be.
                    sets(level, Kind.COLUMN, soon(who, 16 + 2 * n), Vec3.ZERO, 1.5, MOUTH);
                    return;
                }
                for (int i = 0; i < (stage() > 1 ? 2 : 1); i++) {
                    Vec3 at = soon(who, 9).add(getRandom().nextGaussian() * 0.7, 0.9, getRandom().nextGaussian() * 0.7);
                    throwsAt(level, at, n % 2 == 0, 2.0, EMBER);
                }
            }
            case CAST -> sets(level, Kind.COLUMN, soon(who, 12), Vec3.ZERO, 1.9, MOUTH);
            case SWEEP -> {
                // A row of them, across the way you are going.
                Vec3 d = flat(who.position().subtract(position())), side = new Vec3(-d.z, 0, d.x), at = soon(who, 14);
                for (int i = -2; i <= 2; i++) sets(level, Kind.COLUMN, at.add(side.scale(i * 2.9)).add(d.scale(Math.abs(i) * -0.8)), Vec3.ZERO, 1.35, MOUTH);
            }
            case PUSH -> {
                int k = stage() > 2 ? 2 : 1;
                for (int i = -k; i <= k; i++) sets(level, Kind.LINE, position().add(facing().scale(1.2)), facing().yRot(i * 0.42f).scale(19), 1.2, RUN);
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
                dev.rick.jjk.core.fx.Fx.play(level, "dis_palm_fire", position().add(facing().scale(1.3)).add(0, 1.1, 0), facing(), 1, getId());
            }
            case RAISE -> sets(level, Kind.FALL, soon(who, 30), Vec3.ZERO, 8.5, METEOR);
            case RAGE -> {
                dev.rick.jjk.core.fx.Fx.play(level, "dis_rage_fire", position().add(0, getBbHeight(), 0), Vec3.ZERO, what.equals("blows") ? 1.6f : 1, getId());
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

    @Override
    protected Blow beam() {
        return new Blow(2.4f, 0.4, 0.02, 0.5f, "jogo_stream");
    }
}
