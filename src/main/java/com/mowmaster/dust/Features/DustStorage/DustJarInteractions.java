package com.mowmaster.dust.Features.DustStorage;

import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.Features.DustComposition.CrystalElements;
import com.mowmaster.dust.Features.DustComposition.DustElement;
import com.mowmaster.dust.Features.DustStorage.Pouches.CarriedDust;
import com.mowmaster.dust.Features.DustStorage.Pouches.PouchTransfer;
import com.mowmaster.dust.Features.Magic.PlayerMagicHelper;
import com.mowmaster.mowlib.util.LeftClickCooldown;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

// The Dust Jar's clicks:
//   right-click with element dust    pours it in (as much as fits)
//   right-click with a Jar Label     sticks it on that side (it shows the element and amount: Client/DustJarRenderer)
//   right-click with shears          scrapes that side's label off (the label is lost)
//   (your dust store: the dust containers you wear, Pouches/CarriedDust)
//   right-click, empty hand          puts your dust store's dust of the jar's element into it (as much as fits): what's in
//                                    unlabelled containers, or if they hold none of it, what's in labelled ones. An empty
//                                    jar with no element takes the first element you carry, unlabelled containers first
//   left-click                       takes 1 dust into your dust store
//   sneak + left-click               takes 10
//   sneak + right-click, empty hand  picks the jar up, dust and all; an empty jar with an element clears it first
//                                    (MowLib's pick-up key picks any jar up straight away, element and all)
// With a Dust Jar in the hand, dust goes between the two jars instead (HeldJarTransfer): left-click takes 1000 into the
// held jar (sneak: all it can), right-click pours 100 from it (sneak: all it can). With a dust container (or a belt of
// them) in the hand, between it and the jar (Pouches/PouchTransfer): left-click takes 10 (sneak: 100), right-click stores
// all it has of the jar's element.
// An empty jar left-clicked is mined as normal.
@EventBusSubscriber(modid = DustReferences.MODID)
public final class DustJarInteractions
{
    // What a left-click with the hand takes, and a sneaking one (the Element Crafter's jars too)
    public static final int TAKE = 1, SNEAK_TAKE = 10;

    private DustJarInteractions() {}

    // Element dust items into the jar. True if any went in.
    public static boolean pour(DustJarBlockEntity jar, ItemStack stack, Player player)
    {
        DustElement dust = CrystalElements.ofDust(stack);
        if (dust == null || !jar.accepts(dust)) return false;
        int moved = jar.insertDust(dust, stack.getCount(), false);
        if (moved <= 0) return false;
        stack.consume(moved, player); // creative players keep their stack
        player.level().playSound(null, jar.getBlockPos(), SoundEvents.SAND_PLACE, SoundSource.BLOCKS, 0.6F, 1.4F);
        return true;
    }

    // Takes this much dust (as far as the jar holds it and the store has room) from the jar into the player's dust store
    // (server)
    public static void takeIntoStore(DustJarBlockEntity jar, Player player, int amount)
    {
        DustElement element = jar.element();
        if (element == null || jar.amount() <= 0) return;
        int fits = PlayerMagicHelper.addDust(player, element, Math.min(amount, jar.amount()), true);
        if (fits <= 0) {
            player.sendOverlayMessage(Component.translatable("dust.dust_jar.full_store", elementName(element, player)));
            return;
        }
        int taken = jar.extract(fits);
        PlayerMagicHelper.addDust(player, element, taken, false);
        player.level().playSound(null, jar.getBlockPos(), SoundEvents.SAND_BREAK, SoundSource.BLOCKS, 0.6F, 1.4F);
        showContents(jar, player);
    }

