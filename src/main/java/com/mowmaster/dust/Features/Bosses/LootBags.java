package com.mowmaster.dust.Features.Bosses;

import com.mowmaster.dust.DustRegistries.DustItemRegistry;
import com.mowmaster.dust.Features.Armor.ElementalArmor;
import com.mowmaster.dust.Features.Armor.ElementalArmorSet;
import com.mowmaster.dust.Features.Crystals.ElementCrystals;
import com.mowmaster.dust.Features.DustComposition.DustElement;
import com.mowmaster.dust.Features.Trees.ElementalWood;
import com.mowmaster.dust.Features.Trees.ElementalWoods;
import com.mowmaster.dust.Features.Trees.WoodSet;
import com.mowmaster.mowlib.loot.LootTier;
import com.mowmaster.mowlib.loot.TieredLoot;
import com.mowmaster.mowlib.loot.TieredLoot.Reward;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

// An Archon's loot bag (LootBagItem): every Archon drops one of its set, marked with its level. Opened, it gives
// ROLLS things (one more for every ten levels, at most MAX_ROLLS), each roll first picking how rare (Tier, by weight;
// the rarer tiers weigh more at higher levels) and then something of that tier:
//   Common     its element's dust, crystals, small crystals, its wood's fruit, sapling or logs
//   Uncommon   more dust, a crystal block, a medium crystal, more fruit, bottles o' enchanting
//   Rare       its set's Sigil (TrinketItem), a large crystal, crystal blocks
//   Epic       a piece of its set's armour
//   Legendary  one of the three Archon trinkets: Prism of the Archons, Heart of Mana, Void Locket
// At level 1 a roll is Epic about 3% of the time (a bag holds a piece about 9% of the time); at level 10 about 5%.
// The tiers, weights, rolling and telling are MowLib's (LootTier, TieredLoot, LootBagItem); this is what's in an Archon's.
// A datapack can replace a set's bag with a loot table at data/dust/loot_table/loot_bags/<set>.json (the "gift" kind:
// this_entity is the player opening it; luck is the bag's level): MowLib's LootBagItem reads it before calling open
// (LootBagItem.lootTable).
public final class LootBags
{
    public static final int ROLLS = 3;
    public static final int MAX_ROLLS = 6;

    private LootBags() {}

    public static ItemStack bag(ElementalArmorSet set, int level)
    {
        return Archons.BAGS.get(set).get().withLevel(level);
    }

    public static int level(ItemStack bag)
    {
        return bag.getItem() instanceof com.mowmaster.mowlib.loot.LootBagItem item ? item.level(bag) : 1;
    }

    public static int rolls(int level)
    {
        return TieredLoot.rolls(level, ROLLS, 10, MAX_ROLLS);
    }

    // How rare one roll at this level is (also an Arcane Vault's rolls: Features/Sanctums/VaultLoot); MowLib's default
    // weights
    public static LootTier rollTier(RandomSource random, int level)
    {
        return TieredLoot.rollTier(random, level);
    }

    // Opens a bag of this set and level for the player: gives what's in it (dropped at their feet when their
    // inventory is full), tells them, and tells everyone about an Epic or Legendary find
    public static List<Reward> open(ServerLevel level, Player player, ElementalArmorSet set, int bagLevel)
    {
        List<Reward> rewards = new ArrayList<>();
        for (int i = 0; i < rolls(bagLevel); i++) {
            LootTier tier = rollTier(player.getRandom(), bagLevel);
            rewards.add(new Reward(tier, roll(tier, set, player.getRandom())));
        }
        TieredLoot.give(level, player, rewards, "dust.loot_bag.broadcast", LootTier.EPIC);
        return rewards;
    }

    // Something of this tier from a bag of this set
    public static ItemStack roll(LootTier tier, ElementalArmorSet set, RandomSource random)
    {
        DustElement element = set.element();
        WoodSet wood = wood(element);
        return switch (tier) {
            case COMMON -> switch (random.nextInt(6)) {
                case 0 -> stack(DustItemRegistry.DUSTS.get(element).get(), 4, 12, random);
                case 1 -> stack(DustItemRegistry.CRYSTALS.get(element).get(), 1, 3, random);
                case 2 -> stack(ElementCrystals.SMALL_ITEMS.get(element).get(), 1, 2, random);
                case 3 -> wood == null ? stack(DustItemRegistry.DUSTS.get(element).get(), 4, 12, random) : stack(wood.fruit().get(), 1, 3, random);
                case 4 -> wood == null ? stack(DustItemRegistry.CRYSTALS.get(element).get(), 1, 3, random) : stack(wood.sapling().get(), 1, 1, random);
                default -> wood == null ? stack(DustItemRegistry.DUSTS.get(element).get(), 4, 12, random) : stack(wood.log().get(), 4, 8, random);
            };
            case UNCOMMON -> switch (random.nextInt(5)) {
                case 0 -> stack(DustItemRegistry.DUSTS.get(element).get(), 16, 32, random);
                case 1 -> stack(ElementCrystals.BLOCK_ITEMS.get(element).get(), 1, 1, random);
                case 2 -> stack(ElementCrystals.MEDIUM_ITEMS.get(element).get(), 1, 1, random);
                case 3 -> wood == null ? stack(DustItemRegistry.CRYSTALS.get(element).get(), 4, 8, random) : stack(wood.fruit().get(), 4, 8, random);
                default -> stack(Items.EXPERIENCE_BOTTLE, 3, 6, random);
            };
            case RARE -> {
                int roll = random.nextInt(20);
                if (roll < 11) yield new ItemStack(Archons.SIGILS.get(set).get());
                if (roll < 16) yield new ItemStack(ElementCrystals.LARGE_ITEMS.get(element).get());
                yield stack(ElementCrystals.BLOCK_ITEMS.get(element).get(), 2, 4, random);
            }
            case EPIC -> new ItemStack(ElementalArmor.item(set, ElementalArmor.PIECES.get(random.nextInt(ElementalArmor.PIECES.size()))));
            case LEGENDARY -> new ItemStack(Archons.LEGENDARY.get(random.nextInt(Archons.LEGENDARY.size())).get());
        };
    }

    private static ItemStack stack(ItemLike item, int min, int max, RandomSource random)
    {
        return TieredLoot.stack(item, min, max, random);
    }

    // The elemental wood of this element, if it has one
    private static @Nullable WoodSet wood(DustElement element)
    {
        for (ElementalWood wood : ElementalWood.values()) {
            if (wood.element().equals(element)) return ElementalWoods.set(wood);
        }
        return null;
    }
}
