package com.mowmaster.dust.Features.Foundry;

import com.mowmaster.dust.Features.DustComposition.DustDataMaps;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

// Which nugget an Elemental Foundry gets more of from something it smelted (FoundryWork, with Air dust):
//   the dust:foundry_nuggets data map     what came out -> its nugget (data/<namespace>/data_maps/item/foundry_nuggets.json:
//                                         { "values": { "minecraft:iron_ingot": "minecraft:iron_nugget" } })
//   otherwise, for a metal of any mod's   an ingot in #c:ingots/<metal> gives the first item of #c:nuggets/<metal>
// Something with neither has no nugget (null).
public final class FoundryNuggets
{
    private static final String INGOTS = "ingots/";

    private FoundryNuggets() {}

    public static @Nullable Item of(ItemStack result)
    {
        Item known = result.typeHolder().getData(DustDataMaps.FOUNDRY_NUGGETS);
        if (known != null) return known;
        return result.typeHolder().tags()
                .map(TagKey::location)
                .filter(tag -> tag.getNamespace().equals("c") && tag.getPath().startsWith(INGOTS))
                .map(tag -> TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("c", "nuggets/" + tag.getPath().substring(INGOTS.length()))))
                .flatMap(tag -> BuiltInRegistries.ITEM.get(tag).stream())
                .flatMap(holders -> holders.stream())
                .map(holder -> holder.value())
                .findFirst().orElse(null);
    }
}
