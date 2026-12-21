package com.mowmaster.dust.Features.Spells;

import com.mowmaster.dust.Features.Spells.api.SpellCast;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;

// What a spell may do to the blocks it lands on:
//   canEdit   a player's spell only changes blocks that player could break by hand there: not inside spawn
//             protection, and not where another mod (a chunk claims mod: Open Parties and Claims, FTB Chunks...) says no.
//             Asked as claim mods are asked about a player breaking a block: a BreakBlockEvent, cancelled means no.
//             Checked for every block a spell lands on (SpellCast), so every element's block part follows claims.
//             Spells cast by blocks (Spell Casters, runes) with no player aren't checked.
//   canMove   blocks tagged #c:relocation_not_supported (other mods' multiblocks, portals...) are never picked up,
//             lifted, warped or toppled
public final class SpellBlockRules
{
    public static final TagKey<Block> NO_RELOCATION = TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("c", "relocation_not_supported"));

    private SpellBlockRules() {}

    public static boolean canEdit(SpellCast cast, BlockPos pos)
    {
        if (!(cast.caster() instanceof ServerPlayer player)) return true;
        return canEdit(cast.level(), pos, player);
    }

    public static boolean canEdit(ServerLevel level, BlockPos pos, ServerPlayer player)
    {
        if (!level.mayInteract(player, pos)) return false;
        BlockState state = level.getBlockState(pos);
        BreakBlockEvent event = new BreakBlockEvent(level, pos, state, player);
        NeoForge.EVENT_BUS.post(event);
        return !event.isCanceled();
    }

    public static boolean canMove(Level level, BlockPos pos)
    {
        return !level.getBlockState(pos).is(NO_RELOCATION);
    }

    // Both: a block a player's spell would move
    public static boolean canMove(SpellCast cast, BlockPos pos)
    {
        return canMove(cast.level(), pos) && canEdit(cast, pos);
    }
}
