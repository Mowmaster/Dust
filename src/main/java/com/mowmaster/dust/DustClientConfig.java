package com.mowmaster.dust;

import com.mowmaster.mowlib.client.HudAnchor;
import net.neoforged.neoforge.common.ModConfigSpec;

// Dust's settings for this player's screen only (config/dust-client.toml, never sent to servers). Registered in
// DustClient; editable in game from Mods > Dust > Config.
// [research_book]: where the held research book is drawn and how big.
// [mana_hud]: where the mana bar and dust rows go (Features/Magic/Client/ManaHud).
// [foundry]: how loud Elemental Foundries are (Features/Foundry/Client/FoundryEffects).
public final class DustClientConfig
{
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.EnumValue<HudAnchor> BOOK_ANCHOR;
    public static final ModConfigSpec.IntValue BOOK_X;
    public static final ModConfigSpec.IntValue BOOK_Y;
    public static final ModConfigSpec.IntValue BOOK_SCALE;
    public static final ModConfigSpec.BooleanValue MANA_FOLLOW_HOTBAR;
    public static final ModConfigSpec.EnumValue<HudAnchor> MANA_ANCHOR;
    public static final ModConfigSpec.IntValue MANA_X;
    public static final ModConfigSpec.IntValue MANA_Y;
    public static final ModConfigSpec.EnumValue<TrashEdge> TRASH_EDGE;
    public static final ModConfigSpec.IntValue TRASH_OFFSET;
    public static final ModConfigSpec.IntValue FOUNDRY_VOLUME;

    // The edge of the inventory panel the Void Sack's trash slot sits against (Features/VoidPots/Client/TrashSlotClient)
    public enum TrashEdge { BOTTOM, LEFT, RIGHT }

    static {
        BUILDER.comment("The Research Notes / Shared Research Guide, shown at the side of the screen while held in either hand").push("research_book");
        BOOK_ANCHOR = BUILDER.comment("Which part of the screen it's pinned to").defineEnum("anchor", HudAnchor.MIDDLE_LEFT);
        BOOK_X = BUILDER.comment("Move right (+) or left (-)").defineInRange("x", 0, -2000, 2000);
        BOOK_Y = BUILDER.comment("Move down (+) or up (-)").defineInRange("y", 0, -2000, 2000);
        BOOK_SCALE = BUILDER.comment("Size in percent").defineInRange("scale", 45, 20, 200);
        BUILDER.pop();

        BUILDER.comment("The mana bar, with the dust you carry in rows above it").push("mana_hud");
        MANA_FOLLOW_HOTBAR = BUILDER.comment("Just left of the hotbar, moving further left when the offhand slot shows there.",
                "Set false to pin it to anchor instead").define("follow_hotbar", true);
        MANA_ANCHOR = BUILDER.comment("Which part of the screen it's pinned to (when follow_hotbar is false)").defineEnum("anchor", HudAnchor.BOTTOM_LEFT);
        MANA_X = BUILDER.comment("Move right (+) or left (-)").defineInRange("x", 0, -2000, 2000);
        MANA_Y = BUILDER.comment("Move down (+) or up (-)").defineInRange("y", 0, -2000, 2000);
        BUILDER.pop();

        BUILDER.comment("The Void Sack's trash slot on the inventory screen (drag it with the right mouse button to move it)").push("trash_slot");
        TRASH_EDGE = BUILDER.comment("Which edge of the inventory it sits against").defineEnum("edge", TrashEdge.BOTTOM);
        TRASH_OFFSET = BUILDER.comment("How far along that edge (pixels from its left or top end)").defineInRange("offset", 151, 0, 400);
        BUILDER.pop();

        BUILDER.comment("Elemental Foundries").push("foundry");
        FOUNDRY_VOLUME = BUILDER.comment("How loud they are, in percent (wool under one muffles it too, for everyone: an eighth for each block)")
                .defineInRange("volume", 100, 0, 200);
        BUILDER.pop();
    }

    public static final ModConfigSpec SPEC = BUILDER.build();

    private DustClientConfig() {}
}
