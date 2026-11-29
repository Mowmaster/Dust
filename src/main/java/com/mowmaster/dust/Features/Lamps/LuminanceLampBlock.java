package com.mowmaster.dust.Features.Lamps;

import com.mowmaster.dust.DustRegistries.DustBlockEntityRegistry;
import com.mowmaster.dust.Features.Apparatus.still.DustChuteBlockEntity;
import com.mowmaster.dust.Features.DustComposition.DustElement;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

// The Lamp of Luminance: LuminanceLampBlockEntity does the work. Its filter, set as a filtered Dust Chute's is:
//   right-click with Research Notes      the element page they're open at (Light or Radiance)
//   right-click with that element's      its dust, Alchemical Dust or a crystal of it
//   right-click with shears              clears it
//   right-click with an empty hand       how much dust it holds, and its filter
public class LuminanceLampBlock extends LampBlock
{
    public LuminanceLampBlock(Properties properties)
    {
        super(properties);
    }

    @Override
    protected BlockEntityType<? extends LampBlockEntity> lampType()
    {
        return DustBlockEntityRegistry.LUMINANCE_LAMP.get();
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit)
    {
        if (!(level.getBlockEntity(pos) instanceof LuminanceLampBlockEntity lamp)) return InteractionResult.TRY_WITH_EMPTY_HAND;
        // Research Notes or a Shared Research Guide: the element page open on the client (DustChuteFilterPayload)
        if (stack.getItem() instanceof com.mowmaster.dust.Features.Research.ResearchBookItem) {
            if (level.isClientSide()) com.mowmaster.dust.Features.Apparatus.still.Client.DustChuteClient.filterFromNotes(pos);
            return InteractionResult.SUCCESS;
        }
        if (stack.getItem() instanceof ShearsItem) {
            if (lamp.filter() == null) return InteractionResult.TRY_WITH_EMPTY_HAND;
            if (level.isClientSide()) return InteractionResult.SUCCESS;
            lamp.setFilter(null);
            stack.hurtAndBreak(1, player, hand.asEquipmentSlot());
            level.playSound(null, pos, SoundEvents.SHEEP_SHEAR, SoundSource.BLOCKS, 0.8F, 1.2F);
            return InteractionResult.SUCCESS;
        }
        DustElement element = DustChuteBlockEntity.elementOf(stack);
        if (element == null) return InteractionResult.TRY_WITH_EMPTY_HAND;
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (!LuminanceLampBlockEntity.usable(element)) {
            player.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("dust.lamp.luminance_only"));
            return InteractionResult.SUCCESS;
        }
        lamp.setFilter(element);
        level.playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.8F, 1.0F);
        return InteractionResult.SUCCESS;
    }

    // Stonecutter: before 26.3, blocks were saved with a codec (MapCodec), and LanternBlock makes every subclass give
    // one. simpleCodec builds one that only stores the block properties. 26.3 dropped block codecs.
    //? if <26.3 {
    /*public static final com.mojang.serialization.MapCodec<LuminanceLampBlock> CODEC = simpleCodec(LuminanceLampBlock::new);

    @Override
    public com.mojang.serialization.MapCodec<LuminanceLampBlock> codec()
    {
        return CODEC;
    }
    *///?}
}
