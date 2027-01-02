package dev.rick.jjk.client.sanctum;

import dev.rick.jjk.client.fx.Puffs;
import dev.rick.jjk.registry.ModSounds;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.firstdeath.Keepsakes;
import dev.rick.jjk.firstdeath.Thought;
import dev.rick.jjk.sanctum.Script;
import dev.rick.jjk.sanctum.Stage;
import dev.rick.jjk.sanctum.Track;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import java.util.List;

import static dev.rick.jjk.sanctum.OldCollection.*;

/**
 * "What's In It": three other students round the table, the bundle coming undone layer by layer, the one lamp over it, and
 * what the room does once it is open. The store room itself is never touched.
 */
final class OldCollectionScene extends Scene {
    static final Scene IT = new OldCollectionScene();

    /** The middle of the table's top, and how big things on it are drawn. */
    private static final double TOP = 1.0;
    private static final float BUNDLE = 0.62f;
    /** The way out behind you, shut by nobody. */
    private static final int SHUT = HUSH + 52;
    /** The ticks the lamp gives a little: it never comes back quite as bright. */
    private static final int[] DIPS = {ARGUE + 66, ARGUE + 196, HUSH + 60, HUSH + 128, DARK - 14};

    private OldCollectionScene() {}

    // ---------------------------------------------------------------- the people

    private static Person student(String look, boolean slim, double x, double z, float yaw, List<Script.Cue> cues) {
        // (When the light is back, they are not there.)
        return Person.of(look, slim, new Track().mark(0, x, z, yaw).mark(DARK + 8, x, z, yaw).mark(DARK + 8, x, -60, z, yaw), cues);
    }

    private static Script.Cue cue(int at, String clip) {
        return new Script.Cue(at, clip);
    }

    private static final List<Person> PEOPLE = List.of(
            student("student_a", true, -2.05, 0.1, -92, List.of(cue(0, "stu_lean"), cue(THERE + 4, "stu_tell"), cue(PEEL, "stu_lean"), cue(OPEN + 5, "stu_mouth"),
                    cue(PICK + 40, "stu_watch"), cue(HUSH - 20, "stu_uneasy"))),
            student("student_b", false, 2.05, -0.1, 90, List.of(cue(0, "stu_watch"), cue(LAYERS[0] + 6, "stu_laugh"), cue(LAYERS[1] + 14, "stu_lean"), cue(OPEN + 3, "stu_recoil"),
                    cue(ARGUE, "stu_disgust"), cue(ARGUE + 60, "stu_watch"), cue(HUSH - 14, "stu_uneasy"))),
            student("student_c", false, 0.15, 1.2, 180, List.of(cue(0, "stu_fold"), cue(OPEN + 6, "stu_recoil"), cue(PICK + 30, "stu_fold"), cue(ARGUE + 42, "stu_away"),
                    cue(ARGUE + 100, "stu_fold"), cue(HUSH - 30, "stu_uneasy_b"))));

    @Override
    List<Person> people() {
        return PEOPLE;
    }

    @Override
    ItemStack holding(float t) {
        return t < PICK ? ItemStack.EMPTY : ScenePieces.prop("finger_held");
    }

    private static ItemStack finger() {
        return new ItemStack(Keepsakes.of(Thought.YUJI));
    }

    @Override
    long hour(float t) {
        return 18000;
    }

    // ---------------------------------------------------------------- what lies on the table

    @Override
    void render(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, float t) {
        int off = 0;
        while (off < LAYERS.length && t >= LAYERS[off]) off++;
        if (off < LAYERS.length) {
            // Worked at: it rocks a little before each layer gives.
            float near = Mth.clamp((t - LAYERS[off] + 26) / 26, 0, 1), rock = t < PEEL ? 0 : near * Mth.sin(t * 0.7f) * 0.05f;
            double h = (3.0 - 0.45 * off) / 16 * BUNDLE;
            ScenePieces.item(c, ps, cam, level, s, ScenePieces.prop("bundle_" + off), new Vec3(0.02 * rock, TOP + h + 0.012, -0.12),
                    new Quaternionf().rotationY((float) Math.PI / 2 + 0.12f + rock).rotateZ(rock * 0.8f), BUNDLE);
        } else if (t < PICK) {
            ScenePieces.item(c, ps, cam, level, s, finger(), new Vec3(0, TOP + 0.035, -0.14), new Quaternionf().rotationY(0.5f).rotateX((float) Math.PI / 2), 0.36f);
        }
        // Each sheet, drawn off to one side and let fall there.
        for (int i = 0; i < off; i++) {
            float k = Mth.clamp((t - LAYERS[i]) / 11f, 0, 1), e = k * k * (3 - 2 * k);
            int side = i % 2 == 0 ? 1 : -1;
            // (One's left is +x here: the hand that drew it.)
            double x = side * (0.18 + (0.72 + 0.05 * i) * e), z = -0.12 + (i == 4 ? 0.1 : 0.16 - 0.13 * i) * e, y = TOP + 0.02 + 0.012 * i + 0.22 * Math.sin(Math.PI * k);
            float size = i == 4 ? 0.34f : 0.55f - 0.04f * i;
            ScenePieces.item(c, ps, cam, level, s, ScenePieces.prop("sheet_" + "abcba".charAt(i)), new Vec3(x, y, z),
                    new Quaternionf().rotationY(0.4f + i * 1.3f).rotateZ(side * (1 - e) * 1.1f).rotateX((1 - e) * 0.5f), size);
        }
    }

