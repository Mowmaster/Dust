package com.mowmaster.dust.DustRegistries;

import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.Features.AncientLanguage.AncientInkItem;
import com.mowmaster.dust.Features.AncientLanguage.AncientWritingItem;
import com.mowmaster.dust.Features.AncientLanguage.ParchmentItem;
import com.mowmaster.dust.Features.CrystalTools.Item.CrystalArmorItem;
import com.mowmaster.dust.Features.Research.ResearchBookItem;
import com.mowmaster.dust.Features.DustComposition.MagicalFlintAndSteelItem;
import com.mowmaster.dust.Features.Machines.AlchemicalCompoundItem;
import com.mowmaster.dust.Features.Machines.AlchemicalDustItem;
import com.mowmaster.dust.Features.Machines.CrushedItem;
import com.mowmaster.dust.Features.Spells.SpellScrollItem;
import com.mowmaster.dust.Features.CrystalTools.Item.CrystalToolHammer;
import com.mowmaster.dust.Features.CrystalTools.Item.CrystalToolMattock;
import com.mowmaster.dust.Features.CrystalTools.Item.CrystalWeaponSword;
import com.mowmaster.dust.Features.CrystalTools.Materials.DustMaterialArmor;
import com.mowmaster.dust.Features.CrystalTools.Materials.DustMaterialTools;
import com.mowmaster.dust.Features.EffectScrolls.Item.EarthStickItem;
import com.mowmaster.dust.Features.EffectScrolls.Item.FireStickItem;
import com.mowmaster.dust.Features.DustComposition.DustElement;
import com.mowmaster.dust.Features.DustComposition.DustElements;
import com.mowmaster.dust.Features.DustComposition.ElementItem;
import net.minecraft.world.item.*;
import net.minecraft.world.item.equipment.ArmorType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;


public class DustItemRegistry
{
    public static final DeferredRegister.Items DUSTITEMS = DeferredRegister.createItems(DustReferences.MODID);

    // The five primals' dust and crystals keep their older ids (dust_red...), but are named and work like every other
    // element's (ElementItem: "Fire Dust", in the ancient script until the element is discovered)
    public static final DeferredItem<ElementItem> DUST_RED = primal("dust_red", DustElements.FIRE, ElementItem.Kind.DUST);
    public static final DeferredItem<ElementItem> DUST_GREEN = primal("dust_green", DustElements.EARTH, ElementItem.Kind.DUST);
    public static final DeferredItem<ElementItem> DUST_BLUE = primal("dust_blue", DustElements.WATER, ElementItem.Kind.DUST);
    public static final DeferredItem<ElementItem> DUST_WHITE = primal("dust_white", DustElements.ORDER, ElementItem.Kind.DUST);
    public static final DeferredItem<ElementItem> DUST_BLACK = primal("dust_black", DustElements.CHAOS, ElementItem.Kind.DUST);


    public static final DeferredItem<Item> CRYSTAL_INERT = DUSTITEMS.registerSimpleItem("crystal_inert", properties -> properties);
    public static final DeferredItem<ElementItem> CRYSTAL_RED = primal("crystal_red", DustElements.FIRE, ElementItem.Kind.CRYSTAL);
    public static final DeferredItem<ElementItem> CRYSTAL_GREEN = primal("crystal_green", DustElements.EARTH, ElementItem.Kind.CRYSTAL);
    public static final DeferredItem<ElementItem> CRYSTAL_BLUE = primal("crystal_blue", DustElements.WATER, ElementItem.Kind.CRYSTAL);
    public static final DeferredItem<ElementItem> CRYSTAL_WHITE = primal("crystal_white", DustElements.ORDER, ElementItem.Kind.CRYSTAL);
    public static final DeferredItem<ElementItem> CRYSTAL_BLACK = primal("crystal_black", DustElements.CHAOS, ElementItem.Kind.CRYSTAL);

    private static DeferredItem<ElementItem> primal(String name, DustElement element, ElementItem.Kind kind)
    {
        return DUSTITEMS.registerItem(name, properties -> new ElementItem(properties, element, kind));
    }

