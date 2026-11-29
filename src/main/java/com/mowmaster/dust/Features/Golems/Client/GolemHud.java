package com.mowmaster.dust.Features.Golems.Client;

import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.Features.Golems.GolemContentsPayload;
import com.mowmaster.dust.Features.Golems.WorkGolem;
import com.mowmaster.mowlib.client.HudAnchor;
import com.mowmaster.mowlib.client.MowLibClientConfig;
import com.mowmaster.mowlib.client.SlotGrid;
import com.mowmaster.mowlib.reading.ReadingSight;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

// A Work Golem's panel, while a player wearing reading glasses (MowLib's ReadingSight) looks at it: a sheet of reading
// paper on the left of the screen (where MowLib's reading paper goes: its [paper] client config), laid out as
//   Straw Golem
//   Level 2 (34/60)   Fuel 40/100
//   Order: Working
//   Doing: Harvest at 10, 64, -3          (while it has a job)
//   Linked to 2 runes                     (when it is)
//   Anchored at 10, 64, -3 (16 blocks)    (with a Ball and Chain)
//   4 jobs waiting nearby
//   Holding  [tool]                       Wearing  [accessories, armor]
//   Carrying 3/4 stacks
//   [what it carries]
// What it holds comes from the server (GolemContentsPayload), asked for every ASK_EVERY ticks while it's looked at.
@EventBusSubscriber(modid = DustReferences.MODID, value = Dist.CLIENT)
public final class GolemHud
{
    private static final Identifier PAPER = Identifier.fromNamespaceAndPath("mowlib", "reading_paper");
    private static final int INK = 0xFF3B2A1A;
    private static final int FADED = 0xA03B2A1A;
    private static final int SLOT_FILL = 0x40553A1C;
    private static final int SLOT_EDGE = 0x80553A1C;
    private static final int PADDING = 10;
    private static final int LINE = 10;
    private static final int COLUMNS = 6;
    private static final int ASK_EVERY = 10;

    // The golem looked at, and the server's last answer about it
    private static int lookedAt = -1;
    private static GolemContentsPayload.@Nullable Contents contents;

    private GolemHud() {}

