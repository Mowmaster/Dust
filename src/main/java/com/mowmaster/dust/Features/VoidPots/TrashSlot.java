package com.mowmaster.dust.Features.VoidPots;

import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.Features.Spells.voidrift.VoidStorage;
import com.mowmaster.mowlib.storage.StorageInteractions;
import com.mowmaster.mowlib.transport.TransportType;
import com.mowmaster.mowlib.transport.TransportTypes;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.transfer.resource.Resource;

// The Void Sack's trash slot: while a player carries a Void Sack (in their inventory, or worn in a Curios slot), their
// inventory screen has one more slot (drawn and clicked on the client: Client/TrashSlotClient) that sends whatever is
// on the cursor into the void (VoidStorage, as the Void Pot and the sack do):
//   an item holding something (a bucket of water, a shulker box, a battery: any of MowLib's transport types) is emptied
//   into the void and stays on the cursor; put in again empty, the item itself goes
//   anything else goes, the whole stack
// Shift-clicking never reaches it (it isn't one of the menu's slots). The client only asks; the server checks the sack
// is still carried and does it, and the menu sends the changed cursor back.
public final class TrashSlot
{
    private TrashSlot() {}

    // Whether this player carries a Void Sack anywhere it counts
    public static boolean hasSack(Player player)
    {
        return player.getInventory().contains(stack -> stack.getItem() instanceof VoidSackItem)
                || com.mowmaster.dust.Compat.Curios.CuriosCompat.wears(player, stack -> stack.getItem() instanceof VoidSackItem);
    }

    // Client -> server: the cursor's item was put in the trash slot
    public record Use() implements CustomPacketPayload
    {
        public static final Type<Use> TYPE = new Type<>(Identifier.fromNamespaceAndPath(DustReferences.MODID, "trash_slot"));
        public static final StreamCodec<ByteBuf, Use> STREAM_CODEC = StreamCodec.unit(new Use());

        @Override
        public Type<Use> type()
        {
            return TYPE;
        }

        // On the server's main thread
        public static void handle(Use payload, IPayloadContext context)
        {
            if (context.player() instanceof ServerPlayer player) trash(player);
        }
    }

    public static void trash(ServerPlayer player)
    {
        if (player.isSpectator() || !hasSack(player)) return;
        ItemStack carried = player.containerMenu.getCarried();
        if (carried.isEmpty()) return;
        VoidStorage storage = VoidStorage.get(player.level().getServer());
        int emptied = 0;
        for (TransportType<?> type : TransportTypes.REGISTRY) emptied += empty(player, type);
        if (emptied <= 0) {
            storage.add(carried.copy());
            player.containerMenu.setCarried(ItemStack.EMPTY);
        }
        player.containerMenu.broadcastChanges();
        player.level().playSound(null, player.blockPosition(), SoundEvents.BUNDLE_INSERT, SoundSource.PLAYERS, 0.8F, 0.6F);
    }

    // Everything of this type the cursor's item holds, into the void; how much went
    private static <R extends Resource> int empty(ServerPlayer player, TransportType<R> type)
    {
        var item = type.getItemHandler(StorageInteractions.cursorAccess(player));
        if (item == null) return 0;
        return StorageInteractions.move(type, item, new VoidHandler<>(type, false, () -> player.level().getServer()), Integer.MAX_VALUE);
    }
}
