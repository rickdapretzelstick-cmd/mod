package dev.rick.jjk.curse;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.fx.Fx;
import dev.rick.jjk.curse.Lair.Den;
import dev.rick.jjk.disaster.Dagon;
import dev.rick.jjk.disaster.Disaster;
import dev.rick.jjk.disaster.Hanami;
import dev.rick.jjk.disaster.Jogo;
import dev.rick.jjk.disaster.Spoils;
import dev.rick.jjk.firstdeath.FirstDeath;
import dev.rick.jjk.hush.Hush;
import dev.rick.jjk.hush.HushLairs;
import dev.rick.jjk.hush.HushPayload;
import dev.rick.jjk.hush.HushPlaces;
import dev.rick.jjk.progression.tree.TreeProgress;
import dev.rick.jjk.progression.tree.Trees;
import dev.rick.jjk.registry.ModAttachments;
import dev.rick.jjk.registry.ModEntities;
import dev.rick.jjk.registry.ModSounds;
import dev.rick.jjk.sanctum.Lessons;
import dev.rick.jjk.sanctum.Sanctums;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The curses at home (docs/LAIRS.md). Each waits in its own room for a fighter who hasn't beaten it yet; for anybody else the room is
 * empty. On the way there one hears it. Who has beaten it there may be come for by another of its kind, anywhere in the Hush
 * ({@link Haunts}, {@link Swarms}).
 */
public final class Lairs {
    /** Nobody's business until they are this near to a place. */
    private static final int ABOUT = 80;
    /** How long a room stays empty once what was in it has got away (ticks). */
    private static final int EMPTY = 600;
    private static final int TICK = 10;

    /** Who is in a room now. {@code real}: the one that counts. */
    private static final class Stay {
        final Mob real;
        final List<Mob> all;
        boolean awake;
        int waited;

        Stay(Mob real, List<Mob> all) {
            this.real = real;
            this.all = all;
        }
    }

    private static final Map<Den, Stay> IN = new EnumMap<>(Den.class);
    private static final Map<Den, Long> GONE = new EnumMap<>(Den.class);
    private static final Map<UUID, Long> CALLS = new HashMap<>();

    private Lairs() {}

    public static void init() {
        CurtainStakeBlock.init();
        Spoils.init();
        ServerLivingEntityEvents.AFTER_DEATH.register((dead, source) -> {
            Den d = den(dead);
            if (source.getEntity() instanceof ServerPlayer p && d != null) remember(p, BuiltInRegistries.ENTITY_TYPE.getKey(dead.getType()).toString());
            if (dead instanceof Disaster it && d != null && dead.level() instanceof ServerLevel level) Spoils.won(level, it, d);
        });
    }

    public static void clear() {
        IN.clear();
        GONE.clear();
        CALLS.clear();
    }

    public static boolean on() {
        return JJKConfig.get().lairs.enabled;
    }

    // ---------------------------------------------------------------- who has beaten what

    /** Whose room {@code e} is at home in, if it is. */
    public static @Nullable Den den(LivingEntity e) {
        for (var s : IN.entrySet()) if (s.getValue().real == e) return s.getKey();
        return null;
    }

    private static String mark(ServerPlayer p, String what) {
        return "done/" + p.getStringUUID() + "/" + p.getAttachedOrElse(ModAttachments.CHARACTER, "") + "/" + what;
    }

    public static void remember(ServerPlayer p, String what) {
        HushPlaces.so(p.level().getServer(), mark(p, what), true);
    }

    /** Whether {@code p} has beaten a {@code kind} as the fighter they are. */
    public static boolean beaten(ServerPlayer p, String kind) {
        String who = p.getAttached(ModAttachments.CHARACTER);
        if (who == null || who.isEmpty()) return false;
        TreeProgress at = Trees.progress(p, who);
        // (Somebody who has everything already has no tree to look it up on.)
        return at != null && at.beaten().contains(kind) || HushPlaces.so(p.level().getServer(), mark(p, kind));
    }

    /** One a room is there for. */
    private static boolean fights(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && !FirstDeath.isNobody(p) && !Sanctums.playing(p);
    }

    /** Whether {@code d} has anything to do with {@code p} by now: the disasters wait until somebody has awakened. */
    private static boolean open(ServerPlayer p, Den d) {
        return !d.lair.late() || Lessons.learned(p, p.getAttachedOrElse(ModAttachments.CHARACTER, ""));
    }

