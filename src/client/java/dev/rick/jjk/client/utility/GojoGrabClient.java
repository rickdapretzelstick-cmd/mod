package dev.rick.jjk.client.utility;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.core.net.GojoGrabPayload;
import dev.rick.jjk.gojo.GojoUtilities;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.List;

/**
 * Gojo's cinematic item grab, first person (docs/GOJO_ITEM_GRAB_PROMPT.md). The server says when the pull begins
 * (REACH), when the sweep begins (SNATCH, with what the fist closes on) or that it was cancelled (END); this draws the
 * arm in place of the normal hands: it rises and reaches out, palm forward, straining a little while the items fly in
 * and hang in front of the face; then the snatch is one cinematic swipe: wound out wide to the right, it sweeps across
 * the face to the left in an arc, closing on the cluster on the server's contact tick, carries on past it, and swings
 * down in an arc to the hip and out of view, the items in the fist.
 */
public final class GojoGrabClient {
    private GojoGrabClient() {}

    private static final int NONE = -1, REACH = 0, SNATCH = 1, DROP = 2;
    private static int phase = NONE;
    private static long start;
    private static List<ItemStack> items = List.of();
    private static boolean pocketed, swished;
    /** Where the fist was when a phase began (each phase eases out of wherever the last one left it). */
    private static final Vector3f FROM = new Vector3f();
    private static final ItemStackRenderState ITEM = new ItemStackRenderState();

    /** Fist centre from the arm's pivot, along the arm (pixels): the same reach the rifle's arms use. */
    private static final float REACH_PX = 9f;
    static final Vector3f REST = new Vector3f(0.45f, -1.05f, -0.20f);
    static final Vector3f OUT = new Vector3f(0.13f, -0.09f, -0.74f);
    /** The swipe: wound out wide to the right, arcing out ahead of the face across to the left, then down to the hip. */
    static final Vector3f WIND = new Vector3f(0.52f, 0.04f, -0.62f);
    /** The control point the swipe bows through on its way in: out ahead and a little high. */
    static final Vector3f BOW = new Vector3f(0.28f, 0.16f, -1.0f);
    /** Where the follow-through carries the fist, past the items on the left. */
    static final Vector3f FOLLOW = new Vector3f(-0.45f, -0.06f, -0.66f);
    /** The low point the fist swings down through on its way back round to the hip. */
    static final Vector3f DIP = new Vector3f(-0.10f, -0.42f, -0.66f);
    static final Vector3f HIP = new Vector3f(0.40f, -0.58f, -0.48f);
    static final Vector3f GONE = new Vector3f(0.44f, -1.10f, -0.15f);
    /** The last fist position drawn (a new phase starts from it). */
    private static final Vector3f last = new Vector3f(REST);

    public static void handle(GojoGrabPayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        FROM.set(last);
        start = mc.level.getGameTime();
        switch (p.phase()) {
            case GojoGrabPayload.REACH -> {
                phase = REACH;
                FROM.set(REST);
            }
            case GojoGrabPayload.SNATCH -> {
                phase = SNATCH;
                items = List.copyOf(p.items());
                pocketed = false;
                swished = false;
            }
            default -> phase = phase == NONE ? NONE : DROP;
        }
    }

    /** Ticks into the current phase (with the frame's partial tick). */
    private static float age(float partial) {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 1e9f : (mc.level.getGameTime() - start) + partial;
    }

    /** Whether the arm is ours this frame (otherwise the normal hands are drawn). */
    public static boolean active(float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (phase == NONE || mc.level == null || mc.player == null) return false;
        float t = age(partial);
        boolean on = switch (phase) {
            case REACH -> t < 20 * 30;
            case SNATCH -> t < GojoUtilities.SNATCH_TICKS + GojoUtilities.POCKET_TICKS;
            case DROP -> t < 6;
            default -> false;
        };
        if (!on) {
            phase = NONE;
            last.set(REST);
        }
        return on;
    }

