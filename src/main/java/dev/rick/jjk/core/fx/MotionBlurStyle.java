package dev.rick.jjk.core.fx;

import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.regex.Pattern;

/**
 * The motion-blur look of every fast move, in one table (docs/MOTION_BLUR_PROMPT.md): per animation clip, which layers
 * it uses, how long and wide its smear is, and how fast a limb must move before it smears. The client draws it
 * (client/render/MotionBlur); this is plain data so the gametests can check it covers every attack clip.
 *
 * <p>Layers: {@link #SMEAR} limb smears on fists, feet and blades; {@link #AFTERIMAGE} the body's last poses left behind
 * as tinted ghosts; {@link #STREAK} a short directional screen blur (only on your own move); {@link #RUSH} the "many
 * fists" barrage look with speed lines in a ring.
 */
public record MotionBlurStyle(String name, int layers, float smearTicks, float width, float threshold, boolean finisher) {
    public static final int SMEAR = 1, AFTERIMAGE = 2, STREAK = 4, RUSH = 8;

    /** Light chain hits: a short smear. */
    public static final MotionBlurStyle LIGHT = new MotionBlurStyle("light", SMEAR, 2.0f, 1.0f, 0.28f, false);
    /** The last hit of a chain, kicks, launchers, slams: a long, wide smear. */
    public static final MotionBlurStyle HEAVY = new MotionBlurStyle("heavy", SMEAR, 2.6f, 1.35f, 0.32f, true);
    /** Air-combo uppercut and downslam: a heavy smear plus the screen streak. */
    public static final MotionBlurStyle LAUNCHER = new MotionBlurStyle("launcher", SMEAR | STREAK, 2.6f, 1.4f, 0.32f, true);
    /** Dodges: the screen streak alone (what they leave behind is the ground kicked up: client ClientFx#kickOff). */
    public static final MotionBlurStyle DODGE = new MotionBlurStyle("dodge", STREAK, 0f, 1.0f, 0.45f, false);
    /** Runs and quicksteps that are attacks: afterimages and the screen streak. */
    public static final MotionBlurStyle DASH = new MotionBlurStyle("dash", AFTERIMAGE | STREAK, 0f, 1.0f, 0.45f, false);
    /** A lunge that ends in a strike: afterimages, a heavy smear and the streak. */
    public static final MotionBlurStyle LUNGE = new MotionBlurStyle("lunge", SMEAR | AFTERIMAGE | STREAK, 2.6f, 1.35f, 0.32f, true);
    /** Teleports and Limitless: a ghost left at the start, the tear between, and the streak on arrival. */
    public static final MotionBlurStyle BLINK = new MotionBlurStyle("blink", AFTERIMAGE | STREAK, 0f, 1.0f, 0.45f, false);
    /** Barrages and rushes: many overlapping fist smears and the ring of speed lines. */
    public static final MotionBlurStyle BARRAGE = new MotionBlurStyle("barrage", SMEAR | RUSH, 1.6f, 0.9f, 0.22f, false);
    /** Blade and weapon swings: a long, thin smear. */
    public static final MotionBlurStyle SWING = new MotionBlurStyle("swing", SMEAR, 2.8f, 1.2f, 0.3f, false);
    /** Rika's huge swings: very wide, slower to trigger (she is big). */
    public static final MotionBlurStyle GIANT = new MotionBlurStyle("giant", SMEAR, 3.0f, 2.4f, 0.4f, true);

    /** Attack clips that never blur: charge-ups, sprints, aiming and firing a rifle, walking legs. */
    public static final MotionBlurStyle NONE = new MotionBlurStyle("none", 0, 0f, 0f, 0f, false);

    private record Rule(Pattern clip, MotionBlurStyle style) {}

