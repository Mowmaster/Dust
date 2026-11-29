package com.mowmaster.dust.Features.Golems;

import net.minecraft.util.StringRepresentable;

import java.util.Locale;

// What a Work Golem can wear (one at a time: GolemAccessoryItem, put on with a right-click, taken off with shears):
//   RESTING   a Resting Charm: with nothing to do it sits and draws dust from the chunk's aura, turning it into its own
//             fuel (WorkGolem.REST_EVERY ticks a dust, while the aura has any)
//   SATCHEL   a Golem Satchel: two more stacks
//   SWIFT     Swift Bands: a quarter faster
//   PLATED    Golem Plating: half as much health again
// Its item is dust:golem_<id>.
public enum GolemAccessory implements StringRepresentable
{
    RESTING, SATCHEL, SWIFT, PLATED;

    public final String id = name().toLowerCase(Locale.ROOT);

    @Override
    public String getSerializedName()
    {
        return id;
    }
}
