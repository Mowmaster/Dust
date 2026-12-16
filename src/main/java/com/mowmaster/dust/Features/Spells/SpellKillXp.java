package com.mowmaster.dust.Features.Spells;

import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.Features.Spells.api.SpellCast;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

// A creature (a mob, not a player or an armor stand) killed by a spell landing on it, cast by a player from a scroll
// (or a Grimoire): its spell tree gets SpellCast.KILL_XP bonus experience (SpellScrollItem.bonusExperience). Only a
// death while the spell lands counts (the blow, a projectile's hit), not one later from an effect it left.
@EventBusSubscriber(modid = DustReferences.MODID)
public final class SpellKillXp
{
    private SpellKillXp() {}

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event)
    {
        SpellCast cast = SpellCast.landing;
        if (cast == null || cast.tree() == null || !(event.getEntity() instanceof Mob)) return;
        if (!(cast.caster() instanceof ServerPlayer player)) return;
        SpellScrollItem.bonusExperience(player, cast.element(), cast.tree(), SpellCast.KILL_XP);
    }
}
