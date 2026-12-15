package com.mowmaster.dust.Features.VoidPots;

import com.mowmaster.dust.Features.Spells.voidrift.VoidStorage;
import com.mowmaster.mowlib.transport.TransportTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.transfer.fluid.FluidResource;

import java.util.function.Consumer;

// The Void Sack: a bundle that keeps nothing. Items go in as into a bundle (click the sack onto an item, or an item onto
// the sack, in an inventory), whole stacks at a time, and go straight into the void (VoidStorage); nothing comes back out
// of it (the Abyssal Pot gives the void's things back).
// Lying on the ground it's the void's own: it doesn't burn (fire resistant), draws experience and dust orbs to it and
// takes them (VoidAttraction), and in a fluid it drinks every fluid source within 2 blocks (a 5x5x5 cube round it), like
// a sponge, into the void.
public class VoidSackItem extends Item
{
    // Every this many ticks in a fluid, it drinks the sources round it
    private static final int DRINK_TICKS = 10;
    private static final int DRINK_RADIUS = 2;

    public VoidSackItem(Properties properties)
    {
        super(properties);
    }

    // The sack (carried) clicked onto an item in a slot: the item goes in
    @Override
    public boolean overrideStackedOnOther(ItemStack sack, Slot slot, ClickAction action, Player player)
    {
        ItemStack target = slot.getItem();
        if (target.isEmpty() || !slot.allowModification(player)) return false;
        ItemStack taken = slot.safeTake(target.getCount(), target.getCount(), player);
        if (taken.isEmpty()) return false;
        swallow(player, taken);
        return true;
    }

    // An item (carried) clicked onto the sack: it goes in
    @Override
    public boolean overrideOtherStackedOnMe(ItemStack sack, ItemStack other, Slot slot, ClickAction action, Player player, SlotAccess carried)
    {
        if (other.isEmpty() || !slot.allowModification(player)) return false;
        swallow(player, other.copy());
        carried.set(ItemStack.EMPTY);
        return true;
    }

    // Into the void (the server keeps it; the client only takes it out of the inventory as well, and plays the sound)
    private static void swallow(Player player, ItemStack stack)
    {
        if (player.level() instanceof ServerLevel server) VoidStorage.get(server.getServer()).add(stack);
        player.playSound(SoundEvents.BUNDLE_INSERT, 0.8F, 0.6F + player.level().getRandom().nextFloat() * 0.2F);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag)
    {
        super.appendHoverText(stack, context, display, tooltip, flag);
        tooltip.accept(Component.translatable("dust.void_sack.tooltip").withStyle(net.minecraft.ChatFormatting.DARK_PURPLE));
    }

    // ---- on the ground ----

    @Override
    public boolean onEntityItemUpdate(ItemStack stack, ItemEntity entity)
    {
        if (!(entity.level() instanceof ServerLevel level)) return false;
        if (entity.tickCount % 2 == 0) VoidAttraction.pull(level, entity.position().add(0, 0.2, 0));
        if (entity.tickCount % DRINK_TICKS == 0 && !level.getFluidState(entity.blockPosition()).isEmpty()) drink(level, entity.blockPosition());
        return false;
    }

    // Every fluid source within DRINK_RADIUS of center into the void (a waterlogged block just stops being waterlogged)
    private static void drink(ServerLevel level, BlockPos center)
    {
        VoidStorage storage = VoidStorage.get(level.getServer());
        int drunk = 0;
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-DRINK_RADIUS, -DRINK_RADIUS, -DRINK_RADIUS), center.offset(DRINK_RADIUS, DRINK_RADIUS, DRINK_RADIUS))) {
            FluidState fluid = level.getFluidState(pos);
            if (fluid.isEmpty() || !fluid.isSource()) continue;
            BlockState state = level.getBlockState(pos);
            if (!(state.getBlock() instanceof BucketPickup pickup)) continue;
            // pickupBlock: what a bucket does, taking the source away (it hands back the filled bucket, which isn't wanted)
            if (pickup.pickupBlock(null, level, pos, state).isEmpty()) continue;
            storage.add(TransportTypes.FLUIDS.get(), FluidResource.of(fluid.getType()), 1000);
            drunk++;
        }
        if (drunk > 0) level.playSound(null, center, SoundEvents.SPONGE_ABSORB, SoundSource.BLOCKS, 1.0F, 0.8F);
    }
}
