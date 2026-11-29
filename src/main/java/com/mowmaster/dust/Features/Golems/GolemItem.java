package com.mowmaster.dust.Features.Golems;

import com.mowmaster.dust.DustRegistries.DustComponentDataRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;

import java.util.function.Consumer;

// A Work Golem as an item (one per material): right-click a block to set the golem down there. It keeps the fuel it had
// when it was picked up (dust:golem_fuel; a new one starts empty) and its experience (dust:golem_experience). Whoever sets
// it down owns it (their Golem Ledger lists it).
public class GolemItem extends Item
{
    private final GolemMaterial material;

    public GolemItem(GolemMaterial material, Properties properties)
    {
        super(properties);
        this.material = material;
    }

    public GolemMaterial material()
    {
        return material;
    }

    @Override
    public InteractionResult useOn(UseOnContext context)
    {
        if (!(context.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        BlockPos at = context.getClickedPos().relative(context.getClickedFace());
        WorkGolem golem = Golems.WORK_GOLEM.get().create(level, EntitySpawnReason.SPAWN_ITEM_USE);
        if (golem == null) return InteractionResult.FAIL;
        golem.setExperience(context.getItemInHand().getOrDefault(DustComponentDataRegistry.GOLEM_EXPERIENCE.get(), 0));
        golem.setMaterial(material);
        golem.setFuel(context.getItemInHand().getOrDefault(DustComponentDataRegistry.GOLEM_FUEL.get(), 0));
        if (context.getPlayer() != null) golem.setOwner(context.getPlayer().getUUID());
        float yaw = context.getPlayer() != null ? context.getPlayer().getYRot() + 180 : 0;
        golem.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, 0);
        if (!level.noCollision(golem)) return InteractionResult.FAIL;
        level.addFreshEntity(golem);
        level.playSound(null, at, SoundEvents.ARMOR_STAND_PLACE, SoundSource.NEUTRAL, 0.8F, 1.2F);
        context.getItemInHand().consume(1, context.getPlayer());
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag)
    {
        super.appendHoverText(stack, context, display, builder, flag);
        builder.accept(Component.translatable("dust.golem.tooltip.fuel", stack.getOrDefault(DustComponentDataRegistry.GOLEM_FUEL.get(), 0), WorkGolem.MAX_FUEL)
                .withStyle(ChatFormatting.GRAY));
        builder.accept(Component.translatable("dust.golem.tooltip.stats", material.slots, (int) material.maxHealth).withStyle(ChatFormatting.DARK_GRAY));
        int experience = stack.getOrDefault(DustComponentDataRegistry.GOLEM_EXPERIENCE.get(), 0);
        if (experience > 0) {
            int level = 0;
            while (level + 1 < WorkGolem.LEVELS.length && experience >= WorkGolem.LEVELS[level + 1]) level++;
            builder.accept(Component.translatable("dust.golem.tooltip.level", level, experience).withStyle(ChatFormatting.DARK_AQUA));
        }
    }
}
