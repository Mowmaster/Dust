package com.mowmaster.dust.Features.Foundry.Client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.Features.Apparatus.still.StillFireboxRenderer;
import com.mowmaster.dust.Features.DustComposition.DustElement;
import com.mowmaster.dust.Features.DustComposition.DustElements;
import com.mowmaster.dust.Features.Foundry.FoundryBlockEntity;
import com.mowmaster.dust.Features.Foundry.FoundryLayout;
import com.mowmaster.dust.Features.Foundry.FoundryMotion;
import com.mowmaster.dust.Features.Machines.Client.StationRendering;
import com.mowmaster.mowlib.guide.client.GuideContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.standalone.SimpleUnbakedStandaloneModel;
import net.neoforged.neoforge.client.model.standalone.StandaloneModelKey;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

// The parts of an Elemental Foundry that move or glow (the rest is its blocks' own models), where FoundryMotion has them:
//   the bellows on both sides (their folds and top boards), the heart (a fire crystal in two spinning hoops) swelling with
//   each beat, the two toothed rollers in the hopper and what's going down between them, the jaws, the flywheel with its rod
//   and slider at the back, the chimneys' lids, and the needles and lids of the two gauges that are its eyes
//   glowing: the embers, the fire in its mouth and behind its heart, the words on its front (in the ancient script), and the dust in its veins: Fire
//   up the front columns and Air up the sides, as high as it's full of them, Air and Fracture in the pipes on the front
// Models: models/block/foundry/<name>.json, each made about the point it moves round. Points here are pixels on the whole
// foundry, facing north (FoundryLayout).
public class FoundryRenderer implements BlockEntityRenderer<FoundryBlockEntity, FoundryRenderer.State>
{
    private static final String[] MODELS = {"bellows_fold", "bellows_top", "bellows_rod", "roller", "hoop", "crystal", "jaw_top", "jaw_low", "lid_half", "lid_shut",
            "needle", "wheel", "rod", "slider", "cap", "glow", "halo", "runes", "vein"};
    private static final Map<String, StandaloneModelKey<BlockStateModelPart>> KEYS = new HashMap<>();

    static {
        for (String name : MODELS) KEYS.put(name, new StandaloneModelKey<>(() -> "dust:foundry_" + name));
    }

    // The words on its front, from nearly out to white hot (0xRRGGBB)
    private static final int[] HEAT = {0x571004, 0xA82A08, 0xE8590F, 0xFF8F24, 0xFFC65A, 0xFFE9B0};
    // What glows: drawn just as bright as it is, whatever the light and whichever way it faces, as mobs' eyes are
    private static final RenderType GLOW = RenderTypes.eyes(TextureAtlas.LOCATION_BLOCKS);
    private static final int[] NO_TINT = BlockModelRenderState.EMPTY_TINTS;
    private static final int BRIGHT = StationRendering.FULL_BRIGHT;

    // The bellows: the board they stand on, and how high the top one goes; how many folds, each this high in the model
    private static final float BELLOWS_BOTTOM = 20, BELLOWS_FLAT = 27, BELLOWS_FULL = 43.5F, FOLD_HEIGHT = 4;
    private static final int FOLDS = 6;
    // The crank: how far out its pin is, and how long the rod is
    private static final float CRANK = 6, ROD = 10;
    // The grooves dust shows in, up each column (bottom and top of each stretch between the collars)
    private static final float[][] VEIN = {{9, 14}, {16, 26}, {28, 38}, {40, 45}};
    private static final float VEIN_LENGTH = 30;

    private final ItemModelResolver itemModelResolver;

    public FoundryRenderer(BlockEntityRendererProvider.Context context)
    {
        this.itemModelResolver = context.itemModelResolver();
    }

    // Called from DustClient's ModelEvent.RegisterStandalone handler
    public static void registerModels(ModelEvent.RegisterStandalone event)
    {
        KEYS.forEach((name, key) -> event.register(key, SimpleUnbakedStandaloneModel.simpleModelWrapper(
                Identifier.fromNamespaceAndPath(DustReferences.MODID, "block/foundry/" + name))));
    }

