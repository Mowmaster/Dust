package com.mowmaster.dust.Features.Facades;

import com.mowmaster.dust.DustDataGen.DustTags;
import com.mowmaster.dust.DustRegistries.DustBlockRegistry;
import com.mowmaster.dust.DustRegistries.DustComponentDataRegistry;
import com.mowmaster.dust.Features.DustStorage.DustNetwork;
import com.mowmaster.dust.Features.DustStorage.DustTubeBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

// The Facade: hides a Glass Dust Tube inside a block that looks like any other, so pipes can run through a wall that still
// looks like a wall. It takes the look of a block (its shape, sound, colour on maps, and all: FacadeBlockEntity.look; drawn
// by Client/FacadeModel), and the tube inside goes on working (FacadeBlockEntity.tube): it joins the tubes and machines
// round it, pulls, and is walked by the networks, just as it did (DustTubeBlock.seen).
//   a facade on a tube                      covers it
//   a facade anywhere else                  goes down as a block of its own; a tube on it goes inside
//   any block on a facade with no look      it takes that block's look (the block isn't used up)
//   sneak + right-click, empty hand         takes the look off again
//   breaking it                             takes the facade off; the tube inside stays where it is
// The item can take a look before it's put down, for covering a long run (FacadeItem).
// SOLID: its look is a full block nothing shows behind, so it blocks light and hides its neighbours' faces as that would
// (it has to be in the block state: light and faces don't ask block entities).
public class FacadeBlock extends Block implements EntityBlock
{
    public static final BooleanProperty SOLID = BooleanProperty.create("solid");

