package dev.rick.jjk.client.sanctum;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.JJK;
import dev.rick.jjk.client.anim.AnimLibrary;
import dev.rick.jjk.client.anim.AnimPlayer;
import dev.rick.jjk.client.anim.Clip;
import dev.rick.jjk.client.anim.HandPos;
import dev.rick.jjk.client.anim.PoseFrame;
import dev.rick.jjk.client.model.BbModel;
import dev.rick.jjk.client.model.BbModels;
import dev.rick.jjk.client.render.ClientBeam;
import dev.rick.jjk.client.render.Glow;
import dev.rick.jjk.client.render.LessonLayer;
import dev.rick.jjk.client.render.LoveBeams;
import dev.rick.jjk.client.render.PurpleMass;
import dev.rick.jjk.client.render.RikaRenderer;
import dev.rick.jjk.client.render.YutaGear;
import dev.rick.jjk.registry.ModSounds;
import dev.rick.jjk.sanctum.Script;
import dev.rick.jjk.sanctum.Stage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;
import java.util.Random;

import static dev.rick.jjk.sanctum.PureLove.*;

/** What moves in "Pure Love": what hangs over the other one; a ring; Rika, at her full height; the light between them, and where it goes. */
final class PureLoveScene extends Scene {
    static final Scene IT = new PureLoveScene();
    private static final RenderType WHOLE_HER = RenderTypes.entityCutout(JJK.id("textures/entity/sanctum/rika_dark.png")), THIN_HER = RenderTypes.entityTranslucent(JJK.id("textures/entity/sanctum/rika_dark.png"));
    private static final float[] PINK = {1f, 0.4f, 1f}, INK = {0.02f, 0.10f, 0.08f}, SICK = {0.25f, 1f, 0.62f};
    private static final int HERS = 0xFFFF8A80;
    private static final BlockState[] BITS = {Blocks.STONE_BRICKS.defaultBlockState(), Blocks.CRACKED_STONE_BRICKS.defaultBlockState(), Blocks.ANDESITE.defaultBlockState(), Blocks.DEEPSLATE_TILES.defaultBlockState(), Blocks.DARK_OAK_PLANKS.defaultBlockState()};
    /** How wide the beam is, from its middle to its side. */
    private static final double HALF = 2.3;

    private PureLoveScene() {}

    // ---------------------------------------------------------------- them

    @Override
    LessonLayer.Marks marks(float t) {
        float tired = t < LOOK ? 0.3f : 0.3f * (1 - Mth.clamp((t - LOOK) / 60, 0, 1));
        float sag = Math.max(0, 1 - Math.abs(t - 76) / 14), end = Mth.clamp((t - END + 30) / 12, 0, 1);
        float shut = Math.max(Math.max(tired, sag), Math.max(end, blink(t)));
        return new LessonLayer.Marks(0.45f, 0, shut, shut, false);
    }

    private static float blink(float t) {
        for (int b : new int[] {34, 118, 226, 288, 376, 590, 742, 1078, 1140}) if (t >= b && t < b + 6) return 1 - Math.abs(t - b - 3) / 3;
        return 0;
    }

    /** (The ring is on their finger: {@link #ring}. This one teaches, and gives nothing.) */
    @Override
    ItemStack holding(float t) {
        return ItemStack.EMPTY;
    }

    @Override
    List<Person> people() {
        return List.of(new Person("geto_zero", false, dev.rick.jjk.sanctum.PureLove::foe, t -> 180f,
                List.of(new Script.Cue(0, "court_hold"), new Script.Cue(BRACE + 60, "court_brace"), new Script.Cue(MET, "court_strain")), t -> ItemStack.EMPTY));
    }

    @Override
    long hour(float t) {
        return 18000;
    }

    @Override
    Sky sky(float t) {
        float k = t < LOOSE ? 0.25f * grown(t) : 1 - Mth.clamp((t - DUST + 40) / 70, 0, 1);
        return new Sky(mix(0x2A3350, 0xB060B0, k), mix(0x0C1024, 0x3A1850, k), mix(0x9FB4E8, 0xFFC0FF, k), 0.55f + 0.3f * k);
    }

    private static int mix(int a, int b, float k) {
        int out = 0;
        for (int s = 0; s <= 16; s += 8) out |= Math.round(Mth.lerp(k, a >> s & 255, b >> s & 255)) << s;
        return out;
    }

    // ---------------------------------------------------------------- drawn

    @Override
    void render(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, float t) {
        Quaternionf face = new Quaternionf(Minecraft.getInstance().gameRenderer.mainCamera().rotation());
        ring(c, ps, cam, face, t);
        if (t < GIVES + 6) Glow.over(() -> mass(c, ps, cam, s, face, t));
        if (t >= HEARD - 20 && t < DUST + 110) her(c, ps, cam, s, face, t);
        stones(c, ps, cam, level, s, t);
        if (t >= GATHER && t < LOOSE + 6) Glow.over(() -> gather(c, ps, cam, s, face, t));
        if (t >= LOOSE && t < DUST) beam(c, ps, cam, s, face, t);
        if (t >= DUST - 30) motes(c, ps, cam, s, face, t);
    }

    private static void at(PoseStack ps, Vec3 cam, Stage s, Vec3 where) {
        Vec3 w = s.at(where);
        ps.pushPose();
        ps.translate(w.x - cam.x, w.y - cam.y, w.z - cam.z);
    }

