package com.mowmaster.dust.Features.Spells.effects;

import com.mowmaster.dust.Features.EffectScrolls.DustEffects.DustDamageTypes;
import com.mowmaster.dust.Features.Spells.api.SpellCast;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.List;

// The short effect parts that are more than a mob effect (BasicEffect builds elements out of these). Each is the
// shape of one of BasicEffect's part interfaces, so it can be passed as a method reference (SimpleParts::magicDamage).
public final class SimpleParts
{
    private SimpleParts() {}

    // ---- damage ----

    public static void magicDamage(SpellCast cast, Entity target)
    {
        var sources = cast.level().damageSources();
        target.hurtServer(cast.level(), cast.caster() == null ? sources.magic() : sources.indirectMagic(cast.caster(), cast.caster()), cast.stats().damage());
    }

    public static void voidDamage(SpellCast cast, Entity target)
    {
        target.hurtServer(cast.level(), cast.level().damageSources().fellOutOfWorld(), cast.stats().damage());
    }

    // A physical blow from magic (dust:damagetype_kinetic)
    public static void kineticDamage(SpellCast cast, Entity target)
    {
        target.hurtServer(cast.level(), DustDamageTypes.create(cast.level(), DustDamageTypes.KINETIC_KEY, cast.caster()), cast.stats().damage());
    }

    // An explosion where it stands (hurts what's around it, breaks no blocks), bigger with potency
    public static void explodeAt(SpellCast cast, Entity target)
    {
        // It breaks blocks like TNT, unless the spell is Silky
        SpellExplosions.explode(cast.level(), cast.caster(), target.getX(), target.getY() + 0.5, target.getZ(), 1.0F + cast.stats().potency(),
                com.mowmaster.dust.Features.Spells.SpellRegistries.silky(cast) ? Level.ExplosionInteraction.NONE : Level.ExplosionInteraction.TNT);
    }

    // Kills anything under 10% health, bosses too; the undead are healed to full instead
    public static void execute(SpellCast cast, Entity target)
    {
        if (!(target instanceof LivingEntity living) || living.getHealth() > living.getMaxHealth() * 0.1F) return;
        if (living.is(EntityTypeTags.UNDEAD)) {
            living.setHealth(living.getMaxHealth());
            cast.level().sendParticles(ParticleTypes.SOUL, living.getX(), living.getY() + 1, living.getZ(), 12, 0.3, 0.5, 0.3, 0.02);
        } else {
            cast.level().sendParticles(ParticleTypes.SCULK_SOUL, living.getX(), living.getY() + 1, living.getZ(), 12, 0.3, 0.5, 0.3, 0.02);
            living.kill(cast.level());
        }
    }

    // ---- healing ----

    // Heals it directly (2 hearts x potency), and stops bleeding: unlike Instant Health, this doesn't hurt the undead
    public static void heal(SpellCast cast, Entity target)
    {
        if (target instanceof LivingEntity living) {
            living.heal(4 * cast.stats().potency());
            living.removeEffect(com.mowmaster.dust.DustRegistries.DustEffectsRegistry.BLEEDING);
            cast.level().sendParticles(ParticleTypes.HEART, living.getX(), living.getY() + living.getBbHeight(), living.getZ(), 3, 0.3, 0.2, 0.3, 0);
        }
    }

    // Instant Health, and it stops bleeding
    public static void healSelf(SpellCast cast, LivingEntity target)
    {
        EffectHelper.give(cast, target, MobEffects.INSTANT_HEALTH);
        target.removeEffect(com.mowmaster.dust.DustRegistries.DustEffectsRegistry.BLEEDING);
    }

    // Bleeding until cured (milk, a healing spell), however long the spell lasts
    public static void bleed(SpellCast cast, Entity target)
    {
        if (target instanceof LivingEntity living) {
            living.addEffect(new net.minecraft.world.effect.MobEffectInstance(com.mowmaster.dust.DustRegistries.DustEffectsRegistry.BLEEDING,
                    net.minecraft.world.effect.MobEffectInstance.INFINITE_DURATION, cast.stats().amplifier()), cast.caster());
        }
    }

    // Ice on yourself: the fire goes out now, and Cooling keeps it out
    public static void cool(SpellCast cast, LivingEntity target)
    {
        target.clearFire();
        EffectHelper.give(cast, target, com.mowmaster.dust.DustRegistries.DustEffectsRegistry.COOLING);
    }

    // Creature on a mob: Marked, and it glows so everyone can see it
    public static void mark(SpellCast cast, Entity target)
    {
        EffectHelper.give(cast, target, com.mowmaster.dust.DustRegistries.DustEffectsRegistry.MARKED);
        EffectHelper.give(cast, target, MobEffects.GLOWING);
    }

