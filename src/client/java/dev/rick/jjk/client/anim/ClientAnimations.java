package dev.rick.jjk.client.anim;

import dev.rick.jjk.JJK;
import dev.rick.jjk.client.anim.rig.Bone;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatState;
import dev.rick.jjk.core.combat.CombatStatus;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * The client's animation entry point: gameplay asks for a clip by name ({@link #play}), the renderer asks for this
 * frame's pose ({@link #compute}). Hit reactions (hitstun, launch, knockdown, guard break...) are clips too, chosen
 * from the entity's combat statuses and played over everything at {@link Priority#RAGDOLL}.
 */
public final class ClientAnimations {
    private static final Map<Integer, AnimPlayer> PLAYERS = new HashMap<>();
    private static final Map<Integer, Integer> LAST_HITSTUN = new HashMap<>();
    /** A hit just taken: the way it pushed them (world, horizontal) and its hitstun in ticks. */
    private record Struck(net.minecraft.world.phys.Vec3 dir, float stun) {}
    private static final Map<Integer, Struck> STRUCK = new HashMap<>();
    /** The flinch each entity is in (kept for the whole hitstun), and how many it has taken (the front flinch alternates). */
    private static final Map<Integer, String> FLINCH = new HashMap<>();
    private static final Map<Integer, Integer> FLINCHES = new HashMap<>();
    /** Hitstun this long or more is a heavy blow: the bigger flinch. */
    private static final float HEAVY_STUN = 18;
    /** The entity each player of clips belongs to (an id reused by a respawned or reloaded entity starts clean). */
    private static final Map<Integer, java.lang.ref.WeakReference<net.minecraft.world.entity.Entity>> OWNERS = new HashMap<>();
    /** Since when (ticks) a player's held pose has shown with nothing on the server behind it. */
    private static final Map<Integer, Float> STALE_SINCE = new HashMap<>();
    /**
     * A held or looping pose on a player whose server says they are doing nothing (no cast, no guard, no clash) is let
     * go after this long: the fallback for a release that never arrived. The server releases stale poses itself first.
     */
    public static final float STALE_TICKS = 60;
    /** Poses this client let go of itself (tests, debugging). */
    public static int recovered;
    private static final Set<String> MISSING = new HashSet<>();

    private ClientAnimations() {}

    /** Plays {@code name} on an entity ({@code ""} lets go of a held or looping pose). {@code now} is in ticks. */
    public static void play(int entityId, String name, float speed, float now) {
        if (name.isEmpty()) {
            AnimPlayer p = PLAYERS.get(entityId);
            if (p != null) p.release();
            return;
        }
        Clip clip = AnimLibrary.get(name);
        if (clip == null) {
            if (MISSING.add(name)) JJK.LOGGER.warn("[animations] no clip named {}", name);
            return;
        }
        AnimPlayer p = PLAYERS.computeIfAbsent(entityId, k -> new AnimPlayer());
        advance(entityId, p, now);
        p.play(clip, speed <= 0 ? 1f : speed);
    }

    /** A swing on {@code entityId} bit into a body: see {@link AnimPlayer#bite}. {@code now} is in ticks. */
    public static void bite(int entityId, float biteMs, float burstMs, float now) {
        AnimPlayer p = PLAYERS.get(entityId);
        if (p == null) return;
        advance(entityId, p, now);
        p.bite(biteMs, burstMs);
    }

    /** Each entity's current cast: where its clips start ({@link AnimPlayer#mark}) and when it began (ticks). */
    private record CastMark(long seq, float since) {}

    private static final Map<Integer, CastMark> CAST_MARKS = new HashMap<>();
    /** How quickly a finished move's follow-through fades once the fighter moves off (ms). */
    public static final float FOLLOW_THROUGH_CUT = 140;
    /** Horizontal speed (blocks per tick) that counts as moving off. */
    static final double MOVING = 0.06;

    /** A cast is about to start on {@code entityId}: the clips from here on are its own. */
    public static void castStarted(int entityId, float now) {
        AnimPlayer p = PLAYERS.computeIfAbsent(entityId, k -> new AnimPlayer());
        CAST_MARKS.put(entityId, new CastMark(p.mark(), now));
    }

