package dev.rick.jjk.client.bearer;

import dev.rick.jjk.bearer.Bout;
import dev.rick.jjk.bearer.ChamberPayload;
import dev.rick.jjk.bearer.FingerBearer;
import dev.rick.jjk.client.camera.CameraDirector;
import dev.rick.jjk.client.camera.Frame;
import dev.rick.jjk.client.fx.ScreenEffects;
import dev.rick.jjk.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * Into the detention centre's hall (docs/FINGER_BEARER.md): they walk in and look up, the door falls shut behind them, the lights go out one
 * tier after another; and when there is light again there is something else in there. By then it is another hall ({@code bearer/Bout}), which
 * nobody can tell. All of it on the one player's screen only, and once: whoever comes back for another try only has the lights go out.
 */
public final class ChamberClient {
    private static final int LOOKS_UP = 34, TURNS = 74, SHUTS = 90, LAST_LIGHT = 101;
    /** From where to where they walk, from the middle of the floor. */
    private static final Vec3 IN = new Vec3(0.5, 0, -17.6), TO = new Vec3(0, 0, -7);

    private static int kind = ChamberPayload.OFF, age;
    private static Vec3 floor = Vec3.ZERO, from = Vec3.ZERO;
    /** What of the real one only looks otherwise to them for the moment: its door. */
    private static final Map<BlockPos, BlockState> SHUT = new HashMap<>();
    @Nullable private static FingerBearer curse;
    private static float fov = 60;

    public static final CameraDirector.Stage STAGE = new CameraDirector.Stage() {
        @Override
        public double[] apply(Vec3 pos, float yaw, float pitch) {
            Frame f = filming() ? shot() : null;
            return f == null ? null : f.array();
        }

        @Override
        public boolean last() {
            return filming();
        }

        @Override
        public float fov() {
            return filming() ? fov : Float.NaN;
        }
    };

    private ChamberClient() {}

    public static void handle(ChamberPayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        open(mc);
        kind = p.kind();
        floor = p.floor();
        from = mc.player.position();
        age = 0;
        curse = null;
        if (kind == ChamberPayload.ENTERS || kind == ChamberPayload.THERE) face(mc.player, 0, 0);
    }

    public static void clear() {
        kind = ChamberPayload.OFF;
        curse = null;
        SHUT.clear();
    }

    /** Whether they have no say in it. */
    public static boolean mine() {
        return kind == ChamberPayload.WALK || kind == ChamberPayload.DARK || kind == ChamberPayload.ENTERS && age < Bout.GIVEN || kind == ChamberPayload.THERE && age < 15;
    }

    public static boolean filming() {
        return kind == ChamberPayload.WALK || kind == ChamberPayload.ENTERS && age < Bout.GIVEN;
    }

    private static void face(LocalPlayer p, float yaw, float pitch) {
        p.setYRot(yaw);
        p.setXRot(pitch);
        p.setYHeadRot(yaw);
        p.setYBodyRot(yaw);
    }

    private static void sound(Minecraft mc, Vec3 at, String name, float volume, float pitch) {
        mc.level.playLocalSound(at.x, at.y, at.z, ModSounds.get(name), SoundSource.PLAYERS, volume, pitch, false);
    }

