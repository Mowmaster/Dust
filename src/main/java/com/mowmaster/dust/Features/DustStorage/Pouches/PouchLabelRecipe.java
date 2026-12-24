package com.mowmaster.dust.Features.DustStorage.Pouches;

import com.mowmaster.dust.DustRegistries.DustComponentDataRegistry;
import com.mowmaster.dust.DustRegistries.DustItemRegistry;
import com.mowmaster.dust.DustRegistries.DustRecipeRegistry;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

// Two shapeless crafts with a dust container (DustPouchItem), its dust and colour kept:
//   one holding a single element + a Jar Label   labelled with that element: it takes only that from then on
//   a labelled one + shears                       the label comes off (it's lost); the shears stay in the grid
public class PouchLabelRecipe extends CustomRecipe
{
    public static final PouchLabelRecipe INSTANCE = new PouchLabelRecipe();

    @Override
    public boolean matches(CraftingInput input, Level level)
    {
        return !assemble(input).isEmpty();
    }

    @Override
    public ItemStack assemble(CraftingInput input)
    {
        ItemStack pouch = ItemStack.EMPTY, tool = ItemStack.EMPTY;
        for (int slot = 0; slot < input.size(); slot++) {
            ItemStack stack = input.getItem(slot);
            if (stack.isEmpty()) continue;
            if (DustPouchItem.is(stack) && pouch.isEmpty()) pouch = stack;
            else if ((stack.is(DustItemRegistry.JAR_LABEL.get()) || stack.getItem() instanceof ShearsItem) && tool.isEmpty()) tool = stack;
            else return ItemStack.EMPTY;
        }
        if (pouch.isEmpty() || tool.isEmpty()) return ItemStack.EMPTY;
        ItemStack result = pouch.copyWithCount(1);
        boolean labelled = DustPouchItem.label(pouch) != null;
        if (tool.getItem() instanceof ShearsItem) {
            if (!labelled) return ItemStack.EMPTY;
            result.remove(DustComponentDataRegistry.POUCH_LABEL.get());
            return result;
        }
        var dust = DustPouchItem.contents(pouch).dust();
        if (labelled || dust.size() != 1) return ItemStack.EMPTY;
        result.set(DustComponentDataRegistry.POUCH_LABEL.get(), dust.keySet().iterator().next());
        return result;
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input)
    {
        NonNullList<ItemStack> left = NonNullList.withSize(input.size(), ItemStack.EMPTY);
        for (int slot = 0; slot < input.size(); slot++) {
            if (input.getItem(slot).getItem() instanceof ShearsItem) left.set(slot, input.getItem(slot).copyWithCount(1));
        }
        return left;
    }

    @Override
    public RecipeSerializer<PouchLabelRecipe> getSerializer()
    {
        return DustRecipeRegistry.POUCH_LABEL.get();
    }
}
