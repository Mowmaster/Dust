package com.mowmaster.dust.Features.Golems;

import com.mowmaster.dust.Features.DustComposition.DustElement;
import com.mowmaster.dust.Features.DustComposition.DustElements;
import net.minecraft.util.StringRepresentable;

import java.util.Locale;
import java.util.function.Supplier;

// What a Work Golem (WorkGolem) is made of: its health, how fast it walks, how many stacks it carries, and the element
// of the dust it runs on (its fuel). More materials come in later phases. Its texture is
// textures/entity/golem/<id>.png and its item dust:<id>_golem.
//   straw    quick and light, one stack; good on the farm (Harvest, Plant)
//   wood     the all-rounder, two stacks
//   copper   steady, three stacks; the carrier (Carry, in a later phase)
public enum GolemMaterial implements StringRepresentable
{
    STRAW(10, 0.32, 1, () -> DustElements.SEEDS, 0xD8C26A),
    WOOD(20, 0.27, 2, () -> DustElements.LIFE, 0x9C7A4C),
    COPPER(30, 0.25, 3, () -> DustElements.METAL, 0xC46F4E);

    public final String id = name().toLowerCase(Locale.ROOT);
    public final float maxHealth;
    public final double speed;
    public final int slots;
    // A Supplier: the elements are registered after this enum loads
    private final Supplier<DustElement> fuel;
    // For the placeholder textures and particles
    public final int color;

    GolemMaterial(float maxHealth, double speed, int slots, Supplier<DustElement> fuel, int color)
    {
        this.maxHealth = maxHealth;
        this.speed = speed;
        this.slots = slots;
        this.fuel = fuel;
        this.color = color;
    }

    public DustElement fuel()
    {
        return fuel.get();
    }

    @Override
    public String getSerializedName()
    {
        return id;
    }

    public static GolemMaterial byId(String id)
    {
        for (GolemMaterial material : values()) if (material.id.equals(id)) return material;
        return WOOD;
    }
}
