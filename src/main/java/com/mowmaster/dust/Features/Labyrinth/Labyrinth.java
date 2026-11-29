package com.mowmaster.dust.Features.Labyrinth;

import com.mowmaster.dust.DustConfig;
import com.mowmaster.dust.DustReferences;
import com.mowmaster.dust.DustRegistries.DustAttachmentTypeRegistry;
import com.mowmaster.dust.Features.Bosses.ArchonEntity;
import com.mowmaster.dust.Features.Bosses.Archons;
import com.mowmaster.dust.Features.Sanctums.SanctumKeystoneBlockEntity;
import com.mowmaster.dust.Features.Spells.blocks.PhantomBlock;
import com.mowmaster.mowlib.dungeon.Dungeon;
import com.mowmaster.mowlib.dungeon.DungeonData;
import com.mowmaster.mowlib.dungeon.DungeonGrid;
import com.mowmaster.mowlib.dungeon.Dungeons;
import com.mowmaster.mowlib.dungeon.KeptInventory;
import com.mowmaster.mowlib.dungeon.ReturnPoint;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.attachment.AttachmentType;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.function.Supplier;

// The labyrinth: one dimension (dust:labyrinth, data/dust/dimension/labyrinth.json: void, an overworld sky) where each
// run is built in its own region (a slot: SPACING blocks apart on a GRID x GRID grid; LabyrinthData), like a Vault
// Hunters vault but without needing a new dimension each time. MowLib's instanced-dungeon kit (Dungeon, DUNGEON below)
// runs the rules; this class is the labyrinth's side of them. A sanctum's portal takes its players in (enter): the first
// one starts a run (LabyrinthBuilder builds it), the rest of the party joins it while it lasts. No timers.
//   Leaving       through an exit portal: back in front of the sanctum portal (leave). There's one by the way in, and
//                 one opens in the arena when the Archon falls.
//   Dying         you wake in front of the sanctum portal, not in the labyrinth, keeping everything you had,
//                 experience too (config labyrinth.keep_inventory)
//   The maze      rooms of every kind between the hall and the arena (LabyrinthLayout, LabyrinthRooms): fights,
//                 puzzles, a challenge, treasure, a sanctuary, and Heralds (lesser Archons) who must all fall before the
//                 arena opens
//   The Archon    wakes when a player steps into the arena, at the run's level; beaten, it opens the way out and sets
//                 the sanctum's spawners waiting again (the keystone's reset)
//   Blocks        walls, floors and ceilings can't be broken; anything else fades for PHASE_TICKS when broken (a
//                 phased Phantom Block, like the Spirit spell's) and comes back, dropping nothing; blocks players place
//                 can be taken back. Explosions and mobs break nothing; no portals can be lit; no spawn can be set.
//   Upkeep        each second: a run with nobody in it for CLOSE_AFTER ticks closes and its leftovers go; its slot is
//                 cleared and rebuilt by the next run that takes it
public final class Labyrinth
{
    public static final ResourceKey<Level> LEVEL = ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath(DustReferences.MODID, "labyrinth"));
    public static final int SPACING = 2048;
    public static final int GRID = 64;
    public static final int BASE_Y = 80;
    public static final DungeonGrid GRID_LAYOUT = new DungeonGrid(SPACING, GRID, BASE_Y);
    public static final int CLOSE_AFTER = 20 * 60;
    public static final int PHASE_TICKS = 20 * 30;
    // Mobs a run puts in its region carry this and its run number, so ones from an earlier run in the same slot (still
    // saved in chunks that hadn't loaded when it closed) don't come back with the next
    public static final String RUN_TAG = "dust_labyrinth_run_";

    public static final Supplier<AttachmentType<ReturnPoint>> RETURN = DustAttachmentTypeRegistry.ATTACHMENT_TYPES.register("labyrinth_return",
            () -> AttachmentType.builder(() -> ReturnPoint.NONE).serialize(ReturnPoint.CODEC.fieldOf("labyrinth_return")).build());
    public static final Supplier<AttachmentType<KeptInventory>> KEPT = DustAttachmentTypeRegistry.ATTACHMENT_TYPES.register("labyrinth_kept",
            () -> AttachmentType.builder(() -> KeptInventory.NONE).serialize(KeptInventory.CODEC.fieldOf("labyrinth_kept")).build());

    public static final LabyrinthDungeon DUNGEON = new LabyrinthDungeon();

    private Labyrinth() {}

    // Loads the class (and so registers the attachments above, and the labyrinth's blocks) and registers the dungeon,
    // from the mod constructor (Dust)
    public static void init()
    {
        LabyrinthBlocks.init();
        Dungeons.register(DUNGEON);
    }

    public static String runTag(LabyrinthInstance run)
    {
        return DUNGEON.runTag(run);
    }

    // Marks a mob spawned in a labyrinth (by a room's Arcane Spawner) as its run's
    public static void claim(ServerLevel level, Entity entity)
    {
        DUNGEON.claim(level, entity);
    }

    public static boolean is(Level level)
    {
        return DUNGEON.is(level);
    }

    // The middle of a slot's region, at the labyrinth's floor height
    public static BlockPos origin(int slot)
    {
        return GRID_LAYOUT.origin(slot);
    }

    // The slot whose region holds pos (-1: none)
    public static int slotAt(BlockPos pos)
    {
        return GRID_LAYOUT.slotAt(pos);
    }

    // ---- going in and out ----

    // A player steps into a sanctum's open portal: into the run it leads to (a new one if there's none going on)
    public static void enter(ServerPlayer player, SanctumKeystoneBlockEntity keystone)
    {
        MinecraftServer server = player.level().getServer();
        ServerLevel labyrinth = server.getLevel(LEVEL);
        if (labyrinth == null || keystone.getLevel() == null) {
            player.sendOverlayMessage(Component.translatable("dust.labyrinth.missing"));
            return;
        }
        LabyrinthData data = LabyrinthData.get(server);
        LabyrinthInstance run = data.get(keystone.slot());
        boolean going = run != null && run.run == keystone.run() && run.state.going();
        if (!going) {
            DungeonData.NewRun<LabyrinthInstance> created = data.create(keystone.set(), ArchonEntity.levelFor(player), player.getRandom().nextLong());
            run = created.run();
            run.entrance = GlobalPos.of(keystone.getLevel().dimension(), keystone.getBlockPos());
            LabyrinthBuilder.build(labyrinth, run, created.previous());
            run.lastOccupied = labyrinth.getGameTime();
            data.setDirty();
            keystone.setRun(run.slot, run.run);
        }
        DUNGEON.sendIn(player, run, player.level().dimension(), keystone.returnPos(), keystone.returnYaw());
        player.sendSystemMessage(Component.translatable("dust.labyrinth.enter", Component.translatable("entity.dust." + run.set.id + "_archon"), run.bossLevel));
    }

    // Back to where they came in (or, not knowing, to their own spawn)
    public static void leave(ServerPlayer player)
    {
        DUNGEON.leave(player);
    }

    public static List<ServerPlayer> playersIn(ServerLevel level, LabyrinthInstance run)
    {
        return DUNGEON.playersIn(level, run);
    }

    // Everything the run built (its rooms with their walls), or null if nothing was
    static @Nullable AABB builtBox(LabyrinthInstance run)
    {
        return DUNGEON.builtBox(run);
    }

    // The labyrinth's side of MowLib's dungeon rules
    public static final class LabyrinthDungeon extends Dungeon<LabyrinthInstance>
    {
        private LabyrinthDungeon()
        {
            super(LEVEL, GRID_LAYOUT, RUN_TAG, RETURN, KEPT);
        }

        @Override
        public DungeonData<LabyrinthInstance> data(MinecraftServer server)
        {
            return LabyrinthData.get(server);
        }

        @Override
        protected int closeAfter()
        {
            return CLOSE_AFTER;
        }

        @Override
        protected boolean keepsInventory()
        {
            return DustConfig.LABYRINTH_KEEP_INVENTORY.get();
        }

        // The rooms' logic (fights, puzzles, Heralds, seals)
        @Override
        protected void upkeep(ServerLevel level, DungeonData<LabyrinthInstance> data, LabyrinthInstance run, List<ServerPlayer> inside)
        {
            LabyrinthRooms.tick(level, (LabyrinthData) data, run, inside);
        }

        // The run's Archon, at its level, where the arena's "boss" marker was
        @Override
        protected @Nullable Entity spawnBoss(ServerLevel level, LabyrinthInstance run)
        {
            ArchonEntity boss = Archons.TYPES.get(run.set).get().create(level, EntitySpawnReason.EVENT);
            if (boss == null) return null;
            boss.snapTo(Vec3.atBottomCenterOf(run.bossSpawn), 180.0F, 0.0F);
            boss.setBossLevel(run.bossLevel);
            boss.finalizeSpawn(level, level.getCurrentDifficultyAt(run.bossSpawn), EntitySpawnReason.EVENT, null);
            return boss;
        }

        @Override
        protected void onBossWoke(ServerLevel level, LabyrinthInstance run, Entity boss, List<ServerPlayer> inside)
        {
            level.playSound(null, run.bossSpawn, SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 0.7F, 1.2F);
            for (ServerPlayer player : inside) player.sendSystemMessage(Component.translatable("dust.labyrinth.boss", boss.getDisplayName()));
        }

        // A Herald falls (its room's logic), or the Archon (the run is won)
        @Override
        protected void onDeath(ServerLevel level, @Nullable LabyrinthInstance run, LivingEntity entity)
        {
            if (run == null || !(entity instanceof ArchonEntity archon)) return;
            if (archon.isHerald()) LabyrinthRooms.heraldBeaten(level, LabyrinthData.get(level.getServer()), run, archon);
            else complete(level, run, archon);
        }

        // The way out opens where the Archon woke (the keystone's reset is asked for by complete)
        @Override
        protected void onComplete(ServerLevel level, DungeonData<LabyrinthInstance> data, LabyrinthInstance run, @Nullable Entity cause)
        {
            LabyrinthBuilder.openExit(level, run);
            Component name = cause == null ? Component.translatable("entity.dust." + run.set.id + "_archon") : cause.getDisplayName();
            for (ServerPlayer player : playersIn(level, run)) player.sendSystemMessage(Component.translatable("dust.labyrinth.won", name));
        }

        // Anything but the walls fades for a while and comes back
        @Override
        protected boolean breakInside(ServerLevel level, Player player, LabyrinthInstance run, BlockPos pos)
        {
            return PhantomBlock.make(level, pos, false, PHASE_TICKS);
        }

        @Override
        protected Component unbreakableMessage()
        {
            return Component.translatable("dust.labyrinth.unbreakable");
        }
    }
}
