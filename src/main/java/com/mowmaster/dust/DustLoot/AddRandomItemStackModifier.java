package com.mowmaster.dust.DustLoot;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mowmaster.dust.DustRegistries.DustLootRegistry;
import com.mowmaster.dust.Features.Magic.OrbGate;
import com.mowmaster.dust.Features.Magic.PlayerMagicHelper;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;

import java.util.Optional;

// Adds between min_count and max_count of an item to the loot of every table its condition matches. With
// "awakened_harvester" (crop dust), only when a player who has unlocked mana harvested it: broke it themselves, or
// their golem or spell did (OrbGate.harvester). Crops trampled, flushed or pushed off give none.
public class AddRandomItemStackModifier extends DustLootModifier
{
    public static final MapCodec<AddRandomItemStackModifier> CODEC =
            RecordCodecBuilder.mapCodec(instance -> dustCodecStart(instance)
                    .and(BuiltInRegistries.ITEM.holderByNameCodec().fieldOf("item").forGetter(modifier -> modifier.item))
                    .and(Codec.INT.fieldOf("min_count").forGetter(modifier -> modifier.minCount))
                    .and(Codec.INT.fieldOf("max_count").forGetter(modifier -> modifier.maxCount))
                    .and(Codec.BOOL.optionalFieldOf("awakened_harvester", false).forGetter(modifier -> modifier.awakenedHarvester))
                    .apply(instance, AddRandomItemStackModifier::new));

    private final Holder<Item> item;
    private final int minCount;
    private final int maxCount;
    private final boolean awakenedHarvester;

    public AddRandomItemStackModifier(Optional<Holder<LootItemCondition>> condition, int priority,
                                      Holder<Item> item, int minCount, int maxCount, boolean awakenedHarvester) {
        super(condition, priority);
        this.item = item;
        this.minCount = minCount;
        this.maxCount = maxCount;
        this.awakenedHarvester = awakenedHarvester;
    }

    // Shortcut for datagen: a single condition at the default priority
    public AddRandomItemStackModifier(LootItemCondition condition, Holder<Item> item, int minCount, int maxCount) {
        this(condition, item, minCount, maxCount, false);
    }

    public AddRandomItemStackModifier(LootItemCondition condition, Holder<Item> item, int minCount, int maxCount, boolean awakenedHarvester) {
        this(Optional.of(Holder.direct(condition)), IGlobalLootModifier.DEFAULT_PRIORITY, item, minCount, maxCount, awakenedHarvester);
    }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> generatedLoot, LootContext context)
    {
        if (awakenedHarvester) {
            //? if >=26.3 {
            Entity cause = context.getOptional(LootContextParams.THIS_ENTITY);
            //?} else {
            /*Entity cause = context.getOptionalParameter(LootContextParams.THIS_ENTITY);
            *///?}
            Player harvester = OrbGate.harvester(context.getLevel(), cause);
            if (harvester == null || !PlayerMagicHelper.isAwakened(harvester)) return generatedLoot;
        }
        int min = Math.min(minCount, maxCount);
        int max = Math.max(minCount, maxCount);
        int count = context.getRandom().nextInt(max - min + 1) + min;
        if (count > 0) {
            generatedLoot.add(new ItemStack(item, count));
        }
        return generatedLoot;
    }

    @Override
    public MapCodec<? extends IGlobalLootModifier> codec() {
        return DustLootRegistry.ADD_RANDOM_ITEM_STACK.get();
    }
}
