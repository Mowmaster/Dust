package com.mowmaster.dust.Features.DustComposition.Client;

import com.mojang.datafixers.util.Either;
import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.Features.DustComposition.ElementTooltip;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;

// Adds the element row to item tooltips (ElementTooltip) for items the local player has fully worked out.
// GatherComponents is fired as a tooltip is put together; its list holds each line, as text (Either.left) or as a
// TooltipComponent drawn by its client component (Either.right). Either is DataFixerUpper's "one or the other".
@EventBusSubscriber(modid = DustReferences.MODID, value = Dist.CLIENT)
public final class ElementTooltips
{
    private ElementTooltips() {}

    @SubscribeEvent
    public static void onGatherTooltip(RenderTooltipEvent.GatherComponents event)
    {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || event.getItemStack().isEmpty()) return;
        ElementTooltip tooltip = ElementTooltip.forPlayer(event.getItemStack(), minecraft.player);
        if (tooltip == null) return;
        // Right under the name (index 1), above the rest of the tooltip: the icons and counts, or with Shift held a line
        // for each element with its name; then the Shift hint
        boolean detail = minecraft.hasShiftDown();
        int at = Math.min(1, event.getTooltipElements().size());
        event.getTooltipElements().add(at, Either.right(tooltip.withDetail(detail)));
        if (!detail) {
            event.getTooltipElements().add(at + 1, Either.left(net.minecraft.network.chat.Component.translatable("dust.tooltip.shift_for_elements")
                    .withStyle(net.minecraft.ChatFormatting.DARK_GRAY)));
        }
    }
}
