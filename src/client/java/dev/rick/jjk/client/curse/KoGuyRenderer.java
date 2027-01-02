package dev.rick.jjk.client.curse;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.JJK;
import dev.rick.jjk.client.fx.ClientFx;
import dev.rick.jjk.client.model.BbModel;
import dev.rick.jjk.client.model.BbModels;
import dev.rick.jjk.curse.KoGuy;
import dev.rick.jjk.curse.KoGuy.Mood;
import dev.rick.jjk.registry.ModSounds;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Ko-Guy, drawn from his cubes (tools/voxel_ko_guy.py). What he means to do is {@link KoPoses}; what comes of it, with a body that weighs what
 * his does, is {@link KoBody}; and how that looks when it is too fast to see is {@link KoSmear}.
 */
public class KoGuyRenderer extends EntityRenderer<KoGuy, KoGuyRenderer.State> {
    public static final String NAME = "ko_guy";
    private static final RenderType SKIN = RenderTypes.entityCutout(JJK.id("textures/entity/" + NAME + ".png"));
    private static final float WHITE = 1023.5f / 1024;
    private static final Map<Integer, Known> KNOWN = new HashMap<>();

    public static class State extends EntityRenderState {
        KoSmear.@Nullable Look look, cut;
        Map<String, BitSet> gone = Map.of();
        @Nullable KoWounds wounds;
        /** What he is saying, as far as he has got; and how much of it is still to be seen. */
        List<FormattedCharSequence> says = List.of();
        float clear, high;
        Vec3 mouth = Vec3.ZERO;
        int[] wide = {};
    }

    /** One of them, as this client knows him. */
    private static final class Known {
        @Nullable KoBody body;
        final KoWounds wounds = new KoWounds(KoWounds.KO_GUY);
        final KoSmear smear = new KoSmear();
        Mood mood = Mood.WATCH;
        /** His own time: it stops for a moment when something goes in. */
        float clock, last = Float.NaN, hold, down = -1;
        boolean wall, grounded;
        int says = -1, heard, buzzed, chat, chatted;
        float said;
        Vec3 speed = Vec3.ZERO;
        /** What has come off him, and where that lies. */
        @Nullable Vec3 cut;
        float cutYaw, cutAt;
    }