    // ---------------------------------------------------------------- tick by tick

    private static BlockState lit(Block b, boolean on) {
        return b.defaultBlockState().setValue(BlockStateProperties.LIT, on);
    }

    /** The lamp at this instant: as it is; a shade less with every dip; out. */
    private static BlockState lamp(int t) {
        Block copper = Blocks.COPPER_BULB.waxed().unaffected();
        if (t >= DARK && t < LIGHT) return lit(copper, false);
        if (t >= LIGHT) return t < LIGHT + 3 || t >= LIGHT + 6 ? null : lit(copper, false);
        for (int d : DIPS) if (t >= d && t < d + 9) return lit(copper, (t - d) / 2 % 2 == 1);
        return t >= DIPS[3] ? lit(Blocks.COPPER_BULB.waxed().weathered(), true) : t >= DIPS[0] ? lit(Blocks.COPPER_BULB.waxed().exposed(), true) : null;
    }

    @Override
    void tick(ClientLevel level, Stage s, int was, int t) {
        SanctumClient.set(level, s, 0, 3, 0, lamp(t));
        // (The middle leaf is folded behind the others while they stand open.)
        if (at(was, t, SHUT)) for (int y = 0; y <= 1; y++) for (int x = -1; x <= 1; x++) {
            BlockState d = SanctumClient.there(level, s, x == 0 ? -1 : x, y, -7);
            if (d.hasProperty(BlockStateProperties.OPEN)) SanctumClient.set(level, s, x, y, -7, d.setValue(BlockStateProperties.OPEN, false));
        }
        // Dust in the lamp's light, more of it when paper comes away.
        var rnd = level.getRandom();
        if (t % 5 == 0 && t < DARK) {
            Vec3 p = s.at(rnd.nextGaussian() * 0.9, 1.3 + rnd.nextFloat() * 1.5, rnd.nextGaussian() * 0.9);
            Puffs.add(level, ParticleTypes.WHITE_ASH, p.x, p.y, p.z, 0, 0, 0);
        }
        for (int l : LAYERS) if (at(was, t, l)) for (int i = 0; i < 7; i++) {
            Vec3 p = s.at(rnd.nextGaussian() * 0.25, 1.15, -0.1 + rnd.nextGaussian() * 0.2);
            Puffs.add(level, ParticleTypes.WHITE_ASH, p.x, p.y, p.z, 0, 0.02, 0);
        }
        sounds(level, s, was, t);
    }

