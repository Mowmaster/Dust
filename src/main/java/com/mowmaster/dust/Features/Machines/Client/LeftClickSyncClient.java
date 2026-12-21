package com.mowmaster.dust.Features.Machines.Client;

import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.Features.Crafting.ElementCrafterBlockEntity;
import com.mowmaster.dust.Features.DustStorage.DustJarBlockEntity;
import com.mowmaster.dust.Features.Machines.LeftClickSync;
import com.mowmaster.mowlib.slots.IModelSlots;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

// The client side of LeftClickSync: a left-click that took something out of one of these blocks (a slot, a jar, the
// crafter) must not turn into mining it.
//   - The click itself (our own client cancelled it): the attack key is let go. Otherwise, with the button still held,
//     vanilla keeps calling continueDestroyBlock on the block every tick: the hitting swing and sound carry on (and on
//     a server, where the click goes back and forth, it can start a real dig the server never finishes) until the
//     player clicks again.
//   - The server took a click this client started mining (StopMining): mining stops, and the key is let go the same way.
// Letting the key go (KeyMapping.setDown(false)) only lasts until the player presses it again: each click takes once.
@EventBusSubscriber(modid = DustReferences.MODID, value = Dist.CLIENT)
public final class LeftClickSyncClient
{
    private LeftClickSyncClient() {}

    // receiveCanceled and LOWEST: after every handler, only for clicks one of them cancelled
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onLeftClick(PlayerInteractEvent.LeftClickBlock event)
    {
        if (!event.getLevel().isClientSide() || !event.isCanceled() || event.getAction() != PlayerInteractEvent.LeftClickBlock.Action.START) return;
        if (!takesClicks(event.getLevel().getBlockEntity(event.getPos()))) return;
        stop(event.getPos());
    }

    public static void onStopMining(LeftClickSync.StopMining message, IPayloadContext context)
    {
        stop(message.pos());
    }

    static boolean takesClicks(BlockEntity blockEntity)
    {
        return blockEntity instanceof IModelSlots || blockEntity instanceof DustJarBlockEntity || blockEntity instanceof ElementCrafterBlockEntity;
    }

    private static void stop(BlockPos pos)
    {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.gameMode == null) return;
        if (minecraft.gameMode.isDestroying()) minecraft.gameMode.stopDestroyBlock();
        // Only while that block is still the one being looked at (a late message shouldn't cut off digging elsewhere)
        if (minecraft.hitResult instanceof BlockHitResult hit && hit.getBlockPos().equals(pos)) minecraft.options.keyAttack.setDown(false);
    }
}
