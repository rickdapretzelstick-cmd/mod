package dev.rick.jjk.client.curse;

import dev.rick.jjk.registry.ModSounds;
import dev.rick.jjk.curse.FlyHead;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** What you hear of them before you see any: the nearest few buzz, higher the faster they go, and higher still when one is about to come. */
public final class FlyBuzz {
    private static final int HEARD = 4;
    private static final double FAR = 30;
    private static final List<Buzz> ON = new ArrayList<>();

    private FlyBuzz() {}

    public static void tick(Minecraft mc) {
        ON.removeIf(Buzz::isStopped);
        Entity ear = mc.getCameraEntity();
        if (mc.level == null || ear == null || mc.isPaused()) return;
        List<FlyHead> near = mc.level.getEntitiesOfClass(FlyHead.class, ear.getBoundingBox().inflate(FAR), Entity::isAlive);
        if (near.isEmpty() && ON.isEmpty()) return;
        // (One that is coming is heard, however many are nearer.)
        near.sort(Comparator.comparingDouble(f -> f.distanceToSqr(ear) * (f.mood() == FlyHead.Mood.AIM || f.mood() == FlyHead.Mood.DIVE ? 0.05 : 1)));
        List<FlyHead> heard = near.subList(0, Math.min(HEARD, near.size()));
        for (Buzz b : ON) b.wanted = heard.contains(b.of);
        for (FlyHead f : heard) {
            if (ON.stream().anyMatch(b -> b.of == f)) continue;
            Buzz b = new Buzz(f);
            ON.add(b);
            mc.getSoundManager().play(b);
        }
    }

    private static final class Buzz extends AbstractTickableSoundInstance {
        final FlyHead of;
        boolean wanted = true;
        private final float own;
        private float much;

        Buzz(FlyHead of) {
            super(ModSounds.get("real_buzz"), SoundSource.HOSTILE, SoundInstance.createUnseededRandom());
            this.of = of;
            own = 1.35f + 0.25f * ((of.getId() * 7 & 15) / 15f);
            looping = true;
            delay = 0;
            volume = 0.01f;
            pitch = own;
            x = of.getX();
            y = of.getY();
            z = of.getZ();
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            if (of.isRemoved() || !of.isAlive()) {
                stop();
                return;
            }
            x = of.getX();
            y = of.getY();
            z = of.getZ();
            FlyHead.Mood m = of.mood();
            much = Mth.lerp(0.25f, much, !wanted ? 0 : switch (m) { case AIM, DIVE -> 1.1f; case CLING -> 0.18f; case DAZED -> 0.3f; default -> 0.55f; });
            if (!wanted && much < 0.02f) {
                stop();
                return;
            }
            volume = much;
            float to = m == FlyHead.Mood.AIM ? Math.min(2, own + 0.6f * Math.min(1, (of.tickCount - of.began) / (float) FlyHead.AIMS)) : m == FlyHead.Mood.DIVE ? 2 : m == FlyHead.Mood.DAZED ? 0.8f + 0.3f * Mth.sin(of.tickCount * 1.7f) : own + (float) Math.min(0.4, of.position().distanceTo(new net.minecraft.world.phys.Vec3(of.xo, of.yo, of.zo)) * 0.6);
            pitch = Mth.lerp(0.45f, pitch, to);
        }
    }
}
