package dev.rick.jjk.client.mahito;

import dev.rick.jjk.client.hud.Ink;
import dev.rick.jjk.client.input.InputHandler;
import dev.rick.jjk.client.mixin.WalkAnimationAccessor;
import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.AbilitySlot;
import dev.rick.jjk.mahito.Powers;
import dev.rick.jjk.mahito.Shapes;
import dev.rick.jjk.mahito.SoulBeast;
import dev.rick.jjk.mahito.SoulWheelPayload;
import dev.rick.jjk.mahito.Worn;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.WeakHashMap;

/** A transfigured player, on screen: drawn as the creature they are, seen through its eyes when it is us, R for what it can do. */
public final class WornClient {
    private static final Map<Player, Mob> BODIES = new WeakHashMap<>();
    private static int ids = -9000;
    /** Our own view: from outside while we change, and what it was before. */
    @Nullable private static CameraType before;
    private static String eyes = "";
    private static long wait;

    /** Set while the game asks for our own state as a player. */
    public static boolean asPlayer;

    private WornClient() {}

    @Nullable
    public static Mob body(Player p) {
        EntityType<?> t = Worn.type(p);
        if (t == null) {
            BODIES.remove(p);
            return null;
        }
        Mob m = BODIES.get(p);
        if (m == null || m.getType() != t || m.level() != p.level()) {
            if (!(t.create(p.level(), EntitySpawnReason.LOAD) instanceof Mob made)) return null;
            m = made;
            m.setId(--ids);
            Shapes.arm(m);
            BODIES.put(p, m);
        }
        return m;
    }

    /** What to draw for this player instead of themselves (null: themselves). */
    @Nullable
    public static EntityRenderState extract(EntityRenderDispatcher d, Player p, float partial) {
        Mob m = asPlayer ? null : body(p);
        if (m == null) return null;
        follow(p, m);
        EntityRenderState s = d.extractEntity(m, partial);
        Flesh.extract(p, s);
        if (p != Minecraft.getInstance().player && !p.isInvisible() && !Flesh.hidden(s) && p.distanceToSqr(Minecraft.getInstance().gameRenderer.mainCamera().position()) < 48 * 48) {
            s.nameTag = p.getDisplayName();
            s.nameTagAttachment = new net.minecraft.world.phys.Vec3(0, m.getBbHeight(), 0);
        }
        return s;
    }

    /** The creature stands, turns, walks, strikes and is hurt exactly as the player does. */
    private static void follow(Player p, Mob m) {
        m.setPos(p.position());
        m.xo = p.xo;
        m.yo = p.yo;
        m.zo = p.zo;
        m.xOld = p.xOld;
        m.yOld = p.yOld;
        m.zOld = p.zOld;
        m.setYRot(p.getYRot());
        m.yRotO = p.yRotO;
        m.setXRot(p.getXRot());
        m.xRotO = p.xRotO;
        m.yBodyRot = p.yBodyRot;
        m.yBodyRotO = p.yBodyRotO;
        m.yHeadRot = p.yHeadRot;
        m.yHeadRotO = p.yHeadRotO;
        m.setOnGround(p.onGround());
        m.setDeltaMovement(p.getDeltaMovement());
        m.tickCount = p.tickCount;
        m.hurtTime = p.hurtTime;
        m.hurtDuration = p.hurtDuration;
        m.deathTime = p.deathTime;
        m.setInvisible(p.isInvisible());
        m.setSharedFlagOnFire(p.isOnFire());
        WalkAnimationAccessor from = (WalkAnimationAccessor) p.walkAnimation, to = (WalkAnimationAccessor) m.walkAnimation;
        to.jjk$old(from.jjk$old());
        to.jjk$speed(from.jjk$speed());
        to.jjk$at(from.jjk$at());
        if (m instanceof SoulBeast b) {
            float k = p.getSwingAnimation(1);
            b.swingLeft = k <= 0 ? 0 : Math.round((1 - k) * SoulBeast.SWING);
        }
    }

    public static void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null) {
            before = null;
            eyes = "";
            return;
        }
        // While it happens to us we watch it happen.
        boolean change = Flesh.of(p.getId());
        if (change && before == null) {
            before = mc.options.getCameraType();
            if (before == CameraType.FIRST_PERSON) mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        } else if (!change && before != null) {
            mc.options.setCameraType(before);
            before = null;
        }
        // Its eyes, where those are special (a spider's, a creeper's, an enderman's).
        Mob m = body(p);
        String now = m == null || !mc.options.getCameraType().isFirstPerson() ? "" : Worn.of(p).form();
        if (!now.equals(eyes)) {
            eyes = now;
            mc.gameRenderer.checkEntityPostEffect(now.isEmpty() ? null : m);
        }
    }

    /** R, while we are something else. True if the keys are the creature's now. */
    public static boolean keys(Minecraft mc, LocalPlayer p, boolean struck) {
        EntityType<?> t = Worn.type(p);
        if (t == null) return false;
        if (struck && mc.gui.screen() == null && p.level().getGameTime() >= wait) {
            ClientPlayNetworking.send(new SoulWheelPayload(SoulWheelPayload.POWER, 0));
            if (!Worn.changing(p)) wait = p.level().getGameTime() + Powers.of(t).wait;
        }
        return true;
    }

    public static void hud(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        Worn w = Worn.of(p);
        EntityType<?> t = Worn.type(p);
        if (w == null || t == null || !p.isAlive()) return;
        long now = p.level().getGameTime();
        if (now - w.from() < JJKConfig.get().mahito.changeTicks) return;
        float x = g.guiWidth() - 32, y = g.guiHeight() - 50;
        long left = Math.max(0, wait - now);
        Ink.dab(g, 5, x, y, 34, left > 0 ? 0x90000000 | Ink.BLACK : 0xEB000000 | Ink.BLACK);
        Ink.text(g, mc.font, left > 0 ? String.valueOf((left + 19) / 20) : InputHandler.keyLabel(AbilitySlot.SKILL_5), x, y - 5, 1.2f, (left > 0 ? 0x90000000 : 0xFF000000) | Ink.PAPER, 0);
        Ink.text(g, mc.font, Powers.of(t).shown, x, y + 20, 0.85f, 0xFF000000 | Ink.PAPER, 0);
        String who = Component.translatable(t.getDescriptionId()).getString() + "  " + (Math.max(0, w.until() - now) + 19) / 20;
        Ink.text(g, mc.font, who, g.guiWidth() - 12, y + 34, 0.85f, 0xC0000000 | Ink.PAPER, 1);
    }
}
