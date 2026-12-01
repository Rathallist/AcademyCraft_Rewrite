package org.academycraft.academycraft.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.academycraft.academycraft.block.NodeBlock;
import org.academycraft.academycraft.block.NodeTier;
import org.academycraft.academycraft.block.menu.NodeMenu;
import org.academycraft.academycraft.energy.IWirelessGenerator;
import org.academycraft.academycraft.energy.IWirelessReceiver;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Mirrors {@code cn.academy.block.tileentity.TileNode}, shared by all 3 {@link NodeTier}s (see
 * {@link NodeBlock}'s class doc for why this port uses 3 block registrations instead of the
 * original's metadata subtype) — {@link #tier} is read back off the block at construction, the
 * same way the original recovered {@code NodeType} from {@code getBlockMetadata()}.
 * <p>
 * Every tick, pulls energy from linked {@link IWirelessGenerator}s and pushes it to linked
 * {@link IWirelessReceiver}s, both capped by {@link NodeTier#bandwidth} — the decentralized
 * replacement for the original's global {@code WirelessSystem}/{@code NodeConn.tick()}. This local
 * transfer runs unconditionally, exactly like the original: {@code NodeConn.tick()} never checks
 * Matrix/{@code WirelessNet} membership at all, only bandwidth/energy caps. A linked {@link
 * MatrixBlockEntity} is a separate, optional concern — mirroring {@code WirelessNet.tick()}, it
 * would only balance energy *between multiple Nodes* on the same network (i.e. extend effective
 * range), which is not required for a single Node to power a single generator/receiver pair.
 * Note the receiver-side of linking (a generator/machine linking itself *to* a Node, handled by
 * {@code WirelessHelper.DEFAULT_LINK_RANGE}) is still a single flat range regardless of tier —
 * only the node-to-Matrix range (below) is per-tier so far.
 * <p>
 * Also has the original's real 2-slot item inventory ({@code ContainerNode}'s {@code SlotIFItem}
 * at (42,10) IN / (42,80) OUT): slot 0 charges the Node FROM a held energy-capable item, slot 1
 * charges a held item FROM the Node, both via NeoForge's real per-item {@link IEnergyStorage}
 * capability (the modern equivalent of the original's {@code IFItemManager}) — works with any
 * energy-storing item from any mod, though this project doesn't have one of its own yet to test
 * with, same caveat as the Metal Former's still-unbuilt energy system.
 */
public class NodeBlockEntity extends BlockEntity implements MenuProvider {

    // Conservative upper bound across all tiers, for server-side scans that don't yet have a
    // specific Node instance to read a real range off (e.g. PayloadHandler's Matrix "load" count,
    // which counts Nodes pointing back at a given Matrix before it knows which ones are close
    // enough to matter).
    public static final int MAX_SEARCH_RANGE = NodeTier.ADVANCED.range;

    public static final int SLOT_CHARGE_IN = 0;
    public static final int SLOT_CHARGE_OUT = 1;

    public final NodeTier tier;

    private double energy;
    @Nullable
    private BlockPos linkedMatrix;
    private final List<BlockPos> linkedUsers = new ArrayList<>();

    @Nullable
    private UUID placer;
    // Matches TileNode's real default -- GuiNode.scala shows "Unnamed" until the placer renames it.
    private String nodeName = "Unnamed";
    private String password = "";

    private final ItemStackHandler inventory = new ItemStackHandler(2) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };

    public NodeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.NODE.get(), pos, state);
        this.tier = state.getBlock() instanceof NodeBlock nodeBlock ? nodeBlock.tier : NodeTier.BASIC;
    }

    public ItemStackHandler getInventory() {
        return inventory;
    }

    public double getEnergy() {
        return energy;
    }

    public double getCapacity() {
        return tier.capacity;
    }

    public double getBandwidth() {
        return tier.bandwidth;
    }

    public int getRange() {
        return tier.range;
    }

    public int getUserCapacity() {
        return tier.userCapacity;
    }

    @Nullable
    public BlockPos getLinkedMatrix() {
        return linkedMatrix;
    }

    public void setLinkedMatrix(@Nullable BlockPos matrixPos) {
        this.linkedMatrix = matrixPos;
        setChanged();
    }

    public List<BlockPos> getLinkedUsers() {
        return List.copyOf(linkedUsers);
    }

    public boolean hasUserCapacity() {
        return linkedUsers.size() < tier.userCapacity;
    }

    public boolean isUserLinked(BlockPos userPos) {
        return linkedUsers.contains(userPos);
    }

    public void setPlacer(UUID placer) {
        this.placer = placer;
        setChanged();
    }

    @Nullable
    public UUID getPlacer() {
        return placer;
    }

    public boolean canEdit(UUID viewer) {
        return placer == null || placer.equals(viewer);
    }

    public String getNodeName() {
        return nodeName;
    }

    public void setNodeName(String nodeName) {
        this.nodeName = nodeName;
        setChanged();
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
        setChanged();
    }

    public void linkUser(BlockPos userPos) {
        if (!linkedUsers.contains(userPos)) {
            linkedUsers.add(userPos);
            setChanged();
        }
    }

    public void unlinkUser(BlockPos userPos) {
        if (linkedUsers.remove(userPos)) {
            setChanged();
        }
    }

    public static void tick(Level level, BlockPos pos, BlockState state, NodeBlockEntity entity) {
        if (level.isClientSide) {
            return;
        }

        boolean changed = false;
        List<BlockPos> users = List.copyOf(entity.linkedUsers);
        for (BlockPos userPos : users) {
            BlockEntity userEntity = level.getBlockEntity(userPos);
            if (userEntity instanceof IWirelessGenerator generator) {
                double headroom = entity.tier.capacity - entity.energy;
                if (headroom > 0) {
                    double pulled = generator.extractEnergy(Math.min(entity.tier.bandwidth, headroom));
                    if (pulled > 0) {
                        entity.energy += pulled;
                        changed = true;
                    }
                }
            } else if (userEntity instanceof IWirelessReceiver receiver) {
                if (entity.energy > 0) {
                    double given = receiver.receiveEnergy(Math.min(entity.tier.bandwidth, entity.energy));
                    if (given > 0) {
                        entity.energy -= given;
                        changed = true;
                    }
                }
            } else {
                entity.linkedUsers.remove(userPos);
                changed = true;
            }
        }

        if (entity.updateChargeIn()) {
            changed = true;
        }
        if (entity.updateChargeOut()) {
            changed = true;
        }

        if (changed) {
            entity.setChanged();
        }

        entity.syncBlockState(level, pos, state);
    }

    // Mirrors TileNode.rebuildBlockState(): recompute the same two BlockNode.CONNECTED/ENERGY
    // values the original derived in BlockNode.getActualState() and push a new BlockState only when
    // one actually changed -- ordinary block-state changes are already synced to nearby clients by
    // vanilla itself, so unlike CatEngineBlockEntity's generationRate this needs no NBT sync packet
    // of its own. "Connected" has no exact equivalent in this port's decentralized wireless grid (no
    // WirelessNet membership concept, see the class doc) -- linkedMatrix != null is the closest
    // analog: whether this Node is actually part of the wider grid.
    private void syncBlockState(Level level, BlockPos pos, BlockState state) {
        boolean connected = linkedMatrix != null;
        int energyLevel = (int) Math.min(4, Math.round(4 * energy / tier.capacity));
        if (state.getValue(NodeBlock.CONNECTED) != connected || state.getValue(NodeBlock.ENERGY) != energyLevel) {
            level.setBlock(pos, state.setValue(NodeBlock.CONNECTED, connected).setValue(NodeBlock.ENERGY, energyLevel), Block.UPDATE_CLIENTS);
        }
    }

    private boolean updateChargeIn() {
        ItemStack stack = inventory.getStackInSlot(SLOT_CHARGE_IN);
        IEnergyStorage storage = stack.getCapability(Capabilities.EnergyStorage.ITEM);
        if (storage == null || !storage.canExtract()) {
            return false;
        }
        int headroom = (int) Math.min(tier.bandwidth, tier.capacity - energy);
        if (headroom <= 0) {
            return false;
        }
        int extracted = storage.extractEnergy(headroom, false);
        if (extracted > 0) {
            energy += extracted;
            return true;
        }
        return false;
    }

    private boolean updateChargeOut() {
        ItemStack stack = inventory.getStackInSlot(SLOT_CHARGE_OUT);
        IEnergyStorage storage = stack.getCapability(Capabilities.EnergyStorage.ITEM);
        if (storage == null || !storage.canReceive() || energy <= 0) {
            return false;
        }
        int toGive = (int) Math.min(tier.bandwidth, energy);
        int accepted = storage.receiveEnergy(toGive, false);
        if (accepted > 0) {
            energy -= accepted;
            return true;
        }
        return false;
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.academycraft.node_" + tier.id);
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new NodeMenu(containerId, playerInventory, this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("Energy", energy);
        if (linkedMatrix != null) {
            tag.put("LinkedMatrix", NbtUtils.writeBlockPos(linkedMatrix));
        }
        ListTag users = new ListTag();
        for (BlockPos userPos : linkedUsers) {
            users.add(NbtUtils.writeBlockPos(userPos));
        }
        tag.put("LinkedUsers", users);
        tag.put("Inventory", inventory.serializeNBT(registries));
        if (placer != null) {
            tag.putUUID("Placer", placer);
        }
        tag.putString("NodeName", nodeName);
        tag.putString("Password", password);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        energy = tag.getDouble("Energy");
        linkedMatrix = tag.contains("LinkedMatrix") ? NbtUtils.readBlockPos(tag, "LinkedMatrix").orElse(null) : null;
        linkedUsers.clear();
        if (tag.contains("LinkedUsers")) {
            for (Tag element : tag.getList("LinkedUsers", Tag.TAG_INT_ARRAY)) {
                if (element instanceof IntArrayTag intArrayTag) {
                    int[] arr = intArrayTag.getAsIntArray();
                    if (arr.length == 3) {
                        linkedUsers.add(new BlockPos(arr[0], arr[1], arr[2]));
                    }
                }
            }
        }
        if (tag.contains("Inventory")) {
            inventory.deserializeNBT(registries, tag.getCompound("Inventory"));
        }
        placer = tag.hasUUID("Placer") ? tag.getUUID("Placer") : null;
        nodeName = tag.contains("NodeName") ? tag.getString("NodeName") : "Unnamed";
        password = tag.contains("Password") ? tag.getString("Password") : "";
    }
}
