package dev.rick.jjk.registry;

import com.mojang.serialization.Codec;
import dev.rick.jjk.JJK;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;

public final class ModAttachments {
    /** Which character a player is playing; survives death and relogging. */
    public static final AttachmentType<String> CHARACTER = AttachmentRegistry.create(JJK.id("character"),
            b -> b.persistent(Codec.STRING).copyOnDeath());
    /** Set once a player has started out as nobody (first deaths on): whatever they are after that, they came by it. */
    public static final AttachmentType<Boolean> STARTED = AttachmentRegistry.create(JJK.id("started_as_nobody"),
            b -> b.persistent(Codec.BOOL).copyOnDeath());
    /** Set once they have been through the scene that teaches what is on a kit's Awakening key, by the scene ({@link dev.rick.jjk.sanctum.Lessons}). */
    public static final AttachmentType<java.util.List<String>> LESSONS = AttachmentRegistry.create(JJK.id("lessons"),
            b -> b.persistent(Codec.STRING.listOf()).copyOnDeath());
    /** Who somebody who is nobody yet wants to become: the Hush leads them there ({@link dev.rick.jjk.hush.Seek}). */
    public static final AttachmentType<String> SEEKS = AttachmentRegistry.create(JJK.id("seeks"), b -> b.persistent(Codec.STRING).copyOnDeath());
    /** What the Finger Bearer has made them look at once already: it does that to nobody twice ({@link dev.rick.jjk.bearer.FingerBearer}). */
    public static final AttachmentType<java.util.List<String>> TAUNTED = AttachmentRegistry.create(JJK.id("taunted"),
            b -> b.persistent(Codec.STRING.listOf()).copyOnDeath());
    /** Which of the disasters they have beaten ({@link dev.rick.jjk.disaster.Spoils}). */
    public static final AttachmentType<java.util.List<String>> DISASTERS = AttachmentRegistry.create(JJK.id("disasters"),
            b -> b.persistent(Codec.STRING.listOf()).copyOnDeath());
    /** How far they have come on each fighter's tree ({@link dev.rick.jjk.progression.tree.Trees}); no entry: nothing to earn. */
    public static final AttachmentType<java.util.Map<String, dev.rick.jjk.progression.tree.TreeProgress>> TREES = AttachmentRegistry.create(JJK.id("trees"),
            b -> b.persistent(dev.rick.jjk.progression.tree.TreeProgress.ALL).copyOnDeath()
                    .syncWith(net.minecraft.network.codec.ByteBufCodecs.fromCodec(dev.rick.jjk.progression.tree.TreeProgress.ALL).cast(), net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate.targetOnly()));
    /** Where they stood when they used a nether star, while it has them away in the Hush ({@link dev.rick.jjk.hush.StarCall}). */
    public static final AttachmentType<net.minecraft.core.GlobalPos> STAR_HOME = AttachmentRegistry.create(JJK.id("star_home"),
            b -> b.persistent(net.minecraft.core.GlobalPos.CODEC));
    /** Set once the barber of The Last Course has had them: a pompadour, for good (through death too), for everyone to see. */
    public static final AttachmentType<Boolean> POMPADOUR = AttachmentRegistry.create(JJK.id("pompadour"),
            b -> b.persistent(Codec.BOOL).copyOnDeath()
                    .syncWith(net.minecraft.network.codec.ByteBufCodecs.BOOL, net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate.all()));
    /** The Cursed Rifle's own reserve of cursed energy (it never needs a technique): kept per player, not on the item. */
    public static final AttachmentType<Float> RIFLE_ENERGY = AttachmentRegistry.create(JJK.id("rifle_energy"),
            b -> b.persistent(com.mojang.serialization.Codec.FLOAT).copyOnDeath());

    /**
     * The Cursed Item slot: the cursed tool a player has equipped (its moveset is theirs while it is there). Saved with
     * the player, and synced to everyone (others see the weapon drawn). Dropped on death like the inventory, unless
     * keepInventory (then it carries over).
     */
    public static final AttachmentType<net.minecraft.world.item.ItemStack> CURSED_ITEM = AttachmentRegistry.create(JJK.id("cursed_item"),
            b -> b.persistent(net.minecraft.world.item.ItemStack.OPTIONAL_CODEC)
                    .syncWith(net.minecraft.world.item.ItemStack.OPTIONAL_STREAM_CODEC, net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate.all()));
    /** With a technique and a cursed tool: whether the tool's moveset is the one in use (saved; synced for drawing it). */
    public static final AttachmentType<Boolean> TOOL_MOVESET = AttachmentRegistry.create(JJK.id("tool_moveset"),
            b -> b.persistent(Codec.BOOL).copyOnDeath()
                    .syncWith(net.minecraft.network.codec.ByteBufCodecs.BOOL, net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate.all()));
    /** Whether a player's cursed tool is drawn (its moveset in use), for everyone's view of them. Not saved: recomputed. */
    public static final AttachmentType<Boolean> TOOL_DRAWN = AttachmentRegistry.create(JJK.id("tool_drawn"),
            b -> b.syncWith(net.minecraft.network.codec.ByteBufCodecs.BOOL, net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate.all()));

    /** Mahito's wheel: what he can turn someone into, and what he has picked. */
    public static final AttachmentType<dev.rick.jjk.mahito.SoulWheel> SOUL_WHEEL = AttachmentRegistry.create(JJK.id("soul_wheel"),
            b -> b.persistent(dev.rick.jjk.mahito.SoulWheel.CODEC).copyOnDeath()
                    .syncWith(net.minecraft.network.codec.ByteBufCodecs.fromCodec(dev.rick.jjk.mahito.SoulWheel.CODEC).cast(), net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate.targetOnly()));
    /** On a body Mahito made: whose it is, and whether it fights for him. */
    public static final AttachmentType<dev.rick.jjk.mahito.Shaped> SHAPED = AttachmentRegistry.create(JJK.id("shaped"),
            b -> b.persistent(dev.rick.jjk.mahito.Shaped.CODEC));

    /** On a player Mahito has transfigured: the creature they are for now. */
    public static final AttachmentType<dev.rick.jjk.mahito.Worn> WORN = AttachmentRegistry.create(JJK.id("worn"),
            b -> b.persistent(dev.rick.jjk.mahito.Worn.CODEC)
                    .syncWith(net.minecraft.network.codec.ByteBufCodecs.fromCodec(dev.rick.jjk.mahito.Worn.CODEC).cast(), net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate.all()));

    /** The marks fights have left on someone, for everyone to see ({@link dev.rick.jjk.core.wounds.Wounds}). Gone with the life they were dealt in. */
    public static final AttachmentType<dev.rick.jjk.core.wounds.Wound.Body> WOUNDS = AttachmentRegistry.create(JJK.id("wounds"),
            b -> b.persistent(dev.rick.jjk.core.wounds.Wound.Body.CODEC)
                    .syncWith(dev.rick.jjk.core.wounds.Wound.Body.STREAM, net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate.all()));

    /** What the pedestals in the Hush have burned into their hand ({@link dev.rick.jjk.rest.Mark}), for everyone to see. */
    public static final AttachmentType<java.util.Map<String, dev.rick.jjk.rest.Mark>> MARKS = AttachmentRegistry.create(JJK.id("rest_marks"),
            b -> b.persistent(dev.rick.jjk.rest.Mark.CODEC).copyOnDeath()
                    .syncWith(net.minecraft.network.codec.ByteBufCodecs.fromCodec(dev.rick.jjk.rest.Mark.CODEC).cast(), net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate.all()));

    private ModAttachments() {}

    public static void init() {}
}