    /** Whether it is there for {@code p}. */
    private static boolean waits(ServerPlayer p, Den d) {
        return open(p, d) && !beaten(p, d.kind);
    }

    /** The first of them {@code p} hasn't beaten. */
    public static @Nullable Den next(ServerPlayer p) {
        for (Den d : Den.values()) if (waits(p, d)) return d;
        return null;
    }

    // ---------------------------------------------------------------- the rooms

    public static void tick(MinecraftServer server) {
        if (server.getTickCount() % TICK != 0) return;
        ServerLevel hush = server.getLevel(Hush.KEY);
        if (hush == null || hush.players().isEmpty()) return;
        var all = HushLairs.all(hush);
        if (!all.isDone()) return;
        for (HushLairs.Place at : all.join()) {
            List<ServerPlayer> here = new ArrayList<>();
            for (ServerPlayer p : hush.players()) if (p.position().distanceTo(Vec3.atCenterOf(at.heart())) < ABOUT * 3) here.add(p);
            if (at.lair() == Lair.MEIJI_JINGUMAE && !here.isEmpty()) curtain(hush, at, here);
            here.removeIf(p -> p.position().distanceTo(Vec3.atCenterOf(at.heart())) > ABOUT || !fights(p));
            for (Den d : Den.values()) if (d.lair == at.lair()) den(hush, at, d, here);
        }
        if (on()) for (ServerPlayer p : hush.players()) calls(hush, p, all.join());
    }

    private static void den(ServerLevel hush, HushLairs.Place at, Den d, List<ServerPlayer> here) {
        Stay stay = IN.get(d);
        if (stay != null && (stay.real.isRemoved() || !stay.real.isAlive())) {
            // (Whatever was only for show goes with it.)
            stay.all.forEach(m -> {
                if (m != stay.real && !m.isRemoved()) m.discard();
            });
            IN.remove(d);
            GONE.put(d, hush.getGameTime());
            return;
        }
        if (!on()) return;
        boolean near = false;
        for (ServerPlayer p : here) near |= d.near.holds(at.heart(), p.position()) && waits(p, d);
        if (stay == null) {
            if (!near || hush.getGameTime() - GONE.getOrDefault(d, -(long) EMPTY) < EMPTY || !hush.isPositionEntityTicking(BlockPos.containing(at.at(d.at)))) return;
            List<Mob> in = moves(hush, at, d);
            if (in.isEmpty()) return;
            IN.put(d, new Stay(in.getFirst(), in));
            if (d == Den.KO_GUY && stands(hush, at, false)) curtain(hush, at, hush.players());
            return;
        }
        if (here.isEmpty()) {
            // Nobody left there at all.
            stay.all.forEach(m -> m.discard());
            IN.remove(d);
            return;
        }
        if (stay.awake) return;
        boolean wakes = stay.real.getHealth() < stay.real.getMaxHealth();
        for (ServerPlayer p : here) if (!p.gameMode.getGameModeForPlayer().isCreative() && d.room.holds(at.heart(), p.position()) && waits(p, d)) {
            // (It lets them come right up to where there is nothing; but it doesn't wait for ever.)
            wakes |= !(stay.real instanceof Disaster i && i.hides()) || p.distanceTo(stay.real) < 18 || (stay.waited += TICK) > 240;
        }
        if (!wakes) {
            // (One hears him eat from a floor further up.)
            if (d == Den.KO_GUY && hush.getGameTime() % 50 < TICK) hush.playSound(null, stay.real.blockPosition(), ModSounds.get(hush.getRandom().nextInt(3) == 0 ? "ko_guy_chitter" : "ko_guy_chew"), SoundSource.HOSTILE, 1.7f, 0.9f);
            return;
        }
        stay.awake = true;
        switch (stay.real) {
            case Mannequin m -> m.setLifeless(false);
            case Shaggy s -> {
                s.setMinds(true);
                Fx.play(hush, "sh_near", s.getEyePosition(), Vec3.ZERO, 1, s.getId());
            }
            case KoGuy k -> {
                k.setMinds(true);
                Fx.play(hush, "ko_near", k.getEyePosition(), Vec3.ZERO, 1, k.getId());
            }
            case Disaster i -> i.setMinds(true);
            default -> {}
        }
    }

