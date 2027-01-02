package dev.rick.jjk.rest;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.anim.Anim;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.firstdeath.FirstDeath;
import dev.rick.jjk.firstdeath.Keepsakes;
import dev.rick.jjk.hush.Hush;
import dev.rick.jjk.hush.HushPlaces;
import dev.rick.jjk.hush.StarCall;
import dev.rick.jjk.registry.ModDamageTypes;
import dev.rick.jjk.sanctum.Sanctums;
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
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Pulling what is on a {@link Rest}'s pedestal out of it (docs/RESTS.md). It takes one's life for as long as one holds on, faster and slower as
 * it likes; the one way not to die of it is to let go. Whoever lets go with hardly anything left gets a {@link Mark}, and after
 * {@link Mark#ALL} of them it gives in.
 *
 * <p>What it takes is counted here, as a share of their whole health, and only taken from them once they let go: nothing that heals, shields or
 * saves anybody else has any part in it.
 */
public final class Pulls {
    /** Let go with no more than this left (two hearts of ten), and it counts. */
    public static final float NEARLY = 0.2f;
    /** What the last of them leaves one with (half a heart of ten). */
    private static final float SPARED = 0.05f;
    /** A hand on it, and not yet pulling: nobody pays for a slip of the finger. */
    private static final int GRIP = 12;
    /** Once it has given in to somebody, how long it takes. */
    private static final int AGAIN = 40;
    /** Ticks without a word from the one holding on. */
    private static final int SILENT = 30;
    private static final double FAR = 3.2, SEEN = 64;

    private static final List<Pull> ALL = new ArrayList<>();
    /** Whoever it has come out for, and whose memory of it is playing: nobody else's until that is over. */
    private static final Map<Rest, UUID> OUT = new HashMap<>();
    private static final Map<UUID, Map<BlockPos, Integer>> TOLD = new HashMap<>();

    private Pulls() {}

    public static final class Pull {
        final ServerPlayer p;
        final ServerLevel level;
        final BlockPos at;
        final Rest rest;
        final int marks;
        final RandomSource rnd = RandomSource.create();
        /** A whole life's share a tick, before it speeds up or slackens. */
        final float base;
        float life = 1, pace = 1;
        int age, heard, until;

        private Pull(ServerPlayer p, BlockPos at, Rest rest) {
            this.p = p;
            this.level = p.level();
            this.at = at;
            this.rest = rest;
            this.marks = Mark.of(p, rest).n();
            base = 1f / (200 + rnd.nextInt(80) - 14 * Math.min(marks, 3));
        }

        float lift() {
            return marks >= Mark.ALL ? 1 - life : 0.35f * (1 - life);
        }

        public float life() {
            return life;
        }

        /** (For the tests: there at once.) */
        public void life(float to) {
            life = to;
            age = Math.max(age, GRIP);
        }
    }

    public static void init() {
        RestBlock.init();
        ServerTickEvents.END_SERVER_TICK.register(Pulls::tick);
        // (Anybody else's blow breaks their hold.)
        ServerLivingEntityEvents.AFTER_DAMAGE.register((e, source, base, taken, blocked) -> {
            Pull q = of(e);
            if (q != null && taken > 0) end(q, true);
        });
        ServerPlayerEvents.LEAVE.register(p -> {
            Pull q = of(p);
            if (q != null) end(q, false);
            TOLD.remove(p.getUUID());
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            ALL.clear();
            OUT.clear();
            TOLD.clear();
        });
    }

    public static @Nullable Pull of(Entity e) {
        for (Pull q : ALL) if (q.p == e) return q;
        return null;
    }

    /** Whether {@code e} is at it, or has just got it out: how they stand is then no left-over of a move ({@code AnimRecovery}). */
    public static boolean busy(Entity e) {
        return of(e) != null || e instanceof ServerPlayer p && OUT.containsValue(p.getUUID()) && StarCall.away(p);
    }

    private static void say(ServerPlayer p, String line) {
        p.sendOverlayMessage(Component.literal(line).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
    }

    // ---------------------------------------------------------------- taking hold

    /** {@code p} puts a hand on what is at {@code at}. Whether they have hold of it. */
    public static boolean take(ServerPlayer p, BlockPos at) {
        if (of(p) != null) return true;
        if (!JJKConfig.get().sanctums.enabled || p.isSpectator() || !p.isAlive() || !Hush.is(p.level()) || Sanctums.playing(p) || StarCall.away(p)) return false;
        Rest r = at(p.level(), at);
        if (r == null) return false;
        String why = why(p, r, at);
        if (why != null) {
            say(p, why);
            return false;
        }
        p.stopRiding();
        p.closeContainer();
        Pull q = new Pull(p, at, r);
        ALL.add(q);
        Anim.play(p, "rest_grip");
        // (Where its memory plays takes a while to be found, the first time.)
        HushPlaces.call(q.level, r.memory);
        tell(q, RestPayload.PULL);
        return true;
    }

    private static @Nullable String why(ServerPlayer p, Rest r, BlockPos at) {
        Mark m = Mark.of(p, r);
        if (!FirstDeath.isNobody(p)) return "It doesn't so much as stir. It isn't for someone who is already a fighter.";
        if (Keepsakes.has(p, r.memory.gives)) return "There is nothing left on it. You are carrying it.";
        if (gone(p.level().getServer(), r)) return "There is nothing on it. Somebody was worthy before you.";
        if (ALL.stream().anyMatch(o -> o.at.equals(at))) return "Somebody else has their hand on it.";
        if (m.cold(p)) return JJKConfig.get().sanctums.markRestMinutes < 0 ? "It has gone cold. It won't stir before tomorrow." : "It has gone cold. Give it a while.";
        if (m.n() < Mark.WHOLE && p.getHealth() < p.getMaxHealth() - 0.01f) return "You haven't the life to spare. Come back unhurt.";
        return null;
    }

    private static boolean gone(MinecraftServer server, Rest r) {
        return OUT.containsKey(r) || HushPlaces.given(server, r.memory);
    }

    /** Which of them the pedestal at {@code at} belongs to. */
    private static @Nullable Rest at(ServerLevel hush, BlockPos at) {
        if (!hush.getBlockState(at).is(RestBlock.BLOCK)) return null;
        for (HushPlaces.Place o : HushPlaces.all(hush).getNow(List.of())) if (o.rest() != null && o.rest().pedestal(o.heart()).equals(at)) return o.rest();
        return null;
    }

    /** What their own game says: still holding on, or not. */
    public static void hold(ServerPlayer p, boolean on) {
        Pull q = of(p);
        if (q == null) return;
        if (on) q.heard = q.age;
        else end(q, true);
    }

    // ---------------------------------------------------------------- once a tick

    private static void tick(MinecraftServer server) {
        for (Pull q : List.copyOf(ALL)) step(q);
        OUT.entrySet().removeIf(e -> !(server.getPlayerList().getPlayer(e.getValue()) instanceof ServerPlayer p) || !StarCall.away(p));
        ServerLevel hush = server.getLevel(Hush.KEY);
        if (hush != null && server.getTickCount() % 10 == 0) lies(hush);
    }

    private static void step(Pull q) {
        if (!ALL.contains(q)) return;
        ServerPlayer p = q.p;
        q.age++;
        if (!p.isAlive() || p.isRemoved() || p.level() != q.level) {
            end(q, false);
            return;
        }
        if (q.age - q.heard > SILENT || p.position().distanceTo(Vec3.atBottomCenterOf(q.at)) > FAR || !q.level.getBlockState(q.at).is(RestBlock.BLOCK)) {
            end(q, true);
            return;
        }
        Combat.state(p).set(CombatStatus.REACHING, 4);
        p.resetFallDistance();
        if (q.marks >= Mark.WHOLE) {
            q.life = 1 - 0.9f * q.age / AGAIN;
            if (q.age >= AGAIN) out(q);
            else if (q.age % 2 == 0) tell(q, RestPayload.PULL);
            return;
        }
        if (q.age == GRIP) Anim.play(p, "rest_pull");
        if (q.age < GRIP) return;
        if (q.age >= q.until) {
            // Never the same pace for long, and never the one it was: nobody gets through this by counting.
            float was = q.pace;
            do q.pace = q.rnd.nextInt(5) == 0 ? 0.2f + 0.15f * q.rnd.nextFloat() : 0.55f + 1.65f * q.rnd.nextFloat(); while (Math.abs(was - q.pace) < 0.35f);
            q.until = q.age + 7 + q.rnd.nextInt(26);
        }
        // (Near the end it can still surprise them, but not take all that is left between two beats of a heart.)
        float pace = q.life < 0.3f ? Mth.clamp(q.pace, 0.4f, 1.45f) : q.pace;
        q.life -= q.base * pace * (0.8f + 0.5f * (1 - q.life));
        if (q.marks >= Mark.ALL) {
            if (q.age % 20 == 0) StarCall.ahead(p, q.rest.memory);
            if (q.life <= SPARED) {
                out(q);
                return;
            }
        } else if (q.life <= 0) {
            die(q);
            return;
        }
        if (q.age % 2 == 0) tell(q, RestPayload.PULL);
    }

    // ---------------------------------------------------------------- how it ends

    /** They have let go. {@code there}: they are still there to be told. */
    private static void end(Pull q, boolean there) {
        if (!ALL.remove(q)) return;
        boolean counts = q.life <= NEARLY && q.marks < Mark.ALL;
        free(q);
        if (q.marks < Mark.WHOLE) pay(q, Math.max(SPARED, q.life));
        if (counts) Mark.set(q.p, q.rest, q.marks + 1, true);
        tell(q, counts ? RestPayload.MARKED : RestPayload.LET_GO);
        if (!there || !q.p.isAlive()) return;
        Anim.play(q.p, counts ? "rest_marked" : q.age < GRIP ? "" : "rest_slip");
        if (counts) say(q.p, switch (q.marks) {
            case 0 -> "It has burned something into your hand. It sits a little looser.";
            case 1 -> "A second mark. It knows your grip now.";
            default -> "The third. It will come, if you don't let go again.";
        });
        else if (q.age >= GRIP && q.marks < Mark.WHOLE) say(q.p, "You let go too soon. It never noticed you.");
    }

    private static void free(Pull q) {
        Combat.state(q.p).set(CombatStatus.REACHING, 0);
    }

    /** What it took is gone for good now; {@code left}: how much of them there still is. */
    private static void pay(Pull q, float left) {
        if (q.p.gameMode.getGameModeForPlayer().isCreative() || q.age < GRIP) return;
        q.p.setHealth(Math.min(q.p.getHealth(), Math.max(1, left * q.p.getMaxHealth())));
    }

    private static void die(Pull q) {
        ALL.remove(q);
        q.life = 0;
        free(q);
        if (q.marks > 0) Mark.set(q.p, q.rest, q.marks - 1, false);
        tell(q, RestPayload.DIED);
        Anim.stop(q.p);
        // (Who can't die has only lost a mark by it.)
        if (!q.p.gameMode.getGameModeForPlayer().isCreative())
            q.p.hurtServer(q.level, ModDamageTypes.source(q.level, ModDamageTypes.HELD_ON, null, null), Float.MAX_VALUE);
    }

    private static void out(Pull q) {
        ALL.remove(q);
        free(q);
        if (q.marks < Mark.WHOLE) pay(q, SPARED);
        Mark.set(q.p, q.rest, Mark.WHOLE, false);
        Anim.play(q.p, "rest_out");
        OUT.put(q.rest, q.p.getUUID());
        tell(q, RestPayload.OUT);
        StarCall.remember(q.p, q.rest.memory);
    }

    // ---------------------------------------------------------------- who is told

    private static void tell(Pull q, int kind) {
        RestPayload r = new RestPayload(kind, q.at, q.rest.ordinal(), q.p.getId(), q.marks, q.life, q.lift());
        Set<ServerPlayer> to = new HashSet<>(q.level.players());
        to.add(q.p);
        for (ServerPlayer o : to) if (o == q.p || o.level() == q.level && o.position().distanceToSqr(Vec3.atCenterOf(q.at)) < SEEN * SEEN) ServerPlayNetworking.send(o, r);
    }

    /** How each of them lies there, for everybody near: that is different for everyone. */
    private static void lies(ServerLevel hush) {
        for (HushPlaces.Place o : HushPlaces.all(hush).getNow(List.of())) {
            if (o.rest() == null) continue;
            BlockPos at = o.rest().pedestal(o.heart());
            for (ServerPlayer p : hush.players()) {
                Map<BlockPos, Integer> told = TOLD.computeIfAbsent(p.getUUID(), k -> new HashMap<>());
                Integer now = null;
                if (p.position().distanceToSqr(Vec3.atCenterOf(at)) < SEEN * SEEN) {
                    Mark m = Mark.of(p, o.rest());
                    now = m.n() + (gone(hush.getServer(), o.rest()) ? RestPayload.GONE : m.cold(p) ? RestPayload.COLD : RestPayload.FULL);
                }
                if (Objects.equals(told.get(at), now)) continue;
                if (now == null) told.remove(at);
                else {
                    told.put(at, now);
                    ServerPlayNetworking.send(p, new RestPayload(RestPayload.LIES, at, o.rest().ordinal(), 0, now, 1, 0));
                }
            }
        }
    }
}
