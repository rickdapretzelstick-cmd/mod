package dev.rick.jjk.client.sanctum;

import dev.rick.jjk.JJK;
import dev.rick.jjk.firstdeath.Keepsakes;
import dev.rick.jjk.rest.Mark;
import dev.rick.jjk.rest.Rest;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * What sets one {@link Rest} apart from the next on the screen: its colours, what it sounds like, how it closes one's eyes, and the moment of its
 * scene that each mark shows (docs/RESTS.md). What it looks like is tools/gen_rests.py's and gen_rest_places.py's.
 */
final class RestLook {
    /** What is drawn out of the one who pulls; the brightest of that; what it turns to; and what comes off the thing itself. */
    final int blood, hot, ink, bits;
    /** The light in the cleft, and the light of what is remembered. */
    final float[] halo;
    final int evening, flash;
    /** The colour of the cursed energy in it: its fighter's own; the finger's is Sukuna's. */
    final int energy;
    /** What that burns round, from the middle of the item (blocks): half its width, half its depth, how far under the middle it begins, how high it is. */
    final float[] about;
    /** What closes in, and in what colour; {@code across}: from above and below only, like cloth. */
    final Identifier closes;
    final int dark;
    final boolean across;
    /** How large it is, how far down in the stone it sits, how far up it comes, and where on it the hands are (blocks). */
    float size = 0.62f, sunk, rises = 0.24f, grip;
    /** Held up at last: turned over (a blade), and how far that puts it from the hand. */
    boolean over;
    float above = 0.13f;
    /** While it holds; when it marks; when it comes. */
    final String strains, gives;
    final String[] marks, comes;
    final Scene scene;
    final List<Moment> moments;

    /** Somebody round it: whose look ({@code ""}: one's own), where (to the side, and beyond it), which way they look (180: at you), what they do and hold. */
    record Who(String look, boolean slim, double x, double z, float yaw, String does, @Nullable Supplier<ItemStack> holds) {
        Who(String look, boolean slim, double x, double z, float yaw, String does) {
            this(look, slim, x, z, yaw, does, null);
        }
    }

    record Moment(List<Who> who, Scene.Line line) {}

    private RestLook(Rest r, int blood, int hot, int ink, int bits, int evening, int flash, int dark, boolean across, Scene scene, String strains, String gives, String[] marks, String[] comes, Moment... moments) {
        this.blood = blood;
        this.hot = hot;
        this.ink = ink;
        this.bits = bits;
        energy = switch (r) {
            case FINGER -> 0xF01C30;
            case BLINDFOLD -> 0x3A9CFF;
            case RING -> 0xFF5CBE;
            case TICKET -> 0x35F088;
            case COMB -> 0x5CD8FF;
            case SWORD -> 0x6FB6FF;
        };
        halo = new float[] {(energy >> 16 & 255) / 255f, (energy >> 8 & 255) / 255f, (energy & 255) / 255f};
        about = switch (r) {
            case FINGER -> new float[] {0.16f, 0.20f, 0.22f, 0.44f};
            case BLINDFOLD -> new float[] {0.24f, 0.24f, 0.22f, 0.30f};
            case RING -> new float[] {0.22f, 0.14f, 0.34f, 0.52f};
            case TICKET -> new float[] {0.27f, 0.08f, 0.32f, 0.56f};
            case COMB -> new float[] {0.30f, 0.12f, 0.32f, 0.48f};
            case SWORD -> new float[] {0.13f, 0.11f, 0.02f, 0.44f};
        };
        this.evening = evening;
        this.flash = flash;
        this.dark = dark;
        this.across = across;
        closes = JJK.id("textures/gui/rest_dark_" + r.key + ".png");
        this.scene = scene;
        this.strains = strains;
        this.gives = gives;
        this.marks = marks;
        this.comes = comes;
        this.moments = List.of(moments);
    }

    private RestLook sits(float size, float sunk, float rises, float grip) {
        this.size = size;
        this.sunk = sunk;
        this.rises = rises;
        this.grip = grip;
        return this;
    }

    private RestLook raised(boolean over, float above) {
        this.over = over;
        this.above = above;
        return this;
    }

    private static final Map<Rest, RestLook> ALL = new EnumMap<>(Rest.class);

    static RestLook of(Rest r) {
        return ALL.computeIfAbsent(r, RestLook::make);
    }

    /** It, with so many marks on it. */
    ItemStack at(Rest r, int marks) {
        if (r == Rest.FINGER) return ScenePieces.prop(marks >= Mark.ALL ? "finger_whole" : "bundle_" + 2 * marks);
        return ScenePieces.prop(r.key + "_" + Math.clamp(marks, 0, Mark.ALL));
    }

    /** What has come off it, the {@code i}th time. */
    ItemStack shed(Rest r, int i) {
        return ScenePieces.prop(r == Rest.FINGER ? "sheet_" + "abc".charAt(i) : r.key + "_shed");
    }

    private static Moment moment(int from, String says, int color, Who... who) {
        return new Moment(List.of(who), new Scene.Line(from, RestClient.SEEN - 8, says, color));
    }

    private static String[] s(String... all) {
        return all;
    }

