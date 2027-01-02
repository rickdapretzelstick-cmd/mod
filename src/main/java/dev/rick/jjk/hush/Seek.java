package dev.rick.jjk.hush;

import dev.rick.jjk.bearer.Chamber;
import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.character.Characters;
import dev.rick.jjk.curse.Lair;
import dev.rick.jjk.curse.Lairs;
import dev.rick.jjk.firstdeath.FirstDeath;
import dev.rick.jjk.firstdeath.Keepsakes;
import dev.rick.jjk.firstdeath.Thought;
import dev.rick.jjk.registry.ModAttachments;
import dev.rick.jjk.sanctum.Lessons;
import dev.rick.jjk.sanctum.Sanctum;
import dev.rick.jjk.sanctum.Sanctums;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Where somebody in the Hush is going, and that they know it: one place at a time, by its name, whose it is and how far
 * ({@code client/hush/HushGuide} says so, lights the way and stands a light over it). Whoever is nobody yet picks who they
 * want to become, on a screen that opens the first time they get there (and again when they sneak and use a talisman); whoever
 * picks nothing is led to the nearest. A fighter is led to the detention centre, which their awakening is behind, once that has broken, and until then to the
 * next curse they haven't beaten.
 */
public final class Seek {
    /** Ticks in there before the screen opens: the curtain has to be up. */
    private static final int SETTLE = 50;
    private static final int CURSE = 0xB45CFF;

    /** @param name of the place, {@code who} is to be found there, and {@code at}: its light stands on that */
    public record Goal(String name, String who, int color, Vec3 at) {
        static final Goal NONE = new Goal("", "", 0, Vec3.ZERO);
    }

    private static final Map<UUID, Goal> TOLD = new HashMap<>();
    /** Since when they have been there; -1: asked already. */
    private static final Map<UUID, Long> SINCE = new HashMap<>();

    private Seek() {}

    static void clear() {
        TOLD.clear();
        SINCE.clear();
    }

    /** The place that keeps what makes one {@code t}. */
    private static Sanctum keeps(Thought t) {
        for (Sanctum s : Sanctum.values()) if (!s.teaches && s.gives == t) return s;
        throw new IllegalArgumentException(t.id);
    }

    /** Who they have picked, if that is still to be had. */
    public static @Nullable Thought picked(ServerPlayer p) {
        String id = p.getAttached(ModAttachments.SEEKS);
        if (id != null) for (Thought t : Thought.values()) if (t.id.equals(id) && !HushPlaces.given(p.level().getServer(), keeps(t))) return t;
        return null;
    }

    private static boolean carrying(ServerPlayer p) {
        for (Thought t : Thought.values()) if (Keepsakes.has(p, t)) return true;
        return false;
    }

    private static boolean looking(ServerPlayer p) {
        return FirstDeath.isNobody(p) && !carrying(p);
    }

    private static Goal of(HushPlaces.Place at, String who) {
        return new Goal(at.title(), who, at.sanctum().gives.color, Vec3.atBottomCenterOf(at.heart()));
    }

    private static String name(Thought t) {
        var c = Characters.get(t.id);
        return c == null ? t.id : c.displayName();
    }

