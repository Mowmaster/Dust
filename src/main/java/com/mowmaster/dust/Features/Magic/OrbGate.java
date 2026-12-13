package com.mowmaster.dust.Features.Magic;

import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.Features.Golems.WorkGolem;
import com.mowmaster.dust.Features.Spells.api.SpellCast;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

// Element orbs only come out of the world for a player who has unlocked mana (awakened to their magic: Awakening).
// Before that, mobs and crystal nodes give no orbs, crops no dust (AddRandomItemStackModifier), and dropped dust stays
// an item.
// Whose drop it is:
//   a player                      that player
//   a spell                       its caster, or for a Spell Caster's spell, whoever set the Spell Caster up
//                                 (SpellCast.responsiblePlayer); a mob dying of a spell's lingering harm (bleeding,
//                                 poison) up to CREDIT_TICKS after it landed counts too
//   a Work Golem                  its owner (while online)
//   any other creature            nobody: no orbs
//   nothing known (an explosion)  the nearest player within NEAR blocks
// Orbs a machine or storage block lets out when broken (dust that was already collected) aren't gated.
@EventBusSubscriber(modid = DustReferences.MODID)
public final class OrbGate
{
    private OrbGate() {}

    private static final double NEAR = 16.0;
    private static final long CREDIT_TICKS = 1200;

    // The last spell (with a player behind it) to land on each creature: whose, and until when it counts
    private record Credit(UUID player, long until) {}
    private static final Map<Entity, Credit> CREDITS = new WeakHashMap<>();

    // Block.spawnAfterBreak isn't told who broke the block, but BlockDropsEvent fires just before it with the breaker:
    // remembered here with the position, so a block's spawnAfterBreak only ever reads its own breaker
    private static @Nullable ServerLevel breakLevel;
    private static @Nullable BlockPos breakPos;
    private static @Nullable Entity breaker;

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBlockDrops(BlockDropsEvent event)
    {
        breakLevel = event.getLevel();
        breakPos = event.getPos().immutable();
        breaker = event.getBreaker();
    }

    // A spell landed on target (SpellCast.entityEffect)
    public static void credit(Entity target, SpellCast cast)
    {
        Player player = cast.responsiblePlayer();
        if (player != null) CREDITS.put(target, new Credit(player.getUUID(), cast.level().getGameTime() + CREDIT_TICKS));
    }

    // Who killed a mob, for its orbs: a player, a spell landing as it died, or a spell that landed on it lately; null
    // for anything else (another mob, a trap)
    public static @Nullable Player killer(ServerLevel level, LivingEntity mob, DamageSource source)
    {
        Credit credit = CREDITS.remove(mob);
        if (source.getEntity() instanceof Player player) return player;
        if (source.getEntity() != null) return null;
        Player caster = spellPlayer();
        if (caster != null) return caster;
        return credit != null && level.getGameTime() <= credit.until() ? level.getPlayerByUUID(credit.player()) : null;
    }

    // The player behind the spell landing right now (on a block or a creature), or null
    public static @Nullable Player spellPlayer()
    {
        SpellCast cast = SpellCast.landingOnBlock != null ? SpellCast.landingOnBlock : SpellCast.landing;
        return cast == null ? null : cast.responsiblePlayer();
    }

    // Whether orbs may drop here, caused by cause (null: unknown)
    public static boolean allows(ServerLevel level, @Nullable Entity cause, Vec3 at)
    {
        Player player = responsible(level, cause, at);
        return player != null && PlayerMagicHelper.isAwakened(player);
    }

    // Whether a block broken at pos may drop orbs (call from spawnAfterBreak)
    public static boolean allowsBlock(ServerLevel level, BlockPos pos)
    {
        Entity cause = null;
        if (breakLevel == level && pos.equals(breakPos)) cause = breaker;
        breakLevel = null;
        breakPos = null;
        breaker = null;
        return allows(level, cause, Vec3.atCenterOf(pos));
    }

    // Who harvested something, for drops only a harvester gets (crop dust): a player, a golem's owner, or the player
    // behind a spell landing now; null for anything else (water, pistons, mobs, no one)
    public static @Nullable Player harvester(ServerLevel level, @Nullable Entity cause)
    {
        if (cause instanceof Player player) return player;
        if (cause instanceof WorkGolem golem) {
            UUID owner = golem.owner();
            return owner == null ? null : level.getPlayerByUUID(owner);
        }
        return cause == null ? spellPlayer() : null;
    }

    private static @Nullable Player responsible(ServerLevel level, @Nullable Entity cause, Vec3 at)
    {
        if (cause instanceof Player player) return player;
        if (cause instanceof WorkGolem golem) {
            UUID owner = golem.owner();
            return owner == null ? null : level.getPlayerByUUID(owner);
        }
        if (cause != null) return null;
        Player caster = spellPlayer();
        if (caster != null) return caster;
        return level.getNearestPlayer(at.x, at.y, at.z, NEAR, false);
    }
}
