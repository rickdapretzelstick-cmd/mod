package dev.rick.jjk.client.sanctum;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.client.anim.ClientAnimations;
import dev.rick.jjk.client.fx.FreezeFrame;
import dev.rick.jjk.client.fx.ScreenEffects;
import dev.rick.jjk.client.fx.Voxels;
import dev.rick.jjk.client.hush.HushLook;
import dev.rick.jjk.client.render.Cubes;
import dev.rick.jjk.client.utility.GojoGrabClient;
import dev.rick.jjk.registry.ModSounds;
import dev.rick.jjk.rest.Mark;
import dev.rick.jjk.rest.Rest;
import dev.rick.jjk.rest.RestBlock;
import dev.rick.jjk.rest.RestPayload;
import dev.rick.jjk.sanctum.Stage;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * A pedestal in the Hush on this screen (docs/RESTS.md, {@code rest/Pulls}): what lies on it and how far out it is, the hands on it, and what
 * holding on is like: hearts going out, one's own heart louder and faster, the dark coming in from every side, the colours coming back into the
 * world the nearer one is to leaving it. Every mark shows a moment of what is remembered once it is out.
 */
public final class RestClient {
    /** How far from its middle one stands. */
    private static final double STAND = 0.86;
    private static final int STEP_UP = 7;
    /** One of the cubes that close in on the screen. */
    private static final int CUBE = 12;
    /** A mark: this long the others stand round it; then one looks at it, and how it sits now, till then. */
    static final int SEEN = 52;
    private static final int LOOKED = 88;
    private static final Identifier HEART = Identifier.withDefaultNamespace("hud/heart/full"), HALF = Identifier.withDefaultNamespace("hud/heart/half"),
            EMPTY = Identifier.withDefaultNamespace("hud/heart/container"), BLINK = Identifier.withDefaultNamespace("hud/heart/container_blinking");

    /** One of them. */
    private static final class Spot {
        final BlockPos at;
        Rest rest = Rest.FINGER;
        /** How many marks this player has on it; whether it is there; whether it is cold. */
        int marks;
        boolean gone = true, cold;
        /** Who has hold of it (0: nobody), for how long, with how much left, and how far that has got it out. */
        int who, age, pulls;
        float life = 1, lifeOld = 1, toLife = 1, lift, liftOld, toLift, warm, warmOld;
        /** How strongly what is in it burns: it never changes at once. */
        float burns, burnsOld;

        Spot(BlockPos at) {
            this.at = at;
        }

        RestLook look() {
            return RestLook.of(rest);
        }

        Vec3 top() {
            return new Vec3(at.getX() + 0.5, at.getY() + RestBlock.TOP - 0.08, at.getZ() + 0.5);
        }
    }

    private static final Map<BlockPos, Spot> SPOTS = new HashMap<>();
    private static final List<LivingEntity> GHOSTS = new ArrayList<>();
    private static final Random RND = new Random();
    /** What this player is pulling at, and since when they have been where they stand for it. */
    private static @Nullable Spot own;
    private static Vec3 from = Vec3.ZERO;
    private static boolean told;
    /** Ticks since it ended, how ({@link RestPayload}'s kinds), and which mark that made. */
    private static int over = -1, how, which;
    private static @Nullable Spot at;
    private static float beat, beatOld, next;
    private static float lastLife = 1;

    private RestClient() {}

    public static void clear() {
        SPOTS.clear();
        GHOSTS.clear();
        own = at = null;
        over = -1;
        beat = beatOld = next = 0;
    }

    /** Whether the screen is taken up with it. */
    public static boolean mine() {
        return own != null || over >= 0 && (how == RestPayload.DIED || how == RestPayload.OUT || how == RestPayload.MARKED && over < SEEN);
    }

    /** Whether {@code id} is pulling at something: how they stand is no pose left over from a move. */
    public static boolean pulling(int id) {
        for (Spot s : SPOTS.values()) if (s.who == id) return true;
        return false;
    }

    // ---------------------------------------------------------------- what the server says

    public static void handle(RestPayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        Spot s = SPOTS.computeIfAbsent(p.at(), Spot::new);
        s.rest = Rest.values()[Math.clamp(p.rest(), 0, Rest.values().length - 1)];
        boolean me = p.who() == mc.player.getId();
        if (p.kind() == RestPayload.LIES) {
            s.gone = p.n() >= RestPayload.GONE;
            s.cold = !s.gone && p.n() >= RestPayload.COLD;
            s.marks = p.n() % 16;
            return;
        }
        if (p.kind() == RestPayload.PULL) {
            if (s.who != p.who()) {
                s.who = p.who();
                s.age = 0;
                s.pulls = p.n();
                s.life = s.lifeOld = 1;
                sound(s.top(), "real_cloth", 0.7f, 0.8f);
            }
            s.toLife = p.life();
            s.toLift = p.lift();
            if (me && own == null) begin(mc, s);
            return;
        }
        // It is over.
        s.who = 0;
        if (me) end(mc, s, p);
        burst(s, p, me);
    }

