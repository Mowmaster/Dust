package com.mowmaster.dust.mixin;

import com.mowmaster.dust.DustRegistries.DustEffectsRegistry;
import com.mowmaster.dust.Features.Spells.mobeffects.SpiritWalk;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Spirit Form: a player walks through blocks (SpiritWalk; its floors: EntitySpiritMixin). Player.tick sets noPhysics from isSpectator() every
// tick; right after it does, this turns it on for a player in Spirit Form (noPhysics: no collisions, no suffocating,
// and the server doesn't call it "moving wrongly").
@Mixin(Player.class)
public abstract class PlayerSpiritMixin
{
    @Inject(method = "tick", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/player/Player;noPhysics:Z", opcode = org.objectweb.asm.Opcodes.PUTFIELD, shift = At.Shift.AFTER))
    private void dust$spiritPassesThrough(CallbackInfo info)
    {
        Player self = (Player) (Object) this;
        if (self.hasEffect(DustEffectsRegistry.SPIRIT_FORM)) self.noPhysics = true;
        SpiritWalk.tick(self);
    }

    // They fit anywhere, so being inside a wall doesn't make them crouch or crawl
    @Inject(method = "canPlayerFitWithinBlocksAndEntitiesWhen", at = @At("HEAD"), cancellable = true)
    private void dust$spiritFits(CallbackInfoReturnable<Boolean> result)
    {
        if (SpiritWalk.is((Player) (Object) this)) result.setReturnValue(true);
    }
}
