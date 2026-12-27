package dev.rick.jjk.client.sanctum;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.client.fx.ClientFx;
import dev.rick.jjk.firstdeath.Keepsakes;
import dev.rick.jjk.firstdeath.Thought;
import dev.rick.jjk.sanctum.EveningLine;
import dev.rick.jjk.sanctum.Stage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import dev.rick.jjk.client.cinematic.CinematicPanels;
import dev.rick.jjk.sanctum.Script;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;

import static dev.rick.jjk.sanctum.EveningLine.*;

/**
 * What moves in "The Evening Line": the train and its doors, the country going by outside it, the ticket on the ground, the
 * lamps, and every sound. Drawn, or stood on this screen only: the station itself is never touched.
 */
final class EveningLineScene extends Scene {
    static final Scene IT = new EveningLineScene();

    /** One block of the carriage, by its place in it. Doors (which: -1 or 1 to the side it slides) stand apart. */
    private record Part(int x, int y, int z, BlockState state, int door) {}

    private static final int HALF = 10;
    private static List<Part> car;

    private EveningLineScene() {}

    private static BlockState turned(BlockState b, Direction d) {
        return b.setValue(StairBlock.FACING, d);
    }

    private static List<Part> car() {
        if (car != null) return car;
        List<Part> c = new ArrayList<>();
        BlockState cream = Blocks.SMOOTH_QUARTZ.defaultBlockState(), teal = Blocks.WARPED_PLANKS.defaultBlockState(), floor = Blocks.SPRUCE_PLANKS.defaultBlockState(),
                glass = Blocks.GLASS.defaultBlockState(), roof = Blocks.CONCRETE.lightGray().defaultBlockState(), seat = turned(Blocks.MANGROVE_STAIRS.defaultBlockState(), Direction.SOUTH),
                lamp = Blocks.SEA_LANTERN.defaultBlockState(), frame = Blocks.POLISHED_ANDESITE.defaultBlockState();
        for (int x = -HALF; x <= HALF; x++) {
            boolean end = Math.abs(x) == HALF, door = x >= -5 && x <= -3 || x >= 2 && x <= 4;
            for (int z = 3; z <= 8; z++) {
                c.add(new Part(x, -1, z, z == 3 || z == 8 || end ? frame : floor, 0));
                if (z > 3 && z < 8) c.add(new Part(x, 4, z, !end && x % 4 == 0 && (z == 5 || z == 6) ? lamp : roof, 0));
            }
            for (int y = 0; y <= 3; y++) {
                BlockState wall = y == 0 ? teal : y == 3 ? cream : x % 3 == 0 ? cream : glass;
                if (!door || y == 3) c.add(new Part(x, y, 3, door ? teal : wall, 0));
                else if (x != -4 && x != 3) c.add(new Part(x, y, 3, y == 0 ? teal : glass, x == -5 || x == 2 ? -1 : 1));
                else c.add(new Part(x, y, 3, y == 0 ? teal : glass, x == -4 ? -1 : 1));
                c.add(new Part(x, y, 8, wall, 0));
                if (end) for (int z = 4; z <= 7; z++) c.add(new Part(x, y, z, y == 0 ? teal : y == 3 ? cream : z == 4 || z == 7 ? cream : glass, 0));
            }
            if (Math.abs(x) <= 8 && x != -6 && x != 6) c.add(new Part(x, 0, 7, seat, 0));
        }
        // Rails to hold on to.
        for (int x : new int[] {-6, 6}) for (int y = 0; y <= 3; y++) c.add(new Part(x, y, 7, Blocks.IRON_BARS.defaultBlockState(), 0));
        car = List.copyOf(c);
        return car;
    }

    // ---------------------------------------------------------------- drawn

    @Override
    void render(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, float t) {
        double train = train(t);
        if (!Double.isNaN(train)) {
            float open = doors(t) * 1.45f;
            BlockPos lit = BlockPos.containing(s.at(0, 1.5, 5));
            for (Part p : car()) {
                double x = p.x + train ;
                double z = p.z;
                if (p.door != 0) {
                    x += p.door * open;
                    if (open > 0.01) z -= 0.14;
                }
                ScenePieces.block(c, ps, cam, level, s, p.state, x, p.y, z, lit);
            }
        }
        if (t >= RIDE && t < COURAGE + 28) country(c, ps, cam, level, s, t);
        if (t >= NIGHT && t < s.sanctum().given) {
            ScenePieces.item(c, ps, cam, level, s, new ItemStack(Keepsakes.of(Thought.HAKARI)), FOUND.add(0, 0.03, 0), new Quaternionf().rotationY(0.5f).rotateX((float) Math.PI / 2), 0.62f);
        }
    }

