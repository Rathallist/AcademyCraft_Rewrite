package org.academycraft.academycraft.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.academycraft.academycraft.block.WindGenBaseBlock;
import org.academycraft.academycraft.block.WindGenMainBlock;
import org.academycraft.academycraft.block.WindGeneratorConsts;
import org.academycraft.academycraft.block.menu.WindGenMainMenu;
import org.academycraft.academycraft.item.ModItems;

/**
 * Mirrors {@code cn.academy.block.tileentity.TileWindGenMain}: the rotor/master position, 2 parts
 * flanking it on Z at the {@code SOUTH} reference orientation, rotated per {@link WindGenMainBlock#FACING}
 * (see that class's doc). Holds the fan item, scans downward through the pillar stack to confirm
 * it's sitting on a real {@link WindGenBaseBlockEntity} (mirrors {@code isCompleteStructure}), and
 * checks a 15x15 plane for obstructions one block toward the facing side (mirrors {@code
 * isNoObstacle}, rotated the same way {@code TileWindGenMain.checkAreas} rotates per facing).
 * {@code complete}/{@code noObstacle} are synced via {@link #getUpdateTag}/{@link #handleUpdateTag}
 * (same pattern as {@code MatrixBlockEntity}'s own inventory sync) purely so the client-only spin
 * renderer ({@code WindGenMainBlockEntityRenderer}) can gate the animation without needing this GUI
 * open.
 */
public class WindGenMainBlockEntity extends BlockEntity implements MenuProvider {

    public static final int SLOT_FAN = 0;

    private boolean complete;
    private boolean noObstacle;

    private final ItemStackHandler inventory = new ItemStackHandler(1) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
            if (level != null && !level.isClientSide) {
                level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
            }
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return stack.is(ModItems.WINDGEN_FAN.get());
        }
    };

    public WindGenMainBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.WINDGEN_MAIN.get(), pos, state);
    }

    public ItemStackHandler getInventory() {
        return inventory;
    }

    /** {@code TileWindGenMain.isFanInstalled} -- true on both sides once the inventory has synced. */
    public boolean isFanInstalled() {
        return !inventory.getStackInSlot(SLOT_FAN).isEmpty();
    }

    public boolean isComplete() {
        return complete;
    }

    /** {@code getSpinSpeed()}'s real gate, client-side: 60 deg/sec while this is true, else stopped. */
    public boolean isNoObstacle() {
        return noObstacle;
    }

    /** Whether {@code pos} holds either the base's own master block, or its part (the single
     *  position directly above the master, at {@code (0,1,0)} -- see {@link WindGenBaseBlock}). The
     *  original's own {@code BlockMulti} places the SAME registry block at every position of a
     *  multiblock (master and subs alike), so its {@code block == ACBlocks.windgen_base} check
     *  matches both without needing this distinction; this port uses a separate {@code
     *  WindGenPartBlock} class for sub-positions, so the downward scan has to resolve a part's
     *  {@code masterPos} back to a real base to recognize it. */
    private static boolean isBaseOrItsPart(Level level, BlockPos pos) {
        if (level.getBlockState(pos).getBlock() instanceof WindGenBaseBlock) {
            return true;
        }
        if (level.getBlockEntity(pos) instanceof WindGenPartBlockEntity part && part.getMasterPos() != null) {
            return level.getBlockState(part.getMasterPos()).getBlock() instanceof WindGenBaseBlock;
        }
        return false;
    }

    private boolean isCompleteStructure(Level level) {
        BlockPos origin = getBlockPos();
        int x = origin.getX(), z = origin.getZ();
        int state = 1;
        int pillars = 0;

        for (int y = origin.getY() - 1; state == 1; --y) {
            BlockPos pos = new BlockPos(x, y, z);
            if (level.getBlockState(pos).getBlock() instanceof org.academycraft.academycraft.block.WindGenPillarBlock) {
                ++pillars;
                if (pillars > WindGeneratorConsts.MAX_PILLARS) {
                    break;
                }
            } else if (isBaseOrItsPart(level, pos)) {
                state = 2;
            } else {
                state = 3;
            }
        }
        return state == 2 && pillars >= WindGeneratorConsts.MIN_PILLARS;
    }

    /** 15x15 plane one block toward the side the fan visually mounts on (local {@code +Z}, rotated
     *  per {@link WindGenMainBlock#FACING} exactly like {@code TileWindGenMain.checkAreas}'s own
     *  per-facing rotation) must be entirely air. */
    private boolean isNoObstacle(Level level) {
        BlockPos pos = getBlockPos();
        int turns = WindGenMainBlock.turnsFor(getBlockState().getValue(WindGenMainBlock.FACING));
        for (int i = -7; i <= 7; ++i) {
            for (int j = -7; j <= 7; ++j) {
                if (i == 0 && j == 0) {
                    continue;
                }
                int[] xz = WindGenMainBlock.rotateXZ(i, 1, turns);
                BlockPos check = pos.offset(xz[0], j, xz[1]);
                if (!level.getBlockState(check).isAir()) {
                    return false;
                }
            }
        }
        return true;
    }

    public static void tick(Level level, BlockPos pos, BlockState state, WindGenMainBlockEntity entity) {
        if (level.isClientSide || level.getGameTime() % 10 != 0) {
            return;
        }
        boolean wasComplete = entity.complete;
        boolean wasNoObstacle = entity.noObstacle;
        entity.complete = entity.isCompleteStructure(level);
        entity.noObstacle = entity.complete && entity.isNoObstacle(level);
        if (entity.complete != wasComplete || entity.noObstacle != wasNoObstacle) {
            entity.setChanged();
            level.sendBlockUpdated(pos, state, state, net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.academycraft.windgen_main");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new WindGenMainMenu(containerId, playerInventory, this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("Inventory", inventory.serializeNBT(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("Inventory")) {
            inventory.deserializeNBT(registries, tag.getCompound("Inventory"));
        }
        // The standalone update packet (sendBlockUpdated -> getUpdatePacket) is applied client-side via the
        // default onDataPacket() -> loadAdditional(), NOT handleUpdateTag() -- same trap as CatEngineBlockEntity.
        // Without this, a client already watching when complete/noObstacle flips (e.g. a freshly generated city
        // turbine) never learns it and the fan stays invisible until the chunk reloads. Never saved to disk.
        if (tag.contains("NoObstacle")) {
            complete = tag.getBoolean("Complete");
            noObstacle = tag.getBoolean("NoObstacle");
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        tag.put("Inventory", inventory.serializeNBT(registries));
        tag.putBoolean("Complete", complete);
        tag.putBoolean("NoObstacle", noObstacle);
        return tag;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.handleUpdateTag(tag, registries);
        if (tag.contains("Inventory")) {
            inventory.deserializeNBT(registries, tag.getCompound("Inventory"));
        }
        complete = tag.getBoolean("Complete");
        noObstacle = tag.getBoolean("NoObstacle");
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