    /** A thin band of gold on one finger of their left hand; and the light that comes on in it. */
    private static void ring(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Quaternionf face, float t) {
        var me = Minecraft.getInstance().player;
        Matrix4f m = me == null ? null : HandPos.handWorld(me, 1, false);
        if (m == null) return;
        ps.pushPose();
        ps.translate(-cam.x, -cam.y, -cam.z);
        ps.mulPose(m);
        ps.scale(16, 16, 16);
        int light = LightCoordsUtil.FULL_BRIGHT;
        // (The back of the hand: a slim arm is a pixel narrower.)
        float out = me.getSkin().model() == net.minecraft.world.entity.player.PlayerModelType.SLIM ? 1 : 2;
        c.submitCustomGeometry(ps, YutaGear.TYPE, (pose, b) -> {
            YutaGear.box(pose, b, 0, 1.5f, -1.05f, out + 0.3f, 1.9f, -0.05f, YutaGear.GOLD, light);
            YutaGear.box(pose, b, out, 1.45f, -0.75f, out + 0.42f, 1.95f, -0.35f, YutaGear.PINK, light);
        });
        ps.popPose();
        float on = Mth.clamp((t - LIT) / 16, 0, 1) * (1 - Mth.clamp((t - DUST) / 90, 0, 1)), soon = 0.18f * Mth.clamp((t - HEARD) / 20, 0, 1) * (0.6f + 0.4f * Mth.sin(t * 0.25f));
        float a = Math.max(on, t < LIT ? soon : 0), last = 0.35f * Mth.clamp((t - LAST) / 14, 0, 1) * (1 - Mth.clamp((t - END + 34) / 14, 0, 1));
        a = Math.max(a, last);
        if (a <= 0.01f) return;
        Vector3f o = m.transformPosition(new Vector3f(out + 0.5f, 1.7f, -0.55f));
        float first = Math.max(0, 1 - Math.abs(t - LIT - 8) / 14), beat = 0.88f + 0.12f * Mth.sin(t * 0.4f);
        ps.pushPose();
        ps.translate(o.x - cam.x, o.y - cam.y, o.z - cam.z);
        Glow.halo(c, ps, face, (0.16f + 0.5f * first) * beat, PINK[0], PINK[1], PINK[2], 0.85f * a);
        Glow.halo(c, ps, face, 0.06f + 0.1f * first, 1, 1, 1, a);
        Random r = new Random(4);
        Vector3f eye = new Vector3f(cam.toVector3f()).sub(o);
        for (int i = 0; i < 7 && on > 0.2f && t < REACH; i++) {
            float k = (t * 0.02f + r.nextFloat()) % 1, turn = r.nextFloat() * 6.28f + t * 0.05f;
            Vector3f[] p = new Vector3f[10];
            for (int j = 0; j < p.length; j++) {
                float q = Math.max(0, k - 0.025f * j), d = 0.05f + 0.42f * q;
                p[j] = new Vector3f(d * Mth.cos(turn + q * 5), 0.6f * q, d * Mth.sin(turn + q * 5));
            }
            Glow.strip(c, ps, p, 0.014f, 1f, 0.75f, 1f, 0.8f * on * (1 - k), eye);
        }
        ps.popPose();
    }

    /** What the other one has over them: black, and turning, and as wide as the gate; thrown, at the last. */
    private static Vec3 mass(float t) {
        Vec3 up = new Vec3(0, 6.6 + 0.2 * Math.sin(t * 0.06), FAR + 0.8), out = new Vec3(0, 3.0, FAR - 3.6);
        float k = Mth.clamp((t - LOOSE + 4) / 9, 0, 1);
        return up.lerp(out, k * k * (3 - 2 * k)).add(0, 0, 2.0 * Mth.clamp((t - MET) / (GIVES - MET), 0, 1));
    }

    private static void mass(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stage s, Quaternionf face, float t) {
        Vec3 where = mass(t);
        float r = 1.05f * (0.85f + 0.15f * Mth.clamp((t - BRACE) / 60, 0, 1)) * PurpleMass.pulse(t * 0.3f), bad = Mth.clamp((t - MET) / (GIVES - MET), 0, 1);
        if (t >= GIVES) r *= 1 - Mth.clamp((t - GIVES) / 6, 0, 1);
        if (r <= 0.02f) return;
        at(ps, cam, s, where);
        Vector3f eye = cam.subtract(s.at(where)).toVector3f();
        Glow.halo(c, ps, face, r * 5.4f, SICK[0], SICK[1], SICK[2], 0.22f);
        Glow.inkRing(c, ps, face, r * 0.2f, r * 2.6f, INK[0], INK[1], INK[2], 0.95f, 5, t * 0.7f);
        Glow.inkRing(c, ps, face, r * 1.4f, r * 3.3f, INK[0] * 0.5f, INK[1] * 0.5f, INK[2] * 0.5f, 0.6f, 6, -t * 0.5f);
        Glow.inkSphere(c, ps, r * 1.9f, INK[0], INK[1], INK[2], 0.96f, eye, false);
        Glow.sphere(c, ps, r * 1.95f, SICK[0], SICK[1], SICK[2], 0.7f, eye, true);
        Random q = new Random((long) (t / 2) * 13);
        for (int i = 0; i < 6 + (int) (10 * bad); i++) {
            Vector3f d = new Vector3f(q.nextFloat() - 0.5f, q.nextFloat() - 0.5f, q.nextFloat() - 0.5f).normalize();
            Glow.bolt(c, ps, new Vector3f(d).mul(r * 1.8f), new Vector3f(d).mul(r * (2.3f + 1.6f * q.nextFloat())), 0.05f, SICK[0], SICK[1], SICK[2], 0.8f, q.nextLong());
        }
        // Turns of it, coming in from all round to be part of it.
        for (int i = 0; i < 9; i++) {
            float ph = (t * 0.012f + i / 9f) % 1;
            Vector3f[] p = new Vector3f[22];
            for (int j = 0; j < p.length; j++) {
                float k = Mth.clamp(ph - 0.22f + 0.22f * j / (p.length - 1), 0, 1), turn = i * 0.7f + k * 5, d = r * (4.6f - 2.8f * k);
                p[j] = new Vector3f(d * Mth.cos(turn), d * 0.45f * Mth.sin(turn + i) * (1 - k), d * Mth.sin(turn));
            }
            Glow.strip(c, ps, p, 0.12f, SICK[0], SICK[1], SICK[2], 0.4f * Mth.sin(3.14f * ph), eye);
        }
        ps.popPose();
    }

