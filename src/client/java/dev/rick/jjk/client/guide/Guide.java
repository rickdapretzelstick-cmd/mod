package dev.rick.jjk.client.guide;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.rick.jjk.JJK;
import dev.rick.jjk.core.Names;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What the guide book says ({@code assets/jjk/guide/guide.json}): chapters of blocks, which {@link GuideScreen} lays out over as
 * many pages as they take. In a text, {@code **these words**} are bold and {@code {skill_1}} is whatever that key is bound to.
 */
final class Guide {
    /** One thing on a page, still as it is written. */
    record Block(JsonObject is) {
        boolean has(String k) {
            return is.has(k);
        }

        String text(String k) {
            return is.has(k) ? is.get(k).getAsString() : "";
        }

        List<String> list(String k) {
            List<String> out = new ArrayList<>();
            for (JsonElement e : is.getAsJsonArray(k)) out.add(e.getAsString());
            return out;
        }
    }

    /** {@code left}: its tab is on the left edge (the fighters). */
    record Chapter(String id, String title, String icon, String portrait, int color, boolean left, List<Block> blocks) {}

    private Guide() {}

    static List<Chapter> read() {
        List<Chapter> out = new ArrayList<>();
        try (Reader in = Minecraft.getInstance().getResourceManager().openAsReader(JJK.id("guide/guide.json"))) {
            for (JsonElement e : JsonParser.parseReader(in).getAsJsonObject().getAsJsonArray("chapters")) {
                JsonObject o = e.getAsJsonObject();
                List<Block> blocks = new ArrayList<>();
                JsonArray all = o.getAsJsonArray("blocks");
                for (JsonElement b : all) blocks.add(new Block(b.getAsJsonObject()));
                out.add(new Chapter(o.get("id").getAsString(), o.get("title").getAsString(), o.has("icon") ? o.get("icon").getAsString() : "",
                        o.has("portrait") ? o.get("portrait").getAsString() : "", 0xFF000000 | Integer.parseInt(o.get("color").getAsString(), 16),
                        o.has("side") && o.get("side").getAsString().equals("left"), blocks));
            }
        } catch (Exception ex) {
            JJK.LOGGER.error("[guide] can't be read", ex);
        }
        return out;
    }

    static ItemStack item(String id) {
        return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(id)));
    }

    private static final Pattern MARK = Pattern.compile("\\*\\*(.+?)\\*\\*|\\{([a-z0-9_]+)}");

    static Component text(String s, int accent) {
        return text(Names.of(s), accent, false);
    }

    private static MutableComponent text(String s, int accent, boolean bold) {
        MutableComponent out = Component.empty();
        Matcher m = MARK.matcher(s);
        int at = 0;
        while (m.find()) {
            out.append(plain(s.substring(at, m.start()), bold));
            if (m.group(1) != null) out.append(text(m.group(1), accent, true));
            else out.append(Component.literal("[" + key(m.group(2)) + "]").withStyle(x -> x.withBold(true).withColor(accent & 0xFFFFFF)));
            at = m.end();
        }
        return out.append(plain(s.substring(at), bold));
    }

    private static MutableComponent plain(String s, boolean bold) {
        return bold ? Component.literal(s).withStyle(ChatFormatting.BOLD) : Component.literal(s);
    }

    /** What the player has bound a key to: one of ours ("skill_1") or one of the game's ("jump"). */
    static String key(String name) {
        @Nullable KeyMapping k = KeyMapping.get("key.jjk." + name);
        if (k == null) k = KeyMapping.get("key." + name);
        if (k == null) return name;
        if (k.isUnbound()) return "not set";
        return k.getTranslatedKeyMessage().getString().replace("Left Button", "Left Click").replace("Right Button", "Right Click");
    }
}
