package com.mowmaster.dust.Features.Golems.Client;

import com.mowmaster.dust.Features.Golems.GolemMaterial;
import com.mowmaster.dust.Features.Golems.GolemAccessory;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.jspecify.annotations.Nullable;

// What a Work Golem looks like this frame (GolemRenderer fills it in from the entity; GolemModel poses from it). A
// HumanoidRenderState so its armor (headEquipment...: worn only for its looks) can be drawn with vanilla's armor pieces.
public class GolemRenderState extends HumanoidRenderState
{
    public GolemMaterial material = GolemMaterial.WOOD;
    public boolean carrying;
    // Resting, or being mended
    public boolean sitting;
    // Ticks left in a work swing (0: none), with the partial tick
    public float swing;
    // Its colour over its texture: a Wool Golem's dye, a Copper Golem's oxidation; white for the rest
    public int tint = 0xFFFFFFFF;
    // The accessory it wears (null: none)
    public @Nullable GolemAccessory accessory;
    public @Nullable GolemAccessory secondAccessory;
    // The kind of job it's doing (null: none): how it works its arms
    public com.mowmaster.dust.Features.Golems.GolemJob.@Nullable Kind job;
    // Its group's dye (-1: none): a band of that colour on its left arm
    public int group = -1;
}
