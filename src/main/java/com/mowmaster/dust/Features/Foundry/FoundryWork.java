package com.mowmaster.dust.Features.Foundry;

import com.mowmaster.dust.DustConfig;
import com.mowmaster.dust.DustDataGen.DustTags;
import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.DustRegistries.DustRecipeRegistry;
import com.mowmaster.dust.Features.Crafting.ElementCraftingRecipe.ElementCost;
import com.mowmaster.dust.Features.DustComposition.DustElement;
import com.mowmaster.dust.Features.DustComposition.DustElements;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeMap;
import net.minecraft.world.item.crafting.RecipePropertySet;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

// What an Elemental Foundry does with each breath (FoundryBlockEntity): up to foundry.items_per_breath of the things
// waiting in it, first in first.
//   a foundry recipe (FoundryRecipe) whose things are all waiting, if there's the dust for it
//   smelting   anything a furnace, blast furnace or smoker smelts, for foundry.fire_per_item Fire dust each
//   Fracture   ores (#dust:foundry_ores) are broken up first, for foundry.fracture_per_ore dust each: what the ore's block
//              drops for a pickaxe with Fortune foundry.fortune_level. What comes out and smelts is smelted; the rest (gems,
//              coal, dust) comes out as it is
//   Air        for foundry.air_per_item dust each: foundry.nuggets_per_item nuggets more from every ore or raw metal
//              smelted (so from every piece an ore broke up into), and from every food (FoundryNuggets says which nugget).
//              A nugget is a ninth: something with no nugget of its own comes out twice that many ninths of the time
//   anything else goes straight through and out of the mouth
// Nothing at all happens without Fire dust: the foundry is out.
public final class FoundryWork
{
    // The foundry recipes in the order they're tried, for as long as the loaded recipes stay the same
    private record Sorted(RecipeMap from, List<FoundryRecipe> recipes) {}

    private static @Nullable Sorted sorted;

    private FoundryWork() {}

    // ---- what it can do something with ----

    // The foundry's own recipes, those taking the most elements first, then the most ingredients (then by id)
    public static List<FoundryRecipe> recipes(ServerLevel level)
    {
        RecipeMap map = level.recipeAccess().recipeMap();
        Sorted known = sorted;
        if (known != null && known.from() == map) return known.recipes();
        Collection<RecipeHolder<FoundryRecipe>> found = map.byType(DustRecipeRegistry.FOUNDRY_TYPE.get());
        List<FoundryRecipe> recipes = found.stream().sorted(
                Comparator.comparingInt((RecipeHolder<FoundryRecipe> holder) -> -holder.value().elements().size())
                        .thenComparingInt(holder -> -holder.value().ingredients().size())
                        .thenComparing(holder -> holder.id().identifier().toString())).map(RecipeHolder::value).toList();
        sorted = new Sorted(map, recipes);
        return recipes;
    }

    // Whether the foundry has a use for this (the rest only passes through). A client doesn't know the foundry's own recipes.
    public static boolean uses(Level level, ItemStack stack)
    {
        if (stack.isEmpty()) return false;
        return isOre(stack) || cooks(level, stack) || level instanceof ServerLevel server && isIngredient(server, stack);
    }

    // Whether one of the foundry's own recipes takes this
    private static boolean isIngredient(ServerLevel level, ItemStack stack)
    {
        for (FoundryRecipe recipe : recipes(level)) if (recipe.uses(stack)) return true;
        return false;
    }

    // Anything a furnace, blast furnace or smoker takes (RecipePropertySet: the items a kind of recipe takes, quick to ask)
    private static boolean cooks(Level level, ItemStack stack)
    {
        return level.recipeAccess().propertySet(RecipePropertySet.FURNACE_INPUT).test(stack)
                || level.recipeAccess().propertySet(RecipePropertySet.BLAST_FURNACE_INPUT).test(stack)
                || level.recipeAccess().propertySet(RecipePropertySet.SMOKER_INPUT).test(stack);
    }

