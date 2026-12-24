package com.mowmaster.dust.Features.DustStorage;

import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.Features.DustComposition.CrystalElements;
import com.mowmaster.dust.Features.DustComposition.DustElement;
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
//   right-click, empty hand          empties your dust store of the jar's element into it (as much as fits); an
//                                    empty jar with no element takes the first element you carry
//   left-click                       takes 1% of how much of an element you can carry into your dust store (at least 1)
//   sneak + left-click               takes 10% (at least 10)
//   sneak + right-click, empty hand  picks the jar up, dust and all; an empty jar with an element clears it first
//                                    (MowLib's pick-up key picks any jar up straight away, element and all)
// With a Dust Jar in the hand, dust goes between the two jars instead (HeldJarTransfer): left-click takes 1000 into the
// held jar (sneak: all it can), right-click pours 100 from it (sneak: all it can).
// An empty jar left-clicked is mined as normal.
@EventBusSubscriber(modid = DustReferences.MODID)
public final class DustJarInteractions
{
    public static final int CLICK_PERCENT = 1, CLICK_MINIMUM = 1;
    public static final int SNEAK_PERCENT = 10, SNEAK_MINIMUM = 10;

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

    // Takes percent of the player's capacity for one element (at least minimum, as far as the jar holds that much and
    // the store has room) from the jar into their dust store (server)
    public static void takeIntoStore(DustJarBlockEntity jar, Player player, int percent, int minimum)
    {
        DustElement element = jar.element();
        if (element == null || jar.amount() <= 0) return;
        int wanted = Math.max(minimum, PlayerMagicHelper.dustCap(player, element) * percent / 100);
        int fits = PlayerMagicHelper.addDust(player, element, Math.min(wanted, jar.amount()), true);
        if (fits <= 0) {
            player.sendOverlayMessage(Component.translatable("dust.dust_jar.full_store", elementName(element, player)));
            return;
        }
        int taken = jar.extract(fits);
        PlayerMagicHelper.addDust(player, element, taken, false);
        player.level().playSound(null, jar.getBlockPos(), SoundEvents.SAND_BREAK, SoundSource.BLOCKS, 0.6F, 1.4F);
        showContents(jar, player);
    }

    // The player's dust of the jar's element into the jar, as much as fits (server). A jar with no element takes the
    // first element the player carries (the dust store keeps the order they were picked up in).
    public static void storeFromPlayer(DustJarBlockEntity jar, Player player)
    {
        DustElement element = jar.element();
        if (element == null) element = PlayerMagicHelper.carriedDust(player).keySet().stream().findFirst().orElse(null);
        // Carrying none of it: what the jar holds instead ([icon]512 / 1000)
        if (element == null || PlayerMagicHelper.dust(player, element) <= 0) {
            showContents(jar, player);
            return;
        }
        int fits = jar.insertDust(element, PlayerMagicHelper.dust(player, element), true);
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
        if (player.isShiftKeyDown()) takeIntoStore(jar, player, SNEAK_PERCENT, SNEAK_MINIMUM);
        else takeIntoStore(jar, player, CLICK_PERCENT, CLICK_MINIMUM);
    }
}
