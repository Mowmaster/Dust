package com.mowmaster.dust.Integration.jei;

import com.mowmaster.dust.Features.Golems.GolemMaterial;
import com.mowmaster.dust.Features.Golems.Golems;
import net.minecraft.network.chat.Component;

import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.DustRegistries.DustBlockRegistry;
import com.mowmaster.dust.DustRegistries.DustItemRegistry;
import com.mowmaster.dust.Features.Foundry.FoundryRecipe;
import com.mowmaster.dust.Features.Foundry.FoundryRecipes;
import com.mowmaster.dust.Features.Research.RecipeCatalog;
import com.mowmaster.dust.Features.Research.RecipeRecord;
import com.mowmaster.dust.Features.Research.Research;
import com.mowmaster.dust.Features.Research.ResearchData;
import com.mowmaster.dust.Features.Research.ResearchEntry;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.recipe.IRecipeManager;
import mezz.jei.api.recipe.types.IRecipeType;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

// Dust's JEI plugin (26.3 only; JEI is optional, and this class is only loaded by JEI). It adds two pages to JEI
// (ElementCrafterCategory): the Element Crafter's recipes, and Dust's own crafting table recipes (dust:dust_crafting,
// which JEI's crafting page doesn't know: the research tables...); a page for the Elemental Foundry's (FoundryCategory); and
// info pages for the Work Golems and the foundry (registerRecipes). Each recipe is shown only once the player may make it: a recipe that needs a research
// entry (a Research tab discovery, RecipeCatalog.lockOf) shows once that's unlocked; the rest always show.
// Clients don't get recipes in 26.x, so the recipes are the research book's (RecipeCatalog, sent to every client when
// they join and when datapacks reload). Once a second (and when JEI starts) it adds any new ones, and hides or shows
// each as the player's research changes.
// Nothing here may be referenced from the rest of the mod: without JEI its classes don't exist. So it subscribes to the
// client tick itself (addListener) rather than with @EventBusSubscriber, which would load it whether JEI is there or not.
@JeiPlugin
public class DustJeiPlugin implements IModPlugin
{
    private static final Identifier UID = Identifier.fromNamespaceAndPath(DustReferences.MODID, "jei");
    private static final int REFRESH_TICKS = 20;

    private static @Nullable IJeiRuntime runtime;
    private static boolean listening;
    // The recipes given to JEI on each page, and those of them hidden now
    private static final java.util.Map<IRecipeType<RecipeRecord>, Set<RecipeRecord>> ADDED = new java.util.HashMap<>();
    private static final java.util.Map<IRecipeType<RecipeRecord>, Set<RecipeRecord>> HIDDEN = new java.util.HashMap<>();
    // The Elemental Foundry's recipes JEI has now (FoundryRecipes.known)
    private static List<FoundryRecipe> foundry = List.of();
    private static int ticks;

    @Override
    public Identifier getPluginUid()
    {
        return UID;
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration)
    {
        registration.addRecipeCategories(ElementCrafterCategory.elementCrafter(registration.getJeiHelpers().getGuiHelper()),
                ElementCrafterCategory.dustCrafting(registration.getJeiHelpers().getGuiHelper()),
                new FoundryCategory(registration.getJeiHelpers().getGuiHelper()));
    }

