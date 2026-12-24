package com.mowmaster.dust.Compat;

import com.mowmaster.dust.Dust;
import com.mowmaster.dust.DustConfig;
import com.mowmaster.dust.DustReferences;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import net.neoforged.neoforge.transfer.transaction.Transaction;

// A debugging aid (debug.transaction_leak_check in the config, off by default): finds transfer transactions a mod opened
// and never closed. Such a leak crashes whatever opens the next root transaction, often another mod's machine, whose
// stack trace says nothing about where the leak came from.
//   It looks after each player's tick (where Curios does its work, and before any machine ticks), after logging in,
//   respawning and changing dimension, after each of Dust's calls into Curios (CuriosCompat), and as the server's tick ends.
//   A leak is logged once, as an error naming where it was first noticed, the class that opened it, and a stack trace.
// It only reports: the transaction is left as it is.
@EventBusSubscriber(modid = DustReferences.MODID)
public final class TransactionLeakCheck
{
    // Whether the transaction open now has been reported already (server thread only)
    private static boolean reported;

    private TransactionLeakCheck() {}

    // Whether a transaction is open on this thread, if it's the server's and the check is on (else false)
    public static boolean open()
    {
        if (!DustConfig.flag(DustConfig.TRANSACTION_LEAK_CHECK)) return false;
        var server = ServerLifecycleHooks.getCurrentServer();
        return server != null && server.isSameThread() && Transaction.getLifecycle() != Transaction.Lifecycle.NONE;
    }

    // For a call that may well be made inside someone's transaction: before is what open() said ahead of it
    public static void after(String handler, boolean before)
    {
        if (!before) check(handler);
    }

    // Where no transaction should be open
    public static void check(String handler)
    {
        if (!open()) {
            reported = false;
            return;
        }
        if (reported) return;
        reported = true;
        Dust.LOGGER.error("A transfer transaction was left open, noticed after {}. {}", handler, opener(),
                new IllegalStateException("Transaction left open (noticed here, opened earlier)"));
    }

    // Which class opened it. NeoForge only tells in the error it gives when a second root transaction is opened.
    private static String opener()
    {
        if (Transaction.getLifecycle() != Transaction.Lifecycle.OPEN) return "It's closing.";
        try (Transaction ignored = Transaction.openRoot()) {
            return "";
        } catch (IllegalStateException alreadyOpen) {
            return alreadyOpen.getMessage();
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPlayerTick(EntityTickEvent.Post event)
    {
        if (event.getEntity() instanceof ServerPlayer player) check("the tick of player " + player.getScoreboardName());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event)
    {
        check("a player logging in");
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event)
    {
        check("a player respawning");
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event)
    {
        check("a player changing dimension");
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onServerTick(ServerTickEvent.Post event)
    {
        check("the server's tick");
    }
}
