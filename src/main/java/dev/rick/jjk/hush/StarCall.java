package dev.rick.jjk.hush;

import dev.rick.jjk.registry.ModSounds;
import dev.rick.jjk.JJK;
import dev.rick.jjk.bearer.Bout;
import dev.rick.jjk.bearer.Chamber;
import dev.rick.jjk.bearer.ChamberPayload;
import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.character.CharacterService;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.registry.ModAttachments;
import dev.rick.jjk.sanctum.Lessons;
import dev.rick.jjk.sanctum.Sanctum;
import dev.rick.jjk.sanctum.Sanctums;
import dev.rick.jjk.sanctum.Stage;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * What stands between a fighter and their awakening scene: the Finger Bearer, whoever they are ({@code bearer/Bout},
 * {@code sanctums.bearerFight}). Whoever walks into the hall the flames led them to ({@link #enter}) is taken to one just like it, their own,
 * where the curse is. Once it is beaten the scene plays, and they are back at the door; if it beats them they are back there too, and may try again.
 *
 * <p>The short way there, for servers that want it ({@code sanctums.netherStar}, off): a fighter who uses a nether star is taken to all
 * that from anywhere, and brought home after; beaten, they are home again with their star.
 */
public final class StarCall {
    /** Ticks at the place before its scene begins (their game has to be shown it first), and after it before they go home. */
    private static final int LOOK = 50, AFTER = 60;
    private static final int GIVE_UP = 1200;

    private static final class Trip {
        final Sanctum to;
        final CompletableFuture<HushPlaces.Place> place;
        final boolean paid;
        /** They walked into the detention centre, here. */
        final @Nullable BlockPos chamber;
        /** How long until they see nothing any more (there), and may be taken; where its hall is put for them. */
        int dark = Curtain.TAKE;
        @Nullable BlockPos floor;
        int age, there = -1, over = -1;
        boolean played, fought;
        @Nullable Bout bout;

        Trip(Sanctum to, CompletableFuture<HushPlaces.Place> place, boolean paid, @Nullable BlockPos chamber) {
            this.chamber = chamber;
            this.to = to;
            this.place = place;
            this.paid = paid;
        }
    }

    private static final Map<UUID, Trip> TRIPS = new HashMap<>();

    private StarCall() {}

    static void init() {
        UseItemCallback.EVENT.register((player, level, hand) -> {
            ItemStack s = player.getItemInHand(hand);
            if (!s.is(Items.NETHER_STAR) || !JJKConfig.get().sanctums.netherStar || !(player instanceof ServerPlayer p) || p.isSpectator()) return InteractionResult.PASS;
            String why = begin(p, s);
            if (why != null) p.sendOverlayMessage(Component.literal(why).withStyle(ChatFormatting.GRAY));
            return why == null ? InteractionResult.SUCCESS : InteractionResult.FAIL;
        });
    }

    private static boolean fights(ServerPlayer p, Trip t) {
        return !t.fought && JJKConfig.get().sanctums.bearerFight && Lessons.facing(p, t.to);
    }

    /** {@code p} has walked into the hall of the detention centre at {@code chamber} ({@link dev.rick.jjk.bearer.Chamber}), and it is for them: they are on their way. */
    public static boolean enter(ServerPlayer p, BlockPos chamber) {
        Sanctum s = Lessons.scene(p);
        if (s == null || away(p) || !Hush.is(p.level())) return false;
        Trip t = new Trip(s, HushPlaces.call(p.level(), s), false, chamber);
        boolean walk = fights(p, t) && !Lessons.met(p, s);
        t.dark = walk ? ChamberPayload.WALKS : ChamberPayload.DIMS;
        p.stopRiding();
        p.closeContainer();
        TRIPS.put(p.getUUID(), t);
        ServerPlayNetworking.send(p, new ChamberPayload(walk ? ChamberPayload.WALK : ChamberPayload.DARK, Vec3.atBottomCenterOf(chamber)));
        return true;
    }

    /** Whether they are on their way to a scene, or home from one. */
    public static boolean away(Entity e) {
        return !TRIPS.isEmpty() && TRIPS.containsKey(e.getUUID());
    }

    /** They use {@code star}: null if it takes them, or why it won't. */
    @Nullable
    public static String begin(ServerPlayer p, ItemStack star) {
        if (away(p) || Sanctums.playing(p)) return "It has already heard you.";
        Sanctum s = Lessons.scene(p);
        if (s == null) return "Nobody answers. You have to be a fighter first.";
        if (!dev.rick.jjk.progression.tree.Trees.allows(p, s.gives.id + ".awakening")) return "Not yet. There is more of your tree to learn first.";
        ServerLevel hush = p.level().getServer().getLevel(Hush.KEY);
        if (hush == null || !JJKConfig.get().hush.enabled || !JJKConfig.get().sanctums.enabled) return "Nothing answers.";
        if (p.isPassenger() || CharacterService.switchBlocked(p) != null) return "Not now. Get clear of the fight first.";
        CompletableFuture<HushPlaces.Place> place = HushPlaces.call(hush, s);
        HushPlaces.Place known = place.isCompletedExceptionally() ? null : place.getNow(null);
        if (known != null && (Sanctums.busy(hush, known.stage()) || Bout.busy(hush, Bout.under(hush, known.heart())))) return "Somebody is in there now.";
        // (The server's own word on the mode, not what the player says of itself.)
        boolean paid = !p.gameMode.getGameModeForPlayer().isCreative();
        if (paid) star.shrink(1);
        TRIPS.put(p.getUUID(), new Trip(s, place, paid, null));
        Curtain.show(p.level(), p.position(), curtain(p), HushPayload.FALL);
        p.level().playSound(null, p.blockPosition(), ModSounds.get("real_rise"), SoundSource.PLAYERS, 0.8f, 0.6f);
        p.sendOverlayMessage(Component.literal(s.title).withStyle(ChatFormatting.AQUA));
        return null;
    }

    /** {@code p} has pulled out what {@code s} is about ({@link dev.rick.jjk.rest.Pulls}): they see where it came from, have it, and are back. */
    public static void remember(ServerPlayer p, Sanctum s) {
        if (away(p) || Sanctums.playing(p)) return;
        TRIPS.put(p.getUUID(), new Trip(s, HushPlaces.call(p.level(), s), false, null));
        Curtain.show(p.level(), p.position(), curtain(p), HushPayload.FALL);
    }

    /** They are about to: what is there can begin to load. */
    public static void ahead(ServerPlayer p, Sanctum s) {
        HushPlaces.Place at = HushPlaces.call(p.level(), s).handle((x, ex) -> x).getNow(null);
        if (at == null) return;
        Landing.ask(p.level(), at.stage().hero(0));
        Landing.ask(p.level(), Vec3.atCenterOf(at.heart()));
    }

    /** (Their own curtain: no number a talisman's will ever have.) */
    private static int curtain(ServerPlayer p) {
        return -1 - p.getId();
    }

    static void tick(MinecraftServer server) {
        if (TRIPS.isEmpty()) return;
        for (Map.Entry<UUID, Trip> e : List.copyOf(TRIPS.entrySet())) {
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p == null || p.isRemoved() && !p.isAlive() || !step(server, p, e.getValue())) gone(TRIPS.remove(e.getKey()));
        }
    }

    /** Whether there is more of it. */
    private static boolean step(MinecraftServer server, ServerPlayer p, Trip t) {
        t.age++;
        ServerLevel hush = server.getLevel(Hush.KEY);
        if (t.there < 0) {
            if (!p.isAlive() || hush == null || t.place.isCompletedExceptionally() || t.age > GIVE_UP) return refuse(p, t);
            HushPlaces.Place at = t.place.getNow(null);
            if (at == null) return true;
            Vec3 to = at.stage().hero(0), heart = Vec3.atCenterOf(at.heart());
            if (t.age % 20 == 1 || t.age == t.dark) {
                Landing.ask(hush, to);
                Landing.ask(hush, heart);
            }
            boolean fight = fights(p, t);
            if (t.chamber != null && !t.fought) Combat.state(p).set(CombatStatus.REACHING, 4);
            BlockPos floor = t.floor;
            if (fight) {
                if (floor == null || Bout.busy(hush, floor)) {
                    t.floor = floor = t.chamber == null ? Bout.under(hush, at.heart()) : Bout.free(hush, t.chamber);
                    if (floor == null) return true;
                    Bout.corners(floor).forEach(c -> Landing.ask(hush, c));
                }
                if (t.age % 20 == 1 || t.age == t.dark) Bout.corners(floor).forEach(c -> Landing.ask(hush, c));
                if (Bout.busy(hush, floor) || !Bout.corners(floor).stream().allMatch(c -> Landing.ready(hush, c))) return true;
            }
            if (t.age < t.dark) return true;
            // (Theirs is a long way from the detention centre: it can be made ready while they fight.)
            if (!(fight && t.chamber != null) && (!Landing.ready(hush, to) || !Landing.ready(hush, heart) || Sanctums.busy(hush, at.stage()))) return true;
            // (Kept with the player: whoever leaves the game on the way is still brought home when they come back.)
            p.setAttached(ModAttachments.STAR_HOME, GlobalPos.of(p.level().dimension(), t.chamber == null ? p.blockPosition() : Chamber.step(t.chamber)));
            boolean met = t.chamber == null || Lessons.met(p, t.to);
            t.bout = fight ? Bout.open(p, hush, floor, t.to == Sanctum.KING_TAKES_OVER, met) : null;
            if (t.chamber != null && t.bout != null) {
                // (No curtain: it was dark, and now it isn't.)
                put(p, hush, t.bout.start(), t.bout.yaw());
                ServerPlayNetworking.send(p, new ChamberPayload(met ? ChamberPayload.THERE : ChamberPayload.ENTERS, Vec3.atBottomCenterOf(floor)));
                Lessons.meet(p, t.to);
                t.there = t.age;
                return true;
            }
            if (t.chamber != null) ServerPlayNetworking.send(p, new ChamberPayload(ChamberPayload.OFF, to));
            if (t.bout != null) cross(p, hush, t.bout.start(), t.bout.yaw());
            else cross(p, hush, to, at.stage().heroYaw(0));
            t.there = t.age;
            return true;
        }
        if (t.bout != null) {
            switch (t.bout.step()) {
                case ON -> {
                    if (t.chamber != null && t.age % 60 == 0) ahead(p, t.to);
                    return true;
                }
                case LOST -> {
                    if (p.isAlive()) {
                        home(p);
                        back(p, t);
                        p.sendSystemMessage(Component.literal("It let you go. It wasn't finished playing. " + (t.chamber != null ? "Walk in again when you are ready." : "You still have your star.")).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
                    }
                    return false;
                }
                case WON -> {
                    // (Yuji's got up again, and here it is.)
                    t.bout = null;
                    Lessons.faced(p, t.to);
                    t.fought = true;
                    if (t.chamber != null) {
                        // To where it plays, as soon as that is there.
                        t.age = 0;
                        t.there = -1;
                        t.dark = Curtain.TAKE;
                        Curtain.show(hush, p.position(), curtain(p), HushPayload.FALL);
                        return true;
                    }
                    t.there = t.age - LOOK;
                }
            }
        }
        if (!t.played) {
            if (!p.isAlive() || p.level() != hush) return home(p);
            if (t.age - t.there < LOOK) return true;
            t.played = true;
            Sanctums.play(p, t.place.join().stage());
            return true;
        }
        if (Sanctums.playing(p)) return true;
        if (t.over < 0) t.over = t.age;
        return t.age - t.over < AFTER || home(p);
    }

    private static boolean refuse(ServerPlayer p, Trip t) {
        if (t.place.isCompletedExceptionally()) JJK.LOGGER.error("[star] no place for {}", t.to.id, t.place.handle((x, ex) -> ex).join());
        if (t.chamber != null) ServerPlayNetworking.send(p, new ChamberPayload(ChamberPayload.OFF, p.position()));
        Curtain.show(p.level(), p.position(), curtain(p), HushPayload.LIFT);
        back(p, t);
        // (Out of a hall with no way out of it.)
        return t.fought && home(p);
    }

    /** Their star. */
    private static void back(ServerPlayer p, Trip t) {
        if (t.paid) {
            ItemStack back = new ItemStack(Items.NETHER_STAR);
            // (It was theirs before: it comes home with them.)
            if (Hush.is(p.level())) back.set(HushItems.BROUGHT, net.minecraft.util.Unit.INSTANCE);
            if (!p.isAlive() || !p.getInventory().add(back)) p.level().addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(p.level(), p.getX(), p.getY() + 0.5, p.getZ(), back));
        }
    }

    private static void gone(@Nullable Trip t) {
        if (t != null && t.bout != null) t.bout.close();
    }

    /** Whoever leaves the game in the middle of that fight has lost nothing by it. */
    static void left(ServerPlayer p) {
        Trip t = TRIPS.get(p.getUUID());
        if (t == null || t.bout == null) return;
        TRIPS.remove(p.getUUID());
        gone(t);
        back(p, t);
    }

    /** Back to where they used it, if they are still in the Hush. Always the end of the trip. */
    private static boolean home(ServerPlayer p) {
        GlobalPos was = p.getAttached(ModAttachments.STAR_HOME);
        if (was == null || !p.isAlive()) return false;
        p.removeAttached(ModAttachments.STAR_HOME);
        ServerLevel to = p.level().getServer().getLevel(was.dimension());
        if (to != null && Hush.is(p.level())) cross(p, to, Vec3.atBottomCenterOf(was.pos()), p.getYRot());
        return false;
    }

    /** Somebody who left the game half way. */
    static void joined(ServerPlayer p) {
        if (away(p)) return;
        home(p);
    }

    private static void cross(ServerPlayer p, ServerLevel to, Vec3 at, float yaw) {
        Curtain.show(p.level(), p.position(), curtain(p), HushPayload.LIFT);
        ServerPlayNetworking.send(p, new HushPayload(HushPayload.TAKEN, curtain(p), at));
        put(p, to, at, yaw);
        Curtain.show(to, at, curtain(p), HushPayload.ARRIVE);
    }

    private static void put(ServerPlayer p, ServerLevel to, Vec3 at, float yaw) {
        p.closeContainer();
        p.stopRiding();
        p.ejectPassengers();
        p.stopUsingItem();
        p.teleportTo(to, at.x, at.y, at.z, Set.of(), yaw, 0, true);
        p.setDeltaMovement(Vec3.ZERO);
        p.resetFallDistance();
    }

    static void clear() {
        TRIPS.clear();
    }
}
