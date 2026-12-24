package com.mowmaster.dust.Features.Research;

import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.Features.DustComposition.EnchantmentElements;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import net.neoforged.neoforge.event.entity.player.AnvilCraftEvent;
import org.jspecify.annotations.Nullable;

import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

// The Enchantment Research Tome: takes one enchantment off an item. In an anvil, the enchanted item (or a book of several
// enchantments) on the left and a tome on the right: the result is a vanilla enchanted book of one of its enchantments
// (every level of it), and taking it uses up the tome and leaves the item on the left with that enchantment gone. Which one:
// the first on the item, or the one whose name the anvil's name box holds (type "sharp" for Sharpness). Costs 3 levels of
// experience per level of the enchantment.
// A book of a single enchantment is how an enchantment is researched (EnchantmentElements): it's made of nothing but the
// enchantment's elements, and is taken apart at the Elemental Examiner and the research tables like any other item.
@EventBusSubscriber(modid = DustReferences.MODID)
public class EnchantmentTomeItem extends Item
{
    // Experience levels per level of the enchantment taken out
    private static final int XP_PER_LEVEL = 3;

    public EnchantmentTomeItem(Properties properties)
    {
        super(properties);
    }

    // A vanilla enchanted book of just this
    public static ItemStack book(Holder<Enchantment> enchantment, int level)
    {
        ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
        ItemEnchantments.Mutable stored = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        stored.set(enchantment, level);
        book.set(DataComponents.STORED_ENCHANTMENTS, stored.toImmutable());
        return book;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag)
    {
        builder.accept(Component.translatable(DustReferences.TOOLTIP + "enchantment_tome").withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, context, display, builder, flag);
    }

    // The anvil's result: a book of one of the left item's enchantments
    @SubscribeEvent
    public static void onAnvilUpdate(AnvilUpdateEvent event)
    {
        ItemStack left = event.getLeft();
        if (!(event.getRight().getItem() instanceof EnchantmentTomeItem) || left.getItem() instanceof EnchantmentTomeItem || left.getCount() != 1) return;
        Map.Entry<Holder<Enchantment>, Integer> chosen = chosen(left, event.getName());
        // A book of one enchantment already is what this would make
        if (chosen == null || (EnchantmentElements.isBook(left) && EnchantmentElements.on(left).size() == 1)) return;
        event.setOutput(book(chosen.getKey(), chosen.getValue()));
        event.setXpCost(Math.max(1, chosen.getValue() * XP_PER_LEVEL));
        event.setMaterialCost(1);
    }

    // Taken out: the left item comes back without that enchantment (the anvil would otherwise use it up)
    @SubscribeEvent
    public static void onAnvilCraft(AnvilCraftEvent.Post event)
    {
        ItemStack left = event.getLeft();
        if (!(event.getRight().getItem() instanceof EnchantmentTomeItem) || left.isEmpty() || !EnchantmentElements.isBook(event.getOutput())) return;
        Holder<Enchantment> taken = EnchantmentElements.on(event.getOutput()).keySet().iterator().next();
        ItemStack rest = left.copy();
        EnchantmentHelper.updateEnchantments(rest, enchantments -> enchantments.removeIf(holder -> holder.equals(taken)));
        event.getMenu().getSlot(0).set(rest);
    }

    // Which enchantment comes out: the one whose name the anvil's name box holds, else the first
    private static Map.@Nullable Entry<Holder<Enchantment>, Integer> chosen(ItemStack item, @Nullable String typed)
    {
        Map<Holder<Enchantment>, Integer> on = EnchantmentElements.on(item);
        if (on.isEmpty()) return null;
        String wanted = typed == null ? "" : typed.trim().toLowerCase(Locale.ROOT);
        if (!wanted.isEmpty()) {
            for (Map.Entry<Holder<Enchantment>, Integer> entry : on.entrySet()) {
                if (entry.getKey().value().description().getString().toLowerCase(Locale.ROOT).contains(wanted)) return entry;
            }
        }
        return on.entrySet().iterator().next();
    }
}
