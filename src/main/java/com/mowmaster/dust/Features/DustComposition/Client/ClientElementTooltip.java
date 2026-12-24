package com.mowmaster.dust.Features.DustComposition.Client;

import com.mowmaster.dust.Features.DustComposition.ElementTooltip;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.renderer.RenderPipelines;

// Draws an ElementTooltip: a line for each element, its icon, how many of it and its name ([icon] 9 Growth). (Only shown
// once every element is discovered.)
public class ClientElementTooltip implements ClientTooltipComponent
{
    private static final int ICON = 9;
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
        return HEIGHT * tooltip.entries().size();
    }

    @Override
    public int getWidth(Font font)
    {
        int widest = 0;
        for (ElementTooltip.Entry entry : tooltip.entries()) widest = Math.max(widest, ICON + 2 + font.width(label(entry)));
        return widest;
    }

    // extractImage: 26.3's name for drawing a tooltip component's picture part (x, y: its top-left corner)
    @Override
    public void extractImage(Font font, int x, int y, int width, int height, GuiGraphicsExtractor graphics)
    {
        int dy = y;
        for (ElementTooltip.Entry entry : tooltip.entries()) {
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, entry.element().icon(), x, dy, ICON, ICON, 0xFFFFFFFF);
            graphics.text(font, label(entry), x + ICON + 2, dy + 1, TEXT, true);
            dy += HEIGHT;
        }
    }

    private static Component label(ElementTooltip.Entry entry)
    {
        return Component.literal(String.valueOf(entry.count())).append(" ").append(entry.element().name());
    }
}
