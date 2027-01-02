package dev.rick.jjk.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.ability.Casters;
import dev.rick.jjk.core.character.CharacterService;
import dev.rick.jjk.core.character.Characters;
import dev.rick.jjk.core.character.JJKCharacter;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatState;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.domain.DomainInstance;
import dev.rick.jjk.core.domain.DomainManager;
import dev.rick.jjk.entity.TrainingDummy;
import dev.rick.jjk.registry.ModEntities;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * /jjk: test and admin commands.
 * <pre>
 * /jjk character <id|none> [targets]   become a character (gojo, hakari); admin override, skips the switching rules
 * /jjk nocooldown <true|false>         no cooldowns or energy costs for yourself
 * /jjk reset                           refill energy, clear cooldowns and statuses
 * /jjk energy <amount>                 set cursed energy
 * /jjk awakening <amount>|end          set the Awakening meter / leave Awakening
 * /jjk dummy [stand|jump|fight] [n]    spawn training dummies in front of you
 * /jjk arena                           build a flat test arena with dummies around you
 * /jjk domain cancel                   collapse your domain (or all domains with "all")
 * /jjk status [target]                 print combat statuses
 * /jjk hush [gate]                   to the same spot in the Hush, or back; in it, to the nearest standing gate
 * /jjk hush refresh <blocks>         what is copied there within so many blocks is made anew
 * /jjk place                          to the fighter's place that stands nearest in the Hush
 * /jjk sanctum <name> return           what it keeps (one to a world) is there again
 * /jjk sanctum <name> [play]         builds one to the south of you / plays its scene
 * /jjk firstdeath [on|off]            whether a first death makes you a fighter; says where you stand
 * /jjk firstdeath again [players]      back to no fighter: the next blow that would kill you is a first death
 * /jjk tree start [insight]           your fighter from the beginning: two moves, and so much insight
 * /jjk tree insight <n>               so much more insight (or less)
 * /jjk tree all                       everything your fighter has, as if there were no tree
 * /jjk config reload                   reload config/jjk.json
 * </pre>
 */
