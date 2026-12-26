package dev.rick.jjk.client.render;

import dev.rick.jjk.JJK;
import dev.rick.jjk.client.firstdeath.Bodies;
import dev.rick.jjk.client.fx.ClientFx;
import dev.rick.jjk.client.fx.FxClock;
import dev.rick.jjk.client.fx.ScreenEffects;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * What Never Again does to the screens it concerns: while she waits, the colour goes out of the world but for what is
 * right by (hers all the way, those near her part of it), every sound but the fight's own drops away, a heartbeat; as she
 * swings, one instant of black with a white line across it; then everything still until the cut opens, and colour and
 * sound are back at once. And whoever it kills comes apart along the cut ({@link Bodies}).
 */
public final class NeverStill {
    /** How near someone has to be to feel it, and how much of it they do. */
    private static final double NEAR = 24;
    private static final float THEIRS = 0.5f;
    private static final SoundSource[] QUIETED = {SoundSource.MUSIC, SoundSource.RECORDS, SoundSource.WEATHER, SoundSource.BLOCKS, SoundSource.HOSTILE,
            SoundSource.NEUTRAL, SoundSource.AMBIENT, SoundSource.VOICE};

    private static float drain, drainOld;
    private static boolean quiet;
    /** The world stays still until then (the cut hasn't opened yet). */
    private static long heldUntil = -1;
    private static long nextBeat;
    /** Whose cut has landed (nothing more to wait for, though the ultimate is hers until she has put the sword away). */
    private static int opened = -1;
    /** The black: since when (ms), and how the line lies across it. */
    private static double blackAt = -1e9;
    private static float tilt;
    private static final double BLACK_MS = 150;

    /** Someone cut in two: since when, and the way the halves slide. */
    private record Split(float at, Vec3 dir) {}

    private static final Map<Integer, Split> SPLITS = new HashMap<>();

    private NeverStill() {}

    public static void clear() {
        drain = drainOld = 0;
        heldUntil = -1;
        opened = -1;
        blackAt = -1e9;
        SPLITS.clear();
        hush(1);
        quiet = false;
    }