    private static void begin(Minecraft mc, Spot s) {
        own = at = s;
        over = -1;
        told = false;
        from = mc.player.position();
        next = 0;
        lastLife = 1;
        ghosts(mc.level, -1, s);
        sound(s.top(), "real_drone", 0.55f, 0.55f);
    }

    private static void end(Minecraft mc, Spot s, RestPayload p) {
        own = null;
        at = s;
        over = 0;
        how = p.kind();
        which = p.n();
        HushLook.color(0);
        if (how == RestPayload.MARKED) {
            FreezeFrame.play(1.5f);
            HushLook.burst();
            ghosts(mc.level, which, s);
            s.marks = Math.min(Mark.ALL, which + 1);
            s.cold = true;
        } else if (how == RestPayload.OUT) FreezeFrame.play(2f);
    }

    private static void burst(Spot s, RestPayload p, boolean me) {
        Vec3 top = s.top();
        RestLook l = s.look();
        switch (p.kind()) {
            case RestPayload.MARKED -> {
                for (int i = 0; i < l.marks.length; i++) sound(top, l.marks[i], i == 0 ? 0.6f : 1.1f, 0.62f + 0.1f * i);
                if (me) ScreenEffects.shake(0.9f, 10);
                for (int i = 0; i < 46; i++) fling(l, top, 0.16, i % 3 == 0 ? l.hot : l.blood, 0.03f + 0.04f * RND.nextFloat());
                for (int i = 0; i < 16; i++) bits(l, top);
            }
            case RestPayload.DIED -> {
                sound(top, "real_thud", 1f, 0.5f);
                sound(top, "real_drone", 0.9f, 0.45f);
                for (int i = 0; i < 30; i++) fling(l, top, 0.10, l.ink, 0.05f);
            }
            case RestPayload.OUT -> {
                s.gone = true;
                for (int i = 0; i < l.comes.length; i++) sound(top, l.comes[i], i == 2 ? 0.6f : 1.05f, i == 2 ? 0.5f : 0.7f);
                if (me) ScreenEffects.shake(1.6f, 18);
                for (int i = 0; i < 90; i++) fling(l, top, 0.34, i % 4 == 0 ? l.flash : i % 2 == 0 ? l.hot : l.blood, 0.035f + 0.06f * RND.nextFloat());
                for (int i = 0; i < 34; i++) bits(l, top);
                for (int i = 0; i < 26; i++) Voxels.chip(top, new Vec3((RND.nextDouble() - 0.5) * 0.35, 0.12 + 0.28 * RND.nextDouble(), (RND.nextDouble() - 0.5) * 0.35), 0.05f + 0.06f * RND.nextFloat(), stone(s), 70);
            }
            default -> {
                if (s.age > 12) sound(top, "real_cloth", 0.9f, 0.7f);
                for (int i = 0; i < 8; i++) fling(l, top, 0.05, l.ink, 0.03f);
            }
        }
    }

    private static void fling(RestLook l, Vec3 at, double speed, int color, float size) {
        Vec3 v = new Vec3(RND.nextGaussian(), 0.5 + RND.nextGaussian() * 0.8, RND.nextGaussian()).normalize().scale(speed * (0.4 + RND.nextDouble()));
        Voxels.loose(at, v, size, color, l.ink, 12 + RND.nextInt(16), 0.008f, null);
    }

    /** Of what has come off it. */
    private static void bits(RestLook l, Vec3 at) {
        Voxels.chip(at.add((RND.nextDouble() - 0.5) * 0.3, 0, (RND.nextDouble() - 0.5) * 0.3), new Vec3((RND.nextDouble() - 0.5) * 0.24, 0.1 + 0.16 * RND.nextDouble(), (RND.nextDouble() - 0.5) * 0.24), 0.045f, l.bits, 90);
    }

    /** What its pedestal is made of. */
    private static int stone(Spot s) {
        return switch (s.rest) {
            case FINGER -> 0x58545A;
            case BLINDFOLD -> 0xDCDCE2;
            case RING -> 0x4C4A50;
            case TICKET -> 0x8E949E;
            case COMB -> 0x84463A;
            case SWORD -> 0x646A64;
        };
    }

