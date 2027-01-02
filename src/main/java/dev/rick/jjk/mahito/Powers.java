package dev.rick.jjk.mahito;

import dev.rick.jjk.registry.ModSounds;
import dev.rick.jjk.mixin.MobAccessor;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.EvokerFangs;
import net.minecraft.world.entity.projectile.LlamaSpit;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball;
import net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball;
import net.minecraft.world.entity.projectile.hurtingprojectile.windcharge.WindCharge;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownSplashPotion;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.WeakHashMap;

/** The one thing a creature does that others don't, on R for a player in its body (a call, for those that only have that). */
public final class Powers {
    public enum Power {
        ARROW("Shoot", 25), TRIDENT("Trident", 40), FIREBALL("Fireball", 20), GREAT_FIREBALL("Fireball", 50), SNOWBALL("Snowball", 8), SPIT("Spit", 30),
        WIND("Wind Charge", 30), POTION("Potion", 50), FANGS("Fangs", 80), EXPLODE("Explode", 100), TELEPORT("Teleport", 30),
        CHARGE("Charge", 60), LEAP("Leap", 30), SLAM("Slam", 50), INK("Ink", 60), PUFF("Poison", 60), EGG("Egg", 100), LEVITATE("Levitate", 60), BEAM("Beam", 60), CALL("Call", 30);

        public final String shown;
        public final int wait;

        Power(String shown, int wait) {
            this.shown = shown;
            this.wait = wait;
        }
    }

    private static final Map<Player, Long> READY = new WeakHashMap<>();

    private Powers() {}

    /** A new body is rested. */
    static void fresh(Player p) {
        READY.remove(p);
    }

    public static Power of(EntityType<?> t) {
        if (t == EntityTypes.SKELETON || t == EntityTypes.STRAY || t == EntityTypes.BOGGED || t == EntityTypes.PARCHED || t == EntityTypes.PILLAGER || t == EntityTypes.PIGLIN || t == EntityTypes.ILLUSIONER) return Power.ARROW;
        if (t == EntityTypes.DROWNED) return Power.TRIDENT;
        if (t == EntityTypes.BLAZE) return Power.FIREBALL;
        if (t == EntityTypes.GHAST) return Power.GREAT_FIREBALL;
        if (t == EntityTypes.SNOW_GOLEM) return Power.SNOWBALL;
        if (t == EntityTypes.LLAMA || t == EntityTypes.TRADER_LLAMA) return Power.SPIT;
        if (t == EntityTypes.BREEZE) return Power.WIND;
        if (t == EntityTypes.WITCH) return Power.POTION;
        if (t == EntityTypes.EVOKER) return Power.FANGS;
        if (t == EntityTypes.CREEPER) return Power.EXPLODE;
        if (t == EntityTypes.ENDERMAN || t == EntityTypes.ENDERMITE) return Power.TELEPORT;
        if (t == EntityTypes.SHULKER) return Power.LEVITATE;
        if (t == EntityTypes.GOAT || t == EntityTypes.RAVAGER || t == EntityTypes.HOGLIN || t == EntityTypes.ZOGLIN || t == EntityTypes.CAMEL || t == EntityTypes.CAMEL_HUSK || t == EntityTypes.PHANTOM
                || t == EntityTypes.VEX || t == EntityTypes.DOLPHIN || t == EntityTypes.NAUTILUS || t == EntityTypes.ZOMBIE_NAUTILUS) return Power.CHARGE;
        if (t == EntityTypes.SPIDER || t == EntityTypes.CAVE_SPIDER || t == EntityTypes.FROG || t == EntityTypes.RABBIT || t == EntityTypes.WOLF || t == EntityTypes.CAT || t == EntityTypes.OCELOT
                || t == EntityTypes.FOX || t == EntityTypes.SLIME || t == EntityTypes.MAGMA_CUBE || t == EntityTypes.SULFUR_CUBE || t == EntityTypes.HORSE || t == EntityTypes.DONKEY || t == EntityTypes.MULE
                || t == EntityTypes.SKELETON_HORSE || t == EntityTypes.ZOMBIE_HORSE) return Power.LEAP;
        if (t == EntityTypes.IRON_GOLEM || Shapes.is(t, SoulWheel.BEAST) || t == EntityTypes.GIANT || t == EntityTypes.POLAR_BEAR) return Power.SLAM;
        if (t == EntityTypes.SQUID || t == EntityTypes.GLOW_SQUID) return Power.INK;
        if (t == EntityTypes.PUFFERFISH) return Power.PUFF;
        if (t == EntityTypes.GUARDIAN || t == EntityTypes.ELDER_GUARDIAN) return Power.BEAM;
        if (t == EntityTypes.CHICKEN) return Power.EGG;
        return Power.CALL;
    }

