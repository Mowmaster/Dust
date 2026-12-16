package com.mowmaster.dust.Features.Spells.effects;

import com.mowmaster.dust.Features.Spells.api.EffectType;
import com.mowmaster.dust.Features.Spells.api.SpellTarget;
import com.mowmaster.dust.Features.Spells.api.ElementEffect;
import com.mowmaster.dust.Features.Spells.api.SpellCast;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.attribute.EnvironmentAttributes;
import com.mowmaster.dust.DustRegistries.DustEffectsRegistry;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;

// Water
//   Self     Tidal buffs, by potency: each step of it (a step at potency 1, one more a Potency level) goes to the next of
//            Tidal Breath (Respiration), Tidal Swiftness (swim speed), Tidal Grip (Aqua Affinity), round and round, so
//            step 4 is Breath II, Swiftness I, Grip I
//   Block    waterlogs the block if it can be, otherwise places a water source against the face hit (where water
//            evaporates, like the Nether, it just hisses)
//   Entity   drowning damage
public class WaterEffect implements ElementEffect
{
    // Self, block, entity: see EffectType
    @Override
    public EffectType type(SpellTarget target)
    {
        return switch (target) {
            case SELF -> EffectType.DOT;
            case BLOCK -> EffectType.INSTANT;
            case ENTITY -> EffectType.INSTANT;
        };
    }

    @Override
    public void onSelf(SpellCast cast, LivingEntity target)
    {
        // Steps: 1 at potency 1, one more each quarter potency (a Potency level)
        int steps = 1 + Math.max(0, Math.round((cast.stats().potency() - 1) * 4));
        tidal(cast, target, DustEffectsRegistry.TIDAL_BREATH, (steps + 2) / 3);
        tidal(cast, target, DustEffectsRegistry.TIDAL_SWIFTNESS, (steps + 1) / 3);
        tidal(cast, target, DustEffectsRegistry.TIDAL_GRIP, steps / 3);
    }

    private static void tidal(SpellCast cast, LivingEntity target, net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect, int level)
    {
        if (level > 0) target.addEffect(new MobEffectInstance(effect, cast.stats().duration(), level - 1), cast.caster());
    }

    @Override
    public void onBlock(SpellCast cast, BlockPos pos, Direction face)
    {
        ServerLevel level = cast.level();
        BlockState state = level.getBlockState(pos);
        BlockPos target = pos;
        boolean waterlog = state.getBlock() instanceof SimpleWaterloggedBlock && state.hasProperty(BlockStateProperties.WATERLOGGED)
                && !state.getValue(BlockStateProperties.WATERLOGGED);
        if (!waterlog) {
            target = pos.relative(face);
            if (!level.getBlockState(target).canBeReplaced() || level.getFluidState(target).isSource()) return;
        }
        // environmentAttributes: 26.x's per-place world rules (the Nether's "water evaporates" is one)
        if (level.environmentAttributes().getValue(EnvironmentAttributes.WATER_EVAPORATES, target)) {
            level.playSound(null, target, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5F, 2.6F);
            level.sendParticles(ParticleTypes.LARGE_SMOKE, target.getX() + 0.5, target.getY() + 0.5, target.getZ() + 0.5, 8, 0.3, 0.2, 0.3, 0.01);
            return;
        }
        if (waterlog) ((SimpleWaterloggedBlock) state.getBlock()).placeLiquid(level, target, state, Fluids.WATER.getSource(false));
        else level.setBlockAndUpdate(target, Blocks.WATER.defaultBlockState());
    }

    @Override
    public void onEntity(SpellCast cast, Entity target)
    {
        target.hurtServer(cast.level(), cast.level().damageSources().drown(), cast.stats().damage());
    }

    // Its entity part is drowning damage (ElementEffect.damages: damage modifiers can be drawn)
    @Override
    public boolean damages()
    {
        return true;
    }

    // Which numbers each part reads (ElementEffect.uses), so only the cards that change it are drawn
    @Override
    public boolean uses(SpellTarget target, com.mowmaster.dust.Features.Spells.api.SpellStat stat)
    {
        return switch (target) {
            case SELF -> true;
            case BLOCK -> false;
            case ENTITY -> stat != com.mowmaster.dust.Features.Spells.api.SpellStat.DURATION;
        };
    }

}
