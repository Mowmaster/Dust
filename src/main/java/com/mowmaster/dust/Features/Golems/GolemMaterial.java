package com.mowmaster.dust.Features.Golems;

import com.mowmaster.dust.Features.DustComposition.DustElement;
import com.mowmaster.dust.Features.DustComposition.DustElements;
import net.minecraft.util.StringRepresentable;

import java.util.Locale;
import java.util.function.Supplier;

// What a Work Golem (WorkGolem) is made of: its health, how fast it walks, how many stacks it carries, the element of the
// dust it runs on (its fuel), and its trait (WorkGolem carries them out). Its texture is textures/entity/golem/<id>.png
// and its item dust:<id>_golem.
//   straw      quick and light, one stack; fire hurts it twice as much
//   wood       the all-rounder, two stacks
//   clay       slow but steady, four stacks; hard to knock back
//   snow       quick; melts in hot places (a hot biome, the Nether), and leaves a trail of snow where it's cold enough
//   wool       silent, and a fall never hurts it; dye it, and it only takes orders from runes of its colour (a rune can
//              be dyed with a Golem Wand)
//   copper     three stacks; slows as it oxidises (honeycomb waxes it, an axe scrapes a stage off)
//   iron       tough, six stacks; fights monsters near it when it has no work
//   gold       the fastest, but fragile; a harvest sometimes gives a little extra
//   netherite  the toughest, eight stacks; fire and lava don't hurt it (and it'll walk through them); fights too
public enum GolemMaterial implements StringRepresentable
{
    STRAW(10, 0.32, 1, () -> DustElements.SEEDS, 0xD8C26A),
    WOOD(20, 0.27, 2, () -> DustElements.LIFE, 0x9C7A4C),
    CLAY(25, 0.22, 4, () -> DustElements.EARTH, 0x9EA4B0),
    SNOW(14, 0.31, 2, () -> DustElements.ICE, 0xF2F6FA),
    WOOL(16, 0.27, 2, () -> DustElements.CREATURE, 0xF0F0F0),
    COPPER(30, 0.26, 3, () -> DustElements.METAL, 0xC46F4E),
    IRON(40, 0.24, 6, () -> DustElements.ARMOR, 0xD8D8D8),
    GOLD(12, 0.36, 2, () -> DustElements.GEM, 0xF2CC3E),
    NETHERITE(60, 0.25, 8, () -> DustElements.FRACTURE, 0x4A4146);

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

    // Fights monsters near it when it has nothing to do (and how hard it hits)
    public boolean defends()
    {
        return this == IRON || this == NETHERITE;
    }

    public double attackDamage()
    {
        return switch (this) {
            case IRON -> 7.0;
            case NETHERITE -> 10.0;
            default -> 2.0;
        };
    }

    public double knockbackResistance()
    {
        return switch (this) {
            case CLAY -> 0.6;
            case IRON -> 0.8;
            case NETHERITE -> 1.0;
            default -> 0.0;
        };
    }

    // How it sounds: walking, hurt, breaking (its material's blocks' sounds: straw like grass, clay like gravel, iron
    // and gold like metal...)
    public net.minecraft.world.level.block.SoundType soundType()
    {
        return switch (this) {
            case STRAW -> net.minecraft.world.level.block.SoundType.GRASS;
            case WOOD -> net.minecraft.world.level.block.SoundType.WOOD;
            case CLAY -> net.minecraft.world.level.block.SoundType.GRAVEL;
            case SNOW -> net.minecraft.world.level.block.SoundType.SNOW;
            case WOOL -> net.minecraft.world.level.block.SoundType.WOOL;
            case COPPER -> net.minecraft.world.level.block.SoundType.COPPER;
            case IRON, GOLD -> net.minecraft.world.level.block.SoundType.METAL;
            case NETHERITE -> net.minecraft.world.level.block.SoundType.NETHERITE_BLOCK;
        };
    }

    public boolean fireproof()
    {
        return this == NETHERITE;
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
