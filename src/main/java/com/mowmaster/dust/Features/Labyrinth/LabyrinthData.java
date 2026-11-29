package com.mowmaster.dust.Features.Labyrinth;

import com.mojang.serialization.Codec;
import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.Features.Armor.ElementalArmorSet;
import com.mowmaster.mowlib.dungeon.DungeonData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedDataType;

// Every labyrinth run there's been, by slot (data/dust_labyrinth.dat; MowLib's DungeonData): a new run takes the lowest
// closed slot (or a new one), so the labyrinth dimension reuses its regions. Also the sanctums whose spawners are to be
// set waiting again once their keystone is loaded (a run from there was won: SanctumKeystoneBlockEntity), and the next
// run number.
public class LabyrinthData extends DungeonData<LabyrinthInstance>
{
    private static final Codec<LabyrinthData> CODEC = DungeonData.codec(LabyrinthInstance.CODEC, LabyrinthData::new);
    private static final SavedDataType<LabyrinthData> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath(DustReferences.MODID, "labyrinth"), LabyrinthData::new, CODEC);

    public LabyrinthData()
    {
        super(Labyrinth.GRID_LAYOUT);
    }

    private LabyrinthData(Stored<LabyrinthInstance> stored)
    {
        super(Labyrinth.GRID_LAYOUT, stored);
    }

    public static LabyrinthData get(MinecraftServer server)
    {
        return server.getDataStorage().computeIfAbsent(TYPE);
    }

    // A new run of this element and Archon level in the lowest free slot. The caller builds it (LabyrinthBuilder clears
    // what the slot's last run left).
    public NewRun<LabyrinthInstance> create(ElementalArmorSet set, int bossLevel, long seed)
    {
        return create((slot, run) -> new LabyrinthInstance(slot, run, set, bossLevel, seed));
    }
}
