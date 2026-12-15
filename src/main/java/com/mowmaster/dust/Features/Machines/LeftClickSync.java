package com.mowmaster.dust.Features.Machines;

import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.Features.Crafting.ElementCrafterBlockEntity;
import com.mowmaster.dust.Features.DustStorage.DustJarBlockEntity;
import com.mowmaster.mowlib.slots.IModelSlots;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// Left-clicking to take things out of a block (a station's or the crafter's slots: MowLib's ModelSlotInteractions; a
// Dust Jar; the Element Crafter's craft) is decided on each side: both cancel the click so the block isn't mined. Now
// and then the two disagree (the server reads where you're looking a tick late, and a slot's edge is a pixel away; or
// the client's copy of a slot is a moment behind): the server takes the click while the client starts mining. The
// client then mines on its own (the hitting animation and sound, the cracks) and never finishes, as the server won't.
// So whenever the server cancels a left-click on one of these blocks, it tells that player's client to stop mining it
// (StopMining; the client: Client/LeftClickSyncClient). Registered in DustMagicEvents, its handler in DustClient.
@EventBusSubscriber(modid = DustReferences.MODID)
public final class LeftClickSync
{
    private LeftClickSync() {}

    // receiveCanceled: this runs after everything else, and only cares about clicks something cancelled
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onLeftClick(PlayerInteractEvent.LeftClickBlock event)
    {
        if (!event.isCanceled() || event.getAction() != PlayerInteractEvent.LeftClickBlock.Action.START
                || !(event.getEntity() instanceof ServerPlayer player)) return;
        BlockEntity blockEntity = player.level().getBlockEntity(event.getPos());
        if (!(blockEntity instanceof IModelSlots || blockEntity instanceof DustJarBlockEntity || blockEntity instanceof ElementCrafterBlockEntity)) return;
        PacketDistributor.sendToPlayer(player, new StopMining(event.getPos().immutable()));
    }

    // Server -> client: stop mining this block, if you are
    public record StopMining(BlockPos pos) implements CustomPacketPayload
    {
        public static final Type<StopMining> TYPE = new Type<>(Identifier.fromNamespaceAndPath(DustReferences.MODID, "stop_mining"));
        public static final StreamCodec<RegistryFriendlyByteBuf, StopMining> STREAM_CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, StopMining::pos, StopMining::new);

        @Override
        public Type<StopMining> type()
        {
            return TYPE;
        }
    }
}
