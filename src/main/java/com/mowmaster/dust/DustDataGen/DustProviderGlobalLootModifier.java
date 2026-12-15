package com.mowmaster.dust.DustDataGen;

import com.mowmaster.dust.DustLoot.AddAncientTabletModifier;
import com.mowmaster.dust.DustLoot.AddItemStackModifier;
import com.mowmaster.dust.DustLoot.AddRandomItemStackModifier;
import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.DustRegistries.DustItemRegistry;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.MatchBlock;
import net.neoforged.neoforge.common.data.GlobalLootModifierProvider;
import net.neoforged.neoforge.common.loot.LootTableIdCondition;

import java.util.List;
import java.util.concurrent.CompletableFuture;

public class DustProviderGlobalLootModifier extends GlobalLootModifierProvider {
    public DustProviderGlobalLootModifier(PackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
        super(output, registries, DustReferences.MODID);
    }

    @Override
    protected void start() {
        // 26.3: LootItemBlockStatePropertyCondition was replaced by MatchBlock, which needs a block lookup.
        // `registries` is filled in by GlobalLootModifierProvider before start() runs.
        HolderGetter<Block> blocks = this.registries.lookupOrThrow(Registries.BLOCK);

        // Crop dust only for a player who has unlocked mana and harvested the crop (themselves, or by golem or spell)
        add("cropdustdrop_beetroot_fire",
                new AddRandomItemStackModifier(brokenBlock(blocks, Blocks.BEETROOTS), DustItemRegistry.DUST_RED, 1, 3, true));
        add("cropdustdrop_wheat_water",
                new AddRandomItemStackModifier(brokenBlock(blocks, Blocks.WHEAT), DustItemRegistry.DUST_BLUE, 1, 3, true));
        add("cropdustdrop_carrot_chaos",
                new AddRandomItemStackModifier(brokenBlock(blocks, Blocks.CARROTS), DustItemRegistry.DUST_BLACK, 1, 3, true));
        add("cropdustdrop_potato_order",
                new AddRandomItemStackModifier(brokenBlock(blocks, Blocks.POTATOES), DustItemRegistry.DUST_WHITE, 1, 3, true));

        add("earth_crystal_in_jungle_loot",
                new AddItemStackModifier(lootTable("chests/jungle_temple"), new ItemStackTemplate(DustItemRegistry.CRYSTAL_GREEN)));

        // A Water crystal in about one shipwreck chest in three (any of the three kinds)
        for (String shipwreck : List.of("shipwreck_map", "shipwreck_supply", "shipwreck_treasure")) {
            add("water_crystal_in_" + shipwreck, new AddItemStackModifier(chance("chests/" + shipwreck, 0.33F),
                    new ItemStackTemplate(DustItemRegistry.CRYSTAL_BLUE.get())));
        }

        add("fire_dust_from_blaze",
                new AddItemStackModifier(lootTable("entities/blaze"), new ItemStackTemplate(DustItemRegistry.DUST_RED, 1)));

        // Ancient Tablets in structure chests: (loot table, chance per chest)
        tablet("chests/simple_dungeon", 0.25F);
        tablet("chests/abandoned_mineshaft", 0.15F);
        tablet("chests/desert_pyramid", 0.35F);
        tablet("chests/jungle_temple", 0.35F);
        tablet("chests/stronghold_library", 0.6F);
        tablet("chests/woodland_mansion", 0.4F);
        tablet("chests/ancient_city", 0.5F);
        tablet("chests/underwater_ruin_big", 0.3F);
        tablet("chests/shipwreck_map", 0.2F);

        // The Magical Flint and Steel: now and then in village chests (any of them) and ruined portal chests
        for (String village : List.of("armorer", "butcher", "cartographer", "desert_house", "fisher", "fletcher", "mason", "plains_house",
                "savanna_house", "shepherd", "snowy_house", "taiga_house", "tannery", "temple", "toolsmith", "weaponsmith")) {
            magicalFlint("chests/village/village_" + village, 0.1F);
        }
        magicalFlint("chests/ruined_portal", 0.25F);

        // The Void Sack: one village chest in ten (any of them), one dungeon or mineshaft chest in four
        for (String village : List.of("armorer", "butcher", "cartographer", "desert_house", "fisher", "fletcher", "mason", "plains_house",
                "savanna_house", "shepherd", "snowy_house", "taiga_house", "tannery", "temple", "toolsmith", "weaponsmith")) {
            voidSack("chests/village/village_" + village, 0.1F);
        }
        voidSack("chests/simple_dungeon", 0.25F);
        voidSack("chests/abandoned_mineshaft", 0.25F);

        add("slime_dustdrop_water",
                new AddRandomItemStackModifier(lootTable("entities/slime"), DustItemRegistry.DUST_BLUE, 1, 3));
    }

    // This vanilla loot table, chance of the time (the table and a random chance, both)
    private static LootItemCondition chance(String vanillaTable, float chance) {
        return LootTableIdCondition.builder(Identifier.withDefaultNamespace(vanillaTable))
                .and(net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition.randomChance(chance)).build();
    }

    // One Magical Flint and Steel in this chest, chance of the time
    private void magicalFlint(String vanillaChest, float chance) {
        LootItemCondition condition = chance(vanillaChest, chance);
        add("magical_flint_" + vanillaChest.substring(vanillaChest.lastIndexOf('/') + 1),
                new AddItemStackModifier(condition, new ItemStackTemplate(DustItemRegistry.MAGICAL_FLINT_AND_STEEL.get())));
    }

    // One Void Sack in this chest, chance of the time
    private void voidSack(String vanillaChest, float chance) {
        add("void_sack_" + vanillaChest.substring(vanillaChest.lastIndexOf('/') + 1),
                new AddItemStackModifier(chance(vanillaChest, chance), new ItemStackTemplate(DustItemRegistry.VOID_SACK.get())));
    }

    private void tablet(String vanillaChest, float chance) {
        add("ancient_tablet_" + vanillaChest.substring(vanillaChest.indexOf('/') + 1),
                new AddAncientTabletModifier(lootTable(vanillaChest), chance));
    }

    // Matches when this block (any age/state) is broken
    private static LootItemCondition brokenBlock(HolderGetter<Block> blocks, Block block) {
        return MatchBlock.blockMatches(blocks, block).build();
    }

    // Matches one vanilla loot table, e.g. "entities/blaze"
    private static LootItemCondition lootTable(String vanillaPath) {
        return LootTableIdCondition.builder(Identifier.withDefaultNamespace(vanillaPath)).build();
    }
}
