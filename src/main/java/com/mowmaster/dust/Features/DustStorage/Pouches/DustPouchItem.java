package com.mowmaster.dust.Features.DustStorage.Pouches;

import com.mowmaster.dust.DustRegistries.DustComponentDataRegistry;
import com.mowmaster.dust.Features.DustComposition.CrystalElements;
import com.mowmaster.dust.Features.DustComposition.DustElement;
import com.mowmaster.dust.Features.DustComposition.ElementNames;
import com.mowmaster.dust.Features.DustStorage.HeldJarTransfer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.LevelReader;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.function.Consumer;

// A dust container: the Dust Sack (100 dust), Dust Bag (250) and Dust Pack (1000). It's how a player carries dust: worn on
// a belt (a Curios belt slot, or in an Alchemical Belt there: DustBeltItem), what spells use comes out of it and orbs and
// jars fill it (CarriedDust). In the inventory it only keeps what's in it.
//   what it holds   any mix of elements, up to its capacity in all (PouchContents)
//   labelled        crafted with a Jar Label while it holds a single element: from then on it takes only that one, and
//                   shows its icon and colour. Crafted with shears, the label comes off (PouchLabelRecipe)
//   its colour      the player's (MowLib's dyes, in the crafting grid; washed off in a cauldron), else its label's
//                   element's, else leather
//   element dust    clicked onto it in an inventory goes in, like items into a bundle
//   jars            held, it takes dust from Dust Jars, Element Vats and an Element Crafter's jars, and stores it there
//                   (PouchTransfer)
public class DustPouchItem extends Item
{
    // The colour of a plain one: a bundle's leather
    public static final int LEATHER = 0xCD7B46;
    private static final int TOOLTIP_LINES = 12;

    private final int capacity;

    public DustPouchItem(Properties properties, int capacity)
    {
        super(properties);
        this.capacity = capacity;
    }

    public int capacity()
    {
        return capacity;
    }

    public static boolean is(ItemStack stack)
    {
        return stack.getItem() instanceof DustPouchItem;
    }

    public static PouchContents contents(ItemStack pouch)
    {
        return pouch.getOrDefault(DustComponentDataRegistry.POUCH.get(), PouchContents.EMPTY);
    }

    public static void setContents(ItemStack pouch, PouchContents contents)
    {
        if (contents.dust().isEmpty()) pouch.remove(DustComponentDataRegistry.POUCH.get());
        else pouch.set(DustComponentDataRegistry.POUCH.get(), contents);
    }

    // The element it's labelled with, or null
    public static @Nullable DustElement label(ItemStack pouch)
    {
        return pouch.get(DustComponentDataRegistry.POUCH_LABEL.get());
    }

    // How much more of this element fits, in a container holding up to capacity
    public static int room(ItemStack pouch, DustElement element, int capacity)
    {
        DustElement label = label(pouch);
        return label != null && !label.equals(element) ? 0 : Math.max(0, capacity - contents(pouch).total());
    }

    public static int color(ItemStack pouch)
    {
        var dyed = pouch.get(DataComponents.DYED_COLOR);
        if (dyed != null) return dyed.rgb();
        DustElement label = label(pouch);
        return label != null ? label.color() : LEATHER;
    }

    // How full it looks: 0 empty, 1 a quarter, 2 half, 3 three quarters, 4 full (any dust at all is a quarter)
    public static int stage(ItemStack pouch)
    {
        int total = contents(pouch).total();
        if (total <= 0 || !(pouch.getItem() instanceof DustPouchItem item)) return 0;
        return Math.clamp(Math.round(4F * total / item.capacity), 1, 4);
    }

    // A better container made from one keeps its dust, label and colour; a better belt what's on it; a Vat the jar's dust.
    // (The Element Crafter: ElementCraftingRecipe.assemble)
    public static void keepContents(ItemStack result, List<ItemStack> ingredients)
    {
        for (ItemStack from : ingredients) {
            if (result.getItem() instanceof DustPouchItem && is(from)) {
                result.copyFrom(DustComponentDataRegistry.POUCH.get(), from);
                result.copyFrom(DustComponentDataRegistry.POUCH_LABEL.get(), from);
                result.copyFrom(DataComponents.DYED_COLOR, from);
            } else if (result.getItem() instanceof DustBeltItem && from.getItem() instanceof DustBeltItem) {
                result.copyFrom(DustComponentDataRegistry.BELT.get(), from);
            } else if (result.is(com.mowmaster.dust.DustRegistries.DustBlockRegistry.ELEMENT_VAT.asItem())
                    && from.is(com.mowmaster.dust.DustRegistries.DustBlockRegistry.DUST_JAR.asItem())) {
                result.copyFrom(DustComponentDataRegistry.DUST_JAR.get(), from);
            } else {
                continue;
            }
            return;
        }
    }

    // Sneaking with an item in hand normally skips the block's own right-click; a jar still gets it (PouchTransfer)
    @Override
    public boolean doesSneakBypassUse(ItemStack stack, LevelReader level, BlockPos pos, Player player)
    {
        return HeldJarTransfer.isTarget(level, pos);
    }

    // ---- in an inventory ----

    // Element dust clicked onto it goes in, as much as fits
    @Override
    public boolean overrideOtherStackedOnMe(ItemStack self, ItemStack other, Slot slot, ClickAction action, Player player, SlotAccess carried)
    {
        DustElement element = CrystalElements.ofDust(other);
        if (element == null || !slot.allowModification(player)) return false;
        int moved = Math.min(action == ClickAction.PRIMARY ? other.getCount() : 1, room(self, element, capacity));
        if (moved > 0) {
            setContents(self, contents(self).plus(element, moved));
            // Put back: some slots only hand out a copy (DustBeltItem)
            slot.set(self);
            other.shrink(moved);
            player.playSound(SoundEvents.BUNDLE_INSERT, 0.8F, 0.8F + player.level().getRandom().nextFloat() * 0.4F);
        }
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag)
    {
        DustElement label = label(stack);
        if (label != null) builder.accept(Component.translatable("dust.pouch.label", ElementNames.forClient(label)).withStyle(ChatFormatting.GRAY));
        builder.accept(Component.translatable("dust.pouch.amount", contents(stack).total(), capacity).withStyle(ChatFormatting.GRAY));
        describe(stack, "", TOOLTIP_LINES, builder);
        super.appendHoverText(stack, context, display, builder, flag);
    }

    // A line for each element in it: "[icon] Fire: 40"
    static void describe(ItemStack pouch, String indent, int most, Consumer<Component> builder)
    {
        int lines = 0;
        var dust = contents(pouch).dust();
        for (var held : dust.entrySet()) {
            if (++lines > most) {
                builder.accept(Component.literal(indent).append(Component.translatable("dust.pouch.more", dust.size() - most)).withStyle(ChatFormatting.DARK_GRAY));
                return;
            }
            builder.accept(Component.literal(indent).append(ElementNames.forClient(held.getKey())).append(": " + held.getValue()).withStyle(ChatFormatting.GRAY));
        }
    }
}
