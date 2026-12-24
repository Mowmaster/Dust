package com.mowmaster.dust.Features.DustStorage;

import com.mowmaster.dust.Features.DustComposition.CrystalElements;
import com.mowmaster.dust.Features.DustComposition.DustElement;
import com.mowmaster.dust.Features.DustStorage.Pouches.PouchTransfer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

// The Dust Jar (models/block/station/dust_jar.json): 1000 dust of one element, its lid in the element's colour.
// The clicks are in DustJarInteractions; the dust in DustJarBlockEntity. Broken, it drops itself with its dust (the
// loot table copies the dust:dust_jar component from the block entity).
// Glass Dust Tubes join on to it from any side (DustTubeConnectable): it's the storage of their network (DustNetwork).
public class DustJarBlock extends Block implements EntityBlock, DustTubeConnectable
{
    // The jar and its lid knob: 3-13 across, 14 high
    private static final VoxelShape SHAPE = Block.box(3, 0, 3, 13, 14, 13);

    public DustJarBlock(Properties properties)
    {
        super(properties);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context)
    {
        return SHAPE;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state)
    {
        return new DustJarBlockEntity(pos, state);
    }

    // Placed from an item with dust in it: its element is only known now (after the tubes beside it joined on), so they
    // look again and let go if their network is set to another element
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, net.minecraft.world.entity.@org.jspecify.annotations.Nullable LivingEntity placer, ItemStack stack)
    {
        super.setPlacedBy(level, pos, state, placer, stack);
        // A labelled jar's label faces whoever placed it
        if (!level.isClientSide() && placer != null && level.getBlockEntity(pos) instanceof DustJarBlockEntity jar) jar.faceLabel(placer.getDirection().getOpposite());
        if (level instanceof ServerLevel) {
            for (net.minecraft.core.Direction side : net.minecraft.core.Direction.values()) DustTubeBlock.recheck(level, pos.relative(side), side.getOpposite());
        }
    }

    // Tubes reach 3 pixels into it on every side (its glass is 3 in from its sides; from above and below too, so a
    // tube's end at a jar is always the same, and redstone can go on it to pull: DustTubeBlock)
    @Override
    public double attachInset(BlockState state, net.minecraft.core.Direction side)
    {
        return 3;
    }

    // Its element: a tube network set to another won't join on to it
    @Override
    public @org.jspecify.annotations.Nullable DustElement tubeElement(BlockGetter level, BlockPos pos)
    {
        return level.getBlockEntity(pos) instanceof DustJarBlockEntity jar ? jar.element() : null;
    }

    // Element dust pours in; anything else does its own thing (TRY_WITH_EMPTY_HAND: carry on as if the hand were empty)
    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit)
    {
        if (!(level.getBlockEntity(pos) instanceof DustJarBlockEntity jar)) return InteractionResult.TRY_WITH_EMPTY_HAND;
        // A Dust Jar in the hand pours 100 into this one (HeldJarTransfer; sneaking: all it can, DustJarItem lets a sneak reach here)
        if (HeldJarTransfer.isJar(stack)) {
            if (!level.isClientSide()) HeldJarTransfer.pour(player, hand, HeldJarTransfer.of(jar), player.isShiftKeyDown(), pos);
            return InteractionResult.SUCCESS;
        }
        // A dust container (or a belt of them) in the hand stores its dust in the jar (Pouches/PouchTransfer)
        if (PouchTransfer.is(stack)) {
            if (!level.isClientSide()) PouchTransfer.store(player, stack, HeldJarTransfer.of(jar), pos);
            return InteractionResult.SUCCESS;
        }
        // A crystal tool or armor with a spell: it fills up with the dust its spell uses
        if (com.mowmaster.dust.Features.Spells.SpellGear.is(stack)) {
            if (!level.isClientSide()) {
                if (com.mowmaster.dust.Features.Spells.SpellGear.fillFrom(jar, stack) > 0) {
                    level.playSound(null, pos, net.minecraft.sounds.SoundEvents.SAND_BREAK, net.minecraft.sounds.SoundSource.BLOCKS, 0.6F, 1.4F);
                }
                DustJarInteractions.showContents(jar, player);
            }
            return InteractionResult.SUCCESS;
        }
        // Labels on, and off with shears, on the clicked side
        if (stack.is(com.mowmaster.dust.DustRegistries.DustItemRegistry.JAR_LABEL.get())) {
            if (level.isClientSide()) return jar.labels().contains(hit.getDirection()) || !hit.getDirection().getAxis().isHorizontal() || jar.element() == null
                    ? InteractionResult.TRY_WITH_EMPTY_HAND : InteractionResult.SUCCESS;
            return DustJarInteractions.stickLabel(jar, hit.getDirection(), stack, player) ? InteractionResult.SUCCESS : InteractionResult.TRY_WITH_EMPTY_HAND;
        }
        if (stack.getItem() instanceof net.minecraft.world.item.ShearsItem) {
            if (level.isClientSide()) return jar.labels().contains(hit.getDirection()) ? InteractionResult.SUCCESS : InteractionResult.TRY_WITH_EMPTY_HAND;
            return DustJarInteractions.scrapeLabel(jar, hit.getDirection(), stack, player, hand) ? InteractionResult.SUCCESS : InteractionResult.TRY_WITH_EMPTY_HAND;
        }
        if (level.isClientSide()) {
            // The client only guesses (the arm swings); the server pours
            DustElement dust = CrystalElements.ofDust(stack);
            return dust != null && jar.accepts(dust) ? InteractionResult.SUCCESS : InteractionResult.TRY_WITH_EMPTY_HAND;
        }
        return DustJarInteractions.pour(jar, stack, player) ? InteractionResult.SUCCESS : InteractionResult.TRY_WITH_EMPTY_HAND;
    }

    // Empty hand: the player's dust of the jar's element into it (DustJarInteractions.storeFromPlayer). Sneaking (only
    // reaches here with both hands empty): picks the jar up, dust and all; an empty jar with an element clears it first,
    // then is picked up.
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit)
    {
        if (!(level.getBlockEntity(pos) instanceof DustJarBlockEntity jar)) return InteractionResult.PASS;
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (!player.isShiftKeyDown()) {
            DustJarInteractions.storeFromPlayer(jar, player);
        } else if (!jar.clearElement()) {
            // clearElement only clears an empty jar with an element; anything else is picked up
            jar.pickUp((ServerLevel) level, pos, state, player);
        }
        return InteractionResult.SUCCESS;
    }

    // A jar placed or taken away: the tube networks round it have to be found again
    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston)
    {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!oldState.is(this)) DustNetwork.changed(level);
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston)
    {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        DustNetwork.changed(level);
    }

    // Comparators read how full it is (0-15)
    @Override
    protected boolean hasAnalogOutputSignal(BlockState state)
    {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos, net.minecraft.core.Direction direction)
    {
        if (!(level.getBlockEntity(pos) instanceof DustJarBlockEntity jar) || jar.amount() <= 0) return 0;
        return 1 + (int) (jar.amount() * 14L / jar.capacity());
    }
}
