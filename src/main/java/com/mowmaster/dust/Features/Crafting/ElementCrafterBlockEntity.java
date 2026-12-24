package com.mowmaster.dust.Features.Crafting;

import com.mojang.serialization.Codec;
import com.mowmaster.dust.DustRegistries.DustBlockEntityRegistry;
import com.mowmaster.dust.DustRegistries.DustRecipeRegistry;
import com.mowmaster.dust.Features.DustComposition.CrystalElements;
import com.mowmaster.dust.Features.DustComposition.DustElement;
import com.mowmaster.dust.Features.DustComposition.DustElements;
import com.mowmaster.mowlib.slots.IModelSlots;
import com.mowmaster.mowlib.slots.ModelSlot;
import com.mowmaster.mowlib.blockentity.CBSyncedBlockEntity;
import com.mowmaster.mowlib.ghost.GhostItem;
import com.mowmaster.mowlib.storage.StorageInteractions;
import com.mowmaster.mowlib.tint.CBTintData;
import com.mowmaster.mowlib.tint.ITintHolder;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

// The Element Crafter: a 3x3 grid of items on top and four jars of element dust round it.
//   grid       each cell holds a stack (right-click a cell to put items in, left-click a filled one to take them out)
//   jars       each holds up to 1000 dust of one element. The first dust put in sets the jar's element (its lid takes
//              that colour); it keeps it when empty, so only that element goes back in, until it's cleared (sneak +
//              right-click the empty jar with an empty hand). Dust is pushed in as into a Dust Jar (IDustHolder: tubes,
//              machines); left-click / sneak + left-click takes it into the player's dust store as from a Dust Jar
//   result     whenever the grid changes, the matching element crafting recipe's result is worked out here (the
//              server has the recipes, clients don't) and sent to clients as a ghost item over the grid, with what it
//              takes from the jars underneath (red if the jars are short)
//   crafting   left-click the crafter (not a filled cell): crafts once; sneaking, as many as make a stack
//   colours    dyed with MowLib's dyes (ElementCrafterBlock is an IColorableBlock), kept in a CBTintData: one colour
//              for the slabs and posts. Also the lids: getTint hands the model every tint index's colour (Client: MowLib's
//              CBBlockEntityTintSource asks this for each one).
// What's saved is also what clients get (CBSyncedBlockEntity): the jars for the lid colours, the grid, the ghost and
// the dye colours.
public class ElementCrafterBlockEntity extends CBSyncedBlockEntity implements IModelSlots, ITintHolder, com.mowmaster.dust.Features.DustStorage.IDustHolder
{
    private static final int WHITE = 0xFFFFFF;

    // The dye colours (MowLib keeps per-region colours, saving and the item's dyed_color in this)
    private final CBTintData tints = new CBTintData(this, ElementCrafterBlock.DYE_REGIONS);
    // One jar: its element (null: none set yet / cleared) and how much dust is in it
    private final @Nullable DustElement[] jarElements = new DustElement[ElementCrafterLayout.JARS];
    private final int[] jarAmounts = new int[ElementCrafterLayout.JARS];
    private final ItemStack[] grid = new ItemStack[ElementCrafterLayout.CELLS];
    // The result shown over the grid: none, or one ghost
    private List<GhostItem> ghosts = List.of();

    public ElementCrafterBlockEntity(BlockPos pos, BlockState state)
    {
        super(DustBlockEntityRegistry.ELEMENT_CRAFTER.get(), pos, state);
        Arrays.fill(grid, ItemStack.EMPTY);
    }

    // ---- clicking (ModelSlotInteractions) ----

