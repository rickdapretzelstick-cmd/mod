package dev.rick.jjk.hush;

import dev.rick.jjk.JJK;
import dev.rick.jjk.bearer.Bout;
import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.character.CharacterService;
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
import net.minecraft.sounds.SoundEvents;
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
 * {@code sanctums.bearerFight}). Whoever walks into the place the flames led them to ({@link #walkIn}) is taken under it, to the curse's
 * hall. Once it is beaten the scene plays; if it beats them they are back where they stood, and may try again.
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
        final boolean paid, walked;
        int age, there = -1, over = -1;
        boolean played, fought;
        @Nullable Bout bout;

        Trip(Sanctum to, CompletableFuture<HushPlaces.Place> place, boolean paid, boolean walked) {
            this.walked = walked;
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

    /** {@code p} has walked into the place of their awakening: whether the curse has to be got past first (then they are on their way to it). */
    public static boolean walkIn(ServerPlayer p, Stage s) {
        if (!JJKConfig.get().sanctums.bearerFight || !Hush.is(p.level()) || p.gameMode.getGameModeForPlayer().isCreative() || !Lessons.facing(p, s.sanctum())) return false;
        ServerLevel hush = p.level();
        HushPlaces.Place place = HushPlaces.near(hush, s.heart(), 4);
        if (place == null || place.sanctum() != s.sanctum()) return false;
        // (Somebody else is at it: their turn comes.)
        if (Sanctums.busy(hush, place.stage()) || Bout.busy(hush, Bout.under(hush, place.heart()))) return true;
        TRIPS.put(p.getUUID(), new Trip(s.sanctum(), CompletableFuture.completedFuture(place), false, true));
        Curtain.show(hush, p.position(), curtain(p), HushPayload.FALL);
        p.sendOverlayMessage(Component.literal("Something got here before you.").withStyle(ChatFormatting.DARK_RED));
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
        TRIPS.put(p.getUUID(), new Trip(s, place, paid, false));
        Curtain.show(p.level(), p.position(), curtain(p), HushPayload.FALL);
        p.level().playSound(null, p.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.8f, 0.6f);
        p.sendOverlayMessage(Component.literal(s.title).withStyle(ChatFormatting.AQUA));
        return null;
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
            if (t.age % 20 == 1 || t.age == Curtain.TAKE) {
                Landing.ask(hush, to);
                Landing.ask(hush, heart);
            }
            boolean fight = fights(p, t);
            BlockPos floor = Bout.under(hush, at.heart());
            if (fight) {
                if (t.age % 20 == 1 || t.age == Curtain.TAKE) Bout.corners(floor).forEach(c -> Landing.ask(hush, c));
                if (Bout.busy(hush, floor) || !Bout.corners(floor).stream().allMatch(c -> Landing.ready(hush, c))) return true;
            }
            if (t.age < Curtain.TAKE || !Landing.ready(hush, to) || !Landing.ready(hush, heart) || Sanctums.busy(hush, at.stage())) return true;
            // (Kept with the player: whoever leaves the game on the way is still brought home when they come back.)
            p.setAttached(ModAttachments.STAR_HOME, GlobalPos.of(p.level().dimension(), p.blockPosition()));
            t.bout = fight ? Bout.open(p, hush, floor, t.to == Sanctum.KING_TAKES_OVER) : null;
            if (t.bout != null) cross(p, hush, t.bout.start(), t.bout.yaw());
            else cross(p, hush, to, at.stage().heroYaw(0));
            t.there = t.age;
            return true;
        }
        if (t.bout != null) {
            switch (t.bout.step()) {
                case ON -> {
                    return true;
                }
                case LOST -> {
                    if (p.isAlive()) {
                        home(p);
                        back(p, t);
                        if (t.walked) Sanctums.lost(p, t.place.join().stage());
                        p.sendSystemMessage(Component.literal("It let you go. It wasn't finished playing. " + (t.walked ? "Step outside, and walk in again when you are ready." : "You still have your star.")).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
                    }
                    return false;
                }
                case WON -> {
                    // (Yuji's got up again, and here it is.)
                    t.bout = null;
                    Lessons.faced(p, t.to);
                    // (They walked here: this is where they stay.)
                    if (t.walked) p.removeAttached(ModAttachments.STAR_HOME);
                    t.fought = true;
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
        Curtain.show(p.level(), p.position(), curtain(p), HushPayload.LIFT);
        back(p, t);
        return false;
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
        GlobalPos was = p.getAttached(ModAttachments.STAR_HOME);
        HushPlaces.Place at = was == null || was.dimension() != Hush.KEY || !(p.level().getServer().getLevel(Hush.KEY) instanceof ServerLevel hush) ? null
                : HushPlaces.near(hush, Vec3.atBottomCenterOf(was.pos()), 40);
        home(p);
        // (They left in the middle of it: not straight back in.)
        if (at != null) Sanctums.lost(p, at.stage());
    }

    private static void cross(ServerPlayer p, ServerLevel to, Vec3 at, float yaw) {
        Curtain.show(p.level(), p.position(), curtain(p), HushPayload.LIFT);
        ServerPlayNetworking.send(p, new HushPayload(HushPayload.TAKEN, curtain(p), at));
        p.closeContainer();
        p.stopRiding();
        p.ejectPassengers();
        p.stopUsingItem();
        p.teleportTo(to, at.x, at.y, at.z, Set.of(), yaw, 0, true);
        p.setDeltaMovement(Vec3.ZERO);
        p.resetFallDistance();
        Curtain.show(to, at, curtain(p), HushPayload.ARRIVE);
    }

    static void clear() {
        TRIPS.clear();
    }
}
