package com.mowmaster.dust.Compat.Curios;

import com.mowmaster.dust.Compat.TransactionLeakCheck;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotResult;

import java.util.List;
import java.util.function.Predicate;

// The calls into Curios' API. Only ever used through CuriosCompat, which checks Curios is installed first (this class
// can't load without it).
final class CuriosSlots
{
    private CuriosSlots() {}

    static List<ItemStack> find(LivingEntity entity, Predicate<ItemStack> test)
    {
        return CuriosApi.getCuriosInventory(entity)
                .map(handler -> handler.findCurios(test).stream().map(SlotResult::stack).toList())
                .orElse(List.of());
    }

    static List<CuriosCompat.Worn> worn(LivingEntity entity, Predicate<ItemStack> test)
    {
        return CuriosApi.getCuriosInventory(entity)
                .map(handler -> handler.findCurios(test).stream()
                        .map(found -> new CuriosCompat.Worn(found.stack(), stack -> {
                            boolean before = TransactionLeakCheck.open();
                            handler.setEquippedCurio(found.slotContext().identifier(), found.slotContext().index(), stack);
                            TransactionLeakCheck.after("CuriosCompat.Worn.save", before);
                        }))
                        .toList())
                .orElse(List.of());
    }
}
