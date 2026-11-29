package com.mowmaster.dust.Features.Golems;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.function.Consumer;

// A Work Rune as an item (one per RuneType): right-click a block's face to lay the rune on it. It lies in the block
// space in front of that face, against it; a space holds up to six, one on each side. Once laid it can't be seen or
// touched except with a Golem Wand in hand (GolemWandItem).
public class WorkRuneItem extends Item
{
    private final RuneType type;

    public WorkRuneItem(RuneType type, Properties properties)
    {
        super(properties);
        this.type = type;
    }

    public RuneType type()
    {
        return type;
    }

    @Override
    public InteractionResult useOn(UseOnContext context)
    {
        Level level = context.getLevel();
        BlockPos space = context.getClickedPos().relative(context.getClickedFace());
        Direction side = context.getClickedFace().getOpposite();
        // Not inside a solid block
        if (level.getBlockState(space).isCollisionShapeFullBlock(level, space)) return InteractionResult.FAIL;
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (!WorkRunes.put(level, new WorkRune(space, side, type, ItemStack.EMPTY, ItemStack.EMPTY, List.of()), false)) {
            if (context.getPlayer() != null) context.getPlayer().sendOverlayMessage(Component.translatable("dust.rune.taken"));
            return InteractionResult.FAIL;
        }
        level.playSound(null, space, SoundEvents.AMETHYST_BLOCK_PLACE, SoundSource.BLOCKS, 0.8F, 1.3F);
        context.getItemInHand().consume(1, context.getPlayer());
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag)
    {
        super.appendHoverText(stack, context, display, builder, flag);
        builder.accept(Component.translatable("dust.rune." + type.id + ".desc").withStyle(ChatFormatting.GRAY));
        builder.accept(Component.translatable("dust.rune.place").withStyle(ChatFormatting.DARK_GRAY));
    }
}