    private static void sound(Vec3 at, String name, float volume, float pitch) {
        var level = Minecraft.getInstance().level;
        if (level != null) level.playLocalSound(at.x, at.y, at.z, ModSounds.get(name), SoundSource.PLAYERS, volume, pitch, false);
    }

    // ---------------------------------------------------------------- once a tick

    public static void tick(Minecraft mc) {
        if (SPOTS.isEmpty() && over < 0) return;
        ClientLevel level = mc.level;
        LocalPlayer me = mc.player;
        if (level == null || me == null) return;
        if (!HushLook.on()) {
            strike(level);
            clear();
            return;
        }
        for (Iterator<Spot> it = SPOTS.values().iterator(); it.hasNext();) {
            Spot s = it.next();
            if (s.at.distToCenterSqr(me.position()) > 90 * 90) {
                it.remove();
                continue;
            }
            s.lifeOld = s.life;
            s.liftOld = s.lift;
            s.warmOld = s.warm;
            s.burnsOld = s.burns;
            s.burns += ((s.cold && s.who == 0 ? 0.06f : 0.38f) + (s.who == 0 ? 0 : 0.15f + 0.47f * (1 - s.life)) - s.burns) * 0.08f;
            if (s.who != 0) {
                s.age++;
                s.life += (s.toLife - s.life) * 0.5f;
                s.lift += (s.toLift - s.lift) * 0.2f;
                s.warm = Math.min(1, s.warm + 0.03f);
                drawn(level, s);
            } else {
                s.lift *= 0.55f;
                s.warm = Math.max(0, s.warm - 0.05f);
            }
        }
        beatOld = beat;
        beat = Math.max(0, beat - 0.22f);
        if (own != null) pull(mc, me, own);
        else if (over >= 0) after(mc, level);
    }

    /** What it draws out of them, and in; of the colour of what is in it. */
    private static void drawn(ClientLevel level, Spot s) {
        Entity e = level.getEntity(s.who);
        if (e == null || s.age < 12) return;
        float gone = 1 - s.life;
        RestLook l = s.look();
        Vec3 top = s.top().add(0, 0.25, 0), chest = e.position().add(0, e.getBbHeight() * 0.62, 0);
        for (int i = 0, n = gone > 0.55f ? 2 : s.age % 2; i < n; i++) {
            Vec3 o = chest.add((RND.nextDouble() - 0.5) * 0.5, (RND.nextDouble() - 0.6) * 0.5, (RND.nextDouble() - 0.5) * 0.5), v = top.subtract(o).scale(0.05);
            Voxels.loose(o, v.add((RND.nextDouble() - 0.5) * 0.03, 0.02, (RND.nextDouble() - 0.5) * 0.03), 0.018f + 0.022f * RND.nextFloat(), RND.nextInt(3) == 0 ? l.hot : l.energy, l.ink, 13, 0, top);
        }
        if (s.age % 9 == 0) Voxels.chip(s.top(), new Vec3((RND.nextDouble() - 0.5) * 0.1, 0.05 + 0.05 * RND.nextDouble(), (RND.nextDouble() - 0.5) * 0.1), 0.03f, stone(s), 40);
        if (s.age % (gone > 0.6f ? 23 : 37) == 5) sound(top, l.strains, 0.3f + 0.5f * gone, 0.6f + 0.25f * RND.nextFloat());
        if (s.pulls >= Mark.ALL && s.age % 14 == 0) sound(top, l.gives, 0.25f + 0.6f * gone, 0.6f + 0.3f * gone);
    }

