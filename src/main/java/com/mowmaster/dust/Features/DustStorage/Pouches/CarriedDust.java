package com.mowmaster.dust.Features.DustStorage.Pouches;

import com.mowmaster.dust.Compat.Curios.CuriosCompat;
import com.mowmaster.dust.Compat.Curios.CuriosCompat.Worn;
import com.mowmaster.dust.Features.DustComposition.DustElement;
import com.mowmaster.dust.Features.Magic.PlayerMagicHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;

// The dust a player carries: what's in the dust containers they wear (DustPouchItem, worn themselves or on a belt:
// DustBeltItem), in their Curios slots. PlayerMagicHelper's dust methods come here, so spells, orbs and jars all do.
// Only one container or belt counts, the first worn, however many slots other mods or packs add: a player isn't meant to
// have too much dust on hand. Containers in the inventory don't count (unless Curios isn't installed: then there's nowhere
// to wear one, so the first in the inventory does).
//   going in     labelled containers of that element first, then ones already holding some, then any with room
//   coming out   unlabelled containers first, so labelled ones are kept in reserve
// Works on both sides (a player's client knows what they wear), but only the server should change anything.
public final class CarriedDust
{
    private CarriedDust() {}

    private static boolean carriesDust(ItemStack stack)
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
        for (Worn worn : worn(player)) {
            if (DustPouchItem.is(worn.stack())) found.add(worn.stack());
            else found.addAll(DustBeltItem.containers(worn.stack()));
        }
        return found;
    }

    // Goes over every container worn, letting change alter each (it returns how much it moved); anything altered is put back
    // on the player. Returns the total moved.
    private static int alter(Player player, ToIntFunction<ItemStack> change)
    {
        int moved = 0;
        for (Worn worn : worn(player)) {
            ItemStack stack = worn.stack().copy();
            int here = 0;
            if (DustPouchItem.is(stack)) {
                here = change.applyAsInt(stack);
            } else {
                List<ItemStack> on = DustBeltItem.containers(stack);
                for (ItemStack container : on) here += change.applyAsInt(container);
                if (here > 0) DustBeltItem.setContainers(stack, on);
            }
            if (here > 0) worn.save().accept(stack);
            moved += here;
        }
        return moved;
    }

    // What one container holds for this player (more while Crystallized: PlayerMagicHelper.boosted)
    private static int capacity(Player player, ItemStack pouch)
    {
        return PlayerMagicHelper.boosted(player, ((DustPouchItem) pouch.getItem()).capacity());
    }

    public static Map<DustElement, Integer> all(Player player)
    {
        Map<DustElement, Integer> all = new LinkedHashMap<>();
        for (ItemStack pouch : containers(player)) DustPouchItem.contents(pouch).dust().forEach((element, amount) -> all.merge(element, amount, Integer::sum));
        return all;
    }

    public static int amount(Player player, DustElement element)
    {
        int amount = 0;
        for (ItemStack pouch : containers(player)) amount += DustPouchItem.contents(pouch).of(element);
        return amount;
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
        int[] left = {amount};
        for (int pass = 0; pass < 3 && left[0] > 0; pass++) {
            int now = pass;
            alter(player, pouch -> {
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
        int[] left = {amount};
        for (int pass = 0; pass < 2 && left[0] > 0; pass++) {
            boolean labelled = pass == 1;
            alter(player, pouch -> {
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
