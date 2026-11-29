package com.mowmaster.dust.Features.Golems;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

// The Golem Ledger: right-click it for a list (in chat) of the Work Golems you set down that are loaded in this world,
// nearest first, up to SHOWN: each one's name, where it is, its order, fuel, level and group. Sneak and right-click to
// recall them: every one within RECALL_RANGE follows you (WorkGolem.Mode.FOLLOW).
// With a dye in the other hand it works on that colour's group (golems given it with a Golem Wand and that dye):
//   right-click                  the group's next order (work, follow you, stay), all of them at once
//   right-click, at a Work Rune  links the whole group to the rune (unlinks it, if they all were)
//   sneak + right-click          lists the group
public class GolemLedgerItem extends Item
{
    public static final int SHOWN = 12;
    public static final int RECALL_RANGE = 64;

    public GolemLedgerItem(Properties properties)
    {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand)
    {
        if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;
        List<WorkGolem> golems = new ArrayList<>(server.getEntities(Golems.WORK_GOLEM.get(), golem -> golem.isAlive() && player.getUUID().equals(golem.owner())));
        golems.sort(Comparator.comparingDouble(golem -> golem.distanceToSqr(player)));
        net.minecraft.world.item.DyeColor dye = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND)
                .get(net.minecraft.core.component.DataComponents.DYE);
        if (dye != null) {
            groupAction(server, player, dye, golems.stream().filter(golem -> golem.group() == dye.ordinal()).toList());
            return InteractionResult.SUCCESS;
        }
        if (player.isSecondaryUseActive()) {
            int recalled = 0;
            for (WorkGolem golem : golems) {
                if (golem.distanceToSqr(player) > RECALL_RANGE * RECALL_RANGE) continue;
                golem.orderFollow(player);
                recalled++;
            }
            player.sendOverlayMessage(Component.translatable("dust.ledger.recalled", recalled));
            level.playSound(null, player.blockPosition(), SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 0.6F, 1.4F);
            return InteractionResult.SUCCESS;
        }
        list(player, Component.translatable("dust.ledger.header", golems.size()), golems);
        return InteractionResult.SUCCESS;
    }

    // The golems listed in chat under a heading, nearest first, up to SHOWN
    private static void list(Player player, Component heading, List<WorkGolem> golems)
    {
        player.sendSystemMessage(heading.copy().withStyle(ChatFormatting.GOLD));
        for (int i = 0; i < golems.size() && i < SHOWN; i++) {
            WorkGolem golem = golems.get(i);
            Component line = Component.translatable("dust.ledger.line", golem.getDisplayName(), golem.blockPosition().toShortString(),
                    Component.translatable("dust.golem.mode_name." + golem.mode().id), golem.fuel(), WorkGolem.MAX_FUEL, golem.golemLevel());
            if (golem.group() >= 0) line = line.copy().append(Component.translatable("dust.ledger.group", groupName(golem.group())));
            player.sendSystemMessage(line.copy().withStyle(ChatFormatting.GRAY));
        }
        if (golems.size() > SHOWN) player.sendSystemMessage(Component.translatable("dust.ledger.more", golems.size() - SHOWN).withStyle(ChatFormatting.DARK_GRAY));
        player.level().playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.8F, 1.0F);
    }

    public static Component groupName(int group)
    {
        net.minecraft.world.item.DyeColor dye = net.minecraft.world.item.DyeColor.values()[Math.max(0, Math.min(15, group))];
        return Component.translatable("color.minecraft." + dye.getSerializedName());
    }

    // A dye in the other hand: the order, link or list for that colour's group
    private static void groupAction(ServerLevel level, Player player, net.minecraft.world.item.DyeColor dye, List<WorkGolem> group)
    {
        Component name = groupName(dye.ordinal());
        if (player.isSecondaryUseActive()) {
            list(player, Component.translatable("dust.ledger.group_header", name, group.size()), group);
            return;
        }
        if (group.isEmpty()) {
            player.sendOverlayMessage(Component.translatable("dust.ledger.group_empty", name));
            return;
        }
        java.util.Optional<WorkRune> rune = WorkRunes.lookedAt(player);
        if (rune.isPresent()) {
            RuneRef ref = RuneRef.of(rune.get());
            boolean allLinked = group.stream().allMatch(golem -> golem.linkedRunes().contains(ref));
            int changed = 0;
            for (WorkGolem golem : group) {
                if (golem.linkedRunes().contains(ref) != allLinked) continue;
                if (golem.toggleLinked(ref)) changed++;
            }
            player.sendOverlayMessage(Component.translatable(allLinked ? "dust.ledger.group_unlinked" : "dust.ledger.group_linked", name, changed));
            level.playSound(null, rune.get().space(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.8F, 1.0F);
            return;
        }
        WorkGolem.Mode next = WorkGolem.Mode.values()[(group.get(0).mode().ordinal() + 1) % WorkGolem.Mode.values().length];
        for (WorkGolem golem : group) golem.order(next, player);
        player.sendOverlayMessage(Component.translatable("dust.ledger.group_order", name, group.size(), Component.translatable("dust.golem.mode_name." + next.id)));
        level.playSound(null, player.blockPosition(), SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 0.5F, 1.6F);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag)
    {
        super.appendHoverText(stack, context, display, builder, flag);
        builder.accept(Component.translatable("dust.ledger.tooltip").withStyle(ChatFormatting.GRAY));
    }
}
