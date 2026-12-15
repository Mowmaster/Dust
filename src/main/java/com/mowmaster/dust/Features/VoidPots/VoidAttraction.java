package com.mowmaster.dust.Features.VoidPots;

import com.mowmaster.dust.Features.DustComposition.CrystalElements;
import com.mowmaster.dust.Features.DustComposition.DustElement;
import com.mowmaster.dust.Features.EffectScrolls.DustEntities.ElementalOrbs.ElementOrbEntity;
import com.mowmaster.dust.Features.Spells.voidrift.VoidStorage;
import com.mowmaster.dust.mixin.ExperienceOrbAccessor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

// The void's pull on experience orbs and dust orbs (ElementOrbEntity): a placed Void Pot (VoidPotBlock's ticker) and a
// Void Sack lying on the ground (VoidSackItem) draw the ones within RANGE blocks to them, harder the nearer they are
// (as an orb follows a player), and those that reach them go into the void (VoidStorage): experience as experience,
// dust orbs as their element's dust items.
public final class VoidAttraction
{
    public static final double RANGE = 8.0;
    // This near the centre, an orb is taken
    private static final double TAKEN_WITHIN = 0.8;

    private VoidAttraction() {}

    // Pulls the orbs near center towards it, and takes those that reached it (server; call every tick or two)
    public static void pull(ServerLevel level, Vec3 center)
    {
        AABB area = new AABB(center, center).inflate(RANGE);
        VoidStorage storage = null;
        for (Entity orb : level.getEntitiesOfClass(Entity.class, area, VoidAttraction::isOrb)) {
            if (!orb.isAlive()) continue;
            Vec3 toward = center.subtract(orb.position());
            double distance = toward.length();
            if (distance > RANGE) continue;
            if (distance < TAKEN_WITHIN) {
                if (storage == null) storage = VoidStorage.get(level.getServer());
                take(storage, orb);
                continue;
            }
            double power = 1.0 - distance / RANGE;
            orb.setDeltaMovement(orb.getDeltaMovement().add(toward.normalize().scale(power * power * 0.12)));
            // Sent to the clients (orbs move themselves on both sides)
            orb.syncVelocity = true;
        }
    }

    public static boolean isOrb(Entity entity)
    {
        return entity instanceof ExperienceOrb || entity instanceof ElementOrbEntity;
    }

    // An experience orb or a dust orb into the void; false if it's neither
    public static boolean take(VoidStorage storage, Entity orb)
    {
        if (orb instanceof ExperienceOrb experience) {
            // A merged orb is count orbs of its value
            int count = Math.max(1, ((ExperienceOrbAccessor) experience).dust$getCount());
            storage.addExperience(experience.getValue() * count);
            orb.discard();
            return true;
        }
        if (orb instanceof ElementOrbEntity dust) {
            DustElement element = dust.getElement();
            int left = dust.getValue();
            while (left > 0) {
                ItemStack stack = CrystalElements.dustOf(element, Math.min(64, left));
                // An element with no dust item: the rest is simply gone
                if (stack.isEmpty()) break;
                storage.add(stack);
                left -= stack.getCount();
            }
            orb.discard();
            return true;
        }
        return false;
    }
}
