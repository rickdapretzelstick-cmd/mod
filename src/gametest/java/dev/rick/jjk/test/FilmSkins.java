package dev.rick.jjk.test;

import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

/** The fighters' looks while a film runs (painted by tools/gen_film_skins.py): the hero's, and each dummy's. Never in the mod itself. */
public final class FilmSkins {
    /** No hearts or hotbar while the overlays are drawn (her darkness is one). */
    public static volatile boolean hideBars;
    /** Which look the player and the dummies wear; null: their own. */
    public static volatile String hero, dummy;
    /** A look for one dummy, by entity id. */
    public static final Map<Integer, String> BY_ID = new ConcurrentHashMap<>();
    /** The look behind each dummy's render state. */
    public static final Map<Object, String> STATES = new WeakHashMap<>();

    private FilmSkins() {}

    public static Identifier texture(String look) {
        return Identifier.fromNamespaceAndPath("jjk-test", "textures/skins/" + look + ".png");
    }

    public static PlayerSkin skin(String look) {
        var body = new ClientAsset.ResourceTexture(texture(look), texture(look));
        return PlayerSkin.insecure(body, null, null, look.equals("miwa") ? PlayerModelType.SLIM : PlayerModelType.WIDE);
    }

    public static String of(int id) {
        return BY_ID.getOrDefault(id, dummy);
    }
}