    @Override
    public List<ModelSlot> slots()
    {
        List<ModelSlot> slots = new ArrayList<>();
        // A player's right-click puts one item of the held stack in; sneaking, the whole stack (ElementCrafterBlock lets a
        // sneak reach the cell). Automation puts in what it's given.
        for (int i = 0; i < ElementCrafterLayout.CELLS; i++) {
            final int cell = i;
            ModelSlot stackSlot = ModelSlot.ofStack(ElementCrafterLayout.cell(cell), stack -> true, 64,
                    () -> grid[cell], stack -> grid[cell] = stack, this::gridChanged);
            slots.add(new ModelSlot(stackSlot.area(), stackSlot.accepts(),
                    (stack, player) -> stackSlot.inserter().insert(player != null && !player.isShiftKeyDown() ? stack.copyWithCount(1) : stack, player),
                    stackSlot.contents(), stackSlot.extractor(), stackSlot.role(), stackSlot.limit()));
        }
        // The jars take their element's dust; left-clicking one takes dust into the player's store (ElementCrafterBlock),
        // not items, so contents is empty
        for (int i = 0; i < ElementCrafterLayout.JARS; i++) {
            final int jar = i;
            slots.add(new ModelSlot(ElementCrafterLayout.jar(jar), stack -> canFill(jar, stack),
                    (stack, player) -> fill(jar, stack), () -> ItemStack.EMPTY, max -> ItemStack.EMPTY));
        }
        return slots;
    }

    public ItemStack getCell(int cell)
    {
        return grid[cell];
    }

    public List<GhostItem> getGhosts()
    {
        return ghosts;
    }

    public boolean hasResult()
    {
        return !ghosts.isEmpty();
    }

    // ---- colours (ITintHolder) ----

    @Override
    public int getColor(int region)
    {
        return tints.getColor(region);
    }

    @Override
    public void setColor(int region, int color)
    {
        tints.setColor(region, color);
    }

    // The colour (0xRRGGBB) for a model tint index: the dye colour for the slabs and posts (both region 0; white
    // undyed), the jar's element colour for a lid (white with none set)
    @Override
    public int getTint(int tintIndex)
    {
        if (tintIndex < ElementCrafterBlock.FIRST_LID) return tints.getTint(0);
        int jar = tintIndex - ElementCrafterBlock.FIRST_LID;
        if (jar >= ElementCrafterLayout.JARS || jarElements[jar] == null) return WHITE;
        return jarElements[jar].color() & 0xFFFFFF;
    }

    // ---- jars ----

    public @Nullable DustElement jarElement(int jar)
    {
        return jarElements[jar];
    }

    public int jarAmount(int jar)
    {
        return jarAmounts[jar];
    }

    // Element dust, of the jar's element (or any element if it has none set), while it has room
    public boolean canFill(int jar, ItemStack stack)
    {
        DustElement element = CrystalElements.ofDust(stack);
        return element != null && (jarElements[jar] == null || jarElements[jar] == element) && jarAmounts[jar] < ElementCrafterLayout.JAR_CAPACITY;
    }

    // Puts as much of the stack in as fits (each dust item is one dust); returns how many went in
    public int fill(int jar, ItemStack stack)
    {
        if (!canFill(jar, stack)) return 0;
        int moved = Math.min(stack.getCount(), ElementCrafterLayout.JAR_CAPACITY - jarAmounts[jar]);
        jarElements[jar] = CrystalElements.ofDust(stack);
        jarAmounts[jar] += moved;
        jarsChanged();
        return moved;
    }

    // Up to amount of this element into the jar (it must be set to it, or unset: then it's set); returns how much went
    // in. simulate: only work it out.
    public int insert(int jar, DustElement element, int amount, boolean simulate)
    {
        if (amount <= 0 || (jarElements[jar] != null && jarElements[jar] != element)) return 0;
        int moved = Math.min(amount, ElementCrafterLayout.JAR_CAPACITY - jarAmounts[jar]);
        if (moved <= 0 || simulate) return Math.max(0, moved);
        jarElements[jar] = element;
        jarAmounts[jar] += moved;
        jarsChanged();
        return moved;
    }

    // The player's dust store of the jar's element into it, as much as fits (server). An unset jar takes the first
    // element they carry that no other jar is set to (else the first they carry). Returns how much went in.
    public int pourFromStore(int jar, Player player)
    {
        DustElement element = jarElements[jar];
        if (element == null) {
            java.util.Set<DustElement> carried = com.mowmaster.dust.Features.Magic.PlayerMagicHelper.carriedDust(player).keySet();
            element = carried.stream().filter(e -> com.mowmaster.dust.Features.Magic.PlayerMagicHelper.dust(player, e) > 0 && !jarSetTo(e)).findFirst()
                    .orElse(carried.stream().filter(e -> com.mowmaster.dust.Features.Magic.PlayerMagicHelper.dust(player, e) > 0).findFirst().orElse(null));
            if (element == null) return 0;
        }
        int fits = insert(jar, element, com.mowmaster.dust.Features.Magic.PlayerMagicHelper.dust(player, element), true);
        if (fits <= 0) return 0;
        int moved = com.mowmaster.dust.Features.Magic.PlayerMagicHelper.removeDust(player, element, fits, false);
        return insert(jar, element, moved, false);
    }

