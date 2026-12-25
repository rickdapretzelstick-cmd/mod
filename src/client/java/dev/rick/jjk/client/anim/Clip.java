package dev.rick.jjk.client.anim;

import dev.rick.jjk.client.anim.rig.Bone;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * A compiled animation: per-bone tracks plus its playback rules. Times are milliseconds. Built from JSON by
 * {@link AnimLibrary}; see docs/ANIMATION.md for the format.
 */
public final class Clip {
    public static final int ROT = 0, POS = 1, SCALE = 2;

    /** A named moment (anticipation, impact, recovery...) shown by the debugger. */
    public record Marker(float time, String label) {}

    public final String name;
    public final String group;
    public final float duration;
    /** Frames per second of the reference the clip was matched against (frame numbers in the debugger use it). */
    public final float fps;
    public final boolean hold;
    public final boolean loop;
    public final float loopStart, loopEnd;
    public final float blendIn, blendOut;
    /** The shape of the blend in: a clip whose first key comes later eases out of the previous pose along it. */
    public final Easing blendEase;
    public final Priority priority;
    public final Layer layer;
    public final boolean interruptible;
    /** While interruptible, only between these times (ms); a negative end means until the clip is over. */
    public final float interruptFrom, interruptTo;
    public final float speed;
    /** A looping or held clip still lets go after this long (ms of clip time); 0 = only when stopped. */
    public float stopAfter;
    /** Which skeleton the clip drives: {@code player}, or a model's own (its bones are then in {@link #named}). */
    public String rig = AnimLibrary.PLAYER_RIG;
    /** A model rig's tracks by bone name, [channel]. Empty for player clips. */
    public java.util.Map<String, Track[]> named = java.util.Map.of();
    /**
     * A cut baked into the clip (tools/gen_miwa_anims.py): when the clip passes {@code slashT[0]} the whole slash is
     * drawn at once along these model-space points (px; the inner edge and the point at each sample), null if none.
     */
    @org.jetbrains.annotations.Nullable public float[] slashT;
    @org.jetbrains.annotations.Nullable public float[][] slashBase, slashTip;

    /** One baked cut, as {@link #slashT} and its two paths. */
    public record Cut(float[] t, float[][] base, float[][] tip) {}

    /** Every baked cut of the clip, in order (the first is also {@link #slashT}). */
    public java.util.List<Cut> cuts = java.util.List.of();
    /**
     * Clip times (ms, [from, to] pairs) when the sword is in its scabbard as far as the eye goes: the hand on the sheathed
     * hilt, the last slide home. The sheathed sword is drawn then, never the held one (tools/gen_miwa_anims.py).
     */
    @org.jetbrains.annotations.Nullable public float[] sheathedSpans;
    /**
     * While it is in the scabbard: how far the sword is slid out of it (0 home, 1 as far as her arms take it), at these clip
     * times. The sword rides the scabbard's own curve then, and her hands were solved to follow it.
     */
    @org.jetbrains.annotations.Nullable public float[] slideT, slideF;
    /** Clip times (ms, [from, to] pairs) when only the handle is drawn in her hand: the blade passing the mouth. */
    @org.jetbrains.annotations.Nullable public float[] bareSpans;
    /** Clip time (ms) during which the drawn sword isn't shown (too fast to see), or {@code hideFrom < 0} for never. */
    public float hideFrom = -1, hideTo = -1;

    /** Clip time (ms) at which its cut has landed and the blade shows again, or -1 when it has no cut of its own. */
    public float cutAt() {
        return slashT == null ? -1 : hideTo > 0 ? hideTo : (slashT[0] + slashT[slashT.length - 1]) / 2;
    }
    /** 0..1: how much the head keeps looking where the player looks when the clip doesn't pose it. */
    public final float look;
    /** Degrees of shake added to every animated bone (overload, struggling). */
    public final float tremble;
    /** Key times, for stepping key to key in the debugger. */
    public final float[] keyTimes;
    public final List<Marker> markers;
    /** [bone][channel], null where the clip leaves the bone alone. */
    final Track[][] tracks;

