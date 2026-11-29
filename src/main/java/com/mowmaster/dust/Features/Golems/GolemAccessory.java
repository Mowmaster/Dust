package com.mowmaster.dust.Features.Golems;

import net.minecraft.util.StringRepresentable;

import java.util.Locale;

// What a Work Golem can wear (one, two from level WorkGolem.SECOND_SLOT_LEVEL: GolemAccessoryItem, put on with a
// right-click, taken off with shears):
//   RESTING   a Resting Charm: with nothing to do it sits and draws dust from the chunk's aura, turning it into its own
//             fuel (WorkGolem.REST_EVERY ticks a dust, while the aura has any)
//   SATCHEL   a Golem Satchel: two more stacks
//   SWIFT     Swift Bands: a quarter faster
//   PLATED    Golem Plating: half as much health again
//   BALL_AND_CHAIN  a Ball and Chain: it keeps within the configured radius (golems.anchor_radius, 16) of where it was put
//             on: it takes no job outside it, won't follow you past it, and walks back if it's pushed out
//   LANTERN   a Golem Lantern: working somewhere dark (light under LANTERN_LIGHT) it leaves a mote of light (Light's spell
//             light) above where it stands, for one fuel, at most once every LANTERN_EVERY ticks
//   MAGNET    a Golem Magnet: while it collects it pulls in items lying within MAGNET_RANGE of it as well (its rune's
//             filter allowing)
//   MENDING   a Mending Charm: hurt, it mends itself a heart every MENDING_EVERY ticks for one fuel
// Each shows on the golem (Client/GolemAccessoryModel). Its item is dust:golem_<id>.
public enum GolemAccessory implements StringRepresentable
{
    RESTING, SATCHEL, SWIFT, PLATED, BALL_AND_CHAIN, LANTERN, MAGNET, MENDING;

    public static final int LANTERN_LIGHT = 8;
    public static final int LANTERN_EVERY = 20;
    public static final double MAGNET_RANGE = 4.0;
    public static final int MENDING_EVERY = 100;

    public final String id = name().toLowerCase(Locale.ROOT);

    public static @org.jspecify.annotations.Nullable GolemAccessory byId(String id)
    {
        for (GolemAccessory accessory : values()) if (accessory.id.equals(id)) return accessory;
        return null;
    }

    @Override
    public String getSerializedName()
    {
        return id;
    }
}
