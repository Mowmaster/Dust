package com.mowmaster.dust.Features.Foundry;

import com.mojang.serialization.Codec;
import com.mowmaster.dust.DustConfig;
import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.DustRegistries.DustBlockEntityRegistry;
import com.mowmaster.dust.DustRegistries.DustBlockRegistry;
import com.mowmaster.dust.Features.DustComposition.DustElement;
import com.mowmaster.dust.Features.DustComposition.DustElements;
import com.mowmaster.dust.Features.DustComposition.ElementNames;
import com.mowmaster.dust.Features.DustStorage.DustNetwork;
import com.mowmaster.dust.Features.DustStorage.IDustHolder;
import com.mowmaster.dust.Features.Magic.ChunkAura;
import com.mowmaster.mowlib.blockentity.CBSyncedBlockEntity;
import com.mowmaster.mowlib.guide.GuideAnimated;
import com.mowmaster.mowlib.storage.StorageInteractions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemStacksResourceHandler;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// An Elemental Foundry's heart: a furnace of 36 blocks that smelts in bulk on element dust, and breathes as it does.
//   dust       from Glass Dust Tubes under any of its nine bottom blocks (or a jar right under one): it draws what it wants
//              every DRAW_TICKS (Fire, Air, Fracture, whatever a recipe waiting takes), holding foundry.dust_held of each,
//              and takes what's poured into it (redstone on a tube). None of it can be drawn back out.
//   in         things dropped in the top (or clicked in by hand) go into its SLOTS slots, whatever they are; hoppers, pipes
//              and golems can put in what it has a use for, at any of its blocks. Nothing can be taken out that way.
//   a breath   while there's Fire dust and something to do: foundry.breath_ticks long. It breathes in, and as it breathes out
//              (WORK_AT of the way) it works through foundry.items_per_breath things at once (FoundryWork)
//   out        what's made is spat out of the mouth, straight into a container standing right in front of it if there is
//              one, with the experience. If the way is blocked (or the container is full) it holds its breath until it isn't.
//   redstone   a signal into any of its blocks pauses it
// built: what each of its 36 blocks was (FoundryForming), for when it comes apart (comeApart): the blocks go back, what
// was in it drops, and its dust slips away into the chunk's aura.
// Clients get only what shows (saveShown), and play the breath, the bellows, the heartbeat and the sounds by themselves
// (FoundryMotion, Client/FoundryEffects).
@EventBusSubscriber(modid = DustReferences.MODID)
public class FoundryBlockEntity extends CBSyncedBlockEntity implements IDustHolder, GuideAnimated
{
    public static final int SLOTS = 27;
    private static final int DRAW_TICKS = 10;
    private static final int DRAW_AMOUNT = 200;
    private static final int SWALLOW_TICKS = 4;
    private static final int SHOW_TICKS = 20;
    private static final int CHECK_TICKS = 100;
    private static final int SPIT_TICKS = 2;
    private static final int BLOCKED_TICKS = 20;
    // How far through a breath it does its work (the mouth opens for it: FoundryMotion)
    public static final float WORK_AT = 0.75F;

    // What clients are told as it happens (Level.blockEvent)
    public static final int EVENT_BORN = 0;
    public static final int EVENT_SPIT = 1;
    public static final int EVENT_GULP = 2;

    // Things waiting to be smelted. From outside, only what it has a use for goes in, and nothing comes out.
    private final class Waiting extends ItemStacksResourceHandler
    {
        Waiting()
        {
            super(SLOTS);
        }

        @Override
        public boolean isValid(int slot, ItemResource resource)
        {
            return level != null && FoundryWork.uses(level, resource.toStack(1));
        }

        @Override
        public int extract(int slot, ItemResource resource, int amount, TransactionContext transaction)
        {
            return 0;
        }

        @Override
        protected void onContentsChanged(int slot, ItemStack before)
        {
            changed();
        }

        // As much of a stack as fits, onto the same thing first, then into empty slots; returns how many went in
        int add(ItemStack stack)
        {
            int left = stack.getCount();
            for (int pass = 0; pass < 2; pass++) {
                for (int slot = 0; slot < SLOTS && left > 0; slot++) {
                    ItemStack held = stacks.get(slot);
                    if (pass == 0 ? held.isEmpty() || !ItemStack.isSameItemSameComponents(held, stack) : !held.isEmpty()) continue;
                    int fits = Math.min(left, stack.getMaxStackSize() - held.getCount());
                    if (fits <= 0) continue;
                    stacks.set(slot, stack.copyWithCount(held.getCount() + fits));
                    left -= fits;
                }
            }
            if (left < stack.getCount()) changed();
            return stack.getCount() - left;
        }

