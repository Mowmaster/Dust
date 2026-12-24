package com.mowmaster.dust.Features.DustStorage.Pouches;

import com.mowmaster.dust.DustRegistries.DustComponentDataRegistry;
import com.mowmaster.dust.Features.DustStorage.HeldJarTransfer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.LevelReader;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

// A belt for dust containers (DustPouchItem): the Alchemical Belt holds 3, the Element Belt 5, the Elementalist's Sash 7.
// Worn in a Curios belt slot, every container on it is worn (CarriedDust). Filled and emptied like a bundle:
//   a container on the cursor, left-clicked onto the belt    goes on
//   the belt on the cursor, left-clicked onto a container    takes it on
//   right-click the belt with nothing on the cursor          takes the last one off
//   the belt on the cursor, right-clicked on an empty slot   puts the last one there
// Its containers are kept in the dust:belt component.
public class DustBeltItem extends Item
{
    private final int slots;

    public DustBeltItem(Properties properties, int slots)
    {
        super(properties);
        this.slots = slots;
    }

    // Copies of the containers on it
    public static List<ItemStack> containers(ItemStack belt)
    {
        ItemContainerContents held = belt.get(DustComponentDataRegistry.BELT.get());
        return held == null ? new ArrayList<>() : new ArrayList<>(held.nonEmptyItemCopyStream().toList());
    }

    public static void setContainers(ItemStack belt, List<ItemStack> containers)
    {
        if (containers.isEmpty()) belt.remove(DustComponentDataRegistry.BELT.get());
        else belt.set(DustComponentDataRegistry.BELT.get(), ItemContainerContents.fromItems(containers));
    }

    // Puts a container on; false if there's no room (or it isn't one)
    private boolean putOn(ItemStack belt, ItemStack container, Player player)
    {
        if (!DustPouchItem.is(container)) return false;
        List<ItemStack> on = containers(belt);
        if (on.size() >= slots) {
            player.playSound(SoundEvents.BUNDLE_INSERT_FAIL, 1.0F, 1.0F);
            return false;
        }
        on.add(container.copyWithCount(1));
        setContainers(belt, on);
        player.playSound(SoundEvents.BUNDLE_INSERT, 0.8F, 0.8F + player.level().getRandom().nextFloat() * 0.4F);
        return true;
    }

    private static ItemStack takeOff(ItemStack belt, Player player)
    {
        List<ItemStack> on = containers(belt);
        if (on.isEmpty()) return ItemStack.EMPTY;
        ItemStack last = on.removeLast();
        setContainers(belt, on);
        player.playSound(SoundEvents.BUNDLE_REMOVE_ONE, 0.8F, 0.8F + player.level().getRandom().nextFloat() * 0.4F);
        return last;
    }

    // slot.set(self): some slots (Curios', where the belt is worn, and those of many mods' containers) only hand out a
    // copy of what's in them. A belt changed without putting it back would still have what was taken off it.
    @Override
    public boolean overrideOtherStackedOnMe(ItemStack self, ItemStack other, Slot slot, ClickAction action, Player player, SlotAccess carried)
    {
        if (!slot.allowModification(player)) return false;
        if (action == ClickAction.PRIMARY && DustPouchItem.is(other)) {
            if (putOn(self, other, player)) {
                slot.set(self);
                other.shrink(1);
            }
            return true;
        }
        if (action != ClickAction.SECONDARY || !other.isEmpty()) return false;
        ItemStack off = takeOff(self, player);
        if (off.isEmpty()) return false;
        slot.set(self);
        carried.set(off);
        return true;
    }

    @Override
    public boolean overrideStackedOnOther(ItemStack self, Slot slot, ClickAction action, Player player)
    {
        ItemStack there = slot.getItem();
        if (action == ClickAction.PRIMARY && DustPouchItem.is(there) && slot.allowModification(player)) {
            if (containers(self).size() < slots) putOn(self, slot.safeTake(1, 1, player), player);
            return true;
        }
        if (action != ClickAction.SECONDARY || !there.isEmpty()) return false;
        List<ItemStack> on = containers(self);
        if (on.isEmpty() || !slot.mayPlace(on.getLast())) return false;
        slot.safeInsert(takeOff(self, player));
        return true;
    }

    // Sneaking with an item in hand normally skips the block's own right-click; a jar still gets it (PouchTransfer)
    @Override
    public boolean doesSneakBypassUse(ItemStack stack, LevelReader level, BlockPos pos, Player player)
    {
        return HeldJarTransfer.isTarget(level, pos);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag)
    {
        List<ItemStack> on = containers(stack);
        builder.accept(Component.translatable("dust.belt.containers", on.size(), slots).withStyle(ChatFormatting.GRAY));
        // Fewer lines each, the more there are
        int lines = on.isEmpty() ? 0 : Math.max(2, 14 / on.size());
        for (ItemStack container : on) {
            builder.accept(Component.empty().append(container.getHoverName()).append(" ")
                    .append(Component.translatable("dust.pouch.amount", DustPouchItem.contents(container).total(), ((DustPouchItem) container.getItem()).capacity()).withStyle(ChatFormatting.GRAY)));
            DustPouchItem.describe(container, "  ", lines, builder);
        }
        super.appendHoverText(stack, context, display, builder, flag);
    }
}