    // An ore Fracture breaks up
    public static boolean isOre(ItemStack stack)
    {
        return stack.is(DustTags.Items.FOUNDRY_ORES) && stack.getItem() instanceof BlockItem;
    }

    // What Air gets more out of: ores, raw metal, food
    private static boolean isRich(ItemStack stack)
    {
        return stack.is(DustTags.Items.FOUNDRY_ORES) || stack.is(DustTags.Items.FOUNDRY_RAW_METALS) || stack.has(DataComponents.FOOD);
    }

    // The elements it wants on its tubes now: Fire, Air and Fracture, and what the recipes with something waiting take
    static Set<DustElement> wanted(ServerLevel level, FoundryBlockEntity foundry)
    {
        Set<DustElement> wanted = new java.util.LinkedHashSet<>(List.of(DustElements.FIRE, DustElements.AIR, DustElements.FRACTURE));
        for (FoundryRecipe recipe : recipes(level)) {
            if (recipe.elements().isEmpty()) continue;
            for (ItemStack stack : foundry.waiting()) {
                if (stack.isEmpty() || !recipe.uses(stack)) continue;
                recipe.elements().forEach(cost -> wanted.add(cost.element()));
                break;
            }
        }
        return wanted;
    }

    // The most of an element any recipe with something waiting takes at once (it has to be able to hold that much)
    static int mostNeeded(ServerLevel level, FoundryBlockEntity foundry, DustElement element)
    {
        int most = 0;
        for (FoundryRecipe recipe : recipes(level)) {
            for (ElementCost cost : recipe.elements()) {
                if (cost.element().equals(element) && cost.amount() > most && foundry.waiting().stream().anyMatch(stack -> !stack.isEmpty() && recipe.uses(stack))) most = cost.amount();
            }
        }
        return most;
    }

    private static boolean affords(FoundryBlockEntity foundry, FoundryRecipe recipe)
    {
        for (ElementCost cost : recipe.elements()) if (foundry.amount(cost.element()) < cost.amount()) return false;
        return true;
    }

    // The next thing it would work on, or an empty stack if there's nothing it can do now
    static ItemStack next(ServerLevel level, FoundryBlockEntity foundry)
    {
        if (foundry.amount(DustElements.FIRE) <= 0) return ItemStack.EMPTY;
        for (FoundryRecipe recipe : recipes(level)) {
            int[] taken = affords(foundry, recipe) ? recipe.take(foundry.waiting()) : null;
            if (taken == null) continue;
            for (int slot = 0; slot < taken.length; slot++) if (taken[slot] > 0) return foundry.waiting().get(slot).copyWithCount(1);
        }
        for (ItemStack stack : foundry.waiting()) {
            if (stack.isEmpty()) continue;
            if (cooks(level, stack) || (isOre(stack) && canBreak(foundry)) || !uses(level, stack)) return stack.copyWithCount(1);
        }
        return ItemStack.EMPTY;
    }

    // ---- a breath ----

