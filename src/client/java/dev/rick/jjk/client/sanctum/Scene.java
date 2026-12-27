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
    /** Somebody else in it: their look (assets/jjk/textures/entity/sanctum), where they are, what they do and hold. */
    record Person(String look, boolean slim, Function<Float, Vec3> at, Function<Float, Float> yaw, List<Script.Cue> cues, Function<Float, ItemStack> holds) {
        static Person of(String look, boolean slim, Track track, List<Script.Cue> cues) {
            return new Person(look, slim, track::at, track::yaw, cues, t -> ItemStack.EMPTY);
        }
    }

    /** Something said, and who says it (the color it is written in). */
    record Line(int from, int to, String text, int color) {}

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

    /** What the hero wears on their face ({@code PoseKeys}' BLINDFOLD, AWAKENED), whatever they really do. */
    int worn(float t) {
        return 0;
    }

    /** 0..1: how far the blindfold is pulled down. */
    float off(float t) {
        return 0;
    }

    /** What the scene has put on them. */
    dev.rick.jjk.client.render.LessonLayer.@org.jspecify.annotations.Nullable Marks marks(float t) {
        return null;
    }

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
            case LAST_LESSON -> LastLessonScene.IT;
            case BROKEN_MILE -> BrokenMileScene.IT;
            case EVENING_LINE -> EveningLineScene.IT;
            case OLD_COLLECTION -> OldCollectionScene.IT;
        };
    }
}
