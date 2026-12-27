package dev.rick.jjk.test;

import dev.rick.jjk.client.firstdeath.FirstDeathClient;
import dev.rick.jjk.client.fx.FxClock;
import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.character.CharacterService;
import dev.rick.jjk.firstdeath.FirstDeath;
import dev.rick.jjk.firstdeath.Thought;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;

/**
 * Bursts of the first-death scenes as their hero sees them. Scenes: {@code fd_<who>_<mob>_<place>[_out]}, place one of wall,
 * field, forest, cave, night, air; {@code _out} is somebody else watching. JJK_EVERY: a picture every that many ticks
 * (default 4). Opt-in.
 */
public class FirstDeathFilmClientTest extends ShowcaseFilmClientTest {
    private static final float[][] AT = {{-23, -13}, {23, -13}, {27, 1}, {-27, 1}, {-23, 15}, {23, 15}};
    private int plot;

    private String f(String s, Object... a) {
        return String.format(Locale.ROOT, s, a);
    }

    @Override
    protected void more(String scene) {
        String[] w = scene.split("_");
        Thought who = Thought.valueOf(w[1].toUpperCase(Locale.ROOT));
        String mob = w[2], place = w[3];
        boolean out = w.length > 4;
        unfreeze();
        double x = Math.floor(center[0]) + 200.5 + 60 * plot, y = center[1], z = Math.floor(center[2]) + 0.5;
        plot++;
        cmd("time set " + (place.equals("night") ? 17000 : 6500));
        cmd(f("tp @a %.1f %.1f %.1f 0 0", x, y, z));
        ctx.waitTicks(50);
        cmd("execute as @a at @s run kill @e[type=!minecraft:player,distance=..80]");
        String o = f("execute positioned %.1f %.1f %.1f run ", x, y, z);
        switch (place) {
            case "wall", "night" -> {
                cmd(o + "fill ~-9 ~ ~8 ~9 ~4 ~12 stone");
                cmd(o + "fill ~-9 ~5 ~8 ~9 ~5 ~12 dirt");
                cmd(o + "fill ~-9 ~6 ~9 ~9 ~6 ~12 grass_block");
                cmd(o + "fill ~-9 ~ ~7 ~-5 ~2 ~7 stone");
                cmd(o + "fill ~6 ~ ~7 ~9 ~3 ~7 andesite");
                cmd(o + "fill ~-2 ~3 ~8 ~1 ~4 ~8 andesite");
                cmd(o + "setblock ~2 ~1 ~8 coal_ore");
            }
            case "forest" -> {
                for (int[] t : new int[][] {{-4, 3}, {4, 5}, {-5, 9}, {3, -3}, {-3, -4}, {6, 0}, {0, 12}, {-7, -1}, {7, 10}}) {
                    cmd(o + f("fill ~%d ~4 ~%d ~%d ~6 ~%d oak_leaves[persistent=true]", t[0] - 2, t[1] - 2, t[0] + 2, t[1] + 2));
                    cmd(o + f("fill ~%d ~ ~%d ~%d ~5 ~%d oak_log", t[0], t[1], t[0], t[1]));
                }
            }
            case "cave" -> {
                cmd(o + "fill ~-6 ~-1 ~-7 ~6 ~5 ~12 deepslate");
                cmd(o + "fill ~-2 ~ ~-5 ~2 ~2 ~8 air");
                cmd(o + "setblock ~2 ~2 ~1 torch");
            }
            case "air" -> cmd(o + "fill ~-1 ~13 ~-1 ~1 ~13 ~1 stone");
            case "pad" -> cmd(o + "fill ~-3 ~13 ~-3 ~3 ~13 ~3 stone");
            default -> {}
        }
        if (place.equals("air") || place.equals("pad")) y += 14;
        double fy = y;
        ctx.runOnClient(mc -> {
            FxClock.pin(() -> mc.level == null ? 0 : (long) ((mc.level.getGameTime() + (double) Math.max(0, ShowcaseCamera.pinnedPartial)) * 50_000_000L));
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.fov().set(70);
            ShowcaseCamera.off();
            FirstDeathClient.onlooker = false;
        });
        FilmSkins.hero = who.id;
        hud(true);
        server.runOnServer(s -> {
            var p = hero(s);
            CharacterService.assign(p, null);
            p.setGameMode(GameType.SURVIVAL);
            p.getInventory().clearContent();
            p.getInventory().add(new net.minecraft.world.item.ItemStack(dev.rick.jjk.firstdeath.Keepsakes.of(who)));
            p.teleportTo(p.level(), x, fy, z, java.util.Set.of(), 0, 0, true);
            Mob m = (Mob) BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace(mob)).create(p.level(), EntitySpawnReason.EVENT);
            m.setPos(x + 0.3, fy, z + 1.7);
            m.setYRot(180);
            m.setYHeadRot(180);
            m.setYBodyRot(180);
            m.setNoAi(true);
            m.setNoGravity(true);
            if (mob.equals("zombie")) m.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_AXE));
            p.level().addFreshEntity(m);
        });
        ctx.waitTicks(20);
        cmd("tick freeze");
        ctx.waitTicks(3);
        int every = Integer.parseInt(System.getenv().getOrDefault("JJK_EVERY", "4"));
        section(scene + "_CHOICE");
        server.runOnServer(s -> {
            var p = hero(s);
            Entity foe = p.level().getEntities(p, p.getBoundingBox().inflate(4), e -> e instanceof Mob).stream().findFirst().orElseThrow(() -> new AssertionError("nobody to hit " + p.position() + ": "
                    + p.level().getEntities(p, p.getBoundingBox().inflate(40), e -> true)));
            JJKConfig.get().firstDeath.enabled = true;
            p.hurtServer(p.level(), p.damageSources().mobAttack((Mob) foe), 1000);
            JJKConfig.get().firstDeath.enabled = false;
            ((Mob) foe).setNoAi(false);
            foe.setNoGravity(false);
        });
        step(5);
        film(1);
        step(34);
        film(1);
        float[] at = AT[who.ordinal()];
        ctx.runOnClient(mc -> {
            mc.player.setYRot(mc.player.getYRot() + at[0]);
            mc.player.setXRot(at[1]);
            mc.player.yRotO = mc.player.getYRot();
            mc.player.xRotO = mc.player.getXRot();
        });
        step(7);
        film(1);
        section(scene + "_SCENE");
        ctx.runOnClient(mc -> FirstDeathClient.click());
        ctx.waitTicks(3);
        if (ctx.computeOnClient(mc -> FirstDeathClient.stage()) != 1) {
            step(1);
            if (ctx.computeOnClient(mc -> FirstDeathClient.stage()) != 1) throw new AssertionError("no scene: " + server.computeOnServer(s -> FirstDeath.phaseOf(hero(s))));
        }
        if (out) ctx.runOnClient(mc -> {
            FirstDeathClient.onlooker = true;
            ShowcaseCamera.set(70, 8, 2.4f, 2.5f);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        });
        int len = server.computeOnServer(s -> who.lead + (System.getenv("JJK_ITEM_ONLY") != null ? 6 : who.length(FirstDeath.stagingOf(hero(s)))));
        for (int t = 0; t < len + 6; t += every) {
            film(1);
            step(every - 1);
            if (out) ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
        }
        if (System.getenv("JJK_ITEM_ONLY") != null) {
            server.runOnServer(s -> FirstDeath.answer(hero(s), dev.rick.jjk.firstdeath.FirstDeathAnswerPayload.SKIP));
            ctx.waitTicks(5);
        }
        unfreeze();
        hud(false);
        ctx.runOnClient(mc -> FxClock.pin(null));
        FilmSkins.hero = null;
    }

    /** Ticks nobody needs a picture of. */
    private void step(int ticks) {
        int was = sub;
        sub = 0;
        film(ticks);
        sub = was;
    }
}