    // Works through a breath's worth of what's waiting; what's made goes to its mouth (FoundryBlockEntity.made). True if it
    // did anything.
    static boolean breathe(ServerLevel level, FoundryBlockEntity foundry)
    {
        if (foundry.amount(DustElements.FIRE) <= 0) return false;
        int most = Math.max(1, DustConfig.number(DustConfig.FOUNDRY_ITEMS_PER_BREATH));
        int left = most;
        for (FoundryRecipe recipe : recipes(level)) {
            while (left > 0 && run(level, foundry, recipe)) left--;
        }
        for (int slot = 0; slot < foundry.waiting().size() && left > 0; slot++) {
            ItemStack stack = foundry.waiting().get(slot);
            if (stack.isEmpty()) continue;
            // An ore there was the Fracture for, and that didn't break up all the same
            boolean dud = false;
            if (isOre(stack)) {
                dud = canBreak(foundry);
                int broken = breakUp(level, foundry, slot, left);
                if (broken > 0) dud = false;
                left -= broken;
                stack = foundry.waiting().get(slot);
                if (stack.isEmpty() || left <= 0) continue;
            }
            Smelt smelt = smelting(level, stack);
            if (smelt != null) {
                int count = Math.min(Math.min(left, stack.getCount()), affordable(foundry, DustElements.FIRE, DustConfig.number(DustConfig.FOUNDRY_FIRE_PER_ITEM)));
                if (count <= 0) continue;
                boolean rich = isRich(stack);
                foundry.takeWaiting(slot, count);
                smelt(level, foundry, smelt, count, rich);
                left -= count;
            } else if (!uses(level, stack) || dud && !isIngredient(level, stack)) {
                // Nothing it can do with this: straight through and out
                foundry.made(stack.copy());
                foundry.takeWaiting(slot, stack.getCount());
                left--;
            }
        }
        return left < most;
    }

    // Runs a foundry recipe once, if everything for it is here
    private static boolean run(ServerLevel level, FoundryBlockEntity foundry, FoundryRecipe recipe)
    {
        int[] taken = affords(foundry, recipe) ? recipe.take(foundry.waiting()) : null;
        if (taken == null) return false;
        for (int slot = 0; slot < taken.length; slot++) {
            if (taken[slot] <= 0) continue;
            // An empty bucket and the like comes back out
            var remainder = foundry.waiting().get(slot).getCraftingRemainder();
            if (remainder != null) {
                ItemStack back = remainder.create();
                for (int i = 0; i < taken[slot]; i++) foundry.made(back.copy());
            }
            foundry.takeWaiting(slot, taken[slot]);
        }
        for (ElementCost cost : recipe.elements()) foundry.use(cost.element(), cost.amount());
        for (FoundryRecipe.Result result : recipe.results()) {
            if (result.chance() >= 1F || level.getRandom().nextFloat() < result.chance()) foundry.made(result.item().create());
        }
        foundry.addExperience(recipe.experience());
        return true;
    }

    // ---- smelting ----

    // What one of something smelts into, and its experience
    private record Smelt(ItemStack result, float experience) {}

    private static @Nullable Smelt smelting(ServerLevel level, ItemStack stack)
    {
        SingleRecipeInput input = new SingleRecipeInput(stack.copyWithCount(1));
        for (RecipeType<? extends AbstractCookingRecipe> type : List.of(RecipeType.SMELTING, RecipeType.BLASTING, RecipeType.SMOKING)) {
            Optional<? extends RecipeHolder<? extends AbstractCookingRecipe>> found = level.recipeAccess().getRecipeFor(type, input, level);
            if (found.isEmpty()) continue;
            ItemStack result = found.get().value().assemble(input);
            if (!result.isEmpty()) return new Smelt(result, found.get().value().experience());
        }
        return null;
    }

    // count of them smelted (their Fire dust used up), with Air's nuggets if they're rich
    private static void smelt(ServerLevel level, FoundryBlockEntity foundry, Smelt smelt, int count, boolean rich)
    {
        foundry.use(DustElements.FIRE, count * DustConfig.number(DustConfig.FOUNDRY_FIRE_PER_ITEM));
        foundry.made(smelt.result().copyWithCount(smelt.result().getCount() * count));
        foundry.addExperience(smelt.experience() * count);
        if (rich) enrich(level, foundry, smelt.result(), count);
    }

    // How many of something the dust it has of an element pays for (cost each; free: any number)
    private static int affordable(FoundryBlockEntity foundry, DustElement element, int cost)
    {
        return cost <= 0 ? Integer.MAX_VALUE : foundry.amount(element) / cost;
    }

