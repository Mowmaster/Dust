package com.mowmaster.dust.Features.DustStorage;

import com.mowmaster.dust.DustRegistries.DustComponentDataRegistry;
import com.mowmaster.mowlib.keys.IKeyPlaceable;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.Block;

import java.util.function.Consumer;

// The Dust Jar's item: placed like any block, or with MowLib's place key (IKeyPlaceable). Carries its dust in the
// dust:dust_jar component (the block entity reads it back when placed); Client/DustJarTooltips shows it in the tooltip.
// Right-clicked on a placed Dust Jar or an Element Crafter, it pours its dust in rather than being placed (the blocks do
// it: HeldJarTransfer).
public class DustJarItem extends BlockItem implements IKeyPlaceable
{
    public DustJarItem(Block block, Properties properties)
    {
        super(block, properties);
    }

    // Sneaking with an item in hand normally skips the block's own right-click; on a Dust Jar or an Element Crafter the
    // block still gets it, so sneak + right-click pours all the held jar can (HeldJarTransfer)
    @Override
    public boolean doesSneakBypassUse(ItemStack stack, net.minecraft.world.level.LevelReader level, net.minecraft.core.BlockPos pos, net.minecraft.world.entity.player.Player player)
    {
        net.minecraft.world.level.block.entity.BlockEntity blockEntity = level.getBlockEntity(pos);
        return blockEntity instanceof DustJarBlockEntity || blockEntity instanceof com.mowmaster.dust.Features.Crafting.ElementCrafterBlockEntity;
    }
}
