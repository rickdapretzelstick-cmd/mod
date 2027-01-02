package dev.rick.jjk.core.anim;

import dev.rick.jjk.core.fx.Fx;
import dev.rick.jjk.core.net.AnimPayload;
import net.minecraft.world.entity.LivingEntity;

/** Server-side animation triggers. Animations themselves are defined client-side (see client anim package). */
public final class Anim {
    private Anim() {}

    public static void play(LivingEntity entity, String anim) {
        play(entity, anim, 1f);
    }

    /**
     * Ticks before a blow lands that its clip is started: a blow the server lands at a known tick plays its clip LEAD
     * ticks early, so the clip's 100 ms travel into the contact (from the pose the clip before it held) ends on the hit.
     * Started on the hit itself, the contact showed 80-100 ms late.
     */
    public static final int LEAD = 2;

    /**
     * The clip of a blow landing at tick {@code hit}: call it every tick with the current {@code t} (same count). It plays
     * the clip LEAD ticks ahead, or on the hit itself when that would cut into the clip started at {@code from} (the held
     * pose before it) or before.
     */
    public static void cue(LivingEntity entity, String anim, int t, int hit, int from) {
        if (t == (hit - LEAD > from ? hit - LEAD : hit)) play(entity, anim);
    }

    /** Animations that hold their last pose until replaced (mirrors the client's held defs). */
    private static final java.util.Set<String> HELD = java.util.Set.of("heavy_charge", "guard", "guard_gojo", "fever_raise", "red_charge", "max_blue_cast", "purple_blue", "purple_red",
            "purple_fusion", "max_red_charge", "domain_sign", "rough_charge", "rough_stomp_rise", "rough_stomp_drop", "fever_rush", "door_guard", "idg_sign", "rushdown_run",
            "rushdown_drag", "surge_dash", "rest_grip", "rest_pull", "rest_out",
            // Vessel / King of Curses
            "yuji_heavy_charge", "cursed_strikes_ready", "cursed_strikes_slide", "cursed_strikes_hop", "cursed_strikes_dropkick", "crushing_blow_charge",
            "crushing_blow_air", "crushing_blow_dash", "divergent_windup", "manji_stance", "manji_swoop", "sukuna_faint", "shrine_heavy_charge",
            "cleave_reach", "cleave_hold", "dismantle_windup", "dismantle_air", "wcs_chant_1", "wcs_chant_2", "wcs_chant_3", "open_flames",
            "open_clap", "open_draw", "open_aim", "rush_run", "rush_chase", "rush_leap", "shrine_sign",
            // Cursed Partners
            "yuta_guard_katana", "yuta_heavy_charge", "yuta_steel_heavy_charge", "yuta_outburst_grip", "yuta_domain_sign",
            "yuta_jacobs_ladder",
            // Everyone's own guard, and the parries that settle back into it
            "guard_yuji", "guard_sukuna", "guard_hakari", "guard_ryu", "guard_yuta", "miwa_guard",
            "cross_ready", "cross_look", "king_hurt", "king_fists", "king_look", "king_limp", "king_wakes", "king_ease", "king_catch", "king_punch", "king_stroll", "king_stand", "king_raise", "king_turn", "love_worn", "love_ring", "love_stand", "love_reach", "love_give", "love_after", "cross_swing", "cross_grip", "cross_raise", "cross_noto", "cross_go", "cross_flung", "foe_catch", "foe_shove",
            "course_walk", "course_shade", "course_hurry", "course_run", "course_wind", "course_look", "course_flinch", "course_seat", "course_round", "course_sill", "course_start", "course_plant", "course_shot", "course_spent", "course_open", "course_comb",
            "yard_ready", "yard_cut_1", "yard_cut_2", "yard_cut_3", "yard_cut_4", "yard_cut_5", "yard_spent", "yard_noto", "yard_sink", "yard_draw", "yard_again", "yard_last",
            "guard_parry_l", "guard_parry_r", "guard_yuji_parry_l", "guard_yuji_parry_r", "guard_sukuna_parry_l", "guard_sukuna_parry_r",
            "guard_hakari_parry_l", "guard_hakari_parry_r", "guard_ryu_parry_l", "guard_ryu_parry_r", "guard_yuta_parry_l", "guard_yuta_parry_r",
            "guard_gojo_parry_l", "guard_gojo_parry_r", "yuta_guard_katana_parry_l", "yuta_guard_katana_parry_r", "miwa_guard_parry_l", "miwa_guard_parry_r",
            // The Cursed Rifle braced to guard (its stance draws the pose)
            "rf_guard",
            // Gojo's barrage, Hakari's rhythm and volley, Yuta's blade run
            "rapid_barrage", "rhythm_dance", "volley_flurry", "yuta_blade_run", "overwhelm_left", "overwhelm_right",
            // Ryu
            "ryu_after_leap", "ryu_after_lunge", "ryu_after_slam", "ryu_dessert_run", "ryu_eld_charge", "ryu_eld_fire", "ryu_eld_point",
            "ryu_granite_aim", "ryu_invited_lunge", "ryu_invited_windup", "ryu_no_idea_punch", "ryu_no_idea_windup", "ryu_second_helping",
            // The first awakening, gone wrong
            "bf_sukuna_laugh", "bf_sukuna_lord", "bf_yuji_back", "bf_ryu_choke", "bf_ryu_fire", "bf_gojo_over", "bf_yuta_reach", "bf_yuta_fell", "bf_hakari_short", "bf_miwa_stuck", "miwa_never_wait", "sws_rika_loom", "sws_rika_roar",
            // Miwa: the parry window, her held rests between cuts (each cut of a move cuts on from where the last rested)
            "miwa_parry_ready", "miwa_beat_1", "miwa_beat_2", "miwa_advance", "miwa_crosscut_1", "miwa_crosscut_2",
            "miwa_never", "miwa_abs_heavy", "miwa_rush_prep", "miwa_rush_1", "miwa_rush_2", "miwa_rush_3", "miwa_light_1", "miwa_light_2", "miwa_light_3", "miwa_air_1", "miwa_air_2", "miwa_air_3",
            // The first-death scenes
            "fd_gojo_stand", "fd_gojo_walk", "fd_gojo_press", "fd_yuji_slip", "fd_hakari_hit", "fd_hakari_regrow", "fd_hakari_after", "fd_yuji_drive", "fd_yuji_through", "fd_ryu_comb", "fd_yuta_curl", "fd_ryu_catch", "fd_miwa_after", "miwa_batto_idle",
            // The sanctums' scenes: Yuji's school
            "room_walk", "room_lean", "room_unwrap", "room_start", "room_pick", "room_turn_it", "room_no", "room_hold", "room_alone",
            "mile_light", "mile_give", "mile_watch", "mile_shout", "mile_still", "mile_run", "mile_kneel", "mile_hold", "mile_reach", "mile_taken", "mile_rise",
            "shore_walk", "shore_walk_tilt", "shore_still", "shore_draw", "shore_glasses", "shore_bored", "shore_room", "shore_unshade", "shore_blindfold",
            "thug_run", "thug_swing", "thug_yanked", "thug_down", "thug_net", "thug_dragged", "thug_flung", "thug_ready", "thug_back", "shore_amused",
            "lesson_down", "lesson_sit", "lesson_rise", "lesson_say", "lesson_cast", "lesson_room", "lesson_bare", "lesson_turn", "lesson_rival", "lesson_brace",
            "line_trudge", "line_stroll", "line_lead", "line_walk", "line_strap", "line_brave", "line_lost", "line_wait", "line_bow", "line_wave", "line_talk", "line_sit", "line_sit_talk",
            "line_offer", "line_window", "line_pick", "line_check", "line_laugh",
            // The Fever
            "ksh_carried", "ksh_catch", "ksh_door", "ksh_flung", "ksh_flurry", "ksh_gather", "ksh_grip", "ksh_hook", "ksh_jab", "ksh_kneel", "ksh_look", "ksh_palm", "ksh_plunge", "ksh_raise", "ksh_rise", "ksh_run", "ksh_shield", "ksh_slid", "ksh_snap", "ksh_struck", "ksh_trade", "ksh_turn", "ksh_wade", "ksh_walk", "ksh_wall", "ksh_wary",
            "fvr_admire", "fvr_again", "fvr_blown", "fvr_burst", "fvr_choke", "fvr_counter", "fvr_door", "fvr_drive", "fvr_drop", "fvr_easy", "fvr_elbowed", "fvr_first", "fvr_fried", "fvr_grown", "fvr_held", "fvr_kick", "fvr_land", "fvr_last", "fvr_listen", "fvr_nose", "fvr_out", "fvr_perch", "fvr_ready", "fvr_roll", "fvr_shrug", "fvr_sign", "fvr_sink", "fvr_swagger", "fvr_takes", "fvr_torn", "fvr_trade", "fvr_up", "fvr_wade", "fvr_whole", "fvr_win",
            // The Sweetest Satisfaction
            "sws_meet", "sws_shot", "sws_two", "sws_laugh", "sws_leap", "sws_full", "sws_beam", "sws_after", "yto_wait", "yto_brace", "yto_cuts", "yto_raise", "yto_after",
            // The cursed tools' kits
            "cb_guard", "cb_ult_raise", "cb_wave_charge", "cl_charge", "cl_exec_leap", "cl_heavy_charge", "cl_wall", "sd_parry_stance",
            "sd_sever_windup");
    // (The strength contests' grapple poses were archived with the survival system: archive/survival.)
    /** Entities currently showing a held pose. */
    private static final java.util.Set<LivingEntity> HOLDING = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    public static void play(LivingEntity entity, String anim, float speed) {
        if (entity.level().isClientSide()) return;
        if (dev.rick.jjk.core.debug.Trace.on())
            dev.rick.jjk.core.debug.Trace.event(entity, "anim", (anim.isEmpty() ? "(release)" : anim) + (speed != 1f ? " x" + speed : ""));
        if (HELD.contains(anim)) HOLDING.add(entity);
        else HOLDING.remove(entity);
        Fx.toTrackers(entity, new AnimPayload(entity.getId(), anim, speed), true);
    }

