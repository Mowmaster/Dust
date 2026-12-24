package com.mowmaster.dust.Features.Crafting;

import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.Features.DustComposition.CrystalElements;
import com.mowmaster.dust.Features.DustComposition.DustElement;
import com.mowmaster.dust.Features.DustStorage.DustJarInteractions;
import com.mowmaster.dust.Features.DustStorage.DustNetwork;
import com.mowmaster.dust.Features.DustStorage.DustTubeConnectable;
import com.mowmaster.dust.Features.DustStorage.Pouches.PouchTransfer;
import com.mowmaster.dust.Features.Machines.StationBlock;
import com.mowmaster.mowlib.slots.ModelSlotInteractions;
import com.mowmaster.mowlib.slots.ModelSlot;
import com.mowmaster.mowlib.tint.IColorableBlock;
import com.mowmaster.mowlib.util.CBPixelBox;
import com.mowmaster.mowlib.util.LeftClickCooldown;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

// The Element Crafter (ElementCrafterBlockEntity has the rules):
//   right-click a grid cell with an item          puts one in (sneak: the whole stack) (ModelSlotInteractions)
//   right-click a jar with element dust           fills it (only its element, once it has one)
//   right-click a jar with an empty hand          pours your dust store of its element into it (as much as fits, from
//                                                 unlabelled containers first, as into a Dust Jar; an unset jar takes the
//                                                 first element you carry that no other jar is set to) and says what's
//                                                 in it; sneaking, clears an empty jar's element
//   left-click a jar with dust in it              takes 1 dust into your dust store (sneak: 10), as from a Dust Jar
//   with a Dust Jar in the hand, on a jar         left-click takes 1000 into the held jar (sneak: all it can);
//                                                 right-click pours 100 from it (sneak: all it can) (HeldJarTransfer)
//   with a dust container in the hand, on a jar   left-click takes 10 into it (sneak: 100); right-click stores all it has
//                                                 of the jar's element (Pouches/PouchTransfer)
//   left-click a filled grid cell                 takes from it (ModelSlotInteractions)
//   left-click anywhere else, with a result       crafts it (sneak: a stack); with no result, it's mined as normal
//   right-click with a dye (not on a grid cell)   dyes it (MowLib's IColorableBlock): the slabs and posts together
// Glass Dust Tubes join on at the sides and bottom (DustTubeConnectable). The crafter doesn't draw dust: it's pushed in,
// as into a Dust Jar (a tube pulling from a jar, the apparatus, a Dust Grinder or Collector: ElementCrafterBlockEntity is
// an IDustHolder), each element into the jar set to it, else into an unset jar.
// Tint indices (the model): 0 the slabs and 1 the posts (one dye colour for both), 2-5 the jar lids (their element's
// colour). The block entity answers all six (ElementCrafterBlockEntity.getTint); MowLib registers the tint sources.
@EventBusSubscriber(modid = DustReferences.MODID)
public class ElementCrafterBlock extends StationBlock implements IColorableBlock, DustTubeConnectable
{
    // One dyeable region: the slabs and posts (tint indices 0 and 1)
    public static final int DYE_REGIONS = 1;
    // The lids' tint indices come after the slabs' and posts'
    public static final int FIRST_LID = 2;

    // The slab-shaped table with its middle columns, and the jars round it
    private static final VoxelShape SHAPE = Shapes.or(
            Block.box(0, 12, 0, 16, 16, 16),
            Block.box(4, 0, 4, 12, 12, 12),
            Block.box(6, 4, 0, 10, 11, 4), Block.box(12, 4, 6, 16, 11, 10),
            Block.box(6, 4, 12, 10, 11, 16), Block.box(0, 4, 6, 4, 11, 10));

    public ElementCrafterBlock(Properties properties)
    {
        super(properties, SHAPE);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state)
    {
        return new ElementCrafterBlockEntity(pos, state);
    }

    // ---- Glass Dust Tubes (DustTubeConnectable) ----

    // Not on top: that's the grid
    @Override
    public boolean connectsDustTube(BlockState state, Direction side)
    {
        return side != Direction.UP;
    }

    // Placed or taken away: the tube networks round it have to be found again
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

    // ---- dyeing (IColorableBlock) ----

