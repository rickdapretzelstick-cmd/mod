package dev.rick.jjk.client.mahito;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.JJK;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * What his palm does to somebody: their soul is knocked out of their back, a pale copy of them in cubes, hangs there on
 * threads of itself, and is pulled back in. The more marks were on them, the further it goes.
 */
public final class LooseSoul {
    private static final RenderType PALE = RenderTypes.entityTranslucentEmissive(JJK.id("textures/entity/soul.png"));
    private static final int OUT = 3, HANG = 8, BACK = 5, FULL = 0xF000F0;
    private static final List<Loose> LOOSE = new ArrayList<>();

    private record Loose(int id, Body body, Vec3 at, Vec3 dir, float far, long start) {}

    private LooseSoul() {}

    public static void clear() {
        LOOSE.clear();
    }

    public static void start(ClientLevel level, int id, Vec3 dir, float strength) {
        Entity e = level.getEntity(id);
        Vec3 d = new Vec3(dir.x, 0, dir.z);
        if (e == null || d.lengthSqr() < 1e-4) return;
        Body b = Body.of(e, 1);
        if (b.all.isEmpty()) return;
        LOOSE.removeIf(l -> l.id == id);
        LOOSE.add(new Loose(id, b, e.position(), d.normalize(), (0.62f + 0.13f * strength) * Mth.clamp(b.width + 0.35f, 0.7f, 2.2f), level.getGameTime()));
    }

    public static void tick(ClientLevel level) {
        LOOSE.removeIf(l -> level.getGameTime() - l.start > OUT + HANG + BACK || level.getGameTime() < l.start);
    }

    public static void render(SubmitNodeCollector out, PoseStack ps, Vec3 cam, float partial) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        for (Loose l : LOOSE) {
            float t = level.getGameTime() - l.start + partial;
            if (l.at.distanceToSqr(cam) > 64 * 64) continue;
            Entity e = level.getEntity(l.id);
            Vec3 at = e == null ? l.at : e.getPosition(partial);
            ps.pushPose();
            ps.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
            out.submitCustomGeometry(ps, PALE, (pose, vc) -> {
                float dx = (float) l.dir.x, dz = (float) l.dir.z, h = Math.max(0.3f, l.body.height);
                int n = 0;
                for (Body.Cell c : l.body.all) {
                    // One in nine stays behind on the way: the threads it hangs by.
                    float lag = n++ % 9 == 0 ? 0.1f + 0.8f * c.rnd : 1, u = t - (lag < 1 ? 0.8f * c.rnd : 0.12f * c.rnd);
                    float k = u <= 0 ? 0 : u < OUT ? 1 - (1 - u / OUT) * (1 - u / OUT) * (1 - u / OUT) : u < OUT + HANG ? 1 + 0.03f * Mth.sin(u * 1.3f) : 1 - Mth.square((u - OUT - HANG) / BACK);
                    if (k <= 0.02f) continue;
                    // The head goes furthest; all of it wavers like something under water.
                    float go = l.far * k * lag * (0.85f + 0.2f * c.y / h), wave = 0.035f * k * Mth.sin(t * 0.9f + c.y * 5), half = c.half * (lag < 1 ? 0.6f : 1);
                    Flesh.cube(c, c.x + dx * go - dz * wave, c.y + 0.12f * h * k * lag, c.z + dz * go + dx * wave, c.nx, c.ny, c.nz, half, false,
                            Math.min(7, (int) (c.rnd * 8)), FULL, pose, vc);
                }
            });
            ps.popPose();
        }
    }
}
