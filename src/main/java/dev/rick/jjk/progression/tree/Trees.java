package dev.rick.jjk.progression.tree;

import dev.rick.jjk.registry.ModSounds;
import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.ability.AbilitySlot;
import dev.rick.jjk.core.ability.Casters;
import dev.rick.jjk.progression.tree.TreeNode.Kind;
import dev.rick.jjk.registry.ModAttachments;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Every fighter's tree (docs/SKILL_TREE.md). Who becomes one by a first death starts with moves 1 and 2, and learns the rest with
 * insight, which comes from beating a kind of foe they have never beaten before: each kind counts once. Once all the moves
 * are theirs the awakening can be learned, and from there it goes as it always did (it breaks the first time).
 * A Black Flash is always something further on, never what one starts with or can have first.
 *
 * <p>The grid: column 1 is what they start with, column 0 what is new to do with that, column 2 the other moves, columns 3 and
 * 4 what those can do besides, and the awakening stands at the end. Rows run from 0 to 4.
 */
public final class Trees {
    public static final int MOVE = 4, TWIST = 2, AWAKENING = 6;

    public record Tree(String kit, List<TreeNode> nodes) {
        @Nullable
        public TreeNode node(String id) {
            for (TreeNode n : nodes) if (n.id().equals(id)) return n;
            return null;
        }
    }

    private static final Map<String, Tree> TREES = new LinkedHashMap<>();