    public KoGuyRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius = 0.7f;
    }

    static void kicks(int id, float flight) {
        Known k = KNOWN.get(id);
        if (k != null && k.body != null) k.body.flight = Math.max(3, flight);
    }

    static void stabs(int id, Vec3 at) {
        Known k = KNOWN.get(id);
        if (k != null && k.body != null) k.body.stuck = at;
    }

    static void severs(int id, Vec3 at, Vec3 dir) {
        Known k = KNOWN.get(id);
        if (k == null || k.body == null) return;
        k.cut = at;
        k.cutYaw = (float) (Mth.atan2(-dir.x, dir.z) * Mth.RAD_TO_DEG);
        k.cutAt = k.clock;
    }

    static void ends(int id) {
        Known k = KNOWN.remove(id);
        BbModel model = BbModels.get(NAME);
        if (k != null && k.body != null && model != null) KoWounds.end(model, k.body.kept(), k.body, KoWounds.KO_GUY, n -> !k.body.tailed && (n.matches("tail_[345]") || n.equals("stinger")));
    }

    /** (His wings reach a long way out of his box; and what he leaves behind is further off.) */
    @Override
    protected boolean affectedByCulling(KoGuy e) {
        return false;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    // ---------------------------------------------------------------- what the game knows of him

    @Override
    public void extractRenderState(KoGuy e, State s, float partial) {
        super.extractRenderState(e, s, partial);
        s.look = s.cut = null;
        BbModel model = BbModels.get(NAME);
        if (model == null) return;
        if (KNOWN.size() > 24) KNOWN.clear();
        Known k = KNOWN.computeIfAbsent(e.getId(), i -> new Known());
        if (k.body == null) k.body = new KoBody(model, e.getUUID().getLeastSignificantBits());
        KoBody b = k.body;
        Level level = e.level();
        float real = e.tickCount + partial, dt = Float.isNaN(k.last) ? 0 : Mth.clamp(real - k.last, 0, 20);
        if (real < k.last) dt = 0;
        k.last = real;
        // (Something went in: for a moment there is nothing but that.)
        float held = Math.min(k.hold, dt * 0.9f);
        k.hold = Math.max(0, k.hold - dt);
        k.clock += dt - held;

        Vec3 at = e.getPosition(partial);
        Mood mood = e.mood();
        float t = real - e.began;
        Entity who = e.watched();
        Vec3 up = e.surface().getUnitVec3();
        if (mood != k.mood) changed(e, k, b, mood);
        if (mood != Mood.FALL) k.down = -1;
        else if (k.down < 0 && e.onGround() && t > 2) {
            k.down = 0;
            b.lands(1.4f);
            ClientFx.distanceShake(at, 14, 0.35f);
        } else if (k.down >= 0) k.down += dt;
        if (dt > 0) k.speed = k.speed.lerp(e.position().subtract(new Vec3(e.xo, e.yo, e.zo)), Math.min(1, dt * 0.9));
        b.tailed = e.tailed();
        b.look = who == null ? null : who.getEyePosition(partial);
        if (mood == Mood.SLY && t < 26) b.stuck = null;
        if (mood == Mood.SLY && b.stuck == null && t > 28) b.stuck = at.add(Vec3.directionFromRotation(0, e.getYRot()).scale(3.6)).add(0, 0.25, 0);
        KoPoses.pose(b, new KoPoses.Now(mood, t, e.cold(), e.tailed(), up, Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot), k.speed, k.wall, k.down, !e.onGround() && !mood.up() && k.speed.y < -0.25));
        b.ground = b.goal.air ? new Vec3(0, 1, 0) : up;
        b.floor = (v, n) -> floor(level, e, v, n, b.root);
        b.step = (v, hard) -> step(e, v, hard);
        b.live(at, k.clock);

        for (KoWounds.Blow w; (w = KoWounds.told(e.getId())) != null; ) {
            float power = Mth.clamp(w.power() / 9, 0.08f, 1);
            Vec3 in = k.wounds.struck(model, b.posing(), b, w, k.clock);
            b.struck(in, w.dir(), power);
            k.hold = Math.max(k.hold, 0.6f + 2.4f * power);
        }
        s.gone = k.wounds.gone(model, k.clock);
        s.wounds = k.wounds.any() ? k.wounds : null;
        Vec3 eye = net.minecraft.client.Minecraft.getInstance().gameRenderer.mainCamera().position();
        s.look = k.smear.look(model, b.posing(), b.q, b.root, b.goal.beat > 12, 1, at, eye, k.clock);
        cut(model, k, s, at, eye);
        speaks(e, k, s, b, at, real);
        sounds(e, k, b, mood, t);
    }

    private static void changed(KoGuy e, Known k, KoBody b, Mood mood) {
        Level level = e.level();
        Vec3 f = Vec3.directionFromRotation(0, e.getYRot()), eye = e.position().add(0, 1.1, 0);
        switch (mood) {
            case CLING -> b.lands(Mth.clamp((float) b.speed.length() / 1.3f, 0.3f, 1));
            case STUCK -> {
                k.wall = level.clip(new ClipContext(eye, eye.add(f.scale(2.3)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, e)).getType() != HitResult.Type.MISS;
                b.lands(1);
                ClientFx.distanceShake(e.position(), 12, 0.3f);
            }
            case SLY -> b.stuck = null;
            case SKID, BITE -> b.lands(0.6f);
            case TURN -> say(level, eye, "ko_guy_rasp", 1.2f, 0.7f);
            case REEL -> say(level, eye, "ko_guy_hurt", 1f, 0.8f);
            default -> {}
        }
        k.mood = mood;
        k.heard = 0;
    }

    private static Vec3 floor(Level level, KoGuy e, Vec3 v, Vec3 n, Vec3 root) {
        Vec3 from = v.add(n.scale(0.9)), to = v.subtract(n.scale(1.1));
        var hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, e));
        // (Nothing there: as if there were.)
        return hit.getType() == HitResult.Type.MISS || hit.isInside() ? v.subtract(n.scale(v.subtract(root).dot(n))) : hit.getLocation();
    }

    private static void step(KoGuy e, Vec3 at, float hard) {
        Vec3 n = e.surface().getUnitVec3();
        var ground = e.level().getBlockState(net.minecraft.core.BlockPos.containing(at.subtract(n.scale(0.1))));
        if (ground.isAir()) return;
        e.level().playLocalSound(at.x, at.y, at.z, ground.getSoundType().getStepSound(), SoundSource.HOSTILE, 0.18f + 0.4f * hard, 0.8f + 0.2f * e.getRandom().nextFloat(), false);
    }

    private static void say(Level level, Vec3 at, String name, float volume, float pitch) {
        level.playLocalSound(at.x, at.y, at.z, ModSounds.get(name), SoundSource.HOSTILE, volume, pitch, false);
    }

    private static void sounds(KoGuy e, Known k, KoBody b, Mood mood, float t) {
        Level level = e.level();
        Vec3 at = b.middle.add(0, 0.5, 0);
        var r = e.getRandom();
        if (b.goal.beat > 24 && k.last - k.buzzed > 9 && mood != Mood.FLUTTER) {
            k.buzzed = (int) k.last;
            say(level, at, "ko_guy_buzz", 0.8f, 1.05f + 0.25f * r.nextFloat());
        }
        if (--k.chat < 0) {
            k.chat = 200 + r.nextInt(400);
            if (mood == Mood.WATCH || mood == Mood.STALK || mood == Mood.CLING) say(level, at, r.nextInt(3) == 0 ? "ko_guy_rasp" : "ko_guy_chitter", 0.8f, 0.9f + 0.2f * r.nextFloat());
        }
        if (k.heard == 0 && mood == Mood.TURN && t > 29) {
            k.heard = 1;
            say(level, at, "ko_guy_scream", 1.6f, 0.8f);
            say(level, at, "ko_guy_buzz", 1.4f, 0.8f);
        }
        if (k.heard == 0 && mood == Mood.SPIT && t > 1) {
            k.heard = 1;
            say(level, at, "ko_guy_chew", 0.8f, 0.6f);
        }
        if (k.heard == 0 && mood == Mood.POUNCE) {
            k.heard = 1;
            say(level, at, "ko_guy_scream", 1.0f, 1.25f);
        }
        if (k.heard == 0 && mood == Mood.CROUCH && t > 1) {
            k.heard = 1;
            say(level, at, "ko_guy_rasp", 0.7f, 1.3f);
        }
    }

    // ---------------------------------------------------------------- what has come off him

    /** It hasn't heard yet. */
    private static void cut(BbModel model, Known k, State s, Vec3 about, Vec3 eye) {
        if (k.cut == null) return;
        float t = k.clock - k.cutAt, left = Mth.clamp((110 - t) / 14, 0, 1), life = (float) Math.exp(-t / 38);
        if (left <= 0 || model.bones.get("tail_3") == null) {
            k.cut = null;
            return;
        }
        float jump = Math.max(0, Mth.sin(t * 0.62f)) * life;
        Vec3 at = k.cut.add(0, -0.28 + 0.55 * jump + 1.1 * Math.max(0, t < 9 ? Mth.sin(t / 9 * Mth.PI) : 0), 0).subtract(about);
        Map<String, Matrix4f> in = new HashMap<>();
        Matrix4f m = new Matrix4f().translate((float) at.x, (float) at.y, (float) at.z).rotateY((180 - k.cutYaw) * Mth.DEG_TO_RAD + 0.9f * Mth.sin(t * 0.31f) * life + t * 0.02f * life).scale(KoBody.SCALE * left).rotateX(-1.57f);
        String[] of = {"tail_3", "tail_4", "tail_5", "stinger"};
        Vector3f o = model.bone("tail_3")[0];
        m.translate(-o.x, -o.y, -o.z);
        for (int i = 0; i < of.length; i++) {
            Vector3f[] g = model.bone(of[i]);
            float a = (i == 0 ? 0 : -0.16f) + 0.62f * life * Mth.sin(t * 1.25f - i * 1.1f), c = 0.5f * life * Mth.sin(t * 0.83f - i * 0.9f);
            m = new Matrix4f(m).translate(g[0].x, g[0].y, g[0].z).rotate(new Quaternionf().rotationZYX(c, 0, a)).translate(-g[0].x, -g[0].y, -g[0].z);
            in.put(of[i], m);
        }
        s.cut = new KoSmear.Look(in, Map.of(), Map.of(), 0, eye.subtract(about).toVector3f(), false, 1);
    }

    // ---------------------------------------------------------------- what he has to say for himself

    private static final String VOWELS = "aeiou";

    private void speaks(KoGuy e, Known k, State s, KoBody b, Vec3 at, float real) {
        s.says = List.of();
        if (e.says() != k.says) {
            // (What he said before you were there you have missed.)
            k.said = k.says == -1 && e.tickCount < 5 ? -999 : real;
            k.says = e.says();
        }
        if (k.says < 0) return;
        String all = KoGuy.line(k.says);
        float t = real - k.said, per = 1.15f;
        int n = Math.min(all.length(), (int) (t / per));
        if (n <= 0 || t > all.length() * per + 42) return;
        if (n != k.chatted && n <= all.length()) {
            k.chatted = n;
            char c = Character.toLowerCase(all.charAt(n - 1));
            if (Character.isLetter(c) && n % 2 == 0) {
                int v = VOWELS.indexOf(c);
                say(e.level(), at.add(0, 2.2, 0), "talk_rough_" + VOWELS.charAt(v >= 0 ? v : c % 5), 0.75f, 1.55f + 0.35f * e.getRandom().nextFloat());
            }
        }
        // In lines of so much; what isn't said yet isn't there.
        List<FormattedCharSequence> lines = new ArrayList<>();
        List<Integer> wide = new ArrayList<>();
        int from = 0;
        while (from < all.length()) {
            int to = Math.min(all.length(), from + 26);
            if (to < all.length()) {
                int cut = all.lastIndexOf(' ', to);
                if (cut > from) to = cut;
            }
            String whole = all.substring(from, to).trim(), now = from >= n ? "" : all.substring(from, Math.min(to, n)).stripLeading();
            wide.add(getFont().width(whole));
            lines.add(Component.literal(now).withStyle(Style.EMPTY).getVisualOrderText());
            from = to;
        }
        s.says = lines;
        s.wide = wide.stream().mapToInt(i -> i).toArray();
        s.clear = Mth.clamp((all.length() * per + 42 - t) / 8, 0, 1);
        Vec3 head = b.at("head", 0, 9, 0);
        s.mouth = new Vec3(head.x - at.x, Math.max(head.y - at.y, 0.6) + 0.45, head.z - at.z);
    }

    // ---------------------------------------------------------------- drawing

    @Override
    public void submit(State s, PoseStack ps, SubmitNodeCollector c, CameraRenderState cam) {
        BbModel model = BbModels.get(NAME);
        KoSmear.Look look = s.look, cut = s.cut;
        if (model == null || look == null) return;
        int light = LightCoordsUtil.pack(Math.max(12, LightCoordsUtil.block(s.lightCoords)), LightCoordsUtil.sky(s.lightCoords));
        Map<String, BitSet> gone = s.gone;
        // (His light and shade are drawn on him, as the Finger Bearer's are.)
        c.submitCustomGeometry(ps, SKIN, (p, buf) -> KoSmear.draw(p, buf, model, look, gone, light, -1));
        if (s.wounds != null) {
            KoWounds w = s.wounds;
            c.submitCustomGeometry(ps, SKIN, (p, buf) -> w.line(p, buf, look.now(), light, WHITE, WHITE));
        }
        if (cut != null) c.submitCustomGeometry(ps, SKIN, (p, buf) -> KoSmear.piece(p, buf, model.bones.get("tail_3"), cut, light));
        if (!s.says.isEmpty() && s.clear > 0.05f) {
            ps.pushPose();
            ps.translate(s.mouth.x, s.mouth.y + 0.24 * s.says.size(), s.mouth.z);
            ps.rotate(cam.orientation);
            ps.scale(0.026f, -0.026f, 0.026f);
            int a = (int) (255 * s.clear) << 24;
            for (int i = 0; i < s.says.size(); i++) {
                float x = -s.wide[i] / 2f;
                c.submitText(ps, x, i * 10, s.says.get(i), false, Font.DisplayMode.NORMAL, 0xF000F0, a | 0xF2E6A0, 0, a | 0x1A1420);
            }
            ps.popPose();
        }
        super.submit(s, ps, c, cam);
    }
}
