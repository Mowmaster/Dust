package com.mowmaster.dust.Features.AncientLanguage;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

// A stone with one ancient glyph carved on its front face. GLYPH 0-25 = a-z. Ruins (AncientRuinFeature) carve
// words out of rows of these. Parchment on a stone gives a Transcription of a word containing its glyph, once per
// player; the stone then looks worn blank to that player (Client/GlyphStoneTint).
// Creative players can change the glyph by right-clicking with an empty hand (sneak to go backwards), for building
// your own glyph walls. Breaking one gives a Cracked Glyph Stone (see the loot table): no glyph left on it, so glyphs can't be collected
// without Silk Touch, but it does in any recipe that takes a Glyph Stone.
public class GlyphStoneBlock extends HorizontalDirectionalBlock
{
    public static final IntegerProperty GLYPH = IntegerProperty.create("glyph", 0, AncientLanguage.GLYPH_COUNT - 1);

    public GlyphStoneBlock(Properties properties)
    {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, net.minecraft.core.Direction.NORTH).setValue(GLYPH, 0));
    }

    // Stonecutter: before 26.3, blocks were saved with a codec (MapCodec), and this parent class makes every subclass
    // give one. simpleCodec builds one that only stores the block properties. 26.3 dropped block codecs.
    //? if <26.3 {
    /*public static final com.mojang.serialization.MapCodec<GlyphStoneBlock> CODEC = simpleCodec(GlyphStoneBlock::new);

    @Override
    protected com.mojang.serialization.MapCodec<GlyphStoneBlock> codec()
    {
        return CODEC;
    }
    *///?}

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder)
    {
        builder.add(FACING, GLYPH);
    }

    // The glyph faces the player placing it
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context)
    {
        return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult)
    {
        if (!player.isCreative()) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide()) {
            int step = player.isShiftKeyDown() ? AncientLanguage.GLYPH_COUNT - 1 : 1;
            level.setBlock(pos, state.setValue(GLYPH, (state.getValue(GLYPH) + step) % AncientLanguage.GLYPH_COUNT), 3);
        }
        return InteractionResult.SUCCESS;
    }
}
