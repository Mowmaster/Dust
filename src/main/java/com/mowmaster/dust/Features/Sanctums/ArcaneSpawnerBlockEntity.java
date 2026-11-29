package com.mowmaster.dust.Features.Sanctums;

import com.mowmaster.dust.DustConfig;
import com.mowmaster.dust.DustRegistries.DustItemRegistry;
import com.mowmaster.dust.Features.Armor.ElementalArmorSet;
import com.mowmaster.dust.Features.Bosses.LootBags;
import com.mowmaster.dust.Features.Crystals.ElementCrystals;
import com.mowmaster.dust.Features.DustComposition.DustElement;
import com.mowmaster.dust.Features.Magic.PlayerMagicHelper;
import com.mowmaster.mowlib.display.ISpinningItemHolder;
import com.mowmaster.mowlib.spawner.WavePhase;
import com.mowmaster.mowlib.spawner.WaveSpawnerBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

// What an Arcane Spawner (ArcaneSpawnerBlock) does: MowLib's WaveSpawnerBlockEntity (a trial-spawner-like wave spawner:
// it wakes for players within DETECT blocks it can see, sends its wave, rewards each fighter, then rests for the
// configured time, half an hour by default). This is the sanctum's side of it:
//   the tier    the strongest nearby player's Magic Level / 10 (SanctumMobs)
//   the mobs    its element's (SanctumMobs.pick), made stronger by tier (SanctumMobs.buff); in a labyrinth, marked as its
//               run's (Labyrinth.claim)
//   a reward    for each player who fought: dust and crystals of its element, experience, a chance of a loot bag of its
//               element's Archon (better at higher tiers), and a chance (one in five by default: DustConfig) of a Vault
//               Key of its element, which opens the sanctum's Arcane Vaults (ArcaneVaultBlockEntity)
// Its heart, drawn by MowLib's SpinningItemRenderer (ISpinningItemHolder): its element's crystal floating in the cage,
// turning slowly while it waits and fast while it fights; gone while it rests. All of it from its block state, which
// the client has.
public class ArcaneSpawnerBlockEntity extends WaveSpawnerBlockEntity implements ISpinningItemHolder
{
    public static final double DETECT = 12.0;

    public ArcaneSpawnerBlockEntity(BlockPos pos, BlockState state)
    {
        super(Sanctums.ARCANE_SPAWNER_ENTITY.get(), pos, state);
    }

    private static final java.util.Map<ElementalArmorSet, ItemStack> CRYSTALS = new java.util.EnumMap<>(ElementalArmorSet.class);

    @Override
    public ItemStack getDisplayedItem()
    {
        if (phase() == WavePhase.COOLDOWN) return ItemStack.EMPTY;
        return CRYSTALS.computeIfAbsent(set(), key -> new ItemStack(DustItemRegistry.CRYSTALS.get(key.element()).get()));
    }

    @Override
    public double getDisplayHeight()
    {
        return 0.4;
    }

    @Override
    public float getDisplayScale()
    {
        return 0.9F;
    }

    @Override
    public float getSpinSpeed()
    {
        return phase() == WavePhase.ACTIVE ? 9.0F : 2.0F;
    }

    private ElementalArmorSet set()
    {
        return getBlockState().getValue(ArcaneSpawnerBlock.SET);
    }

    // ---- the wave ----

    @Override
    protected double detectRange()
    {
        return DETECT;
    }

    @Override
    protected int cooldownTicks()
    {
        return DustConfig.SPAWNER_COOLDOWN.get();
    }

    @Override
    protected int tierFor(List<ServerPlayer> players)
    {
        int best = 0;
        for (ServerPlayer player : players) best = Math.max(best, PlayerMagicHelper.magicLevel(player));
        return SanctumMobs.tier(best);
    }

    @Override
    protected @Nullable EntityType<?> pickMob(ServerLevel level, int tier, RandomSource random)
    {
        return SanctumMobs.pick(set(), tier, random);
    }

    @Override
    protected void prepareMob(ServerLevel level, Mob mob, int tier)
    {
        SanctumMobs.buff(mob, set(), tier);
        com.mowmaster.dust.Features.Labyrinth.Labyrinth.claim(level, mob);
    }

    @Override
    protected void onMobSpawned(ServerLevel level, Mob mob, BlockPos feet)
    {
        level.sendParticles(new DustParticleOptions(set().element().color(), 1.4F), mob.getX(), feet.getY() + 0.8, mob.getZ(), 20, 0.35, 0.6, 0.35, 0);
        super.onMobSpawned(level, mob, feet);
    }

    @Override
    protected void reward(ServerLevel level, Vec3 top, int tier, RandomSource random)
    {
        DustElement element = set().element();
        eject(level, top, new ItemStack(DustItemRegistry.DUSTS.get(element).get(), 6 + random.nextInt(11)));
        eject(level, top, new ItemStack(DustItemRegistry.CRYSTALS.get(element).get(), 1 + random.nextInt(3)));
        if (random.nextInt(4) == 0) eject(level, top, new ItemStack(ElementCrystals.SMALL_ITEMS.get(element).get()));
        if (random.nextFloat() < Math.min(0.3F, 0.08F + 0.02F * tier)) eject(level, top, LootBags.bag(set(), 1 + tier));
        if (random.nextDouble() < DustConfig.SPAWNER_KEY_CHANCE.get()) eject(level, top, new ItemStack(Sanctums.KEYS.get(set()).get()));
        ExperienceOrb.award(level, top, 5 + 3 * tier);
    }

    @Override
    protected void onWaveBeaten(ServerLevel level, Vec3 top)
    {
        super.onWaveBeaten(level, top);
        level.sendParticles(new DustParticleOptions(set().element().color(), 1.6F), top.x, top.y, top.z, 30, 0.4, 0.4, 0.4, 0);
    }
}
