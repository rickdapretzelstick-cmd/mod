package dev.rick.jjk;

import dev.rick.jjk.command.JJKCommand;
import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.ability.Casters;
import dev.rick.jjk.core.ability.common.GuardDefense;
import dev.rick.jjk.core.character.CharacterService;
import dev.rick.jjk.core.character.Characters;
import dev.rick.jjk.core.combat.CombatEvents;
import dev.rick.jjk.core.defense.Defenses;
import dev.rick.jjk.core.defense.VanillaDamageBridge;
import dev.rick.jjk.core.domain.DomainManager;
import dev.rick.jjk.core.hitbox.HitboxManager;
import dev.rick.jjk.core.net.Network;
import dev.rick.jjk.gojo.GojoCharacter;
import dev.rick.jjk.gojo.InfinityDefense;
import dev.rick.jjk.registry.ModAttachments;
import dev.rick.jjk.registry.ModEntities;
import dev.rick.jjk.registry.ModSounds;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

/** Common (both sides) initialisation. */
public final class Bootstrap {
    private static boolean done;

    private Bootstrap() {}

    public static synchronized void init() {
        if (done) return;
        done = true;
        JJKConfig.load();
        ModSounds.init();
        dev.rick.jjk.registry.ModBlocks.init();
        ModEntities.init();
        ModAttachments.init();
        Network.init();
        dev.rick.jjk.progression.ProgressionBootstrap.init();

        Characters.register(new GojoCharacter());
        Characters.register(new dev.rick.jjk.hakari.HakariCharacter());
        Characters.register(new dev.rick.jjk.yuji.YujiCharacter());
        Characters.register(new dev.rick.jjk.yuta.YutaCharacter());
        Characters.register(new dev.rick.jjk.ryu.RyuCharacter());
        Characters.register(new dev.rick.jjk.miwa.MiwaCharacter());
        Characters.register(new dev.rick.jjk.mahito.MahitoCharacter());
        dev.rick.jjk.yuta.YutaBeamCounter.register();
        dev.rick.jjk.ryu.RyuBeamCounter.register();
        dev.rick.jjk.core.anim.AnimRecovery.init();
        dev.rick.jjk.hakari.HakariCharacter.init();
        Defenses.register(new InfinityDefense());
        Defenses.register(new dev.rick.jjk.hakari.DoorGuardDefense());
        Defenses.register(new dev.rick.jjk.yuji.ManjiKickDefense());
        Defenses.register(new dev.rick.jjk.yuta.OutburstDefense());
        Defenses.register(new dev.rick.jjk.miwa.MiwaDefenses.Parry());
        Defenses.register(new dev.rick.jjk.miwa.AbsoluteDefense());
        Defenses.register(new dev.rick.jjk.miwa.MiwaDefenses.Step());
        Defenses.register(new dev.rick.jjk.miwa.MiwaDefenses.SimpleDomain());
        Defenses.register(new dev.rick.jjk.yuta.ClairvoyanceDefense());
        Defenses.register(new GuardDefense());
        VanillaDamageBridge.init();
        CharacterService.init();
        dev.rick.jjk.firstdeath.Keepsakes.init();
        dev.rick.jjk.guide.GuideBook.init();
        dev.rick.jjk.firstdeath.FirstDeath.init();
        dev.rick.jjk.sanctum.Sanctums.init();
        dev.rick.jjk.hush.HushRules.init();
        dev.rick.jjk.rest.Pulls.init();
        dev.rick.jjk.bearer.Flung.init();
        dev.rick.jjk.curse.Swarms.init();
        dev.rick.jjk.bearer.Bout.init();
        dev.rick.jjk.core.domain.structure.DomainStructures.init();
        dev.rick.jjk.core.world.WorldRestoration.init();
        dev.rick.jjk.core.fx.BlackFlash.init();
        dev.rick.jjk.mahito.Shapes.init();
        dev.rick.jjk.mahito.Worn.init();

        // Anything that locks casting interrupts whatever the entity was doing.
        CombatEvents.STATUS_APPLIED.add((entity, status, ticks) -> {
            if (!status.interruptsCasting) return;
            AbilityCaster c = Casters.getOrNull(entity);
            if (c != null) {
                c.interrupt(status.id);
                c.melee.cancel();
            }
            if (status.locksActions) dev.rick.jjk.core.combat.Combat.state(entity).stopGuard();
        });

        dev.rick.jjk.core.wounds.Wounds.init();
        dev.rick.jjk.core.character.AwakeningGain.init();
        dev.rick.jjk.core.utility.Utilities.init();

        ServerTickEvents.END_LEVEL_TICK.register(level -> {
            // /tick freeze stops JJK too (players still tick while frozen; nothing of ours should).
            if (!level.tickRateManager().runsNormally()) return;
            HitboxManager.tick(level);
            DomainManager.tick(level);
            dev.rick.jjk.hakari.ShutterTrap.tick(level);
            dev.rick.jjk.gojo.UnlimitedPurple.tick(level);
            dev.rick.jjk.util.Crater.tick(level);
            dev.rick.jjk.core.clash.BeamClashManager.tick(level);
            // Last: the edge's neighbour updates and the sampled break effects for everything destroyed this tick.
            dev.rick.jjk.util.Destruction.flush(level);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> dev.rick.jjk.core.clash.BeamClashManager.clear());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            dev.rick.jjk.core.clash.BeamClashManager.clear();
            HitboxManager.clearAll();
            DomainManager.clearAll();
            dev.rick.jjk.hakari.IdleDeathGamble.clearAll();
            dev.rick.jjk.hakari.ShutterTrap.clearAll();
            dev.rick.jjk.gojo.UnlimitedPurple.clearAll();
            dev.rick.jjk.util.Crater.clearAll();
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, ctx, selection) -> JJKCommand.register(dispatcher));
        CommandRegistrationCallback.EVENT.register((dispatcher, ctx, selection) -> dev.rick.jjk.command.TestCommand.register(dispatcher));
        JJK.LOGGER.info("Jujutsu loaded: {} character(s)", Characters.ids().spliterator().getExactSizeIfKnown());
    }
}
