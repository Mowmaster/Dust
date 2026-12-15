package com.mowmaster.dust.Features.Machines.Client;

import com.mowmaster.dust.Features.Machines.LeftClickSync;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.network.handling.IPayloadContext;

// The server took a left-click on a block this client may have started mining instead (LeftClickSync): stop mining it,
// so the hitting animation and sound don't carry on with nothing to show for them.
public final class LeftClickSyncClient
{
    private LeftClickSyncClient() {}

    public static void onStopMining(LeftClickSync.StopMining message, IPayloadContext context)
    {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.gameMode == null || !minecraft.gameMode.isDestroying()) return;
        // Only while it's still that block being looked at (and so being mined)
        if (minecraft.hitResult instanceof BlockHitResult hit && hit.getBlockPos().equals(message.pos())) {
            minecraft.gameMode.stopDestroyBlock();
        }
    }
}
