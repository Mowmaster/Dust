package com.mowmaster.dust.Features.VoidPots.Client;

import com.mowmaster.dust.DustClientConfig;
import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.DustRegistries.DustItemRegistry;
import com.mowmaster.dust.Features.VoidPots.TrashSlot;
import com.mowmaster.dust.mixin.client.AbstractContainerScreenAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

// The Void Sack's trash slot on the player's inventory screen (TrashSlot has the rules), drawn and clicked here: it's
// not one of the menu's slots, so shift-clicking never sends anything to it.
//   where      against an edge of the inventory panel (left, right or bottom; never the top): by default under the last
//              hotbar slot. Drag it with the right mouse button to move it; it snaps to the nearest of those edges and
//              stays there (config/dust-client.toml, [trash_slot])
//   clicking   with an item on the cursor: into the void (the server does it: TrashSlot.Use)
//   hovering   "Trash Slot"
// Only while the player carries a Void Sack (in the inventory, or in a Curios slot).
@EventBusSubscriber(modid = DustReferences.MODID, value = Dist.CLIENT)
public final class TrashSlotClient
{
    private static final int SIZE = 18;
    private static final int GAP = 2;
    // While it's being dragged to a new place: the mouse's position (screen pixels), or null when it isn't
    private static double[] dragging;

    private TrashSlotClient() {}

    // The slot's top-left corner on this screen, or null if it isn't shown here
    private static int[] place(Screen screen)
    {
        Player player = Minecraft.getInstance().player;
        if (!(screen instanceof InventoryScreen) || player == null || !TrashSlot.hasSack(player)) return null;
        AbstractContainerScreenAccessor panel = (AbstractContainerScreenAccessor) screen;
        if (dragging != null) return new int[] {(int) dragging[0] - SIZE / 2, (int) dragging[1] - SIZE / 2};
        int left = panel.dust$getLeftPos(), top = panel.dust$getTopPos(), width = panel.dust$getImageWidth(), height = panel.dust$getImageHeight();
        int offset = DustClientConfig.TRASH_OFFSET.get();
        return switch (DustClientConfig.TRASH_EDGE.get()) {
            case BOTTOM -> new int[] {left + Math.min(offset, width - SIZE), top + height + GAP};
            case LEFT -> new int[] {left - SIZE - GAP, top + Math.min(offset, height - SIZE)};
            case RIGHT -> new int[] {left + width + GAP, top + Math.min(offset, height - SIZE)};
        };
    }

    private static boolean over(int[] at, double x, double y)
    {
        return at != null && x >= at[0] && x < at[0] + SIZE && y >= at[1] && y < at[1] + SIZE;
    }

    @SubscribeEvent
    public static void onRender(ScreenEvent.Render.Post event)
    {
        int[] at = place(event.getScreen());
        if (at == null) return;
        GuiGraphicsExtractor graphics = event.getGuiGraphics();
        int x = at[0], y = at[1];
        // A slot as the inventory draws them, in a little frame of the panel's grey
        graphics.fill(x - 2, y - 2, x + SIZE + 2, y + SIZE + 2, 0xFFC6C6C6);
        graphics.fill(x, y, x + SIZE, y + SIZE, 0xFF8B8B8B);
        graphics.fill(x, y, x + SIZE - 1, y + 1, 0xFF373737);
        graphics.fill(x, y, x + 1, y + SIZE - 1, 0xFF373737);
        graphics.fill(x + 1, y + SIZE - 1, x + SIZE, y + SIZE, 0xFFFFFFFF);
        graphics.fill(x + SIZE - 1, y + 1, x + SIZE, y + SIZE, 0xFFFFFFFF);
        graphics.item(new ItemStack(DustItemRegistry.VOID_SACK.get()), x + 1, y + 1);
        if (over(at, event.getMouseX(), event.getMouseY())) {
            graphics.fill(x + 1, y + 1, x + SIZE - 1, y + SIZE - 1, 0x80FFFFFF);
            if (dragging == null) graphics.setTooltipForNextFrame(Component.translatable("dust.trash_slot"), event.getMouseX(), event.getMouseY());
        }
    }

    @SubscribeEvent
    public static void onClick(ScreenEvent.MouseButtonPressed.Pre event)
    {
        int[] at = place(event.getScreen());
        if (!over(at, event.getMouseX(), event.getMouseY())) return;
        Player player = Minecraft.getInstance().player;
        event.setCanceled(true);
        if (player == null) return;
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

    // Let go: it snaps to the nearest edge (left, right or bottom) and remembers where
    @SubscribeEvent
    public static void onRelease(ScreenEvent.MouseButtonReleased.Pre event)
    {
        if (dragging == null) return;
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
