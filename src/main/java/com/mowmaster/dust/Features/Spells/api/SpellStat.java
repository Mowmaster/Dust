package com.mowmaster.dust.Features.Spells.api;

// The spell numbers the Damage, Duration and Potency cards raise. An element effect says which of them each of its
// parts reads (ElementEffect.uses), so a card only comes up for a spell it would change.
//   DAMAGE     stats.damage() / bonusDamage (Damage, Crit Chance)
//   DURATION   stats.duration() (Duration)
//   POTENCY    stats.potency() / amplifier() (Potency); damage() reads it too
public enum SpellStat
{
    DAMAGE, DURATION, POTENCY
}
