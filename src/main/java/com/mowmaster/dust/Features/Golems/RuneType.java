package com.mowmaster.dust.Features.Golems;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

import java.util.Locale;

// The kinds of Work Rune (WorkRune), each the order it gives golems (GolemJobs posts the jobs, GolemWorkGoal does them):
//   HARVEST   break fully grown crops in its area; a seed from the drops is planted again; the drops go to a linked
//             inventory (or are left by the rune)
//   PLANT     plant seeds taken from a linked inventory on empty farmland in its area (its filter picks which seeds)
// Each is made in the Element Crafter with 100 of the elements its effect matches (DustProviderBasicRecipe). More come in
// later phases. Its item is dust:<id>_rune and its look textures/golem/rune/<id>.png.
public enum RuneType implements StringRepresentable
{
    HARVEST, PLANT;

    public static final Codec<RuneType> CODEC = StringRepresentable.fromEnum(RuneType::values);

    public final String id = name().toLowerCase(Locale.ROOT);

    @Override
    public String getSerializedName()
    {
        return id;
    }
}
