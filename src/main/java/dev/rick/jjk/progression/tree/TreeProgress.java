package dev.rick.jjk.progression.tree;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * How far a player has come with one fighter: the insight they have had in all, what they have learned, and every kind of foe
 * they have beaten (each counts once). Kept by fighter; a fighter with none of this (from before there were trees, or picked by
 * an operator or in Creative) has everything.
 */
public record TreeProgress(int insight, List<String> learned, List<String> beaten) {
    public static final TreeProgress NEW = new TreeProgress(0, List.of(), List.of());

    public static final Codec<TreeProgress> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("insight").forGetter(TreeProgress::insight),
            Codec.STRING.listOf().fieldOf("learned").forGetter(TreeProgress::learned),
            Codec.STRING.listOf().fieldOf("beaten").forGetter(TreeProgress::beaten)).apply(i, TreeProgress::new));
    public static final Codec<Map<String, TreeProgress>> ALL = Codec.unboundedMap(Codec.STRING, CODEC);

    /** What is left to spend. */
    public int free(Trees.Tree tree) {
        int spent = 0;
        for (TreeNode n : tree.nodes()) if (learned.contains(n.id())) spent += n.cost();
        return insight - spent;
    }

    public TreeProgress more(int by) {
        return new TreeProgress(Math.max(0, insight + by), learned, beaten);
    }

    TreeProgress learn(String id) {
        return new TreeProgress(insight, plus(learned, id), beaten);
    }

    TreeProgress beat(String kind, int worth) {
        return new TreeProgress(insight + worth, learned, plus(beaten, kind));
    }

    private static List<String> plus(List<String> l, String s) {
        List<String> all = new ArrayList<>(l);
        all.add(s);
        return List.copyOf(all);
    }

    static Map<String, TreeProgress> with(Map<String, TreeProgress> all, String kit, TreeProgress p) {
        Map<String, TreeProgress> m = new HashMap<>(all);
        if (p == null) m.remove(kit);
        else m.put(kit, p);
        return Map.copyOf(m);
    }
}