    // One tint source per model tint index: MowLib registers this many for the block (MowLibClient), each reading the
    // block entity's getTint. Only region 0 is dyed (IColorableBlock's getTintRegion is 0 wherever you click).
    @Override
    public int getTintRegionCount()
    {
        return FIRST_LID + ElementCrafterLayout.JARS;
    }

    // It has its own block entity (the grid and jars), not MowLib's plain tint block entity
    @Override
    public boolean usesTintBlockEntity()
    {
        return false;
    }

    // The jar under the click, or -1
    public static int jarAt(Level level, BlockPos pos, BlockHitResult hit)
    {
        for (int jar = 0; jar < ElementCrafterLayout.JARS; jar++) {
            if (ModelSlotInteractions.inArea(level, pos, hit, ElementCrafterLayout.jar(jar))) return jar;
        }
        return -1;
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit)
    {
        if (!(level.getBlockEntity(pos) instanceof ElementCrafterBlockEntity crafter)) return InteractionResult.PASS;
        // A Dust Jar in the hand on a jar pours 100 into it (HeldJarTransfer; sneaking: all it can, DustJarItem lets a sneak reach here)
        int heldJarTarget = jarAt(level, pos, hit);
        if (heldJarTarget >= 0 && com.mowmaster.dust.Features.DustStorage.HeldJarTransfer.isJar(stack)) {
            if (!level.isClientSide()) com.mowmaster.dust.Features.DustStorage.HeldJarTransfer.pour(player, hand,
                    com.mowmaster.dust.Features.DustStorage.HeldJarTransfer.of(crafter, heldJarTarget), player.isShiftKeyDown(), pos);
            return InteractionResult.SUCCESS;
        }
        // A dust container in the hand stores its dust in the jar (PouchTransfer)
        if (heldJarTarget >= 0 && PouchTransfer.is(stack)) {
            if (!level.isClientSide()) PouchTransfer.store(player, stack, com.mowmaster.dust.Features.DustStorage.HeldJarTransfer.of(crafter, heldJarTarget), pos);
            return InteractionResult.SUCCESS;
        }
        // Dust on a jar that won't take it (another element's, or full): say why rather than doing nothing
        int jar = jarAt(level, pos, hit);
        DustElement dust = CrystalElements.ofDust(stack);
        if (jar >= 0 && dust != null && !crafter.canFill(jar, stack)) {
            if (!level.isClientSide()) {
                DustElement element = crafter.jarElement(jar);
                player.sendOverlayMessage(element != null && element != dust
                        ? Component.translatable("dust.element_crafter.jar_other", com.mowmaster.dust.Features.DustComposition.ElementNames.forViewer(element, player))
                        : Component.translatable("dust.element_crafter.jar_full"));
            }
            return InteractionResult.FAIL;
        }
        // Into the clicked grid cell or jar if it takes it (a dye on a grid cell is an ingredient); otherwise a dye
        // dyes the crafter
        InteractionResult result = ModelSlotInteractions.rightClick(stack, level, pos, player, hit);
        if (result != InteractionResult.TRY_WITH_EMPTY_HAND) return result;
        return tryDyeBlock(stack, state, level, pos, player, hit);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit)
    {
        if (!(level.getBlockEntity(pos) instanceof ElementCrafterBlockEntity crafter)) return InteractionResult.PASS;
        int jar = jarAt(level, pos, hit);
        if (jar < 0) return InteractionResult.PASS;
        if (!level.isClientSide()) {
            DustElement element = crafter.jarElement(jar);
            if (player.isShiftKeyDown()) {
                if (crafter.clearJar(jar)) {
                    level.playSound(null, pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 0.8F, 1.0F);
                    player.sendOverlayMessage(Component.translatable("dust.element_crafter.jar_cleared"));
                }
                else if (element != null) player.sendOverlayMessage(Component.translatable("dust.element_crafter.jar_not_empty"));
            }
            else {
                // Your dust store into the jar first, then what's in it
                if (crafter.pourFromStore(jar, player) > 0) level.playSound(null, pos, SoundEvents.SAND_PLACE, SoundSource.BLOCKS, 0.6F, 1.4F);
                element = crafter.jarElement(jar);
                if (element == null) player.sendOverlayMessage(Component.translatable("dust.element_crafter.jar_unset"));
                else player.sendOverlayMessage(Component.translatable("dust.element_crafter.jar_contents",
                        crafter.jarAmount(jar), ElementCrafterLayout.JAR_CAPACITY, com.mowmaster.dust.Features.DustComposition.ElementNames.forViewer(element, player)));
            }
        }
        return InteractionResult.SUCCESS;
    }

