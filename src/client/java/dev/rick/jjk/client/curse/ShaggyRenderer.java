package dev.rick.jjk.client.curse;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.JJK;
import dev.rick.jjk.client.fx.ClientFx;
import dev.rick.jjk.client.model.BbModel;
import dev.rick.jjk.client.model.BbModels;
import dev.rick.jjk.curse.Shaggy;
import dev.rick.jjk.curse.Shaggy.Mood;
import dev.rick.jjk.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.BitSet;
import java.util.HashMap;
import java.util.Map;

/**
 * The shaggy curse of Roppongi, drawn from its cubes (tools/voxel_shaggy.py). What it means to do is {@link ShaggyPoses}; what comes of that, with
 * all that weight and all that fur, is {@link ShaggyBody}.
 */
public class ShaggyRenderer extends EntityRenderer<Shaggy, ShaggyRenderer.State> {
    public static final String NAME = "shaggy";
    static final RenderType SKIN = RenderTypes.entityCutout(JJK.id("textures/entity/" + NAME + ".png"));
    private static final float WHITE = 1023.5f / 1024;
    private static final Map<Integer, Known> KNOWN = new HashMap<>();
    private static final KoWounds.Made MADE = new KoWounds.Made(n -> switch (n.replaceAll("_(left|right)$", "")) {
        case "body" -> 3.2;
        case "leg", "arm", "crown" -> 1.9;
        case "forearm", "shin", "foot", "beard", "fringe" -> 1.1;
        case "hand" -> 0.8;
        default -> 0;
    }, new int[] {0x5B2A78, 0x2C123C, 0x5B3F37, 0x45302A}, new int[] {0x342521, 0x6B3A86, 0x5B2A78, 0x3A1850, 0x4A1E66, 0x180A24},
            (n, i) -> n.startsWith("teeth") ? 0xC9C6BE : n.startsWith("eyeball") ? 0xE5E6E0 : n.startsWith("claw") ? 0x15151A
                    : n.equals("crown") || n.equals("jaw") || n.startsWith("lid") || n.startsWith("stalk") || n.startsWith("forearm") || n.startsWith("hand") || n.startsWith("finger") || n.startsWith("shin_") || n.startsWith("foot") ? i % 3 == 0 ? 0x7D834A : 0x9BA05E
                    : i % 7 == 0 ? 0x5B2A78 : i % 3 == 0 ? 0x5B3F37 : 0x342521);

    public static class State extends EntityRenderState {
        KoSmear.@Nullable Look look;
        Map<String, BitSet> gone = Map.of();
        @Nullable KoWounds wounds;
    }

    private static final class Known {
        @Nullable ShaggyBody body;
        final KoWounds wounds = new KoWounds(MADE);
        final KoSmear smear = new KoSmear();
        Mood mood = Mood.WATCH;
        float clock, last = Float.NaN, hold, early;
        boolean ground = true;
        int heard, chat = 60, trod;
        Vec3 speed = Vec3.ZERO;
    }

