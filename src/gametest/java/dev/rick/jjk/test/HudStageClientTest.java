package dev.rick.jjk.test;

import dev.rick.jjk.client.ClientState;
import dev.rick.jjk.client.CombatMode;
import dev.rick.jjk.client.hud.HudShow;
import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.ability.AbilitySlot;
import dev.rick.jjk.core.ability.Casters;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * A stage for looking at the HUD: every fighter, as they are and awakened, over a bright scene and a dark one, at several
 * GUI scales. Opt-in: pictures in build/run/clientGameTest/screenshots as stage_*.png. With {@code JJK_LIVE=<file>} it does the
 * lines added to that file instead, one after another, until {@code quit} (see {@link #line}).
 */
public class HudStageClientTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            TestServerContext server = sp.getServer();
            for (String c : List.of("time set noon", "gamerule advance_time false", "gamerule spawn_mobs false", "gamemode survival @a")) server.runCommand(c);
            ctx.waitTicks(20);
            String live = System.getenv("JJK_LIVE");
            if (live != null) {
                Path file = Path.of(live);
                for (int at = 0; ; ) {
                    List<String> lines = Files.exists(file) ? Files.readAllLines(file) : List.of();
                    if (at >= lines.size()) {
                        ctx.waitTicks(1);
                        continue;
                    }
                    String l = lines.get(at++).trim();
                    // "film name ticks", and after it lines done so many ticks into it ("+20 cinema gojo"; nothing that waits).
                    if (l.startsWith("film ")) {
                        String[] f = l.split(" ");
                        java.util.Map<Integer, List<String>> then = new java.util.HashMap<>();
                        for (; at < lines.size() && lines.get(at).startsWith("+"); at++) {
                            String[] d = lines.get(at).substring(1).split(" ", 2);
                            then.computeIfAbsent(Integer.parseInt(d[0]), k -> new ArrayList<>()).add(d[1]);
                        }
                        int[] n = {0};
                        HudShow.step = 1f / Integer.parseInt(System.getenv().getOrDefault("JJK_FPS", "30"));
                        Recorder.film(ctx, f[1], Integer.parseInt(f[2]), 1, () -> {
                            for (String d : then.getOrDefault(n[0], List.of())) line(ctx, server, d);
                            n[0]++;
                        });
                        HudShow.step = 0;
                        System.out.println("[stage] done " + at);
                        continue;
                    }
                    if (l.equals("quit")) return;
                    try {
                        if (!l.isEmpty()) line(ctx, server, l);
                    } catch (RuntimeException | AssertionError e) {
                        System.out.println("[stage] " + l + ": " + e);
                    }
                    System.out.println("[stage] done " + at);
                }
            }
            for (int scale : new int[] {2, 3, 0}) {
                for (String s : List.of("size 1280 720", "scale " + scale)) line(ctx, server, s);
                for (String who : dev.rick.jjk.core.character.Characters.ids()) {
                    for (String s : List.of("who " + who, "time set noon", "meter 0.6", "cool SKILL_2 90", "shot stage_" + who + "_" + scale)) line(ctx, server, s);
                    for (String s : List.of("awaken", "time set midnight", "wait 75", "shot stage_" + who + "_awake_" + scale)) line(ctx, server, s);
                }
            }
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        } finally {
            ctx.runOnClient(mc -> {
                HudShow.hold = -1;
                CombatMode.set(true);
            });
        }
    }

    private static void caster(TestServerContext server, Consumer<AbilityCaster> what) {
        server.runOnServer(srv -> what.accept(Casters.get(srv.getPlayerList().getPlayers().getFirst())));
    }

    private static void line(ClientGameTestContext ctx, TestServerContext server, String line) {
        String[] w = line.split("\\s+");
        switch (w[0]) {
            case "size" -> ctx.getInput().resizeWindow(Integer.parseInt(w[1]), Integer.parseInt(w[2]));
            case "scale" -> ctx.runOnClient(mc -> {
                mc.options.guiScale().set(Integer.parseInt(w[1]));
                mc.resizeGui();
            });
            case "wait" -> ctx.waitTicks(Integer.parseInt(w[1]));
            case "shot" -> {
                ctx.runOnClient(mc -> {
                    mc.gui.hud.getChat().clearMessages(true);
                    mc.gui.toastManager().clear();
                });
                ctx.waitTicks(2);
                ctx.takeScreenshot(w[1]);
            }
            case "who" -> {
                server.runCommand("jjk character " + w[1] + " @a");
                ctx.waitFor(mc -> w[1].equals(ClientState.character));
                ctx.waitTicks(2);
                if (HudShow.hold < 0) ctx.waitFor(mc -> !HudShow.moving());
            }
            case "awaken" -> caster(server, AbilityCaster::enterAwakening);
            case "meter" -> caster(server, c -> c.setAwakening(c.maxAwakening() * Float.parseFloat(w[1])));
            case "energy" -> caster(server, c -> c.setEnergy(Float.parseFloat(w[1])));
            case "cool" -> caster(server, c -> c.startCooldown(AbilitySlot.valueOf(w[1]), Integer.parseInt(w[2])));
            case "input" -> caster(server, c -> c.input(AbilitySlot.valueOf(w[1]), true, 0, 0, null));
            case "fresh" -> caster(server, AbilityCaster::resetCooldowns);
            case "hold" -> ctx.runOnClient(mc -> HudShow.hold = Float.parseFloat(w[1]));
            // The entrance or the exit, held at so many points of it: "show in name 0.1 0.3 0.5".
            case "show" -> {
                if (w[1].equals("out")) {
                    ctx.runOnClient(mc -> CombatMode.set(false));
                    ctx.waitFor(mc -> HudShow.leaving());
                }
                for (int i = 3; i < w.length; i++) {
                    float at = Float.parseFloat(w[i]);
                    ctx.runOnClient(mc -> HudShow.hold = at);
                    ctx.waitTick();
                    ctx.takeScreenshot(w[2] + "_" + w[1] + (i - 3));
                }
                ctx.runOnClient(mc -> {
                    HudShow.hold = -1;
                    CombatMode.set(true);
                });
                ctx.waitTicks(2);
                ctx.waitFor(mc -> !HudShow.moving());
            }
            // What one frame of the HUD costs to put together, in microseconds.
            case "bench" -> ctx.runOnClient(mc -> {
                int n = 4000;
                long began = 0;
                for (int i = -2000; i < n; i++) {
                    if (i == 0) began = System.nanoTime();
                    var g = new net.minecraft.client.gui.GuiGraphicsExtractor(mc, new net.minecraft.client.renderer.state.gui.GuiRenderState(), 0, 0);
                    dev.rick.jjk.client.hud.CombatHud.render(g, mc.getDeltaTracker());
                }
                System.out.printf("[stage] bench %s: %.1f us a frame%n", ClientState.character, (System.nanoTime() - began) / 1e3 / n);
            });
            // A domain's cut-in, without the domain: "cinema yuji" for one alone, "cinema yuji gojo" for two at once.
            case "cinema" -> ctx.runOnClient(mc -> {
                var names = new java.util.ArrayList<String>();
                var domains = new java.util.ArrayList<String>();
                int[] colors = new int[w.length - 1], ids = new int[w.length - 1];
                for (int i = 1; i < w.length; i++) {
                    var d = switch (w[i]) {
                        case "gojo" -> dev.rick.jjk.gojo.UnlimitedVoid.INSTANCE;
                        case "yuji" -> dev.rick.jjk.yuji.MalevolentShrine.INSTANCE;
                        case "yuta" -> dev.rick.jjk.yuta.AuthenticMutualLove.INSTANCE;
                        case "miwa" -> dev.rick.jjk.miwa.StillMoon.INSTANCE;
                        default -> dev.rick.jjk.hakari.IdleDeathGamble.INSTANCE;
                    };
                    names.add(w[i]);
                    domains.add(d.displayName());
                    colors[i - 1] = d.clashColor();
                    ids[i - 1] = mc.player.getId();
                }
                boolean two = ids.length > 1;
                dev.rick.jjk.client.cinematic.DomainCinematic.start(new dev.rick.jjk.core.net.DomainCinematicPayload(two ? dev.rick.jjk.core.net.DomainCinematicPayload.VERSUS
                        : dev.rick.jjk.core.net.DomainCinematicPayload.SOLO, ids, names, domains, colors, two ? 0 : 40, two ? 70 : 54));
            });
            // Whose skin the player wears (FilmSkins).
            case "skin" -> FilmSkins.hero = w[1].equals("-") ? null : w[1];
            case "release" -> caster(server, c -> c.input(AbilitySlot.valueOf(w[1]), false, 0, 0, null));
            case "combat" -> ctx.runOnClient(mc -> CombatMode.set(w[1].equals("on")));
            case "rest" -> ctx.waitFor(mc -> !HudShow.moving());
            case "reload" -> {
                ctx.runOnClient(mc -> mc.reloadResourcePacks());
                ctx.waitTicks(5);
                ctx.waitFor(mc -> mc.gui.overlay() == null, 1200);
            }
            case "screen" -> ctx.runOnClient(mc -> mc.gui.setScreen(switch (w[1]) {
                case "select" -> new dev.rick.jjk.client.hud.CharacterSelectScreen(null);
                case "settings" -> new dev.rick.jjk.client.hud.JJKSettingsScreen(null);
                case "wheel" -> new dev.rick.jjk.client.mahito.SoulWheelScreen();
                default -> null;
            }));
            case "mouse" -> ctx.getInput().setCursorPos(Double.parseDouble(w[1]), Double.parseDouble(w[2]));
            case "view" -> ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.values()[Integer.parseInt(w[1])]));
            case "gui" -> ctx.runOnClient(mc -> mc.gui.hud.toggle());
            // So many pictures, each a few ticks after the one before: "burst name 12 2".
            case "burst" -> {
                for (int i = 0; i < Integer.parseInt(w[2]); i++) {
                    ctx.takeScreenshot(w[1] + String.format("%02d", i));
                    ctx.waitTicks(Integer.parseInt(w[3]));
                }
            }
            default -> server.runCommand(line);
        }
    }
}