    private static float herAlpha(float t) {
        return t >= GOES ? 1 - Mth.clamp((t - GOES) / 46, 0, 1) : 1;
    }

    /** Rika: a shape in the dark, to start with, and two rows of teeth; and then all of her. */
    private static void her(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stage s, Quaternionf face, float t) {
        BbModel model = BbModels.get("rika");
        Clip rise = AnimLibrary.get("love_rika_rise"), guard = AnimLibrary.get("love_rika_guard"), hold = AnimLibrary.get("love_rika_hold"), fire = AnimLibrary.get("love_rika_fire"), last = AnimLibrary.get("love_rika_last");
        if (model == null || rise == null || guard == null || hold == null || fire == null || last == null) return;
        AnimPlayer clips = new AnimPlayer();
        int[] when = {COMES, COMES + 140, REACH, LOOSE, DUST - 10};
        Clip[] what = {rise, guard, hold, fire, last};
        for (int i = 0; i < when.length && t >= when[i]; i++) {
            clips.play(what[i], 1);
            clips.advance(((i + 1 < when.length ? Math.min(t, when[i + 1]) : t) - when[i]) * 50);
        }
        boolean shape = t < COMES;
        BbModel.Posing pose = RikaRenderer.posing(clips.sample(new PoseFrame()));
        float come = Mth.clamp((t - COMES) / 52, 0, 1), up = 1 - (1 - come) * (1 - come), alpha = herAlpha(t);
        // (Before she comes she is only a darkness that has her outline, further back, over the hall.)
        Vec3 where = shape ? new Vec3(0, -1.0, -9.5) : HER.add(0, -9.2 * (1 - up), 0);
        if (t >= LOOSE && t < DUST) where = where.add(0.04 * Math.sin(t * 2.3), 0.05 * Math.sin(t * 3.1), -0.25);
        if (shape) alpha = 0.86f * Mth.clamp((t - HEARD + 20) / 40, 0, 1) * (1 - Mth.clamp((t - COMES + 10) / 10, 0, 1));
        if (alpha <= 0.02f) return;
        float scale = RikaRenderer.SCALE * SIZE * (shape ? 1.15f : 1);
        int color = Math.round(alpha * 255) << 24 | (shape ? 0x0A060C : 0xFFFFFF);
        at(ps, cam, s, where);
        ps.rotate(new Quaternionf().rotationY((float) Math.toRadians(180 - s.yaw())));
        ps.scale(scale, scale, scale);
        c.submitCustomGeometry(ps, alpha < 0.99f ? THIN_HER : WHOLE_HER, (p, b) -> model.render(p, b, pose, LightCoordsUtil.FULL_BRIGHT, color, OverlayTexture.NO_OVERLAY, true));
        ps.popPose();
        // The dark she comes up out of.
        float pool = Mth.clamp((t - LIT) / 20, 0, 1) * (1 - Mth.clamp((t - OVER) / 60, 0, 1));
        if (pool > 0) {
            at(ps, cam, s, HER.add(0, 0.06, 0));
            for (int i = 0; i < 5; i++) Glow.inkRing(c, ps, (0.5f + 0.9f * i) * pool, 0.95f, 0.03f, 0.0f, 0.04f, 0.95f);
            Glow.ring(c, ps, 4.6f * pool, 0.35f, PINK[0], PINK[1], PINK[2], 0.6f * pool);
            ps.popPose();
        }
        // Light off the ring, up round the two of them, once she is there.
        float with = Mth.clamp((t - OVER) / 40, 0, 1) * (1 - Mth.clamp((t - LOOSE + 20) / 20, 0, 1));
        if (with > 0) {
            at(ps, cam, s, new Vec3(0, 0, -1));
            Vector3f eye = cam.subtract(s.at(0, 0, -1)).toVector3f();
            for (int i = 0; i < 8; i++) {
                float ph = (t * 0.009f + i / 8f) % 1;
                Vector3f[] p = new Vector3f[24];
                for (int j = 0; j < p.length; j++) {
                    float k = Mth.clamp(ph - 0.2f + 0.2f * j / (p.length - 1), 0, 1), turn = i * 1.9f + k * 5.5f, d = 3.4f - 1.0f * k;
                    p[j] = new Vector3f(d * Mth.cos(turn), 0.1f + 8.5f * k, d * Mth.sin(turn));
                }
                Glow.strip(c, ps, p, 0.10f, PINK[0], PINK[1], PINK[2], 0.45f * with * Mth.sin(3.14f * ph), eye);
                Glow.strip(c, ps, p, 0.03f, 1, 0.9f, 1, 0.7f * with * Mth.sin(3.14f * ph), eye);
            }
            ps.popPose();
        }
    }

