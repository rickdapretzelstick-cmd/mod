package dev.rick.jjk.client.hush;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.rick.jjk.JJK;
import dev.rick.jjk.client.anim.ClientAnimations;
import dev.rick.jjk.client.anim.PoseFrame;
import dev.rick.jjk.client.model.BbModel;
import dev.rick.jjk.client.model.BbModels;
import dev.rick.jjk.client.render.RikaRenderer;
import dev.rick.jjk.hush.Murmur;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/** The Murmur: its Blockbench model, in the clip of whatever it is doing (tools/gen_hush_curses.py makes both). */
public class MurmurRenderer extends EntityRenderer<Murmur, MurmurRenderer.State> {
    private static final Identifier TEXTURE = JJK.id("textures/entity/murmur.png");
    private static final RenderType SOLID = RenderTypes.entityCutout(TEXTURE), FADING = RenderTypes.entityTranslucent(TEXTURE);

    public static class State extends EntityRenderState {
        public float yaw, alpha;
        public boolean hurt;
        @Nullable public PoseFrame pose;
    }

    /** What each was last seen doing: a clip begins when that changes. */
    private final Map<Integer, String> shown = new HashMap<>();
    private final Map<Integer, Integer> struck = new HashMap<>();

    public MurmurRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius = 0.5f;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(Murmur e, State s, float partial) {
        super.extractRenderState(e, s, partial);
        float now = e.level().getGameTime() + partial;
        s.yaw = Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot);
        s.hurt = e.hurtTime > 0 && e.deathTime == 0;
        s.alpha = e.deathTime == 0 ? 1 : Mth.clamp((Murmur.DYING - e.deathTime - partial) / 10f, 0, 1);
        if (shown.size() > 64) {
            shown.clear();
            struck.clear();
        }
        int id = e.getId();
        String clip = clip(e);
        boolean new_ = !clip.equals(shown.put(id, clip));
        // A blow shows on it, unless it is in the middle of its own.
        boolean loops = !clip.equals("windup") && !clip.equals("lunge") && !clip.equals("recover") && !clip.equals("death");
        int hit = e.hurtTime, was = struck.getOrDefault(id, 0);
        struck.put(id, hit);
        if (new_ || loops && ClientAnimations.current(id) == null) ClientAnimations.play(id, "murmur_" + clip, 1f, now);
        else if (loops && hit > was) ClientAnimations.play(id, "murmur_hurt", 1f, now);
        s.pose = ClientAnimations.computeModel(e, now);
    }

    private static String clip(Murmur e) {
        if (e.deathTime > 0 || !e.isAlive()) return "death";
        double x = e.getX() - e.xo, z = e.getZ() - e.zo;
        boolean moves = x * x + z * z > 0.0004;
        return switch (e.doing()) {
            case WANDER -> moves ? "walk" : "idle";
            case LISTEN -> "listen";
            case HUNT -> "run";
            case LOST -> moves ? "walk" : "listen";
            case WINDUP -> "windup";
            case LUNGE -> "lunge";
            case RECOVER -> "recover";
        };
    }

    @Override
    public void submit(State s, PoseStack ps, SubmitNodeCollector c, CameraRenderState cam) {
        BbModel model = BbModels.get("murmur");
        if (model == null || s.alpha < 0.02f) return;
        ps.pushPose();
        ps.rotate(Axis.YP.rotationDegrees(180f - s.yaw));
        ps.scale(1 / 16f, 1 / 16f, 1 / 16f);
        BbModel.Posing pose = RikaRenderer.posing(s.pose);
        int light = s.lightCoords, over = OverlayTexture.pack(0, s.hurt), argb = Math.round(s.alpha * 255) << 24 | 0xFFFFFF;
        c.submitCustomGeometry(ps, s.alpha < 1 ? FADING : SOLID, (p, buf) -> model.render(p, buf, pose, light, argb, over));
        ps.popPose();
        super.submit(s, ps, c, cam);
    }
}
