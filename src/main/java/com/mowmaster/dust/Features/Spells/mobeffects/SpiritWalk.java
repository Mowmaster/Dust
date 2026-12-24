package com.mowmaster.dust.Features.Spells.mobeffects;

import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.DustRegistries.DustEffectsRegistry;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;

// Spirit Form: walking through walls of any thickness (Spirit on yourself; a player whose soul is out of their body).
//   Walking      nothing stops them sideways, and their height doesn't change: blocks at their feet hold them up
//   Jumping      inside blocks, or with a ceiling overhead: up one block (into the ceiling). In the open: a normal jump
//   Sneaking     down one block into the floor; again every SINK_TICKS while held
//   Air          with air at their feet and nothing under them they fall, onto the next block down. Falling doesn't hurt
// No flying. The player's own client moves them, as always (players send the server where they are); the mixins
// EntitySpiritMixin and PlayerSpiritMixin call in here.
@EventBusSubscriber(modid = DustReferences.MODID)
public final class SpiritWalk
{
    private static final int SINK_TICKS = 6;
    // Ticks until a held sneak key sinks the local player again (client only: there's one local player)
    private static int sinkWait;

    private SpiritWalk() {}

    public static boolean is(Entity entity)
    {
        return entity instanceof Player player && player.hasEffect(DustEffectsRegistry.SPIRIT_FORM);
    }

    // The part of a movement a spirit really makes: all of it sideways and up; down only until something holds it up.
    // The server takes the client's word for it (it's told where the player went).
    public static Vec3 collide(Player player, Vec3 movement)
    {
        if (!player.level().isClientSide() || movement.y >= 0) return movement;
        if (inside(player, player.getY())) return new Vec3(movement.x, 0, movement.z);
        AABB box = player.getBoundingBox();
        AABB feet = new AABB(box.minX, box.minY, box.minZ, box.maxX, box.minY + 0.1, box.maxZ);
        // Shapes.collide: how far a box can go along an axis before one of these shapes stops it. Blocks the feet are
        // already in (walls beside them) don't count, only ones below.
        double down = Shapes.collide(Direction.Axis.Y, feet, player.level().getBlockCollisions(player, feet.expandTowards(0, movement.y, 0)), movement.y);
        return new Vec3(movement.x, down, movement.z);
    }

    // Whether the middle of their feet would be inside a block at this height
    private static boolean inside(Player player, double y)
    {
        double x = player.getX(), z = player.getZ();
        AABB point = new AABB(x - 0.05, y + 0.01, z - 0.05, x + 0.05, y + 0.06, z + 0.05);
        return player.level().getBlockCollisions(player, point).iterator().hasNext();
    }

    // A jump: true if it was a rise through blocks (no ordinary jump then)
    public static boolean jump(Player player)
    {
        if (!player.level().isClientSide() || !is(player)) return false;
        int feet = Mth.floor(player.getY() + 0.001);
        int to;
        if (inside(player, player.getY())) to = feet + 1;
        // Standing in the open under a ceiling (one or two blocks up): into it
        else if (inside(player, feet + 1)) to = feet + 1;
        else if (inside(player, feet + 2)) to = feet + 2;
        else return false;
        moveTo(player, to);
        return true;
    }

    // Every tick, for the player this client controls: sneaking sinks them
    public static void tick(Player player)
    {
        if (!player.isLocalPlayer()) return;
        if (!is(player) || !player.isShiftKeyDown()) {
            sinkWait = 0;
            return;
        }
        if (--sinkWait > 0 || !player.onGround()) return;
        sinkWait = SINK_TICKS;
        int to = Mth.ceil(player.getY() - 0.001) - 1;
        // Not out of the bottom of the world
        if (to >= player.level().getMinY()) moveTo(player, to);
    }

    private static void moveTo(Player player, int y)
    {
        player.setPos(player.getX(), y, player.getZ());
        Vec3 speed = player.getDeltaMovement();
        player.setDeltaMovement(speed.x, 0, speed.z);
    }

    @SubscribeEvent
    public static void onFall(LivingFallEvent event)
    {
        if (is(event.getEntity())) event.setCanceled(true);
    }
}
