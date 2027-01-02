package dev.rick.jjk.client.hush;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.blaze3d.buffers.Std140Builder;
import dev.rick.jjk.JJK;
import dev.rick.jjk.client.sanctum.SanctumClient;
import dev.rick.jjk.hush.Hush;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3fc;

import java.util.ArrayDeque;

/**
 * What the Hush looks and sounds like on this screen (docs/THE_HUSH.md). One pass over the finished picture (post effect
 * {@code jjk:hush}, shaders/post/hush.fsh) drains the colour out of everything but the players and what one came to find
 * (they are in the game's silhouette buffer, marked with how far off they are, so none shows through a wall), hangs the
 * pale ring over the horizon, and turns the black water into a mirror. {@link #color} lets the colour back in.
 */
public final class HushLook {
    /** The whole look, in place of the glowing outline's own pass (it runs before one's own hands are drawn: they keep their colour). */
    private static final Identifier CHAIN = JJK.id("hush");
    /** How far off a body still keeps its colour, and what a step of its mark is worth (blocks). */
    private static final double KEEPS = 63;
    /** Which way the ring hangs: as low as a hill, a little south of where the sun would set. */
    private static final Vec3 RING = new Vec3(-Math.cos(0.42), Math.tan(0.235), Math.sin(0.42)).normalize();

    @Nullable private static MappableRingBuffer lens;
    /** The Hush's own water, baked with the rest. */
    @Nullable public static volatile FluidModel water;
    /** The lights over the nearest standing gates. */
    public static volatile java.util.List<Vec3> lights = java.util.List.of();
    private static float asked, color, colorOld;

    private record Step(long at, Vec3 where, SoundType sound) {}

    private static final ArrayDeque<Step> ECHOES = new ArrayDeque<>();

    private HushLook() {}

    public static boolean on() {
        return Hush.is(Minecraft.getInstance().level);
    }

    @Nullable
    public static Identifier chain() {
        return on() ? CHAIN : null;
    }

    /** Lets the colour back into the world (1) or takes it out again (0), over a couple of seconds. A place's scene always has its colours. */
    public static void color(float k) {
        asked = Mth.clamp(k, 0, 1);
    }

    /** All of it, at once. */
    public static void burst() {
        color = colorOld = 1;
    }

    public static void clear() {
        asked = color = colorOld = 0;
        Hush.sky = null;
        ECHOES.clear();
    }

    public static boolean keeps(Entity e) {
        return e instanceof Player && !e.isInvisible() && !e.isSpectator()
                || e instanceof dev.rick.jjk.curse.FlyHead || e instanceof dev.rick.jjk.disaster.Disaster
                // (Grey like everything else, until it has eyes.)
                || e instanceof dev.rick.jjk.curse.Mannequin m && m.eyes()
                || e instanceof ItemEntity i && BuiltInRegistries.ITEM.getKey(i.getItem().getItem()).getNamespace().equals(JJK.MOD_ID);
    }

    /** The mark {@code e} goes into the silhouette buffer as: how far off it is. 0: it goes grey with the rest. */
    public static int mark(Entity e, float partial) {
        return keeps(e) ? mark(e.getPosition(partial).add(0, e.getBbHeight() / 2, 0)) : 0;
    }

    /** As that, for the energy about a thing at {@code at}: of what is there only its own colour is kept, the {@code which}th of hush.fsh's ENERGY. */
    public static int energy(Vec3 at, int which) {
        int m = mark(at);
        return m == 0 ? 0 : m | which + 1;
    }

    /** As that, for something that is only drawn, at {@code at}. */
    public static int mark(Vec3 at) {
        double d = at.distanceTo(Minecraft.getInstance().gameRenderer.mainCamera().position());
        return d > KEEPS ? 0 : 0xFF000000 | Mth.clamp((int) Math.round(d * 4), 1, 255) << 16;
    }

    // ---------------------------------------------------------------- what the pass has to know

