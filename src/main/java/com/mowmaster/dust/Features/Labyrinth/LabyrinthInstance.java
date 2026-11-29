package com.mowmaster.dust.Features.Labyrinth;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mowmaster.dust.Features.Armor.ElementalArmorSet;
import com.mowmaster.mowlib.dungeon.DungeonRun;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

// One labyrinth run (MowLib's DungeonRun: its slot, run number, seed, state, what was built, the boss, where players
// arrive, the arena; its entrance is the sanctum keystone it was entered from), with its element and Archon level.
//   OPEN      built, players exploring; the Archon wakes when one reaches its arena
//   BOSS      the Archon is fighting
//   COMPLETE  the Archon is beaten (an exit portal stands in the arena)
//   CLOSED    everyone left: the region is free, and gets cleared and rebuilt for the next run that takes its slot
// The builder (LabyrinthBuilder) also records the maze's rooms (LabyrinthRoom) and the seal over the arena's way in
// (arenaDoor: open once every Herald has fallen).
public final class LabyrinthInstance extends DungeonRun
{
    public static final Codec<LabyrinthInstance> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("slot").forGetter(run -> run.slot),
            Codec.LONG.fieldOf("run").forGetter(run -> run.run),
            ElementalArmorSet.CODEC.fieldOf("set").forGetter(run -> run.set),
            Codec.INT.fieldOf("boss_level").forGetter(run -> run.bossLevel),
            Codec.LONG.fieldOf("seed").forGetter(run -> run.seed),
            State.CODEC.fieldOf("state").forGetter(run -> run.state),
            Codec.LONG.optionalFieldOf("last_occupied", 0L).forGetter(run -> run.lastOccupied),
            BoundingBox.CODEC.listOf().optionalFieldOf("interiors", List.of()).forGetter(run -> run.interiors),
            Codec.LONG.listOf().optionalFieldOf("placed", List.of()).forGetter(run -> List.copyOf(run.placed)),
            UUIDUtil.CODEC.optionalFieldOf("boss").forGetter(run -> Optional.ofNullable(run.boss)),
            GlobalPos.CODEC.optionalFieldOf("keystone").forGetter(run -> Optional.ofNullable(run.entrance)),
            BlockPos.CODEC.optionalFieldOf("spawn", BlockPos.ZERO).forGetter(run -> run.spawn),
            Codec.FLOAT.optionalFieldOf("spawn_yaw", 0.0F).forGetter(run -> run.spawnYaw),
            BoundingBox.CODEC.optionalFieldOf("arena").forGetter(run -> Optional.ofNullable(run.arena)),
            BlockPos.CODEC.optionalFieldOf("boss_spawn", BlockPos.ZERO).forGetter(run -> run.bossSpawn),
            Progress.CODEC.optionalFieldOf("progress", Progress.NONE).forGetter(run -> new Progress(List.copyOf(run.rooms), Optional.ofNullable(run.arenaDoor), run.arenaOpen))
    ).apply(instance, LabyrinthInstance::new));

    // The rooms of the maze, the seal over the arena's way in and whether it's open (a record of its own: a codec
    // takes at most 16 fields)
    private record Progress(List<LabyrinthRoom> rooms, Optional<BoundingBox> arenaDoor, boolean arenaOpen)
    {
        static final Progress NONE = new Progress(List.of(), Optional.empty(), true);
        static final Codec<Progress> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                LabyrinthRoom.CODEC.listOf().optionalFieldOf("rooms", List.of()).forGetter(Progress::rooms),
                BoundingBox.CODEC.optionalFieldOf("arena_door").forGetter(Progress::arenaDoor),
                Codec.BOOL.optionalFieldOf("arena_open", true).forGetter(Progress::arenaOpen)
        ).apply(instance, Progress::new));
    }

    public final ElementalArmorSet set;
    public final int bossLevel;
    final List<LabyrinthRoom> rooms = new ArrayList<>();
    BoundingBox arenaDoor;
    boolean arenaOpen = true;

    LabyrinthInstance(int slot, long run, ElementalArmorSet set, int bossLevel, long seed)
    {
        super(slot, run, seed);
        this.set = set;
        this.bossLevel = bossLevel;
    }

    private LabyrinthInstance(int slot, long run, ElementalArmorSet set, int bossLevel, long seed, State state, long lastOccupied,
                              List<BoundingBox> interiors, List<Long> placed, Optional<UUID> boss, Optional<GlobalPos> keystone,
                              BlockPos spawn, float spawnYaw, Optional<BoundingBox> arena, BlockPos bossSpawn, Progress progress)
    {
        this(slot, run, set, bossLevel, seed);
        this.state = state;
        this.lastOccupied = lastOccupied;
        this.interiors.addAll(interiors);
        this.placed.addAll(placed);
        this.boss = boss.orElse(null);
        this.entrance = keystone.orElse(null);
        this.spawn = spawn;
        this.spawnYaw = spawnYaw;
        this.arena = arena.orElse(null);
        this.bossSpawn = bossSpawn;
        this.rooms.addAll(progress.rooms());
        this.arenaDoor = progress.arenaDoor().orElse(null);
        this.arenaOpen = progress.arenaOpen();
    }

    public List<LabyrinthRoom> rooms()
    {
        return rooms;
    }

    // The room whose inside holds pos, if any
    public LabyrinthRoom roomAt(BlockPos pos)
    {
        for (LabyrinthRoom room : rooms) if (room.interior.isInside(pos)) return room;
        return null;
    }

    public BlockPos origin()
    {
        return Labyrinth.origin(slot);
    }
}
