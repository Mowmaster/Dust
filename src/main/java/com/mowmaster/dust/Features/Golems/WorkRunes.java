package com.mowmaster.dust.Features.Golems;

import com.mojang.serialization.Codec;
import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.DustRegistries.DustAttachmentTypeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkEvent;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

// A chunk's Work Runes (the WORK_RUNES chunk attachment: saved with the chunk, synced to clients, who draw them while a
// Golem Wand is held: Client/WorkRuneRenderer). Runes aren't blocks: nothing can touch them but a wand, and they take no
// room (at most one on each side of a block space).
// The server also keeps an index of the chunks holding runes that are loaded (GolemJobs reads their runes each second).
@EventBusSubscriber(modid = DustReferences.MODID)
public record WorkRunes(List<WorkRune> runes)
{
    public static final WorkRunes NONE = new WorkRunes(List.of());
    public static final Codec<WorkRunes> CODEC = WorkRune.CODEC.listOf().xmap(WorkRunes::new, WorkRunes::runes);
    public static final StreamCodec<RegistryFriendlyByteBuf, WorkRunes> STREAM_CODEC =
            WorkRune.STREAM_CODEC.apply(ByteBufCodecs.list()).map(WorkRunes::new, WorkRunes::runes);

    // By dimension: the loaded chunks holding runes (server)
    private static final Map<ResourceKey<Level>, Map<Long, LevelChunk>> LOADED = new HashMap<>();

    public static WorkRunes of(LevelChunk chunk)
    {
        return chunk.getData(DustAttachmentTypeRegistry.WORK_RUNES);
    }

    // The rune on that side of that space, or null (also null while its chunk isn't loaded: looking never loads one)
    public static @Nullable WorkRune at(Level level, BlockPos space, Direction side)
    {
        if (!level.isLoaded(space)) return null;
        for (WorkRune rune : of(level.getChunkAt(space)).runes()) if (rune.at(space, side)) return rune;
        return null;
    }

    // Puts a rune in (replacing the one on that side of that space, if any); false if there's one there and replace is off
    public static boolean put(Level level, WorkRune rune, boolean replace)
    {
        LevelChunk chunk = level.getChunkAt(rune.space());
        List<WorkRune> runes = new ArrayList<>(of(chunk).runes());
        for (int i = 0; i < runes.size(); i++) {
            if (!runes.get(i).at(rune.space(), rune.side())) continue;
            if (!replace) return false;
            runes.set(i, rune);
            save(level, chunk, runes);
            return true;
        }
        runes.add(rune);
        save(level, chunk, runes);
        return true;
    }

    public static @Nullable WorkRune remove(Level level, BlockPos space, Direction side)
    {
        LevelChunk chunk = level.getChunkAt(space);
        List<WorkRune> runes = new ArrayList<>(of(chunk).runes());
        for (int i = 0; i < runes.size(); i++) {
            if (!runes.get(i).at(space, side)) continue;
            WorkRune removed = runes.remove(i);
            save(level, chunk, runes);
            return removed;
        }
        return null;
    }

    private static void save(Level level, LevelChunk chunk, List<WorkRune> runes)
    {
        chunk.setData(DustAttachmentTypeRegistry.WORK_RUNES, new WorkRunes(List.copyOf(runes)));
        chunk.markUnsaved();
        if (level instanceof ServerLevel) index(level, chunk);
    }

    // ---- the index of loaded rune chunks (server) ----

    private static void index(Level level, LevelChunk chunk)
    {
        Map<Long, LevelChunk> chunks = LOADED.computeIfAbsent(level.dimension(), key -> new HashMap<>());
        if (of(chunk).runes().isEmpty()) chunks.remove(chunk.getPos().pack());
        else chunks.put(chunk.getPos().pack(), chunk);
        CACHE.remove(level.dimension());
    }

    // Every rune in the level's loaded chunks (worked out once a tick per level: every golem's claim asks for it)
    public static List<WorkRune> loaded(ServerLevel level)
    {
        Cached cached = CACHE.get(level.dimension());
        long now = level.getGameTime();
        if (cached != null && cached.time == now) return cached.runes;
        Map<Long, LevelChunk> chunks = LOADED.get(level.dimension());
        List<WorkRune> runes;
        if (chunks == null || chunks.isEmpty()) runes = List.of();
        else {
            List<WorkRune> found = new ArrayList<>();
            for (LevelChunk chunk : chunks.values()) found.addAll(of(chunk).runes());
            runes = List.copyOf(found);
        }
        CACHE.put(level.dimension(), new Cached(now, runes));
        return runes;
    }

    private record Cached(long time, List<WorkRune> runes) {}

    private static final Map<ResourceKey<Level>, Cached> CACHE = new HashMap<>();

    // A world closing: its chunks are gone (the next world starts with an empty index)
    @SubscribeEvent
    public static void onServerStopped(net.neoforged.neoforge.event.server.ServerStoppedEvent event)
    {
        LOADED.clear();
        CACHE.clear();
    }

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event)
    {
        if (event.getLevel() instanceof ServerLevel level && event.getChunk() instanceof LevelChunk chunk && !of(chunk).runes().isEmpty()) index(level, chunk);
    }

    @SubscribeEvent
    public static void onChunkUnload(ChunkEvent.Unload event)
    {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Map<Long, LevelChunk> chunks = LOADED.get(level.dimension());
        if (chunks != null) chunks.remove(event.getChunk().getPos().pack());
        CACHE.remove(level.dimension());
    }

    // ---- what a player is looking at ----

    // The rune the player looks at within reach (in front of any block), if any
    public static Optional<WorkRune> lookedAt(Player player)
    {
        Level level = player.level();
        double reach = player.blockInteractionRange();
        Vec3 from = player.getEyePosition();
        Vec3 to = from.add(player.getViewVector(1.0F).scale(reach));
        double blockDistance = level.clip(new net.minecraft.world.level.ClipContext(from, to, net.minecraft.world.level.ClipContext.Block.OUTLINE,
                net.minecraft.world.level.ClipContext.Fluid.NONE, player)).getLocation().distanceToSqr(from);
        WorkRune best = null;
        double bestDistance = Double.MAX_VALUE;
        for (WorkRune rune : near(level, BlockPos.containing(from), (int) Math.ceil(reach) + 1)) {
            AABB box = rune.shape().inflate(0.02);
            Optional<Vec3> hit = box.clip(from, to);
            if (hit.isEmpty()) continue;
            double distance = hit.get().distanceToSqr(from);
            // A rune lies just in front of the block it's on: it wins against that block (and anything behind it)
            if (distance < bestDistance && distance <= blockDistance + 0.05) {
                best = rune;
                bestDistance = distance;
            }
        }
        return Optional.ofNullable(best);
    }

    // The runes in the chunks within range of a position (loaded chunks only)
    public static Collection<WorkRune> near(Level level, BlockPos pos, int range)
    {
        List<WorkRune> found = new ArrayList<>();
        int x0 = (pos.getX() - range) >> 4, x1 = (pos.getX() + range) >> 4, z0 = (pos.getZ() - range) >> 4, z1 = (pos.getZ() + range) >> 4;
        for (int cx = x0; cx <= x1; cx++) {
            for (int cz = z0; cz <= z1; cz++) {
                if (!level.hasChunk(cx, cz)) continue;
                for (WorkRune rune : of(level.getChunk(cx, cz)).runes()) {
                    if (rune.space().closerThan(pos, range + 1)) found.add(rune);
                }
            }
        }
        return found;
    }
}