    // Sneak + right-click with an item on a grid cell: the cell still gets the click (sneaking with an item in hand
    // normally skips the block), so the whole stack goes in (ElementCrafterBlockEntity's cells). Both sides.
    @SubscribeEvent
    public static void onRightClick(PlayerInteractEvent.RightClickBlock event)
    {
        Player player = event.getEntity();
        if (!player.isSecondaryUseActive() || event.getItemStack().isEmpty()) return;
        Level level = event.getLevel();
        if (!(level.getBlockEntity(event.getPos()) instanceof ElementCrafterBlockEntity)) return;
        ModelSlot slot = ModelSlotInteractions.slotAt(level, event.getPos(), CBPixelBox.pixelInside(event.getHitVec()));
        if (slot != null && slot.accepts().test(event.getItemStack())) event.setUseBlock(net.minecraft.util.TriState.TRUE);
    }

    // Left-click a jar with dust: takes it into the player's dust store, as from a Dust Jar. Otherwise left-click crafts.
    // ModelSlotInteractions handles a click on a filled grid cell (taking from it), so that's left
    // alone here; anywhere else, while there's a result to craft, the click is cancelled (no mining) on both sides and
    // the server crafts. The client knows there's a result from the synced ghost.
    @SubscribeEvent
    public static void onLeftClick(PlayerInteractEvent.LeftClickBlock event)
    {
        if (event.getAction() != PlayerInteractEvent.LeftClickBlock.Action.START) return;
        Player player = event.getEntity();
        Level level = player.level();
        BlockPos pos = event.getPos();
        if (!(level.getBlockEntity(pos) instanceof ElementCrafterBlockEntity crafter)) return;
        HitResult hit = player.pick(player.blockInteractionRange(), 1.0F, false);
        if (!(hit instanceof BlockHitResult blockHit) || !blockHit.getBlockPos().equals(pos)) return;
        // A jar with dust in it: as a Dust Jar, into the player's dust store
        int jar = jarAt(level, pos, blockHit);
        if (jar >= 0 && crafter.jarAmount(jar) > 0) {
            event.setCanceled(true);
            if (!level.isClientSide() && LeftClickCooldown.ready(player, level)) {
                // A Dust Jar in the hand: into it (HeldJarTransfer: 1000, sneaking all it can)
                if (com.mowmaster.dust.Features.DustStorage.HeldJarTransfer.isJar(player.getMainHandItem())) {
                    com.mowmaster.dust.Features.DustStorage.HeldJarTransfer.take(player, InteractionHand.MAIN_HAND,
                            com.mowmaster.dust.Features.DustStorage.HeldJarTransfer.of(crafter, jar), player.isShiftKeyDown(), pos);
                }
                // A dust container in the hand: into it (PouchTransfer: 10, sneaking 100)
                else if (PouchTransfer.is(player.getMainHandItem())) {
                    PouchTransfer.take(player, player.getMainHandItem(), com.mowmaster.dust.Features.DustStorage.HeldJarTransfer.of(crafter, jar),
                            player.isShiftKeyDown(), pos);
                }
                else crafter.takeIntoStore(jar, player, player.isShiftKeyDown() ? DustJarInteractions.SNEAK_TAKE : DustJarInteractions.TAKE);
            }
            return;
        }
        if (!crafter.hasResult()) return;
        ModelSlot slot = ModelSlotInteractions.slotAt(level, pos, CBPixelBox.pixelInside(blockHit));
        if (slot != null && !slot.contents().get().isEmpty()) return;

        event.setCanceled(true);
        if (level instanceof ServerLevel serverLevel && LeftClickCooldown.ready(player, level)) {
            crafter.craft(serverLevel, player, player.isShiftKeyDown());
        }
    }
}