    /** What lay about the court comes up off it, and hangs there; and is blown away. */
    private static void stones(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, float t) {
        if (t < COMES || t > GIVES + 60) return;
        Random r = new Random(21);
        for (int i = 0; i < 90; i++) {
            double a = r.nextDouble() * 6.283, d = 2.6 + 8 * Math.sqrt(r.nextDouble()), h = 0.8 + 6.5 * r.nextDouble() * r.nextDouble() + 0.8 * r.nextDouble(), late = 90 * r.nextDouble();
            float size = 0.12f + 0.42f * r.nextFloat() * r.nextFloat(), up = Mth.clamp((t - COMES - 10 - (float) late) / 80, 0, 1);
            double x = d * Math.cos(a), z = 1 + d * Math.sin(a), y = size / 2 + h * up * up * (3 - 2 * up) + 0.08 * Math.sin(t * 0.06 + a) * up;
            if (up <= 0) continue;
            float go = Math.max(0, t - LOOSE - (float) (z + 9) * 0.25f);
            if (go > 0) {
                double v = 1.1 * go - 0.004 * go * go;
                x += Math.signum(x) * 0.42 * v;
                z += 0.75 * v;
                y += 0.16 * go - 0.006 * go * go;
                if (y < 0) continue;
            }
            float turn = (t - COMES) * 0.014f * (i % 2 == 0 ? 1 : -1) + go * 0.2f;
            ScenePieces.bit(c, ps, cam, level, s, BITS[i % BITS.length], new Vec3(x, y, z), new Quaternionf().rotationXYZ(turn + i, turn * 1.3f, i), size, BlockPos.containing(s.at(0, 2, 2)));
        }
    }

    private static float grown(float t) {
        float k = Mth.clamp((t - GATHER) / (LOOSE - 24 - GATHER), 0, 1), in = Mth.clamp((t - LOOSE + 22) / 14, 0, 1);
        return t < GATHER ? 0 : (0.12f + 0.88f * k * (0.4f + 0.6f * k)) * (1 - 0.45f * in);
    }

    /** What they make between them. */
    private static void gather(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stage s, Quaternionf face, float t) {
        float g = grown(t), r = 0.95f * g * (1 + 0.05f * Mth.sin(t * 0.9f)), tight = Mth.clamp((t - LOOSE + 22) / 14, 0, 1);
        at(ps, cam, s, HEART);
        Vector3f eye = cam.subtract(s.at(HEART)).toVector3f();
        Glow.halo(c, ps, face, r * 4.2f, PINK[0], PINK[1], PINK[2], 0.5f);
        Glow.sphere(c, ps, r * 1.35f, PINK[0], PINK[1], PINK[2], 0.8f, eye, true);
        Glow.solidCore(c, ps, r * 0.8f, 1f, 0.86f, 1f, 1f, eye);
        Glow.halo(c, ps, face, r * 1.8f, 1, 1, 1, 0.55f + 0.45f * tight);
        Random q = new Random((long) (t / 2) * 17);
        for (int i = 0; i < 3 + (int) (8 * g); i++) {
            Vector3f d = new Vector3f(q.nextFloat() - 0.5f, q.nextFloat() - 0.5f, q.nextFloat() - 0.5f).normalize();
            Glow.bolt(c, ps, new Vector3f(d).mul(r), new Vector3f(d).mul(r * (1.6f + 1.8f * q.nextFloat())), 0.03f + 0.03f * g, 1f, 0.7f, 1f, 0.9f, q.nextLong());
        }
        for (int i = 0; i < 14; i++) {
            float ph = (t * (0.018f + 0.012f * g) + i / 14f) % 1, lean = i * 2.4f, reach = 1.4f + 3.4f * g;
            Vector3f[] p = new Vector3f[18];
            for (int j = 0; j < p.length; j++) {
                float k = Mth.clamp(ph - 0.25f + 0.25f * j / (p.length - 1), 0, 1), turn = i + k * 4.5f, d = r + reach * (1 - k) * (1 - k);
                p[j] = new Vector3f(d * Mth.cos(turn), d * Mth.sin(turn) * Mth.cos(lean), d * Mth.sin(turn) * Mth.sin(lean));
            }
            Glow.strip(c, ps, p, 0.07f, PINK[0], PINK[1], PINK[2], 0.6f * Mth.sin(3.14f * ph), eye);
            Glow.strip(c, ps, p, 0.022f, 1, 1, 1, 0.8f * Mth.sin(3.14f * ph), eye);
        }
        Glow.ring(c, ps, r * 1.9f + 0.3f, 0.05f, 1, 0.8f, 1, 0.7f * g);
        ps.popPose();
    }

