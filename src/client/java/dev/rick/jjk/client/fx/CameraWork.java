package dev.rick.jjk.client.fx;

import dev.rick.jjk.client.camera.CameraDirector;
import dev.rick.jjk.client.camera.CameraLimits;
import dev.rick.jjk.config.JJKConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * The small camera moves that go with every ability, on its user's own screen (docs/CAMERA_PLAN.md, tiers 1 and 2): a slow
 * draw-in while charging, a lean into a cut, the camera sitting back so something big fits, a lag behind a rush. Each clip
 * the player's own body plays looks up its {@link Cue} here, so a beat of a move and its camera always start together.
 *
 * <p>The aim is never touched: only zoom, tilt, and how far back the third-person camera sits. One cue runs at a time (the
 * next clip's takes its place) and everything eases, so there is never a jump. {@link CameraLimits} has the last word on size.
 * With Camera Work off or Reduced Camera Motion on there is none of it.
 */
public final class CameraWork {
    /** What one clip asks of the camera. */
    private static final class Cue {
        float zoom, lean, pull, kick;
        boolean lead, quiet;
        int in = 3, hold = 4, out = 6, kickAt;

        /** Closes in (negative) or opens out by that share of the view, over {@code ticks}. */
        Cue zoom(float share, int ticks) {
            zoom = share;
            in = ticks;
            return this;
        }

        /** Tips to the right (negative: left) by that many degrees. */
        Cue lean(float degrees) {
            lean = degrees;
            return this;
        }

        /** The third-person camera sits that many blocks further back. */
        Cue pull(float blocks) {
            pull = blocks;
            in = 6;
            out = 10;
            return this;
        }

        /** The third-person camera is left a little behind by speed, and catches up as they arrive. */
        Cue lead() {
            lead = true;
            return this;
        }

        Cue hold(int ticks) {
            hold = ticks;
            return this;
        }

        /** Until the next clip or the end of the move. */
        Cue held() {
            hold = Integer.MAX_VALUE / 2;
            return this;
        }

        /** A sharp zoom that springs back, {@code after} ticks in. */
        Cue kick(float share, int after) {
            kick = share;
            kickAt = after;
            return this;
        }

        /** No kick or small shake for each blow while it plays: a barrage is one thing. */
        Cue quiet() {
            quiet = true;
            return this;
        }
    }

    private static final Map<String, Cue> CUES = new HashMap<>();
    /** The blow that ends an M1 chain: its hit is felt twice as much. */
    private static final java.util.Set<String> ENDERS = java.util.Set.of("light_4", "heavy", "downslam", "uppercut", "stomp");

    private static Cue cue() {
        return new Cue();
    }

    private static void on(Cue c, String... clips) {
        for (String s : clips) CUES.put(s, c);
    }

    static {
        // Everyone: the dash leans the way it goes; a counter closes in for its freeze.
        on(cue().lean(-1), "dash_left", "miwa_moon_left");
        on(cue().lean(1), "dash_right", "miwa_moon_right");
        on(cue().zoom(-0.03f, 2).hold(4), "door_guard", "miwa_parry", "yuta_outburst_parry", "cb_guard_counter", "sd_riposte", "cl_counter");

        // Gojo.
        on(cue().pull(1.5f).held(), "blue_cast");
        on(cue().pull(3.5f).held(), "max_blue_cast");
        on(cue().lean(1).kick(0.03f, 3), "blue_kick");
        on(cue().zoom(-0.04f, 12).held(), "red_charge", "red_upside_down");
        on(cue().zoom(-0.06f, 16).held(), "max_red_charge");
        on(cue().kick(0.05f, 2), "red_release");
        on(cue().zoom(-0.03f, 20).held().quiet(), "rapid_barrage", "rapid_heavy");
        on(cue().kick(0.05f, 2), "rapid_final");
        on(cue().lean(1.2f), "twofold_1");
        on(cue().lean(-1.2f), "twofold_2");
        on(cue().zoom(-0.03f, 14).held(), "purple_blue", "purple_red");
        on(cue().zoom(-0.06f, 14).held(), "purple_fusion");
        on(cue().kick(0.06f, 0), "purple_release");
        on(cue().kick(-0.02f, 0), "teleport", "teleport_strike", "limitless_raise");
        on(cue().zoom(-0.05f, 16).held(), "domain_sign", "shrine_sign", "idg_sign", "yuta_domain_sign", "miwa_still_open");
        on(cue().kick(0.05f, 0), "domain_release");

        // Hakari.
        on(cue().zoom(-0.04f, 2).hold(5), "shutter_sign");
        on(cue().zoom(-0.02f, 14).held().quiet(), "volley_flurry", "overwhelm_left", "overwhelm_right");
        on(cue().kick(0.04f, 2), "volley_final", "overwhelm_final", "rushdown_throw", "surge_kick");
        on(cue().zoom(-0.03f, 10).held(), "rough_charge", "fever_crush", "fever_raise");
        on(cue().kick(0.04f, 2), "rough_strike", "rough_stomp_land", "fever_axe", "fever_finish");
        on(cue().lead().held(), "rushdown_run", "rushdown_drag", "surge_dash", "energy_leap", "rough_stomp_drop");

        // Yuji, and the King of Curses.
        on(cue().zoom(-0.02f, 14).held().quiet(), "cursed_strikes_flurry");
        on(cue().lead().held(), "cursed_strikes_slide", "crushing_blow_dash", "rush_run", "rush_chase", "manji_swoop");
        on(cue().kick(0.03f, 1), "cursed_strikes_final", "cursed_strikes_kick", "divergent_punch", "rush_knee");
        on(cue().zoom(-0.03f, 12).held(), "divergent_windup", "crushing_blow_charge", "crushing_blow_air", "cleave_hold");
        on(cue().lean(1.5f).hold(8), "crushing_blow_slam", "crushing_blow_suplex", "manji_grapple_spin");
        on(cue().kick(0.05f, 2), "crushing_blow_release", "crushing_blow_suplex_throw", "manji_slam", "rush_slam", "cleave_release");
        on(cue().lean(-1.2f), "manji_kick", "manji_face_kick");
        on(cue().zoom(-0.03f, 2).hold(4), "manji_dodge", "instincts_feint", "instincts_throw");
        on(cue().zoom(-0.04f, 16).held(), "dismantle_windup", "dismantle_air", "wcs_chant_1", "wcs_chant_2", "wcs_chant_3");
        on(cue().lean(1.5f).kick(0.03f, 2), "dismantle_swing", "dismantle_air_swing", "wcs_swing");
        on(cue().zoom(-0.05f, 18).held(), "open_flames", "open_clap", "open_draw", "open_aim");
        on(cue().kick(0.06f, 2), "open_release");

        // Yuta and Rika.
        on(cue().lean(-1.2f), "yuta_severing_path", "yuta_resolute_slash", "yuta_blade_swing");
        on(cue().lean(1.2f).hold(8), "yuta_severing_swings", "yuta_resolute_flash");
        on(cue().zoom(-0.03f, 8).held(), "yuta_resolute_windup", "yuta_resolute_flash_windup");
        on(cue().zoom(-0.05f, 14).held(), "yuta_outburst_grip");
        on(cue().kick(0.05f, 2), "yuta_outburst_swing");
        on(cue().lead().held(), "yuta_elbow_rush", "yuta_blade_run", "yuta_veilstep");
        on(cue().zoom(-0.02f, 14).held().quiet(), "yuta_elbow_barrage", "yuta_second_wind_pummel", "yuta_second_wind_swords");
        on(cue().kick(0.04f, 2), "yuta_elbow_final", "yuta_second_wind_slam", "yuta_rika_throw_hit");
        on(cue().pull(2.5f).hold(20), "yuta_rika_command", "yuta_rika_launch", "yuta_rika_launch_air");
        on(cue().pull(2.5f).held(), "yuta_rika_throw");
        on(cue().pull(2f).hold(16), "yuta_energy_ripple");
        on(cue().pull(3f).held(), "yuta_beam_conjure", "yuta_jacobs_ladder");

        // Ryu.
        on(cue().zoom(-0.05f, 14).held(), "ryu_granite_aim");
        on(cue().kick(0.05f, 1), "ryu_granite_fire", "ryu_granite_fire_held");
        on(cue().lead().held(), "ryu_granite_dash", "ryu_second_helping", "ryu_invited_lunge", "ryu_after_leap", "ryu_after_lunge", "ryu_dessert_run");
        on(cue().lean(1.5f).hold(7).kick(-0.04f, 8), "ryu_second_helping_wheel");
        on(cue().pull(1.5f).hold(24), "ryu_appetizer");
        on(cue().zoom(-0.03f, 20).held(), "ryu_restyle_comb", "ryu_restyle_pose", "ryu_restyle_knuckles");
        on(cue().zoom(-0.02f, 16).held().quiet(), "ryu_dessert_flurry", "ryu_no_idea_exchange");
        on(cue().kick(0.04f, 2), "ryu_after_trade", "ryu_dessert_swing", "ryu_dessert_kick", "ryu_no_idea_punch", "ryu_after_slam");
        on(cue().zoom(-0.05f, 16).held(), "ryu_invited_windup", "ryu_no_idea_windup", "ryu_eld_charge", "ryu_eld_point");
        on(cue().kick(0.06f, 2), "ryu_invited_punch");
        on(cue().pull(3.5f).held().kick(0.06f, 2), "ryu_eld_fire");

        // Miwa (with either circle up the view holds still instead: see still()). Each lean goes with its cut.
        on(cue().lean(-1.2f), "miwa_beat_1", "miwa_crosscut_2");
        on(cue().lean(1.2f), "miwa_beat_2", "miwa_beat_3", "miwa_crosscut_1", "miwa_crosscut_3");
        on(cue().lead(), "miwa_advance");
        on(cue().zoom(0.03f, 8).hold(6), "miwa_rising_moon");

        // Mahito: a slow lean in with the drawn hand, and out of it as the palm lands.
        on(cue().zoom(-0.045f, 6).hold(3).lean(-1.2f).kick(0.05f, 8), "mahito_touch");

        // Cursed tools.
        on(cue().lean(-1), "cb_heavy_slash", "sd_drawcut", "sd_return_cut", "cl_haft");
        on(cue().lean(1), "cb_cross", "sd_sever", "sd_flicker", "cb_rising", "sd_rising");
        on(cue().lean(1.5f).hold(8), "cl_whirl");
        on(cue().zoom(-0.03f, 8).held(), "cb_wave_charge", "cb_ult_raise", "cl_heavy_charge", "sd_sever_windup");
        on(cue().kick(0.04f, 2), "cb_wave_release", "cb_ult_plunge", "cl_heavy", "cl_splitter", "cl_exec_crash");
        on(cue().zoom(-0.02f, 8).held().quiet(), "sd_flurry");
        on(cue().lead().held(), "cb_lunge", "cl_charge", "cl_exec_leap", "sd_quickstep");
    }

    private static final Cue NONE = new Cue();
    private static Cue now = NONE;
    private static int age;
    private static boolean ended;
    private static String clip = "";
    private static float zoom, zoomOld, lean, leanOld, pull, pullOld;

    private CameraWork() {}

    /** The player's own body starts a clip ("" ends the one running). */
    public static void clip(String name) {
        clip = name;
        Cue c = CUES.get(name);
        if (c == null) {
            // Its own beat is over: whatever was held for it lets go.
            ended = true;
            return;
        }
        now = c;
        age = 0;
        ended = false;
    }

    /** The player's own move is over. */
    public static void castEnded() {
        if (now.hold > 1000) ended = true;
    }

    /** A blow of the player's own landed. */
    public static void landed() {
        boolean ender = ENDERS.contains(clip.replaceFirst("^(miwa|yuta_steel|yuta|shrine|cb)_", ""));
        ScreenEffects.shake(ender ? 0.35f : 0.12f, 3);
        ScreenEffects.fovPunch(ender ? 0.02f : 0.01f);
    }

    private static boolean on() {
        return JJKConfig.get().client.cameraWork > 0 && !CameraDirector.reducedMotion();
    }

    /** Miwa's darkness: reading what moves in it is the game, so the view holds dead still. */
    private static boolean still() {
        return dev.rick.jjk.client.render.BattoDark.on();
    }

    /** Whether each blow's own small kick is left out now (a barrage, the darkness). */
    static boolean quiet() {
        return still() || on() && now.quiet && !ended && age <= now.hold;
    }

    public static void tick(Minecraft mc) {
        zoomOld = zoom;
        leanOld = lean;
        pullOld = pull;
        boolean live = on() && !still() && mc.player != null && mc.player.isAlive() && !ended && age <= now.in + now.hold;
        if (live && now.kick != 0 && age == now.kickAt) ScreenEffects.fovPunch(now.kick);
        float back = live ? now.pull : 0;
        if (live && now.lead) {
            double speed = mc.player.position().distanceTo(new Vec3(mc.player.xo, mc.player.yo, mc.player.zo));
            // (A step of several blocks in one tick is a teleport, not a run.)
            back = speed > 6 ? 0 : (float) Mth.clamp((speed - 0.25) * 2.2, 0, 1.8);
        }
        float k = 1 - (float) Math.exp(-2.5 / Math.max(1, live ? now.in : now.out));
        zoom = ease(zoom, live && JJKConfig.get().client.fovEffects ? now.zoom : 0, k);
        lean = ease(lean, live ? now.lean : 0, k);
        pull = ease(pull, Math.min(back, CameraLimits.PULL), k);
        age++;
    }

    private static float ease(float from, float to, float k) {
        float v = from + (to - from) * k;
        return to == 0 && Math.abs(v) < 1e-3f ? 0 : v;
    }

    static float zoom(float partial) {
        return Mth.lerp(partial, zoomOld, zoom);
    }

    public static float tilt(float partial) {
        return Mth.lerp(partial, leanOld, lean);
    }

    /** Where the third-person camera sits back to from {@code pos}, straight along the view and never into a wall; or null. */
    @Nullable
    public static Vec3 pullBack(Vec3 pos, float yaw, float pitch, float partial) {
        float d = Mth.lerp(partial, pullOld, pull);
        Minecraft mc = Minecraft.getInstance();
        if (d < 0.01f || mc.level == null || mc.player == null || mc.options.getCameraType().isFirstPerson()) return null;
        Vec3 dir = Vec3.directionFromRotation(pitch, yaw).reverse();
        HitResult hit = mc.level.clip(new ClipContext(pos, pos.add(dir.scale(d + 0.4)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
        double free = hit.getType() == HitResult.Type.MISS ? d : Math.min(d, hit.getLocation().distanceTo(pos) - 0.4);
        return free <= 0 ? null : pos.add(dir.scale(free));
    }

    /** Which clips have camera work of their own (tests). */
    public static java.util.Set<String> clips() {
        return CUES.keySet();
    }

    public static void reset() {
        now = NONE;
        clip = "";
        ended = true;
        zoom = zoomOld = lean = leanOld = pull = pullOld = 0;
    }
}
