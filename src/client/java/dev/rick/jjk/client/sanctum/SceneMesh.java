package dev.rick.jjk.client.sanctum;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.rick.jjk.JJK;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.function.IntUnaryOperator;

/** A thing of a scene's, by its named parts (assets/jjk/meshes, written by tools/gen_bullet_train.py and tools/voxel_train.py). */
public final class SceneMesh {
    /** How a face is lit: by the sky outside, by the lamps within, by itself. */
    public static final int OUT = 0, IN = 1, LIT = 2;
    private static final int STRIDE = 8;
    private static final Map<Identifier, SceneMesh> READ = new HashMap<>();

    /** One part's faces of one kind: four corners each of x y z, nx ny nz, u v. */
    private record Part(float[][] faces) {}

    private final Map<String, Part> parts = new HashMap<>();

    private SceneMesh() {}

    static void clear() {
        READ.clear();
    }

    public static SceneMesh get(String name) {
        return READ.computeIfAbsent(JJK.id("meshes/" + name + ".bin"), SceneMesh::read);
    }

    private static SceneMesh read(Identifier id) {
        SceneMesh m = new SceneMesh();
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(Minecraft.getInstance().getResourceManager().open(id)))) {
            for (int parts = in.readInt(); parts > 0; parts--) {
                String name = in.readUTF();
                int n = in.readInt();
                float[][] all = new float[3][n * 4 * STRIDE];
                int[] at = new int[3];
                for (int i = 0; i < n; i++) {
                    int how = in.readByte();
                    float[] f = all[how];
                    for (int c = 0; c < 4; c++) {
                        for (int k = 0; k < 3; k++) f[at[how]++] = in.readShort() / 1024f;
                        for (int k = 0; k < 3; k++) f[at[how]++] = in.readByte() / 127f;
                        for (int k = 0; k < 2; k++) f[at[how]++] = in.readUnsignedShort() / 65535f;
                    }
                }
                for (int h = 0; h < 3; h++) all[h] = java.util.Arrays.copyOf(all[h], at[h]);
                m.parts.put(name, new Part(all));
            }
        } catch (IOException e) {
            JJK.LOGGER.error("Couldn't read {}", id, e);
        }
        return m;
    }

    /**
     * Puts one kind of a part's faces down, moved along by {@code x} (and turned end for end with {@code back}). Nothing is drawn
     * further than {@code reach} from the middle. {@code light}: what falls on a face at so many blocks along.
     */
    public void put(PoseStack.Pose pose, VertexConsumer b, String part, int how, float x, boolean back, float reach, IntUnaryOperator light) {
        Part p = parts.get(part);
        if (p == null) return;
        float[] f = p.faces[how];
        float s = back ? -1 : 1;
        for (int q = 0; q < f.length; q += STRIDE * 4) {
            float x0 = f[q] * s + x, x1 = f[q + STRIDE * 2] * s + x;
            if (Math.max(Math.abs(x0), Math.abs(x1)) > reach) continue;
            for (int k = 0; k < 4; k++) {
                // (Turned end for end, a face goes round the other way.)
                int i = q + (back ? 3 - k : k) * STRIDE;
                float vx = f[i] * s + x;
                int l = how == LIT ? LightCoordsUtil.FULL_BRIGHT : light.applyAsInt(Math.round(vx));
                // Light in a room comes from everywhere: nothing there turns quite away from it. (And a lamp is a lamp from any side.)
                float nx = f[i + 3] * s, ny = f[i + 4], nz = f[i + 5];
                if (how == LIT) {
                    nx = nz = 0;
                    ny = 1;
                } else if (how == IN) {
                    ny += 1.1f;
                    float n = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                    nx /= n;
                    ny /= n;
                    nz /= n;
                }
                b.addVertex(pose, vx, f[i + 1], f[i + 2]).setColor(-1).setUv(f[i + 6], f[i + 7]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(l)
                        .setNormal(pose, nx, ny, nz);
            }
        }
    }
}
