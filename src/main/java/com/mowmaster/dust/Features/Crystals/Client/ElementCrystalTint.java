package com.mowmaster.dust.Features.Crystals.Client;

import com.mowmaster.dust.Features.DustComposition.DustElement;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

// An element's crystal blocks (Features/Crystals/ElementCrystals), one tint source per model tintindex (registered in
// DustClient): 0 white, 1 the crystal's colour (body), 2 the glints on it (glint). The same in hand as in the world. What
// flies off one as it's mined is the crystal's colour too.
public class ElementCrystalTint implements BlockTintSource
{
    private final int color;
    private final int particles;

    private ElementCrystalTint(int color, int particles)
    {
        this.color = color;
        this.particles = particles;
    }

    public static List<BlockTintSource> of(DustElement element)
    {
        int body = body(element.color());
        return List.of(new ElementCrystalTint(0xFFFFFFFF, body), new ElementCrystalTint(body, body), new ElementCrystalTint(glint(element.color()), body));
    }

    // Just the element's own colour on index 1 (the elemental trees' fruit)
    public static List<BlockTintSource> plain(DustElement element)
    {
        int color = 0xFF000000 | element.color();
        return List.of(new ElementCrystalTint(0xFFFFFFFF, 0xFFFFFFFF), new ElementCrystalTint(color, color));
    }

    // An element's colour as its crystal has it. Element colours are pure ones, which look like neon on a big block, so a
    // quarter of the way to grey (of the same brightness); and lifted if they're too dark for the texture to show.
    public static int body(int color)
    {
        int strongest = Math.max(color >> 16 & 0xFF, Math.max(color >> 8 & 0xFF, color & 0xFF));
        return lift(blend(color, strongest * 0x010101, 0.26F));
    }

    // The glints: over half way to white, less on a dark crystal
    public static int glint(int color)
    {
        int strongest = Math.max(color >> 16 & 0xFF, Math.max(color >> 8 & 0xFF, color & 0xFF));
        return blend(body(color), 0xFFFFFF, 0.45F + 0.2F * strongest / 255F);
    }

    // The darkest colours raised a little: tinted black (Chaos), a texture would be a flat shape
    public static int lift(int color)
    {
        int strongest = Math.max(color >> 16 & 0xFF, Math.max(color >> 8 & 0xFF, color & 0xFF));
        int up = Math.max(0, 96 - strongest) * 4 / 5;
        return 0xFF000000 | (color & 0xFFFFFF) + up * 0x010101;
    }

    // from towards to by this share (0 to 1), channel by channel; opaque
    private static int blend(int from, int to, float share)
    {
        int mixed = 0xFF000000;
        for (int shift = 0; shift <= 16; shift += 8) {
            int a = from >> shift & 0xFF, b = to >> shift & 0xFF;
            mixed |= Math.round(a + (b - a) * share) << shift;
        }
        return mixed;
    }

    @Override
    public int color(BlockState state)
    {
        return color;
    }

    @Override
    public int colorAsTerrainParticle(BlockState state, BlockAndTintGetter level, BlockPos pos)
    {
        return particles;
    }
}
