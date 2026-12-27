package dev.rick.jjk.client.sanctum;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.sanctum.Sanctum;
import dev.rick.jjk.sanctum.Script;
import dev.rick.jjk.sanctum.Stage;
import dev.rick.jjk.sanctum.Track;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.Function;

/** One place's scene as its hero's screen shows it: the others in it, the shots, what moves, what is heard and said. */
abstract class Scene {
    /** Somebody else in it: their look (assets/jjk/textures/entity/sanctum; "minecraft:panda" and the like: that animal), where they are, what they do and hold. */
    record Person(String look, boolean slim, Function<Float, Vec3> at, Function<Float, Float> yaw, List<Script.Cue> cues, Function<Float, ItemStack> holds) {
        static Person of(String look, boolean slim, Track track, List<Script.Cue> cues) {
            return new Person(look, slim, track::at, track::yaw, cues, t -> ItemStack.EMPTY);
        }
    }

    /** Something said, and who says it (the color it is written in). */
    /** Who is saying it is told by the colour. */
    record Line(int from, int to, String text, int color) {
        /** How many letters of it are out by {@code t}: a letter a tick or so, and all of them in time to be read. */
        int said(float t) {
            float whole = Math.min(0.6f * (to - from), text.length() * 0.95f);
            return Math.clamp((int) Math.ceil((t - from) / whole * text.length()), 0, text.length());
        }
    }

    /** What somebody sounds like: a {@code make} of voice (bright, soft, rough), how high, and how much it goes up and down. */
    record Voice(String make, float pitch, float lively) {}

    /** The voice behind a colour. (You sound like the one whose story it is; whoever has none given gets one of their own all the same.) */
    Voice voice(int color) {
        if (color != YOU) {
            int n = Math.floorMod(color * 0x9E3779B1 >>> 8, 97);
            return new Voice(new String[] {"bright", "soft", "rough"}[n % 3], 0.8f + 0.6f * n / 97f, 0.12f);
        }
        return voiceOf(SanctumClient.stage().sanctum().gives);
    }

    static Voice voiceOf(dev.rick.jjk.firstdeath.Thought who) {
        return switch (who) {
            case GOJO -> new Voice("bright", 1.02f, 0.2f);
            case YUJI -> new Voice("soft", 0.98f, 0.14f);
            case HAKARI -> new Voice("rough", 1.12f, 0.18f);
            case YUTA -> new Voice("soft", 1.1f, 0.08f);
            case RYU -> new Voice("rough", 0.94f, 0.1f);
            case MIWA -> new Voice("bright", 1.24f, 0.12f);
        };
    }

    static final int YOU = 0xFFFFFFFF;

    /** One's own hour (-1: the world's). */
    abstract long hour(float t);

    float rain(float t) {
        return 0;
    }

    /** The sky over it, if it is not the Hush's: its color low down and high up, the light's color, how strong that is. */
    record Sky(int low, int high, int light, float strength) {}

    @org.jspecify.annotations.Nullable
    Sky sky(float t) {
        return null;
    }

    abstract List<Person> people();

    /** What the hero holds. */
    abstract ItemStack holding(float t);

    /** How much of a pompadour they have by now; below 0: whatever they came with. */
    float hair(float t) {
        return -1;
    }

    /** What the hero wears on their face ({@code PoseKeys}' BLINDFOLD, AWAKENED), whatever they really do. */
    int worn(float t) {
        return 0;
    }

    /** What one of the others wears and carries of a kit's own gear ({@code PoseKeys}; {@code look}: whose). */
    int gear(String look, float t) {
        return 0;
    }

    /** 0..1: how far the blindfold is pulled down. */
    float off(float t) {
        return 0;
    }

    /** How far Sukuna's marks are over them (0..1). */
    float possessed(float t) {
        return 0;
    }

    /** What the scene has put on them. */
    dev.rick.jjk.client.render.LessonLayer.@org.jspecify.annotations.Nullable Marks marks(float t) {
        return null;
    }

    /** What has become of their left arm, on the first death scenes' clock ({@code Bodies.Arm}): below 0, nothing has. */
    float arm(float t) {
        return -1;
    }

    /** The way it went, when it went (in the place's own terms). */
    Vec3 torn() {
        return Vec3.ZERO;
    }

    /** What is missing of the rest of them. */
    dev.rick.jjk.client.firstdeath.Gore.@org.jspecify.annotations.Nullable Wounds wounds(float t) {
        return null;
    }

    /** It is over, or has been left in the middle: whatever still sounds has to be stopped. */
    void over() {}

    abstract void shots(SanctumCamera.Cut cut);

    /** Sway of the camera (1: a train). */
    float sway(float t) {
        return 0;
    }

    /** Once a tick, {@code was} the last one seen (-1 at first). */
    abstract void tick(ClientLevel level, Stage s, int was, int t);

    abstract void render(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, float t);

    List<Line> lines() {
        return List.of();
    }

    /** How black it is. */
    abstract float black(float t);

    void hud(GuiGraphicsExtractor g, Font font, float t, int w, int h) {}

    static boolean at(int was, int t, int beat) {
        return was < beat && t >= beat;
    }

    static Scene of(Sanctum s) {
        return switch (s) {
            case KING_TAKES_OVER -> KingTakesOverScene.IT;
            case PURE_LOVE -> PureLoveScene.IT;
            case THE_FEVER -> TheFeverScene.IT;
            case SWEETEST_SATISFACTION -> SweetestSatisfactionScene.IT;
            case LAST_CROSSING -> LastCrossingScene.IT;
            case LAST_COURSE -> LastCourseScene.IT;
            case STILL_YARD -> StillYardScene.IT;
            case SEVEN_PALMS -> SevenPalmsScene.IT;
            case LAST_LESSON -> LastLessonScene.IT;
            case BROKEN_MILE -> BrokenMileScene.IT;
            case EVENING_LINE -> EveningLineScene.IT;
            case OLD_COLLECTION -> OldCollectionScene.IT;
        };
    }
}