    // Air's nuggets for count things that came out as result: nuggets_per_item each, or (no nugget for it) that many ninths of
    // another one, as a chance
    private static void enrich(ServerLevel level, FoundryBlockEntity foundry, ItemStack result, int count)
    {
        int cost = DustConfig.number(DustConfig.FOUNDRY_AIR_PER_ITEM), nuggets = DustConfig.number(DustConfig.FOUNDRY_NUGGETS);
        // Air has to be there, even when it costs nothing
        if (nuggets <= 0 || foundry.amount(DustElements.AIR) <= 0) return;
        int paid = Math.min(count, affordable(foundry, DustElements.AIR, cost));
        if (paid <= 0) return;
        foundry.use(DustElements.AIR, paid * cost);
        Item nugget = FoundryNuggets.of(result);
        if (nugget != null) {
            foundry.made(new ItemStack(nugget, paid * nuggets));
            return;
        }
        int more = 0;
        for (int i = 0; i < paid; i++) if (level.getRandom().nextFloat() < nuggets / 9F) more++;
        if (more > 0) foundry.made(result.copyWithCount(more));
    }

    // ---- breaking ores up ----

    private static boolean canBreak(FoundryBlockEntity foundry)
    {
        return foundry.amount(DustElements.FRACTURE) >= Math.max(1, DustConfig.number(DustConfig.FOUNDRY_FRACTURE_PER_ORE));
    }

    // Breaks up to most of the ores waiting in a slot; returns how many. Each one's drops are smelted if they can be (as far as
    // the Fire dust goes: what it can't pay for waits again), or come out as they are; Air enriches both.
    private static int breakUp(ServerLevel level, FoundryBlockEntity foundry, int slot, int most)
    {
        int broken = 0;
        ItemStack ore = foundry.waiting().get(slot).copyWithCount(1);
        if (!(ore.getItem() instanceof BlockItem item)) return 0;
        BlockState state = item.getBlock().defaultBlockState();
        ItemStack pickaxe = pickaxe(level);
        while (broken < most && canBreak(foundry) && ItemStack.isSameItem(foundry.waiting().get(slot), ore) && foundry.amount(DustElements.FIRE) > 0) {
            List<ItemStack> drops = Block.getDrops(state, level, foundry.getBlockPos(), null, null, pickaxe);
            // An ore that only drops itself (ancient debris) has nothing to break into: it's smelted whole
            if (drops.isEmpty() || drops.stream().allMatch(drop -> drop.is(ore.getItem()))) break;
            foundry.use(DustElements.FRACTURE, DustConfig.number(DustConfig.FOUNDRY_FRACTURE_PER_ORE));
            foundry.takeWaiting(slot, 1);
            foundry.addExperience(state.getExpDrop(level, foundry.getBlockPos(), null, null, pickaxe));
            broken++;
            for (ItemStack drop : drops) {
                if (drop.isEmpty()) continue;
                Smelt smelt = smelting(level, drop);
                if (smelt == null) {
                    foundry.made(drop.copy());
                    enrich(level, foundry, drop, drop.getCount());
                    continue;
                }
                int count = Math.min(drop.getCount(), affordable(foundry, DustElements.FIRE, DustConfig.number(DustConfig.FOUNDRY_FIRE_PER_ITEM)));
                if (count > 0) smelt(level, foundry, smelt, count, true);
                ItemStack rest = drop.copyWithCount(drop.getCount() - count);
                if (!rest.isEmpty()) {
                    rest.shrink(foundry.putIn(rest));
                    if (!rest.isEmpty()) foundry.made(rest);
                }
            }
        }
        return broken;
    }

    // What ores are broken with: a netherite pickaxe with Fortune (foundry.fortune_level)
    private static ItemStack pickaxe(ServerLevel level)
    {
        ItemStack pickaxe = new ItemStack(Items.NETHERITE_PICKAXE);
        int fortune = DustConfig.number(DustConfig.FOUNDRY_FORTUNE);
        if (fortune > 0) pickaxe.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.FORTUNE), fortune);
        return pickaxe;
    }
}
