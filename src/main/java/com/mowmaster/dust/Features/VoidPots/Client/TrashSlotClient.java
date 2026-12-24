package com.mowmaster.dust.Features.VoidPots.Client;

import com.mowmaster.dust.DustClientConfig;
import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.DustRegistries.DustItemRegistry;
import com.mowmaster.dust.Features.VoidPots.TrashSlot;
import com.mowmaster.dust.mixin.client.AbstractContainerScreenAccessor;
import net.minecraft.util.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

// The Void Sack's trash slot on every inventory screen (the player's own, chests, furnaces, other mods' containers; not the
// creative inventory, whose cursor only the client knows). TrashSlot has the rules; it's drawn and clicked here: it's not one
// of the menu's slots, so shift-clicking never sends anything to it.
//   looks      a tab grown out of the inventory panel's edge, bordered as vanilla's panels are, with the panel's own border
//              open where the two meet
//   where      against an edge of the inventory panel (left, right or bottom; never the top): by default under the last
//              hotbar slot. Drag it with the right mouse button to move it; it snaps to the nearest of those edges and
//              stays there (config/dust-client.toml, [trash_slot])
//   clicking   with an item on the cursor: into the void (the server does it: TrashSlot.Use, and answers with
//              TrashSlot.Trashed: the decorated pot's sound, and the item spinning smaller into the slot until it's gone)
//   hovering   "Trash Slot"
//   drawn      after the inventory's slots and before the item on the cursor and the tooltips (ScreenEvent.Render
//              .Foreground), so the carried item stays on top; the sack's icon in it is greyed out like a slot hint
// Only while the player carries a Void Sack (in the inventory, or in a Curios slot).
@EventBusSubscriber(modid = DustReferences.MODID, value = Dist.CLIENT)
public final class TrashSlotClient
{
    private static final int SIZE = 18;
    // The tab's border round the slot: vanilla's black line, two pixels of highlight or shade, one of plain panel
    private static final int BORDER = 4;
    private static final int PANEL = 0xFFC6C6C6, LINE = 0xFF000000, LIGHT = 0xFFFFFFFF, SHADE = 0xFF555555;
    // While it's being dragged to a new place: the mouse's position (screen pixels), or null when it isn't
    private static double[] dragging;

    // Items being drawn into the void: what, and when it went in (milliseconds)
    private record Sucked(ItemStack stack, long start) {}
    private static final List<Sucked> SUCKED = new ArrayList<>();
    private static final long SUCK_MS = 600;

    private TrashSlotClient() {}

    // The slot's top-left corner on this screen, or null if it isn't shown here
    private static int[] place(Screen screen)
    {
        Player player = Minecraft.getInstance().player;
        if (!(screen instanceof AbstractContainerScreen<?>) || screen instanceof CreativeModeInventoryScreen || player == null || !TrashSlot.hasSack(player)) return null;
        AbstractContainerScreenAccessor panel = (AbstractContainerScreenAccessor) screen;
        if (dragging != null) return new int[] {(int) dragging[0] - SIZE / 2, (int) dragging[1] - SIZE / 2};
        int left = panel.dust$getLeftPos(), top = panel.dust$getTopPos(), width = panel.dust$getImageWidth(), height = panel.dust$getImageHeight();
        int offset = DustClientConfig.TRASH_OFFSET.get();
        return switch (DustClientConfig.TRASH_EDGE.get()) {
            case BOTTOM -> new int[] {left + along(offset, width), top + height + 1};
            case LEFT -> new int[] {left - SIZE - 1, top + along(offset, height)};
            case RIGHT -> new int[] {left + width + 1, top + along(offset, height)};
        };
    }

    // How far along an edge this long the slot sits, keeping the whole tab clear of the panel's rounded corners
    private static int along(int offset, int length)
    {
        return Math.clamp(offset, BORDER + 1, Math.max(BORDER + 1, length - SIZE - BORDER - 1));
    }

    private static boolean over(int[] at, double x, double y)
    {
        return at != null && x >= at[0] && x < at[0] + SIZE && y >= at[1] && y < at[1] + SIZE;
    }

    // The slot or its tab's border
    private static boolean overTab(int[] at, double x, double y)
    {
        return at != null && x >= at[0] - BORDER && x < at[0] + SIZE + BORDER && y >= at[1] - BORDER && y < at[1] + SIZE + BORDER;
    }

    // Where the tab is on this screen (x, y, width, height), or null: for JEI, which keeps its item list clear of it
    public static int @Nullable [] tabArea(Screen screen)
    {
        int[] at = place(screen);
        return at == null ? null : new int[] {at[0] - BORDER, at[1] - BORDER, SIZE + 2 * BORDER, SIZE + 2 * BORDER};
    }

