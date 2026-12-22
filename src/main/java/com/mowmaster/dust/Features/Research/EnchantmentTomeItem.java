package com.mowmaster.dust.Features.Research;

import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.DustRegistries.DustItemRegistry;
import com.mowmaster.dust.Features.DustComposition.DustElement;
import com.mowmaster.dust.Features.DustComposition.EnchantmentElements;
import com.mowmaster.dust.Features.Research.Tabs.EffectResearchTab;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import net.neoforged.neoforge.event.entity.player.AnvilCraftEvent;
import org.jspecify.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

// The Enchantment Research Tome: how an enchantment is researched.
//   extracting   in an anvil, an enchanted item (or enchanted book) on the left and a blank tome on the right: the result
//                is the tome holding one of the item's enchantments (every level of it), and taking it leaves the item
//                on the left with that enchantment gone (a book with nothing left becomes a plain book). Which one: the
//                first on the item, or the one whose name the anvil's name box holds (type "sharp" for Sharpness).
//                Costs 3 levels of experience per level of the enchantment.
//   reading      right-click it with Research Notes in your inventory: the enchantment is researched (its entry in the
//                Effects tab, every level of it, and its elements: EnchantmentElements), and the tome is blank again
//                for the next one
// What it holds is kept as stored enchantments (like an enchanted book's), so the usual tooltip lists it. Only a
// researched enchantment can be copied by the Element Replicator (studied).
@EventBusSubscriber(modid = DustReferences.MODID)
public class EnchantmentTomeItem extends Item
{
    // Experience levels per level of the enchantment taken out
    private static final int XP_PER_LEVEL = 3;

    public EnchantmentTomeItem(Properties properties)
    {
        super(properties);
    }

    // The enchantment it holds (with its level), or null for a blank tome
    public static Map.@Nullable Entry<Holder<Enchantment>, Integer> held(ItemStack tome)
    {
        ItemEnchantments stored = tome.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY);
        for (var entry : stored.entrySet()) return Map.entry(entry.getKey(), entry.getIntValue());
        return null;
    }

    public static ItemStack holding(Holder<Enchantment> enchantment, int level)
    {
        ItemStack tome = new ItemStack(DustItemRegistry.ENCHANTMENT_RESEARCH_TOME.get());
        ItemEnchantments.Mutable stored = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        stored.set(enchantment, level);
        tome.set(DataComponents.STORED_ENCHANTMENTS, stored.toImmutable());
        return tome;
    }

    @Override
    public boolean isFoil(ItemStack stack)
    {
        return held(stack) != null;
    }

    // ---- reading ----

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand)
    {
        ItemStack tome = player.getItemInHand(hand);
        Map.Entry<Holder<Enchantment>, Integer> held = held(tome);
        if (held == null) return InteractionResult.PASS;
        if (!(player instanceof ServerPlayer server)) return InteractionResult.SUCCESS;
        if (!Research.carriesNotes(server)) {
            server.sendOverlayMessage(Component.translatable("dust.enchantment_tome.needs_notes"));
            return InteractionResult.FAIL;
        }
        boolean learned = study(server, held.getKey());
        server.sendOverlayMessage(Component.translatable(learned ? "dust.enchantment_tome.studied" : "dust.enchantment_tome.known",
                held.getKey().value().description()));
        // The tome is blank again (one of a stack: the blank one goes back to the inventory)
        ItemStack blank = new ItemStack(this);
        if (tome.getCount() <= 1) {
            player.setItemInHand(hand, blank);
        } else {
            tome.shrink(1);
            com.mowmaster.mowlib.storage.StorageInteractions.giveToPlayer(player, blank);
        }
        level.playSound(null, player.blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.8F, 1.2F);
        return InteractionResult.SUCCESS;
    }

    // Researches the enchantment: its entry (started if it wasn't), every level, and its elements with the dust a level
    // holds of each (kept as the entry's measured elements; the book shows them per level). true if it wasn't
    // researched before.
    public static boolean study(ServerPlayer player, Holder<Enchantment> enchantment)
    {
        Identifier id = EffectResearchTab.enchantmentEntry(enchantment);
        if (id == null) return false;
        boolean before = studied(player, enchantment);
        ResearchEntry entry = new ResearchEntry(ResearchTabs.EFFECTS, id);
        EnchantmentElements elements = EnchantmentElements.of(enchantment);
        Map<DustElement, Integer> measured = new LinkedHashMap<>();
        for (DustElement element : elements.elements()) measured.put(element, Math.max(1, elements.perLevel()));
        int maxLevel = Math.max(1, enchantment.value().getMaxLevel());
        Research.observe(player, entry, player.blockPosition());
        Research.experiment(player, entry, research -> {
            EntryResearch out = research;
            for (int level = 1; level <= maxLevel; level++) out = out.withLevel(level - 1, 0F);
            return out.withMeasured(measured);
        });
        return !before;
    }

    // Whether the player has researched this enchantment with a tome (its entry has its elements)
    public static boolean studied(Player player, Holder<Enchantment> enchantment)
    {
        Identifier id = EffectResearchTab.enchantmentEntry(enchantment);
        if (id == null) return false;
        EntryResearch research = Research.get(player).get(new ResearchEntry(ResearchTabs.EFFECTS, id));
        return research != null && research.dust().anyMeasured();
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag)
    {
        builder.accept(Component.translatable(DustReferences.TOOLTIP + (held(stack) == null ? "enchantment_tome.blank" : "enchantment_tome.full"))
                .withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, context, display, builder, flag);
    }

    // ---- extracting (the anvil) ----

    // The anvil's result: the tome holding one of the left item's enchantments
    @SubscribeEvent
    public static void onAnvilUpdate(AnvilUpdateEvent event)
    {
        ItemStack left = event.getLeft();
        ItemStack right = event.getRight();
        if (!isBlankTome(right) || left.getItem() instanceof EnchantmentTomeItem) return;
        Map.Entry<Holder<Enchantment>, Integer> chosen = chosen(left, event.getName());
        if (chosen == null) return;
        event.setOutput(holding(chosen.getKey(), chosen.getValue()));
        event.setXpCost(Math.max(1, chosen.getValue() * XP_PER_LEVEL));
        event.setMaterialCost(1);
    }

    // Taken out: the left item comes back without that enchantment (the anvil would otherwise use it up)
    @SubscribeEvent
    public static void onAnvilCraft(AnvilCraftEvent.Post event)
    {
        ItemStack left = event.getLeft();
        if (!isBlankTome(event.getRight()) || !(event.getOutput().getItem() instanceof EnchantmentTomeItem)) return;
        Map.Entry<Holder<Enchantment>, Integer> taken = held(event.getOutput());
        if (taken == null || left.isEmpty()) return;
        ItemStack rest = left.copy();
        EnchantmentHelper.updateEnchantments(rest, enchantments -> enchantments.removeIf(holder -> holder.equals(taken.getKey())));
        // An enchanted book with nothing left in it is a plain book again
        if (rest.is(Items.ENCHANTED_BOOK) && rest.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY).isEmpty()) {
            rest = new ItemStack(Items.BOOK, rest.getCount());
        }
        event.getMenu().getSlot(0).set(rest);
    }

    private static boolean isBlankTome(ItemStack stack)
    {
        return stack.getItem() instanceof EnchantmentTomeItem && held(stack) == null;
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
