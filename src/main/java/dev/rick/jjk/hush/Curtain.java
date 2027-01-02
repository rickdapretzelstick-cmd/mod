package dev.rick.jjk.hush;

import dev.rick.jjk.registry.ModSounds;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

/**
 * A black curtain, falling in a circle over whoever used a talisman (docs/THE_HUSH.md). It belongs to nobody once it falls:
 * it stays shut until the ground on the other side is there, then takes whoever is inside it that moment, all in one go, and
 * lifts. Somebody who walked out, left the game or died is simply not among them.
 */
public final class Curtain {
    public static final double RADIUS = 3;
    /** Above and below the middle, who is still inside. */
    private static final double UP = 5, DOWN = 3;
    /** Ticks until it has reached the ground, and until it can take anybody. */
    public static final int FALL = 14, TAKE = 24;
    private static final int GIVE_UP = 600;

    private static final List<Curtain> ALL = new ArrayList<>();
    private static int ids;

    private final int id = ++ids;
    private final ServerLevel from, to;
    private final Vec3 at;
    private final int cost;
    private int age;

    private Curtain(ServerLevel from, ServerLevel to, Vec3 at, int cost) {
        this.from = from;
        this.to = to;
        this.at = at;
        this.cost = cost;
    }

    /** Where a curtain that falls in {@code from} leads; null: nowhere (not one of the two worlds, or the Hush is off and this is the way in). */
    @org.jetbrains.annotations.Nullable
    public static ServerLevel beyond(ServerLevel from) {
        if (Hush.is(from)) return from.getServer().overworld();
        if (from.dimension() != Level.OVERWORLD || !dev.rick.jjk.config.JJKConfig.get().hush.enabled) return null;
        return from.getServer().getLevel(Hush.KEY);
    }

    /** It falls round {@code at}. {@code cost}: the talismans it took, to be given back if there is no other side. */
    public static boolean fall(ServerLevel from, Vec3 at, int cost) {
        ServerLevel to = beyond(from);
        if (to == null) return false;
        Curtain c = new Curtain(from, to, at, cost);
        ALL.add(c);
        Landing.ask(to, at);
        show(from, at, c.id, HushPayload.FALL);
        from.playSound(null, at.x, at.y + 3, at.z, ModSounds.get("real_flap"), SoundSource.PLAYERS, 0.9f, 0.55f);
        from.playSound(null, at.x, at.y + 1, at.z, ModSounds.get("real_cloth"), SoundSource.PLAYERS, 1.4f, 0.5f);
        return true;
    }

    static void show(ServerLevel level, Vec3 at, int id, int kind) {
        for (ServerPlayer p : PlayerLookup.around(level, at, 96)) ServerPlayNetworking.send(p, new HushPayload(kind, id, at));
    }

    public static void tick(MinecraftServer server) {
        for (Iterator<Curtain> it = List.copyOf(ALL).iterator(); it.hasNext(); ) {
            Curtain c = it.next();
            if (c.step()) ALL.remove(c);
        }
    }

    public static void clear() {
        ALL.clear();
    }

    /** Who is inside it now. */
    private List<ServerPlayer> inside() {
        List<ServerPlayer> in = new ArrayList<>();
        for (ServerPlayer p : from.players()) {
            double x = p.getX() - at.x, z = p.getZ() - at.z, y = p.getY() - at.y;
            if (x * x + z * z <= RADIUS * RADIUS && y <= UP && y >= -DOWN && p.isAlive() && !p.isSpectator() && !p.hasDisconnected()) in.add(p);
        }
        return in;
    }

    private boolean step() {
        age++;
        if (age % 100 == 0) Landing.ask(to, at);
        if (age < TAKE) return false;
        if (!Landing.ready(to, at)) {
            if (age < GIVE_UP) return false;
            // (Nobody is kept in the dark for good.)
            show(from, at, id, HushPayload.LIFT);
            if (cost > 0) from.addFreshEntity(new ItemEntity(from, at.x, at.y + 0.5, at.z, new ItemStack(Talisman.ITEM, cost)));
            return true;
        }
        List<ServerPlayer> in = inside();
        show(from, at, id, HushPayload.LIFT);
        if (!in.isEmpty()) take(from, to, at, in, id);
        return true;
    }

    /** All of {@code who} across at once, standing as they stood round {@code middle}. */
    static void take(ServerLevel from, ServerLevel to, Vec3 middle, List<ServerPlayer> who, int id) {
        Set<BlockPos> taken = new HashSet<>();
        boolean below = !from.canSeeSky(BlockPos.containing(middle.add(0, 1, 0)));
        Vec3 base = Landing.find(to, middle, below, new HashSet<>());
        for (ServerPlayer p : who) {
            Vec3 spot = Landing.find(to, base.add(p.getX() - middle.x, 0, p.getZ() - middle.z), below, taken);
            // (Told first, so that their screen stays black from one world to the other.)
            ServerPlayNetworking.send(p, new HushPayload(HushPayload.TAKEN, id, base));
            // (An open chest is shut and what was on the cursor put away first: nothing is in two places while they change worlds.)
            p.closeContainer();
            p.stopRiding();
            p.ejectPassengers();
            p.stopUsingItem();
            p.teleportTo(to, spot.x, spot.y, spot.z, Set.of(), p.getYRot(), p.getXRot(), true);
            p.setDeltaMovement(Vec3.ZERO);
            p.resetFallDistance();
        }
        show(to, base, id, HushPayload.ARRIVE);
        to.playSound(null, base.x, base.y + 1, base.z, ModSounds.get("real_flap"), SoundSource.PLAYERS, 0.6f, 0.7f);
    }

    /** What to tell somebody a talisman won't work for, or null. */
    static Component refusal(ServerLevel from) {
        return beyond(from) != null ? null : Component.translatable(from.dimension() == Level.OVERWORLD ? "message.jjk.hush.closed" : "message.jjk.hush.nothing");
    }
}