    private static float smooth(float x) {
        x = Mth.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }

    private static final float WIND_TICKS = 2.5f, FOLLOW_TICKS = 3f;

    /** A point {@code k} along the quadratic curve from {@code a} to {@code c}, bowing toward {@code b}. */
    private static Vector3f bezier(Vector3f a, Vector3f b, Vector3f c, float k) {
        k = Mth.clamp(k, 0, 1);
        float u = 1 - k;
        return new Vector3f(a).mul(u * u).add(new Vector3f(b).mul(2 * u * k)).add(new Vector3f(c).mul(k * k));
    }

    private static Vector3f mix(Vector3f a, Vector3f b, float k) {
        return new Vector3f(a).lerp(b, smooth(k));
    }

    /** Where the items hang, as the hands see it: the world point is moved by the two fields of view's ratio. */
    static Vector3f cluster() {
        Minecraft mc = Minecraft.getInstance();
        float fov = mc.gameRenderer.mainCamera().getFov();
        float k = (float) (Math.tan(Math.toRadians(fov / 2)) / Math.tan(Math.toRadians(70 / 2.0)));
        // (Hovering 0.12 below the line of sight, but a dropped item is drawn about a quarter block above where it is.)
        return new Vector3f(0, 0.07f / k, -0.86f);
    }

    /** The fist this frame, in view space (x right, y up, -z ahead; for a right arm). */
    static Vector3f fist(float t) {
        switch (phase) {
            case REACH -> {
                Vector3f p = mix(FROM, OUT, t / 5f);
                // The strain of holding space bent: a small, uneven tremble once the arm is out.
                float s = Math.min(1, t / 6f) * 0.006f;
                p.add((float) Math.sin(t * 2.3f) * s, (float) Math.sin(t * 3.1f + 1) * s, 0);
                return p;
            }
            case SNATCH -> {
                float contact = GojoUtilities.SNATCH_CONTACT;
                float end = GojoUtilities.SNATCH_TICKS + GojoUtilities.POCKET_TICKS;
                Vector3f item = cluster();
                // Wind out wide to the right.
                if (t < WIND_TICKS) return mix(FROM, WIND, t / WIND_TICKS);
                if (t < contact) {
                    // The swipe: one arc right to left, bowing out ahead of the face, gathering speed, through the items
                    // exactly on the contact tick.
                    float k = (t - WIND_TICKS) / (contact - WIND_TICKS);
                    return bezier(WIND, BOW, item, (float) Math.pow(k, 1.5));
                }
                // Follow-through: the same arc carried on past the items to the left, slowing (its first control
                // point mirrors the swipe's, so the path doesn't kink at the catch).
                Vector3f on = new Vector3f(item).mul(2).sub(BOW).lerp(item, 0.35f);
                if (t < contact + FOLLOW_TICKS) {
                    float k = (t - contact) / FOLLOW_TICKS;
                    return bezier(item, on, FOLLOW, 1 - (1 - k) * (1 - k));
                }
                // Then down in an arc, round through the low point to the hip, and out of view.
                float swing = contact + FOLLOW_TICKS, hip = end - 6;
                if (t < hip) return bezier(FOLLOW, DIP, HIP, smooth((t - swing) / (hip - swing)));
                return mix(HIP, GONE, (t - hip) / 6f);
            }
            default -> {
                return mix(FROM, REST, t / 6f);
            }
        }
    }