    // A crystal and a dust for every element (Features/DustComposition/ElementItem): <element>_crystal and
    // <element>_dust, e.g. dust:knowledge_crystal. The five primals use the items above. In element order.
    public static final Map<DustElement, DeferredItem<? extends Item>> CRYSTALS = elementItems(ElementItem.Kind.CRYSTAL, Map.of(
            DustElements.FIRE, CRYSTAL_RED, DustElements.WATER, CRYSTAL_BLUE, DustElements.EARTH, CRYSTAL_GREEN,
            DustElements.ORDER, CRYSTAL_WHITE, DustElements.CHAOS, CRYSTAL_BLACK));
    public static final Map<DustElement, DeferredItem<? extends Item>> DUSTS = elementItems(ElementItem.Kind.DUST, Map.of(
            DustElements.FIRE, DUST_RED, DustElements.WATER, DUST_BLUE, DustElements.EARTH, DUST_GREEN,
            DustElements.ORDER, DUST_WHITE, DustElements.CHAOS, DUST_BLACK));

    // One item per element, except those already given. (DeferredItem<? extends Item>: a DeferredItem of Item or of
    // any subclass of it, here ElementItem, since the map holds both kinds.)
    private static Map<DustElement, DeferredItem<? extends Item>> elementItems(ElementItem.Kind kind, Map<DustElement, DeferredItem<ElementItem>> existing)
    {
        Map<DustElement, DeferredItem<? extends Item>> items = new LinkedHashMap<>();
        String suffix = kind == ElementItem.Kind.CRYSTAL ? "_crystal" : "_dust";
        for (DustElement element : DustElements.all()) {
            DeferredItem<? extends Item> item = existing.get(element);
            if (item == null) item = DUSTITEMS.registerItem(element.id().getPath() + suffix, properties -> new ElementItem(properties, element, kind));
            items.put(element, item);
        }
        return Collections.unmodifiableMap(items);
    }

    public static final DeferredItem<Item> CRYSTAL_SWORD = DUSTITEMS.registerItem("crystal_sword",
            properties -> new CrystalWeaponSword(properties.sword(DustMaterialTools.CRYSTAL, 3.0f,-2.4f)));
    public static final DeferredItem<Item> CRYSTAL_PICKAXE = DUSTITEMS.registerItem("crystal_pickaxe",
            properties -> new com.mowmaster.dust.Features.CrystalTools.Item.SpellToolItem(properties.pickaxe(DustMaterialTools.CRYSTAL, 1.0f,-2.8f)));
    public static final DeferredItem<Item> CRYSTAL_AXE = DUSTITEMS.registerItem("crystal_axe",
            properties -> new com.mowmaster.dust.Features.CrystalTools.Item.SpellToolItem(properties.axe(DustMaterialTools.CRYSTAL, 6.0f,-3.2f)));
    public static final DeferredItem<Item> CRYSTAL_SHOVEL = DUSTITEMS.registerItem("crystal_shovel",
            properties -> new com.mowmaster.dust.Features.CrystalTools.Item.SpellToolItem(properties.shovel(DustMaterialTools.CRYSTAL, 1.5f,-3.0f)));
    public static final DeferredItem<Item> CRYSTAL_HOE = DUSTITEMS.registerItem("crystal_hoe",
            properties -> new com.mowmaster.dust.Features.CrystalTools.Item.SpellToolItem(properties.hoe(DustMaterialTools.CRYSTAL, 0.0f,-3.0f)));
    public static final DeferredItem<Item> CRYSTAL_SPEAR = DUSTITEMS.registerItem("crystal_spear",
            properties -> new com.mowmaster.dust.Features.CrystalTools.Item.SpellToolItem(properties.spear(DustMaterialTools.CRYSTAL, 1.05F, 1.075F, 0.5F, 3.0F, 10.0F, 6.5F, 5.1F, 10.0F, 4.6F)));

    public static final DeferredItem<Item> CRYSTAL_MATTOCK = DUSTITEMS.registerItem("crystal_mattock",
            properties -> new CrystalToolMattock(DustMaterialTools.CRYSTAL, 5.0f, -3.0f, properties));
    public static final DeferredItem<Item> CRYSTAL_HAMMER = DUSTITEMS.registerItem("crystal_hammer",
            properties -> new CrystalToolHammer(DustMaterialTools.CRYSTAL_BLOCK, 1.0f, -2.8f, properties));