    private boolean jarSetTo(DustElement element)
    {
        for (DustElement set : jarElements) if (set == element) return true;
        return false;
    }

    // ---- Glass Dust Tubes and machines (IDustHolder) ----
    // Like a Dust Jar, dust is pushed in (tubes pulling from a jar, the apparatus, the Dust Grinder, a Dust Collector...);
    // the crafter never draws any itself. Unlike a jar, machines don't draw it back out: what's in the jars is for crafting
    // (dustAmount and extractDust are 0 to the network): only a player (left-click a jar) or a tube with redstone on its end
    // against the crafter (DustTubeBlock pulling: takeFromJar) takes it out.

    // Into the jars set to this element (as far as they have room); if none is set to it, into the first unset jar
    // (which takes the element), so pushed dust never spreads one element over several jars
    @Override
    public int insertDust(DustElement element, int amount, boolean simulate)
    {
        if (amount <= 0) return 0;
        int target = -1;
        int left = amount;
        for (int jar = 0; jar < ElementCrafterLayout.JARS && left > 0; jar++) {
            if (jarElements[jar] != element) continue;
            target = jar;
            int moved = Math.min(left, ElementCrafterLayout.JAR_CAPACITY - jarAmounts[jar]);
            if (moved <= 0) continue;
            if (!simulate) jarAmounts[jar] += moved;
            left -= moved;
        }
        if (target < 0) {
            for (int jar = 0; jar < ElementCrafterLayout.JARS; jar++) {
                if (jarElements[jar] != null) continue;
                int moved = Math.min(left, ElementCrafterLayout.JAR_CAPACITY - jarAmounts[jar]);
                if (moved > 0 && !simulate) {
                    jarElements[jar] = element;
                    jarAmounts[jar] += moved;
                }
                left -= Math.max(0, moved);
                break;
            }
        }
        if (!simulate && left < amount) jarsChanged();
        return amount - left;
    }

    @Override
    public int dustAmount(DustElement element)
    {
        return 0;
    }

    @Override
    public int extractDust(DustElement element, int amount, boolean simulate)
    {
        return 0;
    }

    // Tubes fill it before an unset store when a jar here is set to the element and has room
    @Override
    public boolean prefersDust(DustElement element)
    {
        for (int jar = 0; jar < ElementCrafterLayout.JARS; jar++) {
            if (jarElements[jar] == element && jarAmounts[jar] < ElementCrafterLayout.JAR_CAPACITY) return true;
        }
        return false;
    }

    // Not from above: that's the grid
    @Override
    public boolean takesDustFrom(net.minecraft.core.Direction side)
    {
        return side != net.minecraft.core.Direction.UP;
    }

    // A tube with redstone on its end against the crafter pulls out of its jars (DustTubeBlock): takes up to amount out of
    // this jar (it keeps its element); returns how much came out
    public int takeFromJar(int jar, int amount)
    {
        int taken = Math.min(amount, jarAmounts[jar]);
        if (taken <= 0) return 0;
        jarAmounts[jar] -= taken;
        jarsChanged();
        return taken;
    }

    // Left-click a jar: as a Dust Jar, percent of how much of an element the player can carry (at least minimum, as far
    // as the jar holds that much and their store has room) into their dust store (server). False if the jar is empty.
    public boolean takeIntoStore(int jar, Player player, int percent, int minimum)
    {
        DustElement element = jarElements[jar];
        if (element == null || jarAmounts[jar] <= 0) return false;
        int wanted = Math.max(minimum, com.mowmaster.dust.Features.Magic.PlayerMagicHelper.dustCap(player, element) * percent / 100);
        int fits = com.mowmaster.dust.Features.Magic.PlayerMagicHelper.addDust(player, element, Math.min(wanted, jarAmounts[jar]), true);
        if (fits <= 0) {
            player.sendOverlayMessage(Component.translatable("dust.dust_jar.full_store", com.mowmaster.dust.Features.DustComposition.ElementNames.forViewer(element, player)));
            return true;
        }
        jarAmounts[jar] -= fits;
        com.mowmaster.dust.Features.Magic.PlayerMagicHelper.addDust(player, element, fits, false);
        jarsChanged();
        if (level != null) level.playSound(null, worldPosition, SoundEvents.SAND_BREAK, SoundSource.BLOCKS, 0.6F, 1.4F);
        player.sendOverlayMessage(Component.translatable("dust.element_crafter.jar_contents",
                jarAmounts[jar], ElementCrafterLayout.JAR_CAPACITY, com.mowmaster.dust.Features.DustComposition.ElementNames.forViewer(element, player)));
        return true;
    }

