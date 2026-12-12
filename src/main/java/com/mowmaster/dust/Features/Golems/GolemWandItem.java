package com.mowmaster.dust.Features.Golems;

import com.mowmaster.dust.DustRegistries.DustComponentDataRegistry;
import com.mowmaster.mowlib.filter.HeldFilters;
import com.mowmaster.mowlib.items.workcards.WorkCardAreaItem;
import com.mowmaster.mowlib.storage.StorageInteractions;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

// The Golem Wand: while it's in the hotbar or offhand Work Runes show (Client/WorkRuneRenderer; reading glasses show them
// too), and while it's held they can be worked on.
// Looking at a rune:
//   right-click                         picks it, to link inventories to (dust:selected_rune); its links light up
//   right-click, a filter in the        puts the filter in it (any MowLib filter: which seeds it plants, later what it
//     offhand                           moves); the one it had comes back to you
//   right-click, a dye in the offhand   dyes it: dyed Wool Golems only take orders from runes of their colour (the dye
//                                       isn't used up)
//   right-click, an Area work card in   gives it that area (a card reaching further than the configured radius is
//     the offhand                       refused); the card it had comes back to you
//   right-click, a redstone torch in    switches it on or off
//     the offhand
//   right-click, redstone dust in the   steps its redstone control: ignored, works only while powered, only while not
//     offhand                           (power on its space or the block it's laid on)
//   right-click, glowstone dust in the  steps its priority (1-5): golems take jobs from higher-priority runes first
//     offhand
//   right-click, a Golem Core in the    steps how many golems may work it at once (any, 1, 2, 3, 4, 6, 8)
//     offhand
//   sneak + right-click                 takes it up (the rune, its filter and its card come back to you)
// With a rune picked, right-click an inventory to link it (again to unlink; up to WorkRune.MAX_LINKS, within the
// configured radius). Right-click the air (no rune in sight) to forget the picked rune.
public class GolemWandItem extends Item
{
    public GolemWandItem(Properties properties)
    {
        super(properties);
    }

    public static boolean holding(Player player)
    {
        return player.getMainHandItem().getItem() instanceof GolemWandItem || player.getOffhandItem().getItem() instanceof GolemWandItem;
    }

    // Whether Work Runes show for this player: a wand anywhere in the hotbar or the offhand (working on a rune still
    // needs it in hand), or a helmet that grants reading (MowLib's ReadingSight: Bibliomania's Reading Glasses, or a
    // helmet with its Reading enchantment)
    public static boolean showsRunes(Player player)
    {
        if (holding(player)) return true;
        for (int slot = 0; slot < 9; slot++) {
            if (player.getInventory().getItem(slot).getItem() instanceof GolemWandItem) return true;
        }
        return com.mowmaster.mowlib.reading.ReadingSight.canRead(player);
    }

