package com.mowmaster.dust.Compat.Curios;

import com.mowmaster.dust.Compat.TransactionLeakCheck;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;

import java.util.List;
import java.util.function.Predicate;

// Curios, if it's installed (an optional dependency): what an entity wears in its Curios slots. Safe to call without
// Curios: CuriosSlots, the class that touches Curios' API, is only loaded when Curios is there.
// Dust gives players a charm, a necklace and a belt slot (data/dust/curios/entities/dust.json); what fits where is the
// item tags data/curios/tags/item/<slot>.json (DustTagProviderItem): the Archon Sigils, Prism, Heart of Mana,
// Grimoires and the Void Sack (charm), the Void Locket (necklace), dust containers and their belts (belt).
public final class CuriosCompat
{
    private CuriosCompat() {}

    public static boolean loaded()
    {
        return ModList.get() != null && ModList.get().isLoaded("curios");
    }

    // The stacks in its Curios slots that pass the test (the real stacks: changes to them stay)
    public static List<ItemStack> equipped(LivingEntity entity, Predicate<ItemStack> test)
    {
        if (!loaded()) return List.of();
        boolean before = TransactionLeakCheck.open();
        List<ItemStack> found = CuriosSlots.find(entity, test);
        TransactionLeakCheck.after("CuriosCompat.equipped", before);
        return found;
    }

    // Something worn, and how to put a changed one back in its slot (Curios doesn't promise the stack it hands out is the one
    // in the slot)
    public record Worn(ItemStack stack, java.util.function.Consumer<ItemStack> save) {}

    public static List<Worn> worn(LivingEntity entity, Predicate<ItemStack> test)
    {
        if (!loaded()) return List.of();
        boolean before = TransactionLeakCheck.open();
        List<Worn> found = CuriosSlots.worn(entity, test);
        TransactionLeakCheck.after("CuriosCompat.worn", before);
        return found;
    }

    public static boolean wears(LivingEntity entity, Predicate<ItemStack> test)
    {
        return !equipped(entity, test).isEmpty();
    }
}
