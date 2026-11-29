package com.mowmaster.dust.Features.Golems;

import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.DustRegistries.DustComponentDataRegistry;
import com.mowmaster.dust.DustRegistries.DustEntityRegistry;
import com.mowmaster.dust.DustRegistries.DustItemRegistry;
import net.minecraft.util.TriState;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

// Work Golems (Features/Golems): registers the golem (dust:work_golem, one entity whatever its material), its items
// (dust:<material>_golem), the Golem Core, the Golem Wand, the Golem Ledger, the Work Runes (dust:<type>_rune) and the accessories
// (dust:golem_<accessory>).
// Their recipes are Element Crafter recipes (DustProviderBasicRecipe): the core, each golem (core + its material), each
// rune (100 of its elements), the wand.
@EventBusSubscriber(modid = DustReferences.MODID)
public final class Golems
{
    public static final DeferredHolder<EntityType<?>, EntityType<WorkGolem>> WORK_GOLEM = DustEntityRegistry.ENTITY_TYPES.registerEntityType("work_golem",
            WorkGolem::new, MobCategory.MISC, builder -> builder.sized(0.7F, 1.35F).eyeHeight(1.0F).clientTrackingRange(10));

    public static final DeferredItem<Item> CORE = DustItemRegistry.DUSTITEMS.registerSimpleItem("golem_core", properties -> properties);
    public static final DeferredItem<GolemWandItem> WAND = DustItemRegistry.DUSTITEMS.registerItem("golem_wand",
            properties -> new GolemWandItem(properties.stacksTo(1)));
    public static final DeferredItem<GolemLedgerItem> LEDGER = DustItemRegistry.DUSTITEMS.registerItem("golem_ledger",
            properties -> new GolemLedgerItem(properties.stacksTo(1)));
    public static final Map<GolemMaterial, DeferredItem<GolemItem>> ITEMS;
    public static final Map<RuneType, DeferredItem<WorkRuneItem>> RUNES;
    public static final Map<GolemAccessory, DeferredItem<GolemAccessoryItem>> ACCESSORIES;

    static {
        Map<GolemMaterial, DeferredItem<GolemItem>> items = new EnumMap<>(GolemMaterial.class);
        for (GolemMaterial material : GolemMaterial.values()) {
            items.put(material, DustItemRegistry.DUSTITEMS.registerItem(material.id + "_golem", properties -> new GolemItem(material, properties.stacksTo(1))));
        }
        ITEMS = Collections.unmodifiableMap(items);
        Map<RuneType, DeferredItem<WorkRuneItem>> runes = new EnumMap<>(RuneType.class);
        for (RuneType type : RuneType.values()) {
            runes.put(type, DustItemRegistry.DUSTITEMS.registerItem(type.id + "_rune", properties -> new WorkRuneItem(type, properties)));
        }
        RUNES = Collections.unmodifiableMap(runes);
        Map<GolemAccessory, DeferredItem<GolemAccessoryItem>> accessories = new EnumMap<>(GolemAccessory.class);
        for (GolemAccessory accessory : GolemAccessory.values()) {
            accessories.put(accessory, DustItemRegistry.DUSTITEMS.registerItem("golem_" + accessory.id,
                    properties -> new GolemAccessoryItem(accessory, properties.stacksTo(1))));
        }
        ACCESSORIES = Collections.unmodifiableMap(accessories);
    }

    private Golems() {}

    // Loads the class (and so registers everything above) from the mod constructor (Dust)
    public static void init()
    {
        // Reading glasses looking at a golem show its own panel (Client/GolemHud), not lines on MowLib's label
    }

    @SubscribeEvent
    public static void onAttributes(EntityAttributeCreationEvent event)
    {
        event.put(WORK_GOLEM.get(), WorkGolem.createAttributes().build());
    }

    // A Golem Wand in hand: a click on a rune (or, with a rune picked, on an inventory to link) goes to the wand, not to
    // the block behind it (a chest would open)
    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event)
    {
        Player player = event.getEntity();
        ItemStack held = event.getItemStack();
        // A Golem Ledger with a dye, at a rune: the group's link (GolemLedgerItem), not the block behind it
        if (held.getItem() instanceof GolemLedgerItem && !player.isSecondaryUseActive() && WorkRunes.lookedAt(player).isPresent()
                && player.getItemInHand(event.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND ? net.minecraft.world.InteractionHand.OFF_HAND
                : net.minecraft.world.InteractionHand.MAIN_HAND).has(net.minecraft.core.component.DataComponents.DYE)) {
            event.setUseBlock(TriState.FALSE);
            return;
        }
        if (!(held.getItem() instanceof GolemWandItem) || player.isSecondaryUseActive()) return;
        boolean rune = WorkRunes.lookedAt(player).isPresent();
        boolean linking = held.has(DustComponentDataRegistry.SELECTED_RUNE.get()) && GolemJobs.handler(event.getLevel(), event.getPos()) != null;
        if (rune || linking) event.setUseBlock(TriState.FALSE);
    }
}