    /** Draws the arm (and, after the contact, the items in the fist). */
    public static void submit(PoseStack ps, SubmitNodeCollector c, AvatarRenderState s, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (s.isInvisible || mc.player == null) return;
        float t = age(partial);
        Vector3f fist = fist(t);
        last.set(fist);
        boolean right = mc.options.mainHand().get() == HumanoidArm.RIGHT;
        float side = right ? 1 : -1;
        Vector3f target = new Vector3f(fist.x * side, fist.y, fist.z);
        AvatarRenderer<?> renderer = (AvatarRenderer<?>) mc.getEntityRenderDispatcher().getRenderer(s);
        ResourceLocation skin = s.skin.body().texturePath();
        arm(ps, c, s.lightCoords, renderer, skin, s, right, target, new Vector3f(0.55f * side, -1.25f, 0.15f));

        if (phase == SNATCH && !swished && t >= WIND_TICKS) {
            swished = true;
            mc.level.playLocalSound(mc.player.getX(), mc.player.getY(), mc.player.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.5f,
                    1.5f, false);
        }
        if (phase == SNATCH && t >= GojoUtilities.SNATCH_CONTACT && !items.isEmpty()) {
            // In the fist: a small copy of what was taken (up to three, bunched), shrinking a little as it's pocketed.
            float k = Mth.clamp((t - GojoUtilities.SNATCH_CONTACT) / (GojoUtilities.SNATCH_TICKS + GojoUtilities.POCKET_TICKS - GojoUtilities.SNATCH_CONTACT), 0, 1);
            float scale = Mth.lerp(k, 0.42f, 0.30f);
            for (int i = 0; i < Math.min(3, items.size()); i++) {
                mc.getItemModelResolver().updateForTopItem(ITEM, items.get(i), ItemDisplayContext.GROUND, mc.level, mc.player, i);
                if (ITEM.isEmpty()) continue;
                ps.pushPose();
                ps.translate(target.x - 0.02f * side + i * 0.025f, target.y + 0.05f + i * 0.02f, target.z - 0.04f);
                ps.mulPose(new Matrix4f().rotationY((t * 0.15f + i) * side));
                ps.scale(scale, scale, scale);
                ITEM.submit(ps, c, s.lightCoords, OverlayTexture.NO_OVERLAY, 0);
                ps.popPose();
            }
            // Into the pocket: a soft cloth sound as the fist reaches the hip.
            if (!pocketed && t >= GojoUtilities.SNATCH_TICKS + GojoUtilities.POCKET_TICKS - 6) {
                pocketed = true;
                mc.level.playLocalSound(mc.player.getX(), mc.player.getY(), mc.player.getZ(), SoundEvents.ARMOR_EQUIP_LEATHER.value(),
                        SoundSource.PLAYERS, 0.45f, 1.35f, false);
            }
        }
    }

    /** One arm laid straight from {@code from} (off screen) to {@code target}, the fist on it (as the rifle's arms are). */
    private static void arm(PoseStack ps, SubmitNodeCollector c, int light, AvatarRenderer<?> renderer, ResourceLocation skin, AvatarRenderState s, boolean right,
                            Vector3f target, Vector3f from) {
        Vector3f a = new Vector3f(target).sub(from).normalize();
        Vector3f up = new Vector3f(0, 1, 0);
        Vector3f b = new Vector3f(up).sub(new Vector3f(a).mul(up.dot(a)));
        if (b.lengthSquared() < 1e-6f) b.set(0, 0, 1);
        b.normalize();
        Vector3f nb = new Vector3f(b).negate();
        Vector3f cx = new Vector3f(a).cross(nb);
        Matrix3f basis = new Matrix3f().setColumn(0, cx).setColumn(1, a).setColumn(2, nb);
        Vector3f shoulder = new Vector3f(target).sub(new Vector3f(a).mul(REACH_PX / 16f));
        float pivotX = right ? -5 : 5;
        ps.pushPose();
        ps.translate(shoulder.x, shoulder.y, shoulder.z);
        ps.mulPose(new Matrix4f().set(basis));
        // (The hand renderer tilts each arm by 0.1 rad about its pivot: undone here.)
        ps.mulPose(new Matrix4f().rotationZ(right ? -0.1f : 0.1f));
        ps.translate(-pivotX / 16f, -2 / 16f, 0);
        if (right) renderer.renderRightHand(ps, c, light, skin, s.showRightSleeve);
        else renderer.renderLeftHand(ps, c, light, skin, s.showLeftSleeve);
        ps.popPose();
    }
}