    // The tab: vanilla's panel border on the three sides facing out, and the panel's own border painted over with plain
    // panel where it joins (all four sides bordered while it's being dragged)
    private static void drawTab(GuiGraphicsExtractor graphics, int x, int y)
    {
        int x0 = x - BORDER, y0 = y - BORDER, x1 = x + SIZE + BORDER, y1 = y + SIZE + BORDER;
        // Outline first (as two boxes, which cuts the corners as vanilla's are), then plain panel over all but its rim, then
        // the light and shade inside the rim (lit from the top left). join: where the panel's own black line runs.
        if (dragging != null) {
            graphics.fill(x0, y0 + 1, x1, y1 - 1, LINE);
            graphics.fill(x0 + 1, y0, x1 - 1, y1, LINE);
            graphics.fill(x0 + 1, y0 + 1, x1 - 1, y1 - 1, PANEL);
            graphics.fill(x0 + 1, y0 + 1, x1 - 2, y0 + 3, LIGHT);
            graphics.fill(x0 + 1, y0 + 1, x0 + 3, y1 - 2, LIGHT);
            graphics.fill(x0 + 2, y1 - 3, x1 - 1, y1 - 1, SHADE);
            graphics.fill(x1 - 3, y0 + 2, x1 - 1, y1 - 1, SHADE);
            return;
        }
        switch (DustClientConfig.TRASH_EDGE.get()) {
            case BOTTOM -> {
                int join = y0 + 2;
                graphics.fill(x0, join, x1, y1 - 1, LINE);
                graphics.fill(x0 + 1, join, x1 - 1, y1, LINE);
                graphics.fill(x0 + 1, y0, x1 - 1, y1 - 1, PANEL);
                graphics.fill(x0 + 1, join, x0 + 3, y1 - 2, LIGHT);
                graphics.fill(x0 + 2, y1 - 3, x1 - 1, y1 - 1, SHADE);
                graphics.fill(x1 - 3, join, x1 - 1, y1 - 1, SHADE);
            }
            case LEFT -> {
                int join = x1 - 2;
                graphics.fill(x0, y0 + 1, join, y1 - 1, LINE);
                graphics.fill(x0 + 1, y0, join, y1, LINE);
                graphics.fill(x0 + 1, y0 + 1, x1, y1 - 1, PANEL);
                graphics.fill(x0 + 1, y0 + 1, join, y0 + 3, LIGHT);
                graphics.fill(x0 + 1, y0 + 1, x0 + 3, y1 - 2, LIGHT);
                graphics.fill(x0 + 2, y1 - 3, join, y1 - 1, SHADE);
            }
            case RIGHT -> {
                int join = x0 + 2;
                graphics.fill(join, y0 + 1, x1, y1 - 1, LINE);
                graphics.fill(join, y0, x1 - 1, y1, LINE);
                graphics.fill(x0, y0 + 1, x1 - 1, y1 - 1, PANEL);
                graphics.fill(join, y0 + 1, x1 - 2, y0 + 3, LIGHT);
                graphics.fill(join, y1 - 3, x1 - 1, y1 - 1, SHADE);
                graphics.fill(x1 - 3, y0 + 2, x1 - 1, y1 - 1, SHADE);
            }
        }
    }