    private static void sounds(ClientLevel level, Stage s, int was, int t) {
        if (t < THERE && t % 10 == 5) ScenePieces.play(level, s, 0, 0, s.sanctum().script.hero(t).z, ModSounds.get("real_step_wood"), 0.4f, 0.85f + 0.08f * (t / 10 % 2));
        // Paper: picked at, then coming away.
        if (t >= PEEL + 10 && t < OPEN) for (int i = 0; i < LAYERS.length; i++) {
            if (at(was, t, LAYERS[i] - 24) || at(was, t, LAYERS[i] - 13)) ScenePieces.play(level, s, 0, 1, 0, ModSounds.get("real_step_soft"), 0.35f, 1.7f);
            if (at(was, t, LAYERS[i])) {
                ScenePieces.play(level, s, 0, 1, 0, ModSounds.get("real_page"), 1.2f, 0.75f + 0.05f * i);
                ScenePieces.play(level, s, 0, 1, 0, ModSounds.get("real_cloth"), 0.5f, 1.3f);
            }
        }
        if (at(was, t, OPEN)) {
            ScenePieces.play(level, s, 0, 1, 0, ModSounds.get("real_page"), 1.2f, 0.6f);
            ScenePieces.play(level, s, 0, 1, 0, ModSounds.get("real_drone"), 0.5f, 0.6f);
        }
        if (at(was, t, OPEN + 4)) ScenePieces.play(level, s, 1, 0, 0, ModSounds.get("real_step_wood"), 0.9f, 0.8f);
        if (at(was, t, OPEN + 7)) ScenePieces.play(level, s, 0, 0, 2, ModSounds.get("real_step_wood"), 0.8f, 0.7f);
        if (at(was, t, PICK)) ScenePieces.play(level, s, 0, 1, -0.3, ModSounds.get("real_cloth"), 0.5f, 0.6f);
        // The lamp giving; the glass in the cabinets; a slow knock, that is a heart, and not one of theirs.
        for (int d : DIPS) if (t >= d && t < d + 9 && (t - d) % 2 == 0) ScenePieces.play(level, s, 0, 3, 0, ModSounds.get("real_latch"), 0.5f, 1.5f);
        if (t >= ARGUE + 70 && t < DARK && t % 37 == 0) ScenePieces.play(level, s, t % 2 == 0 ? 7 : -7, 1.5, t % 5, ModSounds.get("real_glass_tap"), 0.4f, 1.6f);
        int beat = t < HUSH ? 0 : t < HUSH + 90 ? 30 : 22;
        if (t >= HUSH + 10 && t < DARK && t % beat == 0) ScenePieces.play(level, s, 0, 1.2, -0.6, ModSounds.get("real_heart"), 0.35f + 0.9f * (t - HUSH) / (DARK - HUSH), 0.7f);
        if (at(was, t, SHUT)) ScenePieces.play(level, s, 0, 1, -7, ModSounds.get("real_door_close"), 0.8f, 0.55f);
        if (at(was, t, DARK)) ScenePieces.play(level, s, 0, 3, 0, ModSounds.get("real_latch"), 1.4f, 0.6f);
        if (at(was, t, LIGHT)) ScenePieces.play(level, s, 0, 3, 0, ModSounds.get("real_latch"), 1.4f, 0.8f);
        // A few low notes under the unwrapping, further apart than one would like. After it is open: none.
        if (t >= THERE && t < OPEN - 8 && t % 26 == 0) {
            Vec3 ear = Minecraft.getInstance().gameRenderer.mainCamera().position();
            int n = new int[] {6, 9, 8, 13, 12, 9, 5}[t / 26 % 7];
            ScenePieces.note(level, ear, ModSounds.get("real_note_keys"), n, 0.3f);
            if (t / 26 % 3 == 0) ScenePieces.note(level, ear, ModSounds.get("real_note_bass"), n, 0.3f);
        }
    }

    // ---------------------------------------------------------------- the shots

    private static Vec3 v(double x, double y, double z) {
        return new Vec3(x, y, z);
    }

    private static double ease(double k) {
        return k * k * (3 - 2 * k);
    }