    private static void pull(Minecraft mc, LocalPlayer me, Spot s) {
        // One's own feet are put where one can stand to it; and it is what one looks at.
        Vec3 mid = new Vec3(s.at.getX() + 0.5, from.y, s.at.getZ() + 0.5), out = from.subtract(mid).multiply(1, 0, 1);
        out = out.lengthSqr() < 1e-4 ? new Vec3(0, 0, -1) : out.normalize();
        Vec3 stand = mid.add(out.scale(STAND)), go = stand.subtract(me.position());
        me.setDeltaMovement(0, me.getDeltaMovement().y, 0);
        if (s.age <= 40) me.move(MoverType.SELF, new Vec3(go.x, 0, go.z).scale(Math.min(1, s.age / (double) STEP_UP)));
        Vec3 d = s.top().add(0, 0.22, 0).subtract(me.getEyePosition());
        float yaw = (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG), pitch = (float) (-Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG);
        me.setYRot(me.getYRot() + Mth.wrapDegrees(yaw - me.getYRot()) * 0.3f);
        me.setXRot(me.getXRot() + (pitch - me.getXRot()) * 0.3f);
        boolean down = mc.options.keyUse.isDown() && mc.gui.screen() == null;
        if (!down && !told) ClientPlayNetworking.send(new RestPayload.Hold(false));
        else if (down && s.age % 5 == 0) ClientPlayNetworking.send(new RestPayload.Hold(true));
        told = !down;
        float gone = 1 - s.life;
        HushLook.color(gone * 1.15f);
        // One's own heart: the less there is left, the louder; and in the end, hardly a pause between one and the next.
        next--;
        if (next <= 0 && s.age > 8) {
            next = Mth.lerp(gone, 25, 7.5f);
            beat = 1;
            me.level().playLocalSound(me.getX(), me.getEyeY(), me.getZ(), ModSounds.get("real_heart"), SoundSource.PLAYERS, 0.45f + 1.5f * gone * gone + 0.3f * gone, 0.72f + 0.3f * gone, false);
            if (gone > 0.25f) ScreenEffects.shake(0.10f + 0.42f * gone * gone, 4);
        }
        if (s.age % 31 == 20 && gone > 0.3f) me.level().playLocalSound(me.getX(), me.getEyeY(), me.getZ(), ModSounds.get("real_breath"), SoundSource.PLAYERS, 0.3f + 0.5f * gone, 1.05f, false);
        lastLife = s.life;
    }

    private static void after(Minecraft mc, ClientLevel level) {
        int was = over++;
        if (how == RestPayload.MARKED) {
            // (They sound as they do in the scene; you, as whoever's story it is.)
            Scene.Line l = line(which);
            Rest r = at == null ? Rest.FINGER : at.rest;
            Scene.Voice voice = l.color() == Scene.YOU ? Scene.voiceOf(r.memory.gives) : RestLook.of(r).scene.voice(l.color());
            // (Up, at whoever is standing there; then down at what lies there, looser than it was.)
            LocalPlayer me = mc.player;
            Vec3 to = at == null ? new Vec3(0, -1, 1) : at.top().add(0, 0.22, 0).subtract(me.getEyePosition());
            float down = (float) (-Mth.atan2(to.y, to.horizontalDistance()) * Mth.RAD_TO_DEG);
            me.setXRot(me.getXRot() + ((over < SEEN ? 4 : down) - me.getXRot()) * (over < 3 || over == SEEN ? 1 : 0.2f));
            if (over < 3) me.xRotO = me.getXRot();
            if (Voices.line(level, voice, l, was - 4, over - 4) && over % 2 == 0) next = 0;
            if (over == SEEN) {
                ghosts(level, -1, at);
                sound(mc.player.position(), "real_latch", 1f, 0.6f);
            }
            if (over >= LOOKED) over = -1;
        } else if (how == RestPayload.OUT) {
            // (Black until the evening it remembers begins.)
            if (over > 30 && SanctumClient.mine() || over > 300) over = -1;
        } else if (over > (how == RestPayload.DIED ? 80 : 30)) over = -1;
    }

    private static void strike(@Nullable ClientLevel level) {
        for (LivingEntity g : GHOSTS) {
            if (level != null) level.removeEntity(g.getId(), Entity.RemovalReason.DISCARDED);
            ClientAnimations.forget(g.getId());
        }
        GHOSTS.clear();
    }