    /**
     * The cast on {@code entityId} ended: its clips still playing become follow-through (they finish unless the fighter
     * moves off; held ones the server releases itself).
     */
    public static void castEnded(int entityId, float now) {
        CastMark m = CAST_MARKS.remove(entityId);
        AnimPlayer p = PLAYERS.get(entityId);
        if (m == null || p == null) return;
        advance(entityId, p, now);
        p.markFollowThrough(m.seq);
    }

    public static void clear() {
        PLAYERS.clear();
        LAST_HITSTUN.clear();
        STRUCK.clear();
        FLINCH.clear();
        FLINCHES.clear();
        OWNERS.clear();
        STALE_SINCE.clear();
        CAST_MARKS.clear();
        SETTLES.clear();
        AimPose.clear();
        Recoil.clear();
    }

    public static void forget(int entityId) {
        PLAYERS.remove(entityId);
        LAST_HITSTUN.remove(entityId);
        STRUCK.remove(entityId);
        FLINCH.remove(entityId);
        FLINCHES.remove(entityId);
        OWNERS.remove(entityId);
        STALE_SINCE.remove(entityId);
        CAST_MARKS.remove(entityId);
        SETTLES.remove(entityId);
        Recoil.forget(entityId);
    }

    /**
     * Keeps a player's clips honest: a new entity under an old id (respawn, dimension change, reload) starts clean, and
     * a held pose left with nothing behind it is released (blending back to idle).
     */
    private static void recover(LivingEntity e, AnimPlayer p, float now) {
        int id = e.getId();
        var owner = OWNERS.get(id);
        if (owner == null || owner.get() != e) {
            if (owner != null && owner.get() != null) p.stopAll();
            OWNERS.put(id, new java.lang.ref.WeakReference<>(e));
            STALE_SINCE.remove(id);
        }
        if (!(e instanceof net.minecraft.world.entity.player.Player)) return;
        boolean held = false;
        for (AnimPlayer.Instance i : p.instances) if (!i.stopping && i.clip.endless()) held = true;
        if (!held || busy(e)) {
            STALE_SINCE.remove(id);
            return;
        }
        float since = STALE_SINCE.computeIfAbsent(id, k -> now);
        if (now - since >= STALE_TICKS) {
            p.release();
            STALE_SINCE.remove(id);
            recovered++;
        }
    }

    /** What the server has told this client the entity is doing that a held pose may belong to. */
    private static boolean busy(LivingEntity e) {
        if (!e.isAlive()) return false;
        if (dev.rick.jjk.client.ClientState.CASTS.containsKey(e.getId()) || dev.rick.jjk.client.firstdeath.FirstDeathClient.playing(e.getId())
                || dev.rick.jjk.client.sanctum.RestClient.pulling(e.getId())) return true;
        CombatState s = Combat.stateOrNull(e);
        if (s != null && (s.has(CombatStatus.CLASHING) || s.isGuarding())) return true;
        for (var v : dev.rick.jjk.client.clash.BeamClashClient.views()) {
            if (v.phase != dev.rick.jjk.client.clash.BeamClashClient.ENDED && (v.aId == e.getId() || v.bId == e.getId())) return true;
        }
        return false;
    }

    @Nullable
    public static AnimPlayer player(int entityId) {
        return PLAYERS.get(entityId);
    }

    /** Ticks since {@code name} started on this entity, or -1 if it isn't playing. */
    public static float elapsed(int entityId, String name, float now) {
        AnimPlayer p = PLAYERS.get(entityId);
        if (p == null) return -1;
        advance(entityId, p, now);
        for (AnimPlayer.Instance i : p.instances) if (!i.stopping && i.clip.name.equals(name)) return i.time / 50f;
        return -1;
    }

    /** The hit reaction entity {@code entityId} is in (null for none). */
    @Nullable
    public static String reactionOf(int entityId) {
        AnimPlayer p = PLAYERS.get(entityId);
        return p == null ? null : p.reactionName;
    }

    @Nullable
    public static String current(int entityId) {
        AnimPlayer p = PLAYERS.get(entityId);
        AnimPlayer.Instance top = p == null ? null : p.top();
        return top == null ? null : top.clip.name;
    }

