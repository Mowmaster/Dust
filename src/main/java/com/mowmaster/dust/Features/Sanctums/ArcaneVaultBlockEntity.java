package com.mowmaster.dust.Features.Sanctums;

import com.mowmaster.dust.Features.Armor.ElementalArmorSet;
import com.mowmaster.mowlib.loot.TieredLoot;
import com.mowmaster.mowlib.vault.KeyVaultBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.List;

// What an Arcane Vault (ArcaneVaultBlock) does: MowLib's KeyVaultBlockEntity (a trial-vault-like key vault: lit while a
// player within reach can still open it, a glimpse of its loot turning inside; a key opens it once per player, and the
// loot comes out of its front one thing at a time). This is the sanctum's side of it:
//   its key     a Vault Key (VaultKeyItem) of its element; another element's key is refused, naming the right one
//   its loot    rolled as the key goes in, by that player's Magic Level (VaultLoot); Epic and better told to everyone
//   resetting   who opened it is forgotten when its sanctum is to be fought through again (reset: SanctumKeystone-
//               BlockEntity, after a labyrinth run from there is won)
// What turns inside is drawn by MowLib's SpinningItemRenderer (ISpinningItemHolder); it's synced to clients with the
// rest of the block entity's data (CBSyncedBlockEntity).
public class ArcaneVaultBlockEntity extends KeyVaultBlockEntity
{
    public static final double RANGE = 4.5;

    public ArcaneVaultBlockEntity(BlockPos pos, BlockState state)
    {
        super(Sanctums.ARCANE_VAULT_ENTITY.get(), pos, state);
    }

    private ElementalArmorSet set()
    {
        return getBlockState().getValue(ArcaneVaultBlock.SET);
    }

    @Override
    public double getDisplayHeight()
    {
        return 0.45;
    }

    @Override
    public float getDisplayScale()
    {
        return 0.75F;
    }

    @Override
    protected double range()
    {
        return RANGE;
    }

    @Override
    protected boolean isKey(ItemStack stack)
    {
        return stack.getItem() instanceof VaultKeyItem;
    }

    @Override
    protected boolean opens(ItemStack key)
    {
        return key.getItem() instanceof VaultKeyItem keyItem && keyItem.set() == set();
    }

    @Override
    protected void wrongKey(ServerLevel level, Player player, ItemStack key)
    {
        player.sendOverlayMessage(Component.translatable("dust.vault.wrong_key", new ItemStack(Sanctums.KEYS.get(set()).get()).getHoverName()));
    }

    @Override
    protected List<TieredLoot.Reward> rollLoot(ServerLevel level, Player player, ItemStack key, Vec3 at)
    {
        return VaultLoot.roll(level, player, set(), key, at);
    }

    @Override
    protected void announce(ServerLevel level, Player player, List<TieredLoot.Reward> loot)
    {
        VaultLoot.announce(level, player, loot);
    }

    @Override
    protected ItemStack glimpse(RandomSource random)
    {
        return VaultLoot.glimpse(set(), random);
    }

    // Motes of its element
    @Override
    protected void effect(ServerLevel level, Vec3 at, int count, double spread)
    {
        level.sendParticles(new DustParticleOptions(set().element().color(), count > 8 ? 1.4F : 1.2F), at.x, at.y, at.z, count, spread, spread, spread, 0);
    }
}
