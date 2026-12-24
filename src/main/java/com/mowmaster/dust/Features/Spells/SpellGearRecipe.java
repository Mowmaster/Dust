package com.mowmaster.dust.Features.Spells;

import com.mowmaster.dust.DustRegistries.DustComponentDataRegistry;
import com.mowmaster.dust.DustRegistries.DustRecipeRegistry;
import com.mowmaster.dust.Features.DustStorage.Pouches.DustPouchItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

// Shapeless: spell gear (SpellGear: a crystal tool, weapon or piece of armor) + a dust container that holds more than it
// does -> the gear, holding as much as the container. The container is used up, so only an empty one goes (none of its
// dust is lost by mistake).
public class SpellGearRecipe extends CustomRecipe
{
    public static final SpellGearRecipe INSTANCE = new SpellGearRecipe();

    @Override
    public boolean matches(CraftingInput input, Level level)
    {
        return !assemble(input).isEmpty();
    }

    @Override
    public ItemStack assemble(CraftingInput input)
    {
        ItemStack gear = ItemStack.EMPTY, pouch = ItemStack.EMPTY;
        for (int slot = 0; slot < input.size(); slot++) {
            ItemStack stack = input.getItem(slot);
            if (stack.isEmpty()) continue;
            if (SpellGear.is(stack) && gear.isEmpty()) gear = stack;
            else if (DustPouchItem.is(stack) && pouch.isEmpty()) pouch = stack;
            else return ItemStack.EMPTY;
        }
        if (gear.isEmpty() || !(pouch.getItem() instanceof DustPouchItem container) || !DustPouchItem.contents(pouch).dust().isEmpty()
                || container.capacity() <= SpellGear.capacity(gear)) return ItemStack.EMPTY;
        ItemStack result = gear.copyWithCount(1);
        result.set(DustComponentDataRegistry.GEAR_CAPACITY.get(), container.capacity());
        return result;
    }

    @Override
    public RecipeSerializer<SpellGearRecipe> getSerializer()
    {
        return DustRecipeRegistry.SPELL_GEAR.get();
    }
}