    /** This frame's pose for an entity at render time {@code now} (ticks + partial), or null when nothing is playing. */
    @Nullable
    public static PoseFrame compute(LivingEntity e, float now) {
        int id = e.getId();
        // A hit just landed (its signal, or the hitstun going up): pick the flinch for it.
        Struck struck = STRUCK.remove(id);
        CombatState cs = Combat.stateOrNull(e);
        int stunNow = cs == null ? 0 : cs.get(CombatStatus.HITSTUN);
        boolean struckNow = struck != null || stunNow > LAST_HITSTUN.getOrDefault(id, 0);
        if (struckNow) FLINCH.put(id, flinch(e, struck));
        String reaction = reaction(e);
        AnimPlayer p = PLAYERS.get(id);
        PoseFrame stance = settle(e, stance(e, now), now);
        if (p == null) {
            if (reaction == null) return stance;
            p = new AnimPlayer();
            PLAYERS.put(id, p);
        }
        // A fresh hit restarts the flinch.
        boolean newHit = struckNow;
        LAST_HITSTUN.put(id, stunNow);
        advance(id, p, now);
        recover(e, p, now);
        if (p.hasFollowThrough()) {
            double dx = e.getX() - e.xo, dz = e.getZ() - e.zo;
            if (dx * dx + dz * dz > MOVING * MOVING) p.cutFollowThrough(FOLLOW_THROUGH_CUT);
        }
        p.setReaction(reaction, newHit && reaction != null && reaction.startsWith("reaction_hit") && !reaction.equals("reaction_hit_launched"));
        if (p.idle()) {
            PLAYERS.remove(id);
            STALE_SINCE.remove(id);
            return stance;
        }
        // Whatever is playing goes over the stance: an attack takes the arms completely, and the stance shows through
        // as it blends out.
        PoseFrame f = p.sample(stance != null ? stance : new PoseFrame());
        float part = now - (float) Math.floor(now);
        AimPose.apply(id, f, net.minecraft.util.Mth.rotLerp(part, e.yBodyRotO, e.yBodyRot), now);
        DragPose.apply(id, f, now);
        Recoil.apply(e, p, f, now);
        return f.any() ? f : null;
    }

    /**
     * How a player holds a drawn cursed tool when nothing else is posing them: its stance clips
     * ({@code stance_<tool>_idle}, {@code _walk}, {@code _run}; upper body only, so the legs keep the real walk), sampled
     * from the clock and blended by how fast they move. Null for anyone without a drawn tool that has a stance.
     */
    @Nullable
    static PoseFrame stance(LivingEntity e, float now) {
        PoseFrame miwa = miwaChainLegs(e, now);
        if (miwa != null) return miwa;
        if (!(e instanceof net.minecraft.world.entity.player.Player pl) || !dev.rick.jjk.client.gear.CursedGear.drawn(pl)
                || !pl.getMainHandItem().isEmpty()) {
            return null;
        }
        if (!(dev.rick.jjk.client.gear.CursedGear.equipped(pl).getItem() instanceof dev.rick.jjk.progression.tool.CursedToolItem tool)) return null;
        String base = "stance_" + tool.definition().id();
        Clip idle = AnimLibrary.get(base + "_idle");
        if (idle == null) return null;
        float ms = now * 50f;
        float moving = Math.min(1f, e.walkAnimation.speed(1f) * 2.2f);
        PoseFrame f = new PoseFrame();
        sampleInto(idle, ms, f, 1f);
        Clip move = AnimLibrary.get(base + (e.isSprinting() ? "_run" : "_walk"));
        if (move != null) sampleInto(move, ms, f, moving);
        return f;
    }

    /** Miwa sinking into a stance or rising out of it: which one she is in, what she showed when it changed, and when. */
    private static final class Settle {
        int kind;
        float since = Float.NEGATIVE_INFINITY;
        @Nullable PoseFrame from, shown;
    }

    private static final Map<Integer, Settle> SETTLES = new HashMap<>();
    /** How long she takes to sink into a stance, and to rise out of one (ticks). */
    static final float SINK_TICKS = 2.2f, RISE_TICKS = 5.5f;

