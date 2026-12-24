package com.mowmaster.dust.Features.DustStorage;

import com.mowmaster.dust.DustRegistries.DustBlockEntityRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

// An Element Vat's dust (ElementVatBlock): a Dust Jar's, but up to 100,000 of it, and only picked up when it's empty
public class ElementVatBlockEntity extends DustJarBlockEntity
{
    public static final int CAPACITY = 100_000;

    public ElementVatBlockEntity(BlockPos pos, BlockState state)
    {
        super(DustBlockEntityRegistry.ELEMENT_VAT.get(), pos, state);
    }

    @Override
    public int capacity()
    {
        return CAPACITY;
    }

    @Override
    public boolean canPickUp(Player player)
    {
        return amount() <= 0;
    }

    @Override
    public void pickUp(ServerLevel level, BlockPos pos, BlockState state, Player player)
    {
        if (canPickUp(player)) super.pickUp(level, pos, state, player);
        else player.sendOverlayMessage(Component.translatable("dust.element_vat.not_empty"));
    }
}
