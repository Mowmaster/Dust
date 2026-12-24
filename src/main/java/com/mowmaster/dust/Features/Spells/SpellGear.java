package com.mowmaster.dust.Features.Spells;

import com.mowmaster.dust.DustDataGen.DustTags;
import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.DustRegistries.DustComponentDataRegistry;
import com.mowmaster.dust.Features.DustComposition.CrystalElements;
import com.mowmaster.dust.Features.DustComposition.DustElement;
import com.mowmaster.dust.Features.DustStorage.DustJarBlockEntity;
import com.mowmaster.dust.Features.DustStorage.Pouches.CarriedDust;
import com.mowmaster.dust.Features.DustStorage.Pouches.DustBeltItem;
import com.mowmaster.dust.Features.DustStorage.Pouches.DustPouchItem;
import com.mowmaster.dust.Features.DustStorage.Pouches.PouchContents;
import com.mowmaster.dust.Features.Spells.api.Spell;
import com.mowmaster.dust.Features.Spells.pylons.SpellTreeLink;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import net.neoforged.neoforge.event.GrindstoneEvent;
import net.neoforged.neoforge.event.ItemStackedOnOtherEvent;
import org.jspecify.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// Spell gear: the crystal weapons and tools (SpellTools: a Touch spell, cast as they strike) and the crystal armor
// (SpellArmor: a Self spell, always on while worn). What both have in common:
//   a spell    taken from a Spell Pylon (bind), which it follows as that levels up, and keeps as it was, locked, if the
//              pylon is broken (SpellSync). It glints like an enchanted item. A grindstone takes the spell off.
//   no both    an enchanted item can't take a spell, and one with a spell can't be enchanted (enchanting table: it loses
//              the component that lets it; anvil: refused)
//   its dust   a store of its own (dust:gear_dust) that its spell is cast from: DEFAULT_CAPACITY in all, or the capacity
//              of the dust container it was crafted with (SpellGearRecipe). It only takes the elements its spell uses,
//              each up to its share of the room by what a cast uses of it, so one can't crowd out another.
//   filling    element dust, a dust container or a belt clicked onto it in an inventory (or it onto them); right-click a
//              Dust Jar or Element Vat with it; orbs picked up while it's worn or held (ElementOrbEntity)
@EventBusSubscriber(modid = DustReferences.MODID)
public final class SpellGear
{
    public static final int DEFAULT_CAPACITY = 100;
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND,
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private SpellGear() {}

    public static boolean isArmor(ItemStack stack)
    {
        return stack.is(DustTags.Items.SPELL_ARMOR);
    }

    public static boolean is(ItemStack stack)
    {
        return isArmor(stack) || SpellTools.isSpellTool(stack);
    }

    // ---- its spell ----

    // The spell as this gear can have it: with its Touch shape (tools) or Self shape (armor), or null if it hasn't one.
    // On armor, only the Self spells of a Spell Stack stay stacked on it.
    public static @Nullable Spell fit(ItemStack gear, Spell spell)
    {
        Identifier shape = (isArmor(gear) ? SpellRegistries.SELF : SpellRegistries.TOUCH).getId();
        Spell chosen = spell.choose(shape).withAlternates(List.of());
        if (!chosen.shape().equals(shape)) return null;
        return isArmor(gear) ? chosen.withStack(chosen.stack().stream().filter(stacked -> stacked.shape().equals(shape)).toList()) : chosen;
    }

    // Puts a spell on it. Returns null if it took it, otherwise why not (a translation key). Dust in it that the new spell
    // doesn't use goes to the containers the player wears, as far as it fits there.
    public static @Nullable String bind(ItemStack gear, Spell spell, SpellTreeLink link, Player player)
    {
        if (gear.isEnchanted()) return "dust.pylon.gear_enchanted";
        Spell fitted = fit(gear, spell);
        if (fitted == null) return isArmor(gear) ? "dust.pylon.armor_needs_self" : "dust.pylon.tool_needs_touch";
        gear.set(DustComponentDataRegistry.SPELL.get(), fitted);
        gear.set(DustComponentDataRegistry.SPELL_TREE.get(), link);
        gear.remove(DustComponentDataRegistry.SPELL_LOCKED.get());
        dress(gear);
        Map<DustElement, Integer> uses = uses(gear);
        contents(gear).dust().forEach((element, amount) -> {
            if (!uses.containsKey(element)) CarriedDust.add(player, element, amount, false);
        });
        setContents(gear, contents(gear));
        return null;
    }