    Clip(String name, String group, float duration, float fps, boolean hold, boolean loop, float loopStart, float loopEnd,
         float blendIn, float blendOut, Easing blendEase, Priority priority, Layer layer, boolean interruptible, float interruptFrom, float interruptTo,
         float speed, float look, float tremble, float[] keyTimes, List<Marker> markers, Track[][] tracks) {
        this.name = name;
        this.group = group;
        this.duration = duration;
        this.fps = fps;
        this.hold = hold;
        this.loop = loop;
        this.loopStart = loopStart;
        this.loopEnd = loopEnd;
        this.blendIn = blendIn;
        this.blendOut = blendOut;
        this.blendEase = blendEase;
        this.priority = priority;
        this.layer = layer;
        this.interruptible = interruptible;
        this.interruptFrom = interruptFrom;
        this.interruptTo = interruptTo;
        this.speed = speed;
        this.look = look;
        this.tremble = tremble;
        this.keyTimes = keyTimes;
        this.markers = markers;
        this.tracks = tracks;
    }

    @Nullable
    public Track track(Bone b, int channel) {
        return tracks[b.ordinal()][channel];
    }

    public boolean animates(Bone b) {
        if (!layer.has(b)) return false;
        Track[] t = tracks[b.ordinal()];
        return t[0] != null || t[1] != null || t[2] != null;
    }

    /** Whether the clip keeps playing until something stops it. */
    public boolean endless() {
        return hold || loop;
    }

    /** Maps playback time to the time sampled (looping and clamping). */
    public float localTime(float t) {
        if (loop && loopEnd > loopStart && t > loopEnd) return loopStart + (t - loopStart) % (loopEnd - loopStart);
        return Math.max(0, Math.min(t, duration));
    }

    public boolean canBeInterruptedAt(float t) {
        if (!interruptible) return false;
        if (t < interruptFrom) return false;
        return interruptTo < 0 || t <= interruptTo;
    }

    /** The marker most recently passed at {@code t}, or null. */
    @Nullable
    public Marker markerAt(float t) {
        Marker m = null;
        for (Marker k : markers) if (k.time() <= t + 1e-3f) m = k;
        return m;
    }

    public int keyIndexAt(float t) {
        int k = 0;
        for (int i = 0; i < keyTimes.length; i++) if (keyTimes[i] <= t + 1e-3f) k = i;
        return k;
    }

    /** A left/right mirrored copy. */
    public Clip mirrored(String newName) {
        Track[][] m = new Track[Bone.COUNT][3];
        for (Bone b : Bone.ALL) {
            Track[] src = tracks[b.ordinal()];
            Track[] dst = m[b.mirror().ordinal()];
            if (src[ROT] != null) dst[ROT] = src[ROT].mirrored(false);
            if (src[POS] != null) dst[POS] = src[POS].mirrored(true);
            dst[SCALE] = src[SCALE];
        }
        Clip c = new Clip(newName, group, duration, fps, hold, loop, loopStart, loopEnd, blendIn, blendOut, blendEase, priority, layer,
                interruptible, interruptFrom, interruptTo, speed, look, tremble, keyTimes, markers, m);
        c.stopAfter = stopAfter;
        c.rig = rig;
        java.util.Map<String, Track[]> mn = new java.util.LinkedHashMap<>();
        for (var e : named.entrySet()) {
            Track[] src = e.getValue();
            Track[] dst = new Track[3];
            if (src[ROT] != null) dst[ROT] = src[ROT].mirrored(false);
            if (src[POS] != null) dst[POS] = src[POS].mirrored(true);
            dst[SCALE] = src[SCALE];
            mn.put(AnimLibrary.mirrorName(e.getKey(), rig), dst);
        }
        c.named = mn;
        return c;
    }
}