        void take(int slot, int count)
        {
            ItemStack rest = stacks.get(slot).copyWithCount(stacks.get(slot).getCount() - count);
            stacks.set(slot, rest.isEmpty() ? ItemStack.EMPTY : rest);
            changed();
        }

        List<ItemStack> view()
        {
            return Collections.unmodifiableList(stacks);
        }
    }

    private final Waiting waiting = new Waiting();
    private final List<BlockState> built = new ArrayList<>();
    // What it has made and not spat out yet, and how many it spits at a time
    private final List<ItemStack> mouth = new ArrayList<>();
    private int mouthful = 8;
    private float experience;
    private final Map<DustElement, Integer> dust = new LinkedHashMap<>();
    // Ticks into this breath, or -1 between breaths; how long this one is
    private int breath = -1;
    private int breathTicks = 40;
    private boolean paused;
    private boolean checkPower = true;
    private boolean blocked;
    private boolean apart;
    // Something came in or dust arrived: worth looking for work again
    private boolean changed = true;
    // What it's working on (what clients see going down between the rollers)
    private ItemStack chewing = ItemStack.EMPTY;
    // How full it last was, for the comparators round it
    private int lastFullness;
    // The dust clients were last told of
    private Map<DustElement, Integer> shownDust = Map.of();

    // How it moves (clients, and guide scenes)
    private final FoundryMotion motion = new FoundryMotion();

    public FoundryBlockEntity(BlockPos pos, BlockState state)
    {
        super(DustBlockEntityRegistry.ELEMENTAL_FOUNDRY.get(), pos, state);
    }

    public Direction facing()
    {
        return getBlockState().getValue(FoundryCellBlock.FACING);
    }

    private void changed()
    {
        changed = true;
        setChanged();
    }

    // ---- what it was built from ----

    void setBuiltFrom(List<BlockState> blocks)
    {
        built.clear();
        built.addAll(blocks);
        setChanged();
    }

    public BlockState builtFrom(int cell)
    {
        return cell < built.size() ? built.get(cell) : FoundryPattern.example(cell, facing());
    }

    // Whether this position still holds the foundry's own block
    private boolean isWhole(Level level, int cell)
    {
        BlockState state = level.getBlockState(FoundryLayout.at(worldPosition, facing(), cell));
        return state.getBlock() instanceof FoundryCellBlock block && block.cell(state) == cell && state.getValue(FoundryCellBlock.FACING) == facing();
    }

    // Back to the blocks it was built from (gone: the one that was taken away, if that's what did it), with everything in it
    // left where it stood (and the experience it was still holding)
    public void comeApart(ServerLevel level, @Nullable BlockPos gone)
    {
        if (apart) return;
        apart = true;
        Direction facing = facing();
        Vec3 out = FoundryLayout.point(worldPosition, facing, 24, 60, 20);
        for (ItemStack stack : waiting.view()) if (!stack.isEmpty()) Containers.dropItemStack(level, out.x, out.y, out.z, stack.copy());
        for (ItemStack stack : mouth) if (!stack.isEmpty()) Containers.dropItemStack(level, out.x, out.y, out.z, stack.copy());
        for (int slot = 0; slot < SLOTS; slot++) if (!waiting.view().get(slot).isEmpty()) waiting.take(slot, waiting.view().get(slot).getCount());
        mouth.clear();
        if (experience >= 1F) ExperienceOrb.award(level, out, (int) experience);
        experience = 0F;
        dust.forEach((element, amount) -> ChunkAura.release(level, worldPosition, element, amount));
        dust.clear();
        for (int cell = 0; cell < FoundryLayout.CELLS; cell++) {
            BlockPos pos = FoundryLayout.at(worldPosition, facing, cell);
            if (!pos.equals(gone) && isWhole(level, cell)) level.setBlock(pos, builtFrom(cell), FoundryForming.QUIETLY);
        }
        FoundryForming.settle(level, worldPosition, facing);
    }