    @Override
    public InteractionResult useOn(UseOnContext context)
    {
        Player player = context.getPlayer();
        if (player == null) return InteractionResult.PASS;
        if (WorkRunes.lookedAt(player).isPresent()) return use(context.getLevel(), player, context.getHand());
        ItemStack wand = context.getItemInHand();
        RuneRef picked = wand.get(DustComponentDataRegistry.SELECTED_RUNE.get());
        if (picked == null || GolemJobs.handler(context.getLevel(), context.getClickedPos()) == null) return InteractionResult.PASS;
        if (context.getLevel().isClientSide()) return InteractionResult.SUCCESS;
        link(context.getLevel(), player, wand, picked, context.getClickedPos().immutable());
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand)
    {
        ItemStack wand = player.getItemInHand(hand);
        Optional<WorkRune> looked = WorkRunes.lookedAt(player);
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (looked.isEmpty()) {
            if (wand.has(DustComponentDataRegistry.SELECTED_RUNE.get())) {
                wand.remove(DustComponentDataRegistry.SELECTED_RUNE.get());
                player.sendOverlayMessage(Component.translatable("dust.wand.cleared"));
            }
            return InteractionResult.SUCCESS;
        }
        WorkRune rune = looked.get();
        if (player.isSecondaryUseActive()) {
            takeUp(level, player, rune);
            return InteractionResult.SUCCESS;
        }
        ItemStack other = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        if (HeldFilters.isFilter(other)) {
            WorkRunes.put(level, rune.withFilter(other.split(1)), true);
            if (!rune.filter().isEmpty()) StorageInteractions.giveToPlayer(player, rune.filter());
            level.playSound(null, rune.space(), SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.8F, 1.2F);
            player.sendOverlayMessage(Component.translatable("dust.wand.filter_set"));
            return InteractionResult.SUCCESS;
        }
        // Its settings (WorkRune): a redstone torch switches it on or off, redstone dust steps its redstone control, glowstone
        // dust its priority, a Golem Core how many golems may work it, a lever a Use rune's click
        if (other.is(net.minecraft.world.item.Items.REDSTONE_TORCH)) {
            WorkRune changed = rune.withEnabled(!rune.enabled());
            WorkRunes.put(level, changed, true);
            settingChanged(level, player, changed, Component.translatable(changed.enabled() ? "dust.wand.rune_on" : "dust.wand.rune_off"));
            return InteractionResult.SUCCESS;
        }
        if (other.is(net.minecraft.world.item.Items.REDSTONE)) {
            WorkRune changed = rune.withRedstone((rune.redstone() + 1) % 3);
            WorkRunes.put(level, changed, true);
            settingChanged(level, player, changed, Component.translatable("dust.wand.rune_redstone." + changed.redstone()));
            return InteractionResult.SUCCESS;
        }
        if (other.is(net.minecraft.world.item.Items.GLOWSTONE_DUST)) {
            WorkRune changed = rune.withPriority(rune.priority() % WorkRune.MAX_PRIORITY + 1);
            WorkRunes.put(level, changed, true);
            settingChanged(level, player, changed, Component.translatable("dust.wand.rune_priority", changed.priority(), WorkRune.MAX_PRIORITY));
            return InteractionResult.SUCCESS;
        }
        if (other.is(net.minecraft.world.item.Items.LEVER) && rune.type() == RuneType.USE) {
            WorkRune changed = rune.withAction((rune.action() + 1) % WorkRune.ACTIONS);
            WorkRunes.put(level, changed, true);
            settingChanged(level, player, changed, Component.translatable("dust.wand.rune_action." + changed.action()));
            return InteractionResult.SUCCESS;
        }
        if (other.is(Golems.CORE.get())) {
            int next = 0;
            for (int i = 0; i < WorkRune.GOLEM_LIMITS.length; i++) {
                if (WorkRune.GOLEM_LIMITS[i] == rune.maxGolems()) next = WorkRune.GOLEM_LIMITS[(i + 1) % WorkRune.GOLEM_LIMITS.length];
            }
            WorkRune changed = rune.withMaxGolems(next);
            WorkRunes.put(level, changed, true);
            settingChanged(level, player, changed, next == 0 ? Component.translatable("dust.wand.rune_limit_any")
                    : Component.translatable("dust.wand.rune_limit", next));
            return InteractionResult.SUCCESS;
        }
        net.minecraft.world.item.DyeColor dye = other.get(net.minecraft.core.component.DataComponents.DYE);
        if (dye != null) {
            WorkRunes.put(level, rune.withColor(dye.ordinal()), true);
            level.playSound(null, rune.space(), SoundEvents.DYE_USE, SoundSource.BLOCKS, 0.8F, 1.0F);
            player.sendOverlayMessage(Component.translatable("dust.wand.dyed"));
            return InteractionResult.SUCCESS;
        }
        if (other.getItem() instanceof WorkCardAreaItem) {
            if (WorkRune.cardBox(other, rune.space()) == null) {
                player.sendOverlayMessage(Component.translatable("dust.wand.area_too_big", com.mowmaster.dust.DustConfig.GOLEM_MAX_RADIUS.get()));
                return InteractionResult.SUCCESS;
            }
            WorkRunes.put(level, rune.withArea(other.split(1)), true);
            if (!rune.area().isEmpty()) StorageInteractions.giveToPlayer(player, rune.area());
            level.playSound(null, rune.space(), SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.8F, 1.0F);
            player.sendOverlayMessage(Component.translatable("dust.wand.area_set"));
            return InteractionResult.SUCCESS;
        }
        wand.set(DustComponentDataRegistry.SELECTED_RUNE.get(), RuneRef.of(rune));
        player.sendOverlayMessage(Component.translatable("dust.wand.picked", Component.translatable("item.dust." + rune.type().id + "_rune"), rune.links().size(),
                WorkRune.MAX_LINKS).append(" ").append(settings(rune)));
        level.playSound(null, rune.space(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.8F, 1.4F);
        return InteractionResult.SUCCESS;
    }

    // A setting changed: what changed, then all its settings
    private static void settingChanged(Level level, Player player, WorkRune rune, Component what)
    {
        player.sendOverlayMessage(what.copy().append(" ").append(settings(rune)));
        level.playSound(null, rune.space(), SoundEvents.COMPARATOR_CLICK, SoundSource.BLOCKS, 0.6F, rune.active(level) ? 1.2F : 0.8F);
    }

    // "(on, priority 3, any golems, redstone ignored)"; a Use rune's with its click: "(right-click, on, ...)"
    public static Component settings(WorkRune rune)
    {
        Component settings = Component.translatable("dust.wand.rune_settings",
                Component.translatable(rune.enabled() ? "dust.wand.on" : "dust.wand.off"), rune.priority(),
                rune.maxGolems() == 0 ? Component.translatable("dust.wand.any") : Component.literal(String.valueOf(rune.maxGolems())),
                Component.translatable("dust.wand.redstone_short." + rune.redstone()));
        if (rune.type() != RuneType.USE) return settings;
        return Component.translatable("dust.wand.action_short." + rune.action()).append(" ").append(settings);
    }

    private static void takeUp(Level level, Player player, WorkRune rune)
    {
        WorkRunes.remove(level, rune.space(), rune.side());
        StorageInteractions.giveToPlayer(player, new ItemStack(Golems.RUNES.get(rune.type()).get()));
        if (!rune.filter().isEmpty()) StorageInteractions.giveToPlayer(player, rune.filter());
        if (!rune.area().isEmpty()) StorageInteractions.giveToPlayer(player, rune.area());
        level.playSound(null, rune.space(), SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.BLOCKS, 0.8F, 1.2F);
    }

    private static void link(Level level, Player player, ItemStack wand, RuneRef picked, BlockPos inventory)
    {
        WorkRune rune = WorkRunes.at(level, picked.space(), picked.side());
        if (rune == null) {
            wand.remove(DustComponentDataRegistry.SELECTED_RUNE.get());
            player.sendOverlayMessage(Component.translatable("dust.wand.gone"));
            return;
        }
        List<BlockPos> links = new ArrayList<>(rune.links());
        if (links.remove(inventory)) {
            WorkRunes.put(level, rune.withLinks(links), true);
            player.sendOverlayMessage(Component.translatable("dust.wand.unlinked", links.size(), WorkRune.MAX_LINKS));
            level.playSound(null, inventory, SoundEvents.AMETHYST_BLOCK_HIT, SoundSource.BLOCKS, 0.8F, 0.8F);
            return;
        }
        int max = com.mowmaster.dust.DustConfig.GOLEM_MAX_RADIUS.get();
        if (Math.abs(inventory.getX() - rune.space().getX()) > max || Math.abs(inventory.getY() - rune.space().getY()) > max
                || Math.abs(inventory.getZ() - rune.space().getZ()) > max) {
            player.sendOverlayMessage(Component.translatable("dust.wand.too_far", max));
            return;
        }
        if (links.size() >= WorkRune.MAX_LINKS) {
            player.sendOverlayMessage(Component.translatable("dust.wand.full", WorkRune.MAX_LINKS));
            return;
        }
        links.add(inventory);
        WorkRunes.put(level, rune.withLinks(links), true);
        player.sendOverlayMessage(Component.translatable("dust.wand.linked", links.size(), WorkRune.MAX_LINKS));
        level.playSound(null, inventory, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.8F, 1.0F);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag)
    {
        super.appendHoverText(stack, context, display, builder, flag);
        builder.accept(Component.translatable("dust.wand.tooltip").withStyle(ChatFormatting.GRAY));
        RuneRef picked = stack.get(DustComponentDataRegistry.SELECTED_RUNE.get());
        if (picked != null) builder.accept(Component.translatable("dust.wand.tooltip.picked", picked.space().toShortString()).withStyle(ChatFormatting.DARK_AQUA));
    }

    // Shines while it has a rune picked
    @Override
    public boolean isFoil(ItemStack stack)
    {
        return stack.has(DustComponentDataRegistry.SELECTED_RUNE.get()) || super.isFoil(stack);
    }
}