    // JEI keeps its item list off the Void Sack's trash slot
    @Override
    public void registerGuiHandlers(mezz.jei.api.registration.IGuiHandlerRegistration registration)
    {
        registration.addGlobalGuiHandler(new mezz.jei.api.gui.handlers.IGlobalGuiHandler()
        {
            @Override
            public java.util.Collection<net.minecraft.client.renderer.Rect2i> getGuiExtraAreas()
            {
                net.minecraft.client.gui.screens.Screen screen = Minecraft.getInstance().gui.screen();
                int[] area = screen == null ? null : com.mowmaster.dust.Features.VoidPots.Client.TrashSlotClient.tabArea(screen);
                return area == null ? List.of() : List.of(new net.minecraft.client.renderer.Rect2i(area[0], area[1], area[2], area[3]));
            }
        });
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration)
    {
        registration.addCraftingStation(ElementCrafterCategory.TYPE, DustBlockRegistry.ELEMENT_CRAFTER.get());
        registration.addCraftingStation(ElementCrafterCategory.DUST_CRAFTING, net.minecraft.world.level.block.Blocks.CRAFTING_TABLE);
        // The Elemental Foundry, by its heart: its own recipes, and all that furnaces, blast furnaces and smokers do
        registration.addCraftingStation(FoundryCategory.TYPE, DustBlockRegistry.FOUNDRY_HEART.get());
        registration.addCraftingStation(mezz.jei.api.constants.RecipeTypes.SMELTING, DustBlockRegistry.FOUNDRY_HEART.get());
        registration.addCraftingStation(mezz.jei.api.constants.RecipeTypes.BLASTING, DustBlockRegistry.FOUNDRY_HEART.get());
        registration.addCraftingStation(mezz.jei.api.constants.RecipeTypes.SMOKING, DustBlockRegistry.FOUNDRY_HEART.get());
    }

    // Info pages (JEI's "i" tab) for the Work Golems: each golem's stats and trait, each rune's job and settings, each
    // accessory, the core, wand and ledger (the words are the lang file's, so they follow the player's language)
    @Override
    public void registerRecipes(mezz.jei.api.registration.IRecipeRegistration registration)
    {
        Golems.ITEMS.forEach((material, item) -> registration.addItemStackInfo(new net.minecraft.world.item.ItemStack(item.get()),
                Component.translatable("dust.jei.golem.stats", (int) material.maxHealth, Math.round(material.speed / GolemMaterial.WOOD.speed * 100), material.slots,
                        material.fuel().name()),
                Component.translatable("dust.jei.golem." + material.id),
                Component.translatable("dust.jei.golem.common")));
        Golems.RUNES.forEach((type, item) -> registration.addItemStackInfo(new net.minecraft.world.item.ItemStack(item.get()),
                Component.translatable("dust.rune." + type.id + ".desc"),
                Component.translatable("dust.jei.rune.common")));
        Golems.ACCESSORIES.forEach((accessory, item) -> registration.addItemStackInfo(new net.minecraft.world.item.ItemStack(item.get()),
                Component.translatable("dust.golem_accessory." + accessory.id + ".desc"),
                Component.translatable("dust.golem_accessory.use")));
        registration.addItemStackInfo(new net.minecraft.world.item.ItemStack(Golems.CORE.get()), Component.translatable("dust.jei.core"));
        registration.addItemStackInfo(new net.minecraft.world.item.ItemStack(Golems.WAND.get()), Component.translatable("dust.jei.wand"),
                Component.translatable("dust.jei.wand.settings"), Component.translatable("dust.jei.wand.golems"));
        registration.addItemStackInfo(new net.minecraft.world.item.ItemStack(Golems.LEDGER.get()), Component.translatable("dust.jei.ledger"),
                Component.translatable("dust.jei.ledger.groups"));
        // The Elemental Foundry, and the nuggets it gets out of meat
        registration.addItemStackInfo(new net.minecraft.world.item.ItemStack(DustBlockRegistry.FOUNDRY_HEART.get()), Component.translatable("dust.jei.foundry.1"),
                Component.translatable("dust.jei.foundry.2"), Component.translatable("dust.jei.foundry.3"));
        for (var nugget : List.of(DustItemRegistry.BEEF_NUGGET, DustItemRegistry.PORK_NUGGET, DustItemRegistry.CHICKEN_NUGGET, DustItemRegistry.MUTTON_NUGGET,
                DustItemRegistry.RABBIT_NUGGET, DustItemRegistry.FISH_NUGGET)) {
            registration.addItemStackInfo(new net.minecraft.world.item.ItemStack(nugget.get()), Component.translatable("dust.jei.food_nugget"));
        }
    }