    // The heart itself going (taken away on its own: the rest of it is hidden inside, but explosions and commands reach it)
    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state)
    {
        super.preRemoveSideEffects(pos, state);
        if (level instanceof ServerLevel server) comeApart(server, pos);
    }

    // ---- what goes in ----

    public List<ItemStack> waiting()
    {
        return waiting.view();
    }

    // Hoppers, pipes and golems: in at any of its blocks, on any side
    @SubscribeEvent
    public static void registerCapabilities(RegisterCapabilitiesEvent event)
    {
        event.registerBlock(Capabilities.Item.BLOCK, (level, pos, state, blockEntity, side) -> {
            FoundryBlockEntity foundry = FoundryCellBlock.foundry(level, pos, state);
            return foundry == null ? null : foundry.waiting;
        }, DustBlockRegistry.ELEMENTAL_FOUNDRY.get(), DustBlockRegistry.FOUNDRY_PART.get());
    }

    // Whether another kind of thing would fit
    public boolean hasRoom()
    {
        for (ItemStack stack : waiting.view()) if (stack.isEmpty()) return true;
        return false;
    }

    // As much of a stack as there's room for, whatever it is (dropped or clicked in at the top); returns how many
    public int putIn(ItemStack stack)
    {
        return stack.isEmpty() ? 0 : waiting.add(stack);
    }

    // Uses up things waiting in a slot (FoundryWork)
    void takeWaiting(int slot, int count)
    {
        waiting.take(slot, count);
    }

    // Whether a point is in the hopper on top (a click there puts things in)
    public boolean inHopper(Vec3 at)
    {
        return FoundryLayout.gullet(worldPosition, facing()).inflate(3.5 / 16).contains(at);
    }

    // Things dropped in the top
    private void swallow(ServerLevel level)
    {
        boolean any = false;
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, FoundryLayout.gullet(worldPosition, facing()), ItemEntity::isAlive)) {
            ItemStack stack = item.getItem();
            int moved = putIn(stack);
            if (moved <= 0) continue;
            any = true;
            ItemStack rest = stack.copyWithCount(stack.getCount() - moved);
            if (rest.isEmpty()) item.discard();
            else item.setItem(rest);
        }
        if (any) level.blockEvent(worldPosition, getBlockState().getBlock(), EVENT_GULP, 0);
    }

    // For comparators: 0 empty, 15 full
    public int fullness()
    {
        int count = 0;
        for (ItemStack stack : waiting.view()) count += stack.isEmpty() ? 0 : Math.max(1, 64 * stack.getCount() / stack.getMaxStackSize());
        return count == 0 ? 0 : 1 + 14 * count / (SLOTS * 64);
    }

    // ---- dust ----

    public int amount(DustElement element)
    {
        return dust.getOrDefault(element, 0);
    }

    void use(DustElement element, int count)
    {
        if (count <= 0) return;
        dust.computeIfPresent(element, (key, held) -> held > count ? held - count : null);
        setChanged();
    }

    // How much of an element it holds: foundry.dust_held, or what a recipe waiting takes if that's more
    private int holds(ServerLevel level, DustElement element)
    {
        return Math.max(DustConfig.number(DustConfig.FOUNDRY_DUST_HELD), FoundryWork.mostNeeded(level, this, element));
    }

    // Tops up from the tubes under it (DustNetwork; only the ones underneath)
    private void draw(ServerLevel level)
    {
        for (DustElement element : FoundryWork.wanted(level, this)) {
            int room = Math.min(DRAW_AMOUNT, holds(level, element) - amount(element));
            for (int cell = 0; cell < 9 && room > 0; cell++) {
                int got = DustNetwork.extractFrom(level, FoundryLayout.at(worldPosition, facing(), cell), Direction.DOWN, element, room);
                if (got <= 0) continue;
                room -= got;
                dust.merge(element, got, Integer::sum);
                changed();
            }
        }
    }

    @Override
    public int insertDust(DustElement element, int amount, boolean simulate)
    {
        if (!(level instanceof ServerLevel server) || amount <= 0 || !FoundryWork.wanted(server, this).contains(element)) return 0;
        int moved = Math.min(amount, holds(server, element) - amount(element));
        if (moved <= 0) return 0;
        if (!simulate) {
            dust.merge(element, moved, Integer::sum);
            changed();
        }
        return moved;
    }

    // Its dust is its own: tubes never draw it back out
    @Override
    public int dustAmount(DustElement element)
    {
        return 0;
    }

    @Override
    public int extractDust(DustElement element, int amount, boolean simulate)
    {
        return 0;
    }

    @Override
    public boolean prefersDust(DustElement element)
    {
        return amount(element) > 0;
    }

    @Override
    public boolean takesDustFrom(Direction side)
    {
        return side == Direction.DOWN;
    }

    // ---- what comes out ----

    // Something it made (FoundryWork), to be spat out
    void made(ItemStack stack)
    {
        ItemStack left = stack.copy();
        for (ItemStack held : mouth) {
            if (left.isEmpty()) return;
            if (!ItemStack.isSameItemSameComponents(held, left)) continue;
            int moved = Math.min(left.getCount(), held.getMaxStackSize() - held.getCount());
            held.grow(moved);
            left.shrink(moved);
        }
        while (!left.isEmpty()) mouth.add(left.split(Math.min(left.getCount(), left.getMaxStackSize())));
    }

    void addExperience(float points)
    {
        experience += points;
    }

    // Everything waiting in it, back out of the mouth as it is (sneak + right-click)
    public void spitOutWaiting(ServerLevel level)
    {
        for (int slot = 0; slot < SLOTS; slot++) {
            ItemStack stack = waiting.view().get(slot);
            if (stack.isEmpty()) continue;
            made(stack);
            waiting.take(slot, stack.getCount());
        }
        openMouth();
    }

    // Works out how much to spit at a time: whatever there is, in about five goes
    private void openMouth()
    {
        int count = 0;
        for (ItemStack stack : mouth) count += stack.getCount();
        mouthful = Math.max(8, (count + 4) / 5);
        blocked = false;
        setChanged();
    }

    // The next mouthful: all of it into a container right in front of the mouth, or some of it thrown out onto the ground
    private void spit(ServerLevel level)
    {
        Direction facing = facing();
        BlockPos front = FoundryLayout.at(worldPosition, facing, FoundryLayout.MOUTH).relative(facing);
        if (!level.isLoaded(front)) return;
        Vec3 lips = FoundryLayout.point(worldPosition, facing, 24, 9, -2);
        ResourceHandler<ItemResource> container = level.getCapability(Capabilities.Item.BLOCK, front, facing.getOpposite());
        boolean any = false;
        if (container != null) {
            for (Iterator<ItemStack> stacks = mouth.iterator(); stacks.hasNext(); ) {
                ItemStack stack = stacks.next();
                int moved = StorageInteractions.insertStack(container, stack, false);
                if (moved <= 0) continue;
                any = true;
                stack.shrink(moved);
                if (stack.isEmpty()) stacks.remove();
            }
        } else if (isClear(level, front)) {
            ItemStack stack = mouth.getFirst();
            RandomSource random = level.getRandom();
            ItemEntity thrown = new ItemEntity(level, lips.x, lips.y, lips.z, stack.split(Math.min(mouthful, stack.getCount())));
            Vec3 side = facing.getClockWise().getUnitVec3().scale((random.nextDouble() - 0.5) * 0.14);
            thrown.setDeltaMovement(facing.getUnitVec3().scale(0.18 + random.nextDouble() * 0.14).add(side).add(0, 0.12 + random.nextDouble() * 0.1, 0));
            thrown.setDefaultPickUpDelay();
            level.addFreshEntity(thrown);
            if (stack.isEmpty()) mouth.removeFirst();
            any = true;
        }
        if (mouth.isEmpty()) giveExperience(level, container == null ? lips : lips.add(0, 0.8, 0));
        if (any) level.blockEvent(worldPosition, getBlockState().getBlock(), EVENT_SPIT, 0);
        blocked = !any;
        setChanged();
    }

    // Whether things can be thrown out this way: nothing as high as the mouth stands in it
    private static boolean isClear(ServerLevel level, BlockPos front)
    {
        VoxelShape shape = level.getBlockState(front).getCollisionShape(level, front);
        return shape.isEmpty() || shape.max(Direction.Axis.Y) <= 0.5;
    }

    // The whole points of experience it has earned (the rest wait for more)
    private void giveExperience(ServerLevel level, Vec3 at)
    {
        int points = (int) experience;
        if (points <= 0) return;
        experience -= points;
        ExperienceOrb.awardWithDirection(level, at, facing().getUnitVec3().scale(0.3), points);
    }

    // ---- breathing ----

    // Redstone round it has changed (FoundryCellBlock.neighborChanged): looked at once, on its next tick
    void powerMayHaveChanged()
    {
        checkPower = true;
    }

    private void checkPower(ServerLevel level)
    {
        checkPower = false;
        boolean powered = false;
        for (int cell = 0; cell < FoundryLayout.CELLS && !powered; cell++) powered = level.hasNeighborSignal(FoundryLayout.at(worldPosition, facing(), cell));
        if (powered == paused) return;
        paused = powered;
        sync();
    }

    public void serverTick(ServerLevel level)
    {
        long time = level.getGameTime() + worldPosition.asLong();
        if (time % CHECK_TICKS == 0) {
            for (int cell = 0; cell < FoundryLayout.CELLS; cell++) {
                if (level.isLoaded(FoundryLayout.at(worldPosition, facing(), cell)) && !isWhole(level, cell)) {
                    comeApart(level, null);
                    return;
                }
            }
        }
        if (checkPower) checkPower(level);
        if (time % DRAW_TICKS == 0) draw(level);
        if (time % SWALLOW_TICKS == 0) swallow(level);
        if (time % SHOW_TICKS == 0) show(level);
        if (!mouth.isEmpty() && time % (blocked ? BLOCKED_TICKS : SPIT_TICKS) == 0) spit(level);
        if (paused) return;
        if (breath < 0) {
            // Between breaths: another, if there's something to do and nothing left in its mouth
            if (!mouth.isEmpty() || !(changed || time % SHOW_TICKS == 0)) return;
            changed = false;
            ItemStack next = FoundryWork.next(level, this);
            if (next.isEmpty()) {
                if (!chewing.isEmpty()) {
                    chewing = ItemStack.EMPTY;
                    sync();
                }
                return;
            }
            chewing = next;
            breath = 0;
            breathTicks = Math.max(4, DustConfig.number(DustConfig.FOUNDRY_BREATH_TICKS));
            sync();
            return;
        }
        breath++;
        if (breath == (int) (breathTicks * WORK_AT)) {
            if (FoundryWork.breathe(level, this)) openMouth();
            setChanged();
        }
        if (breath >= breathTicks) {
            breath = -1;
            changed = true;
        }
    }

    // Keeps clients up to date with its dust (when it's gone up or down enough to see), its fire lit or out, and comparators
    // round it with how full it is
    private void show(ServerLevel level)
    {
        int fullness = fullness();
        if (fullness != lastFullness) {
            lastFullness = fullness;
            for (int cell = 0; cell < FoundryLayout.CELLS; cell++) {
                BlockPos pos = FoundryLayout.at(worldPosition, facing(), cell);
                level.updateNeighbourForOutputSignal(pos, level.getBlockState(pos).getBlock());
            }
        }
        boolean lit = amount(DustElements.FIRE) > 0;
        if (getBlockState().getValue(FoundryCellBlock.LIT) != lit) setLit(level, lit);
        for (DustElement element : List.of(DustElements.FIRE, DustElements.AIR, DustElements.FRACTURE)) {
            int now = amount(element), then = shownDust.getOrDefault(element, 0);
            if ((now > 0) != (then > 0) || Math.abs(now - then) > DustConfig.number(DustConfig.FOUNDRY_DUST_HELD) / 20) {
                sync();
                return;
            }
        }
    }

    // LIT is on the blocks that glow: the heart, its window, the mouth and the hopper
    private void setLit(ServerLevel level, boolean lit)
    {
        for (int cell : new int[] {FoundryLayout.HEART, FoundryLayout.WINDOW, FoundryLayout.MOUTH, FoundryLayout.HOPPER}) {
            BlockPos pos = FoundryLayout.at(worldPosition, facing(), cell);
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof FoundryCellBlock) level.setBlock(pos, state.setValue(FoundryCellBlock.LIT, lit), FoundryForming.QUIETLY);
        }
    }

    @Override
    public void sync()
    {
        shownDust = Map.copyOf(dust);
        super.sync();
    }

    // ---- what clients play ----

    public FoundryMotion motion()
    {
        return motion;
    }

    public ItemStack chewing()
    {
        return chewing;
    }

    // How far through a breath it is (0-1), or below 0 between breaths
    public float breathShare(float partialTick)
    {
        return breath < 0 ? -1 : Math.min(1F, (breath + partialTick) / breathTicks);
    }

    // How full it is of an element, 0-1
    public float dustShare(DustElement element)
    {
        return Math.min(1F, (float) amount(element) / Math.max(1, DustConfig.number(DustConfig.FOUNDRY_DUST_HELD)));
    }

    private void move()
    {
        if (!paused && breath >= 0 && ++breath >= breathTicks) breath = -1;
        motion.tick(amount(DustElements.FIRE) > 0, paused, breath < 0 ? -1 : (float) breath / breathTicks, amount(DustElements.AIR) > 0, amount(DustElements.FRACTURE) > 0);
    }

    public void clientTick(Level level)
    {
        move();
        com.mowmaster.dust.Features.Foundry.Client.FoundryEffects.tick(this, level);
    }

    @Override
    public void guideTick()
    {
        move();
        // In a guide there's no server: it starts the next breath itself while there's something to chew
        if (breath < 0 && !chewing.isEmpty() && amount(DustElements.FIRE) > 0) breath = 0;
        if (breath == (int) (breathTicks * WORK_AT)) motion.spit();
    }

    // Clients: something happened (Level.blockEvent). Returning true on the server sends it to them.
    @Override
    public boolean triggerEvent(int event, int value)
    {
        if (level != null && level.isClientSide()) com.mowmaster.dust.Features.Foundry.Client.FoundryEffects.happened(this, level, event);
        return true;
    }

    // ---- the player's view ----

    // "Elemental Foundry: smelting Raw Iron, 128 waiting | [fire]320 [air]40 [fracture]0"
    public Component status()
    {
        int count = 0;
        for (ItemStack stack : waiting.view()) count += stack.getCount();
        MutableComponent line = Component.empty().append(DustBlockRegistry.ELEMENTAL_FOUNDRY.get().getName()).append(": ");
        if (paused) line.append(Component.translatable("dust.foundry.paused"));
        else if (amount(DustElements.FIRE) <= 0) line.append(Component.translatable("dust.foundry.out"));
        else if (blocked && !mouth.isEmpty()) line.append(Component.translatable("dust.foundry.blocked"));
        else if (breath >= 0) line.append(Component.translatable("dust.foundry.smelting", chewing.getHoverName()));
        else line.append(Component.translatable(count > 0 ? "dust.foundry.needs_more" : "dust.foundry.hungry"));
        if (count > 0) line.append(", ").append(Component.translatable("dust.foundry.waiting", count));
        line.append(" |");
        for (DustElement element : List.of(DustElements.FIRE, DustElements.AIR, DustElements.FRACTURE)) line.append(" ").append(ElementNames.compact(element, amount(element)));
        return line;
    }

    // ---- saving, and what clients get ----

    private static final Codec<Map<DustElement, Integer>> DUST = Codec.unboundedMap(DustElements.CODEC, Codec.INT);

    // What shows: all that clients get
    private void saveShown(ValueOutput output)
    {
        output.store("dust", DUST, Map.copyOf(dust));
        output.putInt("breath", breath);
        output.putInt("breath_ticks", breathTicks);
        output.putBoolean("paused", paused);
        if (!chewing.isEmpty()) output.store("chewing", ItemStack.CODEC, chewing);
    }

    @Override
    protected void saveAdditional(ValueOutput output)
    {
        super.saveAdditional(output);
        saveShown(output);
        waiting.serialize(output.child("waiting"));
        if (!built.isEmpty()) output.store("built", BlockState.CODEC.listOf(), List.copyOf(built));
        if (!mouth.isEmpty()) output.store("mouth", ItemStack.CODEC.listOf(), List.copyOf(mouth));
        output.putInt("mouthful", mouthful);
        output.putFloat("experience", experience);
    }

    @Override
    protected void loadAdditional(ValueInput input)
    {
        super.loadAdditional(input);
        dust.clear();
        dust.putAll(input.read("dust", DUST).orElse(Map.of()));
        breath = input.getIntOr("breath", -1);
        breathTicks = Math.max(4, input.getIntOr("breath_ticks", 40));
        paused = input.getBooleanOr("paused", false);
        chewing = input.read("chewing", ItemStack.CODEC).orElse(ItemStack.EMPTY);
        input.child("waiting").ifPresent(waiting::deserialize);
        input.read("built", BlockState.CODEC.listOf()).ifPresent(states -> {
            built.clear();
            built.addAll(states);
        });
        mouth.clear();
        mouth.addAll(input.read("mouth", ItemStack.CODEC.listOf()).orElse(List.of()));
        mouthful = Math.max(1, input.getIntOr("mouthful", 8));
        experience = input.getFloatOr("experience", 0F);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries)
    {
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
        saveShown(output);
        return output.buildResult();
    }
}
