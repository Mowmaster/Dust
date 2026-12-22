package com.mowmaster.dust.mixin.client;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

// Where a container screen's panel is (its protected fields), so the Void Sack's trash slot can sit against its edge
// (Features/VoidPots/Client/TrashSlotClient). Cast any AbstractContainerScreen to this.
@Mixin(AbstractContainerScreen.class)
public interface AbstractContainerScreenAccessor
{
    @Accessor("leftPos")
    int dust$getLeftPos();

    @Accessor("topPos")
    int dust$getTopPos();

    @Accessor("imageWidth")
    int dust$getImageWidth();

    @Accessor("imageHeight")
    int dust$getImageHeight();
}
