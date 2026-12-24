package com.mowmaster.dust.Features.DustStorage.Pouches;

import com.mowmaster.dust.Compat.Curios.CuriosCompat;
import com.mowmaster.dust.Compat.Curios.CuriosCompat.Worn;
import com.mowmaster.dust.Features.DustComposition.DustElement;
import com.mowmaster.dust.Features.Magic.PlayerMagicHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.ToIntFunction;

// The dust a player carries: what's in the dust containers they wear (DustPouchItem, worn themselves or on a belt:
// DustBeltItem), in their Curios slots. PlayerMagicHelper's dust methods come here, so spells, orbs and jars all do.
// Only one container or belt counts, the first worn, however many slots other mods or packs add: a player isn't meant to
// have too much dust on hand. Containers in the inventory don't count (unless Curios isn't installed: then there's nowhere
// to wear one, so the first in the inventory does).
//   going in     labelled containers of that element first, then ones already holding some, then any with room
//   coming out   unlabelled containers first, so labelled ones are kept in reserve
// The same goes for a single container or belt in the hand (addTo, removeFrom: PouchTransfer).
// Works on both sides (a player's client knows what they wear), but only the server should change anything.
public final class CarriedDust
{
    private CarriedDust() {}

    static boolean carriesDust(ItemStack stack)
    {
        return stack.getItem() instanceof DustPouchItem || stack.getItem() instanceof DustBeltItem;
    }

