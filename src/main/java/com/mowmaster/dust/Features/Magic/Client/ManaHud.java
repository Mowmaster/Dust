package com.mowmaster.dust.Features.Magic.Client;

import com.mowmaster.dust.DustClientConfig;
import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.Features.EffectScrolls.DustMagic.DustMagicAttachmentHelper;
import com.mowmaster.dust.Features.DustStorage.Pouches.DustPouchItem;
import com.mowmaster.dust.Features.Magic.PlayerMagicHelper;
import com.mowmaster.mowlib.client.HudAnchor;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.HumanoidArm;

// The mana HUD: the mana bar in its frame, with the dust carried in a row above it (below it when pinned to the top of
// the screen). Where it goes is [mana_hud] in config/dust-client.toml (DustClientConfig):
//   follow_hotbar = true   just left of the hotbar (the default). When the offhand slot is showing on that side (it
//                          is whenever the offhand holds something, for right-handed players), it moves left of that.
//   follow_hotbar = false  pinned to anchor (one of MowLib's nine HudAnchor places)
// x / y move it from there either way.
// Both are drawn from DustClient's RegisterGuiLayersEvent handler as two layers; panel() works out the spot for both.
public final class ManaHud
{
    private ManaHud() {}

    // The whole panel: dust row (12 high) over the 116 x 20 mana frame
    private static final int WIDTH = 116;
    private static final int ROW_HEIGHT = 12;
    private static final int FRAME_HEIGHT = 28;
    private static final int HEIGHT = ROW_HEIGHT + FRAME_HEIGHT;
    // The vanilla hotbar is 182 wide, centred; the offhand slot sits 29 further out from it
    private static final int HOTBAR_HALF = 91;
    private static final int OFFHAND_SLOT = 29;
    private static final int GAP = 1;

    private static final Identifier BAR_BACK = Identifier.fromNamespaceAndPath(DustReferences.MODID, "aura_iconh_bg");
    private static final Identifier BAR = Identifier.fromNamespaceAndPath(DustReferences.MODID, "aura_iconh");
    private static final Identifier FRAME = Identifier.fromNamespaceAndPath(DustReferences.MODID, "magicmeter_overlay");

    // Top-left corner of the panel, and whether the dust row goes below the frame (pinned to the top of the screen):
    // worked out by panel() into these (no object made each frame)
    private static int panelX, panelY;
    private static boolean rowBelow;

    // A full mana bar left alone fades away: FADE_DELAY ms after it was last below full (or changed), over FADE_TIME ms.
    // It comes straight back the moment mana is used. The dust row stays.
    private static final long FADE_DELAY = 5000;
    private static final long FADE_TIME = 1000;
    private static int lastMana = -1;
    private static long fullSince;

    private static void panel(GuiGraphicsExtractor graphics, LocalPlayer player)
    {
        int screenW = graphics.guiWidth(), screenH = graphics.guiHeight();
        int x, y;
        rowBelow = false;
        if (DustClientConfig.MANA_FOLLOW_HOTBAR.get()) {
            int left = screenW / 2 - HOTBAR_HALF;
            // The offhand slot shows on the left when the main arm is the right one and the offhand holds something
            boolean offhandLeft = player.getMainArm() == HumanoidArm.RIGHT && !player.getOffhandItem().isEmpty();
            if (offhandLeft) left -= OFFHAND_SLOT + GAP;
            x = left - GAP - WIDTH;
            y = screenH - 8 - HEIGHT;
        } else {
            HudAnchor anchor = DustClientConfig.MANA_ANCHOR.get();
            x = anchor.x(screenW, WIDTH);
            y = anchor.y(screenH, HEIGHT);
            rowBelow = anchor.ordinal() / 3 == 0;
        }
        panelX = HudAnchor.keepOnScreen(x + DustClientConfig.MANA_X.get(), WIDTH, screenW);
        panelY = HudAnchor.keepOnScreen(y + DustClientConfig.MANA_Y.get(), HEIGHT, screenH);
    }

