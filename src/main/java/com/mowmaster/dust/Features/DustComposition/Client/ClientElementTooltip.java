package com.mowmaster.dust.Features.DustComposition.Client;

import com.mowmaster.dust.Features.DustComposition.ElementTooltip;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.renderer.RenderPipelines;

// Draws an ElementTooltip: for each element, its icon and how many of it ([icon]9), all on one line; detailed (Shift
// held), a line each with the element's name ([icon] 9 Growth). (Only shown once every element is discovered.)
public class ClientElementTooltip implements ClientTooltipComponent
{
    private static final int ICON = 9;
    private static final int GAP = 4;
    private static final int HEIGHT = 11;
    private static final int TEXT = 0xFFFFFFFF;

    private final ElementTooltip tooltip;

    public ClientElementTooltip(ElementTooltip tooltip)
    {
        this.tooltip = tooltip;
    }

    @Override
    public int getHeight(Font font)
    {
        return tooltip.detailed() ? HEIGHT * tooltip.entries().size() : HEIGHT;
    }

    @Override
    public int getWidth(Font font)
    {
        if (tooltip.detailed()) {
            int widest = 0;
            for (ElementTooltip.Entry entry : tooltip.entries()) widest = Math.max(widest, ICON + 2 + font.width(label(entry, true)));
            return widest;
        }
        int width = 0;
        for (ElementTooltip.Entry entry : tooltip.entries()) width += ICON + 1 + font.width(label(entry, false)) + GAP;
        return Math.max(0, width - GAP);
    }

    // extractImage: 26.3's name for drawing a tooltip component's picture part (x, y: its top-left corner)
    @Override
    public void extractImage(Font font, int x, int y, int width, int height, GuiGraphicsExtractor graphics)
    {
        if (tooltip.detailed()) {
            int dy = y;
            for (ElementTooltip.Entry entry : tooltip.entries()) {
                graphics.blitSprite(RenderPipelines.GUI_TEXTURED, entry.element().icon(), x, dy, ICON, ICON, 0xFFFFFFFF);
                graphics.text(font, label(entry, true), x + ICON + 2, dy + 1, TEXT, true);
                dy += HEIGHT;
            }
            return;
        }
        int dx = x;
        for (ElementTooltip.Entry entry : tooltip.entries()) {
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, entry.element().icon(), dx, y, ICON, ICON, 0xFFFFFFFF);
            net.minecraft.network.chat.Component label = label(entry, false);
            graphics.text(font, label, dx + ICON + 1, y + 1, TEXT, true);
            dx += ICON + 1 + font.width(label) + GAP;
        }
    }

    // "9" (compact), "9 Growth" (detailed)
    private static net.minecraft.network.chat.Component label(ElementTooltip.Entry entry, boolean named)
    {
        net.minecraft.network.chat.MutableComponent count = net.minecraft.network.chat.Component.literal(String.valueOf(entry.count()));
        return named ? count.append(" ").append(entry.element().name()) : count;
    }
}
