package com.mowmaster.dust.Features.CrystalTools.Item;

import com.mowmaster.dust.Features.Spells.SpellGear;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

// A crystal tool or weapon. Its magic comes from a spell bound to it at a Spell Pylon (Features/Spells/SpellTools), cast
// from the dust it carries (SpellGear).
public class SpellToolItem extends Item
{
    public SpellToolItem(Properties properties)
    {
        super(properties);
    }

    // Whether a change to the held tool starts the block being mined over again: not its dust going down
    @Override
    public boolean shouldCauseBlockBreakReset(ItemStack oldStack, ItemStack newStack)
    {
        return super.shouldCauseBlockBreakReset(SpellGear.forComparing(oldStack), SpellGear.forComparing(newStack));
    }
}
