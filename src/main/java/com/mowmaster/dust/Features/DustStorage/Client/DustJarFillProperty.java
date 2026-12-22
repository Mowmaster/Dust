package com.mowmaster.dust.Features.DustStorage.Client;

import com.mojang.serialization.MapCodec;
import com.mowmaster.dust.DustRegistries.DustComponentDataRegistry;
import com.mowmaster.dust.Features.DustStorage.DustJarContents;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperty;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

// "dust:jar_fill": how full a Dust Jar item is, in tenths (0 empty, 1 for any dust at all, 10 full), so its item
// definition can show the matching fill model (block/element_jar/element_jar_<tenths>). Registered by DustClient.
public record DustJarFillProperty() implements RangeSelectItemModelProperty
{
    public static final MapCodec<DustJarFillProperty> MAP_CODEC = MapCodec.unit(new DustJarFillProperty());

    @Override
    public float get(ItemStack stack, @Nullable ClientLevel level, @Nullable ItemOwner owner, int seed)
    {
        DustJarContents contents = stack.getOrDefault(DustComponentDataRegistry.DUST_JAR.get(), DustJarContents.EMPTY);
        int amount = contents.amount();
        if (amount <= 0) return 0;
        return Math.max(1, Math.min(10, (int) Math.ceil(10.0 * amount / DustJarContents.CAPACITY)));
    }

    @Override
    public MapCodec<DustJarFillProperty> type()
    {
        return MAP_CODEC;
    }
}
