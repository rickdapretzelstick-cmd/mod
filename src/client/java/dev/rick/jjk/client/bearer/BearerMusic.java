package dev.rick.jjk.client.bearer;

import dev.rick.jjk.bearer.FingerBearer;
import dev.rick.jjk.bearer.FingerBearer.Mood;
import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import org.jetbrains.annotations.Nullable;

/** What its fight is set to: one thing while it plays with you, another from the moment it doesn't, and a third once its ring is open. */
public final class BearerMusic {
    private static final double HEARD = 56;
    private static final float LOUD = 0.8f;

    private static final class Song extends AbstractTickableSoundInstance {
        final String name;
        boolean going;

        Song(String name, float volume) {
            super(ModSounds.get(name), SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
            this.name = name;
            this.volume = volume;
            looping = true;
            delay = 0;
            relative = true;
            attenuation = Attenuation.NONE;
        }

        @Override
        public void tick() {
            if (going && (volume -= 0.035f) <= 0) stop();
        }
    }

    @Nullable private static Song now;
    private static boolean fighting;

    private BearerMusic() {}

    /** Whether there is one about, and it has seen somebody. */
    public static boolean fighting() {
        return fighting;
    }

    public static void clear() {
        fighting = false;
        now = null;
    }

    public static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null || mc.isPaused()) return;
        FingerBearer it = null;
        for (FingerBearer e : mc.level.getEntitiesOfClass(FingerBearer.class, mc.player.getBoundingBox().inflate(HEARD))) if (e.isAlive() && e.watched() != null) it = e;
        fighting = it != null;
        String want = it == null || it.mood() == Mood.DOWN || it.mood() == Mood.TURN || it.mood() == Mood.RISE ? null
                : !it.cold() ? "bearer_music_play" : it.whole() < FingerBearer.OPENS ? "bearer_music_open" : "bearer_music_cold";
        // Or one of the three disasters, each to its own.
        if (want == null) for (var e : mc.level.getEntitiesOfClass(dev.rick.jjk.disaster.Disaster.class, mc.player.getBoundingBox().inflate(HEARD)))
            if (e.isAlive() && e.watched() != null && e.act() != dev.rick.jjk.disaster.Act.DOWN && e.minds()) {
                want = "disaster_music_" + e.element().id;
                fighting = true;
            }
        if (now != null && now.name.equals(want) && (!now.going)) return;
        if (now != null) now.going = true;
        now = null;
        float v = LOUD * JJKConfig.get().client.soundVolume;
        if (want == null || v <= 0) return;
        mc.getMusicManager().stopPlaying();
        mc.getSoundManager().play(now = new Song(want, v));
    }
}