    // The recipes themselves are added once JEI is running (refresh): the catalog may arrive before or after JEI starts
    @Override
    public void onRuntimeAvailable(IJeiRuntime jeiRuntime)
    {
        runtime = jeiRuntime;
        ADDED.clear();
        HIDDEN.clear();
        foundry = List.of();
        if (!listening) {
            listening = true;
            NeoForge.EVENT_BUS.addListener(DustJeiPlugin::onClientTick);
        }
        refresh();
    }

    @Override
    public void onRuntimeUnavailable()
    {
        runtime = null;
        ADDED.clear();
        HIDDEN.clear();
    }

    private static void onClientTick(ClientTickEvent.Post event)
    {
        if (++ticks % REFRESH_TICKS == 0) refresh();
    }

    // Adds the catalog's new recipes to each page, then hides the locked ones and shows the unlocked ones
    private static void refresh()
    {
        IJeiRuntime jei = runtime;
        Player player = Minecraft.getInstance().player;
        if (jei == null || player == null) return;
        Identifier crafter = BuiltInRegistries.ITEM.getKey(DustBlockRegistry.ELEMENT_CRAFTER.get().asItem());
        ResearchData research = Research.get(player);
        refresh(jei.getRecipeManager(), research, ElementCrafterCategory.TYPE, recipe -> recipe.station().filter(crafter::equals).isPresent());
        refresh(jei.getRecipeManager(), research, ElementCrafterCategory.DUST_CRAFTING, RecipeCatalog::isDustTableRecipe);
        // The foundry's: new ones for old whenever datapacks have been loaded again
        List<FoundryRecipe> known = FoundryRecipes.known();
        if (known != foundry) {
            if (!foundry.isEmpty()) jei.getRecipeManager().hideRecipes(FoundryCategory.TYPE, foundry);
            if (!known.isEmpty()) jei.getRecipeManager().addRecipes(FoundryCategory.TYPE, known);
            foundry = known;
        }
    }

    private static void refresh(IRecipeManager recipes, ResearchData research, IRecipeType<RecipeRecord> type, java.util.function.Predicate<RecipeRecord> onPage)
    {
        Set<RecipeRecord> current = new HashSet<>();
        for (List<RecipeRecord> list : RecipeCatalog.all().values()) {
            for (RecipeRecord recipe : list) {
                if (onPage.test(recipe)) current.add(recipe);
            }
        }
        Set<RecipeRecord> added = ADDED.computeIfAbsent(type, key -> new HashSet<>());
        Set<RecipeRecord> hidden = HIDDEN.computeIfAbsent(type, key -> new HashSet<>());
        List<RecipeRecord> fresh = current.stream().filter(recipe -> !added.contains(recipe)).toList();
        if (!fresh.isEmpty()) {
            recipes.addRecipes(type, fresh);
            added.addAll(fresh);
        }
        List<RecipeRecord> hide = new ArrayList<>();
        List<RecipeRecord> show = new ArrayList<>();
        for (RecipeRecord recipe : added) {
            // Gone from the catalog (a datapack reload took it away): hidden for good
            boolean visible = current.contains(recipe) && unlocked(research, recipe);
            if (!visible && !hidden.contains(recipe)) hide.add(recipe);
            else if (visible && hidden.contains(recipe)) show.add(recipe);
        }
        if (!hide.isEmpty()) {
            recipes.hideRecipes(type, hide);
            hidden.addAll(hide);
        }
        if (!show.isEmpty()) {
            recipes.unhideRecipes(type, show);
            show.forEach(hidden::remove);
        }
    }

    // Whether the player may make the recipe: it needs no research, or they've unlocked the entry it needs (a Research
    // tab discovery: all of them count while DustConfig.ALL_RESEARCH_UNLOCKED is on)
    private static boolean unlocked(ResearchData research, RecipeRecord recipe)
    {
        return RecipeCatalog.lockOf(recipe).map(key -> {
            ResearchEntry entry = Research.byKey(key.tab(), key.entry());
            return entry != null && research.has(entry);
        }).orElse(true);
    }
}
