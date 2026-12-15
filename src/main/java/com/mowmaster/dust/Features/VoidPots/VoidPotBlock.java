package com.mowmaster.dust.Features.VoidPots;

import com.mowmaster.dust.Features.Spells.voidrift.VoidCapture;
import com.mowmaster.dust.Features.Spells.voidrift.VoidStorage;
import com.mowmaster.dust.DustRegistries.DustBlockEntityRegistry;
import com.mowmaster.mowlib.storage.StorageInteractions;
import com.mowmaster.mowlib.transport.TransportType;
import com.mowmaster.mowlib.transport.TransportTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.transfer.resource.Resource;
import org.jspecify.annotations.Nullable;

// The Void Pot and the Abyssal Pot (from 1.12 Dust's void pot, models/block/void_pot.json). Both reach the void
// (VoidStorage) for every MowLib transport type, from every side (VoidPotBlockEntity, VoidHandler):
//   Void Pot     hoppers, pipes and machines put anything in (items, fluids, energy, experience, other mods' types)
//                and it's voided. It draws experience and dust orbs within 8 blocks to it (VoidAttraction). Whatever
//                falls in is voided too: items, experience orbs and dust orbs straight away; a creature
//                standing in it takes void damage, and if that kills it, its drops and experience go to the void
//                (VoidCapture), as in a void rift. Players in creative or spectator are left alone.
//   Abyssal Pot  takes nothing in; automation pulls out of it the first (oldest) thing of each type the void holds.
// Right-click the Void Pot with something: a container is emptied into the void (the item stays in your hand); any
// other item goes in, the whole stack.
public class VoidPotBlock extends Block implements EntityBlock
{
    // The pot, rim and all (its outline)
    private static final VoxelShape SHAPE = Shapes.or(
            Block.box(2, 0, 2, 14, 12, 14),
            Block.box(4, 12, 4, 12, 16, 12));
    // What things stand on: the body and its neck, 2 pixels below the rim, so what lands on it sinks into the mouth
    private static final VoxelShape COLLISION = Shapes.or(
            Block.box(2, 0, 2, 14, 12, 14),
            Block.box(5, 12, 5, 11, 14, 11));
    // What counts as being in it: the space above the body, down into the mouth
    private static final VoxelShape INSIDE = Block.box(3, 12, 3, 13, 16, 13);
    private static final float TOUCH_DAMAGE = 2.0F;

    private final boolean abyssal;

    public VoidPotBlock(boolean abyssal, Properties properties)
    {
        super(properties);
        this.abyssal = abyssal;
    }

    public boolean abyssal()
    {
        return abyssal;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state)
    {
        return new VoidPotBlockEntity(pos, state);
    }

    // The Void Pot draws experience and dust orbs within VoidAttraction.RANGE to it, and takes them (the server, every
    // other tick). The Abyssal Pot doesn't tick.
    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type)
    {
        if (abyssal || level.isClientSide() || type != DustBlockEntityRegistry.VOID_POT.get()) return null;
        return (BlockEntityTicker<T>) (BlockEntityTicker<VoidPotBlockEntity>) (tickLevel, pos, tickState, pot) -> {
            if (tickLevel instanceof ServerLevel server && (server.getGameTime() + pos.asLong()) % 2 == 0) {
                VoidAttraction.pull(server, Vec3.atBottomCenterOf(pos).add(0, 0.9, 0));
            }
        };
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context)
    {
        return SHAPE;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context)
    {
        return COLLISION;
    }

    @Override
    protected VoxelShape getEntityInsideCollisionShape(BlockState state, BlockGetter level, BlockPos pos, Entity entity)
    {
        return INSIDE;
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier effects, boolean intersects)
    {
        if (abyssal || !(level instanceof ServerLevel server) || !entity.isAlive()) return;
        VoidStorage storage = VoidStorage.get(server.getServer());
        if (entity instanceof ItemEntity item) {
            storage.add(item.getItem());
            item.discard();
        } else if (VoidAttraction.isOrb(entity)) {
            // Experience orbs (all of a merged one) and dust orbs
            VoidAttraction.take(storage, entity);
        } else if (entity instanceof LivingEntity living) {
            if (living instanceof Player player && (player.isCreative() || player.isSpectator())) return;
            if (living.tickCount % 10 != 0) return;
            // Marked first, so if this hit kills it its drops are caught
            VoidCapture.mark(living);
            living.hurtServer(server, server.damageSources().fellOutOfWorld(), TOUCH_DAMAGE);
        } else {
            return;
        }
        server.sendParticles(ParticleTypes.WITCH, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 4, 0.2, 0.1, 0.2, 0.01);
        server.playSound(null, pos, SoundEvents.ENDERMAN_TELEPORT, SoundSource.BLOCKS, 0.2F, 1.8F);
    }

    // Right-click with something (the Void Pot only): a container (a shulker box, a bucket, a battery... anything holding
    // one of MowLib's transport types) is emptied into the void and stays in the hand; anything else goes into the void,
    // the whole stack (a creative player keeps theirs)
    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit)
    {
        if (abyssal || stack.isEmpty()) return InteractionResult.TRY_WITH_EMPTY_HAND;
        if (!(level instanceof ServerLevel server) || !(level.getBlockEntity(pos) instanceof VoidPotBlockEntity pot)) return InteractionResult.SUCCESS;
        int emptied = 0;
        for (TransportType<?> type : TransportTypes.REGISTRY) emptied += emptyHeld(player, hand, type, pot);
        if (emptied <= 0) {
            VoidStorage.get(server.getServer()).add(stack.copy());
            if (!player.hasInfiniteMaterials()) player.setItemInHand(hand, ItemStack.EMPTY);
        }
        server.sendParticles(ParticleTypes.WITCH, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 6, 0.2, 0.1, 0.2, 0.01);
        server.playSound(null, pos, SoundEvents.ENDERMAN_TELEPORT, SoundSource.BLOCKS, 0.3F, 1.8F);
        return InteractionResult.SUCCESS;
    }

    // Everything of this type the held item holds, into the void; how much went
    private static <R extends Resource> int emptyHeld(Player player, InteractionHand hand, TransportType<R> type, VoidPotBlockEntity pot)
    {
        return StorageInteractions.fillFromHeld(player, hand, type, pot.handler(type), Integer.MAX_VALUE);
    }
}