    public static class State extends BlockEntityRenderState
    {
        Direction facing = Direction.NORTH;
        float lungs, heart, jaw, heat, eyes, caps, rollers, wheel;
        float time;
        float fire, air, fracture;
        boolean lit;
        final ItemStackRenderState chewing = new ItemStackRenderState();
        float chewed;
        // The light on what's inside, on each side, at the back and on top
        int inside, west, east, back, top, front;
    }

    @Override
    public State createRenderState()
    {
        return new State();
    }

    @Override
    public AABB getRenderBoundingBox(FoundryBlockEntity foundry)
    {
        BlockPos heart = foundry.getBlockPos();
        return new AABB(heart).inflate(1.1).expandTowards(0, 1.4, 0);
    }

    @Override
    public int getViewDistance()
    {
        return 96;
    }

    @Override
    public void extractRenderState(FoundryBlockEntity foundry, State state, float partialTick, Vec3 cameraPos, ModelFeatureRenderer.@Nullable CrumblingOverlay crumblingOverlay)
    {
        BlockEntityRenderer.super.extractRenderState(foundry, state, partialTick, cameraPos, crumblingOverlay);
        FoundryMotion motion = foundry.motion();
        Level level = foundry.getLevel();
        state.facing = foundry.facing();
        state.lungs = motion.lungs.at(partialTick);
        state.heart = motion.heart.at(partialTick);
        state.jaw = motion.jaw.at(partialTick);
        state.heat = motion.heat.at(partialTick);
        state.eyes = motion.eyes.at(partialTick);
        state.caps = motion.caps.at(partialTick);
        state.rollers = motion.rollers.at(partialTick);
        state.wheel = motion.wheel.at(partialTick);
        state.time = GuideContext.ticks(level, partialTick);
        state.lit = foundry.amount(DustElements.FIRE) > 0;
        state.fire = foundry.dustShare(DustElements.FIRE);
        state.air = foundry.dustShare(DustElements.AIR);
        state.fracture = foundry.dustShare(DustElements.FRACTURE);
        state.chewed = foundry.breathShare(partialTick);
        if (state.chewed >= 0 && !foundry.chewing().isEmpty()) itemModelResolver.updateForTopItem(state.chewing, foundry.chewing(), ItemDisplayContext.GROUND, level, null, 0);
        else state.chewing.clear();
        state.inside = state.lightCoords;
        state.west = light(level, foundry, FoundryLayout.cell(0, 1, 1), state.lightCoords);
        state.east = light(level, foundry, FoundryLayout.cell(2, 1, 1), state.lightCoords);
        state.back = light(level, foundry, FoundryLayout.cell(1, 1, 2), state.lightCoords);
        state.top = light(level, foundry, FoundryLayout.HOPPER, state.lightCoords);
        state.front = light(level, foundry, FoundryLayout.WINDOW, state.lightCoords);
    }

    // The light falling on one of the foundry's own blocks (a guide scene has no level: as bright as the rest)
    private static int light(@Nullable Level level, FoundryBlockEntity foundry, int cell, int without)
    {
        if (level == null) return without;
        BlockPos pos = FoundryLayout.at(foundry.getBlockPos(), foundry.facing(), cell);
        //? if >=26.3 {
        return net.minecraft.util.LightCoordsUtil.getLightCoords(level, pos);
        //?} else {
        /*return net.minecraft.client.renderer.LevelRenderer.getLightCoords(level, pos);
        *///?}
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera)
    {
        pose.pushPose();
        // Turned with the foundry, then measured in pixels from its front bottom west corner (the heart's block is 16 in)
        pose.translate(0.5, 0, 0.5);
        turn(pose, Axis.YP.rotationDegrees(StationRendering.yaw(state.facing)));
        pose.scale(1 / 16F, 1 / 16F, 1 / 16F);
        pose.translate(-24, -16, -24);

        bellows(state, pose, collector, state.west);
        pose.pushPose();
        // The other one: the same, turned round the foundry's middle
        pose.translate(24, 0, 24);
        turn(pose, Axis.YP.rotationDegrees(180));
        pose.translate(-24, 0, -24);
        bellows(state, pose, collector, state.east);
        pose.popPose();

        heart(state, pose, collector);
        rollers(state, pose, collector);
        mouth(state, pose, collector);
        eyes(state, pose, collector);
        flywheel(state, pose, collector);
        // The chimneys' lids, on hinges at the back
        for (float x : new float[] {8.5F, 39.5F}) {
            float flap = state.caps * (x < 24 ? 1F : 0.85F);
            part("cap", pose, collector, state.top, NO_TINT, x, 68, 48.5F, () -> turn(pose, Axis.XP.rotationDegrees(flap * 38)));
        }
        veins(state, pose, collector);
        pose.popPose();
    }

