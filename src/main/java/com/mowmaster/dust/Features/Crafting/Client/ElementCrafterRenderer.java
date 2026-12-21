package com.mowmaster.dust.Features.Crafting.Client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.Features.Crafting.ElementCrafterBlockEntity;
import com.mowmaster.dust.Features.Crafting.ElementCrafterLayout;
import com.mowmaster.dust.Features.DustComposition.DustElement;
import com.mowmaster.dust.Features.Machines.Client.StationRendering;
import com.mowmaster.dust.Features.Machines.StationBlock;
import com.mowmaster.mowlib.client.GhostItemRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

// The Element Crafter's grid items, lying flat in their cells; the dust in each jar, filling it as it fills (the white
// dust block's texture tinted the jar's element colour); and the result floating over the grid, still, turned to the
// crafter's front (its labels, from MowLib's GhostItemRenderer, face the camera: the result's name above it, the dust
// it takes below)
public class ElementCrafterRenderer implements BlockEntityRenderer<ElementCrafterBlockEntity, ElementCrafterRenderer.State>
{
    // A grid item's size (blocks): about 2.2 pixels across, in a 3-pixel cell (NONE draws a model a whole block across)
    private static final float ITEM_SCALE = 0.14F;
    // entityCutout: an opaque texture (see-through pixels cut out), lit like an entity
    private static final RenderType DUST = RenderTypes.entityCutout(Identifier.fromNamespaceAndPath(DustReferences.MODID, "textures/block/blockofdust_white.png"));
    // Kept just inside the glass, so the two don't flicker where they'd touch
    private static final double INSET = 0.05;
    // How far the result sits above (here: below) where MowLib's ghosts float
    private static final float RAISED = -2 / 16F;
    // The result: where it floats over the grid (where MowLib's ghosts float over a block's top), its size, and its labels'
    // heights from its centre (as MowLib's ghosts)
    private static final Vec3 RESULT_AT = new Vec3(0.5, 1.45 + RAISED, 0.5);
    private static final float RESULT_SIZE = 0.675F;
    // The item sits RAISED off MowLib's ghosts' height; the labels stay where theirs are
    private static final float LABEL_ABOVE = 0.6F - RAISED, LABEL_BELOW = -0.3F - RAISED;
    // Block and sky light both at full: it glows the same in the dark
    private static final int FULL_BRIGHT = 0xF000F0;

    private final ItemModelResolver itemModelResolver;
    private final GhostItemRenderer ghostRenderer;

    public ElementCrafterRenderer(BlockEntityRendererProvider.Context context)
    {
        this.itemModelResolver = context.itemModelResolver();
        this.ghostRenderer = new GhostItemRenderer(context.itemModelResolver(), context.font());
    }

    public static class State extends BlockEntityRenderState
    {
        final ItemStackRenderState[] cells = new ItemStackRenderState[ElementCrafterLayout.CELLS];
        // The result, if there is one, and its labels
        final ItemStackRenderState result = new ItemStackRenderState();
        boolean hasResult;
        net.minecraft.network.chat.@Nullable Component label;
        net.minecraft.network.chat.@Nullable Component below;
        // Each jar's dust: its colour (0xAARRGGBB) and how high it stands (pixels); no dust: the height is the bottom
        final int[] jarColors = new int[ElementCrafterLayout.JARS];
        final double[] jarFills = new double[ElementCrafterLayout.JARS];
        Direction facing = Direction.NORTH;

        State()
        {
            for (int i = 0; i < cells.length; i++) cells[i] = new ItemStackRenderState();
        }
    }

    @Override
    public State createRenderState()
    {
        return new State();
    }