    static {
        new Maker("gojo")
                .start("blue", AbilitySlot.SKILL_1, "Lapse Blue", "Drags the one you are looking at to your feet, and kicks them.")
                .start("red", AbilitySlot.SKILL_2, "Reversal Red", "An orb that flies far and bursts.")
                .move("rapid_punches", AbilitySlot.SKILL_3, "Rapid Punches", "Locks someone close into a long flurry.")
                .move("teleport", AbilitySlot.SKILL_5, "Limitless", "You are right in front of whoever is under your crosshair.")
                .move("twofold_kick", AbilitySlot.SKILL_4, "Twofold Kick", "Two kicks up. The second goes through a block.")
                .twist("rapid_punches.face_grater", 3, 1, "Face Grater", "Limitless right after Rapid Punches: drag them along the floor by the face.", "rapid_punches", "teleport")
                .twist("rapid_punches.black_flash", 3, 0, "Black Flash", "The last of your Rapid Punches ends somebody nearly done for with a Black Flash.", "rapid_punches")
                .twist("red.limitless", 3, 2, "Point Blank", "Limitless while Red winds up: you fire it from right behind them.", "teleport")
                .awakening("Six Eyes", "The blindfold comes off.");
        new Maker("hakari")
                .start("reserve_balls", AbilitySlot.SKILL_1, "Reserve Balls", "A steel ball that bounces and stuns.")
                .start("shutter_doors", AbilitySlot.SKILL_2, "Shutter Doors", "Doors that shut on them from far off.")
                .move("rough_energy", AbilitySlot.SKILL_3, "Rough Energy", "A slow punch no block stops. In the air, a stomp.")
                .move("door_guard", AbilitySlot.SKILL_5, "Door Guard", "Hold as they swing: the doors answer.")
                .move("fever_breaker", AbilitySlot.SKILL_4, "Fever Breaker", "Kicks them up against his doors, then through.")
                .twist("reserve_balls.doors", 0, 2, "Balls and Doors", "Shutter Doors as the ball winds up: the doors rise where it lands.", "reserve_balls", "shutter_doors")
                .twist("fever_breaker.doors", 3, 4, "Fever Crush", "Shutter Doors as Fever Breaker winds up: an axe kick crushes them between the doors.", "fever_breaker")
                .awakening("Idle Death Gamble", "His domain. Three the same is a Jackpot.");
        new Maker("yuji")
                .start("cursed_strikes", AbilitySlot.SKILL_1, "Cursed Strikes", "Slides in with a flurry and a kick that stuns.")
                .start("crushing_blow", AbilitySlot.SKILL_2, "Crushing Blow", "Grabs, slams twice, flings them up.")
                .move("divergent_fist", AbilitySlot.SKILL_3, "Divergent Fist", "A punch whose force lands a beat later.")
                .move("combat_instincts", AbilitySlot.SKILL_5, "Combat Instincts", "Cancels a move as it winds up.")
                .move("manji_kick", AbilitySlot.SKILL_4, "Manji Kick", "A stance. Hit you in it, and you kick back.")
                .twist("divergent_fist.black_flash", 3, 0, "Black Flash", "Divergent Fist again as your body flashes white. You did it once. Do it yourself.", "divergent_fist")
                .twist("divergent_fist.chain", 4, 0, "Chain", "A Black Flash on someone's back can go on: up to four.", "divergent_fist.black_flash")
                .twist("combat_instincts.throw", 3, 2, "Throw", "By a barrel or an anvil, you punch it at them.", "combat_instincts")
                .awakening("King of Curses", "Somebody worse takes over.");
        new Maker("yuta")
                .start("severing_path", AbilitySlot.SKILL_1, "Severing Path", "A long slide into three cuts.")
                .start("resolute_slash", AbilitySlot.SKILL_2, "Resolute Slash", "Vanishes and cuts at the neck. Can't be blocked.")
                .move("outburst", AbilitySlot.SKILL_3, "Outburst", "Hold to charge a burst round you.")
                .move("rika", AbilitySlot.SKILL_5, "Rika", "She comes back, and this time she stays. Her moves are yours too.")
                .move("second_wind", AbilitySlot.SKILL_4, "Second Wind", "Runs in and slams them by the face.")
                .twist("severing_path.veilstep", 0, 1, "Veilstep", "Severing Path while walking backwards rolls you away.", "severing_path")
                .twist("outburst.full_stage", 3, 0, "Last Stage", "Outburst charges one step further.", "outburst")
                .twist("rika_launch.feint", 3, 2, "Feint", "Rika's Launch can be a trick.", "rika")
                .twist("second_wind.pummel", 3, 4, "Pummel", "Second Wind again once you have them: you keep hitting.", "second_wind")
                .twist("resolute_slash.black_flash", 4, 4, "Black Flash", "Resolute Slash again right as you reappear.", "second_wind.pummel")
                .awakening("True Love", "The two of you, and nothing held back.");
        new Maker("ryu")
                .start("granite_blast", AbilitySlot.SKILL_1, "Granite Blast", "A quick shot that stuns.")
                .start("unsatisfied", AbilitySlot.SKILL_2, "Unsatisfied", "Three blows and a toss, up close.")
                .move("second_helping", AbilitySlot.SKILL_3, "Second Helping", "Homes in on someone, even in the air, with an axe kick.")
                .move("restyle", AbilitySlot.SKILL_5, "Restyle", "Combs his hair. Cools him at once. (Until you have it he cools by himself, slowly.)")
                .move("appetizer", AbilitySlot.SKILL_4, "Appetizer", "Two blasts, then a ray out of the ground.")
                .twist("granite_blast.charged", 0, 1, "Full Charge", "Hold Granite Blast: one that goes through everybody.", "granite_blast")
                .twist("granite_blast.dash", 0, 0, "Looping Shot", "Granite Blast right after a dash forward loops round you and carries you on.", "granite_blast.charged")
                .awakening("Every Last Drop", "The whole meter in one beam.");
        new Maker("miwa")
                .start("three_beat", AbilitySlot.SKILL_1, "Three-Beat", "Three cuts, the last lifts them.")
                .start("evening_moon", AbilitySlot.SKILL_2, "Evening Moon", "Slips under a blow and cuts, even under a block.")
                .move("piercing_advance", AbilitySlot.SKILL_3, "Piercing Advance", "A lunge that carries them along.")
                .move("batto_circle", AbilitySlot.SKILL_5, "Batto Circle", "Plant your feet. In the circle you have a perfect draw and a parry.")
                .move("crosscut_pursuit", AbilitySlot.SKILL_4, "Crosscut Pursuit", "Chases them, up into the air too.")
                .twist("rising_moon", 3, 2, "Rising Moon", "In the circle, 3: a low draw that launches them.", "batto_circle")
                .twist("batto_rush", 4, 2, "Batto Rush", "In the circle, 4: cuts from every side.", "rising_moon")
                .awakening("Never Again", "The longer she waits, the farther one cut goes.");
        new Maker("mahito")
                .start("idle_transfiguration", AbilitySlot.SKILL_2, "Idle Transfiguration", "An open palm. Finish someone with it, and they are something else.")
                .start("soul_wheel", AbilitySlot.SKILL_5, "Soul Wheel", "Hold it to pick what they become.")
                .unmade("mahito_1", AbilitySlot.SKILL_1, 0).unmade("mahito_3", AbilitySlot.SKILL_3, 2).unmade("mahito_4", AbilitySlot.SKILL_4, 4);
    }

