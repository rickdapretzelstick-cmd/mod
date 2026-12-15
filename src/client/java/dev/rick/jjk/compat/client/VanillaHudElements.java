package dev.rick.jjk.compat.client;

import net.minecraft.resources.ResourceLocation;

/** Ids of vanilla's HUD elements (Fabric 1.21.6+). */
public final class VanillaHudElements {
    private VanillaHudElements() {}

    private static ResourceLocation id(String p) {
        return new ResourceLocation("minecraft", p);
    }

    public static final ResourceLocation CROSSHAIR = id("crosshair"), HOTBAR = id("hotbar"), HEALTH_BAR = id("health_bar"),
            FOOD_BAR = id("food_bar"), ARMOR_BAR = id("armor_bar"), AIR_BAR = id("air_bar"), INFO_BAR = id("info_bar"),
            EXPERIENCE_LEVEL = id("experience_level"), HELD_ITEM_TOOLTIP = id("held_item_tooltip"), MOUNT_HEALTH = id("mount_health"),
            MOB_EFFECTS = id("mob_effects"), OVERLAY_MESSAGE = id("overlay_message"), CHAT = id("chat");
}