    @Override
    void shots(SanctumCamera.Cut cut) {
        // Down the passage behind you, to the light at its end; then you, coming in, past their shoulders.
        cut.to(44, 55, k -> cut.f(v(0.45, 1.75, cut.me().z - 2.5), v(0.1, 1.35, 1)));
        cut.to(THERE + 6, 50, k -> cut.f(v(1.0 - 0.25 * k, 1.75, 3.0), v(0, 1.4, cut.me().z)));
        // Slowly round the four of you.
        cut.to(PEEL, 52, k -> {
            double a = Math.toRadians(-78 + 52 * k);
            return cut.f(v(3.9 * Math.sin(a), 2.45 - 0.25 * k, 3.7 * Math.cos(a)), v(0, 1.2, 0));
        });
        // The hands; the one who laughs; the hands; the one who doesn't; the last of it.
        cut.to(LAYERS[0] + 12, 46, k -> cut.f(v(1.45 - 0.15 * k, 1.85, -1.15), v(-0.1, 1.08, -0.05)));
        cut.to(LAYERS[1] - 6, 40, k -> cut.f(v(0.45 + 0.1 * k, 1.6, 0.75), v(2.1, 1.5, -0.1)));
        cut.to(LAYERS[2] + 8, 42, k -> cut.f(v(-0.95 + 0.15 * k, 1.75, 0.95), v(0.05, 1.05, -0.2)));
        cut.to(LAYERS[3] + 4, 40, k -> cut.f(v(-0.75, 1.6, -0.35), v(0.15, 1.52, 1.2)));
        cut.to(OPEN, 40, k -> cut.f(v(0.25, 1.95 - 0.25 * k, 0.75), v(0, 1.05, -0.15)));
        // Straight down on it. Their faces, all at once. Hers.
        cut.to(OPEN + 34, 40, k -> cut.f(v(0.02, 2.3 - 0.55 * ease(k), 0.12), v(0, 1.0, -0.14)));
        cut.to(OPEN + 66, 56, k -> cut.f(v(1.7 - 0.2 * k, 1.9, -2.9), v(-0.2, 1.3, 0.4)));
        cut.to(PICK - 12, 40, k -> cut.f(v(-0.55 - 0.12 * k, 1.6, 0.6), v(-2.1, 1.5, 0.1)));
        // Picked up; turned over; you.
        cut.to(PICK + 34, 46, k -> cut.f(v(0.75, 1.35 + 0.25 * k, 0.7), v(-0.05, 1.1 + 0.25 * ease(k), -0.6)));
        cut.to(PICK + 74, 30, k -> cut.f(v(0.55 - 0.1 * k, 1.6, 0.35), v(-0.05, 1.35, -0.6)));
        cut.to(ARGUE, 42, k -> cut.f(v(0.6 - 0.25 * k, 1.62, 0.75), v(0, 1.55, -0.98)));
        // Face to face, each a little shorter than the last.
        cut.to(ARGUE + 44, 38, k -> cut.f(v(0.5, 1.62, 0.7), v(2.1, 1.52, -0.1)));
        cut.to(ARGUE + 84, 38, k -> cut.f(v(-0.7, 1.6, -0.4), v(0.15, 1.52, 1.2)));
        cut.to(ARGUE + 122, 40, k -> cut.f(v(-0.55, 1.6, 0.6), v(0, 1.55, -0.98)));
        cut.to(ARGUE + 156, 36, k -> cut.f(v(0.6, 1.6, 0.6), v(2.1, 1.54, -0.1)));
        cut.to(ARGUE + 186, 36, k -> cut.f(v(-0.7, 1.6, 0.7), v(-2.1, 1.52, 0.1)));
        cut.to(ARGUE + 214, 50, k -> cut.f(v(0.9, 1.5, -2.3), v(0, 3.2, 0)));
        cut.to(HUSH, 36, k -> cut.f(v(-0.6, 1.62, -0.35), v(0.15, 1.54, 1.2)));
        // Nobody speaks. One long look at it, closer all the time.
        cut.to(DARK, 48, k -> {
            double e = ease(k);
            return cut.f(v(-2.5 + 2.1 * e, 2.1 - 0.6 * e, 2.4 - 2.35 * e), v(-0.05 * e, 1.25 + 0.12 * e, -0.2 - 0.42 * e));
        });
        cut.to(LIGHT, 48, k -> cut.f(v(-0.4, 1.5, 0.05), v(-0.05, 1.37, -0.62)));
        // And then there is only you.
        cut.to(END, 60, k -> cut.f(v(1.6 + 0.5 * k, 2.5 + 0.3 * k, 4.6 + 1.1 * k), v(0, 1.2, -0.7)));
    }

    // ---------------------------------------------------------------- over it

    private static final int HERS = 0xFFE9DDB8, HIS = 0xFFF0A080, COAT = 0xFFB9C4D6;

    @Override
    Voice voice(int color) {
        return switch (color) {
            case HERS -> new Voice("bright", 1.44f, 0.18f);
            case HIS -> new Voice("soft", 0.8f, 0.16f);
            case COAT -> new Voice("rough", 0.82f, 0.06f);
            default -> super.voice(color);
        };
    }

    @Override
    List<Line> lines() {
        return List.of(
                new Line(THERE + 6, THERE + 58, "It was right at the bottom of the last crate. Under everything.", HERS),
                new Line(THERE + 64, PEEL - 6, "Don't you want to know what's in it?", HERS),
                new Line(PEEL + 8, PEEL + 44, "Careful.", COAT),
                new Line(LAYERS[0] + 14, LAYERS[1] - 8, "Ha. Who wraps anything this many times?", HIS),
                new Line(LAYERS[2] + 12, LAYERS[3] + 2, "Somebody who never wanted it opened.", COAT),
                new Line(OPEN + 68, PICK - 14, "Is that... a finger?", HERS),
                new Line(ARGUE + 4, ARGUE + 42, "That's disgusting.", HIS),
                new Line(ARGUE + 47, ARGUE + 82, "Throw it away.", COAT),
                new Line(ARGUE + 87, ARGUE + 120, "No. Wait.", YOU),
                new Line(ARGUE + 124, ARGUE + 154, "Put it down. Please.", HIS),
                new Line(ARGUE + 158, ARGUE + 185, "Did the lamp just...?", HERS));
    }

    @Override
    float black(float t) {
        // (Not quite black while the lamp is out: one can tell that they are still there. And then that they aren't.)
        return t >= DARK && t < LIGHT ? 0.72f + 0.28f * Mth.clamp((t - DARK - 3) / 5, 0, 1) : 0;
    }
}
