package com.mowmaster.dust.Features.DustStorage;

import com.mowmaster.dust.DustRegistries.DustComponentDataRegistry;
import com.mowmaster.dust.Features.DustComposition.DustElement;
import com.mowmaster.mowlib.storage.StorageInteractions;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.Optional;

// Dust between a Dust Jar held in the hand and a jar in the world (a placed Dust Jar, or one of an Element Crafter's
// jars), on top of their other clicks:
//   left-click            takes 1000 into the held jar (as far as it has room)
//   sneak + left-click    takes all it can
//   right-click           pours 100 from the held jar in
//   sneak + right-click   pours all it can
// The held jar keeps its element as it empties (as a placed one does), so only that element goes back into it. A stack
// of held jars: one comes off the stack for it (the rest stay in the hand) and goes to the player.
public final class HeldJarTransfer
{
    public static final int TAKE = 1000, POUR = 100;

    private HeldJarTransfer() {}

    // A jar in the world: what it holds, and taking dust out of it and putting dust in
    public interface Target
    {
        @Nullable DustElement element();

        int amount();

        // The most it holds
        int capacity();

        // Up to count of this element in; returns how much went in
        int insert(DustElement element, int count);

        // Up to count out (it keeps its element); returns how much came out
        int extract(int count);
    }

    public static Target of(DustJarBlockEntity jar)
    {
        return new Target()
        {
            @Override public @Nullable DustElement element() { return jar.element(); }
            @Override public int amount() { return jar.amount(); }
            @Override public int capacity() { return jar.capacity(); }
            @Override public int insert(DustElement element, int count) { return jar.insertDust(element, count, false); }
            @Override public int extract(int count) { return jar.extract(count); }
        };
    }

    public static Target of(com.mowmaster.dust.Features.Crafting.ElementCrafterBlockEntity crafter, int jar)
    {
        return new Target()
        {
            @Override public @Nullable DustElement element() { return crafter.jarElement(jar); }
            @Override public int amount() { return crafter.jarAmount(jar); }
            @Override public int capacity() { return com.mowmaster.dust.Features.Crafting.ElementCrafterLayout.JAR_CAPACITY; }
            @Override public int insert(DustElement element, int count) { return crafter.insert(jar, element, count, false); }
            @Override public int extract(int count) { return crafter.takeFromJar(jar, count); }
        };
    }

    // Whether the block here has jars that a held jar or dust container (Pouches/PouchTransfer) works on
    public static boolean isTarget(net.minecraft.world.level.LevelReader level, BlockPos pos)
    {
        var blockEntity = level.getBlockEntity(pos);
        return blockEntity instanceof DustJarBlockEntity || blockEntity instanceof com.mowmaster.dust.Features.Crafting.ElementCrafterBlockEntity;
    }

    public static boolean isJar(ItemStack stack)
    {
        // Not an Element Vat's item: it's only ever carried empty
        return stack.getItem() instanceof DustJarItem && !stack.is(com.mowmaster.dust.DustRegistries.DustBlockRegistry.ELEMENT_VAT.asItem());
    }

    // The hand holding a Dust Jar (the main hand first), or null
    public static @Nullable InteractionHand jarHand(Player player)
    {
        if (isJar(player.getMainHandItem())) return InteractionHand.MAIN_HAND;
        if (isJar(player.getOffhandItem())) return InteractionHand.OFF_HAND;
        return null;
    }

    private static DustJarContents contents(ItemStack stack)
    {
        return stack.getOrDefault(DustComponentDataRegistry.DUST_JAR.get(), DustJarContents.EMPTY);
    }

    // Left-click: from the jar in the world into the held one (server). all: as much as it can, else up to TAKE.
    public static void take(Player player, InteractionHand hand, Target target, boolean all, BlockPos pos)
    {
        DustJarContents held = contents(player.getItemInHand(hand));
        DustElement element = target.element();
        if (element == null || target.amount() <= 0) return;
        if (held.element().isPresent() && held.element().get() != element) {
            player.sendOverlayMessage(Component.translatable("dust.dust_jar.held_other", DustJarInteractions.elementName(held.element().get(), player)));
            return;
        }
        int room = DustJarContents.CAPACITY - held.amount();
        if (room <= 0) {
            player.sendOverlayMessage(Component.translatable("dust.dust_jar.held_full"));
            return;
        }
        int moved = target.extract(Math.min(all ? Integer.MAX_VALUE : TAKE, Math.min(room, target.amount())));
        if (moved <= 0) return;
        setHeld(player, hand, new DustJarContents(Optional.of(element), held.amount() + moved, held.labels()));
        player.level().playSound(null, pos, SoundEvents.SAND_BREAK, SoundSource.BLOCKS, 0.6F, 1.4F);
        showHeld(player, element, held.amount() + moved);
    }

    // Right-click: from the held jar into the jar in the world (server). all: as much as it can, else up to POUR.
    public static void pour(Player player, InteractionHand hand, Target target, boolean all, BlockPos pos)
    {
        DustJarContents held = contents(player.getItemInHand(hand));
        if (held.element().isEmpty() || held.amount() <= 0) {
            player.sendOverlayMessage(Component.translatable("dust.dust_jar.held_empty"));
            return;
        }
        DustElement element = held.element().get();
        int moved = target.insert(element, Math.min(all ? Integer.MAX_VALUE : POUR, held.amount()));
        if (moved <= 0) {
            DustElement set = target.element();
            player.sendOverlayMessage(set != null && set != element
                    ? Component.translatable("dust.element_crafter.jar_other", DustJarInteractions.elementName(set, player))
                    : Component.translatable("dust.element_crafter.jar_full"));
            return;
        }
        setHeld(player, hand, new DustJarContents(Optional.of(element), held.amount() - moved, held.labels()));
        player.level().playSound(null, pos, SoundEvents.SAND_PLACE, SoundSource.BLOCKS, 0.6F, 1.4F);
        showHeld(player, element, held.amount() - moved);
    }

    // The held jar's new contents: on the jar in the hand, or on one taken off a stack of them (given to the player)
    private static void setHeld(Player player, InteractionHand hand, DustJarContents now)
    {
        ItemStack held = player.getItemInHand(hand);
        ItemStack jar = held.getCount() > 1 ? held.split(1) : held;
        if (now.isEmpty()) jar.remove(DustComponentDataRegistry.DUST_JAR.get());
        else jar.set(DustComponentDataRegistry.DUST_JAR.get(), now);
        if (jar != held) StorageInteractions.giveToPlayer(player, jar);
    }

    // "In your jar: Fire: 512 / 1000"
    private static void showHeld(Player player, DustElement element, int amount)
    {
        player.sendOverlayMessage(Component.translatable("dust.dust_jar.held", DustJarInteractions.describe(element, amount, DustJarContents.CAPACITY, player)));
    }
}
