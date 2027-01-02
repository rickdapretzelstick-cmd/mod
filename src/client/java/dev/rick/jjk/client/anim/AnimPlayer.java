package dev.rick.jjk.client.anim;

import dev.rick.jjk.client.anim.rig.Bone;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The clips playing on one entity: at most one per layer (plus a hit reaction over everything), each with its own
 * clock, speed and blend weight.
 */
public final class AnimPlayer {
    /** One playing clip. Times are milliseconds of clip time. */
    public static final class Instance {
        public final Clip clip;
        public float time;
        public final float speed;
        final long seq;
        public boolean stopping;
        /** Its move has ended: it plays on as follow-through until {@link #followUntil} (clip time), or the fighter moves off. */
        public boolean followThrough;
        float followUntil;
        float fadeFrom, fadeMs, fadeTime;
        /** Clip time it was joined at (it blends in from there). */
        float joined;
        /** The clip that took over this one's layer: this stays under it, unfaded, until it shows fully. */
        @Nullable Instance replacedBy;
        /**
         * A blade biting into a body ({@link AnimPlayer#bite}): real ms left in the bite (the clip crawls, straining), then
         * real ms left in the drive through (the clip surges to win back what it lost) and how hard it surges.
         */
        float biteLeft, burstLeft, burstMs, burstGain;
        /** Clip time the bite waits for (the blade out and in the body), or 0: a hit can reach the client before the cut does. */
        float biteFrom;

        Instance(Clip clip, float speed, long seq) {
            this.clip = clip;
            this.speed = speed;
            this.seq = seq;
        }

        /** 0..1: how much of the pose shows (blending in, then fading out once stopped). */
        public float weight() {
            if (stopping && replacedBy != null) return fadeFrom;
            if (stopping) return fadeMs <= 0 ? 0 : Math.max(0, fadeFrom * (1 - fadeTime / fadeMs));
            return clip.blendIn <= 0 ? 1 : clip.blendEase.apply(Math.min(1, (time - joined) / clip.blendIn));
        }

        void stop(float fade) {
            if (stopping) return;
            fadeFrom = weight();
            fadeMs = fade;
            fadeTime = 0;
            stopping = true;
        }

        /** The time actually sampled. */
        public float sampleTime() {
            return clip.localTime(time);
        }
    }

    private static final Comparator<Instance> ORDER = Comparator.<Instance>comparingInt(i -> i.clip.priority.ordinal())
            .thenComparingInt(i -> i.clip.layer.ordinal()).thenComparingLong(i -> i.seq);

    final List<Instance> instances = new ArrayList<>();
    @Nullable Instance reaction;
    /** The reaction before it, under it until it shows fully: from the floor to getting up, not by way of standing. */
    @Nullable Instance reactionWas;
    @Nullable String reactionName;
    float lastNow = Float.NaN;
    private long seq;

    /** Starts a clip, unless a higher-priority clip that can't be interrupted right now holds its bones. */
    public boolean play(Clip clip, float speed) {
        for (Instance i : instances) {
            if (i.stopping || !i.clip.layer.overlaps(clip.layer)) continue;
            if (i.clip.priority.ordinal() > clip.priority.ordinal() && !i.clip.canBeInterruptedAt(i.time)) return false;
        }
        Instance next = new Instance(clip, speed * clip.speed, seq++);
        for (Instance i : instances) {
            // The new clip takes over its layer; a full-body clip also takes over the other layers it outranks.
            boolean replaces = i.clip.layer == clip.layer
                    || clip.layer == Layer.BASE && i.clip.priority.ordinal() <= clip.priority.ordinal();
            if (!replaces) continue;
            if (clip.blendIn <= 0) {
                // A hard transition cuts off everything there, including whatever was still fading out.
                i.stop(0);
                i.replacedBy = null;
                i.fadeMs = 0;
            } else if (!i.stopping) {
                i.stop(clip.blendIn);
                i.replacedBy = next;
            }
        }
        instances.removeIf(i -> i.stopping && i.weight() <= 0);
        instances.add(next);
        return true;
    }

    /** A marker for "the clips started from now on" ({@link #finishSince}). */
    public long mark() {
        return seq;
    }

    /**
     * The move that started the clips since {@code mark} has ended: those still playing become follow-through. They play
     * out (a release or a recovery is the move's last beat) unless the fighter moves off ({@link #cutFollowThrough}).
     * Held ones are the server's to release.
     */
    public void markFollowThrough(long mark) {
        for (Instance i : instances) {
            if (i.seq < mark || i.stopping || i.clip.endless()) continue;
            i.followThrough = true;
            i.followUntil = i.time + FOLLOW_THROUGH_MS * i.speed;
        }
    }