public final class JJKCommand {
    private JJKCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("jjk").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("character")
                        .then(Commands.argument("id", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(concat(Characters.ids(), "none"), b))
                                .executes(c -> character(c, List.of(c.getSource().getPlayerOrException())))
                                .then(Commands.argument("targets", EntityArgument.entities())
                                        .executes(c -> character(c, EntityArgument.getEntities(c, "targets").stream()
                                                .filter(e -> e instanceof LivingEntity).map(e -> (LivingEntity) e).toList())))))
                .then(Commands.literal("nocooldown")
                        .then(Commands.argument("on", BoolArgumentType.bool()).executes(c -> {
                            AbilityCaster caster = Casters.get(c.getSource().getPlayerOrException());
                            caster.setNoCost(BoolArgumentType.getBool(c, "on"));
                            caster.resetCooldowns();
                            c.getSource().sendSuccess(() -> Component.literal("No cooldown/cost: " + caster.noCost()), false);
                            return 1;
                        })))
                .then(Commands.literal("reset").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    AbilityCaster caster = Casters.get(p);
                    caster.resetCooldowns();
                    dev.rick.jjk.core.utility.Utilities.reset(p);
                    caster.setEnergy(caster.maxEnergy());
                    Combat.state(p).clearAll();
                    Combat.state(p).markDirty();
                    c.getSource().sendSuccess(() -> Component.literal("Reset energy, cooldowns and statuses"), false);
                    return 1;
                }))
                .then(Commands.literal("energy")
                        .then(Commands.argument("amount", FloatArgumentType.floatArg(0)).executes(c -> {
                            Casters.get(c.getSource().getPlayerOrException()).setEnergy(FloatArgumentType.getFloat(c, "amount"));
                            return 1;
                        })))
                .then(Commands.literal("awakening")
                        .then(Commands.argument("amount", FloatArgumentType.floatArg(0)).executes(c -> {
                            Casters.get(c.getSource().getPlayerOrException()).setAwakening(FloatArgumentType.getFloat(c, "amount"));
                            return 1;
                        }))
                        .then(Commands.literal("end").executes(c -> {
                            Casters.get(c.getSource().getPlayerOrException()).endAwakening("command");
                            return 1;
                        })))
                .then(Commands.literal("dummy")
                        .executes(c -> dummy(c, TrainingDummy.Mode.STAND, 1))
                        .then(Commands.literal("domain")
                                .then(Commands.argument("domain", StringArgumentType.word())
                                        .suggests((c, b) -> SharedSuggestionProvider.suggest(List.of("void", "idg", "shrine", "love", "moon"), b))
                                        .executes(c -> dummyDomain(c, 0.8f))
                                        .then(Commands.argument("skill", FloatArgumentType.floatArg(0, 1))
                                                .executes(c -> dummyDomain(c, FloatArgumentType.getFloat(c, "skill"))))))
                        .then(Commands.argument("mode", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(List.of("stand", "jump", "fight"), b))
                                .executes(c -> dummy(c, mode(c), 1))
                                .then(Commands.argument("count", IntegerArgumentType.integer(1, 16))
                                        .executes(c -> dummy(c, mode(c), IntegerArgumentType.getInteger(c, "count"))))))
                // The Mannequin in front of you, among so many dummies (dev.rick.jjk.curse.Mannequin).
                .then(Commands.literal("mannequin").executes(c -> mannequin(c, 5))
                        .then(Commands.literal("come").executes(c -> dev.rick.jjk.curse.Swarms.come(c.getSource().getPlayerOrException(), true) ? 1 : 0))
                        .then(Commands.argument("dummies", IntegerArgumentType.integer(0, 12)).executes(c -> mannequin(c, IntegerArgumentType.getInteger(c, "dummies")))))
                // A swarm of Fly Heads in front of you (dev.rick.jjk.curse.FlyHead).
                .then(Commands.literal("flies").executes(c -> flies(c, 6))
                        // (As they come in the Hush: from behind, a little way off.)
                        .then(Commands.literal("come").executes(c -> dev.rick.jjk.curse.Swarms.come(c.getSource().getPlayerOrException()) ? 1 : 0))
                        .then(Commands.argument("count", IntegerArgumentType.integer(1, 24)).executes(c -> flies(c, IntegerArgumentType.getInteger(c, "count")))))
                .then(Commands.literal("arena").executes(JJKCommand::arena))
                // The standalone impact kit (docs/RIKA_ANIMS_AND_IMPACT_KIT_PROMPT.md): plays a style where you look.
                .then(Commands.literal("vfx")
                        .then(Commands.argument("style", com.mojang.brigadier.arguments.StringArgumentType.word())
                                .suggests((c, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(VFX_STYLES, b))
                                .executes(c -> vfx(c, "white", 1f))
                                .then(Commands.argument("palette", com.mojang.brigadier.arguments.StringArgumentType.word())
                                        .suggests((c, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(VFX_PALETTES, b))
                                        .executes(c -> vfx(c, com.mojang.brigadier.arguments.StringArgumentType.getString(c, "palette"), 1f))
                                        .then(Commands.argument("scale", com.mojang.brigadier.arguments.FloatArgumentType.floatArg(0.3f, 4f))
                                                .executes(c -> vfx(c, com.mojang.brigadier.arguments.StringArgumentType.getString(c, "palette"),
                                                        com.mojang.brigadier.arguments.FloatArgumentType.getFloat(c, "scale")))))))
                .then(Commands.literal("restore")
                        .then(Commands.literal("status").executes(c -> {
                            int n = dev.rick.jjk.core.world.WorldRestoration.pending(c.getSource().getLevel());
                            c.getSource().sendSuccess(() -> Component.literal(n + " damaged positions waiting to be restored"), false);
                            return n;
                        }))
                        .then(Commands.literal("now").executes(c -> {
                            int n = dev.rick.jjk.core.world.WorldRestoration.restoreAllNow(c.getSource().getLevel());
                            c.getSource().sendSuccess(() -> Component.literal("Restored " + n + " damaged positions"), true);
                            return n;
                        }))
                        .then(Commands.literal("forget").executes(c -> {
                            int n = dev.rick.jjk.core.world.WorldRestoration.forgetAll(c.getSource().getLevel());
                            c.getSource().sendSuccess(() -> Component.literal("Forgot " + n + " pending restorations (damage is now permanent)"), true);
                            return n;
                        })))
                .then(Commands.literal("domain")
                        .then(Commands.literal("cancel").executes(c -> {
                            DomainInstance dom = DomainManager.ownedBy(c.getSource().getPlayerOrException());
                            if (dom != null) DomainManager.cancel(dom, DomainInstance.EndReason.CANCELLED);
                            return dom != null ? 1 : 0;
                        }).then(Commands.literal("all").executes(c -> {
                            int n = 0;
                            for (DomainInstance dom : List.copyOf(DomainManager.all(c.getSource().getLevel()))) {
                                DomainManager.cancel(dom, DomainInstance.EndReason.CANCELLED);
                                n++;
                            }
                            int count = n;
                            c.getSource().sendSuccess(() -> Component.literal("Cancelled " + count + " domain(s)"), false);
                            return n;
                        }))))
                .then(Commands.literal("status")
                        .executes(c -> status(c, c.getSource().getPlayerOrException()))
                        .then(Commands.argument("target", EntityArgument.entity())
                                .executes(c -> status(c, EntityArgument.getEntity(c, "target") instanceof LivingEntity l ? l : null))))
                .then(Commands.literal("firstdeath")
                        .executes(c -> {
                            ServerPlayer p = c.getSource().getPlayer();
                            boolean on = JJKConfig.get().firstDeath.enabled;
                            c.getSource().sendSuccess(() -> Component.literal("First death is " + (on ? "on" : "off") + (p == null ? "." : on
                                    && dev.rick.jjk.firstdeath.FirstDeath.isNobody(p) ? ". Yours is still to come." : on ? ". You already have a fighter (/jjk firstdeath again)." : ".")), false);
                            return on ? 1 : 0;
                        })
                        .then(Commands.literal("on").executes(c -> firstDeath(c, true)))
                        .then(Commands.literal("off").executes(c -> firstDeath(c, false)))
                        .then(Commands.literal("again")
                                .executes(c -> firstDeathAgain(c, List.of(c.getSource().getPlayerOrException())))
                                .then(Commands.argument("players", EntityArgument.players())
                                        .executes(c -> firstDeathAgain(c, EntityArgument.getPlayers(c, "players"))))))
                .then(Commands.literal("hush").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    if (!JJKConfig.get().hush.enabled || dev.rick.jjk.hush.Hush.cross(p) == null) {
                        c.getSource().sendFailure(Component.literal("There is no Hush in this world"));
                        return 0;
                    }
                    return 1;
                }).then(Commands.literal("refresh").then(Commands.argument("blocks", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, 5000)).executes(c -> {
                    var hush = c.getSource().getServer().getLevel(dev.rick.jjk.hush.Hush.KEY);
                    if (hush == null) return 0;
                    int n = dev.rick.jjk.hush.HushBuilds.forget(hush, BlockPos.containing(c.getSource().getPosition()), com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "blocks"));
                    c.getSource().sendSuccess(() -> Component.literal(n + " chunks of the Hush will be made anew once nobody has been near for two minutes"), true);
                    return n;
                }))).then(Commands.literal("gate").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    if (!dev.rick.jjk.hush.Hush.is(p.level())) {
                        c.getSource().sendFailure(Component.literal("There are gates only in the Hush"));
                        return 0;
                    }
                    var g = dev.rick.jjk.hush.HushGates.near(p.level(), p.position()).getFirst();
                    boolean x = g.axis() == net.minecraft.core.Direction.Axis.X;
                    p.teleportTo(p.level(), g.at().getX() + (x ? 0.5 : 3.5), g.at().getY(), g.at().getZ() + (x ? 3.5 : 0.5), java.util.Set.of(), x ? 180 : 90, -20, true);
                    return 1;
                })))
                // The awakening that goes wrong, whether it is due or not.
                .then(Commands.literal("backfire").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    if (dev.rick.jjk.backfire.Backfire.start(dev.rick.jjk.core.ability.Casters.get(p))) return 1;
                    c.getSource().sendFailure(Component.literal("Pick a fighter first (/jjk character), and not while awakened"));
                    return 0;
                }))
                .then(Commands.literal("tree")
                        .then(Commands.literal("start").executes(c -> tree(c, true, 0))
                                .then(Commands.argument("insight", IntegerArgumentType.integer(0, 999)).executes(c -> tree(c, true, IntegerArgumentType.getInteger(c, "insight")))))
                        .then(Commands.literal("insight").then(Commands.argument("n", IntegerArgumentType.integer(-999, 999))
                                .executes(c -> tree(c, false, IntegerArgumentType.getInteger(c, "n")))))
                        .then(Commands.literal("all").executes(c -> {
                            ServerPlayer p = c.getSource().getPlayerOrException();
                            dev.rick.jjk.progression.tree.Trees.all(p, p.getAttachedOrElse(dev.rick.jjk.registry.ModAttachments.CHARACTER, ""));
                            c.getSource().sendSuccess(() -> Component.literal("All of it is yours."), false);
                            return 1;
                        })))
                .then(Commands.literal("sanctum")
                        .then(Commands.argument("name", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(java.util.Arrays.stream(dev.rick.jjk.sanctum.Sanctum.values()).map(s -> s.id), b))
                                .executes(c -> sanctum(c, false))
                                .then(Commands.literal("play").executes(c -> sanctum(c, true)))
                                .then(Commands.literal("return").executes(c -> {
                                    var s = dev.rick.jjk.sanctum.Sanctum.byId(StringArgumentType.getString(c, "name"));
                                    if (s == null) return 0;
                                    dev.rick.jjk.hush.HushPlaces.giveBack(c.getSource().getServer(), s);
                                    c.getSource().sendSuccess(() -> Component.literal(s.title + " has its " + s.gives.id + " item again"), true);
                                    return 1;
                                }))))
                .then(Commands.literal("place").executes(c -> place(c, null))
                        .then(Commands.argument("name", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(java.util.stream.Stream.concat(java.util.Arrays.stream(dev.rick.jjk.sanctum.Sanctum.values()).map(v -> v.id), java.util.stream.Stream.concat(java.util.Arrays.stream(dev.rick.jjk.rest.Rest.values()).map(v -> v.id), java.util.Arrays.stream(dev.rick.jjk.curse.Lair.values()).map(v -> v.id))), b))
                                .executes(c -> place(c, StringArgumentType.getString(c, "name")))))
                .then(Commands.literal("marks").then(Commands.argument("name", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(java.util.Arrays.stream(dev.rick.jjk.rest.Rest.values()).map(v -> v.id), b))
                        .then(Commands.argument("n", IntegerArgumentType.integer(0, dev.rick.jjk.rest.Mark.ALL)).executes(c -> {
                            for (var r : dev.rick.jjk.rest.Rest.values()) if (r.id.equals(StringArgumentType.getString(c, "name"))) {
                                int n = IntegerArgumentType.getInteger(c, "n");
                                dev.rick.jjk.rest.Mark.set(c.getSource().getPlayerOrException(), r, n, false);
                                c.getSource().sendSuccess(() -> Component.literal(r.title + " has marked you " + n + " of " + dev.rick.jjk.rest.Mark.ALL + " times, and is warm"), false);
                                return 1;
                            }
                            return 0;
                        }))))
                .then(Commands.literal("config").then(Commands.literal("reload").executes(c -> {
                    JJKConfig.load();
                    c.getSource().sendSuccess(() -> Component.literal("Reloaded config/jjk.json"), true);
                    return 1;
                }))));
    }

    /** To the gate of a fighter's place in the Hush: the one called {@code name}, or the nearest to where they are. */
    private static int place(CommandContext<CommandSourceStack> c, String name) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        ServerLevel hush = p.level().getServer().getLevel(dev.rick.jjk.hush.Hush.KEY);
        var lair = name == null ? null : dev.rick.jjk.curse.Lair.byId(name);
        if (hush != null && lair != null) {
            BlockPos in = dev.rick.jjk.hush.HushLairs.find(hush, lair).door();
            dev.rick.jjk.hush.HushBuilds.now(hush, net.minecraft.world.level.ChunkPos.containing(in));
            p.teleportTo(hush, in.getX() + 0.5, in.getY(), in.getZ() + 0.5, java.util.Set.of(), lair.yaw, 0, true);
            return 1;
        }
        dev.rick.jjk.hush.HushPlaces.Place at = null;
        if (hush != null) for (var o : dev.rick.jjk.hush.HushPlaces.all(hush).join()) {
            if (name != null ? o.id().equals(name) : at == null || o.heart().distToCenterSqr(p.position()) < at.heart().distToCenterSqr(p.position())) at = o;
        }
        // (The place of an awakening comes to be when somebody's has broken, or when an operator asks for it.)
        if (at == null && hush != null && name != null) for (var k : dev.rick.jjk.sanctum.Sanctum.values()) {
            if (!k.teaches && dev.rick.jjk.rest.Rest.of(k) == null || !k.id.equals(name)) continue;
            var call = dev.rick.jjk.hush.HushPlaces.call(hush, k);
            hush.getServer().managedBlock(call::isDone);
            at = call.isCompletedExceptionally() ? null : call.join();
        }
        if (at == null) {
            c.getSource().sendFailure(Component.literal(name == null ? "Nothing stands in the Hush" : "No " + name + " stands in the Hush"));
            return 0;
        }
        BlockPos in = at.heart().offset(0, 0, -(at.rest() == null ? at.sanctum().script.heart() : at.rest().heart)[2] - 3);
        dev.rick.jjk.hush.HushBuilds.now(hush, net.minecraft.world.level.ChunkPos.containing(in));
        int y = hush.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, in.getX(), in.getZ());
        p.teleportTo(hush, in.getX() + 0.5, y, in.getZ() + 0.5, java.util.Set.of(), 0, 0, true);
        return 1;
    }

    private static int sanctum(CommandContext<CommandSourceStack> c, boolean play) throws CommandSyntaxException {
        var s = dev.rick.jjk.sanctum.Sanctum.byId(StringArgumentType.getString(c, "name"));
        ServerPlayer p = c.getSource().getPlayerOrException();
        if (s == null) {
            c.getSource().sendFailure(Component.literal("Unknown sanctum"));
            return 0;
        }
        if (!play) {
            // Its door a little way in front of whoever asks (it always faces north), its ground at their feet.
            BlockPos heart = p.blockPosition().offset(0, 1, s.script.heart()[2] + 3);
            var built = dev.rick.jjk.sanctum.Sanctums.build(p.level(), s, heart);
            if (built == null) c.getSource().sendFailure(Component.literal("Its template is missing"));
            else c.getSource().sendSuccess(() -> Component.literal("Built " + s.title + " to the south of you. Walk in, or /jjk sanctum " + s.id + " play"), true);
            return built == null ? 0 : 1;
        }
        var stage = dev.rick.jjk.sanctum.Sanctums.near(p.level(), p.position(), 64);
        if (stage == null || stage.sanctum() != s) {
            c.getSource().sendFailure(Component.literal("None within 64 blocks: /jjk sanctum " + s.id + " builds one"));
            return 0;
        }
        dev.rick.jjk.sanctum.Sanctums.play(p, stage);
        return 1;
    }

    private static int tree(CommandContext<CommandSourceStack> c, boolean start, int insight) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        String kit = p.getAttachedOrElse(dev.rick.jjk.registry.ModAttachments.CHARACTER, "");
        if (dev.rick.jjk.progression.tree.Trees.of(kit) == null) {
            c.getSource().sendFailure(Component.literal("Be a fighter first (/jjk character)"));
            return 0;
        }
        if (start) dev.rick.jjk.progression.tree.Trees.begin(p, kit);
        dev.rick.jjk.progression.tree.Trees.insight(p, kit, insight);
        var at = dev.rick.jjk.progression.tree.Trees.progress(p, kit);
        if (at == null) {
            c.getSource().sendFailure(Component.literal("There is nothing for you to earn: /jjk tree start begins it"));
            return 0;
        }
        c.getSource().sendSuccess(() -> Component.literal("Insight to spend: " + at.free(dev.rick.jjk.progression.tree.Trees.of(kit))
                + (p.isCreative() ? " (in Creative everything is free)" : "")), false);
        return 1;
    }

    private static int firstDeath(CommandContext<CommandSourceStack> c, boolean on) {
        JJKConfig.get().firstDeath.enabled = on;
        JJKConfig.save();
        c.getSource().sendSuccess(() -> Component.literal("First death is " + (on ? "on." : "off.")), true);
        return 1;
    }

    private static int firstDeathAgain(CommandContext<CommandSourceStack> c, java.util.Collection<ServerPlayer> players) {
        players.forEach(p -> dev.rick.jjk.core.character.CharacterService.assign(p, null));
        boolean on = JJKConfig.get().firstDeath.enabled;
        c.getSource().sendSuccess(() -> Component.literal("The next blow that would kill " + (players.size() == 1 ? players.iterator().next().getName().getString() : players.size()
                + " players") + " is a first death." + (on ? "" : " (It is off: /jjk firstdeath on)")), true);
        return players.size();
    }

    private static List<String> concat(Iterable<String> ids, String extra) {
        List<String> l = new java.util.ArrayList<>();
        ids.forEach(l::add);
        l.add(extra);
        return l;
    }

    private static TrainingDummy.Mode mode(CommandContext<CommandSourceStack> c) {
        try {
            return TrainingDummy.Mode.valueOf(StringArgumentType.getString(c, "mode").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return TrainingDummy.Mode.STAND;
        }
    }

    private static int character(CommandContext<CommandSourceStack> c, Collection<LivingEntity> targets) {
        String id = StringArgumentType.getString(c, "id");
        JJKCharacter ch = id.equals("none") ? null : Characters.get(id);
        if (ch == null && !id.equals("none")) {
            c.getSource().sendFailure(Component.literal("Unknown character " + id));
            return 0;
        }
        for (LivingEntity t : targets) CharacterService.assign(t, ch);
        c.getSource().sendSuccess(() -> Component.literal("Set " + targets.size() + " to " + id), true);
        return targets.size();
    }

    private static int dummy(CommandContext<CommandSourceStack> c, TrainingDummy.Mode mode, int count) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        ServerLevel level = p.level();
        Vec3 look = p.getLookAngle();
        Vec3 fwd = new Vec3(look.x, 0, look.z).normalize();
        Vec3 side = new Vec3(-fwd.z, 0, fwd.x);
        for (int i = 0; i < count; i++) {
            Vec3 pos = p.position().add(fwd.scale(4)).add(side.scale((i - (count - 1) / 2.0) * 1.6));
            spawnDummy(level, pos, mode, p.getYRot() + 180);
        }
        c.getSource().sendSuccess(() -> Component.literal("Spawned " + count + " dummy(s) [" + mode.name().toLowerCase() + "]"), false);
        return count;
    }

    /**
     * Solo clash practice: the nearest training dummy (or a new one) opens a domain, and you get the counter window
     * a real opponent's domain would give. Press Awakening in time to answer it and clash; {@code skill} (0..1) is how
     * well the dummy hits its notes.
     */
    private static int dummyDomain(CommandContext<CommandSourceStack> c, float skill) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        ServerLevel level = p.level();
        String which = StringArgumentType.getString(c, "domain").toLowerCase(Locale.ROOT);
        dev.rick.jjk.core.domain.DomainDefinition def;
        String character;
        switch (which) {
            case "void", "unlimited_void", "gojo" -> {
                def = dev.rick.jjk.gojo.UnlimitedVoid.INSTANCE;
                character = "gojo";
            }
            case "idg", "idle_death_gamble", "hakari" -> {
                def = dev.rick.jjk.hakari.IdleDeathGamble.INSTANCE;
                character = "hakari";
            }
            case "shrine", "malevolent_shrine", "sukuna", "yuji" -> {
                def = dev.rick.jjk.yuji.MalevolentShrine.INSTANCE;
                character = "yuji";
            }
            case "moon", "still_moon", "miwa" -> {
                def = dev.rick.jjk.miwa.StillMoon.INSTANCE;
                character = "miwa";
            }
            case "love", "authentic_mutual_love", "yuta" -> {
                def = dev.rick.jjk.yuta.AuthenticMutualLove.INSTANCE;
                character = "yuta";
            }
            default -> {
                c.getSource().sendFailure(Component.literal("Unknown domain " + which + " (void, idg, shrine, love, moon)"));
                return 0;
            }
        }
        TrainingDummy dummy = null;
        for (TrainingDummy d : level.getEntitiesOfClass(TrainingDummy.class, p.getBoundingBox().inflate(16), TrainingDummy::isAlive)) {
            if (dummy == null || d.distanceToSqr(p) < dummy.distanceToSqr(p)) dummy = d;
        }
        if (dummy == null) {
            Vec3 look = p.getLookAngle();
            Vec3 fwd = new Vec3(look.x, 0, look.z).normalize();
            dummy = spawnDummy(level, p.position().add(fwd.scale(8)), TrainingDummy.Mode.STAND, p.getYRot() + 180);
            if (dummy == null) return 0;
        }
        if (DomainManager.ownedBy(dummy) != null) {
            c.getSource().sendFailure(Component.literal("That dummy already has a domain up (/jjk domain cancel all)"));
            return 0;
        }
        DomainInstance d = openDummyDomain(dummy, def, character, skill);
        if (d == null) {
            c.getSource().sendFailure(Component.literal("The dummy couldn't open " + def.displayName()));
            return 0;
        }
        AbilityCaster pc = Casters.getOrNull(p);
        boolean ready = pc != null && dev.rick.jjk.core.domain.DomainCounter.eligible(pc);
        c.getSource().sendSuccess(() -> Component.literal("Dummy opened " + def.displayName() + " (clash skill " + skill + "). "
                + (ready ? "Press Awakening now to counter!" : "You can't counter yet: pick a character with a domain, fill Awakening (/jjk nocooldown true), and don't be awakened.")), false);
        return 1;
    }

    /** A dummy opens a domain as the given character and offers everyone nearby the counter window. */
    @org.jetbrains.annotations.Nullable
    public static DomainInstance openDummyDomain(TrainingDummy dummy, dev.rick.jjk.core.domain.DomainDefinition def, String character, float skill) {
        JJKCharacter ch = Characters.get(character);
        if (ch != null && Casters.getOrNull(dummy) == null) CharacterService.assign(dummy, ch);
        dev.rick.jjk.core.domain.clash.ClashManager.setBotSkill(dummy, skill);
        dev.rick.jjk.core.anim.Anim.play(dummy, "domain_release");
        DomainInstance d = DomainManager.expand(dummy, def);
        if (d != null) dev.rick.jjk.core.domain.DomainCounter.opening(dummy, def);
        return d;
    }

    public static TrainingDummy spawnDummy(ServerLevel level, Vec3 pos, TrainingDummy.Mode mode, float yaw) {
        TrainingDummy dummy = ModEntities.TRAINING_DUMMY.create(level, EntitySpawnReason.COMMAND);
        if (dummy == null) return null;
        dummy.snapTo(pos.x, pos.y, pos.z, yaw, 0);
        dummy.setMode(mode);
        level.addFreshEntity(dummy);
        return dummy;
    }

    static final java.util.List<String> VFX_STYLES = java.util.List.of("hit_light", "hit_heavy", "slam_ground", "uppercut", "crush", "rapid", "shockwave");
    static final java.util.List<String> VFX_PALETTES = java.util.List.of("white", "cursed", "crimson", "blue");

    /** Plays a kit impact on what the player looks at (a creature, else a block, else 4 blocks out), the blow along the look. */
    private static int vfx(com.mojang.brigadier.context.CommandContext<CommandSourceStack> c, String palette, float scale)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        net.minecraft.server.level.ServerPlayer p = c.getSource().getPlayerOrException();
        String style = com.mojang.brigadier.arguments.StringArgumentType.getString(c, "style");
        if (!VFX_STYLES.contains(style) || !VFX_PALETTES.contains(palette)) {
            c.getSource().sendFailure(Component.literal("Styles: " + VFX_STYLES + ", palettes: " + VFX_PALETTES));
            return 0;
        }
        net.minecraft.server.level.ServerLevel level = p.level();
        net.minecraft.world.phys.Vec3 eye = p.getEyePosition(), look = p.getLookAngle(), end = eye.add(look.scale(24));
        net.minecraft.world.phys.Vec3 at = eye.add(look.scale(4));
        var block = level.clip(new net.minecraft.world.level.ClipContext(eye, end, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, p));
        if (block.getType() != net.minecraft.world.phys.HitResult.Type.MISS) at = block.getLocation();
        var hit = net.minecraft.world.entity.projectile.ProjectileUtil.getEntityHitResult(p, eye, at, p.getBoundingBox().expandTowards(look.scale(24)).inflate(1),
                e -> e != p && e instanceof net.minecraft.world.entity.LivingEntity, 24 * 24);
        if (hit != null) at = hit.getEntity().position().add(0, hit.getEntity().getBbHeight() * 0.6, 0);
        dev.rick.jjk.core.fx.Fx.play(level, "kit:" + style + ":" + palette, at, look, scale, p.getId());
        return 1;
    }

    private static int mannequin(CommandContext<CommandSourceStack> c, int n) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        int came = dev.rick.jjk.curse.Mannequin.room(p.level(), p.position().add(p.getLookAngle().multiply(1, 0, 1).normalize().scale(8)), n, false).size();
        c.getSource().sendSuccess(() -> Component.literal(came + " of them"), false);
        return came;
    }

    private static int flies(CommandContext<CommandSourceStack> c, int n) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        int came = dev.rick.jjk.curse.FlyHead.swarm(p.level(), p.position().add(p.getLookAngle().multiply(1, 0, 1).normalize().scale(7)), n, false).size();
        c.getSource().sendSuccess(() -> Component.literal(came + " Fly Heads"), false);
        return came;
    }

    private static int arena(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        ServerLevel level = p.level();
        BlockPos center = p.blockPosition();
        int r = 20;
        // Flat floor with a clear dome of air above it, and a ring of blocks to knock things into.
        for (int x = -r; x <= r; x++) {
            for (int z = -r; z <= r; z++) {
                if (x * x + z * z > r * r) continue;
                level.setBlock(center.offset(x, -1, z), (x + z) % 2 == 0 ? Blocks.SMOOTH_STONE.defaultBlockState() : Blocks.POLISHED_ANDESITE.defaultBlockState(), 2);
                for (int y = 0; y < 12; y++) level.setBlock(center.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2);
                if (x * x + z * z > (r - 1) * (r - 1)) {
                    level.setBlock(center.offset(x, 0, z), Blocks.STONE_BRICKS.defaultBlockState(), 2);
                    level.setBlock(center.offset(x, 1, z), Blocks.STONE_BRICKS.defaultBlockState(), 2);
                }
            }
        }
        // Some destructible scenery for Blue/Red/Purple.
        for (int i = 0; i < 6; i++) {
            double a = i * Math.PI / 3;
            BlockPos pillar = center.offset((int) (Math.cos(a) * 13), 0, (int) (Math.sin(a) * 13));
            for (int y = 0; y < 5; y++) level.setBlock(pillar.above(y), (i % 2 == 0 ? Blocks.OAK_LOG : Blocks.COBBLESTONE).defaultBlockState(), 2);
            level.setBlock(pillar.above(5), Blocks.OAK_LEAVES.defaultBlockState(), 2);
        }
        Vec3 cp = Vec3.atBottomCenterOf(center);
        spawnDummy(level, cp.add(6, 0, 0), TrainingDummy.Mode.STAND, 90);
        spawnDummy(level, cp.add(6, 0, 2), TrainingDummy.Mode.STAND, 90);
        spawnDummy(level, cp.add(-6, 0, 0), TrainingDummy.Mode.JUMP, -90);
        spawnDummy(level, cp.add(0, 0, 8), TrainingDummy.Mode.FIGHT, 180);
        c.getSource().sendSuccess(() -> Component.literal("Arena built: 2 standing dummies (east), 1 jumping (west), 1 fighting (south)"), false);
        return 1;
    }

    private static int status(CommandContext<CommandSourceStack> c, LivingEntity target) {
        if (target == null) return 0;
        CombatState s = Combat.state(target);
        StringBuilder sb = new StringBuilder(target.getName().getString()).append(": ");
        for (CombatStatus st : CombatStatus.all()) if (s.has(st)) sb.append(st.id).append('(').append(s.get(st)).append(") ");
        if (s.isGuarding()) sb.append("guarding ");
        AbilityCaster caster = Casters.getOrNull(target);
        if (caster != null && caster.character() != null) {
            sb.append(String.format("| %s CE %.0f/%.0f", caster.character().id, caster.energy(), caster.maxEnergy()));
            if (caster.isCasting()) sb.append(" casting ").append(caster.cast().ability.id);
        }
        c.getSource().sendSuccess(() -> Component.literal(sb.toString()), false);
        return 1;
    }
}
