package com.mowmaster.dust.Features.Facades.Client;

import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.DustRegistries.DustBlockRegistry;
import com.mowmaster.dust.Features.DustStorage.DustTubeBlock;
import com.mowmaster.dust.Features.Facades.FacadeBlockEntity;
import com.mowmaster.dust.Features.Facades.FacadeItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.ArrayList;
import java.util.List;

// Finding pipes in the walls again: while a player holds a Facade, a Glass Dust Tube or shears, the tubes inside facades
// within RANGE blocks show through whatever is in front of them, as brass lines the way they run.
// Drawn with the game's gizmos (Gizmos: simple shapes drawn for one tick, here on top of everything).
@EventBusSubscriber(modid = DustReferences.MODID, value = Dist.CLIENT)
public final class HiddenTubes
{
    private static final int RANGE = 16;
    private static final int LOOK_AGAIN = 10;
    private static final int COLOR = 0xFFFFC24A;
    private static final float WIDTH = 4F;

    private static final List<FacadeBlockEntity> NEAR = new ArrayList<>();
    private static int ticks;

    private HiddenTubes() {}

    private static boolean shows(ItemStack held)
    {
        return held.getItem() instanceof FacadeItem || held.is(DustBlockRegistry.DUST_TUBE.get().asItem()) || held.is(Items.SHEARS);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event)
    {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        LocalPlayer player = minecraft.player;
        if (level == null || player == null || !(shows(player.getMainHandItem()) || shows(player.getOffhandItem()))) {
            NEAR.clear();
            ticks = 0;
            return;
        }
        if (ticks++ % LOOK_AGAIN == 0) find(level, player.blockPosition());
        if (NEAR.isEmpty()) return;
        try (Gizmos.TemporaryCollection collecting = minecraft.collectPerTickGizmos()) {
            for (FacadeBlockEntity facade : NEAR) {
                if (facade.isRemoved() || facade.tube() == null) continue;
                Vec3 middle = Vec3.atCenterOf(facade.getBlockPos());
                Gizmos.cuboid(AABB.ofSize(middle, 0.3, 0.3, 0.3), GizmoStyle.stroke(COLOR, WIDTH / 2)).setAlwaysOnTop();
                for (Direction side : Direction.values()) {
                    if (DustTubeBlock.isJoined(facade.tube(), side)) Gizmos.line(middle, middle.add(side.getUnitVec3().scale(0.5)), COLOR, WIDTH).setAlwaysOnTop();
                }
            }
        }
    }

    // The facades near here with a tube in them
    private static void find(ClientLevel level, BlockPos middle)
    {
        NEAR.clear();
        for (int x = SectionPos.blockToSectionCoord(middle.getX() - RANGE); x <= SectionPos.blockToSectionCoord(middle.getX() + RANGE); x++) {
            for (int z = SectionPos.blockToSectionCoord(middle.getZ() - RANGE); z <= SectionPos.blockToSectionCoord(middle.getZ() + RANGE); z++) {
                if (!level.hasChunk(x, z)) continue;
                LevelChunk chunk = level.getChunk(x, z);
                for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
                    if (blockEntity instanceof FacadeBlockEntity facade && facade.tube() != null && facade.getBlockPos().closerThan(middle, RANGE)) NEAR.add(facade);
                }
            }
        }
    }
}