    /** First match wins. Clip names, as in assets/jjk/animations. */
    private static final List<Rule> RULES = List.of(
            rule("(.*_)?heavy_charge|(.*_)?sprint|cursed_rifle_.*|miwa_m1_(legs_idle|legs_walk|sheathe_[123])|miwa_batto_(enter|idle|exit|legs_walk)|miwa_rush_prep|miwa_abs_(enter|release_prep|glare|drop|walk|noto)|miwa_deflect_[clrud]|rf_(volley|flare)", NONE),
            // Barrages first (their names also say "rush", "flurry", "kick"...)
            rule("rapid_barrage|rapid_heavy|volley_flurry|fever_rush|cursed_strikes_flurry|rika_barrage|yuta_elbow_barrage|yuta_elbow_rush"
                    + "|yuta_second_wind_pummel|ryu_dessert_flurry|sd_flurry|yuta_severing_swings|overwhelm_(left|right)", BARRAGE),
            // Dodges
            rule("dash_(forward|back|left|right)|miwa_step_(forward|back|left|right)|sd_quickstep|yuta_veilstep|manji_dodge", DODGE),
            // Teleports and Limitless
            rule("teleport|teleport_strike|limitless_raise|sd_flicker|instincts_feint|yuta_fakeout", BLINK),
            // Lunges that end in a hit
            rule("miwa_(advance|rush_[123]|crosscut_1|abs_draw)|ryu_invited_lunge|ryu_after_lunge|ryu_granite_dash|crushing_blow_dash|cb_lunge|rush_leap|rush_knee"
                    + "|manji_swoop|surge_kick|rough_charge|energy_leap|limitless_air_kick|cursed_strikes_dropkick|black_flash_dropkick"
                    + "|cl_exec_leap|ryu_after_leap|sd_drawcut|miwa_batto_perfect", LUNGE),
            // Runs
            rule("miwa_abs_dash|surge_dash|rushdown_run|rush_run|rush_chase"
                    + "|ryu_dessert_run|yuta_blade_run|cursed_strikes_slide|cursed_strikes_hop", DASH),
            // The air combo's launcher and slam (every kit's)
            rule("(.*_)?(uppercut|downslam)|rika_downslam(_air)?|crushing_blow_slam|rush_slam|ryu_after_slam|ryu_second_helping_wheel|rough_stomp_(drop|land)"
                    + "|yuta_second_wind_slam|manji_slam|cb_ult_plunge|cl_exec_crash", LAUNCHER),
            // Rika's own swings
            rule("rika_(haymaker|smash|smash_air|slam|slam_reach|launch|launch_air|throw|downslam)", GIANT),
            // Blades and weapons
            rule("miwa_(parry|abs_cut|deflect_catch|beat_[12]|crosscut_2|rising_moon|advance_withdraw|crosscut_recover)|yuta_(blade_swing|resolute_slash|resolute_flash|outburst_swing"
                    + "|severing_path|second_wind_swords|steel_.*)|dismantle_(swing|air_swing)|cleave_release|wcs_swing|cb_.*|cl_.*|sd_.*"
                    + "|fever_axe|ryu_dessert_swing|ryu_restyle_comb", SWING),
            // Finishers and heavies: the last hit of a chain, kicks, big punches
            rule("miwa_(beat_3|crosscut_3|abs_release|abs_return|deflect_throw)|(.*_)?light_4|(.*_)?air_3|(.*_)?heavy|(.*_)?stomp|.*_final|.*_finish|.*_kick|spin_kick|blue_kick|black_flash(_punch|_uppercut)?"
                    + "|divergent_punch|ryu_no_idea_punch|ryu_invited_punch|ryu_second_helping|ryu_appetizer|ryu_unsatisfied"
                    + "|rough_strike|fever_crush|manji_face_kick|manji_kick|crushing_blow_release|crushing_blow_air|cursed_strikes_(spin|kick|floor)"
                    + "|yuta_second_wind|jackpot|rushdown_throw|crushing_blow_suplex(_throw)?|rika_true_love|yuta_rika_throw_hit|rf_bash", HEAVY),
            // Every other chain hit
            rule("(.*_)?(light_[1-3]|air_[12])|twofold_[12]|ryu_m1_ray|yuta_steel_jab|rf_snap", LIGHT));

    private static Rule rule(String regex, MotionBlurStyle style) {
        return new Rule(Pattern.compile(regex), style);
    }

    /**
     * The style of an animation clip: {@link #NONE} for an attack clip that never blurs, null for a clip the table
     * doesn't name (idles, signs, reactions).
     */
    @Nullable
    public static MotionBlurStyle of(String clip) {
        for (Rule r : RULES) if (r.clip.matcher(clip).matches()) return r.style;
        return null;
    }

    /** The style of an attack clip: its own, or the light smear for an attack the table doesn't name. */
    public static MotionBlurStyle ofAttack(String clip) {
        MotionBlurStyle s = of(clip);
        return s != null ? s : LIGHT;
    }

    /** Tests: the rules' patterns, each with the style it gives. */
    public static List<String> rulePatterns() {
        return RULES.stream().map(r -> r.clip.pattern()).toList();
    }

    public boolean has(int layer) {
        return (layers & layer) != 0;
    }

    /**
     * The cursed-energy colour of a character's afterimages and smear tint (by the clip's folder): blue for Gojo, the
     * gamble green for Hakari, red for Yuji, Rika's white-violet for Yuta, orange for Ryu, steel blue for Miwa.
     */
    public static float[] tint(String group) {
        return switch (group) {
            case "gojo" -> new float[] {0.45f, 0.72f, 1.0f};
            case "hakari" -> new float[] {0.45f, 1.0f, 0.62f};
            case "yuji" -> new float[] {1.0f, 0.3f, 0.3f};
            case "yuta", "rika" -> new float[] {0.86f, 0.76f, 1.0f};
            case "ryu" -> new float[] {1.0f, 0.62f, 0.28f};
            case "miwa" -> new float[] {0.62f, 0.78f, 0.98f};
            default -> new float[] {0.9f, 0.92f, 1.0f};
        };
    }

    /** The same colour by character id (the local player's character, for the shared chain clips). */
    public static float[] tintOfCharacter(@Nullable String character) {
        if (character == null) return tint("");
        return tint(switch (character) {
            case "gojo", "hakari", "yuji", "yuta", "ryu", "miwa" -> character;
            case "sukuna" -> "yuji";
            default -> "";
        });
    }
}
