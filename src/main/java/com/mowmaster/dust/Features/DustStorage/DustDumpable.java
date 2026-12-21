package com.mowmaster.dust.Features.DustStorage;

import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.Features.DustComposition.DustElement;
import com.mowmaster.dust.Features.Magic.ChunkAura;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.Map;

// A machine whose dust can be cleared out by hand: crouch-right-click it with an empty hand and whatever dust is left
// inside goes straight back into the aura (ChunkAura.release: the chunk's primals), and the machine starts afresh (a
// Still Tower or Pot forgets its element). For machines only (the Still's parts, the Mixer, Centrifuge, Cyclone,
// Crystalizer): Dust Jars and other storage keep their dust, as that's how they're picked up with it.
public interface DustDumpable
{
    // Empties the machine and returns what was in it (element -> amount; empty if there was nothing). Server only.
    Map<DustElement, Integer> dumpDust();

    // The crouch-right-click (its own class: event subscribers are classes)
    @EventBusSubscriber(modid = DustReferences.MODID)
    final class Handler
    {
        private Handler() {}

        @SubscribeEvent(priority = EventPriority.HIGH)
        public static void onRightClick(PlayerInteractEvent.RightClickBlock event)
        {
            if (!event.getEntity().isSecondaryUseActive() || !event.getEntity().getMainHandItem().isEmpty()) return;
            if (!(event.getLevel().getBlockEntity(event.getPos()) instanceof DustDumpable machine)) return;
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            if (!(event.getLevel() instanceof ServerLevel level)) return;
            Map<DustElement, Integer> dumped = machine.dumpDust();
            int total = 0;
            for (Map.Entry<DustElement, Integer> entry : dumped.entrySet()) {
                ChunkAura.release(level, event.getPos(), entry.getKey(), entry.getValue());
                total += entry.getValue();
            }
            if (total <= 0) {
                event.getEntity().sendOverlayMessage(Component.translatable("dust.machine.dump_empty"));
                return;
            }
            var pos = event.getPos();
            level.playSound(null, pos, SoundEvents.SAND_BREAK, SoundSource.BLOCKS, 0.8F, 1.4F);
            level.sendParticles(ParticleTypes.WHITE_ASH, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5, 20, 0.3, 0.3, 0.3, 0.02);
            event.getEntity().sendOverlayMessage(Component.translatable("dust.machine.dumped", total));
        }
    }
}