    public static final DeferredItem<Item> CRYSTAL_HELMET = DUSTITEMS.registerItem("crystal_helmet",
            properties -> new CrystalArmorItem(properties.humanoidArmor(DustMaterialArmor.CRYSTAL_ARMOR_MATERIAL, ArmorType.HELMET)));
    public static final DeferredItem<Item> CRYSTAL_CHESTPLATE = DUSTITEMS.registerItem("crystal_chestplate",
            properties -> new CrystalArmorItem(properties.humanoidArmor(DustMaterialArmor.CRYSTAL_ARMOR_MATERIAL, ArmorType.CHESTPLATE)));
    public static final DeferredItem<Item> CRYSTAL_LEGGINGS = DUSTITEMS.registerItem("crystal_leggings",
            properties -> new CrystalArmorItem(properties.humanoidArmor(DustMaterialArmor.CRYSTAL_ARMOR_MATERIAL, ArmorType.LEGGINGS)));
    public static final DeferredItem<Item> CRYSTAL_BOOTS = DUSTITEMS.registerItem("crystal_boots",
            properties -> new CrystalArmorItem(properties.humanoidArmor(DustMaterialArmor.CRYSTAL_ARMOR_MATERIAL, ArmorType.BOOTS)));

    public static final DeferredItem<Item> CRYSTAL_HORSE_ARMOR = DUSTITEMS.registerItem("crystal_horse_armor",
            properties -> new Item(properties.horseArmor(DustMaterialArmor.CRYSTAL_ARMOR_MATERIAL)));



    // Writes signs, books and item names in the ancient script (see Features/AncientLanguage)
    public static final DeferredItem<Item> ANCIENT_INK = DUSTITEMS.registerItem("ancient_ink", AncientInkItem::new);

    // Ancient words to decipher (hangman): found in chests and ruins, or rubbed off glyph walls with Parchment
    public static final DeferredItem<Item> ANCIENT_TABLET = DUSTITEMS.registerItem("ancient_tablet",
            properties -> new AncientWritingItem(properties.stacksTo(1)));
    public static final DeferredItem<Item> TRANSCRIPTION = DUSTITEMS.registerItem("transcription",
            properties -> new AncientWritingItem(properties.stacksTo(1)));
    public static final DeferredItem<Item> PARCHMENT = DUSTITEMS.registerItem("parchment", ParchmentItem::new);

    // Research (Features/Research): your own notes, and a read-only copy of someone's notes
    public static final DeferredItem<Item> RESEARCH_NOTES = DUSTITEMS.registerItem("research_notes",
            properties -> new ResearchBookItem(properties.stacksTo(1), false));
    // Enchantment Research Tome: moves one enchantment off an item into a book, in an anvil; a book of one enchantment is how
    // it is researched (Features/Research/EnchantmentTomeItem)
    public static final DeferredItem<Item> ENCHANTMENT_RESEARCH_TOME = DUSTITEMS.registerItem("enchantment_research_tome",
            com.mowmaster.dust.Features.Research.EnchantmentTomeItem::new, properties -> properties.stacksTo(16));
    public static final DeferredItem<Item> SHARED_RESEARCH_GUIDE = DUSTITEMS.registerItem("shared_research_guide",
            properties -> new ResearchBookItem(properties.stacksTo(1), true));

    // Burns an item in a fire the colour of its dust (Features/DustComposition). 64 uses, like flint and steel.
    public static final DeferredItem<Item> MAGICAL_FLINT_AND_STEEL = DUSTITEMS.registerItem("magical_flint_and_steel",
            properties -> new MagicalFlintAndSteelItem(properties.durability(256)));

    // A bundle into the void: what goes in goes to the void storage; on the ground it pulls in orbs and drinks fluids
    // (Features/VoidPots)
    public static final DeferredItem<Item> VOID_SACK = DUSTITEMS.registerItem("void_sack",
            properties -> new com.mowmaster.dust.Features.VoidPots.VoidSackItem(properties.stacksTo(1).fireResistant()));

    // What an Elemental Foundry gets more of from meat, with Air dust (Features/Foundry): a bite each (1 hunger), quick to eat.
    // Which nugget each cooked meat gives: data/dust/data_maps/item/foundry_nuggets.json
    private static final net.minecraft.world.food.FoodProperties NUGGET = new net.minecraft.world.food.FoodProperties.Builder().nutrition(1).saturationModifier(0.6F).build();
    public static final DeferredItem<Item> BEEF_NUGGET = foodNugget("beef_nugget");
    public static final DeferredItem<Item> PORK_NUGGET = foodNugget("pork_nugget");
    public static final DeferredItem<Item> CHICKEN_NUGGET = foodNugget("chicken_nugget");
    public static final DeferredItem<Item> MUTTON_NUGGET = foodNugget("mutton_nugget");
    public static final DeferredItem<Item> RABBIT_NUGGET = foodNugget("rabbit_nugget");
    public static final DeferredItem<Item> FISH_NUGGET = foodNugget("fish_nugget");