    /** Miwa's stances are a layer under her moves: this eases her between them and standing, so none snaps on or off. */
    @Nullable
    private static PoseFrame settle(LivingEntity e, @Nullable PoseFrame target, float now) {
        int id = e.getId();
        if (!Combat.has(e, CombatStatus.NEW_SHADOW)) {
            SETTLES.remove(id);
            return target;
        }
        int kind = target == null ? 0 : !Combat.has(e, CombatStatus.BATTO) ? 1
                : dev.rick.jjk.client.render.MiwaDeflects.tilt(id, now) != null ? 3 : 2;
        Settle s = SETTLES.get(id);
        if (s == null) {
            if (kind == 0) return null;
            SETTLES.put(id, s = new Settle());
        }
        if (kind != s.kind) {
            s.kind = kind;
            s.since = now;
            s.from = s.shown;
        }
        float u = net.minecraft.util.Mth.clamp((now - s.since) / (kind == 0 ? RISE_TICKS : SINK_TICKS), 0, 1);
        if (u >= 1) {
            s.from = null;
            if (kind == 0) SETTLES.remove(id);
            s.shown = target;
            return target == null ? null : new PoseFrame().copyFrom(target);
        }
        s.shown = PoseFrame.between(s.from, target, u * u * (3 - 2 * u));
        // (A copy: the moves are layered onto what is handed back.)
        return new PoseFrame().copyFrom(s.shown);
    }

    /** Her ground M1 chain's clips (upper body only: the legs keep her stance, walking or not, under them). */
    private static final java.util.Set<String> MIWA_CHAIN = java.util.Set.of("miwa_light_1", "miwa_light_2", "miwa_light_3",
            "miwa_light_4", "miwa_uppercut", "miwa_m1_sheathe_1", "miwa_m1_sheathe_2", "miwa_m1_sheathe_3");

    /**
     * Miwa through a ground M1 chain: her legs in the stance under the swings, planted when she stands, a slow suriashi
     * when she walks (miwa_m1_legs_idle / _walk, blended by how fast she moves). Null when she isn't mid-chain.
     */
    @Nullable
    private static PoseFrame miwaChainLegs(LivingEntity e, float now) {
        if (!Combat.has(e, CombatStatus.NEW_SHADOW)) return null;
        if (Combat.has(e, CombatStatus.BATTO)) return battoStance(e, now);
        AnimPlayer p = PLAYERS.get(e.getId());
        if (p == null) return null;
        boolean chain = false;
        for (AnimPlayer.Instance i : p.instances) if (!i.stopping && MIWA_CHAIN.contains(i.clip.name)) chain = true;
        if (!chain) return null;
        Clip idle = AnimLibrary.get("miwa_m1_legs_idle");
        if (idle == null) return null;
        float ms = now * 50f;
        PoseFrame f = new PoseFrame();
        sampleInto(idle, ms, f, 1f);
        Clip walk = AnimLibrary.get("miwa_m1_legs_walk");
        float moving = Math.min(1f, e.walkAnimation.speed(1f) * 3f);
        if (walk != null) sampleInto(walk, ms, f, moving);
        return f;
    }

    /**
     * Miwa in Batto Circle: the stance under everything (miwa_batto_idle: sunk, hand on the hilt, dead still); walking, a
     * slow, short suriashi slide that keeps the stance's depth (miwa_batto_legs_walk, blended by how fast she moves). A
     * move's clip plays over it.
     */
    private static PoseFrame battoStance(LivingEntity e, float now) {
        float[] tilt = dev.rick.jjk.client.render.MiwaDeflects.tilt(e.getId(), now);
        if (tilt != null) return strain(deflectStance(tilt[0] / 45f, tilt[1] / 45f), tilt[2], now);
        Clip idle = AnimLibrary.get(Combat.has(e, CombatStatus.ABSOLUTE_BATTO) ? "miwa_never_wait" : "miwa_batto_idle");
        if (idle == null) return null;
        float ms = now * 50f;
        PoseFrame f = new PoseFrame();
        sampleInto(idle, ms, f, 1f);
        Clip walk = AnimLibrary.get("miwa_batto_legs_walk");
        float moving = Math.min(1f, e.walkAnimation.speed(1f) * 3f);
        if (walk != null) sampleInto(walk, ms, f, moving);
        return f;
    }