    /** This frame's camera, for the shader's HushLens block. */
    public static GpuBuffer lens() {
        if (lens == null) lens = new MappableRingBuffer(() -> "Hush lens", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_MAP_WRITE, 24 * 16);
        else lens.rotate();
        Minecraft mc = Minecraft.getInstance();
        Camera cam = mc.gameRenderer.mainCamera();
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        double tan = Math.tan(Math.toRadians(cam.getFov()) / 2), wide = (double) mc.getWindow().getWidth() / Math.max(1, mc.getWindow().getHeight());
        Vector3fc f = cam.forwardVector(), u = cam.upVector(), l = cam.leftVector();
        float sight = Hush.sight(cam.position().y);
        var near = lights;
        Hush.Sky own = Hush.sky;
        float k = own == null ? 0 : own.k();
        var low = new org.joml.Vector3f(Hush.CHARCOAL);
        var high = new org.joml.Vector3f(Hush.CHARCOAL);
        if (own != null) {
            low.lerp(own.low(), k);
            high.lerp(own.high(), k);
        }
        boolean dry = cam.getFluidInCamera() == FogType.NONE;
        try (GpuBufferSlice.MappedView view = lens.currentBuffer().map(false, true)) {
            Std140Builder b = Std140Builder.intoBuffer(view.data())
                    .putVec4(f.x(), f.y(), f.z(), 0)
                    .putVec4((float) (-l.x() * tan * wide), (float) (-l.y() * tan * wide), (float) (-l.z() * tan * wide), 0)
                    .putVec4((float) (u.x() * tan), (float) (u.y() * tan), (float) (u.z() * tan), 0)
                    .putVec4((float) RING.x, (float) RING.y, (float) RING.z, Mth.lerp(partial, colorOld, color))
                    .putVec4(low.x, low.y, low.z, dry ? 1 : 0)
                    .putVec4(Mth.lerp(k, sight * Hush.CLEAR, 50), Mth.lerp(k, sight, 150), Math.max(mc.options.getEffectiveRenderDistance() * 16 * 4, mc.options.cloudRange().get() * 16), 0);
            for (int i = 0; i < 4; i++) {
                Vec3 at = i < near.size() ? near.get(i).subtract(cam.position()) : Vec3.ZERO;
                b.putVec4((float) at.x, (float) at.y, (float) at.z, i < near.size() ? 1 : 0);
            }
            b.putVec4(high.x, high.y, high.z, k);
            HushGuide.lens(b, cam.position(), partial);
        }
        return lens.currentBuffer();
    }

    // ---------------------------------------------------------------- every tick

    public static void tick(Minecraft mc) {
        ClientLevel level = mc.level;
        if (level == null || mc.player == null || mc.isPaused() || !level.tickRateManager().runsNormally()) return;
        if (!on()) {
            if (color > 0 || !ECHOES.isEmpty()) clear();
            return;
        }
        colorOld = color;
        float want = SanctumClient.mine() || dev.rick.jjk.client.bearer.BearerMusic.fighting() ? 1 : asked;
        color = Mth.clamp(want, color - 0.022f, color + 0.022f);
        // A story's own sky comes in with the colors, and goes out with them.
        Hush.Sky own = SanctumClient.sky(color), last = Hush.sky;
        if (own == null && last != null && color > 0 && !SanctumClient.mine()) own = new Hush.Sky(last.low(), last.high(), last.light(), last.strength(), color);
        Hush.sky = own;
        if (own == null || own.k() < 0.5f) ash(mc, level);
        long now = level.getGameTime();
        while (!ECHOES.isEmpty() && ECHOES.peek().at <= now) {
            Step s = ECHOES.poll();
            level.playLocalSound(s.where.x, s.where.y, s.where.z, s.sound.getStepSound(), SoundSource.PLAYERS, s.sound.getVolume() * 0.085f, s.sound.getPitch() * 0.82f, false);
        }
    }

    /** One of this player's own steps: it comes back a moment late, from behind them. */
    public static void step(Entity e, BlockState state) {
        if (e != Minecraft.getInstance().player || !on()) return;
        long now = e.level().getGameTime();
        Vec3 behind = e.position().subtract(Vec3.directionFromRotation(0, e.getYRot()).scale(5));
        if (ECHOES.size() < 8) ECHOES.add(new Step(now + 11, behind, state.getSoundType()));
    }

    /** Ash, going up. */
    private static void ash(Minecraft mc, ClientLevel level) {
        var rnd = level.getRandom();
        Vec3 c = mc.gameRenderer.mainCamera().position();
        int n = switch (mc.options.particles().get()) {
            case ALL -> 7;
            case DECREASED -> 3;
            case MINIMAL -> rnd.nextInt(3) == 0 ? 1 : 0;
        };
        for (int i = 0; i < n; i++) {
            double x = c.x + (rnd.nextDouble() - 0.5) * 44, y = c.y - 9 + rnd.nextDouble() * 18, z = c.z + (rnd.nextDouble() - 0.5) * 44;
            BlockPos at = BlockPos.containing(x, y, z);
            if (level.getBlockState(at).isAir() && level.canSeeSky(at)) mc.particleEngine.add(new HushAsh(level, x, y, z));
        }
    }
}