    public static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null) {
            if (quiet || drain > 0) clear();
            return;
        }
        long now = mc.level.getGameTime();
        SPLITS.keySet().removeIf(id -> mc.level.getEntity(id) == null);
        drainOld = drain;
        float want = 0;
        LivingEntity her = null;
        if (opened >= 0 && !(mc.level.getEntity(opened) instanceof LivingEntity o && Combat.has(o, CombatStatus.ABSOLUTE_BATTO))) opened = -1;
        if (opened != mc.player.getId() && Combat.has(mc.player, CombatStatus.ABSOLUTE_BATTO)) {
            want = 1;
            her = mc.player;
        } else for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity le) || !Combat.has(le, CombatStatus.ABSOLUTE_BATTO) || e.getId() == opened || e.distanceTo(mc.player) > NEAR) continue;
            want = THEIRS;
            her = le;
        }
        boolean held = now < heldUntil && heldUntil - now < 100;
        if (held) want = 1;
        // (A beam on her blade: she has to see where she sends it.)
        if (her != null && MiwaDeflects.tilt(her.getId(), now) != null) want = Math.min(want, 0.25f);
        // Out slowly as the sword goes home; back all at once.
        drain = want > drain ? Math.min(want, drain + (held ? 1 : 0.055f)) : want == 0 && drain > 0.6f ? 0.25f : Math.max(want, drain - 0.12f);
        hush(1 - 0.94f * drain);
        boolean hers = her == mc.player;
        ScreenEffects.fovHold(hers && !held && mc.options.getCameraType().isFirstPerson() ? -0.1f * BattoCircleRenderer.patience(mc.player.getId()) : 0);
        if (her == null || held || drain < THEIRS * 0.8f) {
            nextBeat = now + 6;
            return;
        }
        if (now < nextBeat && nextBeat - now < 60) return;
        // Her heart, quicker the longer she waits; and her breath, in the cold of it.
        float p = BattoCircleRenderer.patience(her.getId());
        nextBeat = now + Math.round(Mth.lerp(p, 24, 10));
        Vec3 at = hers ? mc.player.getEyePosition() : her.position().add(0, 1.2, 0);
        ClientFx.sound("miwa_abs_pulse", at, hers ? 1f : 0.55f, 0.78f + 0.16f * p);
        if (hers && p > 0.5f) ScreenEffects.shake(0.05f + 0.1f * p, 3);
    }

    private static void hush(float k) {
        Minecraft mc = Minecraft.getInstance();
        boolean on = k < 0.995f;
        if (!on && !quiet) return;
        quiet = on;
        for (SoundSource s : QUIETED) mc.getSoundManager().updateCategoryVolume(s, on ? k : 1);
    }

    /** The swing: black, and everything held for {@code ticks} after it. */
    public static void line(long now, int ticks, float lean) {
        blackAt = FxClock.nanos() / 1e6;
        tilt = lean;
        heldUntil = now + ticks;
        drain = drainOld = 1;
    }

    /** The cut opens: all of it back. */
    public static void open(int id) {
        opened = id;
        heldUntil = -1;
        drain = drainOld = 0;
        hush(1);
    }

    private static int level() {
        float k = Mth.lerp(Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false), drainOld, drain);
        return Mth.clamp(Math.round(k * 12), 0, 12);
    }

    /** Whether the colour is going out of the world this frame. */
    public static boolean on() {
        return level() > 0;
    }

    /** Whether {@code e} keeps its own (drawn into the silhouette buffer for it). */
    public static boolean keeps(Entity e) {
        return e instanceof LivingEntity le && !e.isInvisible() && Combat.has(le, CombatStatus.ABSOLUTE_BATTO);
    }

    /** She has been drawn, and the drain with her, in the level's own outline pass this frame. */
    private static boolean masked;

    /** The drain, in place of the glowing outline (only asked for when someone is in the silhouette buffer), or null. */
    @Nullable
    public static Identifier mask() {
        int l = level();
        if (l == 0) return null;
        masked = true;
        return JJK.id("never_mask_" + l);
    }

    /** The drain over the finished picture (from her own eyes, or with her out of sight), or null. */
    @Nullable
    public static Identifier effect() {
        boolean done = masked;
        masked = false;
        int l = level();
        return l == 0 || done ? null : JJK.id("never_fp_" + l);
    }

    /** The instant of the swing itself: nothing but the line. */
    public static void hud(GuiGraphicsExtractor g, int w, int h) {
        double ms = FxClock.nanos() / 1e6 - blackAt;
        if (ms < 0 || ms > BLACK_MS) return;
        g.fill(0, 0, w, h, 0xFF000000);
        // Across the whole screen, thinning toward both ends; as it goes it closes to a hair.
        float shut = (float) Mth.clamp((ms - BLACK_MS * 0.6) / (BLACK_MS * 0.4), 0, 1);
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(w / 2f, h * 0.5f);
        pose.rotate(tilt);
        int half = w * 3 / 5, parts = 40;
        float thick = Math.max(1.2f, h / 110f) * (1 - 0.8f * shut);
        for (int i = 0; i < parts; i++) {
            float a = (i + 0.5f) / parts * 2 - 1, t = thick * (float) Math.pow(1 - Math.abs(a), 0.45);
            pose.pushMatrix();
            pose.translate(half * (2f * i / parts - 1), 0);
            pose.scale(2f * half / parts / 16f + 0.02f, Math.max(0.35f, t) / 16f);
            g.fill(0, -8, 16, 8, 0xFFFFFFFF);
            pose.popMatrix();
        }
        pose.popMatrix();
    }

    /** {@code id} has been cut in two: the halves slide apart along {@code dir}. */
    public static void split(int id, Vec3 dir, float now) {
        Vec3 d = dir.multiply(1, 0, 1);
        SPLITS.put(id, new Split(now, d.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : d.normalize()));
    }

    /** From the entity's own render state: it doesn't topple over dead, it comes apart. */
    public static void extract(LivingEntity e, EntityRenderState state, float partial) {
        Split s = SPLITS.get(e.getId());
        if (s == null) return;
        float t = e.level().getGameTime() + partial - s.at;
        if (e.isAlive() || t > 60) {
            SPLITS.remove(e.getId());
            return;
        }
        // (The body is only there for the second it takes to die: everything a little quicker than in a scene.)
        state.setData(Bodies.HELD, Bodies.Held.cut(Math.max(0, t) * 1.75f, new Vec3(state.x, state.y, state.z), e.getBbWidth(), e.getBbHeight(), e.getId(), s.dir));
        state.nameTag = null;
        if (state instanceof LivingEntityRenderState l) {
            l.deathTime = 0;
            l.hasRedOverlay = false;
        }
    }
}
