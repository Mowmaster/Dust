package com.mowmaster.dust.Features.DustStorage.Pouches.Client;

import com.mojang.serialization.MapCodec;
import com.mowmaster.dust.Features.DustStorage.Pouches.DustPouchItem;
import net.minecraft.client.color.item.ItemTintSource;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

// An item model tint, {"type": "dust:pouch"}: a dust container's colour (its dye's, its label's element's, or leather)
public record PouchTint() implements ItemTintSource
{
    public static final MapCodec<PouchTint> MAP_CODEC = MapCodec.unit(new PouchTint());

    @Override
    public int calculate(ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity entity)
    {
        return 0xFF000000 | DustPouchItem.color(stack);
    }

    @Override
    public MapCodec<PouchTint> type()
    {
        return MAP_CODEC;
    }
}