    /** How long a finished move's clips may play on once the fighter has control back (ms). */
    public static final float FOLLOW_THROUGH_MS = 300;
    /** How quickly follow-through fades when it is cut (ms). */
    public static final float FOLLOW_THROUGH_FADE = 160;

    /** Fades out follow-through clips (the fighter is moving: a leftover attack pose would slide along with them). */
    public void cutFollowThrough(float maxFade) {
        for (Instance i : instances) {
            if (!i.followThrough || i.stopping) continue;
            float fade = Math.min(i.clip.blendOut, maxFade);
            if (i.clip.duration - i.time <= fade) continue;
            i.stop(fade);
        }
    }

    boolean hasFollowThrough() {
        for (Instance i : instances) if (i.followThrough && !i.stopping) return true;
        return false;
    }

    /** Lets held and looping clips go (blending out). */
    public void release() {
        for (Instance i : instances) if (i.clip.endless()) i.stop(i.clip.blendOut);
    }

    /** Stops everything at once. */
    public void stopAll() {
        instances.clear();
        reaction = reactionWas = null;
        reactionName = null;
    }

    public void setReaction(@Nullable String name, boolean restart) {
        if (name != null && (restart || !name.equals(reactionName))) {
            Clip c = AnimLibrary.get(name);
            if (c != null) {
                Instance next = new Instance(c, 1, seq++);
                if (!name.equals(reactionName)) {
                    reactionWas = reaction;
                    // (One that leaves the arms to whatever they were doing has nothing to hide the old one's with.)
                    if (reactionWas != null && c.tracks[Bone.CHEST.ordinal()][Clip.ROT] == null) reactionWas.stop(c.blendIn);
                }
                // (Off their back already: no falling over again.)
                if (name.equals("reaction_knockdown") && "reaction_skid".equals(reactionName)) next.time = next.joined = c.loopStart;
                reaction = next;
            }
        } else if (name == null && reaction != null) {
            reaction.stop(reaction.clip.blendOut);
        }
        reactionName = name;
    }

    /** Moves every clock on by {@code dt} ms (already scaled by the debugger). */
    public void advance(float dt) {
        for (Instance i : instances) tick(i, dt);
        if (reaction != null) {
            tick(reaction, dt);
            if (reaction.stopping && reaction.weight() <= 0) reaction = null;
        }
        if (reactionWas != null) {
            tick(reactionWas, dt);
            if (reaction == null || reaction.stopping || reaction.weight() >= 1 || reactionWas.weight() <= 0) reactionWas = null;
        }
        instances.removeIf(i -> i.stopping && (i.replacedBy != null
                ? i.replacedBy.weight() >= 1 && !i.replacedBy.stopping || !instances.contains(i.replacedBy) || i.replacedBy.stopping && i.replacedBy.replacedBy == null
                : i.weight() <= 0));
    }

    /** How fast a clip crawls while the blade is held in the body (a fraction of its speed). */
    public static final float BITE_SLOW = 0.12f;
    /** The longest a bite waits for a cut that is still on its way (clip ms). */
    public static final float BITE_WAIT = 150;
    /** How much the arms strain (degrees of tremble) while the blade is held. */
    public static final float BITE_STRAIN = 1.8f;

    /**
     * The blade has hit resistance: the swing playing now crawls for {@code biteMs} (real time) as though cutting into
     * something that fights back, then drives through for {@code burstMs}, fastest at first, winning back exactly the
     * clip time the bite cost (so the move still ends when it would have).
     */
    public void bite(float biteMs, float burstMs) {
        for (Instance i : instances) {
            // (Held clips too: the flurry's thrusting loop catches on each thrust.)
            if (i.stopping) continue;
            i.biteLeft = biteMs;
            float cut = i.clip.cutAt();
            i.biteFrom = i.time < cut && cut - i.time <= BITE_WAIT ? cut : 0;
            i.burstMs = i.burstLeft = Math.max(1, burstMs);
            i.burstGain = (1 - BITE_SLOW) * biteMs / i.burstMs;
        }
    }

    /** True while some clip is held in a bite (the strain shows, the driving-through hasn't begun). */
    public boolean biting() {
        for (Instance i : instances) if (!i.stopping && i.biteLeft > 0 && i.biteFrom <= 0) return true;
        return false;
    }