    /** It, on its way: against the other's, for as long as that lasts; and then as far as there is anything. */
    private static void beam(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stage s, Quaternionf face, float t) {
        double stopped = mass(t).z - 1.4 - HEART.z, free = 90;
        double len = t < MET ? stopped * (t - LOOSE + 1) / (MET - LOOSE) : t < GIVES ? stopped : Math.min(free, stopped + (t - GIVES) * 7);
        float gone = Mth.clamp((t - DUST + 34) / 30, 0, 1), k = t - GIVES;
        Vec3 from = s.at(HEART), dir = s.at(HEART.add(0, 0, 1)).subtract(from);
        double half = HALF * (1 + 0.25 * Mth.clamp(k / 20, 0, 1));
        ClientBeam b = new ClientBeam(from, dir, len, half, 1, 8, 100000, 0, false);
        b.surgeAt = (long) (LOOSE + 13 * Math.floor((t - LOOSE) / 13));
        if (gone < 1) LoveBeams.scene(c, ps, cam, face, b, t - LOOSE + 4, t, 1 - gone);
        Vec3 end = HEART.add(0, 0, len);
        at(ps, cam, s, HEART);
        float kick = Math.max(0, 1 - (t - LOOSE) / 10);
        Glow.halo(c, ps, face, 2.6f + 6 * kick, 1, 0.8f, 1, 0.9f * (1 - gone));
        ps.popPose();
        if (t < GIVES) {
            // Where the two of them meet: sheets of it thrown out sideways.
            at(ps, cam, s, end);
            Vector3f eye = cam.subtract(s.at(end)).toVector3f();
            Glow.halo(c, ps, face, 5.2f, 1, 0.75f, 1, 0.75f);
            Glow.halo(c, ps, face, 2.4f, 1, 1, 1, 0.9f);
            Random q = new Random((long) (t / 1.5f) * 29);
            float yaw = (float) Math.toRadians(-s.yaw());
            for (int i = 0; i < 26; i++) {
                double a = q.nextDouble() * 6.283, l = 3 + 5.5 * q.nextDouble();
                boolean theirs = i % 4 == 0;
                Vector3f[] p = new Vector3f[14];
                for (int j = 0; j < p.length; j++) {
                    float u = j / 13f;
                    p[j] = new Vector3f((float) (Math.cos(a) * l * u), (float) (Math.sin(a) * l * u), (float) (l * 0.3 * u * u * (theirs ? -1 : 1))).rotateY(yaw);
                }
                Glow.strip(c, ps, p, 0.09f, theirs ? SICK[0] : PINK[0], theirs ? SICK[1] : PINK[1], theirs ? SICK[2] : PINK[2], 0.75f, eye);
            }
            ps.popPose();
        } else {
            // And then nothing is in its way: a wall of light goes out over the court, and the gate, and the hill.
            Vec3 mid = new Vec3(0, 1, FAR);
            at(ps, cam, s, mid);
            Vector3f eye = cam.subtract(s.at(mid)).toVector3f();
            float grow = 1 - (float) Math.exp(-k / 16), a = (1 - Mth.clamp((k - 40) / 70, 0, 1)) * Math.min(1, k / 4);
            Glow.sphere(c, ps, 2 + 21 * grow, PINK[0], PINK[1], PINK[2], 0.8f * a, eye, true);
            for (int i = 0; i < 4; i++) Glow.sphere(c, ps, 1 + (18 - 3.2f * i) * grow, 1, 0.55f + 0.12f * i, 1, 0.55f * a, eye, false);
            Glow.halo(c, ps, face, 6 + 30 * grow, 1, 0.75f, 1, 0.9f * a);
            for (int i = 0; i < 3; i++) {
                float d = k - i * 9;
                if (d > 0 && d < 60) Glow.ring(c, ps, d * 0.75f, 1.4f, 1, 0.7f, 1, 0.75f * (1 - d / 60));
            }
            ps.popPose();
        }
    }

    /** What is left of it, coming down like snow; and what is left of her, going up. */
    private static void motes(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Stage s, Quaternionf face, float t) {
        Random r = new Random(9);
        float in = Mth.clamp((t - DUST + 30) / 30, 0, 1), out = 1 - Mth.clamp((t - END + 40) / 40, 0, 1);
        for (int i = 0; i < 90; i++) {
            double x = -8 + 16 * r.nextDouble(), z = -6 + 18 * r.nextDouble(), top = 7 * r.nextDouble(), v = 0.01 + 0.012 * r.nextDouble();
            Vec3 p = new Vec3(x + 0.4 * Math.sin(t * 0.03 + i), ((top - v * t) % 7 + 7) % 7, z);
            at(ps, cam, s, p);
            Glow.halo(c, ps, face, 0.035f + 0.03f * r.nextFloat(), 1f, 0.7f, 1f, 0.6f * in * out);
            ps.popPose();
        }
        float k = t - GOES;
        if (k > 0 && k < 90) for (int i = 0; i < 130; i++) {
            double from = 40 * r.nextDouble(), a = r.nextDouble() * 6.283, d = 0.3 + 1.7 * r.nextDouble(), h = 0.6 + 6.4 * r.nextDouble();
            float q = (float) (k - from) / 50;
            if (q <= 0 || q >= 1) continue;
            at(ps, cam, s, HER.add(d * Math.cos(a + q), h + 2.6 * q, d * Math.sin(a + q) + (h - 3) * 0.3));
            Glow.halo(c, ps, face, (0.07f + 0.08f * r.nextFloat()) * (1 - q), 1f, 0.6f, 1f, 0.9f * Mth.sin(3.14f * q));
            ps.popPose();
        }
    }

    // ---------------------------------------------------------------- tick by tick

    private static void mod(ClientLevel level, Stage s, Vec3 at, String name, float volume, float pitch) {
        ScenePieces.play(level, s, at.x, at.y + 1, at.z, ModSounds.get(name), volume, pitch);
    }