    /** Plays a clip on any entity (a manifestation like Rika, which animates a model of its own). */
    public static void playOn(net.minecraft.world.entity.Entity entity, String anim, float speed) {
        if (entity.level().isClientSide()) return;
        if (dev.rick.jjk.core.debug.Trace.on()) dev.rick.jjk.core.debug.Trace.event(entity, "anim", (anim.isEmpty() ? "(release)" : anim) + (speed != 1f ? " x" + speed : ""));
        Fx.toTrackers(entity, new AnimPayload(entity.getId(), anim, speed), true);
    }

    public static void playOn(net.minecraft.world.entity.Entity entity, String anim) {
        playOn(entity, anim, 1f);
    }

    public static void stop(LivingEntity entity) {
        play(entity, "", 1f);
    }

    /** Releases a held pose left over from a move that has ended, so the user isn't left frozen in it. */
    public static void releaseHeld(LivingEntity entity) {
        if (HOLDING.contains(entity)) stop(entity);
    }

    /** Whether the server treats {@code clip} as a held pose (kept until released, released when its move ends). */
    public static boolean isHeldClip(String clip) {
        return HELD.contains(clip);
    }

    public static boolean isHolding(LivingEntity entity) {
        return HOLDING.contains(entity);
    }

    /** Forgets any held pose without telling anyone (the entity is gone, or a fresh one replaced it). */
    static void forget(LivingEntity entity) {
        HOLDING.remove(entity);
    }
}
