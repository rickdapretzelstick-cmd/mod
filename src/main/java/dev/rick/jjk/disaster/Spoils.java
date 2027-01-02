package dev.rick.jjk.disaster;

import dev.rick.jjk.JJK;
import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.curse.Lair;
import dev.rick.jjk.firstdeath.FirstDeath;
import dev.rick.jjk.registry.ModAttachments;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

import java.util.ArrayList;
import java.util.List;

/** What there is to be had of a disaster beaten where it lives: a heart more, for good, whoever one is by then. One for each of the three. */
public final class Spoils {
    private static final Identifier ID = JJK.id("disasters_beaten");
    /** Who was this near had a part in it. */
    private static final double PART = 48;

    private Spoils() {}

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 20 == 0) for (ServerPlayer p : server.getPlayerList().getPlayers()) keeps(p);
        });
    }

    public static List<String> of(ServerPlayer p) {
        return p.getAttachedOrElse(ModAttachments.DISASTERS, List.of());
    }

    public static void won(ServerLevel level, Disaster it, Lair.Den den) {
        for (ServerPlayer p : List.copyOf(level.players())) {
            if (p.distanceTo(it) > PART || !p.isAlive() || p.isSpectator() || p.gameMode.getGameModeForPlayer().isCreative() || FirstDeath.isNobody(p)) continue;
            dev.rick.jjk.curse.Lairs.remember(p, den.kind);
            List<String> had = of(p);
            if (had.contains(it.element().id)) continue;
            List<String> now = new ArrayList<>(had);
            now.add(it.element().id);
            p.setAttached(ModAttachments.DISASTERS, List.copyOf(now));
            keeps(p);
            int more = JJKConfig.get().disasters.hearts;
            p.heal(more * 2);
            if (more > 0) p.sendSystemMessage(it.getType().getDescription().copy().append(" is beaten. ").withStyle(ChatFormatting.GRAY)
                    .append(Component.literal(more == 1 ? "+1 heart, for good" : "+" + more + " hearts, for good").withStyle(ChatFormatting.RED)));
        }
    }

    /** As many hearts more as they have earned. */
    static void keeps(ServerPlayer p) {
        var health = p.getAttribute(Attributes.MAX_HEALTH);
        if (health == null) return;
        double due = of(p).size() * 2.0 * Math.max(0, JJKConfig.get().disasters.hearts);
        AttributeModifier has = health.getModifier(ID);
        if (has == null ? due == 0 : has.amount() == due) return;
        health.removeModifier(ID);
        if (due > 0) health.addTransientModifier(new AttributeModifier(ID, due, AttributeModifier.Operation.ADD_VALUE));
        if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
    }
}
