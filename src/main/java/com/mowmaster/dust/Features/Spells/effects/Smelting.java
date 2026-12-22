package com.mowmaster.dust.Features.Spells.effects;

import com.mowmaster.dust.Features.Spells.api.SpellCast;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

// Fire + Energy fused: Smelt. What it lands on goes through a furnace's smelting recipes at once.
//   Self     the stack in your main hand (the results go into your inventory, or drop at your feet)
//   Block    the block itself, if it smelts (sand to glass, cobblestone to stone, an ore to its ingot); a block result
//            takes its place, an item result drops where it stood. If it doesn't smelt: the dropped items lying there
//   Entity   a dropped item it hits
//   How many: 1 a cast, and 4 more for each Potency level (each Potency card level)
//   Area (Size): dropped items further round where it lands (a block more a level)
//   Luck: the chance each smelted item comes out twice, and that much more experience
// Every smelted item gives the recipe's experience, as a furnace would. Duration does nothing (no Duration card comes up).
public final class Smelting
{
    private Smelting() {}

    // How many items a cast smelts: 1, and 4 for each Potency level (a quarter of potency each)
    public static int amount(SpellCast cast)
    {
        int levels = Math.max(0, Math.round((cast.stats().potency() - 1) * 4));
        return 1 + 4 * levels;
    }

    public static void self(SpellCast cast, LivingEntity target)
    {
        ServerLevel level = cast.level();
        ItemStack held = target.getMainHandItem();
        if (held.isEmpty()) return;
        Optional<SmeltingRecipe> recipe = recipe(level, held);
        if (recipe.isEmpty()) return;
        int count = Math.min(amount(cast), held.getCount());
        ItemStack result = output(cast, recipe.get(), held, count);
        held.shrink(count);
        if (target instanceof Player player) {
            com.mowmaster.mowlib.storage.StorageInteractions.giveToPlayer(player, result);
        } else {
            target.spawnAtLocation(level, result);
        }
        experience(cast, recipe.get(), count, target.position());
        effects(level, target.position().add(0, target.getBbHeight() / 2, 0));
    }

    public static void block(SpellCast cast, BlockPos pos, Direction face)
    {
        ServerLevel level = cast.level();
        BlockState state = level.getBlockState(pos);
        ItemStack asItem = state.isAir() ? ItemStack.EMPTY : new ItemStack(state.getBlock().asItem());
        Optional<SmeltingRecipe> recipe = asItem.isEmpty() || state.getDestroySpeed(level, pos) < 0 || level.getBlockEntity(pos) != null
                ? Optional.empty() : recipe(level, asItem);
        if (recipe.isEmpty()) {
            // Not a block that smelts: the dropped items there (and round it, with Area)
            items(cast, Vec3.atCenterOf(pos.relative(face)), 1.0 + cast.stats().size());
            return;
        }
        ItemStack result = output(cast, recipe.get(), asItem, 1);
        if (result.getItem() instanceof BlockItem blockItem) {
            level.setBlockAndUpdate(pos, blockItem.getBlock().defaultBlockState());
            result.shrink(1);
        } else {
            level.removeBlock(pos, false);
        }
        if (!result.isEmpty()) net.minecraft.world.level.block.Block.popResource(level, pos, result);
        experience(cast, recipe.get(), 1, Vec3.atCenterOf(pos));
        effects(level, Vec3.atCenterOf(pos));
    }

    public static void entity(SpellCast cast, Entity target)
    {
        if (target instanceof ItemEntity item) smeltItem(cast, item, amount(cast));
        else items(cast, target.position(), 1.0 + cast.stats().size());
    }

    // The dropped items within radius of at, up to the cast's amount between them
    private static void items(SpellCast cast, Vec3 at, double radius)
    {
        int left = amount(cast);
        for (ItemEntity item : cast.level().getEntitiesOfClass(ItemEntity.class, new AABB(at, at).inflate(radius))) {
            if (left <= 0) break;
            left -= smeltItem(cast, item, left);
        }
    }

    // Smelts up to max of a dropped item's stack where it lies; returns how many
    private static int smeltItem(SpellCast cast, ItemEntity item, int max)
    {
        ServerLevel level = cast.level();
        ItemStack stack = item.getItem();
        Optional<SmeltingRecipe> recipe = recipe(level, stack);
        if (recipe.isEmpty() || max <= 0) return 0;
        int count = Math.min(max, stack.getCount());
        ItemStack result = output(cast, recipe.get(), stack, count);
        ItemStack rest = stack.copy();
        rest.shrink(count);
        item.setItem(rest.isEmpty() ? result : rest);
        if (!rest.isEmpty()) {
            ItemEntity smelted = new ItemEntity(level, item.getX(), item.getY(), item.getZ(), result);
            level.addFreshEntity(smelted);
        }
        if (rest.isEmpty() && result.isEmpty()) item.discard();
        experience(cast, recipe.get(), count, item.position());
        effects(level, item.position());
        return count;
    }

    private static Optional<SmeltingRecipe> recipe(ServerLevel level, ItemStack input)
    {
        return level.recipeAccess().getRecipeFor(RecipeType.SMELTING, new SingleRecipeInput(input), level).map(holder -> holder.value());
    }

    // The results of smelting count of input: the recipe's output for each, and one more for each that comes out twice
    // (Luck)
    private static ItemStack output(SpellCast cast, SmeltingRecipe recipe, ItemStack input, int count)
    {
        ItemStack one = recipe.assemble(new SingleRecipeInput(input.copyWithCount(1)));
        int total = one.getCount() * count;
        float luck = Math.max(0F, cast.stats().luck());
        for (int i = 0; i < count; i++) if (luck > 0 && cast.level().getRandom().nextFloat() < luck) total += one.getCount();
        return one.copyWithCount(total);
    }

    // The recipe's experience for each item, more with Luck; a fraction is a chance of one more point (as a furnace's)
    private static void experience(SpellCast cast, SmeltingRecipe recipe, int count, Vec3 at)
    {
        float points = recipe.experience() * count * (1F + Math.max(0F, cast.stats().luck()));
        int whole = (int) points;
        if (cast.level().getRandom().nextFloat() < points - whole) whole++;
        if (whole > 0) ExperienceOrb.award(cast.level(), at, whole);
    }

    private static void effects(ServerLevel level, Vec3 at)
    {
        level.sendParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 10, 0.25, 0.25, 0.25, 0.02);
        level.sendParticles(ParticleTypes.SMOKE, at.x, at.y + 0.2, at.z, 4, 0.2, 0.1, 0.2, 0.01);
        level.playSound(null, BlockPos.containing(at), SoundEvents.FURNACE_FIRE_CRACKLE, SoundSource.BLOCKS, 1.0F, 1.0F);
    }
}