    // Clears an empty jar's element (its lid goes back to plain); false if it has dust in it or no element anyway
    public boolean clearJar(int jar)
    {
        if (jarAmounts[jar] > 0 || jarElements[jar] == null) return false;
        jarElements[jar] = null;
        jarsChanged();
        return true;
    }

    // How much of this element all the jars hold together (two jars can share an element: both count)
    public int dustOf(DustElement element)
    {
        int total = 0;
        for (int jar = 0; jar < ElementCrafterLayout.JARS; jar++) {
            if (jarElements[jar] == element) total += jarAmounts[jar];
        }
        return total;
    }

    private boolean hasCosts(ElementCraftingRecipe recipe)
    {
        for (ElementCraftingRecipe.ElementCost cost : recipe.elements()) {
            if (dustOf(cost.element()) < cost.amount()) return false;
        }
        return true;
    }

    // Takes the recipe's dust from the jars (the jars keep their element when they run dry)
    // Takes this much of an element from the jars, if they hold that much together (a permanent rune paying its
    // dust: RuneBlockEntity). False, taking nothing, if they don't.
    public boolean takeDust(DustElement element, int amount)
    {
        if (dustOf(element) < amount) return false;
        int left = amount;
        for (int jar = 0; jar < ElementCrafterLayout.JARS && left > 0; jar++) {
            if (jarElements[jar] != element) continue;
            int taken = Math.min(left, jarAmounts[jar]);
            jarAmounts[jar] -= taken;
            left -= taken;
        }
        jarsChanged();
        return true;
    }

    private void takeCosts(ElementCraftingRecipe recipe)
    {
        for (ElementCraftingRecipe.ElementCost cost : recipe.elements()) {
            int left = cost.amount();
            for (int jar = 0; jar < ElementCrafterLayout.JARS && left > 0; jar++) {
                if (jarElements[jar] != cost.element()) continue;
                int taken = Math.min(left, jarAmounts[jar]);
                jarAmounts[jar] -= taken;
                left -= taken;
            }
        }
    }

    // ---- the recipe and its result ----

    private CraftingInput input()
    {
        return CraftingInput.of(3, 3, Arrays.asList(grid));
    }

    // The recipe for the grid. Several can share the same grid (the pylons: one pattern, a different element each), so of
    // those that match, the one the jars can pay for; if none can be paid for, the one the jars come nearest to paying
    // (most of its dust there). When the jars can pay for several, the one using the most kinds of dust, then the most
    // dust: Motion and Tool in the jars means the Use rune, not the Carry rune (Motion alone). Ties: by recipe id, so the
    // same one always wins.
    private Optional<RecipeHolder<ElementCraftingRecipe>> findRecipe(ServerLevel level)
    {
        CraftingInput input = input();
        @Nullable RecipeHolder<ElementCraftingRecipe> best = null;
        double bestScore = -1;
        // recipeAccess(): the server's RecipeManager; recipeMap().byType: every element crafting recipe
        for (RecipeHolder<ElementCraftingRecipe> holder : level.recipeAccess().recipeMap().byType(DustRecipeRegistry.ELEMENT_CRAFTING_TYPE.get())) {
            if (!holder.value().matches(input, level)) continue;
            double score = paidShare(holder.value());
            int better = Double.compare(score, bestScore);
            if (better == 0 && best != null) better = Integer.compare(holder.value().elements().size(), best.value().elements().size());
            if (better == 0 && best != null) better = Integer.compare(totalCost(holder.value()), totalCost(best.value()));
            if (better == 0 && best != null) better = best.id().toString().compareTo(holder.id().toString());
            if (better > 0) {
                best = holder;
                bestScore = score;
            }
        }
        return Optional.ofNullable(best);
    }