    /** It is in its room: not yet minding anything. The first is the one that counts. */
    private static List<Mob> moves(ServerLevel hush, HushLairs.Place at, Den d) {
        Vec3 p = at.at(d.at);
        switch (d) {
            case MANNEQUIN -> {
                List<Mob> out = new ArrayList<>();
                // In the window and about the shop, one of them another thing altogether.
                int[][] stand = {{3, 6, -4}, {-9, 6, -6}, {-5, 6, -6}, {-1, 6, -6}, {5, 6, -6}, {-1, 6, -1}, {7, 6, 5}, {-9, 6, 2}, {0, 6, 6}, {-4, 6, 9}};
                int real = hush.getRandom().nextInt(6) + 4;
                for (int i = 0; i < stand.length; i++) {
                    double up = stand[i][2] == -6 ? 0.5 : 0;
                    Mannequin m = Mannequin.stands(hush, at.at(new double[] {stand[i][0] + 0.5, stand[i][1] + up, stand[i][2] + 0.5}), stand[i][2] == -6 ? 180 : hush.getRandom().nextFloat() * 360);
                    if (m == null) continue;
                    if (i == real) out.addFirst(m);
                    else out.add(m);
                }
                return out;
            }
            case SHAGGY -> {
                Shaggy s = new Shaggy(ModEntities.SHAGGY, hush);
                // (With its back to the room: it has found something behind the boxes.)
                s.snapTo(p.x, p.y, p.z, 62, 0);
                s.setMinds(false);
                s.setHaunts();
                return hush.addFreshEntity(s) ? List.of(s) : List.of();
            }
            case JOGO, HANAMI, DAGON -> {
                Disaster i = switch (d) {
                    case JOGO -> new Jogo(ModEntities.JOGO, hush);
                    case HANAMI -> new Hanami(ModEntities.HANAMI, hush);
                    default -> new Dagon(ModEntities.DAGON, hush);
                };
                // (Looking the way one comes.)
                i.snapTo(p.x, p.y, p.z, (float) Math.toDegrees(Math.atan2(p.x - at.door().getX(), at.door().getZ() - p.z)), 0);
                i.setMinds(false);
                // (Whoever has never seen it comes into a room with nothing in it.)
                for (ServerPlayer q : hush.players()) if (q.position().distanceTo(p) < ABOUT && waits(q, d) && !Disaster.seen(q, i.element())) i.hide();
                i.home(Vec3.atBottomCenterOf(at.heart()), d == Den.DAGON ? 20 : 24);
                return hush.addFreshEntity(i) ? List.of(i) : List.of();
            }
            default -> {
                KoGuy k = new KoGuy(ModEntities.KO_GUY, hush);
                k.snapTo(p.x, p.y, p.z, 0, 0);
                k.setMinds(false);
                k.setHaunts();
                return hush.addFreshEntity(k) ? List.of(k) : List.of();
            }
        }
    }

    /** For tests and commands: who is in {@code d} now. */
    public static @Nullable Mob in(Den d) {
        Stay s = IN.get(d);
        return s == null ? null : s.real;
    }

    public static boolean awake(Den d) {
        Stay s = IN.get(d);
        return s != null && s.awake;
    }

    // ---------------------------------------------------------------- the stake, and what it holds up

    private static final String DOWN = "meiji_jingumae/stake_broken";

    public static boolean broken(MinecraftServer server) {
        return HushPlaces.so(server, DOWN);
    }

    /** Puts the stake the way it is to be. Whether that was a change. */
    private static boolean stands(ServerLevel hush, HushLairs.Place at, boolean broken) {
        BlockPos p = at.heart().offset(0, -16, 0);
        boolean was = broken(hush.getServer());
        HushPlaces.so(hush.getServer(), DOWN, broken);
        if (hush.isLoaded(p)) {
            BlockState s = hush.getBlockState(p);
            if (!s.is(CurtainStakeBlock.BLOCK) || s.getValue(CurtainStakeBlock.BROKEN) != broken) hush.setBlock(p, CurtainStakeBlock.BLOCK.defaultBlockState().setValue(CurtainStakeBlock.BROKEN, broken), 3);
        }
        return was != broken;
    }

    private static void curtain(ServerLevel hush, HushLairs.Place at, List<ServerPlayer> to) {
        if (hush.getGameTime() % 40 >= TICK && to != hush.players()) return;
        boolean broken = broken(hush.getServer());
        for (ServerPlayer p : to) ServerPlayNetworking.send(p, new HushPayload(broken ? HushPayload.BREAKS : HushPayload.STANDS, at.lair().ordinal(), Vec3.atBottomCenterOf(at.heart())));
    }