    /** Where {@code p} is going; null: nowhere (or it isn't known where anything is yet). */
    public static @Nullable Goal goal(ServerLevel hush, ServerPlayer p) {
        if (!JJKConfig.get().hush.guide || p.isSpectator() || !p.isAlive() || Sanctums.playing(p) || StarCall.away(p)) return null;
        if (FirstDeath.isNobody(p)) {
            HushPlaces.Place at = place(hush, p);
            return at == null ? null : of(at, name(at.sanctum().gives));
        }
        Sanctum scene = Lessons.called(p);
        if (scene != null && JJKConfig.get().sanctums.bearerFight) {
            BlockPos at = Chamber.heart(hush);
            return at == null ? null : new Goal(Lair.DETENTION_CENTRE.title, "Your awakening", scene.gives.color, Vec3.atBottomCenterOf(at.offset(1, 0, -19)));
        }
        if (scene != null) {
            HushPlaces.Place at = HushPlaces.call(hush, scene).getNow(null);
            return at == null ? null : of(at, "Your awakening");
        }
        Lair.Den d = Lairs.on() && p.gameMode.isSurvival() && HushLairs.all(hush).isDone() ? Lairs.next(p) : null;
        if (d == null) return null;
        var at = HushLairs.all(hush).join().get(d.lair.ordinal());
        return new Goal(d.lair.title, BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse(d.kind)).getDescription().getString(), CURSE, Vec3.atBottomCenterOf(at.heart()));
    }

    /** The place somebody who is nobody yet is led to: whose they picked, or the nearest that still keeps something. */
    static @Nullable HushPlaces.Place place(ServerLevel hush, ServerPlayer p) {
        if (!looking(p) || !HushPlaces.all(hush).isDone()) return null;
        Thought t = picked(p);
        return t == null ? HushPlaces.nearest(hush, p.position(), true) : HushPlaces.find(hush, keeps(t));
    }

    /** Shows them who there is to become. Whether there was anything to ask. */
    static boolean ask(ServerPlayer p) {
        ServerLevel hush = p.level().getServer().getLevel(Hush.KEY);
        if (hush == null || !JJKConfig.get().hush.guide || !looking(p)) return false;
        var all = HushPlaces.all(hush);
        if (!all.isDone()) return false;
        List<HushPayload.Ask.One> ones = new ArrayList<>();
        for (Thought t : Thought.values()) {
            Sanctum s = keeps(t);
            HushPlaces.Place at = HushPlaces.find(hush, s);
            double far = Vec3.atBottomCenterOf(at.heart()).subtract(p.position()).horizontalDistance();
            ones.add(new HushPayload.Ask.One(t.id, at.title(), (int) far, HushPlaces.given(hush.getServer(), s)));
        }
        Thought now = picked(p);
        ServerPlayNetworking.send(p, new HushPayload.Ask(now == null ? "" : now.id, ones));
        return true;
    }

    /** They have picked. */
    public static void pick(ServerPlayer p, String id) {
        for (Thought t : Thought.values()) {
            if (!t.id.equals(id) || !looking(p) || HushPlaces.given(p.level().getServer(), keeps(t))) continue;
            p.setAttached(ModAttachments.SEEKS, id);
            return;
        }
    }

    static void tick(MinecraftServer server) {
        ServerLevel hush = server.getLevel(Hush.KEY);
        if (hush == null || server.getTickCount() % 10 != 0) return;
        TOLD.keySet().removeIf(id -> !(server.getPlayerList().getPlayer(id) instanceof ServerPlayer p) || p.level() != hush);
        SINCE.keySet().removeIf(id -> !(server.getPlayerList().getPlayer(id) instanceof ServerPlayer p) || p.level() != hush);
        long now = server.getTickCount();
        for (ServerPlayer p : List.copyOf(hush.players())) {
            boolean undecided = looking(p) && picked(p) == null && SINCE.getOrDefault(p.getUUID(), now) >= 0;
            // (Nowhere until they have been asked.)
            Goal g = undecided ? null : goal(hush, p);
            if (g == null) g = Goal.NONE;
            if (!g.equals(TOLD.put(p.getUUID(), g))) ServerPlayNetworking.send(p, new HushPayload.Way(g.name, g.who, g.color, g.at));
            long since = SINCE.computeIfAbsent(p.getUUID(), k -> now);
            if (since < 0 || now - since < SETTLE || p.isSpectator() || Sanctums.playing(p)) continue;
            if (!looking(p) || picked(p) != null) continue;
            // (Until it is known where they all are, it waits.)
            if (ask(p)) SINCE.put(p.getUUID(), -1L);
        }
    }
}
