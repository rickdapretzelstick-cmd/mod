package dev.rick.jjk.client.bearer;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.client.fx.ScreenEffects;
import dev.rick.jjk.client.fx.Voxels;
import dev.rick.jjk.client.render.Glow;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

/** What somebody leaves along the floor who is going faster than they can stop (bearer/Flung): two furrows from their heels, or one from all of them. */
public final class Skids {
    private static final int LASTS = 160, FADES = 40, MOST = 2600;

    private record Mark(Vec3 at, float half, int color, long born) {}

    private static final class Going {
        Vec3 was;
        int ticks;
        boolean seen;
    }

    private static final ArrayDeque<Mark> MARKS = new ArrayDeque<>();
    private static final Map<Integer, Going> GOING = new HashMap<>();
    @Nullable private static ClientLevel in;

    private Skids() {}

    public static void tick(Minecraft mc) {
        if (mc.level != in) {
            MARKS.clear();
            GOING.clear();
            in = mc.level;
        }
        if (in == null || mc.isPaused()) return;
        long now = in.getGameTime();
        while (!MARKS.isEmpty() && now - MARKS.peekFirst().born > LASTS) MARKS.removeFirst();
        GOING.values().forEach(g -> g.seen = false);
        for (var e : in.entitiesForRendering()) {
            if (!(e instanceof LivingEntity l)) continue;
            var s = Combat.stateOrNull(l);
            if (s == null) continue;
            boolean back = s.has(CombatStatus.SKIDDING);
            if (back || s.has(CombatStatus.BRACED)) goes(mc, l, back, now);
        }
        GOING.values().removeIf(g -> !g.seen);
    }

    private static void goes(Minecraft mc, LivingEntity e, boolean back, long now) {
        Going g = GOING.computeIfAbsent(e.getId(), i -> new Going());
        g.seen = true;
        Vec3 from = g.was, to = e.position();
        g.was = to;
        if (from == null || !e.onGround()) return;
        Vec3 step = to.subtract(from).multiply(1, 0, 1);
        double fast = step.length();
        if (fast < 0.12 || fast > 6) return;
        float hard = (float) Math.min(1.5, fast);
        if (g.ticks++ % 8 == 0) in.playLocalSound(to.x, to.y, to.z, ModSounds.get("face_grater_drag"), SoundSource.PLAYERS, 0.35f + 0.5f * hard, (back ? 0.85f : 1.15f) + 0.15f * hard, false);
        if (e == mc.player) ScreenEffects.shake(0.10f + 0.22f * hard, 3);
        Vec3 way = step.scale(1 / fast), side = new Vec3(-way.z, 0, way.x);
        var r = in.getRandom();
        for (double d = 0; d < fast; d += 0.0625) {
            Vec3 at = from.add(way.scale(d));
            BlockPos p = BlockPos.containing(at.x, at.y - 0.06, at.z);
            var st = in.getBlockState(p);
            if (!st.isCollisionShapeFullBlock(in, p)) continue;
            int floor = st.is(net.minecraft.tags.BlockTags.DIRT) || st.is(Blocks.GRASS_BLOCK) ? 0x7A5A3E : st.getMapColor(in, p).col;
            float lit = in.getMaxLocalRawBrightness(p.above()) / 15f;
            int grit = Voxels.mix(0x050506, Voxels.mix(floor, 0, 0.2f), 0.35f + 0.65f * lit);
            for (int i = 0; i < (back ? 7 : 2); i++) {
                // (Of a back there is nowhere a clean line; of heels there are two.)
                if (back && r.nextFloat() > 0.7f) continue;
                double off = back ? (r.nextDouble() - 0.5) * 0.75 : (i == 0 ? 0.19 : -0.19) + 0.03 * r.nextGaussian();
                Vec3 m = at.add(side.scale(off));
                double x = (Math.floor(m.x * 16) + 0.5) / 16, z = (Math.floor(m.z * 16) + 0.5) / 16;
                MARKS.addLast(new Mark(new Vec3(x, p.getY() + 1.006 + 0.002 * r.nextDouble(), z), 0.0469f, 0xFF000000 | Voxels.mix(grit, 0x08080A, 0.45f + 0.3f * r.nextFloat()), now));
            }
            // What comes off it: low, to both sides and on ahead.
            if (r.nextFloat() < (back ? 0.65f : 0.30f) * hard) {
                double s = (r.nextBoolean() ? 1 : -1) * (back ? 0.4 : 0.22);
                Voxels.chip(at.add(side.scale(s)).add(0, 0.08, 0), side.scale(s * (0.2 + 0.3 * r.nextDouble())).add(way.scale(0.25 * fast)).add(0, 0.08 + 0.14 * r.nextDouble() * hard, 0),
                        0.03f + 0.05f * r.nextFloat(), Voxels.mix(grit, 0x101012, 0.4f * r.nextFloat()), 20 + r.nextInt(24));
            }
            if (r.nextFloat() < (back ? 0.40f : 0.16f) * hard) {
                int pale = Voxels.mix(grit, 0xB8B4AC, 0.25f * r.nextFloat() * lit);
                Voxels.loose(at.add(side.scale(0.5 * r.nextGaussian() * 0.5)).add(0, 0.08, 0), way.scale(0.06).add(side.scale(0.03 * r.nextGaussian())).add(0, 0.02 + 0.03 * r.nextDouble(), 0),
                        0.08f + 0.14f * r.nextFloat(), pale, Voxels.mix(pale, grit, 0.5f), 10 + r.nextInt(12), 0, null);
            }
        }
        while (MARKS.size() > MOST) MARKS.removeFirst();
    }

    public static void render(SubmitNodeCollector c, PoseStack ps, Vec3 cam, float partial) {
        if (MARKS.isEmpty() || in == null) return;
        float now = in.getGameTime() + partial;
        Mark[] all = MARKS.toArray(Mark[]::new);
        ps.pushPose();
        c.submitCustomGeometry(ps, Glow.SOLID, (pose, buf) -> {
            for (Mark m : all) {
                float s = m.half * Mth.clamp((LASTS - (now - m.born)) / FADES, 0, 1);
                if (s <= 0.001f) continue;
                float x = (float) (m.at.x - cam.x), y = (float) (m.at.y - cam.y), z = (float) (m.at.z - cam.z);
                buf.addVertex(pose, x - s, y, z - s).setColor(m.color);
                buf.addVertex(pose, x - s, y, z + s).setColor(m.color);
                buf.addVertex(pose, x + s, y, z + s).setColor(m.color);
                buf.addVertex(pose, x + s, y, z - s).setColor(m.color);
            }
        });
        ps.popPose();
    }
}
