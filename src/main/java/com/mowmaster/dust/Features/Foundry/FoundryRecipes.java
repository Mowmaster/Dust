package com.mowmaster.dust.Features.Foundry;

import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.DustRegistries.DustRecipeRegistry;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;

import java.util.List;

// The Elemental Foundry's recipes on clients, for recipe viewers (Integration/jei). Clients aren't sent recipes any more unless a
// mod asks for it: this asks for the foundry's, each time datapacks load and for each player who joins
// (Client/FoundryRecipesReceived keeps what arrives).
@EventBusSubscriber(modid = DustReferences.MODID)
public final class FoundryRecipes
{
    // As last received (a new list each time). volatile: every thread sees the newest.
    private static volatile List<FoundryRecipe> known = List.of();

    private FoundryRecipes() {}

    public static List<FoundryRecipe> known()
    {
        return known;
    }

    public static void received(List<FoundryRecipe> recipes)
    {
        known = List.copyOf(recipes);
    }

    @SubscribeEvent
    public static void onDatapackSync(OnDatapackSyncEvent event)
    {
        event.sendRecipes(DustRecipeRegistry.FOUNDRY_TYPE.get());
    }
}
