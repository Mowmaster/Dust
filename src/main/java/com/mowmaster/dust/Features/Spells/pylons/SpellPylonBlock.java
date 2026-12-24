package com.mowmaster.dust.Features.Spells.pylons;

import com.mowmaster.dust.DustRegistries.DustBlockEntityRegistry;
import com.mowmaster.dust.DustRegistries.DustComponentDataRegistry;
import com.mowmaster.dust.Features.DustComposition.CrystalElements;
import com.mowmaster.dust.Features.DustComposition.DustElement;
import com.mowmaster.dust.Features.Spells.SpellScrollItem;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

// The Spell Pylon (SpellPylonBlockEntity has the tree):
//   Right-click with an element crystal   sets the spell's element (once; the crystal is used)
//   Right-click with a Spell Scroll        records the spell as it stands onto the scroll
//   Right-click with a modifier card       lays it on top: its modifier goes straight into the deck (one per spell)
//   Right-click with a spell tool          binds a Touch spell to it
//   Right-click with crystal armor         puts a Self spell on it
//   Right-click empty-handed               its element, level, experience, levels to spend, blessing and corruption
// Broken, it takes its whole tree with it and drops remembering its element and a tenth of its levels.
// active: has an element. facing: the side its connection arm points to, where the Shape Pylon goes (the way the
// player looked when placing it, so the tree grows away from them). The model's arm points north.
public class SpellPylonBlock extends Block implements EntityBlock
{
    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;

    public SpellPylonBlock(Properties properties)
    {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(ACTIVE, false).setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder)
    {
        builder.add(ACTIVE, FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context)
    {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection());
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state)
    {
        return new SpellPylonBlockEntity(pos, state);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type)
    {
        if (type != DustBlockEntityRegistry.SPELL_PYLON.get()) return null;
        // The client ticks too: the icons appearing as a player comes near (SpellPylonBlockEntity.clientTick)
        BlockEntityTicker<SpellPylonBlockEntity> ticker = level.isClientSide() ? SpellPylonBlockEntity::clientTick : SpellPylonBlockEntity::serverTick;
        return (BlockEntityTicker<T>) ticker;
    }

    // A broken pylon's memory comes back with it
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack)
    {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof SpellPylonBlockEntity pylon) {
            pylon.setMemory(stack.get(DustComponentDataRegistry.PYLON_MEMORY.get()));
        }
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit)
    {
        if (!(level.getBlockEntity(pos) instanceof SpellPylonBlockEntity pylon)) return InteractionResult.PASS;
        DustElement crystal = CrystalElements.of(stack);
        if (crystal != null) {
            if (!(player instanceof ServerPlayer serverPlayer)) return InteractionResult.SUCCESS;
            if (pylon.setElement(crystal, serverPlayer)) {
                stack.consume(1, player);
                level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_PLACE, SoundSource.BLOCKS, 1.0F, 1.0F);
                serverPlayer.sendOverlayMessage(pylon.info());
            } else {
                serverPlayer.sendOverlayMessage(Component.translatable("dust.pylon.has_element"));
            }
            return InteractionResult.SUCCESS;
        }
        // A Fused Crystal: the spell starts as its fusion (only on a Spell Pylon with no element yet)
        if (stack.getItem() instanceof com.mowmaster.dust.Features.Spells.FusedCrystalItem) {
            if (!(player instanceof ServerPlayer serverPlayer)) return InteractionResult.SUCCESS;
            Identifier fusion = com.mowmaster.dust.Features.Spells.FusedCrystalItem.fusionOf(stack);
            if (fusion != null && pylon.setFused(fusion, serverPlayer)) {
                stack.consume(1, player);
                level.playSound(null, pos, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1.0F, 1.2F);
            } else {
                serverPlayer.sendOverlayMessage(Component.translatable("dust.pylon.has_element"));
            }
            return InteractionResult.SUCCESS;
        }
        // A modifier card: laid on top, its modifier straight into the deck (one per spell)
        if (stack.getItem() instanceof com.mowmaster.dust.Features.Spells.ModifierCardItem card && card.playable()) {
            if (!(player instanceof ServerPlayer serverPlayer)) return InteractionResult.SUCCESS;
            String problem = pylon.placeCard(card.modifier());
            if (problem == null) {
                stack.consume(1, player);
                level.playSound(null, pos, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 1.0F, 0.8F);
                serverPlayer.sendOverlayMessage(Component.translatable("dust.pylon.card_placed",
                        Component.translatable("spell_modifier." + card.modifier().getNamespace() + "." + card.modifier().getPath())));
            } else {
                serverPlayer.sendOverlayMessage(Component.translatable(problem));
            }
            return InteractionResult.SUCCESS;
        }
        // Spell gear: a crystal weapon or tool takes a Touch spell, crystal armor a Self spell
        if (com.mowmaster.dust.Features.Spells.SpellGear.is(stack)) {
            if (!(player instanceof ServerPlayer serverPlayer)) return InteractionResult.SUCCESS;
            String problem = pylon.recordGear(stack, player);
            if (problem == null) {
                level.playSound(null, pos, SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.BLOCKS, 1.0F, 1.2F);
                serverPlayer.sendOverlayMessage(Component.translatable(com.mowmaster.dust.Features.Spells.SpellGear.isArmor(stack) ? "dust.pylon.armor_recorded" : "dust.pylon.tool_recorded"));
            } else {
                serverPlayer.sendOverlayMessage(Component.translatable(problem));
            }
            return InteractionResult.SUCCESS;
        }
        if (stack.getItem() instanceof SpellScrollItem) {
            if (!(player instanceof ServerPlayer serverPlayer)) return InteractionResult.SUCCESS;
            // The first scroll on a Spell Pylon unlocks the Dust Grinder (ResearchProgress)
            com.mowmaster.dust.Features.Research.ResearchProgress.onScrollOnPylon(serverPlayer);
            // A locked scroll keeps its spell
            if (com.mowmaster.dust.Features.Spells.SpellSync.locked(stack)) {
                serverPlayer.sendOverlayMessage(Component.translatable("dust.pylon.scroll_locked"));
                return InteractionResult.SUCCESS;
            }
            if (pylon.record(stack)) {
                level.playSound(null, pos, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 1.0F, 1.0F);
                serverPlayer.sendOverlayMessage(Component.translatable("dust.pylon.recorded"));
            } else {
                serverPlayer.sendOverlayMessage(Component.translatable("dust.pylon.cant_record"));
            }
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.TRY_WITH_EMPTY_HAND;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit)
    {
        // An empty main hand: the tree's main line and branches light up for 10 seconds (client only:
        // Client/PylonLineOutlines; what it holds shows on its HUD just by looking at it, Client/SpellPylonHud).
        // useWithoutItem also runs when the hand holds something that did nothing, so the hand is checked.
        if (!player.getMainHandItem().isEmpty() || !(level.getBlockEntity(pos) instanceof SpellPylonBlockEntity pylon)) return InteractionResult.PASS;
        if (level.isClientSide()) com.mowmaster.dust.Features.Spells.Client.PylonLineOutlines.show(pylon);
        return InteractionResult.SUCCESS;
    }
}