    // The player's dust of the jar's element into the jar, as much as fits (server): one click takes from their unlabelled
    // containers, or if those hold none of it, from their labelled ones (CarriedDust.toStore). A jar with no element takes
    // the first element they carry, in the same order.
    public static void storeFromPlayer(DustJarBlockEntity jar, Player player)
    {
        DustElement element = jar.element();
        if (element == null) element = CarriedDust.toStore(player).stream().findFirst().orElse(null);
        // Carrying none of it: what the jar holds instead ([icon]512 / 1000)
        int carried = element == null ? 0 : CarriedDust.toStore(player, element);
        if (carried <= 0) {
            showContents(jar, player);
            return;
        }
        int fits = jar.insertDust(element, carried, true);
        if (fits <= 0) {
            showContents(jar, player);
            return;
        }
        int moved = PlayerMagicHelper.removeDust(player, element, fits, false);
        jar.insertDust(element, moved, false);
        player.level().playSound(null, jar.getBlockPos(), SoundEvents.SAND_PLACE, SoundSource.BLOCKS, 0.6F, 1.4F);
        showContents(jar, player);
    }

    // "Fire: 512 / 1000" over the hotbar
    public static void showContents(DustJarBlockEntity jar, Player player)
    {
        player.sendOverlayMessage(describe(jar.element(), jar.amount(), jar.capacity(), player));
    }

    // "Fire: 512 / 1000", or "Empty"
    public static Component describe(@org.jspecify.annotations.Nullable DustElement element, int amount, int capacity, Player viewer)
    {
        return element == null ? Component.translatable("dust.dust_jar.empty")
                : Component.translatable("dust.dust_jar.contents", com.mowmaster.dust.Features.DustComposition.ElementNames.icon(element), amount, capacity);
    }

    // An element's name as this player knows it (ElementNames: icon and name once discovered, else the ancient script)
    public static Component elementName(DustElement element, Player viewer)
    {
        return com.mowmaster.dust.Features.DustComposition.ElementNames.forViewer(element, viewer);
    }

    // ---- labels ----

    // A Jar Label onto the clicked side (one of the four around). True if it went on.
    public static boolean stickLabel(DustJarBlockEntity jar, net.minecraft.core.Direction side, ItemStack label, Player player)
    {
        if (jar.element() == null) {
            player.sendOverlayMessage(Component.translatable("dust.jar.label_needs_element"));
            return false;
        }
        if (!jar.addLabel(side)) return false;
        label.consume(1, player);
        player.level().playSound(null, jar.getBlockPos(), SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 0.8F, 1.2F);
        return true;
    }

    // Shears scrape the clicked side's label off (it's lost). True if there was one.
    public static boolean scrapeLabel(DustJarBlockEntity jar, net.minecraft.core.Direction side, ItemStack shears, Player player, net.minecraft.world.InteractionHand hand)
    {
        if (!jar.removeLabel(side)) return false;
        shears.hurtAndBreak(1, player, hand.asEquipmentSlot());
        player.level().playSound(null, jar.getBlockPos(), SoundEvents.SHEEP_SHEAR, SoundSource.BLOCKS, 0.8F, 1.2F);
        return true;
    }

    // Left-click: the event fires on both sides; cancelling it (when the jar has dust) stops the jar being mined
    @SubscribeEvent
    public static void onLeftClick(PlayerInteractEvent.LeftClickBlock event)
    {
        if (event.getAction() != PlayerInteractEvent.LeftClickBlock.Action.START) return;
        Player player = event.getEntity();
        Level level = player.level();
        if (!(level.getBlockEntity(event.getPos()) instanceof DustJarBlockEntity jar) || jar.amount() <= 0) return;
        event.setCanceled(true);
        if (level.isClientSide() || !LeftClickCooldown.ready(player, level)) return;
        // A Dust Jar in the hand: into it instead (HeldJarTransfer: 1000, sneaking all it can)
        if (HeldJarTransfer.isJar(player.getMainHandItem())) {
            HeldJarTransfer.take(player, net.minecraft.world.InteractionHand.MAIN_HAND, HeldJarTransfer.of(jar), player.isShiftKeyDown(), event.getPos());
            return;
        }
        // A dust container in the hand: into it (PouchTransfer: 10, sneaking 100)
        if (PouchTransfer.is(player.getMainHandItem())) {
            PouchTransfer.take(player, player.getMainHandItem(), HeldJarTransfer.of(jar), player.isShiftKeyDown(), event.getPos());
            return;
        }
        takeIntoStore(jar, player, player.isShiftKeyDown() ? SNEAK_TAKE : TAKE);
    }
}
