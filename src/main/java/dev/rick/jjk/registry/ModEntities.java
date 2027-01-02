package dev.rick.jjk.registry;

import dev.rick.jjk.JJK;
import dev.rick.jjk.entity.BlueEntity;
import dev.rick.jjk.entity.HollowPurpleEntity;
import dev.rick.jjk.entity.RedEntity;
import dev.rick.jjk.entity.TrainingDummy;
import dev.rick.jjk.entity.PachinkoBallEntity;
import dev.rick.jjk.entity.HakariDoorEntity;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

public final class ModEntities {
    public static final EntityType<BlueEntity> BLUE = register("blue",
            EntityType.Builder.<BlueEntity>of(BlueEntity::new, MobCategory.MISC).sized(1f, 1f).noSave().noSummon().fireImmune()
                    .clientTrackingRange(10).updateInterval(1).noLootTable());
    public static final EntityType<RedEntity> RED = register("red",
            EntityType.Builder.<RedEntity>of(RedEntity::new, MobCategory.MISC).sized(0.6f, 0.6f).noSave().noSummon().fireImmune()
                    .clientTrackingRange(10).updateInterval(1).noLootTable());
    public static final EntityType<HollowPurpleEntity> HOLLOW_PURPLE = register("hollow_purple",
            EntityType.Builder.<HollowPurpleEntity>of(HollowPurpleEntity::new, MobCategory.MISC).sized(1.5f, 1.5f).noSave().noSummon().fireImmune()
                    .clientTrackingRange(16).updateInterval(1).noLootTable());
    public static final EntityType<PachinkoBallEntity> PACHINKO_BALL = register("pachinko_ball",
            EntityType.Builder.<PachinkoBallEntity>of(PachinkoBallEntity::new, MobCategory.MISC).sized(0.35f, 0.35f).noSave().noSummon().fireImmune()
                    .clientTrackingRange(8).updateInterval(1).noLootTable());
    public static final EntityType<HakariDoorEntity> HAKARI_DOOR = register("hakari_door",
            EntityType.Builder.<HakariDoorEntity>of(HakariDoorEntity::new, MobCategory.MISC).sized(1.2f, 2.6f).noSave().noSummon().fireImmune()
                    .clientTrackingRange(8).updateInterval(1).noLootTable());
    public static final EntityType<dev.rick.jjk.entity.ThrownPropEntity> THROWN_PROP = register("thrown_prop",
            EntityType.Builder.<dev.rick.jjk.entity.ThrownPropEntity>of(dev.rick.jjk.entity.ThrownPropEntity::new, MobCategory.MISC).sized(0.9f, 0.9f).noSave().noSummon().fireImmune()
                    .clientTrackingRange(8).updateInterval(1).noLootTable());
    public static final EntityType<dev.rick.jjk.entity.FireArrowEntity> FIRE_ARROW = register("fire_arrow",
            EntityType.Builder.<dev.rick.jjk.entity.FireArrowEntity>of(dev.rick.jjk.entity.FireArrowEntity::new, MobCategory.MISC).sized(0.6f, 0.6f).noSave().noSummon().fireImmune()
                    .clientTrackingRange(16).updateInterval(1).noLootTable());
    public static final EntityType<dev.rick.jjk.yuta.RikaEntity> RIKA = register("rika",
            EntityType.Builder.<dev.rick.jjk.yuta.RikaEntity>of(dev.rick.jjk.yuta.RikaEntity::new, MobCategory.MISC).sized(1.4f, 3.4f).noSave().noSummon().fireImmune()
                    .clientTrackingRange(12).updateInterval(1).noLootTable());
    public static final EntityType<dev.rick.jjk.yuta.DomainBladeEntity> DOMAIN_BLADE = register("domain_blade",
            EntityType.Builder.<dev.rick.jjk.yuta.DomainBladeEntity>of(dev.rick.jjk.yuta.DomainBladeEntity::new, MobCategory.MISC).sized(0.4f, 1.4f).noSave().noSummon().fireImmune()
                    .clientTrackingRange(10).updateInterval(1).noLootTable());
    public static final EntityType<TrainingDummy> TRAINING_DUMMY = register("training_dummy",
            EntityType.Builder.<TrainingDummy>of(TrainingDummy::new, MobCategory.MISC).sized(0.6f, 1.95f).clientTrackingRange(10));

    /** Somebody Mahito remade to fight for him (dev.rick.jjk.mahito). */
    public static final EntityType<dev.rick.jjk.mahito.SoulBeast> SOUL_BEAST = register("soul_beast",
            EntityType.Builder.<dev.rick.jjk.mahito.SoulBeast>of(dev.rick.jjk.mahito.SoulBeast::new, MobCategory.MISC).sized(1.0f, 2.0f).clientTrackingRange(10).noLootTable());

    /** The curse with a finger in it (dev.rick.jjk.bearer). */
    public static final EntityType<dev.rick.jjk.bearer.FingerBearer> FINGER_BEARER = register("finger_bearer",
            EntityType.Builder.<dev.rick.jjk.bearer.FingerBearer>of(dev.rick.jjk.bearer.FingerBearer::new, MobCategory.MISC).sized(0.8f, 2.3f).eyeHeight(2.1f).clientTrackingRange(10).updateInterval(1).fireImmune().noLootTable());