    private static final class Maker {
        private final String kit;
        private final List<TreeNode> nodes = new ArrayList<>();
        private int starts, moves;

        Maker(String kit) {
            this.kit = kit;
            TREES.put(kit, new Tree(kit, nodes));
        }

        Maker start(String id, AbilitySlot slot, String name, String text) {
            return add(new TreeNode(id, Kind.START, slot, name, text, 0, 1, 1 + 2 * starts++, List.of()));
        }

        /** The three there are to learn, from the top: on from move 1, from both, and from move 2. */
        Maker move(String id, AbilitySlot slot, String name, String text) {
            String a = nodes.get(0).id(), b = nodes.get(1).id();
            List<String> from = switch (moves) {
                case 0 -> List.of(a);
                case 1 -> List.of(a, b);
                default -> List.of(b);
            };
            return add(new TreeNode(id, Kind.MOVE, slot, name, text, MOVE, 2, 2 * moves++, from));
        }

        Maker twist(String id, int x, int y, String name, String text, String... needs) {
            return add(new TreeNode(id, Kind.TWIST, null, name, text, TWIST, x, y, List.of(needs)));
        }

        Maker unmade(String id, AbilitySlot slot, int y) {
            return add(new TreeNode(id, Kind.UNMADE, slot, "Not made yet", "This move is not in the game yet.", 0, 2, y, List.of()));
        }

        void awakening(String name, String text) {
            List<String> all = nodes.stream().filter(n -> n.kind() == Kind.MOVE).map(TreeNode::id).toList();
            add(new TreeNode(kit + ".awakening", Kind.AWAKENING, AbilitySlot.ULTIMATE, name, text, AWAKENING, 5, 2, all));
        }

        private Maker add(TreeNode n) {
            nodes.add(n);
            return this;
        }
    }

    private Trees() {}

    public static java.util.Collection<Tree> all() {
        return TREES.values();
    }

    @Nullable
    public static Tree of(@Nullable String kit) {
        return kit == null ? null : TREES.get(kit);
    }

    public static void init() {
        ServerLivingEntityEvents.AFTER_DEATH.register((dead, source) -> {
            if (source.getEntity() instanceof ServerPlayer p && p != dead) beat(p, dead);
        });
    }

    // ---------------------------------------------------------------- where somebody stands

    /** How far {@code p} has come with {@code kit}, or null if there is nothing for them to earn: all of it is theirs. */
    @Nullable
    public static TreeProgress progress(Player p, String kit) {
        if (!JJKConfig.get().tree.enabled) return null;
        return p.getAttachedOrElse(ModAttachments.TREES, Map.of()).get(kit);
    }

