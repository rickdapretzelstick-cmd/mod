package dev.rick.jjk.client.wounds;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.rick.jjk.JJK;
import dev.rick.jjk.client.anim.PoseKeys;
import dev.rick.jjk.client.anim.rig.Rig;
import dev.rick.jjk.client.fx.Voxels;
import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.wounds.Wound;
import dev.rick.jjk.core.wounds.Wounds;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Draws what {@link Wounds} says is on someone: their own skin, four times as fine, with the marks painted into it, so they
 * bend, fade and go behind armour with it. A second skin over it shines by itself: embers in a burn that is still hot, and
 * the green of a Jackpot closing them. The hardest blows take blocks out of the body, a pixel each, that fly off and come
 * back as it heals. Only a look, each player's own ({@code /jjkwounds}).
 */
public final class BodyDamage {
    /** How many bodies can be painted at once. */
    private static final int SLOTS = 24;
    private static final RenderType PLAIN = RenderTypes.entityCutout(Identifier.withDefaultNamespace("textures/misc/white.png"));
    private static final Random R = new Random();

    /** One painting of someone: what it looks like, what of it can shine, and what is missing from it. */
    private static final class Canvas {
        final int[] shown = new int[Skin.SIZE * Skin.SIZE];
        final float[] ember = new float[Skin.SIZE * Skin.SIZE], heal = new float[Skin.SIZE * Skin.SIZE];
        final byte[] whose = new byte[Skin.SIZE * Skin.SIZE];
        final BitSet[] out = new BitSet[6];
        final boolean[] charred = new boolean[6];
        Wound.Body body = Wound.Body.NONE;

        Canvas() {
            for (int k = 0; k < 6; k++) out[k] = new BitSet();
        }
    }

    private static final class Slot {
        final DynamicTexture skin, glow;
        final Identifier skinId, glowId;
        final int[] base = new int[Skin.SIZE * Skin.SIZE];
        final boolean[] lit = new boolean[Skin.SIZE * Skin.SIZE];
        /** What is being shown, and the one the next is painted on, away from the game's own thread. */
        Canvas now = new Canvas(), next = new Canvas();
        @Nullable java.util.concurrent.CompletableFuture<Void> job;
        int entity = -1;
        long painted;
        boolean ready, slim, glowing;
        @Nullable Identifier from;

        Slot(int i) {
            skin = new DynamicTexture(() -> "jjk wounds " + i, Skin.SIZE, Skin.SIZE, true);
            glow = new DynamicTexture(() -> "jjk wounds glow " + i, Skin.SIZE, Skin.SIZE, true);
            skinId = JJK.id("wounds/skin_" + i);
            glowId = JJK.id("wounds/glow_" + i);
            Minecraft.getInstance().getTextureManager().register(skinId, skin);
            Minecraft.getInstance().getTextureManager().register(glowId, glow);
            glow.upload();
        }

        void clear() {
            entity = -1;
            ready = glowing = false;
            from = null;
            now.body = Wound.Body.NONE;
            for (BitSet b : now.out) b.clear();
        }
    }

    private static final List<Slot> ALL = new ArrayList<>();
    private static final Map<Integer, Slot> ON = new HashMap<>();
    /** The skin each was last drawn in, and whether it is the slim one. */
    private record Worn(Identifier skin, boolean slim, long at) {}
    private static final Map<Integer, Worn> WORN = new HashMap<>();

    private BodyDamage() {}