    private static int totalCost(ElementCraftingRecipe recipe)
    {
        return recipe.elements().stream().mapToInt(ElementCraftingRecipe.ElementCost::amount).sum();
    }

    // How much of a recipe's dust the jars hold, 0 to 1 (1: all of it, or it needs none)
    private double paidShare(ElementCraftingRecipe recipe)
    {
        if (recipe.elements().isEmpty()) return 1;
        double share = 0;
        for (ElementCraftingRecipe.ElementCost cost : recipe.elements()) {
            share += cost.amount() <= 0 ? 1 : Math.min(1.0, dustOf(cost.element()) / (double) cost.amount());
        }
        return share / recipe.elements().size();
    }

    // Works the result out again and sends it to clients if it changed (server only)
    private void updateResult()
    {
        if (!(level instanceof ServerLevel serverLevel)) return;
        List<GhostItem> now = findRecipe(serverLevel).map(holder -> List.of(ghostFor(holder.value()))).orElse(List.of());
        if (!GhostItem.same(ghosts, now)) ghosts = now;
    }

    // The result over the grid: its name (with the count when more than one) and, below, the dust it uses
    private GhostItem ghostFor(ElementCraftingRecipe recipe)
    {
        ItemStack result = recipe.assemble(input());
        Component label = result.getCount() > 1
                ? Component.literal(result.getCount() + " x ").append(result.getHoverName())
                : result.getHoverName();
        Optional<Component> below = Optional.empty();
        if (!recipe.elements().isEmpty()) {
            MutableComponent costs = Component.empty();
            for (int i = 0; i < recipe.elements().size(); i++) {
                ElementCraftingRecipe.ElementCost cost = recipe.elements().get(i);
                if (i > 0) costs.append(Component.literal("  "));
                boolean enough = dustOf(cost.element()) >= cost.amount();
                // [icon]100, red while the jars hold less
                costs.append(com.mowmaster.dust.Features.DustComposition.ElementNames.compact(cost.element(), cost.amount())
                        .withStyle(enough ? ChatFormatting.WHITE : ChatFormatting.RED));
            }
            below = Optional.of(costs);
        }
        return new GhostItem(Optional.of(worldPosition), result, label, below);
    }

    // Left-click: crafts once, or (all) as many times as make one stack of the result. The result goes to the player.
    // Every craft uses one of each grid item (what's left of an item, like a bucket, stays in its cell or goes to the
    // player) and the recipe's dust from the jars. False (with a message) if nothing was crafted.
    public boolean craft(ServerLevel level, Player player, boolean all)
    {
        Optional<RecipeHolder<ElementCraftingRecipe>> found = findRecipe(level);
        if (found.isEmpty()) return false;
        ElementCraftingRecipe recipe = found.get().value();
        if (!recipe.allows(player)) {
            player.sendOverlayMessage(Component.translatable("dust.element_crafter.needs_research"));
            return false;
        }
        if (!hasCosts(recipe)) {
            player.sendOverlayMessage(Component.translatable("dust.element_crafter.needs_dust"));
            return false;
        }

        ItemStack made = ItemStack.EMPTY;
        do {
            ItemStack result = recipe.assemble(input());
            if (!made.isEmpty() && (!ItemStack.isSameItemSameComponents(made, result) || made.getCount() + result.getCount() > made.getMaxStackSize())) break;
            useGridItems(player);
            takeCosts(recipe);
            if (made.isEmpty()) made = result;
            else made.grow(result.getCount());
        // Sneaking: again while the same recipe still matches and the jars still have its dust
        } while (all && recipe.matches(input(), level) && hasCosts(recipe));

        // Crafting some machines unlocks Research tab discoveries (ResearchProgress)
        com.mowmaster.dust.Features.Research.ResearchProgress.onCrafted(player, made);
        StorageInteractions.giveToPlayer(player, made);
        level.playSound(null, worldPosition, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 0.8F, 1.2F);
        jarsChanged();
        gridChanged();
        return true;
    }