    /** R, pressed by somebody in another body. */
    public static boolean use(ServerPlayer p) {
        Mob m = Worn.body(p);
        if (m == null || !p.isAlive() || Worn.changing(p) || dev.rick.jjk.core.combat.Combat.actionsLocked(p)) return false;
        long now = p.level().getGameTime();
        Long ready = READY.get(p);
        Power what = of(m.getType());
        if (ready != null && now < ready && ready - now <= what.wait) return false;
        READY.put(p, now + what.wait);
        act(p, m, what);
        return true;
    }

    private static void act(ServerPlayer p, Mob m, Power what) {
        ServerLevel level = (ServerLevel) p.level();
        Vec3 look = p.getLookAngle(), eye = p.getEyePosition(), mouth = eye.add(look.scale(p.getBbWidth() * 0.6));
        switch (what) {
            case ARROW -> {
                Arrow a = new Arrow(level, p, new ItemStack(Items.ARROW), null);
                if (m.getType() == EntityTypes.STRAY) a.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 600));
                if (m.getType() == EntityTypes.BOGGED) a.addEffect(new MobEffectInstance(MobEffects.POISON, 100));
                if (m.getType() == EntityTypes.PARCHED) a.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 600));
                a.pickup = net.minecraft.world.entity.projectile.arrow.AbstractArrow.Pickup.DISALLOWED;
                shoot(level, p, a, 2.2f);
                sound(p, ModSounds.get("real_whoosh"), 1);
            }
            case TRIDENT -> {
                ThrownTrident t = new ThrownTrident(level, p, new ItemStack(Items.TRIDENT));
                t.pickup = net.minecraft.world.entity.projectile.arrow.AbstractArrow.Pickup.DISALLOWED;
                shoot(level, p, t, 2f);
                sound(p, ModSounds.get("real_whoosh"), 1);
            }
            case FIREBALL -> {
                level.addFreshEntity(at(new SmallFireball(level, p, look), mouth));
                sound(p, ModSounds.get("real_ignite"), 1);
            }
            case GREAT_FIREBALL -> {
                level.addFreshEntity(at(new LargeFireball(level, p, look, 1), eye.add(look.scale(p.getBbWidth() * 0.8))));
                sound(p, ModSounds.get("real_ignite"), 1);
            }
            case SNOWBALL -> {
                shoot(level, p, new Snowball(level, p, new ItemStack(Items.SNOWBALL)), 1.6f);
                sound(p, ModSounds.get("real_whoosh"), 1);
            }
            case SPIT -> {
                LlamaSpit s = new LlamaSpit(EntityTypes.LLAMA_SPIT, level);
                s.setOwner(p);
                shoot(level, p, at(s, mouth), 1.5f);
                sound(p, ModSounds.get("real_hiss"), 1);
            }
            case WIND -> {
                WindCharge w = new WindCharge(p, level, mouth.x, mouth.y, mouth.z);
                shoot(level, p, w, 1.5f);
                sound(p, ModSounds.get("real_flap"), 1);
            }
            case POTION -> {
                ItemStack brew = PotionContents.createItemStack(Items.SPLASH_POTION, p.getHealth() < p.getMaxHealth() * 0.4f && p.getXRot() > 60 ? Potions.HEALING : Potions.HARMING);
                shoot(level, p, new ThrownSplashPotion(level, p, brew), 0.9f);
                sound(p, ModSounds.get("real_whoosh"), 1);
            }
            case FANGS -> {
                float yaw = p.getYRot() * Mth.DEG_TO_RAD + Mth.HALF_PI;
                for (int i = 1; i <= 14; i++) {
                    double x = p.getX() + Mth.cos(yaw) * 1.25 * i, z = p.getZ() + Mth.sin(yaw) * 1.25 * i;
                    var ground = level.clip(new ClipContext(new Vec3(x, p.getY() + 1.5, z), new Vec3(x, p.getY() - 3, z), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
                    if (ground.getType() == HitResult.Type.BLOCK) level.addFreshEntity(new EvokerFangs(level, x, ground.getLocation().y, z, yaw, i, p));
                }
                sound(p, ModSounds.get("real_rise"), 1);
            }
            // The body is gone with it: they are themselves again.
            case EXPLODE -> {
                Worn.back(p);
                level.explode(p, p.getX(), p.getY() + 0.8, p.getZ(), 3, Level.ExplosionInteraction.MOB);
            }
            case TELEPORT -> {
                var hit = level.clip(new ClipContext(eye, eye.add(look.scale(28)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
                Vec3 to = hit.getLocation().subtract(look.scale(p.getBbWidth()));
                if (hit.getType() == HitResult.Type.BLOCK && hit.getDirection() == net.minecraft.core.Direction.UP) to = hit.getLocation();
                sound(p, ModSounds.get("real_flap"), 1);
                if (level.noCollision(p, p.getDimensions(p.getPose()).makeBoundingBox(to.add(0, 0.01, 0)))) p.teleportTo(to.x, to.y, to.z);
                p.resetFallDistance();
                sound(p, ModSounds.get("real_flap"), 1);
            }
            case LEVITATE -> {
                for (LivingEntity e : ahead(p, 16, 0.94)) {
                    e.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 100), p);
                    e.hurtServer(level, level.damageSources().mobAttack(p), 4);
                    break;
                }
                sound(p, ModSounds.get("real_bang"), 2);
            }
            case BEAM -> {
                for (LivingEntity e : ahead(p, 15, 0.96)) {
                    Vec3 to = e.getBoundingBox().getCenter();
                    for (double d = 0.5; d < to.distanceTo(eye); d += 0.4) {
                        Vec3 at = eye.add(to.subtract(eye).normalize().scale(d));
                        dev.rick.jjk.core.fx.Fx.puff(level, null, ParticleTypes.BUBBLE_POP, at.x, at.y, at.z, 2, 0.04, 0.04);
                    }
                    e.hurtServer(level, level.damageSources().indirectMagic(p, p), m.getType() == EntityTypes.ELDER_GUARDIAN ? 8 : 6);
                    break;
                }
                sound(p, ModSounds.get("real_drone"), 1);
            }
            case CHARGE -> {
                push(p, look.multiply(1, Traits.flies(m) || p.isInWater() ? 1 : 0, 1).normalize().scale(1.5).add(0, 0.12, 0));
                for (LivingEntity e : ahead(p, 5, 0.6)) if (e.hurtServer(level, level.damageSources().playerAttack(p), (float) Math.max(3, Traits.value(m, net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE))))
                    push(e, look.multiply(1, 0, 1).normalize().scale(1.2).add(0, 0.42, 0));
                cry(p, m);
            }
            case LEAP -> {
                push(p, look.multiply(1, 0, 1).normalize().scale(1.05).add(0, 0.62, 0));
                cry(p, m);
            }
            case SLAM -> {
                for (LivingEntity e : ahead(p, 3.5 + p.getBbWidth(), 0.3)) if (e.hurtServer(level, level.damageSources().playerAttack(p), (float) Math.max(4, Traits.value(m, net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE) * 1.2)))
                    push(e, look.multiply(1, 0, 1).normalize().scale(0.6).add(0, 0.7, 0));
                p.swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
                sound(p, ModSounds.get("real_thud"), 1);
            }
            case INK -> {
                var ink = m.getType() == EntityTypes.GLOW_SQUID ? ParticleTypes.GLOW_SQUID_INK : ParticleTypes.SQUID_INK;
                dev.rick.jjk.core.fx.Fx.puff(level, null, ink, p.getX(), p.getY() + 0.5, p.getZ(), 60, 0.5, 0.4);
                for (LivingEntity e : around(p, 5)) e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 80), p);
                push(p, look.scale(1));
                sound(p, ModSounds.get("real_squish"), 1);
            }
            case PUFF -> {
                for (LivingEntity e : around(p, 2.5)) if (e.hurtServer(level, level.damageSources().mobAttack(p), 3)) e.addEffect(new MobEffectInstance(MobEffects.POISON, 100), p);
                sound(p, ModSounds.get("real_hiss"), 1);
            }
            case EGG -> {
                p.spawnAtLocation(level, new ItemStack(Items.EGG));
                sound(p, ModSounds.get("real_squish_small"), 1);
            }
            case CALL -> cry(p, m);
        }
    }

    /** What its bite or blow leaves behind. */
    static void struck(ServerPlayer p, Mob m, LivingEntity e) {
        if (m == null) return;
        EntityType<?> t = m.getType();
        if (t == EntityTypes.HUSK) e.addEffect(new MobEffectInstance(MobEffects.HUNGER, 140), p);
        else if (t == EntityTypes.CAVE_SPIDER || t == EntityTypes.BEE) e.addEffect(new MobEffectInstance(MobEffects.POISON, 140), p);
        else if (t == EntityTypes.WITHER_SKELETON) e.addEffect(new MobEffectInstance(MobEffects.WITHER, 200), p);
        else if (t == EntityTypes.IRON_GOLEM) push(e, e.getDeltaMovement().add(0, 0.4, 0));
    }

    private static void shoot(ServerLevel level, ServerPlayer p, Projectile shot, float speed) {
        shot.shootFromRotation(p, p.getXRot(), p.getYRot(), 0, speed, 0.6f);
        level.addFreshEntity(shot);
    }

    private static <T extends Entity> T at(T e, Vec3 at) {
        e.setPos(at);
        return e;
    }

    private static void push(LivingEntity e, Vec3 v) {
        dev.rick.jjk.util.Motion.set(e, v);
    }

    private static java.util.List<LivingEntity> around(ServerPlayer p, double r) {
        return p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(r), e -> e != p && e.isAlive() && !e.isSpectator() && p.hasLineOfSight(e));
    }

    private static java.util.List<LivingEntity> ahead(ServerPlayer p, double reach, double cone) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        var all = around(p, reach);
        all.removeIf(e -> {
            Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
            return to.length() > reach + e.getBbWidth() || to.length() > 1 + p.getBbWidth() / 2 && to.normalize().dot(look) < cone;
        });
        all.sort(java.util.Comparator.comparingDouble(p::distanceToSqr));
        return all;
    }

    private static void cry(ServerPlayer p, Mob m) {
        SoundEvent s = ((MobAccessor) m).jjk$ambient();
        Worn.voice(p, s != null ? s : ((dev.rick.jjk.mixin.LivingSoundsAccessor) m).jjk$hurt(p.level().damageSources().generic()));
    }

    private static void sound(ServerPlayer p, SoundEvent s, float volume) {
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), s, p.getSoundSource(), volume, 0.95f + p.getRandom().nextFloat() * 0.1f);
    }
}
