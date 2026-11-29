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
// nearest first, up to SHOWN: each one's name, where it is, its order, fuel and level. Sneak and right-click to recall
// them: every one within RECALL_RANGE follows you (WorkGolem.Mode.FOLLOW).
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
        player.sendSystemMessage(Component.translatable("dust.ledger.header", golems.size()).withStyle(ChatFormatting.GOLD));
        for (int i = 0; i < golems.size() && i < SHOWN; i++) {
            WorkGolem golem = golems.get(i);
            player.sendSystemMessage(Component.translatable("dust.ledger.line", golem.getDisplayName(), golem.blockPosition().toShortString(),
                    Component.translatable("dust.golem.mode_name." + golem.mode().id), golem.fuel(), WorkGolem.MAX_FUEL, golem.golemLevel())
                    .withStyle(ChatFormatting.GRAY));
        }
        if (golems.size() > SHOWN) player.sendSystemMessage(Component.translatable("dust.ledger.more", golems.size() - SHOWN).withStyle(ChatFormatting.DARK_GRAY));
        level.playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.8F, 1.0F);
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag)
    {
        super.appendHoverText(stack, context, display, builder, flag);
        builder.accept(Component.translatable("dust.ledger.tooltip").withStyle(ChatFormatting.GRAY));
    }
}
