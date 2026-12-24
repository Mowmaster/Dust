package com.mowmaster.dust.Features.VoidPots;

import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.Features.Spells.voidrift.VoidStorage;
import com.mowmaster.dust.DustRegistries.DustComponentDataRegistry;
import com.mowmaster.dust.Features.DustComposition.CrystalElements;
import com.mowmaster.dust.Features.DustComposition.DustComposition;
import com.mowmaster.dust.Features.DustComposition.DustElement;
import com.mowmaster.dust.Features.DustStorage.DustJarContents;
import com.mowmaster.dust.Features.DustStorage.Pouches.DustBeltItem;
import com.mowmaster.dust.Features.DustStorage.Pouches.DustPouchItem;
import com.mowmaster.dust.Features.DustStorage.Pouches.PouchContents;
import com.mowmaster.dust.Features.Machines.Compounds;
import com.mowmaster.mowlib.compacting.CompactingContents;
import com.mowmaster.mowlib.paging.PagedContents;
import com.mowmaster.mowlib.registry.MowLibDataComponents;
import com.mowmaster.mowlib.transport.TransportContents;
import net.neoforged.neoforge.transfer.resource.ResourceStack;
import net.neoforged.neoforge.transfer.item.ItemResource;
import com.mowmaster.mowlib.storage.StorageInteractions;
import com.mowmaster.mowlib.storage.TwoSlotItemAccess;
import com.mowmaster.mowlib.transport.TransportType;
import com.mowmaster.mowlib.transport.TransportTypes;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MobBucketItem;
import net.minecraft.world.item.SolidBucketItem;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.UseRemainder;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.resource.Resource;

import java.util.List;
import java.util.Optional;