    // ---- the parts ----

    private static void bellows(State state, PoseStack pose, SubmitNodeCollector collector, int light)
    {
        float top = Mth.lerp(state.lungs, BELLOWS_FLAT, BELLOWS_FULL);
        float fold = (top - BELLOWS_BOTTOM) / FOLDS;
        for (int i = 0; i < FOLDS; i++) {
            float bottom = BELLOWS_BOTTOM + i * fold;
            // Squeezed, the leather bulges out a little
            float bulge = 1 + (1 - state.lungs) * 0.05F;
            part("bellows_fold", pose, collector, light, NO_TINT, 4, bottom, 24, () -> pose.scale(bulge, fold / FOLD_HEIGHT, 1));
        }
        part("bellows_top", pose, collector, light, NO_TINT, 4, top, 24, () -> {});
        // The rod the top board hangs from, up into the collar
        part("bellows_rod", pose, collector, light, NO_TINT, 4, top + 4, 24, () -> pose.scale(1, Math.max(0.01F, 47 - top - 4) / 16, 1));
    }

    private static void heart(State state, PoseStack pose, SubmitNodeCollector collector)
    {
        float size = (state.lit ? 1F : 0.86F) + state.heart * 0.2F;
        int color = state.lit ? dim(0.72F + state.heat * 0.1F + state.heart * 0.18F) : 0xFF4A3C3A;
        float spin = state.lit ? state.time * 1.2F : 20;
        part("crystal", pose, collector, state.lit ? BRIGHT : state.inside, new int[] {color}, 24, 28, 9, () -> {
            turn(pose, Axis.YP.rotationDegrees(spin));
            pose.scale(size, size, size);
        });
        // The glow behind it, breathing with the fire and flaring with each beat
        if (state.heat > 0.01F) glow("halo", pose, collector, dim(0.3F + state.heat * 0.4F + state.heart * 0.3F), 24, 28, 16.5F, () -> {});
        // Two hoops round it, spinning with the flywheel
        part("hoop", pose, collector, state.inside, NO_TINT, 24, 28, 9, () -> {
            turn(pose, Axis.YP.rotationDegrees(state.wheel * 0.35F));
            turn(pose, Axis.XP.rotationDegrees(24));
            pose.scale(0.86F, 0.86F, 0.86F);
        });
        part("hoop", pose, collector, state.inside, NO_TINT, 24, 28, 9, () -> {
            turn(pose, Axis.XP.rotationDegrees(state.wheel * 0.27F + 60));
            turn(pose, Axis.YP.rotationDegrees(35));
            pose.scale(0.74F, 0.74F, 0.74F);
        });
    }

    private static void rollers(State state, PoseStack pose, SubmitNodeCollector collector)
    {
        // Turning in towards each other, their teeth in step
        part("roller", pose, collector, state.top, NO_TINT, 12, 52.5F, 14.8F, () -> turn(pose, Axis.XP.rotationDegrees(state.rollers)));
        part("roller", pose, collector, state.top, NO_TINT, 12, 52.5F, 25.2F, () -> turn(pose, Axis.XP.rotationDegrees(30 - state.rollers)));
        if (state.chewing.isEmpty() || state.chewed > 0.7F) return;
        // What it's working on, drawn down between them
        float down = state.chewed / 0.7F;
        pose.pushPose();
        pose.translate(24, 60 - down * 11, 20);
        pose.scale(10, 10 * (1 - down * 0.35F), 10);
        turn(pose, Axis.YP.rotationDegrees(state.time * 5));
        state.chewing.submit(pose, collector, state.top, OverlayTexture.NO_OVERLAY, 0);
        pose.popPose();
    }

