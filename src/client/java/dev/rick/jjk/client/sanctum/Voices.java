package dev.rick.jjk.client.sanctum;

import dev.rick.jjk.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundSource;

/**
 * People talk in little blips, a letter at a time as their line is written out, each at a pitch of their own (tools/gen_talk_sounds.py).
 * The game's Voice/Speech slider turns them up and down.
 */
final class Voices {
    private static final String VOWELS = "aeiou";
    private static int next;

    private Voices() {}

    static void tick(ClientLevel level, Scene scene, int was, int t) {
        if (t < was) next = 0;
        if (t < next) return;
        for (Scene.Line l : scene.lines()) {
            if (t < l.from() || t >= l.to()) continue;
            for (int i = l.said(was); i < l.said(t); i++) {
                char c = Character.toLowerCase(l.text().charAt(i));
                if (!Character.isLetter(c)) continue;
                blip(level, scene.voice(l.color()), c, l.text(), i);
                next = t + 2;
                return;
            }
        }
    }

    private static void blip(ClientLevel level, Scene.Voice v, char c, String text, int i) {
        // The same letter always sounds the same in one mouth; a question goes up at the end, anything else comes down.
        int vowel = VOWELS.indexOf(c);
        float end = Math.max(0, (i - text.length() * 0.72f) / (text.length() * 0.28f)), pitch = v.pitch() * (1 + v.lively() * (((c - 'a') * 7 % 26) / 13f - 1) * 0.6f);
        pitch *= 1 + end * (text.endsWith("?") ? 0.22f : text.endsWith("!") ? 0.08f : -0.10f);
        var ear = Minecraft.getInstance().gameRenderer.mainCamera().position();
        level.playLocalSound(ear.x, ear.y, ear.z, ModSounds.get("talk_" + v.make() + "_" + VOWELS.charAt(vowel >= 0 ? vowel : c % 5)), SoundSource.VOICE, text.endsWith("!") ? 0.75f : 0.6f, pitch, false);
    }
}
