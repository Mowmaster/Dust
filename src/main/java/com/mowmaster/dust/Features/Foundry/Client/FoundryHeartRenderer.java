package com.mowmaster.dust.Features.Foundry.Client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mowmaster.dust.Features.Foundry.FoundryHeartBlock;
import com.mowmaster.dust.Features.Foundry.FoundryHeartBlockEntity;
import com.mowmaster.dust.Features.Foundry.FoundryLayout;
import com.mowmaster.dust.Features.Foundry.FoundryPattern;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

// A Foundry Heart showing its plan (FoundryHeartBlock): in every place that doesn't hold the right block yet
// (FoundryPattern), a half-size copy of the block that goes there, gently swelling and shrinking. Where another block is in
// the way, the copy swells right out of it. Each is drawn as the game draws a falling block (MovingBlockRenderState: the block
// with the light where it is).
public class FoundryHeartRenderer implements BlockEntityRenderer<FoundryHeartBlockEntity, FoundryHeartRenderer.State>
{
    private static final float SIZE = 0.5F, SWELL = 0.06F;
    private static final float IN_THE_WAY = 1.06F;

    public FoundryHeartRenderer(BlockEntityRendererProvider.Context context) {}

    private record Ghost(MovingBlockRenderState block, BlockPos offset, boolean inTheWay) {}

    public static class State extends BlockEntityRenderState
    {
        final List<Ghost> ghosts = new ArrayList<>();
        float time;
    }

    @Override
    public State createRenderState()
    {
        return new State();
    }

    @Override
    public AABB getRenderBoundingBox(FoundryHeartBlockEntity heart)
    {
        return new AABB(heart.getBlockPos()).inflate(1.1).expandTowards(0, 1, 0);
    }

    @Override
    public void extractRenderState(FoundryHeartBlockEntity heart, State state, float partialTick, Vec3 cameraPos, ModelFeatureRenderer.@Nullable CrumblingOverlay crumblingOverlay)
    {
        BlockEntityRenderer.super.extractRenderState(heart, state, partialTick, cameraPos, crumblingOverlay);
        state.ghosts.clear();
        if (!heart.isShowingPlan() || !(heart.getLevel() instanceof ClientLevel level)) return;
        state.time = level.getGameTime() + partialTick;
        BlockPos pos = heart.getBlockPos();
        Direction facing = heart.getBlockState().getValue(FoundryHeartBlock.FACING);
        for (int cell : FoundryPattern.wrong(level, pos, facing)) {
            BlockPos at = FoundryLayout.at(pos, facing, cell);
            BlockState there = level.getBlockState(at);
            MovingBlockRenderState block = new MovingBlockRenderState();
            block.randomSeedPos = at;
            block.blockPos = at;
            block.blockState = FoundryPattern.example(cell, facing);
            block.biome = level.getBiome(at);
            block.cardinalLighting = level.cardinalLighting();
            block.lightEngine = level.getLightEngine();
            state.ghosts.add(new Ghost(block, at.subtract(pos), !there.canBeReplaced()));
        }
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera)
    {
        for (Ghost ghost : state.ghosts) {
            float wave = 0.5F + 0.5F * Mth.sin(state.time * 0.12F + ghost.offset().getY() * 0.7F);
            float size = ghost.inTheWay() ? Mth.lerp(wave, 0.94F, IN_THE_WAY) : SIZE + SWELL * wave;
            poseStack.pushPose();
            poseStack.translate(ghost.offset().getX() + 0.5, ghost.offset().getY() + 0.5, ghost.offset().getZ() + 0.5);
            poseStack.scale(size, size, size);
            poseStack.translate(-0.5, -0.5, -0.5);
            //? if >=26.2 {
            collector.submitMovingBlock(poseStack, ghost.block(), 0);
            //?} else {
            /*collector.submitMovingBlock(poseStack, ghost.block());
            *///?}
            poseStack.popPose();
        }
    }
}