    /** Whether {@code e} may do what {@code key} stands for (a move's id or a twist's). What is on no tree, anybody may. */
    public static boolean allows(@Nullable LivingEntity e, String key) {
        if (!(e instanceof ServerPlayer p)) return true;
        String kit = p.getAttached(ModAttachments.CHARACTER);
        Tree tree = of(kit);
        TreeProgress at = tree == null ? null : progress(p, kit);
        if (at == null) return true;
        TreeNode n = tree.node(key);
        return n == null || has(at, n);
    }

    public static boolean has(TreeProgress at, TreeNode n) {
        return n.kind() == Kind.START || at.learned().contains(n.id());
    }

    /** Whether everything it takes before {@code n} is there (but for the insight). */
    public static boolean open(Tree tree, TreeProgress at, TreeNode n) {
        if (n.kind() == Kind.UNMADE) return false;
        for (String s : n.needs()) {
            TreeNode before = tree.node(s);
            if (before != null && !has(at, before)) return false;
        }
        return true;
    }

    private static void set(ServerPlayer p, String kit, @Nullable TreeProgress at) {
        p.setAttached(ModAttachments.TREES, TreeProgress.with(p.getAttachedOrElse(ModAttachments.TREES, Map.of()), kit, at));
        AbilityCaster c = Casters.getOrNull(p);
        // (The moves they can't use yet aren't on the HUD.)
        if (c != null) c.markDirty();
    }

    /** They have just become this fighter: from here they earn it. */
    public static void begin(ServerPlayer p, String kit) {
        if (JJKConfig.get().tree.enabled && of(kit) != null) set(p, kit, TreeProgress.NEW);
    }

    /** All of it is theirs, and nothing is kept of how they got there. */
    public static void all(ServerPlayer p, String kit) {
        set(p, kit, null);
    }

    public static void insight(ServerPlayer p, String kit, int by) {
        TreeProgress at = progress(p, kit);
        if (at != null) set(p, kit, at.more(by));
    }

    // ---------------------------------------------------------------- earning it

    /** How much there is to learn from a foe, and what kind it is; null if it is none. */
    @Nullable
    private static String kind(LivingEntity dead) {
        if (dead instanceof ServerPlayer o) {
            String who = o.getAttached(ModAttachments.CHARACTER);
            return who == null || who.isEmpty() ? null : "fighter." + who;
        }
        // (Nothing out of Mahito's hands: he could make himself one of each.)
        if (!(dead instanceof Enemy) || dead.hasAttached(ModAttachments.SHAPED)) return null;
        return BuiltInRegistries.ENTITY_TYPE.getKey(dead.getType()).toString();
    }

    public static int worth(LivingEntity dead) {
        if (dead instanceof Player) return 3;
        float hp = dead.getMaxHealth();
        return hp >= 80 ? 4 : hp >= 40 ? 2 : 1;
    }

