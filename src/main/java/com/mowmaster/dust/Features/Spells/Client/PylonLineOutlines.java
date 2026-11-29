package com.mowmaster.dust.Features.Spells.Client;

import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.Features.Spells.pylons.SpellPylonBlockEntity;
import com.mowmaster.mowlib.client.TimedOutlines;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

// A Spell Pylon right-clicked with an empty hand: its tree's lines are outlined for SHOW_TICKS (client only, nothing
// is sent): the Spell Pylon and the main line in gold, each branch in its own colour (SpellPylonBlockEntity.lines).
// Drawn by MowLib's TimedOutlines (one group: showing another pylon's tree replaces it).
public final class PylonLineOutlines
{
    public static final int SHOW_TICKS = 20 * 10;
    // The main line's colour, then the branches' in turn (0xAARRGGBB, fully opaque)
    private static final int MAIN = 0xFFFFD24A;
    private static final int[] BRANCHES = {0xFF55FFFF, 0xFFFF55FF, 0xFF55FF55, 0xFFFF7744, 0xFF7799FF, 0xFFFFFFFF, 0xFFFF5577, 0xFFAAFF55};
    private static final Identifier GROUP = Identifier.fromNamespaceAndPath(DustReferences.MODID, "pylon_lines");

    private PylonLineOutlines() {}

    // Outlines this Spell Pylon's tree for SHOW_TICKS (replacing any shown before)
    public static void show(SpellPylonBlockEntity pylon)
    {
        Level level = pylon.getLevel();
        if (level == null) return;
        List<TimedOutlines.Outline> list = new ArrayList<>();
        list.add(new TimedOutlines.Outline(pylon.getBlockPos(), MAIN));
        List<List<Integer>> lines = pylon.lines();
        List<BlockPos> chain = pylon.chain();
        for (int line = 0; line < lines.size(); line++) {
            int color = line == 0 ? MAIN : BRANCHES[(line - 1) % BRANCHES.length];
            for (int index : lines.get(line)) if (index < chain.size()) list.add(new TimedOutlines.Outline(chain.get(index), color));
        }
        TimedOutlines.show(GROUP, level, list, SHOW_TICKS);
    }
}
