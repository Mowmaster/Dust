package com.mowmaster.dust.Features.Golems;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

import java.util.function.Consumer;

// Something a Work Golem wears (GolemAccessory): right-click a golem with it to put it on (what it wore comes back to
// you); shears take it off again.
public class GolemAccessoryItem extends Item
{
    private final GolemAccessory accessory;

    public GolemAccessoryItem(GolemAccessory accessory, Properties properties)
    {
        super(properties);
        this.accessory = accessory;
    }

    public GolemAccessory accessory()
    {
        return accessory;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag)
    {
        super.appendHoverText(stack, context, display, builder, flag);
        builder.accept(Component.translatable("dust.golem_accessory." + accessory.id + ".desc").withStyle(ChatFormatting.GRAY));
        builder.accept(Component.translatable("dust.golem_accessory.use").withStyle(ChatFormatting.DARK_GRAY));
    }
}
