package dev.rick.jjk.hush;

import dev.rick.jjk.JJK;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.attribute.AmbientSounds;
import net.minecraft.world.attribute.BackgroundMusic;
import net.minecraft.world.attribute.EnvironmentAttributeSystem;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.MobSpawnSettings;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.joml.Vector4f;

import java.util.List;

/**
 * The Hush (docs/THE_HUSH.md): the player's own world with the life gone out of it. Its land is the overworld's own
 * generator with the world's own seed (mixin/hush/HushGeneratorMixin), so it matches whatever kind of world this is; no
 * structure is built in it and nothing of the game's own lives there. How it looks is decided here for the air and the
 * light, and on the screen by client/hush/HushLook.
 */
public final class Hush {
    public static final ResourceKey<Level> KEY = ResourceKey.create(Registries.DIMENSION, JJK.id("hush"));

    /** The one colour of its sky, and of everything too far to see. */
    public static final Vector3fc CHARCOAL = new Vector3f(0.200f, 0.209f, 0.226f);
    /** How far one sees on low ground and up on a height, and the heights between. */
    public static final float NEAR = 60, FAR = 210, LOW = 78, HIGH = 170;
    /** How much of that is clear air before the fog begins. */
    public static final float CLEAR = 0.2f;

    private Hush() {}

    public static boolean is(Level level) {
        return level != null && level.dimension() == KEY;
    }

    /** Where the fog closes for somebody looking from height {@code y}. */
    public static float sight(double y) {
        float k = (float) Math.clamp((y - LOW) / (HIGH - LOW), 0, 1);
        return NEAR + (FAR - NEAR) * k * k * (3 - 2 * k);
    }

    /** A story's own sky over its place, for the one who watches it: low, high, what falls from it, how much, and how much of it there is yet. */
    public record Sky(Vector3f low, Vector3f high, Vector3f light, float strength, float k) {}

    /** (This screen's; never set on a server.) */
    @org.jspecify.annotations.Nullable public static volatile Sky sky;

    private static Vector3fc mix(Vector3fc hush, java.util.function.Function<Sky, Vector3f> of) {
        Sky s = sky;
        return s == null ? hush : new Vector3f(hush).lerp(of.apply(s), s.k);
    }

    private static float mix(float hush, float open) {
        Sky s = sky;
        return s == null ? hush : hush + (open - hush) * s.k;
    }

    /** Over the Hush's air, on a screen only. */
    public static void story(EnvironmentAttributeSystem.Builder b) {
        b.addTimeBasedLayer(EnvironmentAttributes.SKY_COLOR, (v, tick) -> mix(v, Sky::low));
        b.addTimeBasedLayer(EnvironmentAttributes.FOG_COLOR, (v, tick) -> mix(v, Sky::low));
        b.addPositionalLayer(EnvironmentAttributes.FOG_START_DISTANCE, (v, at, biomes) -> mix(v, 50));
        b.addPositionalLayer(EnvironmentAttributes.FOG_END_DISTANCE, (v, at, biomes) -> mix(v, 150));
        b.addTimeBasedLayer(EnvironmentAttributes.SKY_LIGHT_COLOR, (v, tick) -> mix(v, Sky::light));
        b.addTimeBasedLayer(EnvironmentAttributes.SKY_LIGHT_FACTOR, (v, tick) -> sky instanceof Sky s ? mix(v, s.strength) : v);
    }

    /** Whether a story has let the light into the water (one can see down there). */
    public static volatile boolean sea;

    /** The last word on its air, whatever the biomes and the game have said. */
    public static void air(EnvironmentAttributeSystem.Builder b) {
        b.addConstantLayer(EnvironmentAttributes.SKY_COLOR, v -> CHARCOAL);
        b.addConstantLayer(EnvironmentAttributes.FOG_COLOR, v -> CHARCOAL);
        b.addPositionalLayer(EnvironmentAttributes.FOG_START_DISTANCE, (v, at, biomes) -> sight(at.y) * CLEAR);
        b.addPositionalLayer(EnvironmentAttributes.FOG_END_DISTANCE, (v, at, biomes) -> sight(at.y));
        b.addConstantLayer(EnvironmentAttributes.WATER_FOG_COLOR, v -> new Vector3f(0.012f, 0.014f, 0.017f));
        b.addTimeBasedLayer(EnvironmentAttributes.WATER_FOG_COLOR, (v, tick) -> sea ? new Vector3f(0.05f, 0.24f, 0.30f) : v);
        b.addConstantLayer(EnvironmentAttributes.WATER_FOG_START_DISTANCE, v -> -4f);
        b.addTimeBasedLayer(EnvironmentAttributes.WATER_FOG_START_DISTANCE, (v, tick) -> sea ? 0f : v);
        b.addConstantLayer(EnvironmentAttributes.WATER_FOG_END_DISTANCE, v -> 18f);
        b.addConstantLayer(EnvironmentAttributes.CLOUD_COLOR, v -> new Vector4f());
        b.addConstantLayer(EnvironmentAttributes.STAR_BRIGHTNESS, v -> 0f);
        b.addConstantLayer(EnvironmentAttributes.SKY_LIGHT_COLOR, v -> new Vector3f(0.86f, 0.93f, 1f));
        b.addConstantLayer(EnvironmentAttributes.SKY_LIGHT_FACTOR, v -> 0.72f);
        b.addConstantLayer(EnvironmentAttributes.AMBIENT_LIGHT_COLOR, v -> new Vector3f(0.075f, 0.08f, 0.09f));
        b.addConstantLayer(EnvironmentAttributes.SKY_LIGHT_LEVEL, v -> 4f);
        b.addConstantLayer(EnvironmentAttributes.AMBIENT_PARTICLES, v -> List.of());
        b.addConstantLayer(EnvironmentAttributes.BACKGROUND_MUSIC, v -> BackgroundMusic.EMPTY);
        b.addConstantLayer(EnvironmentAttributes.AMBIENT_SOUNDS, v -> AmbientSounds.EMPTY);
        b.addConstantLayer(EnvironmentAttributes.FIREFLY_BUSH_SOUNDS, v -> false);
        b.addConstantLayer(EnvironmentAttributes.NATURAL_MOB_SPAWNS, v -> MobSpawnSettings.EMPTY);
        b.addConstantLayer(EnvironmentAttributes.CREATURE_WORLD_GEN_SPAWN_PROBABILITY, v -> 0f);
        b.addConstantLayer(EnvironmentAttributes.BEES_STAY_IN_HIVE, v -> true);
    }

    /** Nothing of the game's own lives there: only what this mod puts in it. */
    public static boolean refuses(ServerLevel level, Entity e) {
        return is(level) && e instanceof Mob && !BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getNamespace().startsWith("jjk");
    }

    /** Operators, without a talisman: to the same spot in the other world, on safe ground. Null if there is no Hush. */
    public static ServerLevel cross(ServerPlayer p) {
        ServerLevel to = p.level().getServer().getLevel(is(p.level()) ? Level.OVERWORLD : KEY);
        if (to == null) return null;
        BlockPos at = p.blockPosition();
        HushBuilds.now(to, net.minecraft.world.level.ChunkPos.containing(at));
        Curtain.take(p.level(), to, p.position(), List.of(p), 0);
        return to;
    }
}