    public static void init() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, ctx) -> dispatcher.register(ClientCommands.literal("jjkwounds").executes(c -> {
            JJKConfig.get().client.wounds = !JJKConfig.get().client.wounds;
            JJKConfig.save();
            c.getSource().sendFeedback(Component.literal("Wounds: " + (JJKConfig.get().client.wounds ? "on" : "off")));
            return 1;
        })));
    }

    public static void clear() {
        for (Slot s : ALL) s.clear();
        ON.clear();
        WORN.clear();
    }

    /** In a scene whoever is in it is as the scene has them. */
    private static boolean staged(int id) {
        return dev.rick.jjk.client.firstdeath.FirstDeathClient.playing(id) || dev.rick.jjk.client.sanctum.SanctumClient.cast(id);
    }

    /** The skin to draw someone in: theirs, marked, if there is anything on them. */
    public static Identifier skin(LivingEntityRenderState state, Identifier own) {
        Integer id = state.getData(PoseKeys.ENTITY);
        return id == null ? own : skin(id, own, state instanceof AvatarRenderState a && a.skin.model() == PlayerModelType.SLIM);
    }

    public static Identifier skin(int id, Identifier own, boolean slim) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !JJKConfig.get().client.wounds) return own;
        Entity e = mc.level.getEntity(id);
        if (e == null || Wounds.of(e).wounds().isEmpty()) return own;
        WORN.put(id, new Worn(own, slim, mc.level.getGameTime()));
        Slot s = ON.get(id);
        return s == null || !s.ready || !own.equals(s.from) || staged(id) ? own : s.skinId;
    }

    // ---------------------------------------------------------------- painting

    public static void tick(Minecraft mc) {
        if (mc.level == null) {
            if (!ON.isEmpty() || !WORN.isEmpty()) clear();
            return;
        }
        long now = mc.level.getGameTime();
        WORN.values().removeIf(w -> now - w.at > 100 || now < w.at);
        ON.values().removeIf(s -> {
            Entity e = mc.level.getEntity(s.entity);
            if (e != null && WORN.containsKey(s.entity) && !Wounds.of(e).wounds().isEmpty()) return false;
            if (e != null) changed(s, e, false);
            s.clear();
            return true;
        });
        for (var worn : WORN.entrySet()) {
            if (!(mc.level.getEntity(worn.getKey()) instanceof LivingEntity e)) continue;
            Wound.Body body = Wounds.of(e);
            if (body.wounds().isEmpty()) continue;
            Slot s = ON.get(e.getId());
            if (s == null) {
                s = free();
                if (s == null) continue;
                s.entity = e.getId();
                ON.put(e.getId(), s);
            }
            if (s.job != null) {
                if (!s.job.isDone()) {
                    if (s.ready && now % 2 == 0) glow(s, e, now);
                    continue;
                }
                boolean good = !s.job.isCompletedExceptionally(), first = !s.ready;
                s.job = null;
                if (good && worn.getValue().skin.equals(s.from)) {
                    hang(s);
                    changed(s, e, !first || now - newest(s.now.body) < 10);
                }
            }
            if (!worn.getValue().skin.equals(s.from)) {
                s.ready = false;
                if (!read(mc, worn.getValue().skin, s.base)) continue;
                s.from = worn.getValue().skin;
                s.slim = worn.getValue().slim;
            }
            // Again when anything is new, and now and then as the blood dries.
            if (!s.ready || body != s.now.body || now - s.painted > 60) {
                s.painted = now;
                boolean chips = Voxels.on();
                Slot it = s;
                s.job = java.util.concurrent.CompletableFuture.runAsync(() -> paint(it.next, it.base, it.slim, body, now, chips), net.minecraft.util.Util.backgroundExecutor());
            }
            if (!s.ready) continue;
            if (now % 2 == 0 || body.closing()) glow(s, e, now);
            if (!staged(e.getId())) loose(mc, s, e, now);
        }
    }

    private static long newest(Wound.Body b) {
        long n = 0;
        for (Wound w : b.wounds()) n = Math.max(n, w.born());
        return n;
    }

    @Nullable
    private static Slot free() {
        for (Slot s : ALL) if (s.entity < 0 && (s.job == null || s.job.isDone())) return s;
        if (ALL.size() >= SLOTS) return null;
        Slot s = new Slot(ALL.size());
        ALL.add(s);
        return s;
    }

    /** A skin's picture, as fine as ours; false while it is not there to be read. */
    private static boolean read(Minecraft mc, Identifier skin, int[] into) {
        if (mc.getTextureManager().getTexture(skin) instanceof DynamicTexture d) {
            NativeImage im = d.getPixels();
            return im != null && copy(im, into);
        }
        try (var in = mc.getResourceManager().open(skin); NativeImage im = NativeImage.read(in)) {
            return copy(im, into);
        } catch (java.io.IOException e) {
            return false;
        }
    }

    private static boolean copy(NativeImage im, int[] into) {
        if (im.getWidth() < 64 || im.getHeight() != im.getWidth()) return false;
        for (int y = 0; y < Skin.SIZE; y++) for (int x = 0; x < Skin.SIZE; x++) into[x + y * Skin.SIZE] = im.getPixel(x * im.getWidth() / Skin.SIZE, y * im.getHeight() / Skin.SIZE);
        return true;
    }

    /** Shows what has just been painted. */
    private static void hang(Slot s) {
        Canvas was = s.now, is = s.next;
        NativeImage im = s.skin.getPixels();
        for (int p = 0; p < is.shown.length; p++) if (!s.ready || is.shown[p] != was.shown[p]) im.setPixel(p % Skin.SIZE, p / Skin.SIZE, is.shown[p]);
        s.skin.upload();
        s.now = is;
        s.next = was;
        s.ready = true;
    }

    private static void paint(Canvas s, int[] base, boolean slim, Wound.Body body, long now, boolean chips) {
        List<WoundPaint> all = new ArrayList<>();
        for (Wound w : body.wounds()) all.add(new WoundPaint(w, now));
        System.arraycopy(base, 0, s.shown, 0, base.length);
        java.util.Arrays.fill(s.ember, 0);
        java.util.Arrays.fill(s.heal, 0);
        for (Skin.Box o : slim ? Skin.SLIM : Skin.WIDE) {
            BitSet out = s.out[o.part];
            out.clear();
            List<Integer> on = new ArrayList<>();
            for (int i = 0; i < all.size(); i++) if (all.get(i).near(o)) on.add(i);
            s.charred[o.part] = false;
            if (chips) {
                for (int k = 0; k < o.d; k++) for (int j = 0; j < o.h; j++) for (int i = 0; i < o.w; i++) {
                    // (Never the face.)
                    if (o.part == Skin.HEAD && k == 0) continue;
                    for (int n : on) {
                        if (!all.get(n).takes(o.x + i + 0.5f, o.y + j + 0.5f, o.z + k + 0.5f, o.part, n)) continue;
                        out.set(o.block(i, j, k));
                        s.charred[o.part] |= body.wounds().get(n).kind() == Wound.Kind.BURN;
                        break;
                    }
                }
            }
            for (int t = 0; t < o.at.length; t++) {
                int p = o.at[t], c = base[p];
                if ((c >>> 24) == 0) continue;
                int to = c;
                if (out.get(o.block[t])) to = 0;
                else if (!on.isEmpty()) {
                    float r = (c >> 16 & 255) / 255f, g = (c >> 8 & 255) / 255f, b = (c & 255) / 255f, cover = 0;
                    for (int n : on) {
                        WoundPaint w = all.get(n);
                        w.r = r;
                        w.g = g;
                        w.b = b;
                        w.cover = w.ember = 0;
                        w.burnt = false;
                        w.at(o.px[t], o.py[t], o.pz[t]);
                        if (w.cover <= 0) continue;
                        r = w.r;
                        g = w.g;
                        b = w.b;
                        cover = Math.max(cover, w.cover);
                        // (The newer burn over the older: they do not add up to a blaze.)
                        if (w.ember > 0 || w.burnt) {
                            s.ember[p] = w.ember;
                            s.whose[p] = (byte) n;
                        }
                    }
                    if (cover > 0) {
                        to = c & 0xFF000000 | Math.round(r * 255) << 16 | Math.round(g * 255) << 8 | Math.round(b * 255);
                        s.heal[p] = Math.min(1, cover);
                    }
                }
                s.shown[p] = to;
            }
        }
        s.body = body;
    }

    private static final int[][] HOT = {{0xFFF7B0, 0xFFD23A, 0xFF7A14}, {0xFFD0FF, 0xE050FF, 0x7A14C8}, {0xFFE6F6, 0xFF7AD0, 0xD02A90}, {0xE6F8FF, 0x5AC0FF, 0x1C5AE6}, {0xFFE0B0, 0xFF6038, 0xC01410}};

    /** How hot a burn still is, 1 to 0. */
    private static float heat(Wound w, LivingEntity e, long now) {
        if (w.kind() != Wound.Kind.BURN || e.isInWater()) return 0;
        float cool = 1 - (now - w.born()) / (110 + 700 * Math.min(0.2f, w.size()));
        return Mth.clamp(e.isOnFire() && w.hue() == Wound.Hue.FIRE ? Math.max(cool, 0.75f) : cool, 0, 1);
    }

    private static void glow(Slot s, LivingEntity e, long now) {
        Canvas on = s.now;
        Wound.Body body = on.body;
        float[] heat = new float[body.wounds().size()];
        boolean any = body.closing();
        for (int i = 0; i < heat.length; i++) any |= (heat[i] = heat(body.wounds().get(i), e, now)) > 0;
        if (!any && !s.glowing) return;
        NativeImage im = s.glow.getPixels();
        for (Skin.Box o : s.slim ? Skin.SLIM : Skin.WIDE) {
            for (int t = 0; t < o.at.length; t++) {
                int p = o.at[t], c = 0;
                if (any && (on.shown[p] >>> 24) != 0) {
                    if (body.closing() && on.heal[p] > 0.06f) {
                        // Brightest along the edges it is closing from, and running over it.
                        float wave = 0.5f + 0.5f * Mth.sin(o.py[t] * 1.1f + o.px[t] * 0.5f + now * 0.8f), a = Mth.clamp(on.heal[p] * (0.35f + 0.65f * wave), 0, 1);
                        c = Math.round(235 * a) << 24 | (a > 0.75f ? 0xD6FFE6 : a > 0.4f ? 0x59FF9C : 0x16C765);
                    } else if (on.ember[p] > 0.05f && heat[on.whose[p]] > 0) {
                        // Each point flickers to itself, and whole patches breathe.
                        float h = WoundPaint.hash(p & 255, p >> 8, 0, 9), breathe = WoundPaint.noise(o.px[t] * 0.6f, o.py[t] * 0.6f - now * 0.11f, o.pz[t] * 0.6f + now * 0.05f, 4);
                        float f = on.ember[p] * heat[on.whose[p]] * (0.45f + 0.75f * breathe) + 0.24f * (Mth.sin(now * (0.7f + h) + h * 40) * on.ember[p] * heat[on.whose[p]]);
                        int[] hot = HOT[body.wounds().get(on.whose[p]).hue().ordinal()];
                        if (f > 0.08f) c = Math.round(255 * Math.min(1, f * 2.6f)) << 24 | hot[f > 0.72f ? 0 : f > 0.34f ? 1 : 2];
                    }
                }
                if (c != 0 || s.lit[p]) {
                    im.setPixel(p % Skin.SIZE, p / Skin.SIZE, c);
                    s.lit[p] = c != 0;
                }
            }
        }
        s.glow.upload();
        s.glowing = any;
    }

    // ---------------------------------------------------------------- what comes off them

    /** Where a point of the body is in the world, near enough (as they would stand). */
    private static Vec3 world(Entity e, float x, float y, float z) {
        float yaw = (e instanceof LivingEntity le ? le.yBodyRot : e.getYRot()) * Mth.DEG_TO_RAD, fx = -Mth.sin(yaw), fz = Mth.cos(yaw), k = e.getBbWidth() / 0.6f * 0.9375f / 16;
        return e.position().add(fz * x * k - fx * z * k, (24 - y) / 32 * e.getBbHeight(), -fx * x * k - fz * z * k);
    }

    private static boolean own(Entity e) {
        Minecraft mc = Minecraft.getInstance();
        return e == mc.player && mc.options.getCameraType().isFirstPerson();
    }

    /** Blocks gone from the body fly off it, and ones that are back have come in from the air. */
    private static void changed(Slot s, Entity e, boolean fresh) {
        if (!Voxels.on() || own(e) || staged(e.getId())) return;
        boolean gone = Wounds.of(e).wounds().isEmpty();
        if (!fresh && !gone) return;
        int n = 0;
        for (Skin.Box o : s.slim ? Skin.SLIM : Skin.WIDE) {
            BitSet was = gone ? s.now.out[o.part] : s.next.out[o.part], is = gone ? new BitSet() : s.now.out[o.part], diff = (BitSet) is.clone();
            diff.xor(was);
            for (int b = diff.nextSetBit(0); b >= 0 && n < 60; b = diff.nextSetBit(b + 1), n++) {
                int i = b % o.w, j = b / o.w % o.h, k = b / o.w / o.h;
                float x = o.x + i + 0.5f, y = o.y + j + 0.5f, z = o.z + k + 0.5f, mx = o.x + o.w / 2f, mz = o.z + o.d / 2f;
                Vec3 at = world(e, x, y, z), away = at.subtract(world(e, mx, y, mz)).normalize();
                int color = o.face[b] >= 0 && s.base[o.face[b]] >>> 24 != 0 ? s.base[o.face[b]] & 0xFFFFFF : 0x5A0C10;
                if (is.get(b)) {
                    Voxels.loose(at, away.scale(0.12 + 0.12 * R.nextDouble()).add(e.getDeltaMovement().scale(0.5)).add(0, 0.06 + 0.1 * R.nextDouble(), 0), 0.055f,
                            color, s.now.charred[o.part] ? 0x1A1210 : 0x4A0A0E, 18 + R.nextInt(16), 0.035f, null);
                } else {
                    Vec3 off = away.scale(0.5 + 0.5 * R.nextDouble()).add(R.nextGaussian() * 0.25, R.nextGaussian() * 0.25, R.nextGaussian() * 0.25);
                    Voxels.loose(at.add(off), off.scale(0.05), 0.055f, s.now.body.closing() || gone && dev.rick.jjk.core.combat.Combat.has(e, dev.rick.jjk.core.combat.CombatStatus.JACKPOT) ? 0x59FF9C : color, color, 14, 0, at);
                }
            }
        }
    }

    /** Sparks off what is still hot, and a drop now and then from someone in a bad way. */
    private static void loose(Minecraft mc, Slot s, LivingEntity e, long now) {
        if (!Voxels.on() || own(e) || mc.isPaused() || e.distanceToSqr(mc.gameRenderer.mainCamera().position()) > 40 * 40) return;
        for (Wound w : s.now.body.wounds()) {
            float hot = heat(w, e, now);
            if (hot > 0.25f && R.nextFloat() < hot * (0.1f + 2 * w.size())) {
                int[] c = HOT[w.hue().ordinal()];
                Voxels.loose(world(e, w.x() + (float) R.nextGaussian() * 1.5f, w.y() + (float) R.nextGaussian() * 2, w.z()), new Vec3(R.nextGaussian() * 0.012, 0.03 + 0.04 * R.nextDouble(), R.nextGaussian() * 0.012),
                        0.018f + 0.022f * R.nextFloat(), c[R.nextInt(2)], c[2], 12 + R.nextInt(14), 0, null);
            }
            if (s.now.body.closing() && R.nextInt(4) == 0) {
                Voxels.loose(world(e, w.x(), w.y(), w.z()), new Vec3(R.nextGaussian() * 0.02, 0.05 + 0.05 * R.nextDouble(), R.nextGaussian() * 0.02), 0.03f, 0xD6FFE6, 0x16C765, 12, 0, null);
            }
        }
        float low = 1 - e.getHealth() / e.getMaxHealth();
        if (low > 0.5f && !s.now.body.closing() && R.nextFloat() < 0.16f * low) {
            Wound w = s.now.body.wounds().get(R.nextInt(s.now.body.wounds().size()));
            if (w.kind() != Wound.Kind.BURN) Voxels.loose(world(e, w.x(), w.y() + 1, w.z() * 1.1f), Vec3.ZERO, 0.03f, 0xA80E14, 0x4E0C0C, 26, 0.03f, null);
        }
    }

    // ---------------------------------------------------------------- drawing

    /** Over the body, once it is posed: what shines, and the insides of what is missing. */
    static <S extends LivingEntityRenderState> void over(PoseStack ps, SubmitNodeCollector c, int light, S state, net.minecraft.client.model.HumanoidModel<?> model) {
        Integer id = state.getData(PoseKeys.ENTITY);
        Slot s = id == null ? null : ON.get(id);
        if (s == null || !s.ready || !JJKConfig.get().client.wounds || staged(id)) return;
        if (s.glowing) glow(ps, c, state, model, s);
        int over = OverlayTexture.pack(OverlayTexture.u(0), OverlayTexture.v(state.hasRedOverlay));
        Rig.Parts parts = Rig.parts(model);
        for (Skin.Box o : s.slim ? Skin.SLIM : Skin.WIDE) if (!s.now.out[o.part].isEmpty()) inside(ps, c, light, over, s, o, Rig.chain(parts, o.part));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void glow(PoseStack ps, SubmitNodeCollector c, LivingEntityRenderState state, net.minecraft.client.model.HumanoidModel model, Slot s) {
        c.order(1).submitModel(model, state, ps, RenderTypes.entityTranslucentEmissive(s.glowId), 0xF000F0, OverlayTexture.NO_OVERLAY, -1, null, 0);
    }

    /** Your own arm, in first person. */
    public static void hand(PoseStack ps, SubmitNodeCollector c, int light, ModelPart arm, boolean right, Rig.Parts parts) {
        Minecraft mc = Minecraft.getInstance();
        Slot s = mc.player == null ? null : ON.get(mc.player.getId());
        if (s == null || !s.ready || !JJKConfig.get().client.wounds || staged(mc.player.getId())) return;
        if (s.glowing) c.order(1).submitModelPart(arm, ps, RenderTypes.entityTranslucentEmissive(s.glowId), 0xF000F0, OverlayTexture.NO_OVERLAY, null);
        Skin.Box o = (s.slim ? Skin.SLIM : Skin.WIDE)[right ? Skin.RIGHT_ARM : Skin.LEFT_ARM];
        if (!s.now.out[o.part].isEmpty()) inside(ps, c, light, OverlayTexture.NO_OVERLAY, s, o, Rig.chain(parts, o.part));
    }

    /** The sides and bottom of every gap: {@code chain} is the limb's own pieces, joint by joint. */
    private static void inside(PoseStack ps, SubmitNodeCollector c, int light, int over, Slot s, Skin.Box o, List<ModelPart> chain) {
        int[] cut = o.h != 12 ? new int[] {0, o.h} : o.part == Skin.BODY ? new int[] {0, 8, 12} : new int[] {0, 6, 10, 12};
        if (chain.size() < cut.length - 1) cut = new int[] {0, o.h};
        BitSet out = (BitSet) s.now.out[o.part].clone();
        boolean charred = s.now.charred[o.part];
        ps.pushPose();
        for (int g = 0; g + 1 < cut.length; g++) {
            chain.get(g).translateAndRotate(ps);
            int from = cut[g], to = cut[g + 1];
            // Its corner, from the piece's own joint: a limb's first piece hangs from the shoulder or hip, the rest from their middle.
            float ox, oy, oz;
            if (g == 0) {
                ox = switch (o.part) {
                    case Skin.RIGHT_ARM -> o.w == 3 ? -2 : -3;
                    case Skin.LEFT_ARM -> -1;
                    case Skin.RIGHT_LEG, Skin.LEFT_LEG -> -2;
                    default -> -4;
                };
                oy = o.part == Skin.HEAD ? -8 : o.part == Skin.RIGHT_ARM || o.part == Skin.LEFT_ARM ? -2 : 0;
                oz = -o.d / 2f;
            } else {
                ox = -o.w / 2f;
                oy = -from;
                oz = -o.d / 2f;
            }
            c.submitCustomGeometry(ps, PLAIN, (pose, buf) -> {
                for (int b = out.nextSetBit(0); b >= 0; b = out.nextSetBit(b + 1)) {
                    int i = b % o.w, j = b / o.w % o.h, k = b / o.w / o.h;
                    if (j < from || j >= to) continue;
                    float x = ox + i, y = oy + j, z = oz + k, h = WoundPaint.hash(i, j, k, 21);
                    int base = charred ? (h > 0.7f ? 0x4A1712 : h > 0.35f ? 0x241815 : 0x17100E) : h > 0.6f ? 0x7A1218 : h > 0.3f ? 0x5E0C12 : 0x480A0E;
                    // Each side of the gap that is still body.
                    if (i > 0 && !out.get(b - 1)) quad(pose, buf, x, y, z, x, y, z + 1, x, y + 1, z + 1, x, y + 1, z, 1, 0, 0, base, light, over);
                    if (i < o.w - 1 && !out.get(b + 1)) quad(pose, buf, x + 1, y, z, x + 1, y + 1, z, x + 1, y + 1, z + 1, x + 1, y, z + 1, -1, 0, 0, base, light, over);
                    if (j > 0 && !out.get(b - o.w)) quad(pose, buf, x, y, z, x + 1, y, z, x + 1, y, z + 1, x, y, z + 1, 0, 1, 0, base, light, over);
                    if (j < o.h - 1 && !out.get(b + o.w)) quad(pose, buf, x, y + 1, z, x, y + 1, z + 1, x + 1, y + 1, z + 1, x + 1, y + 1, z, 0, -1, 0, base, light, over);
                    if (k > 0 && !out.get(b - o.w * o.h)) quad(pose, buf, x, y, z, x, y + 1, z, x + 1, y + 1, z, x + 1, y, z, 0, 0, 1, base, light, over);
                    if (k < o.d - 1 && !out.get(b + o.w * o.h)) quad(pose, buf, x, y, z + 1, x + 1, y, z + 1, x + 1, y + 1, z + 1, x, y + 1, z + 1, 0, 0, -1, base, light, over);
                }
            });
        }
        ps.popPose();
    }

    private static void quad(PoseStack.Pose p, VertexConsumer b, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz,
                             float nx, float ny, float nz, int color, int light, int over) {
        v(p, b, ax, ay, az, 0, 0, nx, ny, nz, color, light, over);
        v(p, b, bx, by, bz, 1, 0, nx, ny, nz, color, light, over);
        v(p, b, cx, cy, cz, 1, 1, nx, ny, nz, color, light, over);
        v(p, b, dx, dy, dz, 0, 1, nx, ny, nz, color, light, over);
    }

    private static void v(PoseStack.Pose p, VertexConsumer b, float x, float y, float z, float u, float t, float nx, float ny, float nz, int color, int light, int over) {
        b.addVertex(p, x / 16, y / 16, z / 16).setColor(0xFF000000 | color).setUv(u, t).setOverlay(over).setLight(light).setNormal(p, nx, ny, nz);
    }
}