    /** {@code p} has had a go at a stake. */
    static void struck(ServerPlayer p, BlockPos pos, BlockState s) {
        if (s.getValue(CurtainStakeBlock.BROKEN) || !(p.level() instanceof ServerLevel level)) return;
        boolean home = Hush.is(level) && HushLairs.all(level).isDone() && HushLairs.find(level, Lair.MEIJI_JINGUMAE).heart().offset(0, -16, 0).equals(pos);
        Vec3 at = Vec3.atBottomCenterOf(pos).add(0, 0.8, 0);
        if (home && !p.gameMode.getGameModeForPlayer().isCreative() && (in(Den.KO_GUY) != null || !beaten(p, Den.KO_GUY.kind))) {
            p.sendOverlayMessage(Component.literal(in(Den.KO_GUY) != null ? "Not while it is being guarded" : "It doesn't give").withStyle(ChatFormatting.GRAY));
            Fx.play(level, "stake_holds", at, Vec3.ZERO, 1, 0);
            return;
        }
        level.setBlock(pos, s.setValue(CurtainStakeBlock.BROKEN, true), 3);
        Fx.play(level, "stake_breaks", at, p.getLookAngle(), 1, 0);
        if (!home) return;
        HushLairs.Place place = HushLairs.find(level, Lair.MEIJI_JINGUMAE);
        stands(level, place, true);
        curtain(level, place, level.players());
        String kit = p.getAttached(ModAttachments.CHARACTER);
        if (kit == null || p.gameMode.getGameModeForPlayer().isCreative() || HushPlaces.so(level.getServer(), mark(p, "stake"))) return;
        remember(p, "stake");
        if (Trees.progress(p, kit) == null) return;
        Trees.insight(p, kit, 2);
        p.sendSystemMessage(Component.literal("The curtain is down. ").withStyle(ChatFormatting.GRAY).append(Component.literal("+2 insight").withStyle(ChatFormatting.AQUA)));
    }

    // ---------------------------------------------------------------- the way there

    /** What one hears of the next place from a long way off, and where it comes from. */
    private static void calls(ServerLevel hush, ServerPlayer p, List<HushLairs.Place> all) {
        int every = JJKConfig.get().lairs.callsEvery * 20;
        if (every <= 0 || !p.gameMode.isSurvival() || !fights(p)) {
            CALLS.remove(p.getUUID());
            return;
        }
        long now = hush.getGameTime(), due = CALLS.computeIfAbsent(p.getUUID(), k -> now + 300);
        if (now < due) return;
        Den d = next(p);
        if (d == null) return;
        HushLairs.Place at = all.get(d.lair.ordinal());
        Vec3 to = Vec3.atCenterOf(at.door()).subtract(p.position());
        double far = to.horizontalDistance();
        boolean in = d.lair == Lair.EMPTY_BUILDING && far < 40;
        // (Inside the building it is the one behind the boxes who calls, for as long as they are there to be found.)
        CALLS.put(p.getUUID(), now + (far < 120 ? every / 2 : every));
        if (Haunts.busy(hush, p) || in(d) != null && awake(d)) return;
        String sound = switch (d) { case MANNEQUIN, SHAGGY -> "lost_child"; case KO_GUY -> "ko_guy_chitter"; case JOGO -> "jogo_laugh"; case HANAMI -> "hanami_voice"; case DAGON -> "dagon_laugh"; };
        Vec3 from = in ? at.at(new double[] {-12, 13, 10.5}) : p.getEyePosition().add(to.multiply(1, 0, 1).normalize().scale(Math.min(far, 22)));
        hush.playSound(null, from.x, from.y, from.z, ModSounds.get(sound), SoundSource.AMBIENT, in ? 2.4f : 1.9f, 1);
        if (!in) p.sendOverlayMessage(Component.literal(switch (d) {
            case MANNEQUIN, SHAGGY -> "Somewhere a child is calling for help";
            case KO_GUY -> "Something is chirring, a long way under the ground";
            case JOGO -> "Somebody is laughing. The air smells of sulphur";
            case HANAMI -> "A voice you can't make out, and understand all the same";
            case DAGON -> "Something very big turns over in its water";
        }).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
    }
}
