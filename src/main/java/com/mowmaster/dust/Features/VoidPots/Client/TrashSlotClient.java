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
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;

// The Void Sack's trash slot on the player's inventory screen (TrashSlot has the rules), drawn and clicked here: it's
// not one of the menu's slots, so shift-clicking never sends anything to it.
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
    private static final int GAP = 2;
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
        // A slot as the inventory draws them, in a little frame of the panel's grey
        graphics.fill(x - 2, y - 2, x + SIZE + 2, y + SIZE + 2, 0xFFC6C6C6);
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

    // Let go: it snaps to the nearest edge (left, right or bottom) and remembers where.
    // Not dragging, a release over the slot is still ours: the container screen also acts on a release, and one outside
    // its panel would throw whatever is on the cursor (the emptied bucket just handed back) out into the world.
    @SubscribeEvent
    public static void onRelease(ScreenEvent.MouseButtonReleased.Pre event)
    {
        if (dragging == null) {
            if (over(place(event.getScreen()), event.getMouseX(), event.getMouseY())) event.setCanceled(true);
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
