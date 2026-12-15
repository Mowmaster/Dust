package com.mowmaster.dust.Features.VoidPots;

import com.mowmaster.dust.Features.Spells.voidrift.VoidStorage;
import com.mowmaster.mowlib.transport.TransportType;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.resource.Resource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

// One MowLib transport type's way into the void (VoidStorage), as a pot hands it to hoppers, pipes and other mods.
//   Void Pot     (withdraws false) takes anything of the type, without limit, and gives nothing back
//   Abyssal Pot  (withdraws true) takes nothing in; it shows one slot holding the first (oldest) thing of the type the
//                void holds, and gives that out
// Changes go into the void at once, and are undone if the transaction they were made in is rolled back (a pipe only
// trying a move): each change is noted, and a rollback takes back the ones made since.
public final class VoidHandler<R extends Resource> implements ResourceHandler<R>
{
    private final TransportType<R> type;
    private final boolean withdraws;
    // The server, while the pot is in a server world (null on the client: nothing goes anywhere)
    private final Supplier<@Nullable MinecraftServer> server;

    // A change made: this much of resource in (positive) or out (negative)
    private record Change<R>(R resource, long amount) {}

    private final List<Change<R>> changes = new ArrayList<>();
    private final SnapshotJournal<Integer> journal = new SnapshotJournal<>()
    {
        @Override
        protected Integer createSnapshot()
        {
            return changes.size();
        }

        @Override
        protected void revertToSnapshot(Integer snapshot)
        {
            VoidStorage storage = storage();
            while (changes.size() > snapshot) {
                Change<R> change = changes.removeLast();
                if (storage == null) continue;
                if (change.amount() > 0) storage.remove(type, change.resource(), change.amount());
                else storage.putBack(type, change.resource(), -change.amount());
            }
        }

        @Override
        protected void onRootCommit(Integer originalState)
        {
            changes.clear();
        }
    };

    public VoidHandler(TransportType<R> type, boolean withdraws, Supplier<@Nullable MinecraftServer> server)
    {
        this.type = type;
        this.withdraws = withdraws;
        this.server = server;
    }

    private @Nullable VoidStorage storage()
    {
        MinecraftServer now = server.get();
        return now == null ? null : VoidStorage.get(now);
    }

    private VoidStorage.@Nullable Held<R> first()
    {
        VoidStorage storage = storage();
        return storage == null || !withdraws ? null : storage.first(type);
    }

    @Override
    public int size()
    {
        return 1;
    }

    @Override
    public R getResource(int index)
    {
        VoidStorage.Held<R> held = first();
        // An empty resource of this type: an empty handler's own answer (the type's storages all have one)
        return held != null ? held.resource() : emptyResource();
    }

    @Override
    public long getAmountAsLong(int index)
    {
        VoidStorage.Held<R> held = first();
        return held != null ? held.count() : 0;
    }

    @Override
    public long getCapacityAsLong(int index, R resource)
    {
        return withdraws ? getAmountAsLong(index) : Long.MAX_VALUE;
    }

    @Override
    public boolean isValid(int index, R resource)
    {
        return !withdraws && !resource.isEmpty();
    }

    @Override
    public int insert(int index, R resource, int amount, TransactionContext transaction)
    {
        if (withdraws || resource.isEmpty() || amount <= 0) return 0;
        VoidStorage storage = storage();
        if (storage == null) return 0;
        journal.updateSnapshots(transaction);
        // A type the void can't keep (no codec) is simply destroyed: that's what voiding is
        storage.add(type, resource, amount);
        changes.add(new Change<>(resource, amount));
        return amount;
    }

    @Override
    public int extract(int index, R resource, int amount, TransactionContext transaction)
    {
        if (!withdraws || resource.isEmpty() || amount <= 0) return 0;
        VoidStorage storage = storage();
        VoidStorage.Held<R> held = first();
        if (storage == null || held == null || !held.resource().equals(resource)) return 0;
        journal.updateSnapshots(transaction);
        int taken = (int) storage.remove(type, resource, amount);
        if (taken > 0) changes.add(new Change<>(resource, -taken));
        return taken;
    }

    // An empty resource of this type, from a fresh empty storage of it (asked once)
    private @Nullable R empty;

    private R emptyResource()
    {
        if (empty == null) empty = type.createStorage(EmptyHost.INSTANCE).getResource(0);
        return empty;
    }

    // A host for that throwaway storage: room for one of anything (an item storage needs a slot to answer for)
    private enum EmptyHost implements com.mowmaster.mowlib.transport.TransportStorageHost
    {
        INSTANCE;

        @Override
        public void onStorageChanged(TransportType<?> type) {}

        @Override
        public int getCapacity(TransportType<?> type)
        {
            return 1;
        }
    }
}