    // The golem the player looks at, if they wear reading glasses and nothing's open
    private static @Nullable WorkGolem lookedAtGolem()
    {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null || !ReadingSight.canRead(minecraft.player)) return null;
        // 26.2 moved the open screen to Minecraft.gui
        //? if >=26.2 {
        if (minecraft.gui.screen() != null) return null;
        //?} else {
        /*if (minecraft.screen != null) return null;
        *///?}
        return minecraft.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof WorkGolem golem ? golem : null;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event)
    {
        WorkGolem golem = lookedAtGolem();
        if (golem == null) {
            lookedAt = -1;
            contents = null;
            return;
        }
        if (golem.getId() != lookedAt) {
            lookedAt = golem.getId();
            contents = null;
        }
        if (contents == null || golem.tickCount % ASK_EVERY == 0) ClientPacketDistributor.sendToServer(new GolemContentsPayload.Request(golem.getId()));
    }

    // The server's answer (the client's main thread)
    public static void onContents(GolemContentsPayload.Contents answer, IPayloadContext context)
    {
        if (answer.id() == lookedAt) contents = answer;
    }

    public static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker)
    {
        Minecraft minecraft = Minecraft.getInstance();
        WorkGolem golem = lookedAtGolem();
        GolemContentsPayload.Contents shown = contents;
        if (golem == null || shown == null || shown.id() != golem.getId()) return;
        // F1 hides the HUD (before 26.2: the hideGui option)
        //? if >=26.2 {
        if (minecraft.gui.hud.isHidden()) return;
        //?} else {
        /*if (minecraft.options.hideGui) return;
        *///?}
        Font font = minecraft.font;

        List<Object> rows = new ArrayList<>();
        rows.add(golem.getDisplayName().copy().withStyle(ChatFormatting.BOLD));
        Component level = shown.next() >= 0 ? Component.translatable("hud.dust.golem.level", shown.level(), shown.experience(), shown.next())
                : Component.translatable("hud.dust.golem.level_max", shown.level());
        rows.add(Component.translatable("hud.dust.golem.level_fuel", level, shown.fuel(), WorkGolem.MAX_FUEL));
        rows.add(Component.translatable("dust.golem.reading.mode", Component.translatable("dust.golem.mode_name." + shown.mode())));
        if (golem.group() >= 0) rows.add(Component.translatable("hud.dust.golem.group", com.mowmaster.dust.Features.Golems.GolemLedgerItem.groupName(golem.group())));
        if (!shown.doing().getString().isEmpty()) rows.add(shown.doing());
        if (shown.linked() > 0) rows.add(Component.translatable("dust.golem.reading.linked", shown.linked()));
        if (!shown.anchor().isEmpty()) rows.add(Component.translatable("dust.golem.reading.anchor", shown.anchor(), com.mowmaster.dust.DustConfig.GOLEM_ANCHOR_RADIUS.get()));
        rows.add(Component.translatable("dust.golem.reading.jobs", shown.jobs()));
        List<ItemStack> worn = new ArrayList<>();
        if (!shown.tool().isEmpty()) worn.add(shown.tool());
        worn.addAll(shown.accessories());
        worn.addAll(shown.armor());
        if (!worn.isEmpty()) {
            rows.add(Component.translatable("hud.dust.golem.equipped").withStyle(ChatFormatting.UNDERLINE));
            rows.add(worn);
        }
        rows.add(Component.translatable("hud.dust.golem.carrying", shown.carried().size(), shown.slots()).withStyle(ChatFormatting.UNDERLINE));
        rows.add(shown.carried().isEmpty() ? Component.translatable("hud.dust.golem.nothing").withStyle(ChatFormatting.ITALIC) : shown.carried());

        // Size the paper to fit
        int width = COLUMNS * SlotGrid.SLOT;
        int height = 0;
        for (Object row : rows) {
            if (row instanceof Component text) {
                width = Math.max(width, font.width(text));
                height += LINE;
            } else if (row instanceof List<?> stacks) {
                height += Math.max(1, SlotGrid.rows(stacks.size(), COLUMNS)) * SlotGrid.SLOT + 2;
            }
        }
        width += 2 * PADDING;
        height += 2 * PADDING - 2;
        int screenWidth = graphics.guiWidth(), screenHeight = graphics.guiHeight();
        HudAnchor anchor = MowLibClientConfig.PAPER_ANCHOR.get();
        int x = HudAnchor.keepOnScreen(anchor.x(screenWidth, width) + MowLibClientConfig.PAPER_X.get(), width, screenWidth);
        int y = HudAnchor.keepOnScreen(anchor.y(screenHeight, height) + MowLibClientConfig.PAPER_Y.get(), height, screenHeight);
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, PAPER, x, y, width, height);

        int left = x + PADDING, top = y + PADDING;
        for (Object row : rows) {
            if (row instanceof Component text) {
                graphics.text(font, text, left, top, text.getStyle().isItalic() ? FADED : INK, false);
                top += LINE;
            } else if (row instanceof List<?> stacks) {
                for (int i = 0; i < stacks.size(); i++) {
                    if (!(stacks.get(i) instanceof ItemStack stack)) continue;
                    int slotX = SlotGrid.slotX(left, i, COLUMNS);
                    int slotY = SlotGrid.slotY(top, i, COLUMNS, 0);
                    SlotGrid.fill(graphics, slotX, slotY, SLOT_FILL);
                    SlotGrid.outline(graphics, slotX, slotY, SLOT_EDGE);
                    SlotGrid.item(graphics, font, stack, slotX, slotY, stack.getCount());
                }
                top += Math.max(1, SlotGrid.rows(stacks.size(), COLUMNS)) * SlotGrid.SLOT + 2;
            }
        }
    }
}