    // Clears every effect, like drinking milk
    public static void cleanse(SpellCast cast, LivingEntity target)
    {
        target.removeAllEffects();
    }

    // ---- movement ----

    // Speed, and the same for whatever it's riding (a horse, a strider...)
    public static void speedWithMount(SpellCast cast, Entity target)
    {
        EffectHelper.give(cast, target, MobEffects.SPEED);
        if (target.getVehicle() instanceof LivingEntity mount) EffectHelper.give(cast, mount, MobEffects.SPEED);
    }

    public static void speedSelfWithMount(SpellCast cast, LivingEntity target)
    {
        speedWithMount(cast, target);
    }

    // Pushes it away from the caster (any direction if there's no caster), harder with potency
    public static void pushAway(SpellCast cast, Entity target)
    {
        Vec3 away = cast.caster() == null ? new Vec3(cast.level().getRandom().nextDouble() - 0.5, 0, cast.level().getRandom().nextDouble() - 0.5)
                : target.position().subtract(cast.caster().position());
        Vec3 flat = new Vec3(away.x, 0, away.z);
        if (flat.lengthSqr() < 1.0E-4) flat = new Vec3(1, 0, 0);
        Vec3 push = flat.normalize().scale(0.8 * cast.stats().potency()).add(0, 0.35, 0);
        target.push(push.x, push.y, push.z);
        // A player's own client moves them; syncVelocity tells the server to send them the new velocity (26.3's name for
        // hurtMarked; needsSync only sends it to the players watching, not the player themselves)
        target.syncVelocity = true;
    }

    // ---- growing up ----

    // A baby grows up, an adult becomes a baby (animals, villagers, zombies)
    public static void toggleAge(SpellCast cast, Entity target)
    {
        if (target instanceof AgeableMob ageable) {
            ageable.setAge(ageable.isBaby() ? 0 : AgeableMob.BABY_START_AGE);
        } else if (target instanceof Zombie zombie) {
            zombie.setBaby(!zombie.isBaby());
        } else {
            return;
        }
        cast.level().sendParticles(ParticleTypes.HAPPY_VILLAGER, target.getX(), target.getY() + 0.5, target.getZ(), 8, 0.3, 0.3, 0.3, 0);
    }

    // ---- blocks ----

    // Blows the block apart (it drops nothing)
    public static void explodeBlock(SpellCast cast, BlockPos pos, Direction face)
    {
        ServerLevel level = cast.level();
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || state.getDestroySpeed(level, pos) < 0) return;
        // Silky: the bang without the damage
        if (!com.mowmaster.dust.Features.Spells.SpellRegistries.silky(cast)) level.destroyBlock(pos, true, cast.caster());
        level.sendParticles(ParticleTypes.EXPLOSION, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 1, 0, 0, 0, 0);
        // One bang per cast, however many blocks it blows apart (AOE, Wall), from our quieter explosion sound. Played at
        // 4.0 like a real explosion (heard as far), which sounds.json's 0.1 brings down to 40% loudness.
        if (cast.firstTime("explosion_sound")) level.playSound(null, pos, com.mowmaster.dust.DustRegistries.DustSoundRegistry.SPELL_EXPLOSION.value(), SoundSource.BLOCKS, 4.0F, 1.2F);
    }

    // The sound a note block would make standing on this block (its instrument), at a random note
    public static void noteSound(SpellCast cast, BlockPos pos, Direction face)
    {
        ServerLevel level = cast.level();
        Holder<SoundEvent> sound = level.getBlockState(pos).instrument().getSoundEvent();
        int note = level.getRandom().nextInt(25);
        // A note block's pitch for note 0-24: two octaves from F#
        float pitch = (float) Math.pow(2.0, (note - 12) / 12.0);
        level.playSound(null, pos.above(), sound.value(), SoundSource.RECORDS, 3.0F, pitch);
        level.sendParticles(ParticleTypes.NOTE, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5, 0, note / 24.0, 0, 0, 1);
    }

    // ---- sounds ----

    // A random creature's ambient sound, from the target
    public static void mobSound(SpellCast cast, Entity target)
    {
        List<SoundEvent> ambient = BuiltInRegistries.SOUND_EVENT.stream()
                .filter(sound -> sound.location().getPath().startsWith("entity.") && sound.location().getPath().endsWith(".ambient"))
                .toList();
        if (ambient.isEmpty()) return;
        SoundEvent sound = ambient.get(cast.level().getRandom().nextInt(ambient.size()));
        cast.level().playSound(null, target.getX(), target.getY(), target.getZ(), sound, SoundSource.NEUTRAL, 1.0F, 1.0F);
    }
}
