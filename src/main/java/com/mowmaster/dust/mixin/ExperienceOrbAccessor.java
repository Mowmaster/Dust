package com.mowmaster.dust.mixin;

import net.minecraft.world.entity.ExperienceOrb;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

// Reads an experience orb's private count: how many orbs of its value have merged into it (vanilla merges nearby orbs of
// the same value), so the void takes all of them (Features/VoidPots/VoidAttraction). Cast any experience orb to this.
@Mixin(ExperienceOrb.class)
public interface ExperienceOrbAccessor
{
    @Accessor("count")
    int dust$getCount();
}
