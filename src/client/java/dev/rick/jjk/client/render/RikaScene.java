package dev.rick.jjk.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.rick.jjk.JJK;
import dev.rick.jjk.client.anim.PoseFrame;
import dev.rick.jjk.client.curse.Drag;
import dev.rick.jjk.client.model.BbModel;
import dev.rick.jjk.client.model.BbModels;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/**
 * Rika where no entity is her: in the scenes, and looming over a domain. Whichever Rika the game has, a scene has too, in the
 * scene's own poses; the voxel one with her hair hanging as it does everywhere, and her face as far open as the scene says.
 */
public final class RikaScene {
    private static final Identifier VOXEL = JJK.id("textures/entity/rika_voxel.png");
    private static final RenderType WHOLE = RenderTypes.entityCutout(VOXEL), THIN = RenderTypes.entityTranslucent(VOXEL);

    private RikaScene() {}

    /** How far open she is that many ticks after her face began to split. */
    public static float opened(float ticks) {
        return RikaForm.opened(ticks);
    }

    /**
     * @param id    the scene's own number for her, below nothing (an entity never has one): her hair is kept by it
     * @param where her feet, in the world; {@code yaw} the way she faces; {@code size} times as big as in a fight
     * @param open  0 the apparition's face, 1 all of her (the voxel one only)
     * @param whole what the old model is drawn with, solid, and {@code thin} see-through
     */
    public static void draw(SubmitNodeCollector c, PoseStack ps, Vec3 cam, int id, @Nullable PoseFrame frame, Vec3 where, float yaw, float size, float open, float time,
                            RenderType whole, RenderType thin, int light, int color) {
        boolean voxel = RikaRenderer.voxel(), solid = color >>> 24 >= 253;
        BbModel model = BbModels.get(voxel ? "rika_voxel" : "rika");
        if (model == null) return;
        float scale = RikaRenderer.SCALE * size;
        BbModel.Posing under = RikaRenderer.posing(frame), pose = voxel ? RikaHair.over(id, where, yaw, scale, RikaForm.shown(open, id, under, time, 0, 0), time) : under;
        Map<String, Matrix4f[]> ways = voxel ? went(id, model, pose, where, yaw, scale, time) : Map.of();
        ps.pushPose();
        ps.translate(where.x - cam.x, where.y - cam.y, where.z - cam.z);
        ps.rotate(Axis.YP.rotationDegrees(180 - yaw));
        ps.scale(scale, scale, scale);
        c.submitCustomGeometry(ps, voxel ? solid ? WHOLE : THIN : solid ? whole : thin, (p, b) -> {
            if (ways.isEmpty()) model.render(p, b, pose, light, color, OverlayTexture.NO_OVERLAY, true);
            else model.render(p, bone -> {
                String limb = limb(bone);
                Matrix4f[] w = limb == null ? null : ways.get(limb);
                if (w == null) return b;
                Matrix4f at = p.pose(), un = new Matrix4f(at).invert();
                return Drag.of(b, new Matrix4f(at).mul(w[0]).mul(un), new Matrix4f(at).mul(w[1]).mul(un), at.transformPosition(new Vector3f(w[2].m30(), w[2].m31(), w[2].m32())), (int) time, 0.5f, 1.3f);
            }, pose, light, color);
        });
        ps.popPose();
    }

    // ---------------------------------------------------------------- an arm of hers, too fast to see

    private static final String[] LIMBS = {"right_upper_arm", "right_forearm", "right_hand", "left_upper_arm", "left_forearm", "left_hand"};
    private static final float OPEN = 1.5f;

    private record Was(float t, Vec3 at, Map<String, Matrix4f> bones) {}

    private static final Map<Integer, Deque<Was>> WAS = new HashMap<>();

    private static @Nullable String limb(String bone) {
        String side = bone.startsWith("right_") ? "right_" : bone.startsWith("left_") ? "left_" : null;
        if (side == null) return null;
        String b = bone.substring(side.length());
        if (b.startsWith("finger") || b.startsWith("knuckle") || b.startsWith("claw") || b.startsWith("thumb") || b.equals("hand")) return side + "hand";
        return b.equals("upper_arm") || b.equals("forearm") ? bone : null;
    }

    /** From where each part of her arms is to where it was half-way back and all the way back (in her own pixels), and its middle; nothing for what has hardly moved. */
    private static Map<String, Matrix4f[]> went(int id, BbModel model, BbModel.Posing pose, Vec3 where, float yaw, float scale, float time) {
        Matrix4f base = new Matrix4f().rotateY((180 - yaw) * Mth.DEG_TO_RAD).scale(scale);
        Map<String, Matrix4f> bones = new HashMap<>();
        for (String l : LIMBS) {
            Matrix4f f = model.frame(l, pose);
            if (f == null) return Map.of();
            bones.put(l, new Matrix4f(base).mul(f));
        }
        if (WAS.size() > 16) WAS.clear();
        Deque<Was> was = WAS.computeIfAbsent(id, k -> new ArrayDeque<>());
        if (!was.isEmpty() && (time < was.getLast().t || time - was.getLast().t > 3 || was.getLast().at.distanceTo(where) > 6)) was.clear();
        if (was.isEmpty() || time > was.getLast().t) was.addLast(new Was(time, where, bones));
        while (was.size() > 2 && time - was.getFirst().t > OPEN + 2) was.removeFirst();
        if (time - was.getFirst().t < 0.3f) return Map.of();
        Was half = near(was, time - OPEN / 2), before = near(was, time - OPEN);
        Map<String, Matrix4f[]> out = new HashMap<>();
        Matrix4f un = new Matrix4f(base).invert();
        for (String l : LIMBS) {
            Matrix4f back = new Matrix4f(bones.get(l)).invert().mul(base);
            Vector3f c = new Vector3f(model.bones.get(l).origin).add(0, -6, 0);
            model.frame(l, pose).transformPosition(c);
            Matrix4f h = new Matrix4f(un).mul(moved(half, l, where)).mul(back), f = new Matrix4f(un).mul(moved(before, l, where)).mul(back);
            if (f.transformPosition(new Vector3f(c)).distance(c) * scale >= 0.5f) out.put(l, new Matrix4f[] {h, f, new Matrix4f().translation(c)});
        }
        return out;
    }

    private static Matrix4f moved(Was w, String limb, Vec3 where) {
        Vec3 o = w.at.subtract(where);
        return new Matrix4f().translation((float) o.x, (float) o.y, (float) o.z).mul(w.bones.get(limb));
    }

    private static Was near(Deque<Was> was, float t) {
        Was best = was.getFirst();
        for (Was w : was) if (Math.abs(w.t - t) < Math.abs(best.t - t)) best = w;
        return best;
    }
}