    private static void mouth(State state, PoseStack pose, SubmitNodeCollector collector)
    {
        // Jaws that slide apart, into the wall above and the floor below
        part("jaw_top", pose, collector, state.front, NO_TINT, 13, 8 + state.jaw * 6, 5.5F, () -> {});
        part("jaw_low", pose, collector, state.front, NO_TINT, 13, 2 - state.jaw * 3.9F, 5.5F, () -> {});
        if (state.heat <= 0.01F) return;
        glow("glow", pose, collector, dim(0.25F + state.heat * 0.75F), 16, 2, 16, () -> {});
        glow("runes", pose, collector, heat(0.12F + state.heat * 0.36F + state.heart * 0.2F), 16, 50, 0, () -> {});
        // The fire inside, higher as it breathes out
        BlockStateModelPart flame = Minecraft.getInstance().getModelManager().getStandaloneModel(StillFireboxRenderer.FLAME);
        if (flame == null) return;
        for (float x : new float[] {18, 30}) {
            pose.pushPose();
            pose.translate(x, 3.2F, 12);
            pose.scale(1.15F, 0.7F + state.heat * 0.75F, 1.15F);
            pose.translate(-8, -3, -8);
            pose.scale(16, 16, 16);
            collector.submitBlockModel(pose, Sheets.cutoutBlockItemSheet(), List.of(flame), new int[] {heat(0.35F + state.heat * 0.4F)}, BRIGHT, OverlayTexture.NO_OVERLAY, 0);
            pose.popPose();
        }
    }

    // Its eyes: the gauge on the left (as you face it) shows how much Fire it holds, the one on the right how hard it's
    // breathing; both blink
    private static void eyes(State state, PoseStack pose, SubmitNodeCollector collector)
    {
        float tremble = state.heat > 0.6F ? Mth.sin(state.time * 2.3F) * 4 : 0;
        needle(state, pose, collector, 33.5F, state.fire, tremble * 0.4F);
        needle(state, pose, collector, 14.5F, state.lit ? 0.25F + state.lungs * 0.6F : 0, tremble);
        String lid = state.eyes > 0.7F ? "lid_shut" : state.eyes > 0.3F ? "lid_half" : null;
        if (lid == null) return;
        for (float x : new float[] {14.5F, 33.5F}) part(lid, pose, collector, state.front, NO_TINT, x, 41.5F, 1.4F, () -> {});
    }

    private static void needle(State state, PoseStack pose, SubmitNodeCollector collector, float x, float value, float tremble)
    {
        // From half past seven round to half past four
        part("needle", pose, collector, state.front, NO_TINT, x, 41.5F, 2.1F, () -> turn(pose, Axis.ZP.rotationDegrees(-125 + 250 * value + tremble)));
    }

    // The flywheel, and the rod from its crank to the slider above it
    private static void flywheel(State state, PoseStack pose, SubmitNodeCollector collector)
    {
        float angle = state.wheel % 360;
        part("wheel", pose, collector, state.back, NO_TINT, 24, 28, 44, () -> turn(pose, Axis.ZP.rotationDegrees(angle)));
        float turned = angle * Mth.DEG_TO_RAD;
        float pinX = -CRANK * Mth.sin(turned), pinY = CRANK * Mth.cos(turned);
        float up = pinY + Mth.sqrt(ROD * ROD - pinX * pinX);
        float lean = (float) Math.toDegrees(Math.asin(pinX / ROD));
        part("rod", pose, collector, state.back, NO_TINT, 24 + pinX, 28 + pinY, 47, () -> turn(pose, Axis.ZP.rotationDegrees(lean)));
        part("slider", pose, collector, state.back, NO_TINT, 24, 28 + up, 44, () -> {});
    }

    // ---- dust ----

