package com.mowmaster.dust.Features.Facades;

import com.mowmaster.dust.DustRegistries.DustComponentDataRegistry;
import com.mowmaster.dust.Features.DustStorage.DustTubeBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

// A Facade in the hand (FacadeBlock is what it does once it's down).
//   right-click a Glass Dust Tube            covers it
//   sneak + right-click a block              the facade takes that block's look (the whole stack: the dust:facade_look
//                                            component), just as it stands there, stairs turned and all; a facade's look is
//                                            copied off it the same way
//   sneak + right-click the air              takes the look off again
//   right-click anything else                goes down as a block
// Its icon shows the look, in the facade's frame (Client/FacadeItemModel).
public class FacadeItem extends BlockItem
{
    public FacadeItem(Block block, Properties properties)
    {
        super(block, properties);
    }

    public static @Nullable BlockState look(ItemStack stack)
    {
        return stack.get(DustComponentDataRegistry.FACADE_LOOK.get());
    }

    // "Facade (Stone Bricks)"
    @Override
    public Component getName(ItemStack stack)
    {
        BlockState look = look(stack);
        return look == null ? super.getName(stack) : Component.translatable("item.dust.facade.looks_like", look.getBlock().getName());
    }

    @Override
    public InteractionResult useOn(UseOnContext context)
    {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        Player player = context.getPlayer();
        BlockState clicked = level.getBlockState(pos);
        ItemStack stack = context.getItemInHand();
        if (player != null && player.isSecondaryUseActive()) {
            BlockState look = clicked.getBlock() instanceof FacadeBlock ? FacadeBlock.lookAt(level, pos) : clicked;
            if (look != null && !FacadeBlock.canLookLike(look)) {
                if (!level.isClientSide()) player.sendOverlayMessage(Component.translatable("dust.facade.cannot"));
                return InteractionResult.FAIL;
            }
            if (!level.isClientSide()) wear(stack, look == null ? null : FacadeBlock.asLook(look), level, player);
            return InteractionResult.SUCCESS;
        }
        if (clicked.getBlock() instanceof DustTubeBlock) {
            if (level instanceof ServerLevel server) {
                BlockState look = look(stack);
                FacadeBlock.cover(server, pos, look);
                SoundType sound = level.getBlockState(pos).getSoundType(level, pos, player);
                level.playSound(null, pos, sound.getPlaceSound(), SoundSource.BLOCKS, (sound.getVolume() + 1) / 2, sound.getPitch() * 0.8F);
                stack.consume(1, player);
            }
            return InteractionResult.SUCCESS;
        }
        return super.useOn(context);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand)
    {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.isSecondaryUseActive() || look(stack) == null) return super.use(level, player, hand);
        if (!level.isClientSide()) wear(stack, null, level, player);
        return InteractionResult.SUCCESS;
    }

    // The whole stack takes this look (null: takes it off)
    private static void wear(ItemStack stack, @Nullable BlockState look, Level level, Player player)
    {
        if (look == null) stack.remove(DustComponentDataRegistry.FACADE_LOOK.get());
        else stack.set(DustComponentDataRegistry.FACADE_LOOK.get(), look);
        level.playSound(null, player.blockPosition(), SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.PLAYERS, 0.8F, look == null ? 0.7F : 1.1F);
        player.sendOverlayMessage(look == null ? Component.translatable("dust.facade.plain") : Component.translatable("dust.facade.looks_like", look.getBlock().getName()));
    }
}
