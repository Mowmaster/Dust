package com.mowmaster.dust.Features.DustComposition;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// What an enchantment is made of: its elements, and how much dust of each one level of it holds (per_level, 100 unless
// the entry says otherwise). From the dust:elements enchantment data map (DustDataMaps.ENCHANTMENT_ELEMENTS), in
// data/<namespace>/data_maps/enchantment/elements.json:
//     { "values": { "minecraft:sharpness": { "elements": ["dust:damage", "dust:metal"] },
//                   "minecraft:mending":   { "elements": ["dust:healing", "dust:knowledge"], "per_level": 300 } } }
// An enchantment the map doesn't list (another mod's) is Magic.
//   replicating   an enchanted item (or enchanted book) costs its own dust plus, for each enchantment on it, per_level
//                 of each of its elements for each level (Sharpness V: 500 Damage and 500 Metal), added up over every
//                 enchantment (ElementReplicatorBlockEntity)
//   separating    the Still and the Dust Separator get the enchantments' elements out too, a share of that cost
//                 (DustConfig.ENCHANTMENT_YIELD_PERCENT: ApparatusElements)
//   researching   an Enchantment Research Tome read with Research Notes teaches the enchantment and its elements
//                 (Features/Research/EnchantmentTomeItem)
public record EnchantmentElements(List<DustElement> elements, int perLevel)
{
    public static final int DEFAULT_PER_LEVEL = 100;

    public static final Codec<EnchantmentElements> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            DustElements.CODEC.listOf().fieldOf("elements").forGetter(EnchantmentElements::elements),
            Codec.INT.optionalFieldOf("per_level", DEFAULT_PER_LEVEL).forGetter(EnchantmentElements::perLevel)
    ).apply(instance, EnchantmentElements::new));

    public static final EnchantmentElements UNLISTED = new EnchantmentElements(List.of(DustElements.MAGIC), DEFAULT_PER_LEVEL);

    public EnchantmentElements
    {
        elements = List.copyOf(elements);
        perLevel = Math.max(0, perLevel);
    }

    // getData: the data map's entry for this enchantment (null if it isn't listed)
    public static EnchantmentElements of(Holder<Enchantment> enchantment)
    {
        EnchantmentElements listed = enchantment.getData(DustDataMaps.ENCHANTMENT_ELEMENTS);
        return listed == null || listed.elements().isEmpty() ? UNLISTED : listed;
    }

    // The enchantments on the stack, or stored in it (an enchanted book), with their levels
    public static Map<Holder<Enchantment>, Integer> on(ItemStack stack)
    {
        Map<Holder<Enchantment>, Integer> found = new LinkedHashMap<>();
        if (stack.isEmpty()) return found;
        for (var entry : EnchantmentHelper.getEnchantmentsForCrafting(stack).entrySet()) found.put(entry.getKey(), entry.getIntValue());
        return found;
    }

    // The dust all the stack's enchantments hold: per_level of each element for each level, added up
    public static Map<DustElement, Integer> cost(ItemStack stack)
    {
        Map<DustElement, Integer> cost = new LinkedHashMap<>();
        on(stack).forEach((enchantment, level) -> {
            EnchantmentElements elements = of(enchantment);
            for (DustElement element : elements.elements()) cost.merge(element, elements.perLevel() * level, Integer::sum);
        });
        return cost;
    }

    // What separating the stack gets out of its enchantments: their cost, times the yield percent (repeats kept, as
    // ApparatusElements lists elements)
    public static List<DustElement> yield(ItemStack stack)
    {
        List<DustElement> out = new ArrayList<>();
        int percent = com.mowmaster.mowlib.util.SafeConfig.get(com.mowmaster.dust.DustConfig.ENCHANTMENT_YIELD_PERCENT);
        if (percent <= 0) return out;
        cost(stack).forEach((element, amount) -> {
            int count = Math.min(DustComposition.MAX_SIZE, amount * percent / 100);
            for (int i = 0; i < count; i++) out.add(element);
        });
        return out;
    }
}