    @Override
    public void extractRenderState(ElementCrafterBlockEntity crafter, State state, float partialTick, Vec3 cameraPos,
                                   ModelFeatureRenderer.@Nullable CrumblingOverlay crumblingOverlay)
    {
        BlockEntityRenderer.super.extractRenderState(crafter, state, partialTick, cameraPos, crumblingOverlay);
        for (int i = 0; i < ElementCrafterLayout.CELLS; i++) {
            // NONE: the model untransformed, centred on its middle. GROUND (as the other stations use) nudges every model
            // up its own y axis (2 or 3 model pixels), which lying flat becomes a shift towards one edge of the cell.
            itemModelResolver.updateForTopItem(state.cells[i], crafter.getCell(i), ItemDisplayContext.NONE, crafter.getLevel(), null, i);
        }
        for (int jar = 0; jar < ElementCrafterLayout.JARS; jar++) {
            DustElement element = crafter.jarElement(jar);
            state.jarColors[jar] = element == null ? 0xFFFFFFFF : 0xFF000000 | element.color();
            state.jarFills[jar] = element == null ? ElementCrafterLayout.FILL_BOTTOM : ElementCrafterLayout.fillHeight(crafter.jarAmount(jar));
        }
        state.hasResult = !crafter.getGhosts().isEmpty();
        if (state.hasResult) {
            com.mowmaster.mowlib.ghost.GhostItem ghost = crafter.getGhosts().get(0);
            itemModelResolver.updateForTopItem(state.result, ghost.stack(), ItemDisplayContext.GROUND, crafter.getLevel(), null, ElementCrafterLayout.CELLS);
            state.label = ghost.label();
            state.below = ghost.below().orElse(null);
        }
        state.facing = crafter.getBlockState().getValue(StationBlock.FACING);
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector submitNodeCollector, CameraRenderState camera)
    {
        for (int i = 0; i < ElementCrafterLayout.CELLS; i++) {
            StationRendering.flatItem(state.cells[i], ElementCrafterLayout.cellCentre(i), state.facing, 0, ITEM_SCALE, state.lightCoords, poseStack, submitNodeCollector);
        }
        for (int jar = 0; jar < ElementCrafterLayout.JARS; jar++) {
            if (state.jarFills[jar] <= ElementCrafterLayout.FILL_BOTTOM) continue;
            double[] inside = ElementCrafterLayout.jarInside(jar);
            StationRendering.box(DUST, inside[0] + INSET, ElementCrafterLayout.FILL_BOTTOM, inside[1] + INSET,
                    inside[2] - INSET, state.jarFills[jar], inside[3] - INSET, state.jarColors[jar], state.lightCoords,
                    state.facing, poseStack, submitNodeCollector);
        }
        if (state.hasResult) submitResult(state, poseStack, submitNodeCollector, camera);
    }

    // The result over the grid: still (no bobbing, pulsing or turning to the camera), facing the crafter's front (the side
    // the player stood on to place it: facing is the way they looked), at full brightness; its labels face the camera
    private void submitResult(State state, PoseStack poseStack, SubmitNodeCollector submitNodeCollector, CameraRenderState camera)
    {
        poseStack.pushPose();
        poseStack.translate(RESULT_AT.x, RESULT_AT.y, RESULT_AT.z);
        if (state.label != null) ghostRenderer.submitLabel(state.label, LABEL_ABOVE, poseStack, submitNodeCollector, camera);
        if (state.below != null) ghostRenderer.submitLabel(state.below, LABEL_BELOW, poseStack, submitNodeCollector, camera);
        poseStack.rotate(com.mojang.math.Axis.YP.rotationDegrees(180 - state.facing.toYRot()));
        poseStack.scale(RESULT_SIZE, RESULT_SIZE, RESULT_SIZE);
        state.result.submit(poseStack, submitNodeCollector, FULL_BRIGHT, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, 0);
        poseStack.popPose();
    }

    // The ghost floats above the block: draw while that's in view too
    @Override
    public AABB getRenderBoundingBox(ElementCrafterBlockEntity crafter)
    {
        return GhostItemRenderer.boundingBox(crafter.getBlockPos(), crafter.getGhosts());
    }
}