    /**
     * A beam held on her blade: the square pose blended toward the ones tilted 45 degrees, by the tilt the server mirrors
     * the beam with, so the flat of the drawn blade is the mirror.
     */
    private static PoseFrame deflectStance(float right, float up) {
        PoseFrame f = new PoseFrame();
        float r = Math.min(1, Math.abs(right)), u = Math.min(1, Math.abs(up)), sum = Math.max(1, r + u);
        r /= sum;
        u /= sum;
        // (Each is layered over the ones before it, so its weight is its share of what is there so far.)
        String[] names = {"miwa_deflect_c", right > 0 ? "miwa_deflect_r" : "miwa_deflect_l", up > 0 ? "miwa_deflect_u" : "miwa_deflect_d"};
        float[] w = {1, r / Math.max(1e-3f, 1 - u), u};
        for (int i = 0; i < 3; i++) {
            Clip c = AnimLibrary.get(names[i]);
            if (c != null) sampleInto(c, 0, f, w[i]);
        }
        return f;
    }

    /**
     * Holding back an ultimate is work: she is driven back and down the longer it lasts, shaking harder, and throws her
     * weight into it in surges. Only from the hips and the chest, which carry both arms: her hands stay on the sword.
     */
    private static PoseFrame strain(PoseFrame f, float held, float now) {
        float k = net.minecraft.util.Mth.clamp(held / 26f, 0, 1), shake = 0.45f + 0.55f * k;
        float surge = net.minecraft.util.Mth.sin(held * 0.42f);
        float quick = net.minecraft.util.Mth.sin(now * 5.3f), slow = net.minecraft.util.Mth.sin(now * 3.1f + 1.7f);
        float[] root = f.value[Clip.POS][Bone.ROOT.ordinal()], hips = f.value[Clip.ROT][Bone.HIPS.ordinal()], chest = f.value[Clip.ROT][Bone.CHEST.ordinal()];
        float deg = net.minecraft.util.Mth.DEG_TO_RAD;
        root[0] += quick * 0.22f * shake;
        root[1] -= 1.3f * k + slow * 0.12f * shake;
        root[2] += surge * 0.5f - 2.6f * k;
        hips[0] += (surge * 3f + 6f * k + slow * 0.9f * shake) * deg;
        chest[0] += (surge * 2f + quick * 1.1f * shake) * deg;
        chest[1] += slow * 1.4f * shake * deg;
        chest[2] += quick * 1.2f * shake * deg;
        return f;
    }

    private static void sampleInto(Clip c, float ms, PoseFrame f, float w) {
        if (w <= 0.01f) return;
        float t = c.localTime(ms % Math.max(1f, c.duration));
        float[] tmp = new float[3];
        for (Bone b : Bone.ALL) {
            if (!c.layer.has(b)) continue;
            for (int ch = 0; ch < 3; ch++) {
                Track tr = c.tracks[b.ordinal()][ch];
                if (tr == null) continue;
                tr.sample(t, tmp);
                f.add(ch, b, tmp, w);
            }
        }
    }

    /**
     * This frame's pose for any entity (a model like Rika, which has no hit reactions of its own), or null when nothing
     * is playing on it.
     */
    @Nullable
    public static PoseFrame computeModel(net.minecraft.world.entity.Entity e, float now) {
        AnimPlayer p = PLAYERS.get(e.getId());
        if (p == null) return null;
        advance(e.getId(), p, now);
        if (p.idle()) {
            PLAYERS.remove(e.getId());
            return null;
        }
        PoseFrame f = p.sample(new PoseFrame());
        return f.any() ? f : null;
    }

    /** The same for clips kept under a key of their own (a held item's model: see RifleClient#animKey). */
    @Nullable
    public static PoseFrame computeKey(int key, float now) {
        AnimPlayer p = PLAYERS.get(key);
        if (p == null) return null;
        advance(key, p, now);
        if (p.idle()) {
            PLAYERS.remove(key);
            return null;
        }
        PoseFrame f = p.sample(new PoseFrame());
        return f.any() ? f : null;
    }