    public FacadeBlock(Properties properties)
    {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(SOLID, true));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder)
    {
        builder.add(SOLID);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state)
    {
        return new FacadeBlockEntity(pos, state);
    }

    private static @Nullable FacadeBlockEntity facade(BlockGetter level, BlockPos pos)
    {
        return level.getBlockEntity(pos) instanceof FacadeBlockEntity facade ? facade : null;
    }

    // What the facade at pos looks like, or null (none given yet, or no facade)
    public static @Nullable BlockState lookAt(BlockGetter level, BlockPos pos)
    {
        FacadeBlockEntity facade = facade(level, pos);
        return facade == null ? null : facade.look();
    }

    // ---- looks ----

    // Whether a facade can look like this: anything drawn as a block, but for what's tagged #dust:not_for_facades (chests,
    // beds, signs...: they're drawn by their block entities, which a facade has none of)
    public static boolean canLookLike(BlockState state)
    {
        return !state.isAir() && state.getRenderShape() == RenderShape.MODEL && !(state.getBlock() instanceof FacadeBlock)
                && !state.is(DustTags.Blocks.NOT_FOR_FACADES);
    }

    // The block state as a look: without the water in it
    public static BlockState asLook(BlockState state)
    {
        return state.hasProperty(BlockStateProperties.WATERLOGGED) ? state.setValue(BlockStateProperties.WATERLOGGED, false) : state;
    }

    // Whether nothing shows behind this look (a facade with none is a plain panelled block)
    public static boolean hides(@Nullable BlockState look)
    {
        return look == null || look.isSolidRender();
    }

    // Covers the tube at pos: it goes on inside the facade, which looks like look (null: nothing yet)
    public static void cover(ServerLevel level, BlockPos pos, @Nullable BlockState look)
    {
        BlockState tube = level.getBlockState(pos);
        // Without telling the blocks round it: nothing about the tube changes for them (and the tube, as it goes, doesn't
        // drop its redstone: affectNeighborsAfterRemoval is only called when they're told)
        level.setBlock(pos, DustBlockRegistry.FACADE.get().defaultBlockState().setValue(SOLID, hides(look)), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        FacadeBlockEntity facade = facade(level, pos);
        if (facade == null) return;
        facade.setTube(tube);
        facade.setLook(look);
        facade.fitIn();
    }

    // ---- its look, for everything that asks ----

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context)
    {
        BlockState look = lookAt(level, pos);
        if (look == null) return Shapes.block();
        VoxelShape shape = look.getShape(level, pos, context);
        return shape.isEmpty() ? Shapes.block() : shape;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context)
    {
        BlockState look = lookAt(level, pos);
        return look == null ? Shapes.block() : look.getCollisionShape(level, pos, context);
    }

    @Override
    protected VoxelShape getVisualShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context)
    {
        BlockState look = lookAt(level, pos);
        return look == null ? Shapes.block() : look.getVisualShape(level, pos, context);
    }

    @Override
    protected VoxelShape getOcclusionShape(BlockState state)
    {
        return state.getValue(SOLID) ? Shapes.block() : Shapes.empty();
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state)
    {
        return !state.getValue(SOLID);
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos)
    {
        BlockState look = lookAt(level, pos);
        return look == null ? super.getShadeBrightness(state, level, pos) : look.getShadeBrightness(level, pos);
    }

    @Override
    public SoundType getSoundType(BlockState state, LevelReader level, BlockPos pos, @Nullable Entity entity)
    {
        BlockState look = lookAt(level, pos);
        return look == null ? super.getSoundType(state, level, pos, entity) : look.getSoundType(level, pos, entity);
    }

    @Override
    public MapColor getMapColor(BlockState state, BlockGetter level, BlockPos pos, MapColor defaultColor)
    {
        BlockState look = lookAt(level, pos);
        return look == null ? defaultColor : look.getMapColor(level, pos);
    }

    // For connected textures (other mods'): they join on to it as they would to the block it looks like
    @Override
    public BlockState getAppearance(BlockState state, net.minecraft.world.level.BlockAndLightGetter level, BlockPos pos, Direction side,
                                    @Nullable BlockState queryState, @Nullable BlockPos queryPos)
    {
        // On the client this may be asked while chunks are being drawn on other threads: model data is what's safe to read
        BlockState look = level.getModelData(pos).get(FacadeBlockEntity.LOOK);
        if (look == null && level instanceof ServerLevel) look = lookAt(level, pos);
        return look == null ? state : look;
    }

    // A block that hides its face against more of itself (glass) hides it against a facade that looks like it, too
    @Override
    public boolean hidesNeighborFace(BlockGetter level, BlockPos pos, BlockState state, BlockState neighborState, Direction dir)
    {
        BlockState look = level.getModelData(pos).get(FacadeBlockEntity.LOOK);
        return look != null && !state.getValue(SOLID) && neighborState.skipRendering(look, dir.getOpposite());
    }

    // ---- clicks ----

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit)
    {
        FacadeBlockEntity facade = facade(level, pos);
        if (facade == null || !(stack.getItem() instanceof BlockItem item) || item.getBlock() instanceof FacadeBlock) return InteractionResult.TRY_WITH_EMPTY_HAND;
        // A tube goes inside
        if (item.getBlock() instanceof DustTubeBlock tubes) {
            if (facade.tube() != null) return InteractionResult.TRY_WITH_EMPTY_HAND;
            if (level.isClientSide()) return InteractionResult.SUCCESS;
            facade.setTube(tubes.joined(level, pos, hit.getDirection()));
            level.playSound(null, pos, SoundType.GLASS.getPlaceSound(), SoundSource.BLOCKS, 0.8F, 1.0F);
            stack.consume(1, player);
            return InteractionResult.SUCCESS;
        }
        // Any other block: its look, if it has none yet (one with a look is built against as usual)
        if (facade.look() != null) return InteractionResult.TRY_WITH_EMPTY_HAND;
        BlockState look = placed(item, stack, level, pos, player, hand, hit);
        if (!canLookLike(look)) {
            if (!level.isClientSide()) player.sendOverlayMessage(Component.translatable("dust.facade.cannot"));
            return InteractionResult.FAIL;
        }
        if (!level.isClientSide()) {
            facade.setLook(asLook(look));
            facade.fitIn();
            SoundType sound = look.getSoundType(level, pos, player);
            level.playSound(null, pos, sound.getPlaceSound(), SoundSource.BLOCKS, (sound.getVolume() + 1) / 2, sound.getPitch() * 0.8F);
        }
        return InteractionResult.SUCCESS;
    }

    // The block as it would stand here if it had been placed (turned toward the player and so on)
    private static BlockState placed(BlockItem item, ItemStack stack, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit)
    {
        // Like any placing, but in the facade's own space rather than beside it
        BlockPlaceContext here = new BlockPlaceContext(player, hand, stack, hit)
        {
            @Override
            public BlockPos getClickedPos()
            {
                return pos;
            }
        };
        BlockState state = item.getBlock().getStateForPlacement(here);
        return state == null ? item.getBlock().defaultBlockState() : state;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit)
    {
        FacadeBlockEntity facade = facade(level, pos);
        if (facade == null || facade.look() == null || !player.isShiftKeyDown() || !player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        if (!level.isClientSide()) {
            level.playSound(null, pos, state.getSoundType(level, pos, player).getHitSound(), SoundSource.BLOCKS, 0.8F, 0.8F);
            facade.setLook(null);
        }
        return InteractionResult.SUCCESS;
    }

    // ---- coming and going ----

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context)
    {
        return defaultBlockState().setValue(SOLID, hides(context.getItemInHand().get(DustComponentDataRegistry.FACADE_LOOK.get())));
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack)
    {
        super.setPlacedBy(level, pos, state, placer, stack);
        FacadeBlockEntity facade = facade(level, pos);
        if (!level.isClientSide() && facade != null) facade.fitIn();
    }

    // Something next to it changed: the tube inside joins on or lets go, and the look fits in with it (a fence's rails, a
    // stair's corner)
    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction,
                                     BlockPos neighborPos, BlockState neighborState, RandomSource random)
    {
        FacadeBlockEntity facade = level instanceof ServerLevel ? facade(level, pos) : null;
        if (facade != null) facade.neighborChanged(level, ticks, direction, neighborPos, neighborState, random);
        return state;
    }

    // The tube inside pulling (redstone on one of its ends)
    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random)
    {
        FacadeBlockEntity facade = facade(level, pos);
        if (facade != null && facade.tube() != null && DustTubeBlock.pullOnce(level, pos, facade.tube())) level.scheduleTick(pos, this, DustTubeBlock.PULL_TICKS);
    }

    // Broken by a player: only the facade comes off, and the tube inside is a block of its own again
    @Override
    public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player, ItemStack toolStack, boolean willHarvest, FluidState fluid)
    {
        FacadeBlockEntity facade = facade(level, pos);
        BlockState tube = facade == null ? null : facade.takeTube();
        if (tube == null) return super.onDestroyedByPlayer(state, level, pos, player, toolStack, willHarvest, fluid);
        boolean changed = level.setBlock(pos, tube, level.isClientSide() ? Block.UPDATE_ALL_IMMEDIATE : Block.UPDATE_ALL);
        if (DustTubeBlock.pulls(tube)) level.scheduleTick(pos, tube.getBlock(), DustTubeBlock.PULL_TICKS);
        return changed;
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston)
    {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        DustNetwork.changed(level);
    }

    // Picked with the middle mouse button (with its look, when Ctrl is held)
    @Override
    protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData)
    {
        ItemStack stack = new ItemStack(this);
        BlockState look = lookAt(level, pos);
        if (includeData && look != null) stack.set(DustComponentDataRegistry.FACADE_LOOK.get(), look);
        return stack;
    }
}