    /** Ko-Guy, the grasshopper curse (dev.rick.jjk.curse). */
    public static final EntityType<dev.rick.jjk.curse.KoGuy> KO_GUY = register("ko_guy",
            EntityType.Builder.<dev.rick.jjk.curse.KoGuy>of(dev.rick.jjk.curse.KoGuy::new, MobCategory.MISC).sized(1.2f, 2.5f).eyeHeight(2.1f).clientTrackingRange(10).updateInterval(1).noLootTable());

    /** The shaggy curse of Roppongi (dev.rick.jjk.curse). */
    public static final EntityType<dev.rick.jjk.curse.Shaggy> SHAGGY = register("shaggy",
            EntityType.Builder.<dev.rick.jjk.curse.Shaggy>of(dev.rick.jjk.curse.Shaggy::new, MobCategory.MISC).sized(1.5f, 2.0f).eyeHeight(1.75f).clientTrackingRange(10).updateInterval(1).noLootTable());
    /** An arm of its, lying there. */
    public static final EntityType<dev.rick.jjk.curse.ShaggyArm> SHAGGY_ARM = register("shaggy_arm",
            EntityType.Builder.<dev.rick.jjk.curse.ShaggyArm>of(dev.rick.jjk.curse.ShaggyArm::new, MobCategory.MISC).sized(1.0f, 0.6f).eyeHeight(0.3f).clientTrackingRange(10).noLootTable());
    /** Fly Heads, small curses that come in swarms (dev.rick.jjk.curse). */
    public static final EntityType<dev.rick.jjk.curse.FlyHead> FLY_HEAD = register("fly_head",
            EntityType.Builder.<dev.rick.jjk.curse.FlyHead>of(dev.rick.jjk.curse.FlyHead::new, MobCategory.MISC).sized(0.5f, 0.5f).eyeHeight(0.3f).clientTrackingRange(8).updateInterval(1).noLootTable());

    /** The Mannequin, and the dummies it stands among (dev.rick.jjk.curse). */
    public static final EntityType<dev.rick.jjk.curse.Mannequin> MANNEQUIN = register("mannequin",
            EntityType.Builder.<dev.rick.jjk.curse.Mannequin>of(dev.rick.jjk.curse.Mannequin::new, MobCategory.MISC).sized(0.6f, 1.85f).eyeHeight(1.7f).clientTrackingRange(10).updateInterval(1).noLootTable());

    /** The land, the woods and the sea (dev.rick.jjk.disaster). */
    public static final EntityType<dev.rick.jjk.disaster.Jogo> JOGO = register("jogo",
            EntityType.Builder.<dev.rick.jjk.disaster.Jogo>of(dev.rick.jjk.disaster.Jogo::new, MobCategory.MISC).sized(1.1f, 2.8f).eyeHeight(2.25f).clientTrackingRange(10).updateInterval(1).fireImmune().noLootTable());
    public static final EntityType<dev.rick.jjk.disaster.Hanami> HANAMI = register("hanami",
            EntityType.Builder.<dev.rick.jjk.disaster.Hanami>of(dev.rick.jjk.disaster.Hanami::new, MobCategory.MISC).sized(1.25f, 2.9f).eyeHeight(2.45f).clientTrackingRange(10).updateInterval(1).fireImmune().noLootTable());
    public static final EntityType<dev.rick.jjk.disaster.Dagon> DAGON = register("dagon",
            EntityType.Builder.<dev.rick.jjk.disaster.Dagon>of(dev.rick.jjk.disaster.Dagon::new, MobCategory.MISC).sized(1.45f, 3.05f).eyeHeight(2.55f).clientTrackingRange(10).updateInterval(1).fireImmune().noLootTable());

    private ModEntities() {}

    private static <T extends Entity> EntityType<T> register(String name, EntityType.Builder<T> builder) {
        ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, JJK.id(name));
        return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, builder.build(key));
    }

    public static void init() {
        var disasters = dev.rick.jjk.config.JJKConfig.get().disasters;
        FabricDefaultAttributeRegistry.register(JOGO, dev.rick.jjk.disaster.Disaster.attributes(disasters.jogoHealth));
        FabricDefaultAttributeRegistry.register(HANAMI, dev.rick.jjk.disaster.Disaster.attributes(disasters.hanamiHealth));
        FabricDefaultAttributeRegistry.register(DAGON, dev.rick.jjk.disaster.Disaster.attributes(disasters.dagonHealth));
        FabricDefaultAttributeRegistry.register(TRAINING_DUMMY, TrainingDummy.createAttributes());
        FabricDefaultAttributeRegistry.register(SOUL_BEAST, dev.rick.jjk.mahito.SoulBeast.attributes());
        FabricDefaultAttributeRegistry.register(SHAGGY_ARM, dev.rick.jjk.curse.ShaggyArm.attributes());
        FabricDefaultAttributeRegistry.register(SHAGGY, dev.rick.jjk.curse.Shaggy.attributes());
        FabricDefaultAttributeRegistry.register(KO_GUY, dev.rick.jjk.curse.KoGuy.attributes());
        FabricDefaultAttributeRegistry.register(MANNEQUIN, dev.rick.jjk.curse.Mannequin.attributes());
        FabricDefaultAttributeRegistry.register(FLY_HEAD, dev.rick.jjk.curse.FlyHead.attributes());
        FabricDefaultAttributeRegistry.register(FINGER_BEARER, dev.rick.jjk.bearer.FingerBearer.attributes());
    }
}
