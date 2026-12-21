package com.mowmaster.dust.Features.Spells.effects;

import com.mowmaster.dust.DustRegistries.DustSoundRegistry;
import net.minecraft.core.particles.ExplosionParticleInfo;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

// Spell explosions: the same as Level.explode's plain form (damage, knockback, particles), but with our quieter
// explosion sound (DustSoundRegistry.SPELL_EXPLOSION) instead of vanilla's full-volume one (Scorch's burst), and the
// Explosion element's own blast (spellBlast: its damage and block breaking set by the spell).
public final class SpellExplosions
{
    // Vanilla's puffs and smoke from the blocks around an explosion (Level keeps its own copy private)
    private static final WeightedList<ExplosionParticleInfo> BLOCK_PARTICLES = WeightedList.<ExplosionParticleInfo>builder()
            .add(new ExplosionParticleInfo(ParticleTypes.POOF, 0.5F, 1.0F))
            .add(new ExplosionParticleInfo(ParticleTypes.SMOKE, 1.0F, 1.0F))
            .build();

    private SpellExplosions() {}

    public static void explode(Level level, @Nullable Entity source, double x, double y, double z, float radius, Level.ExplosionInteraction interaction)
    {
        level.explode(source, Explosion.getDefaultDamageSource(level, source), null, x, y, z, radius, false, interaction,
                ParticleTypes.EXPLOSION, ParticleTypes.EXPLOSION_EMITTER, BLOCK_PARTICLES, DustSoundRegistry.SPELL_EXPLOSION);
    }

    // ---- the Explosion element's own blast ----
    // Vanilla's explosion for the look, the knockback and the sound, but its damage and blocks are ours:
    //   damage   half a heart a point of potency (half a heart at potency 1), the same wherever it's caught in the blast
    //            (seen at all), doubled through Leather, Gold or Turtle Shell armour (any piece worn); never the caster
    //   blocks   broken without dropping anything (Silky: none broken), within the radius, if soft enough for the blast
    //            (explosion resistance up to 1.5 a block of radius: dirt and wood at the default radius 2, stone from 4)
    //            and the caster could break them there (SpellBlockRules: claims)
    public static void spellBlast(com.mowmaster.dust.Features.Spells.api.SpellCast cast, double x, double y, double z, float radius)
    {
        net.minecraft.server.level.ServerLevel level = cast.level();
        Entity caster = cast.caster();
        float damage = Math.max(1F, cast.stats().potency());
        net.minecraft.world.level.ExplosionDamageCalculator blast = new net.minecraft.world.level.ExplosionDamageCalculator()
        {
            @Override
            public boolean shouldDamageEntity(Explosion explosion, Entity entity)
            {
                return entity != caster && super.shouldDamageEntity(explosion, entity);
            }

            @Override
            public float getEntityDamageAmount(Explosion explosion, Entity entity, float seenPercent)
            {
                if (seenPercent <= 0) return 0;
                return weakArmour(entity) ? damage * 2 : damage;
            }
        };
        level.explode(caster, Explosion.getDefaultDamageSource(level, caster), blast, x, y, z, radius, false, Level.ExplosionInteraction.NONE,
                ParticleTypes.EXPLOSION, ParticleTypes.EXPLOSION_EMITTER, BLOCK_PARTICLES, DustSoundRegistry.SPELL_EXPLOSION);
        if (com.mowmaster.dust.Features.Spells.SpellRegistries.silky(cast)) return;
        net.minecraft.core.BlockPos centre = net.minecraft.core.BlockPos.containing(x, y, z);
        int reach = (int) Math.ceil(radius);
        float strength = radius * 1.5F;
        double inside = (radius - 0.5) * (radius - 0.5);
        for (net.minecraft.core.BlockPos at : net.minecraft.core.BlockPos.betweenClosed(centre.offset(-reach, -reach, -reach), centre.offset(reach, reach, reach))) {
            if (at.distToCenterSqr(x, y, z) > inside) continue;
            net.minecraft.world.level.block.state.BlockState state = level.getBlockState(at);
            if (state.isAir() || !state.getFluidState().isEmpty() || state.getDestroySpeed(level, at) < 0
                    || state.getBlock().getExplosionResistance() > strength) continue;
            net.minecraft.core.BlockPos fixed = at.immutable();
            if (!com.mowmaster.dust.Features.Spells.SpellBlockRules.canEdit(cast, fixed)) continue;
            level.destroyBlock(fixed, false, caster);
        }
    }

    // Wearing Leather, Gold or Turtle Shell armour (any piece): the blast hits twice as hard
    public static boolean weakArmour(Entity entity)
    {
        if (!(entity instanceof net.minecraft.world.entity.LivingEntity living)) return false;
        for (net.minecraft.world.entity.EquipmentSlot slot : new net.minecraft.world.entity.EquipmentSlot[] {
                net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
                net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET}) {
            String path = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(living.getItemBySlot(slot).getItem()).getPath();
            if (path.startsWith("leather_") || path.startsWith("golden_") || path.startsWith("turtle_")) return true;
        }
        return false;
    }
}
