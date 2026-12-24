package com.mowmaster.dust.Features.DustStorage.Pouches.Client;

import com.mojang.serialization.MapCodec;
import com.mowmaster.dust.Features.Crystals.Client.ElementCrystalTint;
import com.mowmaster.dust.Features.DustStorage.Pouches.DustPouchItem;
import net.minecraft.client.color.item.ItemTintSource;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

// An item model tint, {"type": "dust:pouch"}: a dust container's colour (its dye's, its label's element's, or leather). An
// element's darkest colours are lifted a little, or a bag labelled Chaos would be a black shape.
public record PouchTint() implements ItemTintSource
{
    public static final MapCodec<PouchTint> MAP_CODEC = MapCodec.unit(new PouchTint());

    @Override
    public int calculate(ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity entity)
    {
        boolean elements = DustPouchItem.label(stack) != null && !stack.has(DataComponents.DYED_COLOR);
        return elements ? ElementCrystalTint.lift(DustPouchItem.color(stack)) : 0xFF000000 | DustPouchItem.color(stack);
    }

    @Override
    public MapCodec<PouchTint> type()
    {
        return MAP_CODEC;
    }
}
