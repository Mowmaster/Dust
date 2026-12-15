package com.mowmaster.dust.Features.VoidPots;

import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.DustRegistries.DustBlockEntityRegistry;
import com.mowmaster.mowlib.transport.TransportType;
import com.mowmaster.mowlib.transport.TransportTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.resource.Resource;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

// The Void Pot's and the Abyssal Pot's block entity: nothing of its own, only a way into the void for every MowLib
// transport type (items, fluids, energy, experience, and any other mod's), from every side (VoidHandler). The Void
// Pot's take anything in; the Abyssal Pot's give out the first thing of their type the void holds.
@EventBusSubscriber(modid = DustReferences.MODID)
public class VoidPotBlockEntity extends BlockEntity
{
    private final Map<TransportType<?>, VoidHandler<?>> handlers = new HashMap<>();

    public VoidPotBlockEntity(BlockPos pos, BlockState state)
    {
        super(DustBlockEntityRegistry.VOID_POT.get(), pos, state);
    }

    public boolean withdraws()
    {
        return getBlockState().getBlock() instanceof VoidPotBlock pot && pot.abyssal();
    }

    private @Nullable MinecraftServer server()
    {
        return level == null || level.isClientSide() ? null : level.getServer();
    }

    // This type's handler (made the first time it's asked for)
    @SuppressWarnings("unchecked")
    public <R extends Resource> ResourceHandler<R> handler(TransportType<R> type)
    {
        return (ResourceHandler<R>) handlers.computeIfAbsent(type, t -> new VoidHandler<>(type, withdraws(), this::server));
    }

    // Every transport type's capability (items, fluids, energy, mowlib:experience_handler, other mods' types), on every
    // side
    @SubscribeEvent
    public static void registerCapabilities(RegisterCapabilitiesEvent event)
    {
        for (TransportType<?> type : TransportTypes.REGISTRY) register(event, type, DustBlockEntityRegistry.VOID_POT.get());
    }

    private static <R extends Resource> void register(RegisterCapabilitiesEvent event, TransportType<R> type, BlockEntityType<VoidPotBlockEntity> blockEntityType)
    {
        type.registerBlockCapability(event, blockEntityType, (pot, side) -> pot.handler(type));
    }
}