    private static void veins(State state, PoseStack pose, SubmitNodeCollector collector)
    {
        for (float x : new float[] {2, 43}) {
            vein(pose, collector, DustElements.FIRE, state.fire, x, 0.45F, 0);
            vein(pose, collector, DustElements.FRACTURE, state.fracture, x + 3, 47.55F, 180);
        }
        for (float z : new float[] {2, 43}) {
            vein(pose, collector, DustElements.AIR, state.air, 0.45F, z + 3, 90);
            vein(pose, collector, DustElements.AIR, state.air, 47.55F, z, -90);
        }
        // The pipes on the front: Air into the heart on one side, Fracture on the other and up to the rollers. Full or empty.
        if (state.air > 0) pipe(pose, collector, DustElements.AIR, 35, 20, 3, 5);
        if (state.fracture > 0) {
            pipe(pose, collector, DustElements.FRACTURE, 10, 20, 3, 5);
            pipe(pose, collector, DustElements.FRACTURE, 22, 39, 4, 6);
        }
    }

    // Dust up a column, share of the way: a piece in each stretch between the collars. turn: which way the groove faces
    // (degrees from north)
    private static void vein(PoseStack pose, SubmitNodeCollector collector, DustElement element, float share, float x, float z, float turn)
    {
        float left = share * VEIN_LENGTH;
        for (float[] stretch : VEIN) {
            float height = Math.min(left, stretch[1] - stretch[0]);
            if (height <= 0) return;
            glow("vein", pose, collector, dust(element), x, stretch[0], z, () -> {
                turn(pose, Axis.YP.rotationDegrees(turn));
                pose.scale(1, height / 10, 1);
            });
            left -= height;
        }
    }

    private static void pipe(PoseStack pose, SubmitNodeCollector collector, DustElement element, float x, float y, float width, float height)
    {
        glow("vein", pose, collector, dust(element), x, y, 4.2F, () -> pose.scale(width / 3, height / 10, 1));
    }

    // An element's colour, softened a little so it doesn't look like a light of pure red (0xAARRGGBB)
    private static int dust(DustElement element)
    {
        int color = element.color(), red = (color >> 16) & 0xFF, green = (color >> 8) & 0xFF, blue = color & 0xFF;
        return 0xFF000000 | (red + (255 - red) / 5) << 16 | (green + (255 - green) / 5) << 8 | (blue + (255 - blue) / 5);
    }

    // How bright something that glows is (0-1), as a tint: all its colours down by as much
    private static int dim(float brightness)
    {
        int level = Math.round(Mth.clamp(brightness, 0F, 1F) * 255);
        return 0xFF000000 | level << 16 | level << 8 | level;
    }

    // The colour of something this hot (0-1), 0xAARRGGBB
    private static int heat(float share)
    {
        float t = Mth.clamp(share, 0F, 0.999F) * (HEAT.length - 1);
        int i = (int) t;
        return 0xFF000000 | StationRendering.lerpColor(HEAT[i], HEAT[i + 1], t - i);
    }

    // ---- drawing ----

    // Only how it's turned (26.1.2 calls it mulPose; the build renames poseStack's own)
    private static void turn(PoseStack poseStack, org.joml.Quaternionfc by)
    {
        poseStack.rotate(by);
    }

    // One of the models, its own zero point at x, y, z (pixels), after placing it some more (place)
    private static void part(String name, PoseStack pose, SubmitNodeCollector collector, int light, int[] tints, float x, float y, float z, Runnable place)
    {
        draw(name, Sheets.cutoutBlockItemSheet(), pose, collector, light, tints, x, y, z, place);
    }

    // One that glows, in this colour
    private static void glow(String name, PoseStack pose, SubmitNodeCollector collector, int color, float x, float y, float z, Runnable place)
    {
        draw(name, GLOW, pose, collector, BRIGHT, new int[] {color}, x, y, z, place);
    }

    private static void draw(String name, RenderType type, PoseStack pose, SubmitNodeCollector collector, int light, int[] tints, float x, float y, float z, Runnable place)
    {
        BlockStateModelPart model = Minecraft.getInstance().getModelManager().getStandaloneModel(KEYS.get(name));
        if (model == null) return;
        pose.pushPose();
        pose.translate(x, y, z);
        place.run();
        pose.scale(16, 16, 16);
        collector.submitBlockModel(pose, type, List.of(model), tints, light, OverlayTexture.NO_OVERLAY, 0);
        pose.popPose();
    }
}