    private static DeferredItem<Item> foodNugget(String name)
    {
        return DUSTITEMS.registerSimpleItem(name, properties -> properties.food(NUGGET,
                net.minecraft.world.item.component.Consumables.defaultFood().consumeSeconds(0.8F).build()));
    }

    // Research Crusher output: pebbles of a block, which remember the block (Features/Machines)
    public static final DeferredItem<Item> CRUSHED_BLOCK = DUSTITEMS.registerItem("crushed_block", CrushedItem::new);

    // Alchemical Separation Table outputs: separated elements on paper, and what's left when amorphous ones burn away
    public static final DeferredItem<Item> ALCHEMICAL_COMPOUND = DUSTITEMS.registerItem("alchemical_compound", AlchemicalCompoundItem::new);
    public static final DeferredItem<Item> ALCHEMICAL_SOOT = DUSTITEMS.registerSimpleItem("alchemical_soot", properties -> properties);
    // Distillation outputs with something aqueous in them (in a bowl) or something gaseous (in a glass bottle)
    public static final DeferredItem<Item> ALCHEMICAL_LIQUID = DUSTITEMS.registerItem("alchemical_compound_liquid", AlchemicalCompoundItem::new);
    public static final DeferredItem<Item> ALCHEMICAL_GAS = DUSTITEMS.registerItem("alchemical_compound_gas", AlchemicalCompoundItem::new);
    // Holds one spell, cast with right-click (Features/Spells)
    public static final DeferredItem<Item> SPELL_SCROLL = DUSTITEMS.registerItem("spell_scroll", SpellScrollItem::new, properties -> properties.stacksTo(1));
    // A book of spells: a Spell Scroll on each page, cast with keys from anywhere in your inventory (Features/Spells/grimoire)
    // Modifier cards (Features/Spells/ModifierCardItem): one for every modifier, by the modifier's id. Their models are
    // models/item/cards/card_<name>.json, all flat (textures/item/cards; every fusion shares card_fusion).
    public static final Map<net.minecraft.resources.Identifier, DeferredItem<Item>> CARDS = new LinkedHashMap<>();
    public static final DeferredItem<Item> CARD_AOE = card("card_aoe", "aoe");
    public static final DeferredItem<Item> CARD_BEAM = card("card_beam", "beam");
    public static final DeferredItem<Item> CARD_CHAIN = card("card_chain", "chaining");
    public static final DeferredItem<Item> CARD_PIERCE = card("card_pierce", "piercing");
    public static final DeferredItem<Item> CARD_RUNE = card("card_rune", "rune");
    public static final DeferredItem<Item> CARD_WALL = card("card_wall", "wall");
    public static final DeferredItem<Item> CARD_TRANSMUTATION = card("card_transmutation", "transmutation");

    // A card for every other modifier: card_<modifier>, shown on pylons and in the Spell Pylon's HUD, and collectable,
    // but not laid on a Spell Pylon (only the shape modifiers' and Transmutation's cards are: playable)
    static {
        for (var holder : com.mowmaster.dust.Features.Spells.SpellRegistries.MODIFIERS.getEntries()) {
            net.minecraft.resources.Identifier id = holder.getId();
            // The fusions themselves (fusion_<a>_<b>) have no cards: they come from the Fusion card's link, and are
            // shown by the Fusion card (ModifierCardItem.sprite)
            if (!CARDS.containsKey(id) && !id.getPath().startsWith("fusion_")) cardFor("card_" + id.getPath(), id, false);
        }
    }

    private static DeferredItem<Item> card(String name, String modifier)
    {
        return cardFor(name, net.minecraft.resources.Identifier.fromNamespaceAndPath(DustReferences.MODID, modifier), true);
    }

    private static DeferredItem<Item> cardFor(String name, net.minecraft.resources.Identifier id, boolean playable)
    {
        DeferredItem<Item> item = DUSTITEMS.registerItem(name, properties -> new com.mowmaster.dust.Features.Spells.ModifierCardItem(properties.stacksTo(16), id, playable));
        CARDS.put(id, item);
        return item;
    }