    /** How far the train has come since the last station. */
    private static double gone(float t) {
        // (Flat out, then the twenty ticks it takes to stop.)
        float stop = COURAGE + 4;
        double v = 1.15;
        if (t <= stop) return v * (t - RIDE);
        double u = Math.min(20, t - stop);
        return v * (stop - RIDE + u - u * u / 40);
    }

    private static void country(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, float t) {
        double gone = gone(t);
        BlockPos lit = BlockPos.containing(s.at(0, 3, 12));
        BlockState hedge = Blocks.OAK_LEAVES.defaultBlockState(), post = Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState(), fence = Blocks.SPRUCE_PLANKS.defaultBlockState(),
                trunk = Blocks.OAK_LOG.defaultBlockState(), flowers = Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState();
        for (int i = -26; i <= 26; i++) {
            long n = (long) Math.floor(gone) + i;
            double x = n - gone;
            int r = (int) (Math.floorMod(n * 7349L + 91, 97L));
            ScenePieces.block(c, ps, cam, level, s, r % 11 == 0 ? flowers : hedge, x, -1, 11, lit);
            if (r % 3 != 0) ScenePieces.block(c, ps, cam, level, s, hedge, x, 0, 11 + (r & 1), lit);
            if (Math.floorMod(n, 14L) == 0) for (int y = -1; y < 6; y++) ScenePieces.block(c, ps, cam, level, s, post, x, y, 10, lit);
            if (Math.floorMod(n, 23L) == 4) {
                for (int y = -1; y < 3; y++) ScenePieces.block(c, ps, cam, level, s, trunk, x, y, 13, lit);
                for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) for (int y = 3; y < 5; y++) ScenePieces.block(c, ps, cam, level, s, hedge, x + a, y, 13 + b, lit);
            }
            if (Math.floorMod(n, 4L) == 0) ScenePieces.block(c, ps, cam, level, s, fence, x, 0, 9.6, lit);
        }
    }

    // ---------------------------------------------------------------- stood and sounded, tick by tick

    /** The lamps under the roof, and what else burns: lit or not, row by row from the machine when it is all of them. */
    private static void lamps(ClientLevel level, Stage s, boolean on) {
        for (int x = -15; x <= 15; x += 6) for (int z : new int[] {-2, 0}) lamp(level, s, x, 4, z, on);
    }

    private static void lamp(ClientLevel level, Stage s, int x, int y, int z, boolean on) {
        BlockState b = SanctumClient.there(level, s, x, y, z);
        if (b.hasProperty(BlockStateProperties.LIT)) SanctumClient.set(level, s, x, y, z, on ? b.setValue(BlockStateProperties.LIT, true) : null);
    }

    @Override
    void tick(ClientLevel level, Stage s, int was, int t) {
        // Light in the carriage for as long as there is one, and the bench's strip of country cleared while it runs.
        boolean train = !Double.isNaN(train(t));
        for (int x = -8; x <= 8; x += 4) for (int z = 5; z <= 6; z++) SanctumClient.set(level, s, x, 2, z, train ? Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 13) : null);
        if (at(was, t, RIDE)) for (int x = -22; x <= 22; x++) for (int z = 9; z <= 13; z++) for (int y = 5; y >= -1; y--) {
            if (!SanctumClient.there(level, s, x, y, z).isAir() && !(Math.abs(x) >= 22)) SanctumClient.set(level, s, x, y, z, Blocks.AIR.defaultBlockState());
        }
        if (at(was, t, COURAGE + 28)) for (int x = -21; x <= 21; x++) for (int z = 9; z <= 13; z++) for (int y = -1; y <= 5; y++) SanctumClient.set(level, s, x, y, z, null);
        if (at(was, t, 0) || at(was, t, RAIN)) lamps(level, s, true);
        if (at(was, t, MORNING)) lamps(level, s, false);
        if (at(was, t, NIGHT)) {
            lamps(level, s, false);
            lamp(level, s, 9, 1, -5, true);
            lamp(level, s, 9, 1, -4, true);
        }
        // All of them.
        for (int i = 0; i < 9; i++) if (at(was, t, WIN + 10 + i * 5)) {
            for (int x = -15; x <= 15; x += 6) if (Math.abs(x - 9) / 6 + (x < 9 ? 1 : 0) == i || i == 0 && x == 9) {
                lamp(level, s, x, 4, -2, true);
                lamp(level, s, x, 4, 0, true);
                ScenePieces.play(level, s, x, 4, -1, SoundEvents.COPPER_BULB_TURN_ON, 1.2f, 0.9f + i * 0.08f);
            }
        }
        sounds(level, s, was, t);
        if (t >= WIN + 4 && t % 2 == 0) {
            var rnd = level.getRandom();
            for (int i = 0; i < 5; i++) {
                Vec3 at = s.at(6.2 + rnd.nextGaussian() * 3, 3.6 + rnd.nextFloat(), -2 + rnd.nextGaussian() * 1.6);
                level.addParticle(rnd.nextInt(3) == 0 ? ParticleTypes.CHERRY_LEAVES : new DustParticleOptions(rnd.nextBoolean() ? 0xFFD34A : 0x8FF0C0, 1f), at.x, at.y, at.z, 0, -0.03, 0);
            }
        }
    }

    private static void sounds(ClientLevel level, Stage s, int was, int t) {
        // Steps, on boards and stone.
        boolean walking = t < 96 || t >= DAYS + 80 && t < RAIN || t >= NIGHT && t < TICKET - 8 || t >= COURAGE && t < COURAGE + 30 || t >= AWAY - 26 && t < AWAY - 4;
        if (walking && t % 8 == 0) {
            Vec3 h = EveningLine.hero(t);
            ScenePieces.play(level, s, h.x, 0, h.z, SoundEvents.STONE_STEP, 0.35f, 0.95f + 0.1f * (t / 8 % 2));
        }
        if (t >= COURAGE + 44 && t < COURAGE + 92 && t % 3 == 0) ScenePieces.play(level, s, 3.5, 0, 2, SoundEvents.WOOD_STEP, 0.4f, 0.9f + t % 5 * 0.05f);
        // The train: over the joints, its brakes, its doors, its bell.
        float speed = speed(t);
        if (speed > 0) {
            int gap = Math.round(14 / Math.max(0.35f, speed));
            if (t % gap == 0 || t % gap == 3) ScenePieces.play(level, s, 0, -1, 5, SoundEvents.CHAIN_PLACE, 0.5f, 0.55f);
        }
        boolean coming = t >= HAND - 30 && t < HAND + 30, going = t >= AWAY + 10 && t < NIGHT;
        if ((coming || going) && (t % 7 == 0 || t % 7 == 2)) ScenePieces.play(level, s, train(t), 0, 5, SoundEvents.CHAIN_PLACE, 2.2f, 0.55f);
        if (at(was, t, HAND - 34) || at(was, t, AWAY + 10)) ScenePieces.play(level, s, t < AWAY ? -20 : 0, 2, 5, SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(2).value(), 0.5f, 1.5f);
        for (int b : new int[] {COURAGE + 26, HAND + 36}) if (at(was, t, b)) {
            ScenePieces.play(level, s, 3, 1, 3, SoundEvents.FIRE_EXTINGUISH, 0.35f, 1.7f);
            ScenePieces.play(level, s, 3, 1, 3, SoundEvents.IRON_DOOR_OPEN, 0.7f, 0.8f);
        }
        for (int b : new int[] {RIDE - 4, AWAY - 2}) if (at(was, t, b)) {
            ScenePieces.play(level, s, -3, 1, 3, SoundEvents.NOTE_BLOCK_BELL.value(), 0.7f, 1.05f);
            ScenePieces.play(level, s, -3, 1, 3, SoundEvents.IRON_DOOR_CLOSE, 0.8f, 0.8f);
        }
        // Pages.
        for (int b : new int[] {RIDE + 40, RIDE + 78, MORNING + 20, MORNING + 44}) if (at(was, t, b)) ScenePieces.play(level, s, 2.6, 1, 6, SoundEvents.BOOK_PAGE_TURN, 0.9f, 1);
        // A small tune that grows up with them: bare at first, whole when she takes his hand; and quicker for the win.
        if (t < WIN) tune(level, s, t);
        for (int i = 0; i < 6; i++) if (at(was, t, match(i))) ScenePieces.play(level, s, 6.2, 1.5, -2.3, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.5f, 0.8f + i * 0.12f);
        if (at(was, t, s.sanctum().given)) ScenePieces.play(level, s, 6.9, 0, -2.6, SoundEvents.ITEM_PICKUP, 0.4f, 1);
        if (at(was, t, WIN)) {
            ClientFx.sound("jackpot", s.at(6, 1, -2), 0.8f, 1);
            ScenePieces.play(level, s, 6, 1, -2, SoundEvents.PLAYER_LEVELUP, 0.8f, 1);
        }
    }

    private static final int[] TUNE = {4, 8, 11, 16, 15, 11, 8, 6, 4, 8, 11, 13, 11, 8, 6, 4};

    private static void tune(ClientLevel level, Stage s, int t) {
        // (Nothing at all while a hand is held out, nor over the numbers.)
        boolean quiet = t >= HAND + 26 && t < HAND + 64 || t >= TICKET - 10 || t >= COURAGE + 60 && t < MORNING;
        if (quiet || t % 9 != 0) return;
        int beat = t / 9;
        boolean full = t >= HAND + 64 && t < NIGHT, some = t >= MORNING;
        if (!some && beat % 2 == 1) return;
        Vec3 ear = Minecraft.getInstance().gameRenderer.mainCamera().position();
        int n = TUNE[beat % TUNE.length];
        ScenePieces.note(level, ear, SoundEvents.NOTE_BLOCK_HARP.value(), n, full ? 0.55f : 0.35f);
        if (some && beat % 4 == 0) ScenePieces.note(level, ear, SoundEvents.NOTE_BLOCK_BASS.value(), TUNE[beat / 4 * 4 % TUNE.length], 0.35f);
        if (full) ScenePieces.note(level, ear, SoundEvents.NOTE_BLOCK_CHIME.value(), n, 0.22f);
    }

    /** When the {@code i}th number is checked. */
    static int match(int i) {
        return NUMBERS + 6 + i * 10 + (i == 5 ? 6 : 0);
    }

    // ---------------------------------------------------------------- the people, the hours, the shots

    private static final List<Script.Cue> HER = List.of(new Script.Cue(0, "line_read"), new Script.Cue(COURAGE + 36, "line_walk"), new Script.Cue(MORNING, "line_stand_read"),
            new Script.Cue(MORNING + 42, "line_notice"), new Script.Cue(DAYS, "line_wave"), new Script.Cue(DAYS + 40, "line_talk"),
            new Script.Cue(DAYS + 80, "line_wait"), new Script.Cue(RAIN, "line_sit_talk"), new Script.Cue(RAIN + 62, "line_sit"),
            new Script.Cue(RAIN + 118, "line_sit_talk"), new Script.Cue(HAND, "line_wait"), new Script.Cue(HAND + 58, "line_take"),
            new Script.Cue(AWAY - 26, "line_stroll"), new Script.Cue(AWAY, "line_window_her"));
    private static final String[] LOOKS = {"commuter_a", "commuter_b", "commuter_c", "commuter_a", "commuter_b"};

    @Override
    List<Person> people() {
        List<Person> all = new ArrayList<>();
        all.add(new Person("commuter_her", true, EveningLine::her, EveningLine::herYaw, HER,
                t -> t < COURAGE + 36 || t >= MORNING && t < DAYS ? new ItemStack(Items.BOOK) : ItemStack.EMPTY));
        for (int i = 0; i < EveningLine.crowd(); i++) {
            int n = i;
            all.add(new Person(LOOKS[i], false, t -> EveningLine.passer(n, t), t -> EveningLine.passerYaw(n, t),
                    List.of(new Script.Cue(RIDE, "line_strap"), new Script.Cue(COURAGE + 40 + EveningLine.late(i), "line_walk")), t -> ItemStack.EMPTY));
        }
        return all;
    }

    @Override
    ItemStack holding(float t) {
        return t < 1012 ? ItemStack.EMPTY : new ItemStack(Keepsakes.of(Thought.HAKARI));
    }

    @Override
    long hour(float t) {
        if (t < RIDE) return 12200;
        if (t < MORNING) return 12350;
        if (t < DAYS) return 700;
        if (t < DAYS + 40) return 3000;
        if (t < DAYS + 80) return 7000;
        if (t < RAIN) return 11700;
        return t < NIGHT ? 13400 : 18000;
    }

    @Override
    float rain(float t) {
        return t >= RAIN && t < NIGHT ? 1 : 0;
    }

    @Override
    float sway(float t) {
        return speed(t);
    }

    private static Vec3 v(double x, double y, double z) {
        return new Vec3(x, y, z);
    }

    @Override
    void shots(SanctumCamera.Cut cut) {
        // Another long day: along with him; then from inside, as he gets on.
        cut.to(60, 50, k -> cut.f(v(cut.me().x + 3.5 - 0.4 * k, 1.35, 1.75), v(cut.me().x, 1.3, cut.me().z)));
        cut.to(RIDE, 58, k -> cut.f(v(-1.0, 1.75, 6.7), v(-3.4, 1.35, Math.min(5, cut.me().z + 0.6))));
        // Past his shoulder to her; the book; him, not looking.
        cut.to(RIDE + 58, 48, k -> cut.f(v(-3.9 + 0.35 * k, 1.85, 4.75), v(2.6, 1.05, 6.7)));
        cut.to(RIDE + 98, 42, k -> cut.f(v(2.1 + 0.2 * k, 1.5 - 0.05 * k, 5.35 + 0.15 * k), v(3.6, 1.0, 7.1)));
        cut.to(COURAGE, 40, k -> cut.f(v(-0.35 - 0.2 * k, 1.5, 6.1), v(-2.2, 1.5, 5.2)));
        // He walks over; and there are people everywhere; and nobody by the window.
        cut.to(COURAGE + 28, 50, k -> cut.f(v(cut.me().x - 1.9, 1.75, 4.65), v(3.2, 1.15, 6.7)));
        cut.to(COURAGE + 74, 60, k -> cut.f(v(-1.9 + 0.3 * k, 1.75, 6.2), v(3.0, 1.15, 5.0)));
        cut.to(MORNING, 46, k -> cut.f(v(1.9 + 0.35 * k, 1.45, 5.4), v(3.65, 0.75, 7.3)));
        // The next morning.
        cut.to(MORNING + 42, 52, k -> cut.f(v(-6.3 + 0.4 * k, 1.75, 1.7), v(0.2, 1.2, 0.2)));
        cut.to(DAYS, 40, k -> cut.f(v(-1.35 + 0.35 * k, 1.5, 0.75), v(0.9, 1.4, 0.3)));
        // Three days.
        cut.to(DAYS + 40, 56, k -> cut.f(v(-1.5, 1.7, 7.6 - 0.4 * k), v(-1.5, 1.35, 0.3)));
        cut.to(DAYS + 80, 48, k -> cut.f(v(0.35 * k, 1.5, 2.85), v(0, 1.25, 0.3)));
        cut.to(RAIN, 50, k -> cut.f(v(-3.1, 1.75, 1.35 - 0.1 * k), v(-7.2, 1.25, 0.2)));
        // Rain, and no train: slowly in from across the line; close; and there it comes.
        cut.to(RAIN + 104, 52, k -> cut.f(v(-4.4, 1.9 - 0.45 * k, 8.4 - 5.2 * k), v(-4.4, 1.3 - 0.2 * k, -3.3)));
        cut.to(HAND - 34, 46, k -> cut.f(v(-2.0 - 0.15 * k, 1.3, -1.75), v(-4.5, 1.05, -3.3)));
        cut.to(HAND, 60, k -> cut.f(v(1.9 - 0.3 * k, 1.75, 0.6), v(-9, 1.6, 4.6)));
        // The hand; then both of them against the light, getting on.
        cut.to(HAND + 24, 52, k -> cut.f(v(-3.55, 1.5, -2.9 + 0.15 * k), v(-3.55, 1.25, 1)));
        cut.to(HAND + 82, 38, k -> cut.f(v(-3.55, 1.25, 2.6 - 0.45 * k), v(-3.55, 1.0, 0.3)));
        cut.to(AWAY, 56, k -> cut.f(v(-3.55 - 0.3 * k, 1.6, -3.1), v(-3.55, 1.3, 3)));
        // Away together.
        cut.to(NIGHT, 50, k -> {
            double x = Math.min(16, train(SanctumClient.now()));
            return cut.f(v(1.6 + 0.15 * x, 1.75, 0.6), v(x, 1.5, 4.6));
        });
        // Home alone, on air; the ground by the machine.
        cut.to(TICKET - 12, 52, k -> cut.f(v(cut.me().x + 3.1, 1.45, -2.6), v(cut.me().x, 1.2, cut.me().z)));
        cut.to(NUMBERS, 56, k -> cut.f(v(8.0 - 0.15 * k, 0.32 + 0.35 * k, -1.35), v(6.45, 0.75 + 0.25 * k, -2.45)));
        // The numbers: closer, and closer.
        cut.to(WIN, 44, k -> cut.f(v(8.0 - 0.75 * k, 1.5, -1.55 - 0.3 * k), v(6.15, 1.38, -2.35)));
        cut.to(WIN + 30, 56, k -> cut.f(v(8.3, 1.2, -1.3), v(6.15, 1.2, -2.35)));
        // Every lamp in the place.
        cut.to(END, 66, k -> {
            double e = k * k * (3 - 2 * k);
            return cut.f(v(6.6 + 2.4 * e, 1.7 + 6.6 * e, 1.9 + 16 * e), v(6.1 - 5 * e, 1.3 + 5.2 * e, -2.4 - 2 * e));
        });
    }

    // ---------------------------------------------------------------- over it

    private static final int HERS = 0xFFF2C35A;
    private static final int[] DRAWN = {4, 13, 21, 28, 36, 42};

    @Override
    List<Line> lines() {
        return List.of(
                new Line(MORNING + 58, DAYS - 4, "Morning.", HERS),
                new Line(DAYS + 44, DAYS + 78, "So what happens in the end?", YOU),
                new Line(RAIN + 14, RAIN + 58, "If you could take a train anywhere?", HERS),
                new Line(RAIN + 64, RAIN + 112, "The sea. I've never seen it.", YOU),
                new Line(RAIN + 120, RAIN + 154, "...Me neither.", HERS),
                new Line(HAND + 30, HAND + 56, "Come with me?", YOU));
    }

    /** A blink at each turn of the story. */
    @Override
    float black(float t) {
        float b = 0;
        for (int cut : new int[] {RIDE, MORNING, RAIN, NIGHT}) b = Math.max(b, 1 - Math.abs(t - cut) / 7);
        for (int cut : new int[] {DAYS, DAYS + 40, DAYS + 80, HAND}) b = Math.max(b, 0.7f * (1 - Math.abs(t - cut) / 4));
        return b;
    }

    @Override
    void hud(GuiGraphicsExtractor g, Font font, float t, int w, int h) {
        if (t >= NUMBERS - 4 && t < WIN + 26) ticket(g, font, t, w, h);
    }

    /** The slip and the board's numbers above it, ringed one by one. */
    private static void ticket(GuiGraphicsExtractor g, Font font, float t, int w, int h) {
        float in = SanctumHud.window(t, NUMBERS - 4, WIN + 26, 8, 8);
        int pw = 150, ph = 58, x = Math.round(w * 0.08f - (1 - in) * 60), y = Math.round(h * 0.5f - ph / 2f);
        g.fill(x - 1, y - 1, x + pw + 1, y + ph + 1, SanctumHud.tint(in, 0x3A2A10));
        g.fill(x, y, x + pw, y + ph, SanctumHud.tint(in, 0xF6EBCB));
        g.fill(x, y, x + pw, y + 12, SanctumHud.tint(in, 0x2E8F63));
        CinematicPanels.labelCentered(g, font, "TONIGHT'S NUMBERS", x + pw / 2f, y + 3, 0.7f, 0xFFFFFFFF, in);
        boolean all = t >= WIN;
        for (int i = 0; i < 6; i++) {
            float cx = x + 15 + i * 24, hit = Mth.clamp((t - match(i)) / 4, 0, 1);
            String n = String.format(java.util.Locale.ROOT, "%02d", DRAWN[i]);
            if (hit > 0) {
                int r = Math.round(9 + 4 * (1 - hit)), px = Math.round(cx);
                boolean flash = all && (int) (t / 3 + i) % 2 == 0;
                g.fill(px - r, y + 34 - r, px + r, y + 34 + r, SanctumHud.tint(in * hit, flash ? 0xFFD84A : 0x2E8F63));
                g.fill(px - r + 2, y + 34 - r + 2, px + r - 2, y + 34 + r - 2, SanctumHud.tint(in * hit, 0xFFF7DC));
            }
            g.text(font, n, Math.round(cx - font.width(n) / 2f), y + 30, SanctumHud.tint(in, 0x2A1F10), false);
        }
    }
}