    // The mana bar: the empty bar stretched 100 pixels across, the full bar stretched over the percent of mana left
    // (both sprites are one pixel wide, so a stretch looks exactly like a pixel-by-pixel row), then the frame and the
    // level: four GUI elements a frame whatever the mana (vanilla checks each new element against the others, so a
    // blit per pixel added up)
    public static void renderMana(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker)
    {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || hudHidden(minecraft) || player.isCreative() || player.isSpectator()
                || !DustMagicAttachmentHelper.hasUnlockedMana(player)) return;
        int max = DustMagicAttachmentHelper.getManaMaximum(player);
        int mana = DustMagicAttachmentHelper.getManaLevel(player);
        float alpha = fade(mana, max);
        if (alpha <= 0.05F) return;
        int tint = (Math.round(alpha * 255) << 24) | 0xFFFFFF;
        panel(graphics, player);
        int frameY = rowBelow ? panelY : panelY + ROW_HEIGHT;
        int barX = panelX + 8, barY = frameY + 8;
        int percent = max <= 0 ? 0 : Math.min(100, Math.round(100F * mana / max));
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, BAR_BACK, barX, barY, 100, 4, tint);
        if (percent > 0) graphics.blitSprite(RenderPipelines.GUI_TEXTURED, BAR, barX, barY, percent, 4, tint);
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, FRAME, panelX, frameY, WIDTH, FRAME_HEIGHT, tint);
        drawLevel(graphics, minecraft.font, PlayerMagicHelper.magicLevel(player), panelX + LEVEL_CENTRE_X, frameY + LEVEL_TOP, tint & 0xFF000000);
    }
    // The HUD hidden (F1): 26.3 keeps it on the Gui's Hud, 26.1.2 in the options
    private static boolean hudHidden(Minecraft minecraft)
    {
        //? if >=26.3 {
        return minecraft.gui.hud.isHidden();
        //?} else {
        /*return minecraft.options.hideGui;
         *///?}
    }

    // How see-through the bar is (1 solid, 0 gone): solid while mana is below full or just changed; once it has sat
    // full for FADE_DELAY, fading out over FADE_TIME
    private static float fade(int mana, int max)
    {
        long now = net.minecraft.util.Util.getMillis();
        if (mana != lastMana || mana < max) fullSince = now;
        lastMana = mana;
        long still = now - fullSince - FADE_DELAY;
        return still <= 0 ? 1F : Math.max(0F, 1F - still / (float) FADE_TIME);
    }

    // The Magic Level in the bump under the bar (frame pixels 52-63 across, from 16 down): black, centred, shrunk to fit
    // if it's ever wider than the bump. pose() is the GUI's 2D transform (translate / scale, pushed and popped).
    private static final int LEVEL_CENTRE_X = 58;
    private static final int LEVEL_TOP = 14;
    private static final int LEVEL_ROOM = 6;

    private static void drawLevel(GuiGraphicsExtractor graphics, Font font, int level, int centreX, int top, int color)
    {
        String text = String.valueOf(level);
        int width = font.width(text);
        float scale = width > LEVEL_ROOM ? LEVEL_ROOM / (float) width : 1F;
        graphics.pose().pushMatrix();
        graphics.pose().translate(centreX, top);
        graphics.pose().scale(scale, scale);
        graphics.text(font, text, -width / 2, 0, color, false);
        graphics.pose().popMatrix();
    }

    // The dust carried: each container worn (Features/DustStorage/Pouches), once the player's magic has awakened. A labelled one
    // shows its element's icon and how much is in it; any other just the icons of the first UNLABELLED_ICONS elements in it
    // (its tooltip has the amounts). They run along rows as wide as the mana bar, the next row further from it.
    private static final int UNLABELLED_ICONS = 5;
    private static final int ICON = 9, ROW = 11, CONTAINER_GAP = 5;
    // Looked up once a tick: finding what's worn goes through every Curios slot
    private static java.util.List<net.minecraft.world.item.ItemStack> containers = java.util.List.of();
    private static int containersAt = -1;

    public static void renderDust(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker)
    {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || hudHidden(Minecraft.getInstance()) || player.isSpectator() || !PlayerMagicHelper.isAwakened(player)) return;
        if (player.tickCount != containersAt) {
            containers = com.mowmaster.dust.Features.DustStorage.Pouches.CarriedDust.containers(player);
            containersAt = player.tickCount;
        }
        if (containers.isEmpty()) return;
        panel(graphics, player);
        Font font = Minecraft.getInstance().font;
        int x = panelX;
        int y = rowBelow ? panelY + FRAME_HEIGHT + 2 : panelY;
        for (var container : containers) {
            var label = DustPouchItem.label(container);
            var dust = DustPouchItem.contents(container);
            String amount = label == null ? "" : String.valueOf(dust.total());
            var icons = label != null ? java.util.List.of(label) : dust.dust().keySet().stream().limit(UNLABELLED_ICONS).toList();
            if (icons.isEmpty()) continue;
            int width = icons.size() * ICON + (label == null ? 0 : 1 + font.width(amount));
            if (x > panelX && x + width > panelX + WIDTH) {
                x = panelX;
                y += rowBelow ? ROW : -ROW;
            }
            for (int i = 0; i < icons.size(); i++) graphics.blitSprite(RenderPipelines.GUI_TEXTURED, icons.get(i).icon(), x + i * ICON, y, ICON, ICON, 0xFFFFFFFF);
            if (label != null) graphics.text(font, amount, x + ICON + 1, y + 1, 0xFFFFFFFF, true);
            x += width + CONTAINER_GAP;
        }
    }
}
