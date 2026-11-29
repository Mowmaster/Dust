package com.mowmaster.dust.Features.Golems;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mowmaster.dust.DustReferences;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;

// What a Work Golem holds, for the golem panel players with reading glasses see (Client/GolemHud): the client asks
// (Request, while it looks at a golem, every few ticks) and the server answers (Contents) if the player can read
// (MowLib's ReadingSight) and is within REACH of it. Its fuel and carried items live only on the server, so they come
// this way; the rest comes along so the panel is drawn from one answer.
public final class GolemContentsPayload
{
    public static final double REACH = 16.0;

    private GolemContentsPayload() {}

    // Client -> server: what does this golem (entity id) hold?
    public record Request(int id) implements CustomPacketPayload
    {
        public static final Type<Request> TYPE = new Type<>(Identifier.fromNamespaceAndPath(DustReferences.MODID, "golem_contents_request"));
        public static final StreamCodec<ByteBuf, Request> STREAM_CODEC = ByteBufCodecs.VAR_INT.map(Request::new, Request::id);

        @Override
        public Type<Request> type()
        {
            return TYPE;
        }

        // Runs on the server's main thread
        public static void handle(Request request, IPayloadContext context)
        {
            if (!(context.player() instanceof ServerPlayer player) || !com.mowmaster.mowlib.reading.ReadingSight.canRead(player)) return;
            if (!(player.level().getEntity(request.id()) instanceof WorkGolem golem) || golem.distanceToSqr(player) > REACH * REACH) return;
            PacketDistributor.sendToPlayer(player, Contents.of(golem, player));
        }
    }

    // Server -> client: the golem's level and experience (next: what the next level needs, -1 at the top), fuel, order,
    // what it's doing (empty: nothing), how many runes it's linked to, its tool, accessories, armor and load, where its Ball
    // and Chain holds it ("": nowhere) and how many jobs wait for it
    public record Contents(int id, int level, int experience, int next, int fuel, String mode, Component doing, int linked,
                           ItemStack tool, List<ItemStack> accessories, List<ItemStack> armor, List<ItemStack> carried, int slots,
                           String anchor, int jobs)
            implements CustomPacketPayload
    {
        public static final Type<Contents> TYPE = new Type<>(Identifier.fromNamespaceAndPath(DustReferences.MODID, "golem_contents"));
        private static final Codec<Contents> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("id").forGetter(Contents::id),
                Codec.INT.fieldOf("level").forGetter(Contents::level),
                Codec.INT.fieldOf("experience").forGetter(Contents::experience),
                Codec.INT.fieldOf("next").forGetter(Contents::next),
                Codec.INT.fieldOf("fuel").forGetter(Contents::fuel),
                Codec.STRING.fieldOf("mode").forGetter(Contents::mode),
                ComponentSerialization.CODEC.fieldOf("doing").forGetter(Contents::doing),
                Codec.INT.fieldOf("linked").forGetter(Contents::linked),
                ItemStack.OPTIONAL_CODEC.fieldOf("tool").forGetter(Contents::tool),
                ItemStack.OPTIONAL_CODEC.listOf().fieldOf("accessories").forGetter(Contents::accessories),
                ItemStack.OPTIONAL_CODEC.listOf().fieldOf("armor").forGetter(Contents::armor),
                ItemStack.OPTIONAL_CODEC.listOf().fieldOf("carried").forGetter(Contents::carried),
                Codec.INT.fieldOf("slots").forGetter(Contents::slots),
                Codec.STRING.fieldOf("anchor").forGetter(Contents::anchor),
                Codec.INT.fieldOf("jobs").forGetter(Contents::jobs)
        ).apply(i, Contents::new));
        public static final StreamCodec<RegistryFriendlyByteBuf, Contents> STREAM_CODEC = ByteBufCodecs.fromCodecWithRegistries(CODEC);

        @Override
        public Type<Contents> type()
        {
            return TYPE;
        }

        public static Contents of(WorkGolem golem, ServerPlayer player)
        {
            int level = golem.golemLevel();
            int next = level < WorkGolem.TOP_LEVEL ? WorkGolem.experienceFor(level + 1) : -1;
            GolemJob doing = golem.doing();
            Component job = doing == null ? Component.empty() : Component.translatable("dust.golem.reading.doing",
                    Component.translatable("dust.golem.job." + doing.kind.name().toLowerCase(java.util.Locale.ROOT)), doing.target.toShortString());
            List<ItemStack> accessories = new ArrayList<>();
            if (!golem.accessoryStack().isEmpty()) accessories.add(golem.accessoryStack().copy());
            if (!golem.secondAccessoryStack().isEmpty()) accessories.add(golem.secondAccessoryStack().copy());
            List<ItemStack> armor = new ArrayList<>();
            for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                if (!golem.cosmetic(slot).isEmpty()) armor.add(golem.cosmetic(slot).copy());
            }
            List<ItemStack> carried = new ArrayList<>();
            for (ItemStack stack : golem.inventory().getItems()) if (!stack.isEmpty()) carried.add(stack.copy());
            return new Contents(golem.getId(), level, golem.experience(), next, golem.fuel(), golem.mode().id, job, golem.linkedRunes().size(),
                    golem.tool().copy(), accessories, armor, carried, golem.inventory().getContainerSize(),
                    golem.anchor() == null ? "" : golem.anchor().toShortString(), GolemJobs.openFor((net.minecraft.server.level.ServerLevel) golem.level(), golem));
        }
    }
}