    public static void tick(Minecraft mc) {
        if (kind == ChamberPayload.OFF) return;
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) {
            clear();
            return;
        }
        age++;
        Vec3 ear = p.getEyePosition();
        switch (kind) {
            case ChamberPayload.WALK -> {
                walk(p);
                if (age == 2) sound(mc, floor.add(0, 6, 0), "real_drone", 0.8f, 0.5f);
                // (Something, somewhere up there.)
                if (age == 48) sound(mc, floor.add(9, 12, 8), "real_metal_heavy", 0.9f, 0.5f);
                if (age == SHUTS) shut(mc);
                if (age >= LAST_LIGHT - 6 && age <= LAST_LIGHT + 6 && (age - LAST_LIGHT) % 6 == 0) sound(mc, ear, "real_latch", 1.3f, 0.55f - 0.01f * (age - LAST_LIGHT));
                if (age == LAST_LIGHT + 12) sound(mc, ear, "real_breath", 0.9f, 0.9f);
            }
            case ChamberPayload.DARK -> {
                if (age == 1) sound(mc, ear, "real_latch", 1.3f, 0.5f);
            }
            case ChamberPayload.ENTERS -> {
                p.setDeltaMovement(0, p.getDeltaMovement().y, 0);
                float turn = 0;
                // (It isn't in front of them any more. They look; and they know.)
                if (age > Bout.NOWHERE) turn = 24 * Mth.sin(Math.min(1, (age - Bout.NOWHERE) / 12f) * (float) Math.PI * 1.5f) * Math.max(0, 1 - (age - Bout.NOWHERE) / 26f);
                p.setYRot(0);
                p.setYBodyRot(0);
                p.setYHeadRot(turn);
                p.setXRot(age > Bout.NOWHERE + 26 ? -4 : 0);
                curse = mc.level.getEntitiesOfClass(FingerBearer.class, p.getBoundingBox().inflate(40)).stream().findFirst().orElse(null);
                if (age == Bout.LIT || age == Bout.NEARER + 3 || age == Bout.NOWHERE + 3) sound(mc, ear, "real_latch", 1f, 0.7f);
                if (age == Bout.NEARER - 3 || age == Bout.NOWHERE - 3 || age == Bout.GIVEN - 4) sound(mc, ear, "real_latch", 1.3f, 0.5f);
                if (age == Bout.LIT + 2) sound(mc, floor.add(0, 2, 13), "real_drone", 0.9f, 0.45f);
                if (age == Bout.NOWHERE + 18) sound(mc, ear.add(0, 0.3, -1), "real_breath", 1.6f, 0.45f);
                if (age > Bout.LIT && age % Math.max(7, 24 - age / 8) == 0) sound(mc, ear, "real_heart", 0.5f + age / 140f, 0.8f + age / 600f);
                if (age == Bout.GIVEN) {
                    face(p, 0, 0);
                    p.setOldPosAndRot();
                    ScreenEffects.shake(0.5f, 8);
                }
                if (age > Bout.GIVEN + 20) clear();
            }
            case ChamberPayload.THERE -> {
                if (age > 40) clear();
            }
            default -> {}
        }
    }

    /** In, slower and slower. */
    private static void walk(LocalPlayer p) {
        double k = Mth.clamp(age / (double) SHUTS, 0, 1), on = 1 - Math.pow(1 - k, 1.5);
        Vec3 start = floor.add(IN), line = on < 0.12 ? from.lerp(floor.add(IN.lerp(TO, 0.12)), on / 0.12) : start.lerp(floor.add(TO), on), go = line.subtract(p.position());
        p.setDeltaMovement(0, p.getDeltaMovement().y, 0);
        if (age <= SHUTS + 4) p.move(MoverType.SELF, new Vec3(Mth.clamp(go.x, -0.4, 0.4), 0, Mth.clamp(go.z, -0.4, 0.4)));
        // Up at what hangs there; then round, at the noise.
        float up = age < LOOKS_UP ? 0 : Mth.clamp((age - LOOKS_UP) / 12f, 0, 1) * Mth.clamp((TURNS - age) / 10f, 0, 1), round = Mth.clamp((age - SHUTS - 2) / 4f, 0, 1);
        p.setYRot(0);
        p.setYBodyRot(26 * round);
        p.setYHeadRot(18 * Mth.sin(age * 0.06f) * up + 78 * round);
        p.setXRot(-38 * up + 3);
    }

    /** The door. (Only for them: it stands open still.) */
    private static void shut(Minecraft mc) {
        BlockState panel = Blocks.IRON_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.FACING, Direction.NORTH).setValue(TrapDoorBlock.OPEN, true), steel = Blocks.IRON_BLOCK.defaultBlockState();
        BlockPos mid = BlockPos.containing(floor);
        for (int x = -1; x <= 2; x++) for (int y = 0; y <= 3; y++) for (int z = -20; z <= -19; z++) {
            BlockPos at = mid.offset(x, y, z);
            SHUT.put(at, mc.level.getBlockState(at));
            mc.level.setBlock(at, z == -19 ? panel : steel, 2 | 16);
        }
        Vec3 at = floor.add(0.5, 1.5, -19);
        sound(mc, at, "real_iron_door", 2f, 0.6f);
        sound(mc, at, "real_boom", 1f, 0.9f);
        ScreenEffects.shake(0.7f, 9);
    }

    private static void open(Minecraft mc) {
        if (mc.level != null) SHUT.forEach((at, s) -> {
            if (mc.level.hasChunkAt(at)) mc.level.setBlock(at, s, 2 | 16);
        });
        SHUT.clear();
    }

    // ---------------------------------------------------------------- the pictures

    private static float partial() {
        return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
    }

    private static double ease(double k) {
        k = Mth.clamp(k, 0, 1);
        return k * k * (3 - 2 * k);
    }

    @Nullable
    private static Frame shot() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return null;
        float partial = partial(), t = age + partial;
        Vec3 me = p.getPosition(partial);
        double sway = 0.012, sx = Math.sin(t * 0.13) * sway, sy = Math.sin(t * 0.19 + 1) * sway;
        if (kind == ChamberPayload.WALK) {
            if (t < LOOKS_UP) {
                // All of it, and somebody small in the door.
                double k = ease(t / LOOKS_UP);
                fov = (float) Mth.lerp(k, 46, 40);
                return new Frame(floor.add(-1.6 + sx, 1.0 + sy, 13.4 - 0.9 * k), me.add(0, 2.6 - 0.9 * k, 0));
            }
            if (t < TURNS) {
                // At their back, and up with their eyes.
                double k = (t - LOOKS_UP) / (TURNS - LOOKS_UP), up = ease(k * 1.5);
                fov = 72;
                return new Frame(me.add(-0.85 + sx, 1.25 - 0.35 * up + sy, -2.3 + 0.3 * k), me.add(0.5 * k, 2.0 + 6.5 * up, 6));
            }
            // Their face; the door, a long way back, and then shut.
            double k = ease((t - TURNS) / 20);
            fov = (float) Mth.lerp(k, 54, 46);
            return new Frame(me.add(0.95 + sx, 1.45 + sy, 2.15 - 0.25 * k), me.add(0.25, 1.52, 0));
        }
        FingerBearer e = curse;
        if (e == null) return new Frame(me.add(-0.9, 1.9, -2.6), me.add(0, 1.6, 8));
        Vec3 head = e.getPosition(partial).add(0, 2.05, 0);
        if (t < Bout.NEARER) {
            // Past their shoulder, all the way down the hall: nobody has moved.
            double k = ease((t - Bout.LIT) / (Bout.NEARER - Bout.LIT));
            fov = (float) Mth.lerp(k, 44, 17);
            return new Frame(me.add(-0.75 + sx, 1.72 + sy, -1.9), head.add(0, -0.75 + 0.5 * k, 0));
        }
        if (t < Bout.NOWHERE) {
            // From the floor at its feet, up it.
            double k = ease((t - Bout.NEARER) / (Bout.NOWHERE - Bout.NEARER));
            fov = (float) Mth.lerp(k, 52, 40);
            return new Frame(e.getPosition(partial).add(0.75 + sx, 0.7 + 0.5 * k + sy, -2.5 + 0.5 * k), head.add(0, -0.35 + 0.2 * k, 0));
        }
        // Their face again; and over their shoulder, that.
        double k = ease((t - Bout.NOWHERE - 6) / 40);
        fov = (float) Mth.lerp(k, 58, 40);
        return new Frame(me.add(1.45 - 0.1 * k + sx, 1.72 + sy, 2.35 - 0.3 * k), me.add(0.12, 1.72 + 0.1 * k, -0.35));
    }

    public static void hud(GuiGraphicsExtractor g, float partial) {
        if (kind == ChamberPayload.OFF) return;
        int w = g.guiWidth(), h = g.guiHeight();
        float t = age + partial, dark = switch (kind) {
            case ChamberPayload.WALK -> t < 6 ? 1 - Math.abs(t - 3) / 3 : t < LAST_LIGHT - 6 ? 0 : t < LAST_LIGHT ? 0.42f : t < LAST_LIGHT + 6 ? 0.74f : 1;
            case ChamberPayload.DARK -> t < 2 ? 0.45f : t < 6 ? 0.2f : t < 10 ? 0.75f : 1;
            case ChamberPayload.THERE -> t < 14 ? 1 : t < 18 ? 0.4f : t < 21 ? 0.85f : Math.max(0, 0.4f - (t - 21) / 20);
            // It goes, and comes; and goes.
            default -> t < Bout.LIT || in(t, Bout.NEARER) || in(t, Bout.NOWHERE) || in(t, Bout.GIVEN) ? 1 : in(t, Bout.LIT + 5) || in(t, Bout.NEARER + 7) ? 0.55f : 0;
        };
        if (filming() && t > 3) {
            int bar = Math.round(h * 0.1f);
            g.fill(0, 0, w, bar, 0xFF000000);
            g.fill(0, h - bar, w, h, 0xFF000000);
        }
        if (dark > 0) g.fill(0, 0, w, h, Math.round(Mth.clamp(dark, 0, 1) * 255) << 24);
    }

    private static boolean in(float t, int at) {
        return t >= at - 3 && t < at + 3;
    }
}
