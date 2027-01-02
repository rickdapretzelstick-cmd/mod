package dev.rick.jjk.sanctum;

import dev.rick.jjk.JJK;
import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.anim.Anim;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.firstdeath.FirstDeath;
import dev.rick.jjk.firstdeath.Keepsakes;
import dev.rick.jjk.hush.Hush;
import dev.rick.jjk.hush.HushPlaces;
import dev.rick.jjk.util.Motion;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Walking into a sanctum (docs/SANCTUMS_PROMPT.md). Somebody who is nobody yet gets its scene: for a minute they are where
 * the script says ({@link Stage}), nothing reaches them, and it ends with the item the place was keeping in their hand. Using
 * it makes them that fighter ({@link Keepsakes}). The place itself never changes: all that moves is drawn on their screen.
 */
public final class Sanctums {
    static final double TELL = 96;
    /** What the template's marker is known by. */
    public static final String TAG = "jjk_sanctum";

    private static final Map<UUID, Play> PLAYS = new HashMap<>();
    /** Who is inside one and has had their answer (a scene, or a word): not again until they have been out. */
    private static final Map<UUID, Vec3> INSIDE = new HashMap<>();

    /** Who was beaten in there: they may go in again as soon as they have been outside. */
    private static final Set<UUID> LOST = new HashSet<>();

    private Sanctums() {}

    private static final class Play {
        final ServerPlayer hero;
        final ServerLevel level;
        final Stage stage;
        final long start;
        boolean given;
        int cue;

        Play(ServerPlayer hero, Stage stage) {
            this.hero = hero;
            this.level = hero.level();
            this.stage = stage;
            this.start = level.getGameTime();
        }

