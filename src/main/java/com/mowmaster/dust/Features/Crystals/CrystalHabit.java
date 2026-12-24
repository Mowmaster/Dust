package com.mowmaster.dust.Features.Crystals;

import com.mowmaster.dust.Features.DustComposition.DustElement;
import com.mowmaster.dust.Features.EffectScrolls.DustMagic.EnumElement;
import net.minecraft.util.StringRepresentable;

// How an element's crystal grows (what mineralogists call its habit): the look of its Crystal Blocks and Budding Crystals.
// One for each primal, after a real mineral of about its colour, and one for each pair of Fire, Water and Earth, for the
// elements that hold as much of both. An element takes the habit of the primal it's closest to (of).
//   DOGTOOTH     Fire           sharp points like tongues of flame (dog-tooth spar)
//   COLUMNAR     Water          six-sided columns with flat tops (beryl: aquamarine; ice grows so too)
//   GARNET       Earth          chunky twelve-sided crystals (garnet)
//   POINTED      Order          six-sided points in close ranks (quartz)
//   SHATTERED    Chaos          broken shards lying every way (obsidian, stibnite)
//   HOPPER       Fire + Water   hollow, stepped frames (bismuth): Air, Vacuum, Motion, Sound
//   BOTRYOIDAL   Water + Earth  round grapes (smithsonite): Life, Death, Healing
//   CUBIC        Fire + Earth   cubes grown through one another (pyrite): Metal, Tool, Damage
// The textures are near grey, tinted the element's colour: textures/block/crystal/habit/<name>.png is the crystal itself,
// <name>_glint.png the glints on it (tinted paler), budding_<name>.png and its _glint the same with a bud growing in a
// pocket in the middle (models/block/crystal/habit_cube.json, Client/ElementCrystalTint).
public enum CrystalHabit implements StringRepresentable
{
    DOGTOOTH("dogtooth"), COLUMNAR("columnar"), GARNET("garnet"), POINTED("pointed"), SHATTERED("shattered"),
    HOPPER("hopper"), BOTRYOIDAL("botryoidal"), CUBIC("cubic");

    private final String name;

    CrystalHabit(String name)
    {
        this.name = name;
    }

    // By what the element holds most of. Order and Chaos only make a colour paler or darker, so they count when they
    // outweigh Fire, Water and Earth (Order, Chaos and Void); an element as much one of those as Order or Chaos (Ice,
    // Mud...) goes with its colour.
    public static CrystalHabit of(DustElement element)
    {
        int fire = element.primal(EnumElement.FIRE), water = element.primal(EnumElement.WATER), earth = element.primal(EnumElement.EARTH);
        int order = element.primal(EnumElement.ORDER), chaos = element.primal(EnumElement.CHAOS);
        int most = Math.max(fire, Math.max(water, earth));
        if (Math.max(order, chaos) > most) return chaos >= order ? SHATTERED : POINTED;
        boolean mostFire = fire == most, mostWater = water == most, mostEarth = earth == most;
        if (mostFire && mostWater && mostEarth) return POINTED; // an even mix of all three (none of Dust's own)
        if (mostFire && mostWater) return HOPPER;
        if (mostWater && mostEarth) return BOTRYOIDAL;
        if (mostFire && mostEarth) return CUBIC;
        return mostFire ? DOGTOOTH : mostWater ? COLUMNAR : GARNET;
    }

    @Override
    public String getSerializedName()
    {
        return name;
    }
}
