package dev.rick.jjk.client.sanctum;

import dev.rick.jjk.client.anim.PoseKeys;
import dev.rick.jjk.client.render.BladeTrail;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.serialization.JsonOps;
import dev.rick.jjk.client.anim.ClientAnimations;
import dev.rick.jjk.sanctum.SanctumPayload;
import dev.rick.jjk.sanctum.Stage;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A sanctum's scene on this screen (docs/SANCTUMS_PROMPT.md): who is in it and where, the hour and the weather, and the
 * blocks that stand differently while it lasts. All of it is this client's own; when it ends everything is as it was. The
 * others near only see the hero.
 */
public final class SanctumClient {
    /** One of the scene's own people. Only this client has them. */
    private static final class Actor {
        final LivingEntity body;
        final Scene.Person who;
        int cue;

        Actor(LivingEntity body, Scene.Person who) {
            this.body = body;
            this.who = who;
        }

        Vec3 at(Stage s, float t) {
            return s.at(who.at().apply(t));
        }

        float yaw(Stage s, float t) {
            return s.yaw() + who.yaw().apply(t);
        }
    }

    /** The scenes going on near, by hero. */
    private static final Map<Integer, SanctumPayload> SCENES = new HashMap<>();
    private static final Map<Integer, Actor> ACTORS = new HashMap<>();
    /** What really stands where the scene has something else. */
    private static final Map<BlockPos, BlockState> REAL = new LinkedHashMap<>();
    private static int last = -1;
    private static float rain = -1;

    private SanctumClient() {}

    // ---------------------------------------------------------------- what is going on

    public static void handle(SanctumPayload p) {
        Minecraft mc = Minecraft.getInstance();
        boolean me = mc.player != null && p.hero() == mc.player.getId();
        if (me) strike(mc.level);
        if (p.stage() == null) SCENES.remove(p.hero());
        else {
            SCENES.put(p.hero(), p);
            if (me) {
                SanctumCamera.begin(p.stage());
                cast(mc.level);
            }
        }
    }

    /** Leaving the world: nothing to put back. */
    /** The game's files have been read again. */
    public static void reread() {
        SceneMesh.clear();
    }

    public static void clear() {
        dev.rick.jjk.hush.Hush.sea = false;
        SCENES.clear();
        ACTORS.clear();
        REAL.clear();
        dev.rick.jjk.client.render.BodySmear.clear();
        last = -1;
        rain = -1;
    }

    @Nullable
    static SanctumPayload own() {
        var p = Minecraft.getInstance().player;
        return p == null || SCENES.isEmpty() ? null : SCENES.get(p.getId());
    }

    public static boolean mine() {
        return own() != null;
    }

    @Nullable
    static Stage stage() {
        SanctumPayload p = own();
        return p == null ? null : p.stage();
    }

    private static float t(SanctumPayload p, float partial) {
        return Math.max(0, Minecraft.getInstance().level.getGameTime() - p.start() + partial);
    }

    /** Ticks into this player's own scene. */
    static float t(float partial) {
        SanctumPayload p = own();
        return p == null ? 0 : t(p, partial);
    }

