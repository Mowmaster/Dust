package com.mowmaster.dust.Features.Spells.effects;

import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.Features.Spells.api.SpellCast;
import com.mowmaster.dust.Features.Spells.entities.RisingBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

// Time Warp on a block (TimeWarp has the rest): for the spell's duration the block is noted where it stands; when the
// time is up it goes back there, however it left:
//   carried off    by Telekinesis (TelekinesisCubeEntity) or Inversion (RisingBlockEntity): the carrier goes, and the
//                  block is back where it was (a rising block's contents with it)
//   set down       where its carrier put it: taken away from there (its contents, as they are now, go with it) and put
//                  back where it was
//   broken         it dropped nothing (so it can't be had twice) and it's back, fresh (its contents had spilled out)
//   still there    left as it is
// Whatever stands in its old place by then is broken (dropping as normal) to make room. A block still being carried
// whose old place isn't loaded waits until it is.
// Kept in memory only: a warp running when the server stops is forgotten (the block stays where it got to).
@EventBusSubscriber(modid = DustReferences.MODID)
public final class TimeWarpBlocks
{
    private static final class Warp
    {
        final ResourceKey<Level> dimension;
        final BlockPos origin;
        final BlockState state;
        final long until;
        @Nullable UUID carrier;
        @Nullable BlockPos placed;

        Warp(ResourceKey<Level> dimension, BlockPos origin, BlockState state, long until)
        {
            this.dimension = dimension;
            this.origin = origin;
            this.state = state;
            this.until = until;
        }
    }

    private static final List<Warp> WARPS = new ArrayList<>();

    private TimeWarpBlocks() {}

    public static void block(SpellCast cast, BlockPos pos, Direction face)
    {
        ServerLevel level = cast.level();
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || !state.getFluidState().isEmpty() || state.getDestroySpeed(level, pos) < 0 || at(level, pos) != null) return;
        WARPS.add(new Warp(level.dimension(), pos.immutable(), state, level.getGameTime() + cast.stats().duration()));
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 20, 0.4, 0.4, 0.4, 0.05);
        level.playSound(null, pos, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 0.5F, 1.8F);
    }

    // The warp of the block standing at pos, if any (where it was, or where it was set down)
    private static @Nullable Warp at(Level level, BlockPos pos)
    {
        for (Warp warp : WARPS) {
            if (warp.dimension != level.dimension()) continue;
            if ((warp.carrier == null && warp.placed == null && warp.origin.equals(pos)) || pos.equals(warp.placed)) return warp;
        }
        return null;
    }

    // ---- hooks: the things that carry blocks off call these ----

    // A block was taken from pos by this carrier
    public static void carried(Level level, BlockPos pos, Entity carrier)
    {
        Warp warp = at(level, pos);
        if (warp == null) return;
        warp.carrier = carrier.getUUID();
        warp.placed = null;
    }

    // This carrier set its block down at pos
    public static void placed(Level level, Entity carrier, BlockPos pos)
    {
        for (Warp warp : WARPS) {
            if (warp.dimension == level.dimension() && carrier.getUUID().equals(warp.carrier)) {
                warp.carrier = null;
                warp.placed = pos.immutable();
                return;
            }
        }
    }

    // This carrier couldn't set its block down anywhere: true if the block is warped (then it doesn't drop as an item:
    // it goes back where it was when the time is up)
    public static boolean lost(Level level, Entity carrier)
    {
        for (Warp warp : WARPS) {
            if (warp.dimension == level.dimension() && carrier.getUUID().equals(warp.carrier)) {
                warp.carrier = null;
                return true;
            }
        }
        return false;
    }

    // A warped block broken (where it was or where it was set down) drops nothing: it's coming back
    @SubscribeEvent
    public static void onDrops(BlockDropsEvent event)
    {
        Warp warp = at(event.getLevel(), event.getPos());
        if (warp == null) return;
        event.getDrops().clear();
        event.setDroppedExperience(0);
        if (event.getPos().equals(warp.placed)) warp.placed = null;
    }

    // ---- going back ----

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event)
    {
        if (WARPS.isEmpty() || !(event.getLevel() instanceof ServerLevel level)) return;
        long now = level.getGameTime();
        Iterator<Warp> it = WARPS.iterator();
        List<Warp> done = new ArrayList<>();
        while (it.hasNext()) {
            Warp warp = it.next();
            if (warp.dimension != level.dimension() || now < warp.until || !level.isLoaded(warp.origin)) continue;
            it.remove();
            done.add(warp);
        }
        for (Warp warp : done) restore(level, warp);
    }

    private static void restore(ServerLevel level, Warp warp)
    {
        CompoundTag data = null;
        // Still being carried: the carrier goes (a rising block's contents come home with it)
        if (warp.carrier != null && level.getEntity(warp.carrier) instanceof Entity carrier) {
            if (carrier instanceof RisingBlockEntity rising) data = rising.blockData();
            carrier.discard();
        }
        // Set down somewhere: taken away from there, contents and all
        if (warp.placed != null && level.isLoaded(warp.placed) && level.getBlockState(warp.placed).is(warp.state.getBlock())) {
            BlockEntity there = level.getBlockEntity(warp.placed);
            if (there != null) {
                data = there.saveCustomOnly(level.registryAccess());
                // Taken away first, so it doesn't spill its contents as the block goes
                level.removeBlockEntity(warp.placed);
            }
            level.setBlock(warp.placed, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
        }
        BlockState now = level.getBlockState(warp.origin);
        if (now.equals(warp.state)) return;
        if (!now.isAir() && !now.canBeReplaced()) level.destroyBlock(warp.origin, true);
        level.setBlock(warp.origin, warp.state, Block.UPDATE_ALL);
        if (data != null && level.getBlockEntity(warp.origin) instanceof BlockEntity blockEntity) {
            blockEntity.loadCustomOnly(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), data));
            blockEntity.setChanged();
            level.sendBlockUpdated(warp.origin, warp.state, warp.state, Block.UPDATE_ALL);
        }
        BlockPos pos = warp.origin;
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 25, 0.4, 0.4, 0.4, 0.08);
        level.playSound(null, pos, SoundEvents.ENDERMAN_TELEPORT, SoundSource.BLOCKS, 0.6F, 0.7F);
    }
}