    // The look and rules of gear with a spell: it glints, and can't be enchanted at a table
    public static void dress(ItemStack gear)
    {
        if (!gear.has(DustComponentDataRegistry.SPELL.get()) || gear.isEnchanted()) return;
        if (!gear.has(DataComponents.ENCHANTMENT_GLINT_OVERRIDE)) gear.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        if (gear.has(DataComponents.ENCHANTABLE)) gear.remove(DataComponents.ENCHANTABLE);
    }

    // Takes its spell off (it keeps its dust and capacity)
    private static void strip(ItemStack gear)
    {
        gear.remove(DustComponentDataRegistry.SPELL.get());
        gear.remove(DustComponentDataRegistry.SPELL_TREE.get());
        gear.remove(DustComponentDataRegistry.SPELL_LOCKED.get());
        gear.remove(DataComponents.ENCHANTMENT_GLINT_OVERRIDE);
        // As the item comes: enchantable again
        gear.copyFrom(DataComponents.ENCHANTABLE, gear.getItem().getDefaultInstance());
    }

    // ---- its dust ----

    public static int capacity(ItemStack gear)
    {
        return gear.getOrDefault(DustComponentDataRegistry.GEAR_CAPACITY.get(), DEFAULT_CAPACITY);
    }

    public static PouchContents contents(ItemStack gear)
    {
        return gear.getOrDefault(DustComponentDataRegistry.GEAR_DUST.get(), PouchContents.EMPTY);
    }

    // Keeps only what its spell uses (all of it while it has no spell)
    private static void setContents(ItemStack gear, PouchContents contents)
    {
        Map<DustElement, Integer> kept = new LinkedHashMap<>(contents.dust());
        if (gear.has(DustComponentDataRegistry.SPELL.get())) kept.keySet().retainAll(uses(gear).keySet());
        if (kept.isEmpty()) gear.remove(DustComponentDataRegistry.GEAR_DUST.get());
        else gear.set(DustComponentDataRegistry.GEAR_DUST.get(), new PouchContents(kept));
    }

    // The elements its spell uses, and how much of each a cast takes (none without a spell)
    public static Map<DustElement, Integer> uses(ItemStack gear)
    {
        Spell spell = gear.get(DustComponentDataRegistry.SPELL.get());
        return spell == null ? Map.of() : spell.totalDustCost();
    }

    // How much more of this element it takes
    public static int room(ItemStack gear, DustElement element)
    {
        Map<DustElement, Integer> uses = uses(gear);
        int each = uses.getOrDefault(element, 0);
        if (each <= 0) return 0;
        int cast = 0, held = 0;
        for (Map.Entry<DustElement, Integer> use : uses.entrySet()) {
            cast += use.getValue();
            held += contents(gear).of(use.getKey());
        }
        int capacity = capacity(gear);
        int share = Math.max(each, capacity * each / cast);
        // An element that divides unevenly leaves a little room over: the first one takes it
        if (uses.keySet().iterator().next().equals(element)) {
            int others = 0;
            for (Map.Entry<DustElement, Integer> use : uses.entrySet()) if (!use.getKey().equals(element)) others += Math.max(use.getValue(), capacity * use.getValue() / cast);
            share = Math.max(share, capacity - others);
        }
        return Math.max(0, Math.min(share - contents(gear).of(element), capacity - held));
    }

    // Puts dust in, as much as fits; returns how much
    public static int add(ItemStack gear, DustElement element, int amount)
    {
        int moved = Math.min(amount, room(gear, element));
        if (moved <= 0) return 0;
        setContents(gear, contents(gear).plus(element, moved));
        return moved;
    }

    public static void take(ItemStack gear, DustElement element, int amount)
    {
        setContents(gear, contents(gear).plus(element, -amount));
    }

    // Dust picked up: into the gear worn or held that uses it. Returns how much went in.
    public static int absorb(Player player, DustElement element, int amount)
    {
        int left = amount;
        for (EquipmentSlot slot : SLOTS) {
            ItemStack stack = player.getItemBySlot(slot);
            if (left > 0 && is(stack)) left -= add(stack, element, left);
        }
        return amount - left;
    }