    private static void lamp(ClientLevel level, Stage s, int x, int y, int z, int bright) {
        BlockState there = SanctumClient.there(level, s, x, y, z);
        if (there.isAir() || there.is(Blocks.LIGHT)) SanctumClient.set(level, s, x, y, z, bright == 0 ? null : Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, bright));
    }

    /** What it did to the place, on this screen: a trough straight through the stones, the gate, and whatever was past it. */
    private static void cut(ClientLevel level, Stage s, int z) {
        Random r = new Random(z * 71L);
        for (int x = -4; x <= 4; x++) {
            double wide = 3.1 + 0.5 * r.nextDouble();
            for (int y = -3; y <= 6; y++) {
                double d = Math.hypot(x, (y + 0.5 - 2.4) * 0.92);
                if (SanctumClient.there(level, s, x, y, z).isAir()) continue;
                if (d < wide) SanctumClient.set(level, s, x, y, z, Blocks.AIR.defaultBlockState());
                else if (y < 0 && d < wide + 1.25) SanctumClient.set(level, s, x, y, z, (r.nextInt(5) == 0 ? Blocks.CRYING_OBSIDIAN : r.nextInt(3) == 0 ? Blocks.COBBLED_DEEPSLATE : Blocks.BLACKSTONE).defaultBlockState());
            }
        }
    }

    @Override
    void tick(ClientLevel level, Stage s, int was, int t) {
        var r = level.getRandom();
        Vec3 ear = Minecraft.getInstance().gameRenderer.mainCamera().position(), foe = new Vec3(0, 0, FAR);
        if (t < LIT && t % 60 == 8) ScenePieces.play(level, s, 0, 6, FAR, SoundEvents.PORTAL_AMBIENT, 0.35f, 0.5f);
        if (t < LOOK && t % 28 == 12) ScenePieces.play(level, s, 0, 1.5, 0, SoundEvents.PLAYER_BREATH, 0.4f, 1.0f);
        if (at(was, t, 74)) ScenePieces.play(level, s, 0, 0, 0, SoundEvents.GRAVEL_STEP, 1f, 0.7f);
        if (at(was, t, 128)) ScenePieces.play(level, s, 0, 1, 0, SoundEvents.ARMOR_EQUIP_LEATHER.value(), 0.7f, 0.9f);
        // Four notes of something, high up, when she is thought of; the same four, low, when she is there.
        int[] tune = {8, 11, 15, 13};
        for (int i = 0; i < 4; i++) {
            if (at(was, t, HEARD + 13 * i)) ScenePieces.note(level, ear, SoundEvents.NOTE_BLOCK_CHIME.value(), tune[i], 0.4f);
            if (at(was, t, WHOLE + 24 * i)) ScenePieces.note(level, ear, SoundEvents.NOTE_BLOCK_BASS.value(), tune[i] - 5, 0.8f);
            if (at(was, t, LAST + 14 * i)) ScenePieces.note(level, ear, SoundEvents.NOTE_BLOCK_CHIME.value(), tune[i], 0.3f);
        }
        if (at(was, t, HEARD - 14)) ScenePieces.play(level, s, 0, 5, -9, SoundEvents.WARDEN_HEARTBEAT, 0.8f, 0.6f);
        if (at(was, t, LIT)) {
            mod(level, s, Vec3.ZERO, "true_love_ring", 0.9f, 1f);
            lamp(level, s, 0, 2, 1, 9);
        }
        if (at(was, t, COMES)) {
            mod(level, s, HER, "true_love_start", 1f, 0.8f);
            ScenePieces.play(level, s, 0, 0, -3, SoundEvents.WARDEN_EMERGE, 1f, 0.7f);
        }
        if (at(was, t, COMES + 30)) mod(level, s, HER, "rika_voice", 1f, 0.7f);
        if (t >= COMES && t < WHOLE) {
            if (t % 12 == 0) ScenePieces.play(level, s, r.nextInt(12) - 6, 0, r.nextInt(12) - 4, SoundEvents.DEEPSLATE_BREAK, 0.8f, 0.5f);
            for (int i = 0; i < 4; i++) {
                double a = r.nextDouble() * 6.283, d = 1 + 7 * r.nextDouble();
                Vec3 p = s.at(d * Math.cos(a), 0.1, d * Math.sin(a));
                level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, BITS[r.nextInt(3)]), p.x, p.y, p.z, 0, 0.3, 0);
                if (t < OVER) {
                    Vec3 q = s.at(HER.x + 2.4 * (r.nextDouble() - 0.5), 0.2, HER.z + 2 * (r.nextDouble() - 0.5));
                    level.addParticle(ParticleTypes.LARGE_SMOKE, q.x, q.y, q.z, 0.12 * (r.nextDouble() - 0.5), 0.12, 0.12 * (r.nextDouble() - 0.5));
                }
            }
        }
        if (at(was, t, OVER)) ScenePieces.play(level, s, 0, 0, 1, SoundEvents.ANVIL_LAND, 0.5f, 0.5f);
        if (at(was, t, GATHER)) mod(level, s, HEART, "tlb_charge", 1f, 1f);
        if (at(was, t, BRACE)) mod(level, s, HEART, "tlb_power", 1f, 0.9f);
        if (t >= GATHER && t < LOOSE && (t - GATHER) % 20 == 0) lamp(level, s, 0, 3, 3, 9 + Math.min(6, (t - GATHER) / 25));
        if (t >= GATHER && t < LOOSE - 20 && (t - GATHER) % (t < BRACE ? 26 : 16) == 6) ScenePieces.play(level, s, 0, 2, 1, SoundEvents.WARDEN_HEARTBEAT, 0.9f, 0.9f);
        if (at(was, t, LOOSE - 14)) ScenePieces.play(level, s, 0, 2, 1, SoundEvents.BEACON_DEACTIVATE, 0.6f, 1.6f);
        if (at(was, t, LOOSE)) {
            mod(level, s, HEART, "tlb_small", 1f, 0.6f);
            mod(level, s, HEART, "ripple_bomb", 1f, 0.55f);
            ScenePieces.play(level, s, 0, 2, 2, SoundEvents.LIGHTNING_BOLT_THUNDER, 1f, 0.6f);
            for (int z = 4; z <= 24; z += 5) lamp(level, s, 0, 3, z, 15);
        }
        if (at(was, t, MET)) mod(level, s, foe, "ripple_bomb", 1f, 0.8f);
        if (t > MET && t < GIVES && t % 7 == 0) ScenePieces.play(level, s, 0, 3, FAR - 4, SoundEvents.TRIDENT_THUNDER.value(), 0.5f, 1.3f + 0.4f * (t - MET) / (GIVES - MET));
        if (at(was, t, GIVES)) {
            ScenePieces.play(level, s, 0, 3, FAR, SoundEvents.GLASS_BREAK, 1f, 0.5f);
            ScenePieces.play(level, s, 0, 3, FAR, SoundEvents.GENERIC_EXPLODE.value(), 1f, 0.5f);
            ScenePieces.play(level, s, 0, 3, FAR, SoundEvents.LIGHTNING_BOLT_THUNDER, 1f, 0.5f);
        }
        if (t >= LOOSE && t < DUST - 20 && t % 22 == 0) mod(level, s, HEART, "tlb_power", 0.7f, 0.6f);
        // (The trough is dug as the light goes over it, so that nobody sees it done.)
        int now = 4 + 3 * (t - LOOSE - 4), then = 4 + 3 * (Math.max(was, LOOSE) - LOOSE - 4);
        for (int z = Math.max(4, then); z < Math.min(46, now); z++) if (z < FAR - 5 || t >= GIVES + 4) cut(level, s, z);
        if (at(was, t, GIVES + 6)) for (int z = (int) FAR - 6; z < 46; z++) cut(level, s, z);
        if (t >= LOOSE && t < DUST) for (int i = 0; i < 5; i++) {
            double z = 3 + 11 * r.nextDouble(), side = r.nextBoolean() ? 1 : -1;
            Vec3 p = s.at(side * 3.4, 0.2, z), v = s.at(new Vec3(side, 0, 0.6)).subtract(s.at(Vec3.ZERO));
            level.addParticle(ParticleTypes.CLOUD, p.x, p.y, p.z, v.x * 0.3, 0.1, v.z * 0.3);
            level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, BITS[r.nextInt(4)]), p.x, p.y, p.z, v.x * 3, 2.5, v.z * 3);
        }
        if (at(was, t, DUST - 34)) {
            ScenePieces.play(level, s, 0, 2, 2, SoundEvents.BEACON_DEACTIVATE, 0.8f, 0.6f);
            for (int z = 4; z <= 24; z += 5) lamp(level, s, 0, 3, z, 0);
            lamp(level, s, 0, 3, 3, 6);
        }
        if (t >= DUST - 30 && t < END - 40 && t % 2 == 0) {
            Vec3 p = s.at(-6 + 12 * r.nextDouble(), 0.3 + 1.5 * r.nextDouble(), 3 + 14 * r.nextDouble());
            level.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, p.x, p.y, p.z, 0.02, 0.01, 0);
        }
        if (at(was, t, GOES)) {
            mod(level, s, HER, "rika_voice", 0.35f, 1.1f);
            ScenePieces.play(level, s, 0, 3, -2, SoundEvents.ALLAY_AMBIENT_WITHOUT_ITEM, 0.4f, 0.7f);
        }
    }

    // ---------------------------------------------------------------- the shots

    private static Vec3 v(double x, double y, double z) {
        return new Vec3(x, y, z);
    }

    private static double ease(double k) {
        return k * k * (3 - 2 * k);
    }

    /** A shaking, {@code by} blocks, that is never the same twice. */
    private static Vec3 shook(Vec3 p, double k, double by) {
        double t = k * 90;
        return p.add(by * Math.sin(t * 1.7), by * Math.sin(t * 2.3 + 1), by * Math.sin(t * 1.9 + 2));
    }

    @Override
    void shots(SanctumCamera.Cut cut) {
        // The court, and the two of them in it; what is over the other one; them, going down, nearly; the hands.
        cut.to(52, 58, k -> cut.f(v(-7.5 + 1.5 * ease(k), 5.2 - 1.8 * ease(k), -8.5 + 1.2 * k), v(1, 2.6, 9)));
        cut.to(72, 62, k -> cut.f(v(2.6, 0.5, FAR - 7.5 + 0.4 * k), v(0, 3.3 + 0.3 * k, FAR)));
        cut.to(122, 38, k -> cut.f(v(1.5 - 0.2 * k, 0.95, 2.6 - 0.3 * k), v(0, 1.1 - 0.15 * Math.sin(Math.PI * Math.min(1, k * 1.6)), 0)));
        cut.to(162, 24, k -> cut.f(v(0.95, 1.35, 1.45 - 0.1 * k), v(0.03, 1.02, 0.38)));
        cut.to(LOOK, 36, k -> cut.f(v(1.1, 1.75, -1.7 + 0.1 * k), v(-0.15, 1.35, 6)));
        // The ring; the voice; what stands behind them; it is said; the ring.
        cut.to(HEARD + 14, 24, k -> cut.f(v(1.15 - 0.08 * k, 1.42, 0.95), v(0.08, 1.3, 0.42)));
        cut.to(ROUND + 10, 30, k -> cut.f(v(0.55 - 0.12 * k, 1.3, 1.9 - 0.15 * k), v(0.02, 1.38, 0.1)));
        cut.to(SAID - 2, 58, k -> cut.f(v(-0.9, 0.9 - 0.1 * k, 2.6), v(0.4, 3.4 + 0.5 * ease(k), -6)));
        cut.to(LIT - 6, 30, k -> cut.f(v(1.9 - 0.18 * k, 1.42, 0.5), v(0.05, 1.46, -0.02)));
        cut.to(COMES + 4, 22, k -> cut.f(v(0.95, 1.5, 1.5), v(0.15, 1.26, 0.48)));
        // She comes; over them; and how large that is.
        cut.to(COMES + 46, 62, k -> cut.f(shook(v(-3.4, 0.7, 4.6), k, 0.03), v(0, 1.6 + 3.0 * ease(k), -2.2)));
        cut.to(OVER - 18, 40, k -> cut.f(shook(v(0.4, 0.8, 4.2 - 0.2 * k), k, 0.02), v(0, 5.4, -2.0)));
        cut.to(WHOLE, 54, k -> cut.f(v(4.4 - 0.4 * k, 1.4, 4.4), v(-0.2, 2.6 - 0.5 * ease(k), -0.8)));
        cut.to(WHOLE + 66, 54, k -> cut.f(v(-3 - 3.5 * ease(k), 1.4 + 2.4 * ease(k), 7 + 6.5 * ease(k)), v(0, 3.2, -1.5)));
        cut.to(REACH, 44, k -> cut.f(v(1.1, 0.8 + 0.1 * k, 2.3), v(-0.1, 2.6 + 0.3 * k, -1.6)));
        // A hand, to hers; it gathers; one face; the other; the third; and it is enough.
        cut.to(GATHER + 14, 52, k -> cut.f(v(-2.6, 1.3, 2.9 + 0.1 * k), v(0.1, 2.3 + 0.2 * k, 0.4)));
        cut.to(GATHER + 58, 52, k -> cut.f(v(4.6 - 0.5 * k, 2.2, 5.6 - 0.4 * k), v(0, 2.9, 0.6)));
        cut.to(BRACE, 28, k -> cut.f(v(0.75 - 0.1 * k, 1.35, 2.2), v(0, 1.52, 0.1)));
        cut.to(BRACE + 30, 34, k -> cut.f(v(1.5, 3.7, 6.6 - 0.5 * k), v(0, 4.9, -0.2)));
        cut.to(BRACE + 66, 34, k -> cut.f(v(-1.5 + 0.2 * k, 1.1, FAR - 3.4), v(0.1, 1.8 + 0.2 * k, FAR)));
        cut.to(LOOSE - 10, 60, k -> cut.f(shook(v(-5.6 + 0.8 * k, 1.5, 7.6 - 0.9 * k), k, 0.02 * k), v(0, 3.1, 0.2)));
        cut.to(LOOSE + 3, 40, k -> cut.f(v(1.6, 1.25, 2.9), v(-0.1, 1.6, 0.2)));
        // Loose. The two of them against each other; the hand; and then all of it, from further and further off.
        cut.to(LOOSE + 20, 64, k -> cut.f(shook(v(-7.5, 2.0, 1.0 + 1.2 * k), k, 0.06), v(0, 3.0, 9)));
        cut.to(LOOSE + 31, 34, k -> cut.f(shook(v(-1.5, 1.35, 2.5), k, 0.03), v(0.1, 1.4, 0.2)));
        cut.to(GIVES + 6, 52, k -> cut.f(shook(v(6.6, 1.3, FAR + 4.6), k, 0.07), v(0, 2.7, FAR - 2.6)));
        cut.to(GIVES + 40, 60, k -> cut.f(shook(v(-7 - 4 * k, 8 + 5 * k, -13 - 4 * k), k, 0.08 * (1 - k)), v(0, 3, 13)));
        cut.to(DUST - 34, 62, k -> cut.f(v(-34 - 14 * ease(k), 24 + 12 * ease(k), -22 - 8 * ease(k)), v(0, 2, 18)));
        // Dust; the way it went; nobody there, soon; and the ring.
        cut.to(DUST + 30, 56, k -> cut.f(v(4.4 + 0.2 * k, 2.3 + 0.3 * k, -3.6), v(-0.6, 1.2, 9)));
        cut.to(LAST - 8, 50, k -> cut.f(v(3.6 - 0.2 * k, 1.3, 4.6), v(-0.2, 2.8 - 0.2 * k, -0.9)));
        cut.to(LAST + 32, 26, k -> cut.f(v(1.15 - 0.08 * k, 1.42, 0.95), v(0.08, 1.3, 0.42)));
        cut.to(END, 34, k -> cut.f(v(0.75 - 0.05 * k, 1.35, 2.5 + 0.35 * k), v(0, 1.38, 0.1)));
    }

    // ---------------------------------------------------------------- over it

    @Override
    List<Line> lines() {
        return List.of(new Line(HEARD + 2, ROUND - 8, "...Always?", HERS), new Line(SAID + 6, LIT - 4, "I'll give you everything.", YOU));
    }

    /** Hers: a child's, and a long way off. */
    @Override
    Voice voice(int color) {
        return color == HERS ? new Voice("soft", 1.5f, 0.1f) : super.voice(color);
    }

    @Override
    float black(float t) {
        return t < 14 ? 1 - t / 14 : Mth.clamp((t - END + 14) / 6, 0, 1);
    }
}
