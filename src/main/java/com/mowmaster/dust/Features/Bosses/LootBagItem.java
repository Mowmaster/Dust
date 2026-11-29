package com.mowmaster.dust.Features.Bosses;

import com.mowmaster.dust.DustRegistries.DustComponentDataRegistry;
import com.mowmaster.dust.Features.Armor.ElementalArmorSet;
import com.mowmaster.dust.DustReferences;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootTable;

// An Archon's loot bag (LootBags; MowLib's LootBagItem): right-click to open one, sneak and right-click to open the whole
// stack. Its level (the Archon's) is in its dust:loot_bag_level data, so bags of different levels don't stack.
// A datapack can replace a set's bag with a loot table: MowLib looks for it first (lootTable) and only calls open (Dust's
// own rolls) when there's none. Dust keeps its documented path, data/dust/loot_table/loot_bags/<set>.json, rather than
// MowLib's default loot_bags/<item path> (which would be loot_bags/<set>_loot_bag).
public class LootBagItem extends com.mowmaster.mowlib.loot.LootBagItem
{
    private final ElementalArmorSet set;

    public LootBagItem(ElementalArmorSet set, Properties properties)
    {
        super(properties, DustComponentDataRegistry.LOOT_BAG_LEVEL);
        this.set = set;
    }

    public ElementalArmorSet set()
    {
        return set;
    }

    @Override
    protected void open(ServerLevel level, Player player, ItemStack bag, int bagLevel)
    {
        LootBags.open(level, player, set, bagLevel);
    }

    @Override
    protected ResourceKey<LootTable> lootTable(ItemStack bag)
    {
        return ResourceKey.create(Registries.LOOT_TABLE, Identifier.fromNamespaceAndPath(DustReferences.MODID, "loot_bags/" + set.id));
    }

    // A table's Epic and Legendary finds are told to everyone, as Dust's own rolls are
    @Override
    protected String broadcastKey()
    {
        return "dust.loot_bag.broadcast";
    }

    @Override
    protected String levelKey()
    {
        return "dust.loot_bag.level";
    }
}