        int age() {
            return (int) (level.getGameTime() - start);
        }
    }

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(Sanctums::tick);
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((e, source, amount) -> source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || !playing(e));
        ServerLivingEntityEvents.AFTER_DEATH.register((e, source) -> {
            if (e instanceof ServerPlayer p) left(p);
        });
        ServerPlayerEvents.LEAVE.register(p -> {
            left(p);
            INSIDE.remove(p.getUUID());
            LOST.remove(p.getUUID());
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            PLAYS.clear();
            INSIDE.clear();
            LOST.clear();
        });
    }

    public static boolean playing(Entity e) {
        return !PLAYS.isEmpty() && PLAYS.containsKey(e.getUUID());
    }

    /** Whether somebody is in the scene at that very place now. */
    public static boolean busy(ServerLevel level, Stage at) {
        return PLAYS.values().stream().anyMatch(o -> o.level == level && o.stage.equals(at));
    }

    /** The game time {@code e}'s scene began at; 0 if they are in none. */
    public static long begun(Entity e) {
        Play p = PLAYS.get(e.getUUID());
        return p == null ? 0 : p.start;
    }

    // ---------------------------------------------------------------- walking in

    /** The sanctum whose heart is within {@code range} of {@code at}, or null. */
    @Nullable
    public static Stage near(ServerLevel level, Vec3 at, double range) {
        if (Hush.is(level)) {
            HushPlaces.Place p = HushPlaces.near(level, at, range);
            if (p != null) return p.stage();
        }
        for (Entity m : level.getEntities(EntityTypes.MARKER, new AABB(at, at).inflate(range), e -> e.entityTags().contains(TAG))) {
            for (Sanctum s : Sanctum.values()) if (m.entityTags().contains(s.id)) return new Stage(s, m.position(), m.getYRot());
        }
        return null;
    }

    private static void look(ServerPlayer p) {
        Vec3 was = INSIDE.get(p.getUUID());
        if (was != null) {
            Stage at = LOST.contains(p.getUUID()) ? near(p.level(), p.position(), 26) : null;
            boolean out = LOST.contains(p.getUUID()) && (at == null || !at.sanctum().script.inside(at.local(p.position())));
            if (out || was.distanceToSqr(p.position()) > 40 * 40) {
                INSIDE.remove(p.getUUID());
                LOST.remove(p.getUUID());
            }
            return;
        }
        if (p.isSpectator() || !p.isAlive() || FirstDeath.phaseOf(p) != 0 || dev.rick.jjk.hush.StarCall.away(p)) return;
        Stage s = near(p.level(), p.position(), 26);
        if (s == null || !s.sanctum().script.inside(s.local(p.position()))) return;
        // (Only what is remembered plays there, for whoever has pulled out what it is about.)
        if (Hush.is(p.level()) && dev.rick.jjk.rest.Rest.of(s.sanctum()) != null) {
            INSIDE.put(p.getUUID(), s.heart());
            say(p, s.sanctum().title + ". Nobody has been here for years.");
            return;
        }
        if (s.sanctum().teaches) {
            if (Lessons.waiting(p, s.sanctum())) {
                if (Hush.is(p.level()) && JJKConfig.get().sanctums.bearerFight && !p.gameMode.getGameModeForPlayer().isCreative() && Lessons.facing(p, s.sanctum())) {
                    INSIDE.put(p.getUUID(), s.heart());
                    say(p, s.sanctum().title + ". Nothing happens. Something at the " + dev.rick.jjk.curse.Lair.DETENTION_CENTRE.title + " stands between you and this.");
                    return;
                }
                if (PLAYS.values().stream().noneMatch(o -> o.stage.sanctum() == s.sanctum())) play(p, s);
                return;
            }
            INSIDE.put(p.getUUID(), s.heart());
            say(p, s.sanctum().title + (Lessons.pupil(p, s.sanctum()) ? " has nothing left to teach you." : ". " + Lessons.whose(s.sanctum())));
        } else if (!FirstDeath.isNobody(p)) {
            INSIDE.put(p.getUUID(), s.heart());
            say(p, s.sanctum().title + ". Whatever it keeps, it isn't for someone who is already a fighter.");
        } else if (Keepsakes.has(p, s.sanctum().gives)) {
            INSIDE.put(p.getUUID(), s.heart());
            say(p, s.sanctum().title + " has nothing more for you. You are carrying it.");
        } else if (HushPlaces.given(p.level().getServer(), s.sanctum())) {
            INSIDE.put(p.getUUID(), s.heart());
            say(p, s.sanctum().title + ". Whatever it kept, somebody has taken it.");
        } else if (PLAYS.values().stream().noneMatch(o -> o.stage.sanctum() == s.sanctum())) play(p, s);
        // (Somebody is in there now: it may yet be left behind.)
    }

    /** {@code p} was beaten by what waits in {@code s}. */
    public static void lost(ServerPlayer p, Stage s) {
        INSIDE.put(p.getUUID(), s.heart());
        LOST.add(p.getUUID());
    }

    private static void say(ServerPlayer p, String line) {
        p.sendSystemMessage(Component.literal(line).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
    }

    // ---------------------------------------------------------------- the scene

    /** Starts the scene of {@code s} for {@code p}, whoever they are. */
    public static void play(ServerPlayer p, Stage s) {
        if (playing(p)) return;
        p.stopRiding();
        p.ejectPassengers();
        p.closeContainer();
        Play play = new Play(p, s);
        PLAYS.put(p.getUUID(), play);
        INSIDE.put(p.getUUID(), s.heart());
        float yaw = s.heroYaw(0);
        Vec3 at = s.hero(0);
        p.teleportTo(p.level(), at.x, at.y, at.z, Set.of(), yaw, 0, true);
        tell(play, new SanctumPayload(p.getId(), play.start, s));
        step(play);
    }

    private static void tick(MinecraftServer server) {
        for (Play p : List.copyOf(PLAYS.values())) {
            try {
                step(p);
            } catch (RuntimeException ex) {
                // Whatever goes wrong, nobody is left hanging.
                JJK.LOGGER.error("[sanctum] scene failed", ex);
                end(p, true);
            }
        }
        if (!JJKConfig.get().sanctums.enabled || server.getTickCount() % 5 != 0) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) if (!playing(p)) look(p);
    }

    private static void step(Play p) {
        if (p.hero.isRemoved() || p.hero.level() != p.level) {
            end(p, false);
            return;
        }
        int t = p.age();
        if (t >= p.stage.sanctum().length) {
            end(p, true);
            return;
        }
        Combat.state(p.hero).set(CombatStatus.FIRST_DEATH, 40);
        Motion.set(p.hero, Vec3.ZERO);
        p.hero.resetFallDistance();
        p.hero.clearFire();
        p.hero.setPos(p.stage.hero(t));
        p.hero.setYBodyRot(p.stage.heroYaw(t));
        p.hero.connection.resetPosition();
        List<Script.Cue> cues = p.stage.sanctum().script.cues();
        while (p.cue < cues.size() && cues.get(p.cue).at() <= t) Anim.play(p.hero, cues.get(p.cue++).clip());
        if (t >= p.stage.sanctum().given) give(p);
        if (t % 10 == 0) {
            for (Mob m : p.level.getEntitiesOfClass(Mob.class, p.hero.getBoundingBox().inflate(40))) if (m.getTarget() == p.hero) m.setTarget(null);
        }
    }

    private static void give(Play p) {
        if (p.given) return;
        p.given = true;
        // (Nobody asked them: skipping the scene does not get them out of the chair.)
        if (p.stage.sanctum() == Sanctum.LAST_COURSE) p.hero.setAttached(dev.rick.jjk.registry.ModAttachments.POMPADOUR, true);
        if (p.stage.sanctum().teaches) return;
        if (!Keepsakes.has(p.hero, p.stage.sanctum().gives) && HushPlaces.give(p.level.getServer(), p.stage.sanctum())) Keepsakes.hand(p.hero, p.stage.sanctum().gives);
    }

    /** The one watching wants to get on with it: they still get what they came for. */
    public static void skip(ServerPlayer player) {
        Play p = PLAYS.get(player.getUUID());
        if (p != null) end(p, true);
    }

    private static void left(ServerPlayer player) {
        Play p = PLAYS.get(player.getUUID());
        if (p != null) end(p, false);
    }

    private static void end(Play p, boolean whole) {
        if (PLAYS.remove(p.hero.getUUID()) == null) return;
        Combat.state(p.hero).set(CombatStatus.FIRST_DEATH, 0);
        if (whole && !p.hero.isRemoved()) {
            give(p);
            int last = p.stage.sanctum().length;
            Vec3 at = p.stage.hero(last);
            Motion.set(p.hero, Vec3.ZERO);
            p.hero.teleportTo(p.level, at.x, at.y, at.z, Set.of(), p.stage.heroYaw(last), 20, true);
            p.hero.resetFallDistance();
            Anim.stop(p.hero);
            Lessons.learn(p.hero, p.stage.sanctum());
            if (p.stage.sanctum().teaches) say(p.hero, Lessons.now(p.stage.sanctum()));
            else if (Keepsakes.has(p.hero, p.stage.sanctum().gives)) say(p.hero, Keepsakes.HOW);
        } else if (!p.hero.isRemoved() && p.hero.level() == p.level) {
            Vec3 at = p.stage.hero(0);
            p.hero.setPos(at);
        }
        tell(p, new SanctumPayload(p.hero.getId(), p.level.getGameTime(), null));
    }

    private static void tell(Play p, SanctumPayload payload) {
        for (ServerPlayer o : p.level.players()) {
            if (o == p.hero || o.position().distanceToSqr(p.stage.heart()) < TELL * TELL) ServerPlayNetworking.send(o, payload);
        }
    }

    // ---------------------------------------------------------------- building one by hand

    /** Builds one with its heart at {@code heart}; null if its template is missing. */
    @Nullable
    public static Stage build(ServerLevel level, Sanctum s, BlockPos heart) {
        var template = level.getServer().getStructureTemplateManager().get(JJK.id(s.id)).orElse(null);
        if (template == null) return null;
        int[] at = s.script.heart();
        BlockPos corner = heart.offset(-at[0], -at[1], -at[2]);
        for (Entity e : level.getEntities(EntityTypes.MARKER, new AABB(heart).inflate(2), e -> e.entityTags().contains(TAG))) e.discard();
        template.placeInWorld(level, corner, corner, new StructurePlaceSettings().setKnownShape(true), level.getRandom(), Block.UPDATE_CLIENTS);
        return near(level, Vec3.atBottomCenterOf(heart), 2);
    }
}