    static float now() {
        return t(Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));
    }

    /** Whether {@code id} is in one (their poses are the scene's). */
    public static boolean cast(int id) {
        return !SCENES.isEmpty() && (SCENES.containsKey(id) || ACTORS.containsKey(id));
    }

    /** Whether that is some beast of the world's that has nothing to do with the scene one is in. */
    public static boolean stray(net.minecraft.world.entity.Entity e) {
        return mine() && !cast(e.getId()) && net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getNamespace().equals("minecraft");
    }

    /** What the hero has in their hand. */
    public static ItemStack holding(int id, float partial) {
        SanctumPayload p = SCENES.get(id);
        return p == null ? ItemStack.EMPTY : Scene.of(p.stage().sanctum()).holding(t(p, partial));
    }

    /** All of a kit's gear that is drawn on a body: in a scene, what the scene says and nothing else. */
    private static final int GEAR = PoseKeys.BLINDFOLD | PoseKeys.AWAKENED | PoseKeys.SUKUNA | PoseKeys.CURSED_PARTNERS | PoseKeys.KATANA | PoseKeys.STEEL_ARM
            | PoseKeys.NEW_SHADOW | PoseKeys.SCABBARD_OUT | PoseKeys.BLADE_HIDDEN | PoseKeys.SHEATHED_POSE | PoseKeys.BLADE_BARE | PoseKeys.SHEATH_HAND | 255 << PoseKeys.SLIDE_SHIFT;

    /** What the one in a scene wears and carries: the scene says, not their kit. */
    public static int worn(int id, int visual, float partial) {
        SanctumPayload p = SCENES.isEmpty() ? null : SCENES.get(id);
        Actor a = ACTORS.isEmpty() ? null : ACTORS.get(id);
        if (a != null && mine()) return visual & ~GEAR | scene().gear(a.who.look(), t(partial));
        if (p == null) return visual;
        int has = Scene.of(p.stage().sanctum()).worn(t(p, partial));
        if ((has & PoseKeys.NEW_SHADOW) != 0) {
            // (Where the sword is just now is told by the clip, as in a fight.)
            if (BladeTrail.bladeHidden(id)) has |= PoseKeys.BLADE_HIDDEN;
            if (BladeTrail.sheathedPose(id)) has |= PoseKeys.SHEATHED_POSE | Math.round(255 * Mth.clamp(BladeTrail.slide(id), 0f, 1f)) << PoseKeys.SLIDE_SHIFT;
            else if (BladeTrail.bladeBare(id)) has |= PoseKeys.BLADE_BARE;
        }
        return visual & ~GEAR | has;
    }

    /** How much of a pompadour somebody has: the one they were given and have to keep, or as far as the scene that gives it has got. */
    public static float hair(LivingEntity e, float partial) {
        SanctumPayload p = SCENES.isEmpty() ? null : SCENES.get(e.getId());
        float in = p == null ? -1 : Scene.of(p.stage().sanctum()).hair(t(p, partial));
        return in >= 0 ? in : e.getAttachedOrElse(dev.rick.jjk.registry.ModAttachments.POMPADOUR, false) ? 1 : dev.rick.jjk.client.fx.BackfireFx.grown(e.getId(), partial);
    }

    /** Whether they have a sword of the New Shadow Style: theirs, or the scene's. */
    public static boolean sword(LivingEntity e) {
        SanctumPayload p = SCENES.isEmpty() ? null : SCENES.get(e.getId());
        return p == null ? dev.rick.jjk.core.combat.Combat.has(e, dev.rick.jjk.core.combat.CombatStatus.NEW_SHADOW) : (Scene.of(p.stage().sanctum()).worn(t(p, 0)) & PoseKeys.NEW_SHADOW) != 0;
    }

    /** How far Sukuna's marks are over them, in a scene; -1: in none. */
    public static float possessed(int id, float partial) {
        SanctumPayload p = SCENES.isEmpty() ? null : SCENES.get(id);
        return p == null ? -1 : Scene.of(p.stage().sanctum()).possessed(t(p, partial));
    }

    /** How far down their blindfold is; -1 if they are in no scene. */
    public static float off(int id, float partial) {
        SanctumPayload p = SCENES.isEmpty() ? null : SCENES.get(id);
        return p == null ? -1 : Scene.of(p.stage().sanctum()).off(t(p, partial));
    }

    public static dev.rick.jjk.client.render.LessonLayer.@Nullable Marks marks(int id) {
        SanctumPayload p = SCENES.isEmpty() ? null : SCENES.get(id);
        return p == null ? null : Scene.of(p.stage().sanctum()).marks(t(p, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false)));
    }

    public static boolean skip() {
        if (!mine()) return false;
        ClientPlayNetworking.send(new SanctumPayload.Skip());
        return true;
    }

    /** The sky the scene has of its own just now, {@code k} of it. */
    public static dev.rick.jjk.hush.Hush.@org.jspecify.annotations.Nullable Sky sky(float k) {
        var s = mine() ? scene().sky(t(0)) : null;
        return s == null ? null : new dev.rick.jjk.hush.Hush.Sky(rgb(s.low()), rgb(s.high()), rgb(s.light()), s.strength(), k);
    }

    private static org.joml.Vector3f rgb(int c) {
        return new org.joml.Vector3f((c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f);
    }

    /** The hour the scene is at, or -1 for the world's own. */
    public static long hour() {
        if (SCENES.isEmpty()) return -1;
        Stage s = stage();
        return s == null ? -1 : Scene.of(s.sanctum()).hour(t(0));
    }

    @Nullable
    static Scene scene() {
        Stage s = stage();
        return s == null ? null : Scene.of(s.sanctum());
    }

    // ---------------------------------------------------------------- the people

    private static void cast(ClientLevel level) {
        Stage s = stage();
        List<Scene.Person> people = scene().people();
        for (int i = 0; i < people.size(); i++) {
            Scene.Person who = people.get(i);
            boolean animal = who.look().indexOf(':') >= 0;
            var kind = animal ? BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse(who.look())) : EntityTypes.MANNEQUIN;
            if (!(kind.create(level, EntitySpawnReason.EVENT) instanceof LivingEntity body)) continue;
            if (!animal) dress(body, who);
            body.setId(-7420 - i);
            body.setNoGravity(true);
            body.noPhysics = true;
            Actor a = new Actor(body, who);
            body.snapTo(a.at(s, 0), a.yaw(s, 0), 0);
            level.addEntity(body);
            ACTORS.put(body.getId(), a);
        }
    }

    private static void dress(LivingEntity body, Scene.Person who) {
        var look = JsonParser.parseString("{\"texture\":\"jjk:entity/sanctum/" + who.look() + "\",\"model\":\"" + (who.slim() ? "slim" : "wide") + "\"}");
        ResolvableProfile.CODEC.parse(JsonOps.INSTANCE, look).ifSuccess(p -> body.setComponent(DataComponents.PROFILE, p));
    }

    /** One of a scene's people by themselves, standing still somewhere (the caller takes them away again). */
    @Nullable
    static LivingEntity ghost(ClientLevel level, Scene.Person who, int id, Vec3 at, float yaw) {
        if (!(EntityTypes.MANNEQUIN.create(level, EntitySpawnReason.EVENT) instanceof LivingEntity body)) return null;
        dress(body, who);
        return stands(level, body, id, at, yaw);
    }

    /** Oneself, seen from outside. */
    @Nullable
    static LivingEntity self(ClientLevel level, net.minecraft.client.player.LocalPlayer me, int id, Vec3 at, float yaw) {
        if (!(EntityTypes.MANNEQUIN.create(level, EntitySpawnReason.EVENT) instanceof LivingEntity body)) return null;
        body.setComponent(DataComponents.PROFILE, ResolvableProfile.createResolved(me.getGameProfile()));
        return stands(level, body, id, at, yaw);
    }

    private static LivingEntity stands(ClientLevel level, LivingEntity body, int id, Vec3 at, float yaw) {
        body.setId(id);
        body.setNoGravity(true);
        body.noPhysics = true;
        body.snapTo(at.x, at.y, at.z, yaw, 0);
        body.setYBodyRot(yaw);
        body.setYHeadRot(yaw);
        body.setOldPosAndRot();
        level.addEntity(body);
        return body;
    }

    /** Takes the set down: the people go, and every block is what it really is. */
    private static void strike(@Nullable ClientLevel level) {
        if (scene() != null) scene().over();
        if (level != null) {
            for (int id : ACTORS.keySet()) {
                level.removeEntity(id, Entity.RemovalReason.DISCARDED);
                ClientAnimations.forget(id);
            }
            for (var e : REAL.entrySet()) level.setBlock(e.getKey(), e.getValue(), 2 | 16, 0);
            if (rain >= 0) level.setRainLevel(rain);
        }
        ACTORS.clear();
        REAL.clear();
        dev.rick.jjk.client.render.BodySmear.clear();
        last = -1;
        rain = -1;
    }

    /** Puts {@code state} at one of the place's own blocks, on this screen only; null: what is really there. */
    static void set(ClientLevel level, Stage s, int x, int y, int z, @Nullable BlockState state) {
        BlockPos p = BlockPos.containing(s.at(x, y + 0.5, z));
        BlockState here = level.getBlockState(p);
        if (state == null) {
            state = REAL.remove(p);
            if (state == null) return;
        } else REAL.putIfAbsent(p, here);
        if (here != state) level.setBlock(p, state, 2 | 16, 0);
    }

    /** What stands there on this screen just now. */
    static BlockState now(ClientLevel level, Stage s, int x, int y, int z) {
        return level.getBlockState(BlockPos.containing(s.at(x, y + 0.5, z)));
    }

    /** One of the scene's own people, as they are in the world here ({@code i}: which, in the order they are listed). */
    @Nullable
    static LivingEntity actor(int i) {
        Actor a = ACTORS.get(-7420 - i);
        return a == null ? null : a.body;
    }

    /** What is really at one of the place's own blocks, whatever the scene has there. */
    static BlockState there(ClientLevel level, Stage s, int x, int y, int z) {
        BlockPos p = BlockPos.containing(s.at(x, y + 0.5, z));
        return REAL.getOrDefault(p, level.getBlockState(p));
    }

    // ---------------------------------------------------------------- where they are drawn

    /** Puts a body of a scene where the script has it at this instant. */
    public static boolean extract(LivingEntity e, EntityRenderState state, float partial) {
        if (SCENES.isEmpty()) return false;
        SanctumPayload p = SCENES.get(e.getId());
        Actor a = ACTORS.get(e.getId());
        Vec3 at;
        float yaw;
        if (p != null) {
            at = p.stage().hero(t(p, partial));
            yaw = p.stage().heroYaw(t(p, partial));
            Scene scene = Scene.of(p.stage().sanctum());
            float arm = scene.arm(t(p, partial));
            var hurt = scene.wounds(t(p, partial));
            if (arm >= 0 || hurt != null) state.setData(dev.rick.jjk.client.firstdeath.Bodies.ARM, new dev.rick.jjk.client.firstdeath.Bodies.Arm(Math.max(0, arm), p.stage().at(scene.torn()).subtract(p.stage().at(Vec3.ZERO)), hurt));
        } else if (a != null && mine()) {
            at = a.at(stage(), t(partial));
            yaw = a.yaw(stage(), t(partial));
        } else return false;
        state.x = at.x;
        state.y = at.y;
        state.z = at.z;
        state.nameTag = null;
        state.scoreText = null;
        if (state instanceof LivingEntityRenderState l) {
            l.bodyRot = yaw;
            l.yRot = 0;
            l.xRot = 0;
            l.walkAnimationSpeed = 0;
        }
        return true;
    }

    public static void render(SubmitNodeCollector c, PoseStack ps, Vec3 cam, float partial) {
        Stage s = stage();
        if (s != null) scene().render(c, ps, cam, Minecraft.getInstance().level, s, t(partial));
    }

    // ---------------------------------------------------------------- every tick

    public static void tick(Minecraft mc) {
        if (SCENES.isEmpty() || mc.level == null) return;
        long now = mc.level.getGameTime();
        // (No end was ever told: let go by itself.)
        for (SanctumPayload p : new ArrayList<>(SCENES.values())) {
            if (now - p.start() > p.stage().sanctum().length + 60) handle(new SanctumPayload(p.hero(), now, null));
        }
        Stage s = stage();
        if (s == null || mc.player == null) return;
        int t = (int) t(0);
        if (rain < 0) rain = mc.level.getRainLevel(1);
        mc.level.setRainLevel(scene().rain(t));
        mc.player.setPos(s.hero(t));
        mc.player.setYBodyRot(s.heroYaw(t));
        for (Actor a : ACTORS.values()) {
            a.body.setPos(a.at(s, t));
            a.body.setOldPosAndRot();
            while (a.cue < a.who.cues().size() && a.who.cues().get(a.cue).at() <= t) {
                ClientAnimations.play(a.body.getId(), a.who.cues().get(a.cue++).clip(), 1, now);
            }
            a.body.setItemSlot(EquipmentSlot.MAINHAND, a.who.holds().apply((float) t));
        }
        if (t != last) {
            scene().tick(mc.level, s, last, t);
            Voices.tick(mc.level, scene(), last, t);
        }
        last = t;
    }
}
