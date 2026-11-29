package com.mowmaster.dust.Features.Lamps;

import com.mowmaster.dust.DustReferences;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;

import java.util.HashMap;
import java.util.Map;

// Lamps of Luminance burning Radiance (LuminanceLampBlockEntity): nothing spawns naturally within RADIUS blocks of one
// across, at any height. Each burning lamp marks itself every tick it works; a mark not renewed for FORGET_AFTER ticks
// (the lamp went out, was broken or isn't loaded) no longer counts. Only natural spawning is stopped: spawners, eggs,
// breeding, commands and the like still work.
@EventBusSubscriber(modid = DustReferences.MODID)
public final class RadianceWards
{
    private static final long FORGET_AFTER = 40;
    // By dimension: each ward lamp's position and the game time it last marked itself
    private static final Map<ResourceKey<Level>, Map<BlockPos, Long>> WARDS = new HashMap<>();

    private RadianceWards() {}

    public static void mark(ServerLevel level, BlockPos lamp)
    {
        WARDS.computeIfAbsent(level.dimension(), key -> new HashMap<>()).put(lamp.immutable(), level.getGameTime());
    }

    // Whether a ward covers this column (x, z) in the level
    public static boolean warded(ServerLevel level, double x, double z)
    {
        Map<BlockPos, Long> wards = WARDS.get(level.dimension());
        if (wards == null || wards.isEmpty()) return false;
        long now = level.getGameTime();
        wards.values().removeIf(time -> now - time > FORGET_AFTER || time > now);
        double reach = (double) LuminanceLampBlockEntity.RADIUS * LuminanceLampBlockEntity.RADIUS;
        for (BlockPos lamp : wards.keySet()) {
            double dx = lamp.getX() + 0.5 - x, dz = lamp.getZ() + 0.5 - z;
            if (dx * dx + dz * dz <= reach) return true;
        }
        return false;
    }

    // HIGH: before anything else reacts to the spawn (the aura's empowering, for one)
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onSpawn(FinalizeSpawnEvent event)
    {
        if (event.getSpawnType() != EntitySpawnReason.NATURAL || !(event.getLevel() instanceof ServerLevel level)) return;
        if (warded(level, event.getX(), event.getZ())) event.setSpawnCancelled(true);
    }
}