    private static void beat(ServerPlayer p, LivingEntity dead) {
        String kit = p.getAttached(ModAttachments.CHARACTER);
        Tree tree = of(kit);
        TreeProgress at = tree == null || p.gameMode.getGameModeForPlayer().isCreative() ? null : progress(p, kit);
        String kind = at == null ? null : kind(dead);
        if (kind == null) return;
        var den = dev.rick.jjk.curse.Lairs.den(dead);
        if (at.beaten().contains(kind)) {
            // (The others of a kind that come for whoever has beaten it: something, but not much.)
            int again = JJKConfig.get().lairs.again;
            if (again <= 0 || den != null || !(dead instanceof dev.rick.jjk.curse.KoGuy || dead instanceof dev.rick.jjk.curse.Shaggy || dead instanceof dev.rick.jjk.curse.Mannequin || dead instanceof dev.rick.jjk.disaster.Disaster)) return;
            insight(p, kit, again);
            p.sendSystemMessage(Component.literal("Another ").append(dead.getType().getDescription()).append(Component.literal(" beaten. ")).withStyle(ChatFormatting.GRAY)
                    .append(Component.literal("+" + again + " insight").withStyle(ChatFormatting.AQUA)));
            return;
        }
        int worth = den == null ? worth(dead) : den.worth;
        int before = at.free(tree);
        at = at.beat(kind, worth);
        set(p, kit, at);
        p.sendSystemMessage(Component.literal("First " ).append(dead.getType().getDescription()).append(Component.literal(" beaten. "))
                .withStyle(ChatFormatting.GRAY).append(Component.literal("+" + worth + " insight").withStyle(ChatFormatting.AQUA)));
        p.level().playSound(null, p.blockPosition(), ModSounds.get("real_shimmer"), SoundSource.PLAYERS, 0.9f, 1.2f);
        // Only when there is something new they can have for it.
        int now = at.free(tree);
        for (TreeNode n : tree.nodes()) {
            if (has(at, n) || !open(tree, at, n) || n.cost() > now || n.cost() <= before) continue;
            p.sendSystemMessage(Component.literal("You can learn something new. Press ").append(Component.keybind("key.jjk.tree")).withStyle(ChatFormatting.AQUA));
            break;
        }
    }

    /** {@code p} learns {@code id} on the tree of the fighter they are. Null once it is theirs, or why not. */
    @Nullable
    public static String learn(ServerPlayer p, String id) {
        return learn(p, p.getAttachedOrElse(ModAttachments.CHARACTER, ""), id);
    }

    /** On {@code kit}'s tree: in Survival only on that of the fighter they are, in Creative on anybody's. */
    @Nullable
    public static String learn(ServerPlayer p, String kit, String id) {
        if (!p.gameMode.getGameModeForPlayer().isCreative() && !kit.equals(p.getAttached(ModAttachments.CHARACTER))) return "You are somebody else.";
        Tree tree = of(kit);
        if (tree == null) return "You are no fighter yet.";
        TreeProgress at = progress(p, kit);
        if (at == null) return "All of it is yours already.";
        TreeNode n = tree.node(id);
        if (n == null || n.kind() == Kind.UNMADE) return "There is no such thing.";
        if (has(at, n)) return "You know that already.";
        if (p.gameMode.getGameModeForPlayer().isCreative()) {
            // Anything, for nothing, and with it whatever comes before it.
            at = free(tree, at, n);
        } else if (!open(tree, at, n)) return "Something else comes first.";
        else if (at.free(tree) < n.cost()) return "You need " + (n.cost() - at.free(tree)) + " more insight.";
        else at = at.learn(id);
        set(p, kit, at);
        p.level().playSound(null, p.blockPosition(), n.kind() == Kind.TWIST ? ModSounds.get("real_shimmer") : ModSounds.get("real_level"), SoundSource.PLAYERS, 0.9f, n.kind() == Kind.AWAKENING ? 0.6f : 1.1f);
        return null;
    }

    /** (What it costs is given along with it: back in Survival they owe nothing.) */
    private static TreeProgress free(Tree tree, TreeProgress at, TreeNode n) {
        if (has(at, n)) return at;
        for (String s : n.needs()) {
            TreeNode before = tree.node(s);
            if (before != null) at = free(tree, at, before);
        }
        return at.more(n.cost()).learn(n.id());
    }

    /** In Creative: back to the two moves one starts with, to go through it (again). */
    public static void over(ServerPlayer p, String kit) {
        if (p.gameMode.getGameModeForPlayer().isCreative()) begin(p, kit);
    }

    /** They pressed something they haven't learned. */
    public static void hint(LivingEntity e) {
        if (e instanceof ServerPlayer p) p.sendOverlayMessage(Component.literal("You haven't learned that yet. ").append(Component.keybind("key.jjk.tree")).append(Component.literal(" opens your tree.")).withStyle(ChatFormatting.GRAY));
    }
}
