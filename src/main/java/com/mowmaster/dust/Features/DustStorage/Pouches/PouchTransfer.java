package com.mowmaster.dust.Features.DustStorage.Pouches;

import com.mowmaster.dust.Features.DustComposition.DustElement;
import com.mowmaster.dust.Features.DustComposition.ElementNames;
import com.mowmaster.dust.Features.DustStorage.DustJarInteractions;
import com.mowmaster.dust.Features.DustStorage.HeldJarTransfer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.List;

// Dust between a dust container held in the hand (or a belt with some on it) and a jar in the world: a Dust Jar, an
// Element Vat, or one of an Element Crafter's jars (HeldJarTransfer.Target), on top of their other clicks:
//   left-click            takes TAKE into the container (as far as the jar has it and there's room)
//   sneak + left-click    takes SNEAK_TAKE
//   right-click           stores all it holds of the jar's element (a jar with none set: of the first element in it)
// A belt works as its containers do when worn: into labelled ones first, out of unlabelled ones first (CarriedDust).
public final class PouchTransfer
{
    public static final int TAKE = 10, SNEAK_TAKE = 100;

    private PouchTransfer() {}

    public static boolean is(ItemStack stack)
    {
        return CarriedDust.carriesDust(stack);
    }

    // Left-click: from the jar into the held container (server)
    public static void take(Player player, ItemStack held, HeldJarTransfer.Target jar, boolean sneaking, BlockPos pos)
    {
        DustElement element = jar.element();
        if (element == null || jar.amount() <= 0) return;
        int moved = CarriedDust.addTo(player, held, element, Math.min(sneaking ? SNEAK_TAKE : TAKE, jar.amount()));
        if (moved <= 0) {
            player.sendOverlayMessage(Component.translatable("dust.pouch.no_room", held.getHoverName(), ElementNames.forViewer(element, player)));
            return;
        }
        jar.extract(moved);
        player.level().playSound(null, pos, SoundEvents.SAND_BREAK, SoundSource.BLOCKS, 0.6F, 1.4F);
        showHeld(player, held, element);
    }

    // Right-click: everything the held container has of the jar's element into the jar, as much as fits (server)
    public static void store(Player player, ItemStack held, HeldJarTransfer.Target jar, BlockPos pos)
    {
        List<ItemStack> containers = CarriedDust.containersOn(held);
        DustElement element = jar.element() != null ? jar.element() : CarriedDust.toStore(containers).stream().findFirst().orElse(null);
        int has = element == null ? 0 : CarriedDust.amountIn(containers, element);
        if (has <= 0) {
            player.sendOverlayMessage(element == null ? Component.translatable("dust.pouch.empty", held.getHoverName())
                    : Component.translatable("dust.pouch.none_of", held.getHoverName(), ElementNames.forViewer(element, player)));
            return;
        }
        int moved = jar.insert(element, has);
        if (moved <= 0) {
            player.sendOverlayMessage(Component.translatable("dust.element_crafter.jar_full"));
            return;
        }
        CarriedDust.removeFrom(held, element, moved);
        player.level().playSound(null, pos, SoundEvents.SAND_PLACE, SoundSource.BLOCKS, 0.6F, 1.4F);
        player.sendOverlayMessage(DustJarInteractions.describe(element, jar.amount(), jar.capacity(), player));
    }

    // "Dust Bag: [icon]45 (120 / 250 dust)"
    private static void showHeld(Player player, ItemStack held, DustElement element)
    {
        List<ItemStack> containers = CarriedDust.containersOn(held);
        int total = 0, capacity = 0;
        for (ItemStack container : containers) {
            total += DustPouchItem.contents(container).total();
            capacity += CarriedDust.capacity(player, container);
        }
        player.sendOverlayMessage(Component.translatable("dust.pouch.held", held.getHoverName(), ElementNames.icon(element),
                CarriedDust.amountIn(containers, element), Component.translatable("dust.pouch.amount", total, capacity)));
    }
}