    /** Clip time covered by {@code dt} real ms, through any bite and drive-through. */
    private static float warped(Instance i, float dt) {
        float out = 0;
        if (i.biteFrom > 0 && dt > 0) {
            float d = Math.min(dt, Math.max(0, i.biteFrom - i.time) / Math.max(0.01f, i.speed));
            out += d;
            dt -= d;
            if (dt > 0) i.biteFrom = 0;
        }
        if (i.biteLeft > 0 && dt > 0) {
            float d = Math.min(dt, i.biteLeft);
            i.biteLeft -= d;
            dt -= d;
            out += d * BITE_SLOW;
        }
        if (i.burstLeft > 0 && dt > 0) {
            // Speed 1 + 2g(1-u) over the drive (u its progress): front-loaded, and its extra adds up to g * burstMs.
            float d = Math.min(dt, i.burstLeft);
            float u0 = 1 - i.burstLeft / i.burstMs, u1 = 1 - (i.burstLeft - d) / i.burstMs;
            out += d + i.burstGain * i.burstMs * ((2 * u1 - u1 * u1) - (2 * u0 - u0 * u0));
            i.burstLeft -= d;
            dt -= d;
        }
        return out + dt;
    }

    private static void tick(Instance i, float dt) {
        if (i.stopping) i.fadeTime += dt;
        i.time += warped(i, dt) * i.speed;
        if (!i.stopping && !i.clip.endless() && i.time >= i.clip.duration) i.stop(i.clip.blendOut);
        if (!i.stopping && i.clip.stopAfter > 0 && i.time >= i.clip.stopAfter) i.stop(i.clip.blendOut);
        if (!i.stopping && i.followThrough && i.time >= i.followUntil) i.stop(Math.min(i.clip.blendOut, FOLLOW_THROUGH_FADE));
    }

    /** Moves the clips' clocks by {@code dt} without fading anything (the debugger scrubbing a paused clip). */
    void scrub(float dt) {
        for (Instance i : instances) if (!i.stopping) i.time = Math.max(0, i.time + dt);
    }

    public boolean idle() {
        return instances.isEmpty() && reaction == null;
    }

    /** Every clip, bottom layer first, the reaction last. */
    public List<Instance> ordered() {
        List<Instance> out = new ArrayList<>(instances);
        out.sort(ORDER);
        if (reactionWas != null) out.add(reactionWas);
        if (reaction != null) out.add(reaction);
        return out;
    }

    /** The clip that shows the most (the debugger's subject). */
    @Nullable
    public Instance top() {
        Instance best = null;
        for (Instance i : ordered()) if (!i.stopping || best == null) best = i;
        return best;
    }

    private final float[] tmp = new float[3];

    public PoseFrame sample(PoseFrame f) {
        for (Instance inst : ordered()) {
            float w = inst.weight();
            if (w <= 0) continue;
            Clip c = inst.clip;
            float t = inst.sampleTime();
            for (Bone b : Bone.ALL) {
                if (!c.layer.has(b)) continue;
                for (int ch = 0; ch < 3; ch++) {
                    Track tr = c.tracks[b.ordinal()][ch];
                    if (tr == null) continue;
                    tr.sample(t, tmp);
                    float tremble = c.tremble + (inst.biteLeft > 0 && inst.biteFrom <= 0 && Layer.UPPER_BODY.has(b) ? BITE_STRAIN : 0);
                    if (ch == Clip.ROT && tremble > 0) {
                        float amp = tremble * (float) (Math.PI / 180);
                        // (Real time while straining: the clip's own clock has nearly stopped.)
                        float s = (inst.biteLeft > 0 ? inst.biteLeft * 2.3f : inst.time) * 0.047f + b.ordinal() * 1.7f;
                        tmp[0] += (float) Math.sin(s * 1.3f) * amp;
                        tmp[1] += (float) Math.sin(s * 1.7f + 2) * amp * 0.6f;
                        tmp[2] += (float) Math.sin(s * 2.1f + 4) * amp * 0.6f;
                    }
                    f.add(ch, b, tmp, w);
                }
            }
            for (var e : c.named.entrySet()) {
                for (int ch = 0; ch < 3; ch++) {
                    Track tr = e.getValue()[ch];
                    if (tr == null) continue;
                    tr.sample(t, tmp);
                    if (ch == Clip.ROT && c.tremble > 0) {
                        float amp = c.tremble * (float) (Math.PI / 180);
                        float s = inst.time * 0.047f + e.getKey().hashCode() % 17;
                        tmp[0] += (float) Math.sin(s * 1.3f) * amp;
                        tmp[1] += (float) Math.sin(s * 1.7f + 2) * amp * 0.6f;
                        tmp[2] += (float) Math.sin(s * 2.1f + 4) * amp * 0.6f;
                    }
                    f.addNamed(ch, e.getKey(), tmp, w);
                }
            }
            f.look += (c.look - f.look) * w;
        }
        return f;
    }
}
