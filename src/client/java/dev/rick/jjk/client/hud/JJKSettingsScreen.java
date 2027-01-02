package dev.rick.jjk.client.hud;

import dev.rick.jjk.client.CombatMode;
import dev.rick.jjk.config.JJKConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

/**
 * JJK settings, opened from the pause menu: Combat Mode (ON / VANILLA) and a few HUD preferences. Saved to the config
 * file straight away.
 */
public class JJKSettingsScreen extends Screen {
    @Nullable private final Screen parent;

    public JJKSettingsScreen(@Nullable Screen parent) {
        super(Component.literal("JJK Settings"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int bw = 256, x = width / 2 - bw / 2, y = top() + 30, half = (bw - 4) / 2;
        addRenderableWidget(new VoxButton(Vox::dress, x, y, bw, modeText(), b -> {
            CombatMode.toggle();
            b.setMessage(modeText());
        }));
        var me = net.minecraft.client.Minecraft.getInstance().player;
        addRenderableWidget(new VoxButton(Vox::dress, x, y + 24, bw, Component.literal("Choose Character..."),
                b -> net.minecraft.client.Minecraft.getInstance().gui.setScreen(new dev.rick.jjk.client.hud.CharacterSelectScreen(this))))
                .active = me == null || !dev.rick.jjk.core.character.CharacterService.menuLocked(me);
        addRenderableWidget(new VoxButton(Vox::dress, x + bw - half, y + 52, half, toggleText("Reduced motion", JJKConfig.get().client.reducedCameraMotion), b -> {
            JJKConfig.get().client.reducedCameraMotion = !JJKConfig.get().client.reducedCameraMotion;
            JJKConfig.save();
            b.setMessage(toggleText("Reduced motion", JJKConfig.get().client.reducedCameraMotion));
        }));
        addRenderableWidget(new VoxButton(Vox::dress, x, y + 52, half, cameraText(), b -> {
            JJKConfig.get().client.cameraWork = (JJKConfig.get().client.cameraWork + 2) % 3;
            JJKConfig.save();
            b.setMessage(cameraText());
        }));
        addRenderableWidget(new VoxButton(Vox::dress, x, y + 76, half, toggleText("Impact frames", JJKConfig.get().client.impactFrames), b -> {
            JJKConfig.get().client.impactFrames = !JJKConfig.get().client.impactFrames;
            JJKConfig.save();
            b.setMessage(toggleText("Impact frames", JJKConfig.get().client.impactFrames));
        }));
        addRenderableWidget(new VoxButton(Vox::dress, x + bw - half, y + 76, half, toggleText("Move list", JJKConfig.get().client.moveList), b -> {
            JJKConfig.get().client.moveList = !JJKConfig.get().client.moveList;
            JJKConfig.save();
            b.setMessage(toggleText("Move list", JJKConfig.get().client.moveList));
        }));
        addRenderableWidget(new VoxButton(Vox::dress, x, y + 100, half, toggleText("Reduced flashes", JJKConfig.get().client.reducedFlashes), b -> {
            JJKConfig.get().client.reducedFlashes = !JJKConfig.get().client.reducedFlashes;
            JJKConfig.save();
            b.setMessage(toggleText("Reduced flashes", JJKConfig.get().client.reducedFlashes));
        }));
        addRenderableWidget(new VoxButton(Vox::dress, x + bw - half, y + 100, half, toggleText("Reduced shake", JJKConfig.get().client.reducedShake), b -> {
            JJKConfig.get().client.reducedShake = !JJKConfig.get().client.reducedShake;
            JJKConfig.save();
            b.setMessage(toggleText("Reduced shake", JJKConfig.get().client.reducedShake));
        }));
        addRenderableWidget(new VoxButton(Vox::dress, x, y + 124, half, motionText(), b -> {
            JJKConfig.get().client.motionBlur = (JJKConfig.get().client.motionBlur + 1) % 3;
            JJKConfig.save();
            b.setMessage(motionText());
        }));
        addRenderableWidget(new VoxButton(Vox::dress, x + bw - half, y + 124, half, toggleText("Screen blur", JJKConfig.get().client.screenBlur), b -> {
            JJKConfig.get().client.screenBlur = !JJKConfig.get().client.screenBlur;
            JJKConfig.save();
            b.setMessage(toggleText("Screen blur", JJKConfig.get().client.screenBlur));
        }));
        addRenderableWidget(new VoxButton(Vox::dress, x, y + 154, bw, Component.literal("Done"), b -> onClose()));
    }

    private static Component modeText() {
        return CombatMode.enabled()
                ? Component.literal("Combat Mode: ").append(Component.literal("ON").withStyle(ChatFormatting.AQUA))
                : Component.literal("Combat Mode: ").append(Component.literal("VANILLA").withStyle(ChatFormatting.GRAY));
    }

    private static Component cameraText() {
        return Component.literal("Camera work: " + switch (JJKConfig.get().client.cameraWork) {
            case 0 -> "OFF";
            case 1 -> "SUBTLE";
            default -> "FULL";
        });
    }

    private static Component motionText() {
        return Component.literal("Motion blur: " + switch (JJKConfig.get().client.motionBlur) {
            case 0 -> "OFF";
            case 1 -> "SUBTLE";
            default -> "FULL";
        });
    }

    private static Component toggleText(String name, boolean on) {
        return Component.literal(name + ": " + (on ? "ON" : "OFF"));
    }

    /** Where its frame begins (it is 226 high, and there isn't always more than that). */
    private int top() {
        return Math.max(4, (height - 226) / 2);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        super.extractBackground(g, mouseX, mouseY, a);
        Vox.panel(g, Vox.dress(), width / 2 - 142, top(), 284, 226);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        super.extractRenderState(g, mouseX, mouseY, a);
        Vox.text(g, font, title.getString(), width / 2f, top() + 11, 1.5f, 0xFF000000 | Vox.PAPER, 0);
        String hint = CombatMode.enabled() ? "The JJK HUD and ability keys are on." : "Vanilla: no JJK HUD, no ability keys.";
        Vox.text(g, font, hint, width / 2f, top() + 207, 1, 0xFFB4B8C6, 0);
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }
}
