package com.mowmaster.dust.Features.Foundry.Client;

import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.DustRegistries.DustRecipeRegistry;
import com.mowmaster.dust.Features.Foundry.FoundryRecipes;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RecipesReceivedEvent;

// The recipes the server sent (only the kinds mods asked for: FoundryRecipes)
@EventBusSubscriber(modid = DustReferences.MODID, value = Dist.CLIENT)
public final class FoundryRecipesReceived
{
    private FoundryRecipesReceived() {}

    @SubscribeEvent
    public static void onRecipes(RecipesReceivedEvent event)
    {
        FoundryRecipes.received(event.getRecipeMap().byType(DustRecipeRegistry.FOUNDRY_TYPE.get()).stream().map(RecipeHolder::value).toList());
    }
}
