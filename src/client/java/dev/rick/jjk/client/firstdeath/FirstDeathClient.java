package dev.rick.jjk.client.firstdeath;

import dev.rick.jjk.JJK;
import dev.rick.jjk.client.fx.ClientFx;
import dev.rick.jjk.firstdeath.FirstDeath;
import dev.rick.jjk.firstdeath.FirstDeathAnswerPayload;
import dev.rick.jjk.firstdeath.FirstDeathPayload;
import dev.rick.jjk.firstdeath.Staging;
import dev.rick.jjk.firstdeath.Thought;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * This screen's side of every first death near enough to see. Both bodies are drawn where the scene's script says they are
 * at this instant ({@link Staging}), on everyone's screen alike. What only the two of them see is private to them: the
 * dark ({@link #effect}), and for the one whose moment it is, the six thoughts ({@link FirstDeathHud}) and the cameras
 * ({@link SceneCamera}).
 */
public final class FirstDeathClient {
    /** One pair, as last told. */
    static final class View {
        FirstDeathPayload p;
        /** The way the hero faced when it stopped. */
        float yaw, pitch;
        final Set<Integer> hung = new HashSet<>();

        /** Ticks since its stage began. */
        float t(float partial) {
            Minecraft mc = Minecraft.getInstance();
            return mc.level == null ? 0 : Math.max(0, mc.level.getGameTime() - p.start() + partial);
        }

        boolean scene() {
            return p.stage() == FirstDeathPayload.SCENE && p.staging() != null;
        }
    }

    private static final Map<Integer, View> VIEWS = new HashMap<>();
    private static float dark, darkOld;
    /** The view opens again after a scene, from this tick. */
    static long woke = Long.MIN_VALUE;

    private FirstDeathClient() {}

    public static void clear() {
        VIEWS.clear();
        Scenery.clear();
        dark = darkOld = 0;
        woke = Long.MIN_VALUE;
    }

    public static void handle(FirstDeathPayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        boolean mine = p.hero() == mc.player.getId();
        if (p.stage() == FirstDeathPayload.END) {
            View v = VIEWS.remove(p.hero());
            if (mine && v != null && v.scene()) woke = mc.level.getGameTime();
            Scenery.end(p.hero());
            return;
        }
        View v = VIEWS.computeIfAbsent(p.hero(), k -> new View());
        boolean fresh = v.p == null;
        v.p = p;
        if (p.stage() == FirstDeathPayload.CHOICE) {
            v.hung.clear();
            Entity hero = mc.level.getEntity(p.hero()), foe = mc.level.getEntity(p.foe());
            if (p.still() && hero != null) {
                for (Entity e : mc.level.getEntities(hero, hero.getBoundingBox().inflate(FirstDeath.STILL), FirstDeath::canHang)) v.hung.add(e.getId());
            }
            if (hero != null && fresh) {
                Vec3 way = foe == null ? hero.getLookAngle() : foe.position().subtract(hero.position());
                v.yaw = (float) (Mth.atan2(-way.x, way.z) * Mth.RAD_TO_DEG);
                v.pitch = 0;
                if (mine) {
                    // Turned to face it: it is right there the whole time.
                    mc.player.setYRot(v.yaw);
                    mc.player.setXRot(0);
                    mc.player.yRotO = v.yaw;
                    mc.player.xRotO = 0;
                    ClientFx.stopSound("jackpot_music");
                    ClientFx.sound("miwa_abs_pulse", hero.position(), 0.9f, 0.6f);
                }
                FirstDeathHud.reset();
            }
        } else if (v.scene()) {
            Scenery.begin(mc.level, p);
            if (mine) SceneCamera.begin(p.staging());
        }
    }

    // ---------------------------------------------------------------- asked by the game

    public static boolean stopped(Entity e) {
        if (VIEWS.isEmpty()) return false;
        for (View v : VIEWS.values()) {
            if (v.hung.contains(e.getId())) return true;
            if (v.p.foe() == e.getId() && !(e instanceof net.minecraft.world.entity.player.Player)
                    && (!v.scene() || v.t(0) < v.p.staging().release())) return true;
        }
        return false;
    }

    /** The first death this player is dying, or null. */
    @Nullable
    static View own() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null || VIEWS.isEmpty() ? null : VIEWS.get(mc.player.getId());
    }

    /** Whether this player is in the middle of their own. */
    public static boolean mine() {
        return own() != null;
    }

    static boolean choosing() {
        View v = own();
        return v != null && v.p.stage() == FirstDeathPayload.CHOICE;
    }

    /** Whether the scene's cameras have this player's view. */
    public static boolean filming() {
        View v = own();
        return v != null && v.scene();
    }

    /** The one whose blow this player is held in the middle of, or null. */
    @Nullable
    private static View against() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) for (View v : VIEWS.values()) if (v.p.foe() == mc.player.getId()) return v;
        return null;
    }

    /** A left click: the thought being looked at is picked. Taken (and nothing struck) for as long as the moment lasts. */
    public static boolean click() {
        if (!mine()) return false;
        if (choosing()) {
            Thought t = FirstDeathHud.looking();
            if (t != null && (own().p.taken() & 1 << t.ordinal()) == 0) ClientPlayNetworking.send(new FirstDeathAnswerPayload(t.ordinal()));
        }
        return true;
    }

    /** Escape in the middle of the scene. */
    public static boolean skip() {
        if (!filming()) return false;
        ClientPlayNetworking.send(new FirstDeathAnswerPayload(FirstDeathAnswerPayload.SKIP));
        return true;
    }

    // ---------------------------------------------------------------- where they are drawn

    /** Puts a body of the pair where the script has it at this instant, and says how it is held. */
    public static void extract(LivingEntity e, EntityRenderState state, float partial) {
        if (VIEWS.isEmpty()) {
            state.setData(Bodies.HELD, null);
            return;
        }
        state.setData(Bodies.HELD, null);
        for (View v : VIEWS.values()) {
            boolean hero = v.p.hero() == e.getId(), foe = v.p.foe() == e.getId();
            if (v.hung.contains(e.getId())) state.ageInTicks = e.tickCount;
            if (!hero && !foe) continue;
            state.nameTag = null;
            state.displayFireAnimation = false;
            if (!v.scene()) {
                if (foe) {
                    state.ageInTicks = e.tickCount;
                    state.setData(Bodies.HELD, new Bodies.Held(null, -1, e.position(), e.getBbWidth(), e.getBbHeight(), e.getId()));
                }
                return;
            }
            Staging s = v.p.staging();
            float t = v.t(partial);
            LivingEntityRenderState l = state instanceof LivingEntityRenderState x ? x : null;
            if (hero) {
                place(state, s.hero(t));
                if (l != null) {
                    l.bodyRot = s.heroYaw(t);
                    l.yRot = 0;
                    l.xRot = 0;
                    l.hasRedOverlay = false;
                }
                return;
            }
            boolean gone = !s.spared() && (s.thought() == Thought.GOJO || s.thought() == Thought.RYU || s.thought() == Thought.MIWA);
            if (t >= s.release()) {
                // (The moment before the server's word that it is gone.)
                if (gone) state.isInvisible = true;
                if (gone && l != null) l.isInvisibleToPlayer = true;
                return;
            }
            Vec3 at = s.foe(t);
            place(state, at);
            if (l != null) {
                l.bodyRot = s.foeYaw();
                l.yRot = 0;
                l.xRot = 0;
                l.hasRedOverlay = false;
                l.deathTime = 0;
            }
            if (!(e instanceof net.minecraft.world.entity.player.Player)) state.ageInTicks = e.tickCount;
            state.setData(Bodies.HELD, new Bodies.Held(s, t, at, s.width(), s.height(), e.getId()));
            return;
        }
    }

    private static void place(EntityRenderState state, Vec3 at) {
        state.x = at.x;
        state.y = at.y;
        state.z = at.z;
    }

    // ---------------------------------------------------------------- every tick

    public static void tick(Minecraft mc) {
        long now = mc.level.getGameTime();
        // (Something went wrong and no end was ever told: let go by itself.)
        VIEWS.values().removeIf(v -> v.scene() && now - v.p.start() > v.p.ticks() + 60);
        for (View v : VIEWS.values()) {
            if (!v.scene()) continue;
            float t = v.t(0);
            Entity hero = mc.level.getEntity(v.p.hero()), foe = mc.level.getEntity(v.p.foe());
            if (hero == mc.player && hero != null) hero.setPos(v.p.staging().hero(t));
            if (foe != null && foe != mc.player && t < v.p.staging().release()) {
                foe.setPos(v.p.staging().foe(t));
                foe.setOldPosAndRot();
            } else if (foe == mc.player && foe != null && t < v.p.staging().release()) foe.setPos(v.p.staging().foe(t));
            Scenery.tick(mc.level, v.p, (int) t);
        }
        darkOld = dark;
        View me = own(), them = against();
        float want = 0;
        if (me != null) want = me.scene() ? SceneScript.dark(me.p.staging(), me.t(0)) : Math.min(1, me.t(0) / 14);
        else if (them != null) want = them.scene() ? SceneScript.dark(them.p.staging(), them.t(0)) * 0.8f : Math.min(0.85f, them.t(0) / 14);
        dark = me == null && them == null ? Math.max(0, dark - 0.08f) : Mth.clamp(want, dark - 0.25f, dark + 0.2f);
        if (choosing()) FirstDeathHud.tick(mc, me);
    }

    /** The dark over everything but what is near, or null. */
    @Nullable
    public static Identifier effect() {
        Minecraft mc = Minecraft.getInstance();
        float k = Mth.lerp(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false), darkOld, dark);
        int level = Mth.clamp(Math.round(k * 12), 0, 12);
        return level == 0 ? null : JJK.id("first_death_" + (filming() ? "far" : "near") + "_" + level);
    }

    /** Tests: the stage this player's own is at (-1 none). */
    public static int stage() {
        View v = own();
        return v == null ? -1 : v.p.stage();
    }
}