    // From a Dust Jar or Element Vat, as much as fits; returns how much
    public static int fillFrom(DustJarBlockEntity jar, ItemStack gear)
    {
        if (jar.element() == null) return 0;
        int moved = Math.min(jar.amount(), room(gear, jar.element()));
        return moved <= 0 ? 0 : add(gear, jar.element(), jar.extract(moved));
    }

    // From a dust container, as much as fits; returns how much
    private static int fillFromPouch(ItemStack pouch, ItemStack gear)
    {
        int moved = 0;
        for (DustElement element : uses(gear).keySet()) {
            int in = add(gear, element, DustPouchItem.contents(pouch).of(element));
            if (in > 0) DustPouchItem.setContents(pouch, DustPouchItem.contents(pouch).plus(element, -in));
            moved += in;
        }
        return moved;
    }

    // From element dust, a dust container, or the containers on a belt
    private static int fillFromItem(ItemStack source, ItemStack gear, boolean one)
    {
        if (DustPouchItem.is(source)) return fillFromPouch(source, gear);
        if (source.getItem() instanceof DustBeltItem) {
            List<ItemStack> on = DustBeltItem.containers(source);
            int moved = 0;
            for (ItemStack pouch : on) moved += fillFromPouch(pouch, gear);
            if (moved > 0) DustBeltItem.setContainers(source, on);
            return moved;
        }
        DustElement element = CrystalElements.ofDust(source);
        if (element == null) return 0;
        int moved = add(gear, element, one ? 1 : source.getCount());
        source.shrink(moved);
        return moved;
    }

    // Clicked together in an inventory, either on the cursor. Nothing it can take: the click does what it usually does.
    @SubscribeEvent
    public static void onClicked(ItemStackedOnOtherEvent event)
    {
        ItemStack inSlot = event.getSlot().getItem(), onCursor = event.getCarriedSlotAccess().get();
        Player player = event.getPlayer();
        if (inSlot.isEmpty() || onCursor.isEmpty() || !event.getSlot().allowModification(player)) return;
        ItemStack gear = is(inSlot) ? inSlot : onCursor, source = gear == inSlot ? onCursor : inSlot;
        if (!is(gear) || is(source) || fillFromItem(source, gear, event.getClickAction() == ClickAction.SECONDARY) <= 0) return;
        event.getSlot().setChanged();
        player.playSound(SoundEvents.BUNDLE_INSERT, 0.8F, 0.8F + player.level().getRandom().nextFloat() * 0.4F);
        //? if >=26.3 {
        event.cancelWithResult(true);
        //?} else {
        /*event.setCanceled(true);
        *///?}
    }

    // ---- a spell or enchantments, not both ----

    // An anvil: nothing that would put an enchantment on gear with a spell
    @SubscribeEvent
    public static void onAnvil(AnvilUpdateEvent event)
    {
        if (!event.getLeft().has(DustComponentDataRegistry.SPELL.get()) || !is(event.getLeft())) return;
        ItemStack right = event.getRight();
        if (right.isEnchanted() || right.has(DataComponents.STORED_ENCHANTMENTS)) event.setCanceled(true);
    }

    // A grindstone: gear on its own loses its spell (and any enchantment, from before the two were kept apart). Two
    // together would mend one with the other's spell still on it, so that's refused while either has one.
    @SubscribeEvent
    public static void onGrindstone(GrindstoneEvent.OnPlaceItem event)
    {
        ItemStack top = event.getTopItem(), bottom = event.getBottomItem();
        boolean spells = hasSpell(top) || hasSpell(bottom);
        if (!spells) return;
        if (!top.isEmpty() && !bottom.isEmpty()) {
            event.setCanceled(true);
            return;
        }
        ItemStack bare = (top.isEmpty() ? bottom : top).copy();
        strip(bare);
        bare.set(DataComponents.ENCHANTMENTS, net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY);
        event.setOutput(bare);
        event.setXp(0);
    }

    private static boolean hasSpell(ItemStack stack)
    {
        return is(stack) && stack.has(DustComponentDataRegistry.SPELL.get());
    }

    // ---- in the hand ----

    // Its dust changing isn't a new item: without this, a tool casting its spell on the block it's mining would start
    // mining it over again (its item class asks here: SpellToolItem and the others)
    public static ItemStack forComparing(ItemStack gear)
    {
        ItemStack copy = gear.copy();
        copy.remove(DustComponentDataRegistry.GEAR_DUST.get());
        return copy;
    }
}
