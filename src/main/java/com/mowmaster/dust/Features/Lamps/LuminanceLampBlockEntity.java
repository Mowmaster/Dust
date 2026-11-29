package com.mowmaster.dust.Features.Lamps;

import com.mowmaster.dust.DustRegistries.DustBlockEntityRegistry;
import com.mowmaster.dust.Features.Apparatus.still.ElementFilterable;
import com.mowmaster.dust.Features.DustComposition.DustElement;
import com.mowmaster.dust.Features.DustComposition.DustElements;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

// The Lamp of Luminance: burns Light or Radiance dust (whichever it takes in first; it keeps to that one until it has
// burned it all), each giving it a different job over a much wider area than the other lamps (RADIUS blocks):
//   Light      it lights up its area: each tick it picks a few spots at random within RADIUS (a sphere), and where one
//              is open air on a floor and dark (block light under DARK), it sets an invisible light there (vanilla's
//              light block, at full brightness). It remembers every light it set (lights) and takes them all away when
//              it goes out, switches to Radiance or is broken. At most MAX_LIGHTS at once.
//   Radiance   it wards its area instead: no creature spawns naturally within RADIUS blocks across, from the bottom of
//              the world to the top (RadianceWards; spawners, eggs, breeding and so on still work)
// Its filter (ElementFilterable): right-click it with Research Notes open at Light's or Radiance's page, or with that
// element's dust or crystal, and it takes in only that element (its symbol shows on the lamp's underside:
// Client/LuminanceLampRenderer); shears clear it. Any other element is refused.
// Clients get the filter and what it's burning with the rest of its data (the hue: a soft light yellow either way).
public class LuminanceLampBlockEntity extends LampBlockEntity implements ElementFilterable
{
    public static final int RADIUS = 32;
    public static final int MAX_LIGHTS = 512;
    // Darker than this (block light) and it sets a light; tries this many spots a tick
    private static final int DARK = 8;
    private static final int TRIES = 6;
    public static final int COLOR = 0xFFF2A6;

    private @Nullable DustElement filter;
    // The element it's burning now (null: none yet, or it burned out)
    private @Nullable DustElement burning;
    private final List<Long> lights = new ArrayList<>();

    public LuminanceLampBlockEntity(BlockPos pos, BlockState state)
    {
        super(DustBlockEntityRegistry.LUMINANCE_LAMP.get(), pos, state);
    }

    public static boolean usable(@Nullable DustElement element)
    {
        return DustElements.LIGHT.equals(element) || DustElements.RADIANCE.equals(element);
    }

    public @Nullable DustElement filter() { return filter; }

    // What it burns (for its fuel message): what's in it, else what its filter asks for, else Light
    @Override
    public DustElement element()
    {
        if (burning != null) return burning;
        return filter != null ? filter : DustElements.LIGHT;
    }

    @Override
    public int color()
    {
        return COLOR;
    }

    @Override
    public int radius()
    {
        return RADIUS;
    }

    // A Radiance ward reaches from the bottom of the world to the top
    @Override
    public boolean column()
    {
        return DustElements.RADIANCE.equals(burning);
    }

    // Light or Radiance (only its filter's, if it has one), and only what it's already burning while it has any
    @Override
    protected boolean burns(DustElement element)
    {
        if (!usable(element) || (filter != null && !filter.equals(element))) return false;
        return fuel() <= 0 || burning == null || burning.equals(element);
    }

    @Override
    protected void gathered(DustElement element)
    {
        if (element.equals(burning)) return;
        burning = element;
        // Switching to Radiance: the lights it set go
        if (DustElements.RADIANCE.equals(element) && level instanceof ServerLevel server) clearLights(server);
        sync();
    }

    @Override
    protected void litChanged(boolean lit)
    {
        if (lit || !(level instanceof ServerLevel server)) return;
        clearLights(server);
        burning = null;
    }

    @Override
    public void setFilter(@Nullable DustElement element)
    {
        if (element != null && !usable(element)) return;
        filter = element;
        sync();
    }

    // ---- working ----

    @Override
    protected void work(ServerLevel level)
    {
        if (DustElements.RADIANCE.equals(burning)) {
            RadianceWards.mark(level, worldPosition);
            return;
        }
        if (lights.size() >= MAX_LIGHTS) return;
        RandomSource random = level.getRandom();
        for (int i = 0; i < TRIES; i++) {
            BlockPos at = randomSpot(random);
            if (at == null || !level.isLoaded(at) || !level.getBlockState(at).isAir()) continue;
            if (!level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP)) continue;
            if (level.getBrightness(LightLayer.BLOCK, at) >= DARK) continue;
            level.setBlock(at, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 15), Block.UPDATE_ALL);
            lights.add(at.asLong());
            setChanged();
        }
    }

    // A random block within RADIUS (a sphere), or null if the pick fell outside it
    private @Nullable BlockPos randomSpot(RandomSource random)
    {
        int dx = random.nextInt(2 * RADIUS + 1) - RADIUS, dy = random.nextInt(2 * RADIUS + 1) - RADIUS, dz = random.nextInt(2 * RADIUS + 1) - RADIUS;
        if (dx * dx + dy * dy + dz * dz > RADIUS * RADIUS) return null;
        return worldPosition.offset(dx, dy, dz);
    }

    // Takes away the lights it set (only where its light still is: a block put there since stays)
    private void clearLights(ServerLevel level)
    {
        if (lights.isEmpty()) return;
        for (long packed : lights) {
            BlockPos at = BlockPos.of(packed);
            if (level.isLoaded(at) && level.getBlockState(at).is(Blocks.LIGHT)) level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
        lights.clear();
        setChanged();
    }

    // Broken: its lights go with it
    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state)
    {
        super.preRemoveSideEffects(pos, state);
        if (level instanceof ServerLevel server) clearLights(server);
    }

    // ---- the player's view ----

    // Its fuel, then its filter
    @Override
    public void tellFuel(Player player)
    {
        super.tellFuel(player);
        if (filter != null) player.sendSystemMessage(Component.translatable("dust.lamp.filtered",
                com.mowmaster.dust.Features.DustComposition.ElementNames.forViewer(filter, player)));
    }

    // ---- saving (and what clients get) ----

    @Override
    protected void saveAdditional(ValueOutput output)
    {
        super.saveAdditional(output);
        if (filter != null) output.store("filter", DustElements.CODEC, filter);
        if (burning != null) output.store("burning", DustElements.CODEC, burning);
        output.store("lights", com.mojang.serialization.Codec.LONG.listOf(), List.copyOf(lights));
    }

    @Override
    protected void loadAdditional(ValueInput input)
    {
        filter = input.read("filter", DustElements.CODEC).orElse(null);
        burning = input.read("burning", DustElements.CODEC).orElse(null);
        lights.clear();
        input.read("lights", com.mojang.serialization.Codec.LONG.listOf()).ifPresent(lights::addAll);
        super.loadAdditional(input);
    }
}