    public ShaggyRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius = 0.9f;
    }

    static void lands(int id, float hard) {
        Known k = KNOWN.get(id);
        if (k != null && k.body != null) k.body.lands(hard);
    }

    static void ends(int id) {
        Known k = KNOWN.remove(id);
        BbModel model = BbModels.get(NAME);
        if (k != null && k.body != null && model != null) KoWounds.end(model, k.body.kept(), k.body, MADE, n -> !k.body.armed && n.matches("(forearm|hand|finger|claw)_right.*"));
    }

    @Override
    protected boolean affectedByCulling(Shaggy e) {
        return false;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(Shaggy e, State s, float partial) {
        super.extractRenderState(e, s, partial);
        s.look = null;
        BbModel model = BbModels.get(NAME);
        if (model == null) return;
        if (KNOWN.size() > 24) KNOWN.clear();
        Known k = KNOWN.computeIfAbsent(e.getId(), i -> new Known());
        if (k.body == null) k.body = new ShaggyBody(model, e.getUUID().getLeastSignificantBits());
        ShaggyBody b = k.body;
        Level level = e.level();
        float real = e.tickCount + partial, dt = Float.isNaN(k.last) || real < k.last ? 0 : Mth.clamp(real - k.last, 0, 20);
        k.last = real;
        float held = Math.min(k.hold, dt * 0.9f);
        k.hold = Math.max(0, k.hold - dt);
        k.clock += dt - held;

        Vec3 at = e.getPosition(partial);
        Mood mood = e.mood();
        if (mood != k.mood) {
            // (Out from behind its hands it is half way to biting already.)
            k.early = mood == Mood.CHOMP && k.mood == Mood.PLEAD ? 7 : 0;
            if (mood == Mood.DIZZY || mood == Mood.REEL) b.lands(0.5f);
            k.mood = mood;
            k.heard = 0;
        }
        float t = real - e.began + k.early;
        boolean ground = e.onGround();
        if (ground && !k.ground && k.speed.y < -0.25) b.lands(Mth.clamp((float) -k.speed.y, 0.2f, 1));
        k.ground = ground;
        if (dt > 0) k.speed = k.speed.lerp(e.position().subtract(new Vec3(e.xo, e.yo, e.zo)), Math.min(1, dt * 0.9));
        var who = e.watched();
        b.armed = e.armed();
        b.look = who == null ? null : who.getEyePosition(partial);
        b.floor = v -> floor(level, e, v, at);
        b.step = (v, hard) -> level.playLocalSound(v.x, v.y, v.z, net.minecraft.sounds.SoundEvents.SLIME_BLOCK_STEP, SoundSource.HOSTILE, 0.25f + 0.4f * hard, 0.7f + 0.2f * e.getRandom().nextFloat(), false);
        ShaggyPoses.pose(b, new ShaggyPoses.Now(mood, t, e.armed(), Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot), k.speed, ground));
        b.live(at, k.clock);

        for (KoWounds.Blow w; (w = KoWounds.told(e.getId())) != null; ) {
            float power = Mth.clamp(w.power() / 9, 0.08f, 1);
            b.struck(k.wounds.struck(model, b.posing(), b, w, k.clock), w.dir(), power);
            k.hold = Math.max(k.hold, 0.6f + 2.2f * power);
        }
        s.gone = k.wounds.gone(model, k.clock);
        s.wounds = k.wounds.any() ? k.wounds : null;
        s.look = k.smear.look(model, b.posing(), b.q, b.root, false, 0.4f, at, Minecraft.getInstance().gameRenderer.mainCamera().position(), k.clock);
        sounds(e, k, b, mood, t, dt);
    }

    private static Vec3 floor(Level level, Shaggy e, Vec3 v, Vec3 at) {
        var hit = level.clip(new ClipContext(new Vec3(v.x, at.y + 1.1, v.z), new Vec3(v.x, at.y - 1.1, v.z), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, e));
        return hit.getType() == HitResult.Type.MISS || hit.isInside() ? new Vec3(v.x, at.y, v.z) : hit.getLocation();
    }

    private static void sounds(Shaggy e, Known k, ShaggyBody b, Mood mood, float t, float dt) {
        Level level = e.level();
        Vec3 at = b.middle;
        if (mood == Mood.ROLL && t > Mood.ROLL.lands && (k.trod -= Math.round(dt * 10)) < 0) {
            k.trod = 45;
            level.playLocalSound(at.x, at.y, at.z, ModSounds.get("surge_hit"), SoundSource.HOSTILE, 0.5f, 0.6f + 0.1f * e.getRandom().nextFloat(), false);
            ClientFx.distanceShake(at, 9, 0.12f);
        }
        if (k.heard == 0 && t > 1) {
            String say = switch (mood) {
                case CHOMP -> "shaggy_grunt";
                case GRAB, PLEAD -> "shaggy_chuckle";
                case RAKE, PANT -> "shaggy_grunt";
                default -> null;
            };
            k.heard = 1;
            if (say != null) level.playLocalSound(at.x, at.y, at.z, ModSounds.get(say), SoundSource.HOSTILE, 0.9f, mood == Mood.PLEAD ? 1.45f : 0.9f + 0.15f * e.getRandom().nextFloat(), false);
        }
        if (mood == Mood.WATCH && dt > 0 && --k.chat < 0) {
            k.chat = 400 + e.getRandom().nextInt(700);
            level.playLocalSound(at.x, at.y, at.z, ModSounds.get("shaggy_chuckle"), SoundSource.HOSTILE, 0.7f, 0.9f + 0.15f * e.getRandom().nextFloat(), false);
        }
    }

    // ---------------------------------------------------------------- drawing

    @Override
    public void submit(State s, PoseStack ps, SubmitNodeCollector c, CameraRenderState cam) {
        BbModel model = BbModels.get(NAME);
        KoSmear.Look look = s.look;
        if (model == null || look == null) return;
        int light = LightCoordsUtil.pack(Math.max(12, LightCoordsUtil.block(s.lightCoords)), LightCoordsUtil.sky(s.lightCoords));
        Map<String, BitSet> gone = s.gone;
        // (Its light and shade are drawn on it, as the Finger Bearer's are.)
        c.submitCustomGeometry(ps, SKIN, (p, b) -> KoSmear.draw(p, b, model, look, gone, light, -1));
        if (s.wounds != null) {
            KoWounds w = s.wounds;
            c.submitCustomGeometry(ps, SKIN, (p, b) -> w.line(p, b, look.now(), light, WHITE, WHITE));
        }
        super.submit(s, ps, c, cam);
    }
}
