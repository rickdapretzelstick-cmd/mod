package dev.rick.jjk.client.sanctum;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.firstdeath.Thought;
import dev.rick.jjk.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * People talk in little blips, a letter at a time as their line is written out, each at a pitch of their own (tools/gen_talk_sounds.py).
 * They are as loud as everything else of the mod's (the Players slider): under Voice/Speech, which many have turned down for good,
 * nobody heard them.
 */
public final class Voices {
    private static final String VOWELS = "aeiou";
    private static int next;

    private Voices() {}

    static void tick(ClientLevel level, Scene scene, int was, int t) {
        // (Another scene, or this one from its start: not still waiting for a letter near the end of the last one.)
        if (was < 0 || t < was || next > t + 2) next = 0;
        if (t < next) return;
        for (Scene.Line l : scene.lines()) {
            if (t < l.from() || t >= l.to()) continue;
            if (line(level, scene, l, was, t)) next = t + 2;
            if (next > t) return;
        }
    }

    /** The next letter of {@code l}, if one came out since {@code was} that makes a sound. */
    static boolean line(ClientLevel level, Scene scene, Scene.Line l, int was, int t) {
        return line(level, scene.voice(l.color()), l, was, t);
    }

    static boolean line(ClientLevel level, Scene.Voice voice, Scene.Line l, int was, int t) {
        for (int i = l.said(was); i < l.said(t); i++) {
            char c = Character.toLowerCase(l.text().charAt(i));
            if (!Character.isLetter(c)) continue;
            blip(level, voice, c, l.text(), i);
            return true;
        }
        return false;
    }

    /** How many letters of a line said between {@code from} and {@code to} are out by {@code t}. */
    public static int said(String text, int from, int to, float t) {
        return new Scene.Line(from, to, text, 0).said(t);
    }

    /** {@code who} saying a line of their own outside the sanctums (a first death): the letters that came out since {@code was}. */
    public static void say(ClientLevel level, Thought who, @Nullable Vec3 where, String text, int from, int to, int was, int t) {
        if (t < from || t >= to) return;
        for (int i = said(text, from, to, was); i < said(text, from, to, t); i++) {
            char c = Character.toLowerCase(text.charAt(i));
            // (A blip every other tick at the most: two on top of each other are a buzz.)
            if (!Character.isLetter(c) || (t - from) % 2 != 0) continue;
            blip(level, Scene.voiceOf(who), c, text, i, where);
            return;
        }
    }

    private static void blip(ClientLevel level, Scene.Voice v, char c, String text, int i) {
        blip(level, v, c, text, i, null);
    }

    private static void blip(ClientLevel level, Scene.Voice v, char c, String text, int i, @Nullable Vec3 where) {
        // The same letter always sounds the same in one mouth; a question goes up at the end, anything else comes down.
        int vowel = VOWELS.indexOf(c);
        float end = Math.max(0, (i - text.length() * 0.72f) / (text.length() * 0.28f)), pitch = v.pitch() * (1 + v.lively() * (((c - 'a') * 7 % 26) / 13f - 1) * 0.6f);
        pitch *= 1 + end * (text.endsWith("?") ? 0.22f : text.endsWith("!") ? 0.08f : -0.10f);
        SoundEvent say = ModSounds.get("talk_" + v.make() + "_" + VOWELS.charAt(vowel >= 0 ? vowel : c % 5));
        float loud = (text.endsWith("!") ? 1f : 0.85f) * JJKConfig.get().client.soundVolume;
        if (loud <= 0) return;
        if (where != null) {
            level.playLocalSound(where.x, where.y, where.z, say, SoundSource.PLAYERS, loud, pitch, false);
            return;
        }
        // In the ear itself, wherever the camera has just cut to.
        Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(say.location(), SoundSource.PLAYERS, loud, pitch, RandomSource.create(i), false, 0,
                SoundInstance.Attenuation.NONE, 0, 0, 0, true));
    }
}
