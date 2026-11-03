package io.github.c_like_900.simpleresourcenetwork.blockentity;

import io.github.c_like_900.simpleresourcenetwork.block.CraftingCableBlock;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlockEntities;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.item.CraftingPatternItem;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.menu.PatternStorageMenu;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.items.ItemStackHandler;

import org.jetbrains.annotations.Nullable;

import java.util.*;

/**
 * BlockEntity for Pattern Vault / Pattern Storage (Хранилище шаблонов). Houses 108 pattern slots (2 pages of 54) that
 * distribute pattern references across connected Crafter blocks via Crafting Pipes.
 */
public class PatternStorageBlockEntity extends BlockEntity implements INetworkNode, MenuProvider {
    public static final int TOTAL_SLOTS = 108;

    private ResourceNetwork network;

    private final ItemStackHandler inventory =
            new ItemStackHandler(TOTAL_SLOTS) {
                @Override
                public boolean isItemValid(int slot, ItemStack stack) {
                    return stack.is(ModItems.CRAFTING_PATTERN.get());
                }

                @Override
                public int getSlotLimit(int slot) {
                    return 1;
                }

                @Override
                protected void onContentsChanged(int slot) {
                    setChanged();
                    notifyConnectedCrafters();
                }
            };

    public PatternStorageBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PATTERN_STORAGE.get(), pos, state);
    }

    @Nullable
    @Override
    public ResourceNetwork getNetwork() {
        return network;
    }

    @Override
    public void setNetwork(@Nullable ResourceNetwork network) {
        this.network = network;
    }

    public ItemStackHandler getInventory() {
        return inventory;
    }

    public boolean canConnectOnSide(Direction side) {
        return side
                != getBlockState()
                        .getValue(io.github.c_like_900.simpleresourcenetwork.block.PatternStorageBlock.FACING);
    }

    public List<PatternData> getValidPatterns() {
        List<PatternData> list = new ArrayList<>();
        for (int i = 0; i < inventory.getSlots(); i++) {
            ItemStack stack = inventory.getStackInSlot(i);
            if (stack.is(ModItems.CRAFTING_PATTERN.get())) {
                PatternData data = CraftingPatternItem.getPatternData(stack);
                if (data.isValid()) {
                    list.add(data);
                }
            }
        }
        return list;
    }

    public void notifyConnectedCrafters() {
        if (level == null || level.isClientSide()) {
            return;
        }
        Queue<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> visited = new HashSet<>();
        queue.add(worldPosition);
        visited.add(worldPosition);

        while (!queue.isEmpty()) {
            BlockPos current = queue.poll();
            for (Direction dir : Direction.values()) {
                BlockPos next = current.relative(dir);
                if (visited.contains(next)) {
                    continue;
                }

                BlockState state = level.getBlockState(next);
                if (state.getBlock() instanceof CraftingCableBlock) {
                    visited.add(next);
                    queue.add(next);
                } else {
                    BlockEntity be = level.getBlockEntity(next);
                    if (be instanceof CrafterBlockEntity crafter) {
                        visited.add(next);
                        crafter.invalidateCraftingCables();
                    } else if (be instanceof PatternStorageBlockEntity) {
                        visited.add(next);
                    }
                }
            }
        }
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("gui.simple_resource_network.pattern_storage");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new PatternStorageMenu(containerId, playerInventory, this);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        for (int i = 0; i < inventory.getSlots(); i++) {
            ItemStack stack = inventory.getStackInSlot(i);
            if (!stack.isEmpty()) {
                output.store("Slot_" + i, ItemStack.CODEC, stack);
            }
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        for (int i = 0; i < inventory.getSlots(); i++) {
            ItemStack stack = input.read("Slot_" + i, ItemStack.CODEC).orElse(ItemStack.EMPTY);
            inventory.setStackInSlot(i, stack);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
