package dev.rick.jjk.progression.tree;

import dev.rick.jjk.core.ability.AbilitySlot;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * One button on a fighter's tree.
 *
 * @param id    what it opens: a move's ability id, or the key the code asks for a twist by ({@code divergent_fist.black_flash})
 * @param slot  the key a move is on, or null for a twist (something new a move you have can do)
 * @param cost  insight it takes
 * @param x     its column and {@code y} its row (see {@link Trees})
 * @param needs what has to be learned before it
 */
public record TreeNode(String id, Kind kind, @Nullable AbilitySlot slot, String name, String text, int cost, int x, int y, List<String> needs) {
    public enum Kind {
        /** Theirs from the first death on. */
        START,
        MOVE,
        TWIST,
        AWAKENING,
        /** Not in the game yet (Mahito): shown, never to be had. */
        UNMADE
    }
}
