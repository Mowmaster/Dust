package com.mowmaster.dust.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mowmaster.dust.Features.Spells.mobeffects.SpiritWalk;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Spirit Form's own collisions (SpiritWalk). A spirit has noPhysics on (PlayerSpiritMixin), which would also make it drop
// through every floor; so move() is told it's off, and what the movement runs into is worked out by SpiritWalk instead.
@Mixin(Entity.class)
public abstract class EntitySpiritMixin
{
    @ModifyExpressionValue(method = "move", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/Entity;noPhysics:Z", opcode = org.objectweb.asm.Opcodes.GETFIELD))
    private boolean dust$spiritHasFloors(boolean noPhysics)
    {
        return noPhysics && !((Entity) (Object) this instanceof Player player && !player.isSpectator() && SpiritWalk.is(player));
    }

    @Inject(method = "collide(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;", at = @At("HEAD"), cancellable = true)
    private void dust$spiritCollide(Vec3 movement, CallbackInfoReturnable<Vec3> result)
    {
        if ((Entity) (Object) this instanceof Player player && SpiritWalk.is(player)) result.setReturnValue(SpiritWalk.collide(player, movement));
    }
}
