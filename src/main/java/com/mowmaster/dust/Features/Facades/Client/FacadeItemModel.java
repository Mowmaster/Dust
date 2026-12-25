package com.mowmaster.dust.Features.Facades.Client;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mowmaster.dust.Features.Facades.FacadeItem;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemModels;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4fc;
import org.jspecify.annotations.Nullable;

// A Facade's icon (item model type dust:facade): blank until it has taken a look, then that block's own icon inside the
// facade's wooden frame, so it can be told from the block itself.
//   { "type": "dust:facade", "blank": { an item model }, "frame": { an item model } }
public class FacadeItemModel implements ItemModel
{
    private final ItemModel blank;
    private final ItemModel frame;

    private FacadeItemModel(ItemModel blank, ItemModel frame)
    {
        this.blank = blank;
        this.frame = frame;
    }

    @Override
    public void update(ItemStackRenderState output, ItemStack stack, ItemModelResolver resolver, ItemDisplayContext context,
                       @Nullable ClientLevel level, @Nullable ItemOwner owner, int seed)
    {
        output.appendModelIdentityElement(this);
        BlockState look = FacadeItem.look(stack);
        if (look == null) {
            blank.update(output, stack, resolver, context, level, owner, seed);
            return;
        }
        frame.update(output, stack, resolver, context, level, owner, seed);
        ItemStack shown = new ItemStack(look.getBlock());
        if (!shown.isEmpty()) resolver.appendItemLayers(output, shown, context, level, owner, seed);
    }

    // As it's written in the item model file, before the models it names are loaded
    public record Unbaked(ItemModel.Unbaked blank, ItemModel.Unbaked frame) implements ItemModel.Unbaked
    {
        public static final MapCodec<Unbaked> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                ItemModels.CODEC.fieldOf("blank").forGetter(Unbaked::blank),
                ItemModels.CODEC.fieldOf("frame").forGetter(Unbaked::frame)
        ).apply(i, Unbaked::new));

        @Override
        public MapCodec<Unbaked> type()
        {
            return MAP_CODEC;
        }

        @Override
        public ItemModel bake(BakingContext context, Matrix4fc transform)
        {
            return new FacadeItemModel(blank.bake(context, transform), frame.bake(context, transform));
        }

        @Override
        public void resolveDependencies(Resolver resolver)
        {
            blank.resolveDependencies(resolver);
            frame.resolveDependencies(resolver);
        }
    }
}