    // Server -> client: something went in. The pot's sound, and its picture shrinking away into the slot.
    public static void onTrashed(TrashSlot.Trashed payload, IPayloadContext context)
    {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.DECORATED_POT_INSERT, 1.0F));
        SUCKED.add(new Sucked(payload.stack().copyWithCount(1), Util.getMillis()));
    }

    @SubscribeEvent
    public static void onRender(ScreenEvent.Render.Foreground event)
    {
        int[] at = place(event.getScreen());
        if (at == null) {
            SUCKED.clear();
            return;
        }
        GuiGraphicsExtractor graphics = event.getGuiGraphics();
        int x = at[0], y = at[1];
        drawTab(graphics, x, y);
        // A slot as the inventory draws them
        graphics.fill(x, y, x + SIZE, y + SIZE, 0xFF8B8B8B);
        graphics.fill(x, y, x + SIZE - 1, y + 1, 0xFF373737);
        graphics.fill(x, y, x + 1, y + SIZE - 1, 0xFF373737);
        graphics.fill(x + 1, y + SIZE - 1, x + SIZE, y + SIZE, 0xFFFFFFFF);
        graphics.fill(x + SIZE - 1, y + 1, x + SIZE, y + SIZE, 0xFFFFFFFF);
        // The sack, greyed out: what goes here, not something in it
        graphics.item(new ItemStack(DustItemRegistry.VOID_SACK.get()), x + 1, y + 1);
        graphics.fill(x + 1, y + 1, x + SIZE - 1, y + SIZE - 1, 0xB08B8B8B);
        drawSucked(graphics, x + SIZE / 2F, y + SIZE / 2F);
        if (over(at, event.getMouseX(), event.getMouseY())) {
            graphics.fill(x + 1, y + 1, x + SIZE - 1, y + SIZE - 1, 0x80FFFFFF);
            if (dragging == null) graphics.setTooltipForNextFrame(Component.translatable("dust.trash_slot"), event.getMouseX(), event.getMouseY());
        }
    }

    // Each item going in: spinning faster as it shrinks to nothing at the slot's middle
    private static void drawSucked(GuiGraphicsExtractor graphics, float cx, float cy)
    {
        long now = Util.getMillis();
        SUCKED.removeIf(sucked -> now - sucked.start() >= SUCK_MS);
        for (Sucked sucked : SUCKED) {
            float t = (now - sucked.start()) / (float) SUCK_MS;
            float scale = (1F - t) * (1F - t);
            graphics.pose().pushMatrix();
            graphics.pose().translate(cx, cy);
            graphics.pose().rotate(t * t * (float) Math.PI * 6F);
            graphics.pose().scale(scale, scale);
            graphics.pose().translate(-8F, -8F);
            graphics.item(sucked.stack(), 0, 0);
            graphics.pose().popMatrix();
        }
    }

    @SubscribeEvent
    public static void onClick(ScreenEvent.MouseButtonPressed.Pre event)
    {
        int[] at = place(event.getScreen());
        if (!overTab(at, event.getMouseX(), event.getMouseY())) return;
        Player player = Minecraft.getInstance().player;
        // On the tab, but not the slot: nothing (it's outside the panel, where a click would throw the carried item)
        event.setCanceled(true);
        if (player == null || !over(at, event.getMouseX(), event.getMouseY())) return;
        ItemStack carried = player.containerMenu.getCarried();
        // The right button with nothing held: pick the slot up to move it
        if (carried.isEmpty()) {
            if (event.getButton() == 1) dragging = new double[] {event.getMouseX(), event.getMouseY()};
            return;
        }
        ClientPacketDistributor.sendToServer(new TrashSlot.Use());
    }

    @SubscribeEvent
    public static void onDrag(ScreenEvent.MouseDragged.Pre event)
    {
        if (dragging == null) return;
        dragging = new double[] {event.getMouseButtonEvent().x(), event.getMouseButtonEvent().y()};
        event.setCanceled(true);
    }

    // Let go: it snaps to the nearest edge (left, right or bottom) and remembers where.
    // Not dragging, a release over the slot is still ours: the container screen also acts on a release, and one outside
    // its panel would throw whatever is on the cursor (the emptied bucket just handed back) out into the world.
    @SubscribeEvent
    public static void onRelease(ScreenEvent.MouseButtonReleased.Pre event)
    {
        if (dragging == null) {
            if (overTab(place(event.getScreen()), event.getMouseX(), event.getMouseY())) event.setCanceled(true);
            return;
        }
        double x = event.getMouseButtonEvent().x(), y = event.getMouseButtonEvent().y();
        dragging = null;
        event.setCanceled(true);
        if (!(event.getScreen() instanceof AbstractContainerScreenAccessor panel)) return;
        int left = panel.dust$getLeftPos(), top = panel.dust$getTopPos(), width = panel.dust$getImageWidth(), height = panel.dust$getImageHeight();
        double toLeft = Math.abs(x - left), toRight = Math.abs(x - (left + width)), toBottom = Math.abs(y - (top + height));
        DustClientConfig.TrashEdge edge;
        int offset;
        if (toBottom <= toLeft && toBottom <= toRight) {
            edge = DustClientConfig.TrashEdge.BOTTOM;
            offset = (int) Math.round(x - left - SIZE / 2.0);
            offset = Math.max(0, Math.min(width - SIZE, offset));
        } else {
            edge = toLeft < toRight ? DustClientConfig.TrashEdge.LEFT : DustClientConfig.TrashEdge.RIGHT;
            offset = (int) Math.round(y - top - SIZE / 2.0);
            offset = Math.max(0, Math.min(height - SIZE, offset));
        }
        DustClientConfig.TRASH_EDGE.set(edge);
        DustClientConfig.TRASH_OFFSET.set(offset);
        DustClientConfig.TRASH_EDGE.save();
    }
}