    // A modifier's card, or EMPTY if it has none
    public static ItemStack cardOf(net.minecraft.resources.Identifier modifier)
    {
        DeferredItem<Item> card = CARDS.get(modifier);
        // A fusion has no card of its own: it shows as the Fusion card
        if (card == null && modifier.getPath().startsWith("fusion_")) card = CARDS.get(net.minecraft.resources.Identifier.fromNamespaceAndPath(modifier.getNamespace(), "fusion"));
        return card == null ? ItemStack.EMPTY : new ItemStack(card.get());
    }

    // Dust containers, worn to carry dust, and belts to wear several (Features/DustStorage/Pouches)
    public static final DeferredItem<Item> DUST_SACK = pouch("dust_sack", 100);
    public static final DeferredItem<Item> DUST_BAG = pouch("dust_bag", 250);
    public static final DeferredItem<Item> DUST_PACK = pouch("dust_pack", 1000);
    public static final DeferredItem<Item> ALCHEMICAL_BELT = belt("alchemical_belt", 3);
    public static final DeferredItem<Item> ELEMENT_BELT = belt("element_belt", 5);
    public static final DeferredItem<Item> ELEMENTALIST_SASH = belt("elementalist_sash", 7);

    private static DeferredItem<Item> pouch(String name, int capacity)
    {
        return DUSTITEMS.registerItem(name, properties -> new com.mowmaster.dust.Features.DustStorage.Pouches.DustPouchItem(properties, capacity), properties -> properties.stacksTo(1));
    }

    private static DeferredItem<Item> belt(String name, int slots)
    {
        return DUSTITEMS.registerItem(name, properties -> new com.mowmaster.dust.Features.DustStorage.Pouches.DustBeltItem(properties, slots), properties -> properties.stacksTo(1));
    }

    // Jar Label (Features/DustStorage): stuck on a Dust Jar's side, it shows the element and how much (scraped off with shears)
    public static final DeferredItem<Item> JAR_LABEL = DUSTITEMS.registerItem("jar_label", Item::new);

    public static final DeferredItem<Item> GRIMOIRE = DUSTITEMS.registerItem("grimoire",
            com.mowmaster.dust.Features.Spells.grimoire.GrimoireItem::new, properties -> properties.stacksTo(1));
    // The Akashic: a grimoire whose spells are four times as strong for half the cost (Features/Spells/grimoire/AkashicItem)
    // What's left of a broken fused spell: starts a new spell as that fusion (Features/Spells/FusedCrystalItem)
    public static final DeferredItem<Item> FUSED_CRYSTAL = DUSTITEMS.registerItem("fused_crystal",
            com.mowmaster.dust.Features.Spells.FusedCrystalItem::new, properties -> properties.stacksTo(16).rarity(Rarity.RARE));
    public static final DeferredItem<Item> AKASHIC = DUSTITEMS.registerItem("akashic",
            com.mowmaster.dust.Features.Spells.grimoire.AkashicItem::new, properties -> properties.stacksTo(1).rarity(Rarity.EPIC));
    // Transformation Table output: stable dust of one element (Features/Machines/AlchemicalDust)
    public static final DeferredItem<Item> ALCHEMICAL_DUST = DUSTITEMS.registerItem("alchemical_dust", AlchemicalDustItem::new);

    // Wands (Features/Spells/SpellWandItem): cast their element's plain Projectile spell on durability; skeletons and
    // strays sometimes carry them (WandMobs)
    public static final DeferredItem<Item> SPELL_WAND_FIRE = DUSTITEMS.registerItem("wands_stick_fire",
            properties -> new com.mowmaster.dust.Features.Spells.SpellWandItem(() -> DustElements.FIRE, properties));
    public static final DeferredItem<Item> SPELL_WAND_ICE = DUSTITEMS.registerItem("wands_stick_ice",
            properties -> new com.mowmaster.dust.Features.Spells.SpellWandItem(() -> DustElements.ICE, properties));
    public static final DeferredItem<Item> SPELL_WAND_EARTH = DUSTITEMS.registerItem("wands_stick_earth", properties -> new EarthStickItem(properties.durability(8)));




    public static void register(IEventBus eventBus)
    {
        DUSTITEMS.register(eventBus);
    }

}
