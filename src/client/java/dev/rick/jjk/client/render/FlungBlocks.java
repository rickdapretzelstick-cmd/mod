package dev.rick.jjk.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;

/**
 * Blocks a technique threw out of the ground ({@code Destruction}'s flung share): they fly like falling sand, tumbling,
 * bounce once, lie where they land and sink away. Only a picture: the world never holds them, so nothing is left behind
 * and nothing can be collected; the real blocks come back through world restoration.
 */
public final class FlungBlocks {
    private static final int MAX = 160, REST = 50, SINK = 10;
    private static final List<Block> BLOCKS = new ArrayList<>();

    private static final class Block {
        final BlockState state;
        final Vec3 axis;
        Vec3 pos, old, vel;
        float turn, oldTurn, spin;
        int age, rest = -1;
        boolean free;

        Block(BlockState state, Vec3 pos, Vec3 vel, Vec3 axis, float spin) {
            this.state = state;
            this.pos = this.old = pos;
            this.vel = vel;
            this.axis = axis;
            this.spin = spin;
        }
    }

    private FlungBlocks() {}

    public static void clear() {
        BLOCKS.clear();
    }

    public static void add(ClientLevel level, BlockState state, Vec3 pos, Vec3 vel) {
        if (state.getRenderShape() != RenderShape.MODEL) return;
        if (BLOCKS.size() >= MAX) BLOCKS.removeFirst();
        // It rolls forward the way it flies.
        Vec3 axis = new Vec3(vel.z, 0, -vel.x);
        axis = axis.lengthSqr() < 1e-5 ? new Vec3(1, 0, 0) : axis.normalize();
        BLOCKS.add(new Block(state, pos, vel, axis, 0.1f + 0.22f * level.getRandom().nextFloat()));
    }

    private static boolean solid(ClientLevel level, Vec3 at) {
        BlockPos p = BlockPos.containing(at);
        return !level.getBlockState(p).getCollisionShape(level, p).isEmpty();
    }

    public static void tick(ClientLevel level) {
        BLOCKS.removeIf(b -> {
            b.old = b.pos;
            b.oldTurn = b.turn;
            b.age++;
            if (b.rest >= 0) return ++b.rest > REST + SINK;
            b.vel = b.vel.add(0, -0.04, 0).scale(0.98);
            b.turn += b.spin;
            // Until it has left the ground it was torn from, nothing stops it.
            if (!b.free) b.free = !solid(level, b.pos);
            if (b.free) {
                Vec3 next = b.pos.add(b.vel);
                if (solid(level, new Vec3(next.x, b.pos.y, next.z))) {
                    b.vel = new Vec3(-b.vel.x * 0.3, b.vel.y, -b.vel.z * 0.3);
                }
                double under = b.pos.y + b.vel.y - 0.5;
                if (b.vel.y < 0 && solid(level, new Vec3(b.pos.x + b.vel.x, under, b.pos.z + b.vel.z))) {
                    double top = Math.floor(under) + 1.5;
                    BlockParticleOption dust = new BlockParticleOption(ParticleTypes.BLOCK, b.state);
                    for (int i = 0; i < 4; i++) {
                        level.addParticle(dust, b.pos.x + level.getRandom().nextGaussian() * 0.3, top - 0.4, b.pos.z + level.getRandom().nextGaussian() * 0.3, 0, 0.1, 0);
                    }
                    if (b.vel.y < -0.3) {
                        b.pos = new Vec3(b.pos.x + b.vel.x, Math.max(top, b.pos.y + b.vel.y), b.pos.z + b.vel.z);
                        b.vel = new Vec3(b.vel.x * 0.5, -b.vel.y * 0.3, b.vel.z * 0.5);
                        b.spin *= 0.6f;
                        return false;
                    }
                    // Down for good: square on the ground, on the nearest face.
                    b.pos = new Vec3(b.pos.x + b.vel.x, top, b.pos.z + b.vel.z);
                    b.turn = Math.round(b.turn / (float) (Math.PI / 2)) * (float) (Math.PI / 2);
                    b.rest = 0;
                    return false;
                }
            }
            b.pos = b.pos.add(b.vel);
            return b.age > 200 || !b.free && b.age > 12;
        });
    }

    public static void render(SubmitNodeCollector c, PoseStack ps, Vec3 cam, float partial) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        for (Block b : BLOCKS) {
            Vec3 at = b.old.lerp(b.pos, partial);
            if (at.distanceToSqr(cam) > 96 * 96) continue;
            // (Nothing flies into a scene's lens.)
            if (at.distanceToSqr(cam) < 2.6 * 2.6 && dev.rick.jjk.client.firstdeath.FirstDeathClient.filming()) continue;
            float size = b.rest < REST ? 0.98f : Math.max(0.02f, 0.98f * (1 - (b.rest - REST + partial) / (SINK + 1f)));
            // Lit where it is; inside the ground (its first moment) by the air above.
            BlockPos lit = BlockPos.containing(at);
            for (int i = 0; i < 3 && level.getBlockState(lit).canOcclude(); i++) lit = lit.above();
            MovingBlockRenderState s = new MovingBlockRenderState();
            s.randomSeedPos = BlockPos.ZERO;
            s.blockPos = lit;
            s.blockState = b.state;
            s.biome = level.getBiome(lit);
            s.cardinalLighting = level.cardinalLighting();
            s.lightEngine = level.getLightEngine();
            ps.pushPose();
            ps.translate(at.x - cam.x, at.y - cam.y - (0.98 - size) / 2, at.z - cam.z);
            ps.rotate(new Quaternionf().rotateAxis(b.oldTurn + (b.turn - b.oldTurn) * partial, (float) b.axis.x, 0, (float) b.axis.z));
            ps.scale(size, size, size);
            ps.translate(-0.5, -0.5, -0.5);
            c.submitMovingBlock(ps, s, 0);
            ps.popPose();
        }
    }
}
