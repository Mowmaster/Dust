package com.mowmaster.dust.Features.Golems.Client;

import com.mowmaster.dust.Features.Golems.GolemMaterial;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

// What a Work Golem looks like this frame (GolemRenderer fills it in from the entity; GolemModel poses from it)
public class GolemRenderState extends LivingEntityRenderState
{
    public GolemMaterial material = GolemMaterial.WOOD;
    public boolean carrying;
    // Resting, or being mended
    public boolean sitting;
    // Ticks left in a work swing (0: none), with the partial tick
    public float swing;
    // Its colour over its texture: a Wool Golem's dye, a Copper Golem's oxidation; white for the rest
    public int tint = 0xFFFFFFFF;
}
