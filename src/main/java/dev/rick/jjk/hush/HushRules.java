package dev.rick.jjk.hush;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.RespawnAnchorBlock;

/** What works in the Hush and what doesn't. (Beds: its dimension type. Portals: mixin/hush/HushPortalMixin.) */
public final class HushRules {
    private HushRules() {}

    public static void init() {
        HushItems.init();
        Talisman.init();
        HushGates.init();
        HushPlaces.init();
        dev.rick.jjk.curse.Lairs.init();
        StarCall.init();
        net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents.JOIN.register(StarCall::joined);
        net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents.LEAVE.register(StarCall::left);
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            Talisman.tick(server);
            Curtain.tick(server);
            HushGates.tick(server);
            HushBuilds.tick(server);
            HushPlaces.tick(server);
            StarCall.tick(server);
            if (server.getLevel(Hush.KEY) instanceof net.minecraft.server.level.ServerLevel hush) dev.rick.jjk.bearer.Chamber.tick(hush);
            Seek.tick(server);
            dev.rick.jjk.curse.Lairs.tick(server);
            dev.rick.jjk.curse.Haunts.tick(server);
            dev.rick.jjk.backfire.Trail.tick(server);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            Talisman.clear();
            Curtain.clear();
            HushGates.clear();
            HushBuilds.clear();
            HushPlaces.clear();
            HushLairs.clear();
            dev.rick.jjk.curse.Lairs.clear();
            StarCall.clear();
            dev.rick.jjk.bearer.Chamber.clear();
            Seek.clear();
            dev.rick.jjk.curse.Haunts.clear();
        });
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (!Hush.is(level) || player.isSpectator() || player.isSecondaryUseActive() && !player.getItemInHand(hand).isEmpty()) return InteractionResult.PASS;
            var b = level.getBlockState(hit.getBlockPos()).getBlock();
            if (!(b instanceof EnderChestBlock) && !(b instanceof RespawnAnchorBlock)) return InteractionResult.PASS;
            if (player instanceof ServerPlayer p) p.sendOverlayMessage(Component.translatable("message.jjk.hush.dead"));
            return InteractionResult.SUCCESS;
        });
    }
}