    /** Whoever was there, round it as they were then. {@code mark}: which moment of it; -1: nobody is there. */
    private static void ghosts(ClientLevel level, int mark, @Nullable Spot s) {
        strike(level);
        LocalPlayer me = Minecraft.getInstance().player;
        if (mark < 0 || s == null || me == null) return;
        Vec3 heart = new Vec3(s.at.getX() + 0.5, s.at.getY(), s.at.getZ() + 0.5), to = heart.subtract(me.position());
        Stage stage = new Stage(s.rest.memory, heart, (float) (Mth.atan2(-to.x, to.z) * Mth.RAD_TO_DEG));
        if (s.rest != Rest.FINGER) {
            List<RestLook.Who> all = s.look().moments.get(Math.min(mark, Mark.ALL - 1)).who();
            for (int i = 0; i < all.size(); i++) {
                RestLook.Who w = all.get(i);
                LivingEntity g = w.look().isEmpty() ? SanctumClient.self(level, me, -7460 - i, stage.at(w.x(), 0, w.z()), stage.yaw() + w.yaw())
                        : SanctumClient.ghost(level, new Scene.Person(w.look(), w.slim(), t -> Vec3.ZERO, t -> 0f, List.of(), t -> ItemStack.EMPTY), -7460 - i, stage.at(w.x(), 0, w.z()), stage.yaw() + w.yaw());
                if (g == null) continue;
                if (w.holds() != null) g.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, w.holds().get());
                GHOSTS.add(g);
                ClientAnimations.play(g.getId(), w.does(), 1, level.getGameTime());
            }
            return;
        }
        // (The three it was first unwrapped in front of.)
        String[] does = switch (mark) {
            case 0 -> new String[] {"stu_lean", "stu_laugh", "stu_fold"};
            case 1 -> new String[] {"stu_mouth", "stu_recoil", "stu_recoil"};
            default -> new String[] {"stu_uneasy", "stu_uneasy", "stu_uneasy_b"};
        };
        List<Scene.Person> people = OldCollectionScene.IT.people();
        for (int i = 0; i < people.size(); i++) {
            Scene.Person who = people.get(i);
            LivingEntity g = SanctumClient.ghost(level, who, -7460 - i, stage.at(who.at().apply(0f)), stage.yaw() + who.yaw().apply(0f));
            if (g == null) continue;
            GHOSTS.add(g);
            ClientAnimations.play(g.getId(), does[i], 1, level.getGameTime());
        }
    }

    private static Scene.Line line(int mark) {
        return RestLook.of(at == null ? Rest.FINGER : at.rest).moments.get(Math.clamp(mark, 0, Mark.ALL - 1)).line();
    }

    // ---------------------------------------------------------------- what is drawn

    /** Where the hands have it, {@code partial} of the way through this tick. */
    private static Vec3 held(Spot s, float partial) {
        float out = Mth.lerp(partial, s.liftOld, s.lift);
        return s.top().add(0, (s.who != 0 ? s.pulls : s.marks) * (s.rest == Rest.SWORD ? 0.012 : 0.035) + 0.13 + out * s.look().rises, 0);
    }

    public static void render(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Quaternionf camRot, float partial) {
        ClientLevel level = Minecraft.getInstance().level;
        if (SPOTS.isEmpty() || level == null) return;
        for (Spot s : SPOTS.values()) {
            if (!(level.getBlockState(s.at).getBlock() instanceof RestBlock)) continue;
            int marks = s.who != 0 ? s.pulls : s.marks;
            RestLook l = s.look();
            Stage st = new Stage(s.rest.memory, Vec3.ZERO, 0);
            // What has come off it lies round its foot.
            for (int i = 0; i < Math.min(marks, Mark.ALL); i++) {
                double a = 2.2 + i * 2.35;
                ScenePieces.item(c, ps, cam, level, st, l.shed(s.rest, i), new Vec3(s.at.getX() + 0.5 + 0.92 * Math.cos(a), s.at.getY() + 0.03, s.at.getZ() + 0.5 + 0.92 * Math.sin(a)),
                        new Quaternionf().rotationY(i * 1.9f), 0.5f);
            }
            if (s.gone && s.who == 0) continue;
            float t = level.getGameTime() % 24000 + partial, warm = Mth.lerp(partial, s.warmOld, s.warm), gone = s.who == 0 ? 0 : 1 - Mth.lerp(partial, s.lifeOld, s.life);
            float shake = warm * (0.4f + gone);
            Vec3 still = held(s, partial), at = still.add(0.006 * shake * Mth.sin(t * 5.1f), 0, 0.006 * shake * Mth.cos(t * 6.3f));
            boolean bare = marks >= Mark.ALL, finger = s.rest == Rest.FINGER;
            Quaternionf turn = new Quaternionf().rotationY(bare || !finger ? (float) Math.PI : 0.5f).rotateZ((finger ? 0.06f : 0) + 0.03f * shake * Mth.sin(t * 3.7f));
            if (finger && !bare) turn.rotateX((float) Math.PI / 2);
            // (The others stand on their own foot; what goes round one that isn't there never comes to rest.)
            if (s.rest == Rest.BLINDFOLD) turn.rotateY(0.25f * Mth.sin(t * 0.021f));
            double up = finger ? bare ? 0.10 : 0 : l.size / 2 - 0.13 - l.sunk + (s.rest == Rest.BLINDFOLD ? 0.02 * Mth.sin(t * 0.05f) : 0);
            // (The Hush takes the colour neither of it nor of what is in it: seen from afar, that is where to go.)
            boolean hush = HushLook.on();
            ScenePieces.item(c, ps, cam, level, st, l.at(s.rest, marks), at.add(0, up, 0), turn, finger ? bare ? 0.72f : 0.6f : l.size, hush ? HushLook.mark(at) : 0);
            // What is in it, burning round it: hardly to be seen as it lies there, and more of it the more it has had of somebody. (It doesn't shake with it.)
            boolean cold = s.cold && s.who == 0;
            Vec3 mid = still.add(0, up - l.about[2], 0);
            ps.pushPose();
            ps.translate(mid.x - cam.x, mid.y - cam.y, mid.z - cam.z);
            dev.rick.jjk.client.render.Veil.draw(c, ps, l.energy, l.about[0], l.about[1], l.about[3], Mth.lerp(partial, s.burnsOld, s.burns), t, hush ? HushLook.energy(mid, s.rest.ordinal()) : 0);
            ps.popPose();
            // A light in the cleft under it, as a coal has; out, while it is cold.
            float glow = cold ? 0 : 0.16f + 0.05f * Mth.sin(t * 0.09f) + 0.5f * warm * (0.35f + gone);
            if (glow <= 0) continue;
            Vec3 g = s.top();
            ps.pushPose();
            ps.translate(g.x - cam.x, g.y - cam.y, g.z - cam.z);
            dev.rick.jjk.client.render.Glow.halo(c, ps, camRot, 0.20f + 0.16f * warm + 0.1f * gone, l.halo[0], l.halo[1], l.halo[2], Math.min(0.8f, glow));
            ps.popPose();
        }
    }

    // ---------------------------------------------------------------- one's own hands

    public static boolean reaching() {
        return own != null || over >= 0 && (how == RestPayload.OUT);
    }

    /** As the renderer of the hands sees {@code w}: that looks ahead through a narrower glass than the world is seen through. */
    private static Vector3f seen(Vec3 w) {
        Minecraft mc = Minecraft.getInstance();
        Camera cam = mc.gameRenderer.mainCamera();
        Vec3 d = w.subtract(cam.position());
        Vector3f v = new Vector3f((float) d.x, (float) d.y, (float) d.z);
        float k = (float) (Math.tan(Math.toRadians(cam.getFov() / 2)) / Math.tan(Math.toRadians(35)));
        return new Vector3f(-v.dot(cam.leftVector()) / k, v.dot(cam.upVector()) / k, -v.dot(cam.forwardVector()));
    }

    public static void hands(PoseStack ps, SubmitNodeCollector c, AvatarRenderState s, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (s.isInvisible || mc.player == null || mc.level == null) return;
        AvatarRenderer<?> renderer = (AvatarRenderer<?>) mc.getEntityRenderDispatcher().getRenderer(s);
        Identifier skin = s.skin.body().texturePath();
        float t = mc.level.getGameTime() % 24000 + partial;
        if (own == null && how == RestPayload.OUT) {
            // There it is.
            float up = smooth((over + partial) / 5);
            Vector3f hand = new Vector3f(0.10f, -0.50f, -0.55f).lerp(new Vector3f(0.16f + 0.003f * Mth.sin(t * 1.7f), -0.10f, -0.78f), up);
            GojoGrabClient.arm(ps, c, s.lightCoords, renderer, skin, s, true, hand, new Vector3f(0.5f, -1.15f, -0.25f));
            Rest r = at == null ? Rest.FINGER : at.rest;
            RestLook l = RestLook.of(r);
            var it = new net.minecraft.client.renderer.item.ItemStackRenderState();
            mc.getItemModelResolver().updateForTopItem(it, l.at(r, Mark.ALL), net.minecraft.world.item.ItemDisplayContext.NONE, mc.level, null, 0);
            ps.pushPose();
            ps.translate(hand.x - 0.03f, hand.y + l.above, hand.z - 0.02f);
            ps.rotate(new Quaternionf().rotationY(2.6f).rotateZ(l.over ? 3.3f : 0.2f));
            ps.scale(0.5f, 0.5f, 0.5f);
            it.submit(ps, c, s.lightCoords, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, 0);
            ps.popPose();
            return;
        }
        if (own == null) return;
        Spot o = own;
        float age = o.age + partial, gone = 1 - Mth.lerp(partial, o.lifeOld, o.life), tremble = o.age < 12 ? 0.002f : 0.004f + 0.011f * gone;
        // (Round the foot of it: what they pull at is to be seen.)
        Vector3f at = seen(held(o, partial).add(0, -0.13 + o.look().grip, 0));
        // (Never further off than an arm is long.)
        if (at.length() > 1.15f) at.normalize(1.15f);
        float r = smooth(age / 9), l = smooth((age - 12) / 6);
        Vector3f right = new Vector3f(0.45f, -1.05f, -0.2f).lerp(new Vector3f(at).add(0.085f + tremble * Mth.sin(t * 4.3f), 0.02f + tremble * Mth.sin(t * 5.7f + 1), 0), r);
        GojoGrabClient.arm(ps, c, s.lightCoords, renderer, skin, s, true, right, new Vector3f(0.62f, -1.15f, 0.05f));
        if (l <= 0) return;
        Vector3f left = new Vector3f(-0.5f, -1.05f, -0.2f).lerp(new Vector3f(at).add(-0.095f + tremble * Mth.sin(t * 4.9f + 2), -0.055f + tremble * Mth.sin(t * 5.2f), 0.03f), l);
        GojoGrabClient.arm(ps, c, s.lightCoords, renderer, skin, s, false, left, new Vector3f(-0.62f, -1.15f, 0.05f));
    }

    private static float smooth(float x) {
        x = Mth.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }

    // ---------------------------------------------------------------- over it

    public static void hud(GuiGraphicsExtractor g, float partial) {
        Minecraft mc = Minecraft.getInstance();
        int w = g.guiWidth(), h = g.guiHeight();
        float pulse = Mth.lerp(partial, beatOld, beat);
        RestLook look = RestLook.of(at == null ? Rest.FINGER : at.rest);
        if (own != null) {
            float life = Mth.lerp(partial, own.lifeOld, own.life), gone = 1 - life;
            dark(look, g, w, h, Mth.clamp((own.age + partial - 6) / 20, 0, 1) * Mth.clamp(0.35f + gone * 1.1f, 0, 1), 2.5f - 1.95f * (float) Math.pow(gone, 0.75));
            hearts(g, life, w, h, own.age + partial, pulse, 1);
            return;
        }
        if (over < 0) return;
        float t = over + partial;
        if (how == RestPayload.DIED) {
            dark(look, g, w, h, 1, Math.max(0.02f, 0.5f - t * 0.12f));
            // (There they are still, and nothing in any of them.)
            hearts(g, 0, w, h, 100 + t, 0, Mth.clamp((34 - t) / 12, 0, 1));
            return;
        }
        if (how == RestPayload.OUT) {
            g.fill(0, 0, w, h, SanctumHud.tint(0.85f * (1 - t / 14), look.flash));
            g.fill(0, 0, w, h, SanctumHud.tint(Mth.clamp((t - 24) / 6, 0, 1), 0));
            return;
        }
        if (how != RestPayload.MARKED) {
            dark(look, g, w, h, 1 - t / 18, 0.6f + 2f * smooth(t / 18) + 2 * (lastLife));
            return;
        }
        if (t < SEEN) {
            // (That evening's own light; the shutter at either end of it.)
            g.fill(0, 0, w, h, SanctumHud.tint(0.13f, look.evening));
            dark(look, g, w, h, 0.9f, 1.25f);
            g.fill(0, 0, w, h, SanctumHud.tint(t < 2 ? 0.9f : t > SEEN - 4 ? 1f : 0.5f * (1 - (t - 2) / 5), t > SEEN - 4 ? 0x000000 : 0xFFF2DC));
            Scene.Line l = line(which);
            Font font = mc.font;
            float in = t - 4;
            if (in >= l.from() && in < l.to()) SanctumHud.line(g, font, l, in, w, h - Math.round(h * 0.1f) - 18);
        } else dark(look, g, w, h, 1, 0.1f + 3f * smooth((t - SEEN) / 30));
    }

    /**
     * One's hearts, going, and the one thing nothing ever closes over: out of where they always are, to three times the size, low in the middle
     * of everything. Each time a half goes its heart flares and jumps; the one that is going next throbs; with two left all of them shake.
     */
    private static void hearts(GuiGraphicsExtractor g, float life, int w, int h, float age, float pulse, float alpha) {
        if (alpha <= 0.01f) return;
        int halves = Mth.ceil(life * 20), tint = SanctumHud.tint(alpha, 0xFFFFFF);
        if (halves > hadHalves || age < 1) lostAt = -99;
        else if (halves < hadHalves) lostAt = age;
        hadHalves = halves;
        float in = smooth(age / 9), most = w < 300 ? 1.5f : w < 400 ? 2 : 3, size = Mth.lerp(in, 1, Math.min(most, (w - 24) / 82f));
        float mid = Mth.lerp(in, w / 2f - 50.5f, w / 2f), y0 = Mth.lerp(in, h - 34.5f, h * 0.80f), since = age - lostAt;
        for (int i = 9; i >= 0; i--) {
            boolean going = halves > 0 && i == (halves - 1) / 2, went = i == halves / 2 && since < 7;
            float s = size * (1 + (going ? 0.16f * pulse : 0.04f * pulse) + (went ? 0.34f * (1 - since / 7) : 0)), shake = (life < 0.21f ? 1.3f : life < 0.5f ? 0.5f : 0) * in;
            float x = mid + (i - 4.5f) * 8 * size + shake * Mth.sin(age * 2.9f + i * 2.1f), y = y0 + shake * Mth.sin(age * 3.7f + i * 1.3f);
            g.pose().pushMatrix();
            g.pose().translate(x, y);
            g.pose().scale(s, s);
            g.pose().translate(-4.5f, -4.5f);
            g.blitSprite(RenderPipelines.GUI_TEXTURED, went && since % 3 < 1.6f || halves == 0 && age % 8 < 2 ? BLINK : EMPTY, 0, 0, 9, 9, tint);
            if (i * 2 + 1 <= halves) g.blitSprite(RenderPipelines.GUI_TEXTURED, i * 2 + 1 == halves ? HALF : HEART, 0, 0, 9, 9, tint);
            g.pose().popMatrix();
        }
    }

    private static int hadHalves;
    private static float lostAt = -99;

    /**
     * What closes in, whichever of them it is: cubes, in from every side, {@code open} of the screen still to be seen. Where they have only just
     * come they have the colour of what is in the thing, brighter with every beat of one's heart; behind that they are black.
     */
    private static void dark(RestLook l, GuiGraphicsExtractor g, int w, int h, float alpha, float open) {
        if (alpha <= 0.01f) return;
        int nx = Mth.ceil(w / 2f / CUBE), ny = Mth.ceil(h / 2f / CUBE), black = SanctumHud.tint(alpha, 0x050407);
        float pulse = Mth.lerp(Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false), beatOld, beat), shut = 0.4f * Mth.clamp(1 - open / 0.35f, 0, 1), front = 0.62f * open - shut;
        for (int j = -ny; j < ny; j++) {
            int y = h / 2 + j * CUBE, run = Integer.MIN_VALUE;
            for (int i = -nx; i <= nx; i++) {
                int x = w / 2 + i * CUBE;
                float u = (i + 0.5f) / (w / 2f / CUBE), v = (j + 0.5f) / (h / 2f / CUBE), in = i == nx ? -1 : (Mth.sqrt(u * u + v * v) + 0.26f * (Cubes.hash(i + 200, j + 300) - 0.5f) - front) / 0.16f;
                // (All of one piece, a few rows in.)
                if (in >= 3) {
                    if (run == Integer.MIN_VALUE) run = x;
                    continue;
                }
                if (run != Integer.MIN_VALUE) g.fill(run, y, x, y + CUBE, black);
                run = Integer.MIN_VALUE;
                if (in <= 0.03f) continue;
                float deep = Mth.clamp((in - 0.6f) / 2.4f, 0, 1), fresh = (1 - deep) * (1 - deep);
                int s = Math.max(1, Math.round(CUBE * smooth(in))), x0 = x + (CUBE - s) / 2, y0 = y + (CUBE - s) / 2, edge = s >= 6 ? 1 : 0;
                int side = Voxels.mix(0x050407, l.energy, fresh * (0.30f + 0.22f * pulse) + 0.03f * (1 - deep));
                float a = alpha * (0.55f + 0.45f * smooth(in * 0.8f));
                g.fill(x0, y0, x0 + s, y0 + s, SanctumHud.tint(a, side));
                if (edge == 0) continue;
                g.fill(x0, y0, x0 + s, y0 + 1, SanctumHud.tint(a, Voxels.mix(side, l.energy, 0.45f * fresh + 0.05f * (1 - deep))));
                g.fill(x0, y0 + 1, x0 + 1, y0 + s - 1, SanctumHud.tint(a, Voxels.mix(side, l.energy, 0.20f * fresh + 0.03f * (1 - deep))));
                g.fill(x0, y0 + s - 1, x0 + s, y0 + s, SanctumHud.tint(a, Voxels.mix(side, 0, 0.55f)));
                g.fill(x0 + s - 1, y0 + 1, x0 + s, y0 + s - 1, SanctumHud.tint(a, Voxels.mix(side, 0, 0.35f)));
            }
        }
    }
}