    private static void advance(int id, AnimPlayer p, float now) {
        float ms = now * 50f;
        if (Float.isNaN(p.lastNow)) p.lastNow = ms;
        // Only forward: callers asking about an earlier moment of the same frame see the current pose.
        float dt = Math.min(1000f, Math.max(0, ms - p.lastNow));
        p.lastNow = Math.max(p.lastNow, ms);
        if (AnimDebug.affects(id)) {
            float step = AnimDebug.takeStep(id, p);
            if (step != 0) p.scrub(step);
            dt = AnimDebug.paused ? 0 : dt * AnimDebug.speed;
        }
        if (dt > 0) p.advance(dt);
    }

    /** A hit's signal: which way it pushed entity {@code id} (world) and its hitstun in ticks. */
    public static void struck(int id, net.minecraft.world.phys.Vec3 dir, float stun) {
        STRUCK.put(id, new Struck(new net.minecraft.world.phys.Vec3(dir.x, 0, dir.z), stun));
        Recoil.struck(id, dir, stun);
    }

    /**
     * The flinch for a hit: from where it came, against the way they face (pushed back: struck in front; pushed on:
     * from behind; pushed sideways: on that side), and how hard (a heavy blow, the bigger flinch). Light hits in front
     * alternate between two flinches so a flurry doesn't repeat one pose.
     */
    private static String flinch(LivingEntity e, @Nullable Struck s) {
        int n = FLINCHES.merge(e.getId(), 1, Integer::sum);
        boolean heavy = s != null && s.stun() >= HEAVY_STUN;
        if (s == null || s.dir().lengthSqr() < 1e-4) return heavy ? "reaction_hit_front_heavy" : n % 2 == 0 ? "reaction_hit_front_b" : "reaction_hit_front";
        float yaw = e.yBodyRot * net.minecraft.util.Mth.DEG_TO_RAD;
        double fx = -net.minecraft.util.Mth.sin(yaw), fz = net.minecraft.util.Mth.cos(yaw);
        net.minecraft.world.phys.Vec3 d = s.dir().normalize();
        double ahead = d.x * fx + d.z * fz, right = d.x * -fz + d.z * fx;
        if (Math.abs(right) > Math.abs(ahead) * 1.2) return right > 0 ? "reaction_hit_left" : "reaction_hit_right";
        if (ahead > 0) return heavy ? "reaction_hit_back_heavy" : "reaction_hit_back";
        return heavy ? "reaction_hit_front_heavy" : n % 2 == 0 ? "reaction_hit_front_b" : "reaction_hit_front";
    }

    @Nullable
    private static String reaction(LivingEntity e) {
        CombatState s = Combat.stateOrNull(e);
        if (s == null) return null;
        // Sent flying, on their back along the floor, or back on their heels behind their guard (bearer/Flung).
        if (s.has(CombatStatus.DANGLING)) return "reaction_dangle";
        if (s.has(CombatStatus.SKIDDING)) return "reaction_skid";
        if (s.has(CombatStatus.FLUNG)) return "reaction_flung";
        if (s.isDowned()) return "reaction_knockdown";
        // Getting up off the floor.
        if (s.has(CombatStatus.WAKEUP)) return "reaction_getup";
        if (s.has(CombatStatus.OVERLOAD)) return "reaction_overload";
        if (s.has(CombatStatus.GUARD_BROKEN)) return "reaction_guard_broken";
        if (s.has(CombatStatus.PULLED)) return "reaction_pulled";
        if (s.has(CombatStatus.SPIKED)) return "reaction_spiked";
        // Airborne until they land, even once the hitstun has run out.
        if (s.has(CombatStatus.LAUNCHED)) return "reaction_hit_launched";
        if (s.has(CombatStatus.BRACED)) return "reaction_braced";
        if (s.has(CombatStatus.DREAD)) return "reaction_dread";
        if (s.has(CombatStatus.HITSTUN)) return FLINCH.getOrDefault(e.getId(), "reaction_hit_front");
        return null;
    }
}
