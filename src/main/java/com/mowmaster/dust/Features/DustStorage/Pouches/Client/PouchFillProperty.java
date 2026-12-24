package com.mowmaster.dust.Features.DustStorage.Pouches.Client;

import com.mojang.serialization.MapCodec;
import com.mowmaster.dust.Features.DustStorage.Pouches.DustPouchItem;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperty;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

// "dust:pouch_fill": how full a dust container looks, 0 (empty) to 4 (full): which of its five models shows
public record PouchFillProperty() implements RangeSelectItemModelProperty
{
    public static final MapCodec<PouchFillProperty> MAP_CODEC = MapCodec.unit(new PouchFillProperty());

    @Override
    public float get(ItemStack stack, @Nullable ClientLevel level, @Nullable ItemOwner owner, int seed)
    {
        return DustPouchItem.stage(stack);
    }

    @Override
    public MapCodec<PouchFillProperty> type()
    {
        return MAP_CODEC;
    }
}