    private static List<Worn> worn(Player player)
    {
        if (CuriosCompat.loaded()) return CuriosCompat.worn(player, CarriedDust::carriesDust).stream().limit(1).toList();
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            int slot = i;
            if (carriesDust(inventory.getItem(i))) return List.of(new Worn(inventory.getItem(i), stack -> inventory.setItem(slot, stack)));
        }
        return List.of();
    }

    // Copies of the containers they wear, in order (to look at)
    public static List<ItemStack> containers(Player player)
    {
        List<ItemStack> found = new ArrayList<>();
        for (Worn worn : worn(player)) found.addAll(containersOn(worn.stack()));
        return found;
    }

    // One stack's containers: itself, or those on a belt (copies of them)
    static List<ItemStack> containersOn(ItemStack stack)
    {
        return DustPouchItem.is(stack) ? List.of(stack) : DustBeltItem.containers(stack);
    }

    // Goes over one stack's containers, letting change alter each (it returns how much it moved). Returns the total moved.
    private static int alter(ItemStack stack, ToIntFunction<ItemStack> change)
    {
        if (DustPouchItem.is(stack)) return change.applyAsInt(stack);
        List<ItemStack> on = DustBeltItem.containers(stack);
        int moved = 0;
        for (ItemStack container : on) moved += change.applyAsInt(container);
        if (moved > 0) DustBeltItem.setContainers(stack, on);
        return moved;
    }

    // The same over every container worn; anything altered is put back on the player
    private static int alter(Player player, ToIntFunction<ItemStack> change)
    {
        int moved = 0;
        for (Worn worn : worn(player)) {
            ItemStack stack = worn.stack().copy();
            int here = alter(stack, change);
            if (here > 0) worn.save().accept(stack);
            moved += here;
        }
        return moved;
    }

    // What one container holds for this player (more while Crystallized: PlayerMagicHelper.boosted)
    static int capacity(Player player, ItemStack pouch)
    {
        return PlayerMagicHelper.boosted(player, ((DustPouchItem) pouch.getItem()).capacity());
    }

    public static Map<DustElement, Integer> all(Player player)
    {
        Map<DustElement, Integer> all = new LinkedHashMap<>();
        for (ItemStack pouch : containers(player)) DustPouchItem.contents(pouch).dust().forEach((element, amount) -> all.merge(element, amount, Integer::sum));
        return all;
    }

    // Everything carried, in the order to show it (the mana HUD): first the elements containers are labelled for, in the
    // order they're worn (0 when there's none left: it's still set aside for them), then the rest, the most first. Each
    // with all there is of it, whichever containers it's in.
    public static List<Map.Entry<DustElement, Integer>> toShow(Player player)
    {
        List<ItemStack> containers = containers(player);
        Map<DustElement, Integer> all = new LinkedHashMap<>();
        for (ItemStack pouch : containers) {
            DustElement label = DustPouchItem.label(pouch);
            if (label != null) all.put(label, 0);
        }
        int labelled = all.size();
        for (ItemStack pouch : containers) DustPouchItem.contents(pouch).dust().forEach((element, amount) -> all.merge(element, amount, Integer::sum));
        List<Map.Entry<DustElement, Integer>> shown = new ArrayList<>(all.entrySet());
        shown.subList(labelled, shown.size()).sort(Map.Entry.<DustElement, Integer>comparingByValue().reversed());
        return shown;
    }

    public static int amount(Player player, DustElement element)
    {
        return amountIn(containers(player), element);
    }

    static int amountIn(List<ItemStack> containers, DustElement element)
    {
        int amount = 0;
        for (ItemStack pouch : containers) amount += DustPouchItem.contents(pouch).of(element);
        return amount;
    }

    // ---- storing what's carried in a jar, by hand (a click on a Dust Jar, an Element Vat or an Element Crafter's jar) ----

    // The elements to store, in the order to offer them: those in unlabelled containers, then those only in labelled ones
    public static List<DustElement> toStore(Player player)
    {
        return toStore(containers(player));
    }

    static List<DustElement> toStore(List<ItemStack> containers)
    {
        Set<DustElement> elements = new LinkedHashSet<>();
        for (boolean labelled : new boolean[] {false, true}) {
            for (ItemStack pouch : containers) {
                if ((DustPouchItem.label(pouch) != null) == labelled) elements.addAll(DustPouchItem.contents(pouch).dust().keySet());
            }
        }
        return List.copyOf(elements);
    }

    // How much of an element one click stores: what's in the unlabelled containers; only when they hold none of it, what's
    // in the labelled ones (the next click, then). Taken out with remove, which goes in the same order.
    public static int toStore(Player player, DustElement element)
    {
        List<ItemStack> containers = containers(player);
        int loose = amountIn(containers.stream().filter(pouch -> DustPouchItem.label(pouch) == null).toList(), element);
        return loose > 0 ? loose : amountIn(containers, element);
    }

    // The most of this element they could carry, were everything that takes it empty
    public static int capacity(Player player, DustElement element)
    {
        int capacity = 0;
        for (ItemStack pouch : containers(player)) {
            DustElement label = DustPouchItem.label(pouch);
            if (label == null || label.equals(element)) capacity += capacity(player, pouch);
        }
        return capacity;
    }

    // Puts dust in, as much as fits; returns how much. simulate: only works it out.
    public static int add(Player player, DustElement element, int amount, boolean simulate)
    {
        if (amount <= 0) return 0;
        if (simulate) {
            int room = 0;
            for (ItemStack pouch : containers(player)) room += DustPouchItem.room(pouch, element, capacity(player, pouch));
            return Math.min(amount, room);
        }
        return add(player, element, amount, change -> alter(player, change));
    }

    // Into one stack's containers (held in the hand), as much as fits; returns how much
    static int addTo(Player player, ItemStack stack, DustElement element, int amount)
    {
        return add(player, element, amount, change -> alter(stack, change));
    }

    // containers: goes over the containers to fill with a change to make to each (alter)
    private static int add(Player player, DustElement element, int amount, Consumer<ToIntFunction<ItemStack>> containers)
    {
        int[] left = {amount};
        for (int pass = 0; pass < 3 && left[0] > 0; pass++) {
            int now = pass;
            containers.accept(pouch -> {
                boolean mine = switch (now) {
                    case 0 -> element.equals(DustPouchItem.label(pouch));
                    case 1 -> DustPouchItem.contents(pouch).of(element) > 0;
                    default -> true;
                };
                int moved = mine ? Math.min(left[0], DustPouchItem.room(pouch, element, capacity(player, pouch))) : 0;
                if (moved <= 0) return 0;
                DustPouchItem.setContents(pouch, DustPouchItem.contents(pouch).plus(element, moved));
                left[0] -= moved;
                return moved;
            });
        }
        return amount - left[0];
    }

    // Takes dust out; returns how much came out
    public static int remove(Player player, DustElement element, int amount, boolean simulate)
    {
        if (amount <= 0) return 0;
        if (simulate) return Math.min(amount, amount(player, element));
        return remove(element, amount, change -> alter(player, change));
    }

    // Out of one stack's containers (held in the hand); returns how much came out
    static int removeFrom(ItemStack stack, DustElement element, int amount)
    {
        return remove(element, amount, change -> alter(stack, change));
    }

    private static int remove(DustElement element, int amount, Consumer<ToIntFunction<ItemStack>> containers)
    {
        int[] left = {amount};
        for (int pass = 0; pass < 2 && left[0] > 0; pass++) {
            boolean labelled = pass == 1;
            containers.accept(pouch -> {
                if ((DustPouchItem.label(pouch) != null) != labelled) return 0;
                int moved = Math.min(left[0], DustPouchItem.contents(pouch).of(element));
                if (moved <= 0) return 0;
                DustPouchItem.setContents(pouch, DustPouchItem.contents(pouch).plus(element, -moved));
                left[0] -= moved;
                return moved;
            });
        }
        return amount - left[0];
    }
}
