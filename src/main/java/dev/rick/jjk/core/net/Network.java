package dev.rick.jjk.core.net;

import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.ability.AbilitySlot;
import dev.rick.jjk.core.ability.Casters;
import dev.rick.jjk.core.combat.melee.MeleeSystem;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/** Payload registration and server-side input handling. */
public final class Network {
    private Network() {}

    public static void init() {
        var c2s = PayloadTypeRegistry.serverboundPlay();
        c2s.register(MeleeInputPayload.TYPE, MeleeInputPayload.CODEC);
        c2s.register(AbilityInputPayload.TYPE, AbilityInputPayload.CODEC);
        c2s.register(ClashInputPayload.TYPE, ClashInputPayload.CODEC);
        c2s.register(CharacterSelectPayload.TYPE, CharacterSelectPayload.CODEC);
        c2s.register(dev.rick.jjk.progression.tree.TreeLearnPayload.TYPE, dev.rick.jjk.progression.tree.TreeLearnPayload.CODEC);
        c2s.register(MovesetSwitchPayload.TYPE, MovesetSwitchPayload.CODEC);
        c2s.register(CombatModePayload.TYPE, CombatModePayload.CODEC);
        c2s.register(UtilityInputPayload.TYPE, UtilityInputPayload.CODEC);
        c2s.register(RhythmInputPayload.TYPE, RhythmInputPayload.CODEC);
        c2s.register(BeamClashInputPayload.TYPE, BeamClashInputPayload.CODEC);

        c2s.register(dev.rick.jjk.firstdeath.FirstDeathAnswerPayload.TYPE, dev.rick.jjk.firstdeath.FirstDeathAnswerPayload.CODEC);

        c2s.register(dev.rick.jjk.mahito.SoulWheelPayload.TYPE, dev.rick.jjk.mahito.SoulWheelPayload.CODEC);
        c2s.register(dev.rick.jjk.sanctum.SanctumPayload.Skip.TYPE, dev.rick.jjk.sanctum.SanctumPayload.Skip.CODEC);
        c2s.register(dev.rick.jjk.rest.RestPayload.Hold.TYPE, dev.rick.jjk.rest.RestPayload.Hold.CODEC);

        c2s.register(dev.rick.jjk.hush.HushPayload.Pick.TYPE, dev.rick.jjk.hush.HushPayload.Pick.CODEC);

        var s2c = PayloadTypeRegistry.clientboundPlay();
        s2c.register(dev.rick.jjk.hush.HushPayload.Way.TYPE, dev.rick.jjk.hush.HushPayload.Way.CODEC);
        s2c.register(dev.rick.jjk.hush.HushPayload.Ask.TYPE, dev.rick.jjk.hush.HushPayload.Ask.CODEC);
        s2c.register(dev.rick.jjk.hush.HushPayload.TYPE, dev.rick.jjk.hush.HushPayload.CODEC);
        s2c.register(dev.rick.jjk.hush.HushPayload.Gates.TYPE, dev.rick.jjk.hush.HushPayload.Gates.CODEC);
        s2c.register(dev.rick.jjk.sanctum.SanctumPayload.TYPE, dev.rick.jjk.sanctum.SanctumPayload.CODEC);
        s2c.register(dev.rick.jjk.bearer.ChamberPayload.TYPE, dev.rick.jjk.bearer.ChamberPayload.CODEC);
        s2c.register(dev.rick.jjk.rest.RestPayload.TYPE, dev.rick.jjk.rest.RestPayload.CODEC);
        s2c.register(dev.rick.jjk.firstdeath.FirstDeathPayload.TYPE, dev.rick.jjk.firstdeath.FirstDeathPayload.CODEC);
        s2c.register(dev.rick.jjk.mahito.TransfigurePayload.TYPE, dev.rick.jjk.mahito.TransfigurePayload.CODEC);
        s2c.register(ScopeViewPayload.TYPE, ScopeViewPayload.CODEC);
        s2c.register(RifleStatePayload.TYPE, RifleStatePayload.CODEC);
        s2c.register(FxPayload.TYPE, FxPayload.CODEC);
        s2c.register(GojoGrabPayload.TYPE, GojoGrabPayload.CODEC);
        s2c.register(CameraPayload.TYPE, CameraPayload.CODEC);
        s2c.register(AnimPayload.TYPE, AnimPayload.CODEC);
        s2c.register(StatusPayload.TYPE, StatusPayload.CODEC);
        s2c.register(CastPayload.TYPE, CastPayload.CODEC);
        s2c.register(ComboPayload.TYPE, ComboPayload.CODEC);
        s2c.register(CasterSyncPayload.TYPE, CasterSyncPayload.CODEC);
        s2c.register(DomainPayload.TYPE, DomainPayload.CODEC);
        s2c.register(ClashStartPayload.TYPE, ClashStartPayload.CODEC);
        s2c.register(ClashUpdatePayload.TYPE, ClashUpdatePayload.CODEC);
        s2c.register(ClashEndPayload.TYPE, ClashEndPayload.CODEC);
        s2c.register(DomainCinematicPayload.TYPE, DomainCinematicPayload.CODEC);
        s2c.register(DomainCounterPayload.TYPE, DomainCounterPayload.CODEC);
        s2c.register(GamblePayload.TYPE, GamblePayload.CODEC);
        s2c.register(YutaPayload.TYPE, YutaPayload.CODEC);
        s2c.register(BeamCounterPayload.TYPE, BeamCounterPayload.CODEC);
        s2c.register(RyuPayload.TYPE, RyuPayload.CODEC);
        s2c.register(BeamClashStatePayload.TYPE, BeamClashStatePayload.CODEC);
        s2c.register(BeamClashCheckPayload.TYPE, BeamClashCheckPayload.CODEC);
        s2c.register(BeamClashJudgePayload.TYPE, BeamClashJudgePayload.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(dev.rick.jjk.firstdeath.FirstDeathAnswerPayload.TYPE, (p, ctx) ->
                dev.rick.jjk.firstdeath.FirstDeath.answer(ctx.player(), p.thought()));
        ServerPlayNetworking.registerGlobalReceiver(dev.rick.jjk.hush.HushPayload.Pick.TYPE, (p, ctx) -> dev.rick.jjk.hush.Seek.pick(ctx.player(), p.id()));
        ServerPlayNetworking.registerGlobalReceiver(dev.rick.jjk.mahito.SoulWheelPayload.TYPE, (p, ctx) -> dev.rick.jjk.mahito.Shapes.handle(ctx.player(), p));
        ServerPlayNetworking.registerGlobalReceiver(dev.rick.jjk.rest.RestPayload.Hold.TYPE, (p, ctx) -> dev.rick.jjk.rest.Pulls.hold(ctx.player(), p.on()));
        ServerPlayNetworking.registerGlobalReceiver(dev.rick.jjk.sanctum.SanctumPayload.Skip.TYPE, (p, ctx) ->
                dev.rick.jjk.sanctum.Sanctums.skip(ctx.player()));
        ServerPlayNetworking.registerGlobalReceiver(dev.rick.jjk.progression.tree.TreeLearnPayload.TYPE, (p, ctx) -> {
            if (p.node().isEmpty()) {
                dev.rick.jjk.progression.tree.Trees.over(ctx.player(), p.kit());
                return;
            }
            String why = dev.rick.jjk.progression.tree.Trees.learn(ctx.player(), p.kit(), p.node());
            if (why != null) ctx.player().sendOverlayMessage(net.minecraft.network.chat.Component.literal(why).withStyle(net.minecraft.ChatFormatting.GRAY));
        });
        ServerPlayNetworking.registerGlobalReceiver(MovesetSwitchPayload.TYPE, (p, ctx) ->
                dev.rick.jjk.progression.tool.kit.CursedKits.switchMoveset(ctx.player()));
        ServerPlayNetworking.registerGlobalReceiver(CombatModePayload.TYPE, (p, ctx) ->
                dev.rick.jjk.progression.tool.kit.CursedKits.setCombatMode(ctx.player(), p.on()));
        ServerPlayNetworking.registerGlobalReceiver(UtilityInputPayload.TYPE, (p, ctx) ->
                dev.rick.jjk.core.utility.Utilities.input(ctx.player(), p.slot(), p.pressed()));
        ServerPlayNetworking.registerGlobalReceiver(MeleeInputPayload.TYPE, (p, ctx) -> {
            ServerPlayer player = ctx.player();
            // (TAP was the survival system's bind tap: archived, nothing answers it.)
            if (p.kind() == MeleeInputPayload.TAP) return;
            AbilityCaster caster = Casters.armed(player);
            if (caster == null) return;
            MeleeSystem.handleInput(player, caster, p.kind(), p.flags(), p.targetHint());
        });
        ServerPlayNetworking.registerGlobalReceiver(AbilityInputPayload.TYPE, (p, ctx) -> {
            ServerPlayer player = ctx.player();
            AbilityCaster caster = Casters.armed(player);
            AbilitySlot slot = AbilitySlot.byIndex(p.slot());
            if (caster == null || slot == null) return;
            Entity hint = p.targetHint() >= 0 ? player.level().getEntity(p.targetHint()) : null;
            if (hint != null && hint.distanceToSqr(player) > 64 * 64) hint = null;
            caster.input(slot, p.pressed(), Mth.clamp(p.forward(), -1f, 1f), Mth.clamp(p.strafe(), -1f, 1f), hint);
        });
        ServerPlayNetworking.registerGlobalReceiver(CharacterSelectPayload.TYPE, (p, ctx) -> {
            String why = dev.rick.jjk.core.character.CharacterService.menuLocked(ctx.player()) ? "Your first death decides who you are. Carry a fighter's item."
                    : dev.rick.jjk.core.character.CharacterService.select(ctx.player(), p.character());
            var c = dev.rick.jjk.core.character.Characters.get(p.character());
            ctx.player().sendOverlayMessage(why != null
                    ? net.minecraft.network.chat.Component.literal(why).withStyle(net.minecraft.ChatFormatting.RED)
                    : net.minecraft.network.chat.Component.literal(c == null ? "No character" : c.displayName() + " — " + c.title())
                            .withStyle(net.minecraft.ChatFormatting.AQUA));
        });
        ServerPlayNetworking.registerGlobalReceiver(RhythmInputPayload.TYPE, (p, ctx) ->
                dev.rick.jjk.hakari.RhythmAbility.input(ctx.player(), p.time()));
        ServerPlayNetworking.registerGlobalReceiver(ClashInputPayload.TYPE, (p, ctx) ->
                dev.rick.jjk.core.domain.clash.ClashManager.input(ctx.player(), p.session(), p.lane(), p.time()));
        ServerPlayNetworking.registerGlobalReceiver(BeamClashInputPayload.TYPE, (p, ctx) ->
                dev.rick.jjk.core.clash.BeamClashManager.input(ctx.player(), p.session(), p.check(), p.elapsedMs()));
    }
}

