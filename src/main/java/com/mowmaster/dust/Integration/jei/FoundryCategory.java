package com.mowmaster.dust.Integration.jei;

import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.DustRegistries.DustBlockRegistry;
import com.mowmaster.dust.Features.Crafting.ElementCraftingRecipe.ElementCost;
import com.mowmaster.dust.Features.DustComposition.ElementNames;
import com.mowmaster.dust.Features.Foundry.FoundryRecipe;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.recipe.types.IRecipeType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.crafting.SizedIngredient;

import java.util.List;

// JEI's page for the Elemental Foundry's own recipes (FoundryRecipe; 26.3 only, with JEI installed: DustJeiPlugin): what goes
// in on the left, what comes out on the right (with how often, for something that only sometimes does), and the dust it takes
// underneath. What the foundry smelts as a furnace does is on JEI's own smelting pages, where the foundry is listed as well.
public class FoundryCategory implements IRecipeCategory<FoundryRecipe>
{
    public static final IRecipeType<FoundryRecipe> TYPE = IRecipeType.create(DustReferences.MODID, "foundry", FoundryRecipe.class);

    private static final int ACROSS = 3, ROWS = 2, SLOT = 18;
    private static final int WIDTH = ACROSS * SLOT * 2 + 40;
    private static final int HEIGHT = ROWS * SLOT + 14;
    private static final int OUTPUT_X = ACROSS * SLOT + 40;

    private final IDrawable icon;
    private final IDrawable arrow;

    public FoundryCategory(IGuiHelper guiHelper)
    {
        this.icon = guiHelper.createDrawableItemLike(DustBlockRegistry.FOUNDRY_HEART.get());
        this.arrow = guiHelper.getRecipeArrow();
    }

    @Override
    public IRecipeType<FoundryRecipe> getRecipeType()
    {
        return TYPE;
    }

    @Override
    public Component getTitle()
    {
        return Component.translatable("jei.dust.foundry");
    }

    @Override
    public int getWidth()
    {
        return WIDTH;
    }

    @Override
    public int getHeight()
    {
        return HEIGHT;
    }

    @Override
    public IDrawable getIcon()
    {
        return icon;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, FoundryRecipe recipe, IFocusGroup focuses)
    {
        List<SizedIngredient> in = recipe.ingredients();
        for (int i = 0; i < in.size(); i++) {
            int count = in.get(i).count();
            List<ItemStack> any = in.get(i).ingredient().items().map(item -> new ItemStack(item, count)).toList();
            builder.addInputSlot(across(i, in.size()), down(i, in.size())).setStandardSlotBackground().addItemStacks(any);
        }
        List<FoundryRecipe.Result> out = recipe.results();
        for (int i = 0; i < out.size(); i++) {
            FoundryRecipe.Result result = out.get(i);
            var slot = builder.addOutputSlot(OUTPUT_X + across(i, out.size()), down(i, out.size())).setStandardSlotBackground().add(result.item());
            if (result.chance() < 1F) slot.addRichTooltipCallback((view, tooltip) -> tooltip.add(Component.translatable("jei.dust.chance", percent(result.chance()))));
        }
    }

    // The i-th of so many slots, three to a row, in the middle of the space for them
    private static int across(int i, int count)
    {
        int inRow = Math.min(ACROSS, count - i / ACROSS * ACROSS);
        return (ACROSS - inRow) * SLOT / 2 + i % ACROSS * SLOT + 1;
    }

    private static int down(int i, int count)
    {
        int rows = Math.min(ROWS, (count + ACROSS - 1) / ACROSS);
        return (ROWS - rows) * SLOT / 2 + i / ACROSS * SLOT + 1;
    }

    // "12.5", "50"
    private static String percent(float chance)
    {
        float percent = Math.round(chance * 1000F) / 10F;
        return percent == (int) percent ? String.valueOf((int) percent) : String.valueOf(percent);
    }

    @Override
    public void draw(FoundryRecipe recipe, IRecipeSlotsView slots, GuiGraphicsExtractor graphics, double mouseX, double mouseY)
    {
        arrow.draw(graphics, ACROSS * SLOT + 8, ROWS * SLOT / 2 - 8);
        Font font = Minecraft.getInstance().font;
        Component costs = Component.empty();
        for (ElementCost cost : recipe.elements()) costs = Component.empty().append(costs).append(" ").append(ElementNames.compact(cost.element(), cost.amount()));
        graphics.text(font, costs, (WIDTH - font.width(costs)) / 2, ROWS * SLOT + 4, 0xFF404040, false);
    }
}