    private static RestLook make(Rest r) {
        return switch (r) {
            // (Its three stand where the scene has them: RestClient.ghosts.)
            case FINGER -> new RestLook(r, 0xB3121A, 0xFF5A34, 0x16060A, 0xCDBE94, 0xFF9A3C, 0xFFE2C8, 0, false, OldCollectionScene.IT, "real_slide_stone", "real_stone_break",
                    s("real_bang", "real_hiss", "real_page"), s("real_boom", "real_stone_break", "real_shimmer"),
                    moment(2, "Don't you want to know what's in it?", OldCollectionScene.HERS), moment(6, "Is that... a finger?", OldCollectionScene.HERS), moment(6, "Put it down. Please.", OldCollectionScene.HIS));
            case BLINDFOLD -> new RestLook(r, 0x3E8FE8, 0xBFEAFF, 0x0A1A3A, 0xDCEFFF, 0xFFD9A0, 0xF4FBFF, 0x05060C, true, SevenPalmsScene.IT, "real_glass_tap", "real_glass",
                    s("real_glass", "real_shimmer", "real_cloth"), s("real_glass", "real_boom", "real_shimmer"),
                    moment(2, "We're supposed to be working, you know.", SevenPalmsScene.HERS, new Who("riko", true, -0.7, 2.6, 168, "line_talk"), new Who("geto_young", false, 1.3, 3.1, 192, "line_wait"), new Who("kuroi", true, -2.2, 3.3, 150, "line_wait")),
                    moment(6, "What... why won't it...", SevenPalmsScene.THEIRS, new Who("palm_oar", false, 0.2, 2.0, 180, "thug_swing", () -> ScenePieces.prop("oar")), new Who("palm_three", false, -2.3, 3.2, 160, "thug_back"), new Who("palm_four", false, 2.4, 3.3, 200, "thug_ready")),
                    moment(8, "Every time.", SevenPalmsScene.HIS, new Who("geto_young", false, 0.6, 2.4, 184, "shore_amused"))).sits(0.66f, 0, 0.30f, 0.06f);
            case RING -> new RestLook(r, 0xC23C9A, 0xFF9ADC, 0x160A1C, 0xE0A8BC, 0xFFA070, 0xFFE8F4, 0x0A0210, false, BrokenMileScene.IT, "real_joint", "real_bone",
                    s("real_bone", "real_breath", "real_heart"), s("real_bone", "real_roar", "real_shimmer"),
                    moment(2, "That's the whole row. Nearly.", BrokenMileScene.HERS, new Who("mile_her", true, 0.7, 2.5, 200, "mile_light")),
                    moment(8, "...Always?", BrokenMileScene.HERS, new Who("mile_her", true, 0, 1.9, 180, "line_wait")),
                    moment(4, "Wait here! There's one more!", BrokenMileScene.HERS, new Who("mile_her", true, 0.9, 3.4, 205, "mile_skip"))).sits(0.72f, 0, 0.22f, 0.02f);
            case TICKET -> new RestLook(r, 0x2FD26A, 0xFFE45E, 0x06180E, 0xF4D23E, 0xFFC25A, 0xFFF6C8, 0x020A04, false, EveningLineScene.IT, "real_click", "real_latch",
                    s("real_bell", "real_latch", "real_note_keys"), s("real_bell_rings", "real_metal", "real_note_chime"),
                    moment(4, "Morning.", EveningLineScene.HERS, new Who("commuter_her", true, 0.4, 2.3, 180, "line_notice"), new Who("commuter_a", false, -2.0, 3.3, 90, "line_stand_read")),
                    moment(2, "If you could take a train anywhere?", EveningLineScene.HERS, new Who("commuter_her", true, -0.6, 2.2, 172, "line_talk")),
                    moment(8, "...Me neither.", EveningLineScene.HERS, new Who("commuter_her", true, 0, 1.9, 180, "line_wait"))).sits(0.66f, 0, 0.26f, 0.04f);
            case COMB -> new RestLook(r, 0xD8641C, 0xFFB648, 0x1A0C06, 0x2A1A16, 0xFF8A3C, 0xFFEBC4, 0x080402, false, LastCourseScene.IT, "real_creak", "real_stone_break",
                    s("real_ignite", "real_stone_break", "real_hiss"), s("real_bang", "real_fire", "real_shimmer"),
                    moment(4, "Kitchen still open?", Scene.YOU, new Who("", false, 0.3, 3.0, 184, "course_look")),
                    moment(6, "Now that hit the spot.", Scene.YOU, new Who("", false, 0, 2.5, 180, "course_spent")),
                    moment(8, "...Huh. It suits me.", Scene.YOU, new Who("", false, 0, 2.1, 180, "course_comb", () -> new ItemStack(Keepsakes.of(r.memory.gives))))).sits(0.68f, 0, 0.26f, 0.06f);
            case SWORD -> new RestLook(r, 0x9CC4F0, 0xE6F4FF, 0x1A2030, 0xE8E0CC, 0xCFE6FF, 0xFFFFFF, 0x04060A, false, StillYardScene.IT, "real_metal", "real_stone_break",
                    s("real_metal", "real_whoosh", "real_cloth"), s("real_metal_heavy", "real_whoosh", "real_shimmer"),
                    moment(6, "One more set.", Scene.YOU, new Who("", false, 0.2, 2.9, 184, "yard_ready", () -> new ItemStack(Keepsakes.of(r.memory.gives)))),
                    moment(8, "Still too slow...", Scene.YOU, new Who("", false, -0.2, 2.5, 176, "yard_spent", () -> new ItemStack(Keepsakes.of(r.memory.gives)))),
                    moment(4, "Breathe. Let it come to you.", Scene.YOU, new Who("", false, 0, 2.6, 180, "yard_sink", () -> new ItemStack(Keepsakes.of(r.memory.gives))))).sits(0.86f, 0.44f, 0.72f, 0.16f).raised(true, 0.10f);
        };
    }
}