    private void useGridItems(Player player)
    {
        for (int cell = 0; cell < ElementCrafterLayout.CELLS; cell++) {
            ItemStack stack = grid[cell];
            if (stack.isEmpty()) continue;
            // getCraftingRemainder: what an item leaves behind when crafted with (a bucket from a milk bucket), as a
            // template (an item, count and components) to make a stack from; null for most items
            ItemStackTemplate remainder = stack.getCraftingRemainder();
            stack.shrink(1);
            if (stack.isEmpty()) grid[cell] = ItemStack.EMPTY;
            if (remainder == null) continue;
            ItemStack left = remainder.create();
            if (grid[cell].isEmpty()) grid[cell] = left;
            else StorageInteractions.giveToPlayer(player, left);
        }
    }

    private void gridChanged()
    {
        updateResult();
        setChanged();
        sync();
    }

    private void jarsChanged()
    {
        updateResult(); // the red/white dust line under the ghost follows the jars
        setChanged();
        sync();
    }

    // ---- saving ----

    private record Jar(Optional<DustElement> element, int amount)
    {
        static final Codec<Jar> CODEC = com.mojang.serialization.codecs.RecordCodecBuilder.create(i -> i.group(
                DustElements.CODEC.optionalFieldOf("element").forGetter(Jar::element),
                Codec.INT.optionalFieldOf("amount", 0).forGetter(Jar::amount)
        ).apply(i, Jar::new));
    }

    @Override
    protected void saveAdditional(ValueOutput output)
    {
        super.saveAdditional(output);
        List<Jar> jars = new ArrayList<>();
        for (int jar = 0; jar < ElementCrafterLayout.JARS; jar++) jars.add(new Jar(Optional.ofNullable(jarElements[jar]), jarAmounts[jar]));
        output.store("jars", Jar.CODEC.listOf(), jars);
        output.store("grid", ItemStack.OPTIONAL_CODEC.listOf(), Arrays.asList(grid));
        if (!ghosts.isEmpty()) output.store("ghosts", GhostItem.CODEC.listOf(), ghosts);
        tints.save(output);
    }

    @Override
    protected void loadAdditional(ValueInput input)
    {
        super.loadAdditional(input);
        List<Jar> jars = input.read("jars", Jar.CODEC.listOf()).orElse(List.of());
        for (int jar = 0; jar < ElementCrafterLayout.JARS; jar++) {
            jarElements[jar] = jar < jars.size() ? jars.get(jar).element().orElse(null) : null;
            jarAmounts[jar] = jar < jars.size() ? jars.get(jar).amount() : 0;
        }
        List<ItemStack> cells = input.read("grid", ItemStack.OPTIONAL_CODEC.listOf()).orElse(List.of());
        for (int cell = 0; cell < ElementCrafterLayout.CELLS; cell++) grid[cell] = cell < cells.size() ? cells.get(cell) : ItemStack.EMPTY;
        ghosts = input.read("ghosts", GhostItem.CODEC.listOf()).orElse(List.of());
        // The colours: on the client this also asks for the block to be drawn again, so the lids and dyes follow
        tints.load(input);
    }

    // Placed from an item that was dyed (crafted with dyes, or broken while dyed): it takes that colour
    @Override
    protected void applyImplicitComponents(DataComponentGetter components)
    {
        super.applyImplicitComponents(components);
        tints.applyItemColor(components, 0);
    }

    // Turned into an item (broken: the loot table copies it; creative pick-block): its colour goes on it
    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components)
    {
        super.collectImplicitComponents(components);
        tints.collectItemColor(components);
    }

    // Recipes may have changed since this was saved (a datapack reload, an update): work the result out again
    @Override
    public void onLoad()
    {
        super.onLoad();
        updateResult();
    }

    // Broken or replaced: drop the grid items and the jars' dust
    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state)
    {
        super.preRemoveSideEffects(pos, state);
        if (level == null) return;
        double x = pos.getX() + 0.5, y = pos.getY() + 0.8, z = pos.getZ() + 0.5;
        for (ItemStack stack : grid) {
            if (!stack.isEmpty()) Containers.dropItemStack(level, x, y, z, stack);
        }
        for (int jar = 0; jar < ElementCrafterLayout.JARS; jar++) {
            if (jarElements[jar] == null) continue;
            int left = jarAmounts[jar];
            while (left > 0) {
                ItemStack dust = CrystalElements.dustOf(jarElements[jar], Math.min(64, left));
                if (dust.isEmpty()) break;
                left -= dust.getCount();
                Containers.dropItemStack(level, x, y, z, dust);
            }
        }
    }
}