// The Void Sack's trash slot: while a player carries a Void Sack (in their inventory, or worn in a Curios slot), their
// inventory screens (chests and every other container too) have one more slot (drawn and clicked on the client:
// Client/TrashSlotClient) that sends whatever is
// on the cursor into the void (VoidStorage, as the Void Pot and the sack do):
//   an item holding something is emptied and stays on the cursor; put in again empty, the item itself goes:
//     bundles and shulker boxes     their items go into the void
//     anything keeping its contents in MowLib's components (Bibliomania's storage books): whatever it holds goes in
//     Dust Jars, dust sacks and the like: their dust; alchemical compounds: their elements (as dust), leaving the paper,
//                                   bowl or glass bottle
//     buckets, tanks, batteries...  their fluid / energy / anything of MowLib's transport types goes into the void
//     milk, fish and powder snow buckets, potions and water bottles, soups and stews: their contents are gone, and
//                                   they're the empty bucket, bottle or bowl again (an item's use remainder)
//   anything else goes, the whole stack
// Shift-clicking never reaches it (it isn't one of the menu's slots). The client only asks; the server checks the sack
// is still carried and does it, the menu sends the changed cursor back, and the client is told (Trashed) so it can play
// the sound and the animation.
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

    // Server -> client: something went into the trash slot (the client plays the pot's sound and shows the item being
    // drawn into the void: Client/TrashSlotClient.onTrashed). stack: what was put in, as it was.
    public record Trashed(ItemStack stack) implements CustomPacketPayload
    {
        public static final Type<Trashed> TYPE = new Type<>(Identifier.fromNamespaceAndPath(DustReferences.MODID, "trashed"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Trashed> STREAM_CODEC = StreamCodec.composite(
                ItemStack.STREAM_CODEC, Trashed::stack, Trashed::new);

        @Override
        public Type<Trashed> type()
        {
            return TYPE;
        }
    }

    // The cursor's item is worked on as a copy in a two-slot holder (MowLib's TwoSlotItemAccess): slot 0 is the item,
    // slot 1 catches an emptied container that can't stay with the rest of its stack. So a single bucket of water
    // comes back to the cursor as an empty bucket, and one emptied out of a stack of full cells goes into the inventory
    // (or to the player's feet if it's full) while the rest stay on the cursor.
    public static void trash(ServerPlayer player)
    {
        if (player.isSpectator() || !hasSack(player)) return;
        ItemStack carried = player.containerMenu.getCarried();
        if (carried.isEmpty()) return;
        ItemStack before = carried.copy();
        VoidStorage storage = VoidStorage.get(player.level().getServer());
        // Things keeping what they hold on themselves: it goes into the void, the container is kept
        if (emptyItems(carried, storage) || emptyMowLib(carried, storage) || emptyDust(carried, storage)) {
            player.containerMenu.setCarried(carried);
            player.containerMenu.broadcastChanges();
            PacketDistributor.sendToPlayer(player, new Trashed(before));
            return;
        }
        TwoSlotItemAccess holder = new TwoSlotItemAccess(carried);
        int emptied = 0;
        for (TransportType<?> type : TransportTypes.REGISTRY) emptied += empty(player, type, holder.access());
        ItemStack emptyForm = emptied > 0 ? ItemStack.EMPTY : emptyForm(carried);
        if (!emptyForm.isEmpty()) {
            // A compound's elements go into the void as dust
            DustComposition compound = Compounds.of(carried);
            if (compound != null) compound.counted().forEach((element, amount) -> addDust(storage, element, (long) amount * carried.getCount()));
            // Milk, fish, potions, soups...: the empty bucket / bottle / bowl, one for each, on the cursor (any that
            // don't fit in one stack go to the inventory)
            int count = carried.getCount();
            int onCursor = Math.min(count, emptyForm.getMaxStackSize());
            player.containerMenu.setCarried(emptyForm.copyWithCount(onCursor));
            if (count > onCursor) StorageInteractions.giveToPlayer(player, emptyForm.copyWithCount(count - onCursor));
        } else if (emptied > 0) {
            ItemStack result = holder.result();
            ItemStack extra = holder.extra();
            if (result.isEmpty()) {
                player.containerMenu.setCarried(extra);
            } else {
                player.containerMenu.setCarried(result);
                StorageInteractions.giveToPlayer(player, extra);
            }
        } else {
            storage.add(before.copy());
            player.containerMenu.setCarried(ItemStack.EMPTY);
        }
        player.containerMenu.broadcastChanges();
        PacketDistributor.sendToPlayer(player, new Trashed(before));
    }

    // A bundle's or shulker box's items into the void (each the stack's count over), the stack left empty. true if it
    // held anything.
    private static boolean emptyItems(ItemStack stack, VoidStorage storage)
    {
        int count = stack.getCount();
        BundleContents bundle = stack.get(DataComponents.BUNDLE_CONTENTS);
        if (bundle != null && !bundle.items().isEmpty()) {
            for (ItemStackTemplate item : bundle.items()) addTimes(storage, item.create(), count);
            stack.set(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY);
            return true;
        }
        ItemContainerContents container = stack.get(DataComponents.CONTAINER);
        if (container != null && container.nonEmptyItemCopyStream().findAny().isPresent()) {
            container.nonEmptyItemCopyStream().forEach(item -> addTimes(storage, item, count));
            stack.set(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
            return true;
        }
        return false;
    }

    // What an item holds in one of MowLib's own components (books of fluid, experience, energy..., paged and compacting
    // books of items), into the void (each the stack's count over). true if it held anything.
    private static boolean emptyMowLib(ItemStack stack, VoidStorage storage)
    {
        int count = stack.getCount();
        TransportContents<?> transport = stack.get(MowLibDataComponents.TRANSPORT_CONTENTS.get());
        if (transport != null && !transport.isEmpty()) {
            addAll(storage, transport, count);
            stack.remove(MowLibDataComponents.TRANSPORT_CONTENTS.get());
            return true;
        }
        PagedContents paged = stack.get(MowLibDataComponents.PAGED_CONTENTS.get());
        if (paged != null && paged.totalAmount() > 0) {
            for (ResourceStack<ItemResource> page : paged.stacks()) storage.add(TransportTypes.ITEMS.get(), page.resource(), (long) page.amount() * count);
            stack.set(MowLibDataComponents.PAGED_CONTENTS.get(), PagedContents.empty(paged.pages()));
            return true;
        }
        CompactingContents compacting = stack.get(MowLibDataComponents.COMPACTING_CONTENTS.get());
        if (compacting != null && compacting.total() > 0) {
            // The pool as the fewest items: as many of the biggest tier as it makes, then the next...
            long left = compacting.total();
            for (CompactingContents.Tier tier : compacting.tiers().stream().sorted(java.util.Comparator.comparingInt(CompactingContents.Tier::value).reversed()).toList()) {
                storage.add(TransportTypes.ITEMS.get(), ItemResource.of(tier.item()), left / tier.value() * count);
                left %= tier.value();
            }
            stack.set(MowLibDataComponents.COMPACTING_CONTENTS.get(), new CompactingContents(List.of(), 0, 0, compacting.capacity()));
            return true;
        }
        return false;
    }

    private static <R extends Resource> void addAll(VoidStorage storage, TransportContents<R> contents, int count)
    {
        for (ResourceStack<R> held : contents.contents()) storage.add(contents.type(), held.resource(), (long) held.amount() * count);
    }

    // A Dust Jar's or dust container's dust into the void (they keep their labels), or a belt's containers. true if it held
    // any.
    private static boolean emptyDust(ItemStack stack, VoidStorage storage)
    {
        if (DustPouchItem.is(stack) && !DustPouchItem.contents(stack).dust().isEmpty()) {
            DustPouchItem.contents(stack).dust().forEach((element, amount) -> addDust(storage, element, amount));
            DustPouchItem.setContents(stack, PouchContents.EMPTY);
            return true;
        }
        // A belt's containers, as a bundle's items
        List<ItemStack> on = stack.getItem() instanceof DustBeltItem ? DustBeltItem.containers(stack) : List.of();
        if (!on.isEmpty()) {
            on.forEach(storage::add);
            DustBeltItem.setContainers(stack, List.of());
            return true;
        }
        DustJarContents jar = stack.get(DustComponentDataRegistry.DUST_JAR.get());
        if (jar == null || jar.amount() <= 0 || jar.element().isEmpty()) return false;
        addDust(storage, jar.element().get(), (long) jar.amount() * stack.getCount());
        stack.set(DustComponentDataRegistry.DUST_JAR.get(), new DustJarContents(Optional.empty(), 0, jar.labels()));
        return true;
    }

    // This much of an element, as its dust item (how the void keeps dust: VoidAttraction). An element with no dust item is
    // simply gone.
    private static void addDust(VoidStorage storage, DustElement element, long amount)
    {
        ItemStack dust = CrystalElements.dustOf(element, 1);
        if (!dust.isEmpty()) storage.add(TransportTypes.ITEMS.get(), ItemResource.of(dust), amount);
    }

    private static void addTimes(VoidStorage storage, ItemStack item, int times)
    {
        for (int i = 0; i < times; i++) storage.add(item.copy());
    }

    // What a filled item is once its contents are gone (one of it), or EMPTY if it isn't one:
    //   its use remainder (a potion or water bottle -> glass bottle, a soup or stew -> bowl, milk -> bucket)
    //   a bucket holding a mob or a solid (fish, axolotl, tadpole, powder snow) -> bucket
    //   an alchemical compound -> what it was caught in: paper, a bowl or a glass bottle
    private static ItemStack emptyForm(ItemStack stack)
    {
        if (Compounds.of(stack) != null) {
            for (Compounds.Kind kind : Compounds.Kind.values()) if (stack.is(kind.item())) return new ItemStack(kind.container());
        }
        UseRemainder remainder = stack.get(DataComponents.USE_REMAINDER);
        if (remainder != null) {
            ItemStack empty = remainder.convertInto().create();
            if (!empty.isEmpty() && !empty.is(stack.getItem())) return empty.copyWithCount(1);
        }
        if (stack.getItem() instanceof MobBucketItem || stack.getItem() instanceof SolidBucketItem || stack.is(Items.MILK_BUCKET)) {
            return new ItemStack(Items.BUCKET);
        }
        if (stack.is(Items.POTION)) return new ItemStack(Items.GLASS_BOTTLE);
        return ItemStack.EMPTY;
    }

    // Everything of this type the item holds, into the void; how much went
    private static <R extends Resource> int empty(ServerPlayer player, TransportType<R> type, ItemAccess access)
    {
        var item = type.getItemHandler(access);
        if (item == null) return 0;
        return StorageInteractions.move(type, item, new VoidHandler<>(type, false, () -> player.level().getServer()), Integer.MAX_VALUE);
    }
}
