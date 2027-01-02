package dev.rick.jjk.test;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.rick.jjk.core.character.CharacterService;
import dev.rick.jjk.core.character.Characters;
import dev.rick.jjk.guide.GuideBook;
import dev.rick.jjk.hush.Hush;
import dev.rick.jjk.hush.HushPlaces;
import dev.rick.jjk.hush.Seek;
import dev.rick.jjk.hush.StarCall;
import dev.rick.jjk.sanctum.Lessons;
import dev.rick.jjk.sanctum.Sanctum;
import dev.rick.jjk.sanctum.Sanctums;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The guide book (guide/GuideBook), and the nether star that stands in for a way to a scene (hush/StarCall). */
public class GuideTests {
    /** A book and coal, or charcoal. */
    @GameTest
    public void aBookAndCoalMakeTheGuide(GameTestHelper h) {
        for (var ink : List.of(Items.COAL, Items.CHARCOAL)) {
            CraftingInput in = CraftingInput.of(2, 1, List.of(new ItemStack(Items.BOOK), new ItemStack(ink)));
            var r = h.getLevel().getServer().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, in, h.getLevel());
            h.assertTrue(r.isPresent() && r.get().value().assemble(in).is(GuideBook.ITEM), "It makes the guide: " + ink);
        }
        h.succeed();
    }

    /** Every item it shows is one, and every link in it leads somewhere. */
    @GameTest
    public void whatTheGuideShowsExists(GameTestHelper h) {
        JsonObject book = JsonParser.parseReader(new InputStreamReader(GuideBook.class.getResourceAsStream("/assets/jjk/guide/guide.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        Set<String> ids = new HashSet<>();
        for (JsonElement c : book.getAsJsonArray("chapters")) ids.add(c.getAsJsonObject().get("id").getAsString());
        for (String kit : List.of("gojo", "yuji", "yuta", "hakari", "ryu", "miwa")) h.assertTrue(ids.contains(kit), kit + " is in it");
        for (JsonElement c : book.getAsJsonArray("chapters")) {
            if (c.getAsJsonObject().has("icon")) item(h, c.getAsJsonObject().get("icon"));
            for (JsonElement e : c.getAsJsonObject().getAsJsonArray("blocks")) {
                JsonObject b = e.getAsJsonObject();
                if (b.has("item")) item(h, b.get("item"));
                if (b.has("result")) item(h, b.get("result"));
                if (b.has("recipe")) for (JsonElement i : b.getAsJsonArray("recipe")) item(h, i);
                if (b.has("link")) h.assertTrue(ids.contains(b.get("link").getAsString()), "Leads nowhere: " + b);
            }
        }
        h.succeed();
    }

    private static void item(GameTestHelper h, JsonElement id) {
        h.assertTrue(BuiltInRegistries.ITEM.containsKey(Identifier.parse(id.getAsString())), "No such item: " + id);
    }

    private static ServerPlayer holder(GameTestHelper h, String kit, int up) {
        ServerLevel level = h.getLevel();
        BlockPos at = h.absolutePos(new BlockPos(3, up, 3));
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) level.setBlockAndUpdate(at.offset(x, -1, z), Blocks.STONE.defaultBlockState());
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        p.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
        p.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0f, 0f);
        CharacterService.assign(p, kit == null ? null : Characters.get(kit));
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.NETHER_STAR, 2));
        return p;
    }

    private static void use(ServerPlayer p) {
        p.gameMode.useItem(p, p.level(), p.getMainHandItem(), InteractionHand.MAIN_HAND);
    }

    /** One star: there, through the scene, and back to the very spot, with the other star still in hand and the awakening learnt. */
    @GameTest(maxTicks = 1200)
    public void aStarTakesThemToTheirSceneAndBack(GameTestHelper h) {
        ServerPlayer p = holder(h, "miwa", 90);
        Vec3 from = p.position();
        h.assertTrue(!Lessons.learned(p, "miwa"), "Not known yet");
        // (What waits before it they have beaten: {@link #whoeverWalksInFacesTheFingerBearerFirst}.)
        Lessons.faced(p, Sanctum.LAST_CROSSING);
        String why = StarCall.begin(p, p.getMainHandItem());
        h.assertTrue(why == null, "Refused: " + why);
        h.assertTrue(StarCall.away(p) && p.getMainHandItem().getCount() == 1, "It takes one, and they are called: " + p.getMainHandItem());
        use(p);
        h.assertTrue(p.getMainHandItem().getCount() == 1, "Not a second one on the way");
        boolean[] was = {false, false};
        ServerLevel hush = h.getLevel().getServer().getLevel(Hush.KEY);
        var place = HushPlaces.call(hush, Sanctum.LAST_CROSSING);
        h.onEachTick(() -> {
            // (A test server's ticks run far faster than ground is made: it has it there at once.)
            if (!was[1] && place.isDone()) {
                was[1] = true;
                ChunkPos c = ChunkPos.containing(place.join().heart());
                for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) hush.getChunk(c.x() + x, c.z() + z);
            }
            if (!was[0] && Sanctums.playing(p)) {
                was[0] = true;
                h.assertTrue(Hush.is(p.level()), "The scene is in the Hush");
                h.runAfterDelay(5, () -> Sanctums.skip(p));
            }
        });
        h.succeedWhen(() -> {
            h.assertTrue(was[0], "The scene plays");
            h.assertTrue(!StarCall.away(p) && p.level() == h.getLevel(), "They are home");
            h.assertTrue(p.position().distanceTo(from) < 1.5, "Where they were: " + p.position().distanceTo(from));
            h.assertTrue(p.getMainHandItem().is(Items.NETHER_STAR) && p.getMainHandItem().getCount() == 1, "With what they had");
            h.assertTrue(Lessons.learned(p, "miwa"), "And they know it");
        });
    }

    /** Who one wants to become is where the Hush leads; who picks nothing is led to the nearest; what isn't there to pick changes nothing. */
    @GameTest(maxTicks = 400)
    public void oneIsLedToWhoeverOnePicks(GameTestHelper h) {
        ServerLevel hush = h.getLevel().getServer().getLevel(Hush.KEY);
        var all = HushPlaces.all(hush);
        hush.getServer().managedBlock(all::isDone);
        ServerPlayer p = holder(h, null, 85);
        HushPlaces.Place near = HushPlaces.nearest(hush, p.position(), true);
        h.assertTrue(near != null, "Something is still to be had");
        h.assertTrue(Seek.picked(p) == null && Seek.goal(hush, p).name().equals(near.title()), "The nearest: " + Seek.goal(hush, p));
        for (var t : dev.rick.jjk.firstdeath.Thought.values()) {
            Sanctum s = java.util.Arrays.stream(Sanctum.values()).filter(k -> !k.teaches && k.gives == t).findFirst().orElseThrow();
            if (HushPlaces.given(hush.getServer(), s)) continue;
            Seek.pick(p, t.id);
            Seek.Goal g = Seek.goal(hush, p);
            h.assertTrue(Seek.picked(p) == t && g.name().equals(HushPlaces.find(hush, s).title()) && g.color() == t.color, t.id + ": " + g);
            h.assertTrue(g.at().distanceTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(HushPlaces.find(hush, s).heart())) < 0.01, "Where it stands");
        }
        var last = Seek.picked(p);
        Seek.pick(p, "mahito");
        h.assertTrue(Seek.picked(p) == last, "Nobody else");
        // With an item on them they are on their way home: nowhere.
        p.getInventory().add(new ItemStack(dev.rick.jjk.firstdeath.Keepsakes.of(dev.rick.jjk.firstdeath.Thought.YUJI)));
        h.assertTrue(Seek.goal(hush, p) == null, "They have what they came for");
        h.succeed();
    }

    /** A fighter is led to the next curse they haven't beaten, and picks nobody. */
    @GameTest(maxTicks = 400)
    public void aFighterIsLedToWhatIsNext(GameTestHelper h) {
        ServerLevel hush = h.getLevel().getServer().getLevel(Hush.KEY);
        var all = dev.rick.jjk.hush.HushLairs.all(hush);
        hush.getServer().managedBlock(all::isDone);
        ServerPlayer p = holder(h, "ryu", 80);
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        Seek.pick(p, "gojo");
        h.assertTrue(Seek.picked(p) == null, "They are somebody already");
        var den = dev.rick.jjk.curse.Lairs.next(p);
        Seek.Goal g = Seek.goal(hush, p);
        h.assertTrue(den != null && g != null && g.name().equals(den.lair.title), "The next curse: " + g);
        // And once their awakening has broken, to what it is behind.
        Lessons.broke(p, "ryu");
        g = Seek.goal(hush, p);
        h.assertTrue(g != null && g.name().equals(dev.rick.jjk.curse.Lair.DETENTION_CENTRE.title), "The detention centre: " + g);
        h.succeed();
    }

    /** Nobody has no scene, and keeps the star. */
    @GameTest
    public void aStarDoesNothingForNobody(GameTestHelper h) {
        ServerPlayer p = holder(h, null, 95);
        h.assertTrue(StarCall.begin(p, p.getMainHandItem()) != null, "Refused");
        use(p);
        h.assertTrue(!StarCall.away(p) && p.getMainHandItem().getCount() == 2, "Nothing happens");
        h.succeed();
    }

    /** Yuji's star, as far as the hall; then {@code there} once a tick. */
    private static boolean[] fight(GameTestHelper h, ServerPlayer p, java.util.function.Consumer<dev.rick.jjk.bearer.Bout> there) {
        ServerLevel hush = h.getLevel().getServer().getLevel(Hush.KEY);
        var place = HushPlaces.call(hush, Sanctum.KING_TAKES_OVER);
        // (A test server's ticks don't wait for anybody to look for a place.)
        hush.getServer().managedBlock(place::isDone);
        String why = StarCall.begin(p, p.getMainHandItem());
        h.assertTrue(why == null, "Refused: " + why);
        boolean[] was = {false, false};
        h.onEachTick(() -> {
            if (!was[1] && place.isDone()) {
                was[1] = true;
                ChunkPos c = ChunkPos.containing(place.join().heart());
                for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) hush.getChunk(c.x() + x, c.z() + z);
            }
            var b = dev.rick.jjk.bearer.Bout.of(p);
            if (b != null && b.curse() != null) {
                // (A test server runs only the one chunk a player stands in; any other has the whole hall within its simulation distance.)
                hush.getChunkSource().addTicketWithRadius(net.minecraft.server.level.TicketType.PORTAL, ChunkPos.containing(b.curse().blockPosition()), 4);
                if (!was[0]) {
                    h.assertTrue(Hush.is(p.level()) && p.level().getBlockState(p.blockPosition().below()).isSolidRender(), "On a floor, in the Hush");
                    h.assertTrue(!Sanctums.playing(p), "No scene yet");
                }
                was[0] = true;
                there.accept(b);
            }
        });
        return was;
    }

    private static void blow(net.minecraft.world.entity.LivingEntity to, net.minecraft.world.entity.LivingEntity by, float damage) {
        ServerLevel l = (ServerLevel) to.level();
        to.hurtServer(l, dev.rick.jjk.registry.ModDamageTypes.source(l, dev.rick.jjk.registry.ModDamageTypes.MELEE, by, by), damage);
    }

    /** What a star brings Yuji to: the Finger Bearer; and when that is beaten, the scene; and then home. (One after the other: there is one hall. Lost first.) */
    @GameTest(maxTicks = 3000)
    public void aStarTakesYujiToTheFingerBearer(GameTestHelper h) {
        ServerPlayer p = holder(h, "yuji", 100);
        Vec3 from = p.position();
        int[] part = {0};
        boolean[] scene = {false};
        String[] when = {""};
        boolean[] was = fight(h, p, b -> {
            if (part[0] == 0) {
                part[0] = 1;
                p.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
                p.hasChangedDimension();
                float had = p.getHealth();
                blow(p, b.curse(), 9999);
                h.assertTrue(p.isAlive() && p.getHealth() > 1, "Nobody dies of it");
                h.assertTrue(p.getHealth() < p.getMaxHealth() * 0.6, "But that was it: " + had + " " + p.getHealth() + " of " + p.getMaxHealth());
            } else if (part[0] == 2) {
                part[0] = 3;
                when[0] += " second fight at " + h.getTick();
                b.curse().setCold(true);
                blow(b.curse(), p, 9999);
                h.assertTrue(b.curse().mood() == dev.rick.jjk.bearer.FingerBearer.Mood.DOWN, "On its knees: " + b.curse().mood());
            }
        });
        h.onEachTick(() -> {
            if (part[0] == 1 && !StarCall.away(p)) {
                h.assertTrue(p.level() == h.getLevel() && p.position().distanceTo(from) < 1.5, "Home again");
                h.assertTrue(p.getMainHandItem().getCount() == 2, "With both stars: " + p.getMainHandItem());
                h.assertTrue(!Lessons.learned(p, "yuji"), "And none the wiser");
                part[0] = 2;
                when[0] += " home at " + h.getTick();
                String why = StarCall.begin(p, p.getMainHandItem());
                h.assertTrue(why == null, "Refused: " + why);
            }
            if (!scene[0] && Sanctums.playing(p)) {
                h.assertTrue(part[0] == 3, "Not before it is beaten");
                scene[0] = true;
                h.runAfterDelay(5, () -> Sanctums.skip(p));
            }
        });
        h.succeedWhen(() -> {
            h.assertTrue(was[0] && scene[0], "The fight, and the scene: " + was[0] + " " + part[0] + " " + StarCall.away(p) + " " + p.level().dimension() + " " + p.position() + " " + when[0] + " " + state(p));
            h.assertTrue(!StarCall.away(p) && p.level() == h.getLevel(), "They are home");
            h.assertTrue(p.getMainHandItem().getCount() == 1, "One star it cost");
            h.assertTrue(Lessons.learned(p, "yuji"), "And they know it");
        });
    }

    /** They walk into the detention centre's hall. It makes its entrance, in a hall of their own; lost, they are at the door, and the next time it is only
     * there; beaten it comes apart; the scene; the door. From then on the hall is as empty for them as it is for everybody else. */
    @GameTest(maxTicks = 3000)
    public void whoeverWalksInFacesTheFingerBearerFirst(GameTestHelper h) {
        ServerPlayer p = holder(h, "hakari", 110), none = holder(h, null, 115);
        ServerLevel hush = h.getLevel().getServer().getLevel(Hush.KEY);
        var lairs = dev.rick.jjk.hush.HushLairs.all(hush);
        hush.getServer().managedBlock(lairs::isDone);
        var call = HushPlaces.call(hush, Sanctum.THE_FEVER);
        hush.getServer().managedBlock(call::isDone);
        BlockPos heart = dev.rick.jjk.bearer.Chamber.heart(hush), own = dev.rick.jjk.bearer.Bout.free(hush, heart);
        Vec3 in = Vec3.atBottomCenterOf(heart.offset(1, 0, -17)), step = Vec3.atBottomCenterOf(dev.rick.jjk.bearer.Chamber.step(heart));
        for (BlockPos at : List.of(heart, own, call.join().heart())) {
            ChunkPos c = ChunkPos.containing(at);
            for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) hush.getChunk(c.x() + x, c.z() + z);
        }
        for (int x = -2; x <= 2; x++) for (int z = -3; z <= 2; z++) dev.rick.jjk.hush.HushBuilds.now(hush, ChunkPos.containing(heart.offset(x * 14, 0, z * 14)));
        for (int z = -30; z < -14; z++) for (int y = 0; y < 2; y++)
            h.assertTrue(hush.getBlockState(heart.offset(1, y, z)).getCollisionShape(hush, heart.offset(1, y, z)).isEmpty(), "One can walk in: " + z);
        h.assertTrue(hush.getBlockState(heart.below()).isSolidRender() && hush.getBlockState(heart.offset(20, 20, 0)).isSolidRender(), "It stands");
        none.teleportTo(hush, in.x, in.y, in.z, java.util.Set.of(), 0, 0, true);
        p.teleportTo(hush, in.x, in.y, in.z, java.util.Set.of(), 0, 0, true);
        int[] part = {0}, wait = {0};
        boolean[] scene = {false}, seen = {false};
        h.onEachTick(() -> {
            hush.getChunkSource().addTicketWithRadius(net.minecraft.server.level.TicketType.PORTAL, ChunkPos.containing(own), 4);
            h.assertTrue(!StarCall.away(none), "Nobody else is taken anywhere");
            var b = dev.rick.jjk.bearer.Bout.of(p);
            boolean on = b != null && b.curse() != null;
            if (on) p.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
            if (on) p.hasChangedDimension();
            if (on && b.enters()) {
                h.assertTrue(part[0] == 0, "It makes an entrance once");
                seen[0] = true;
                h.assertTrue(p.position().distanceTo(Vec3.atBottomCenterOf(own)) < 20 && hush.getBlockState(own.offset(1, 1, -20)).isSolidRender(), "In their own hall, its door shut");
                return;
            }
            if (on && part[0] == 0) {
                part[0] = 1;
                blow(p, b.curse(), 9999);
            } else if (part[0] == 1 && !StarCall.away(p)) {
                h.assertTrue(Hush.is(p.level()) && p.position().distanceTo(step) < 1.5, "At its door: " + p.position());
                if (++wait[0] == 30) {
                    part[0] = 3;
                    p.teleportTo(hush, in.x, in.y, in.z, java.util.Set.of(), 0, 0, true);
                }
            } else if (on && part[0] == 3) {
                part[0] = 4;
                b.curse().setCold(true);
                blow(b.curse(), p, 9999);
            } else if (on && part[0] == 4) h.assertTrue(b.curse().mood() != dev.rick.jjk.bearer.FingerBearer.Mood.RISE, "It doesn't get up for them");
            if (!scene[0] && Sanctums.playing(p)) {
                h.assertTrue(part[0] == 4, "Not before it is beaten: " + part[0]);
                scene[0] = true;
                h.runAfterDelay(5, () -> Sanctums.skip(p));
            }
            if (scene[0] && part[0] == 4 && !StarCall.away(p)) {
                part[0] = 5;
                wait[0] = 0;
                h.assertTrue(Lessons.learned(p, "hakari") && p.position().distanceTo(step) < 1.5, "And they know it, and are at the door: " + p.position());
                h.assertTrue(p.getMainHandItem().getCount() == 2, "And no star was asked for");
                p.teleportTo(hush, in.x, in.y, in.z, java.util.Set.of(), 0, 0, true);
            } else if (part[0] == 5) {
                h.assertTrue(!StarCall.away(p), "There is nobody here for them any more");
                wait[0]++;
            }
        });
        h.succeedWhen(() -> h.assertTrue(seen[0] && part[0] == 5 && wait[0] > 20, "Done: " + part[0] + " " + StarCall.away(p) + " " + p.position() + " " + state(p)));
    }

    /** What has become of their fight, for when it doesn't end. */
    private static String state(ServerPlayer p) {
        var b = dev.rick.jjk.bearer.Bout.of(p);
        var c = b == null ? null : b.curse();
        return c == null ? "no curse, " + b : c.mood() + " " + c.getHealth() + " ticked " + c.tickCount + " ticking here: " + ((ServerLevel) c.level()).isPositionEntityTicking(c.blockPosition());
    }
}
