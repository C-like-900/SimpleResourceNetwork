package io.github.c_like_900.simpleresourcenetwork.blockentity;

import io.github.c_like_900.simpleresourcenetwork.init.ModBlockEntities;
import io.github.c_like_900.simpleresourcenetwork.menu.InterfaceMenu;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jetbrains.annotations.Nullable;

/**
 * Network Interface Block Entity:
 * Maintains filtered items in its local buffer pulled from the network.
 * External pipes and machines can extract from or push into the buffer.
 * Unwanted items or excess pushed into the buffer are automatically imported into the network.
 */
public class InterfaceBlockEntity extends BlockEntity implements INetworkNode, MenuProvider {

    private final SimpleContainer filterInventory = new SimpleContainer(9) {
        @Override
        public void setChanged() {
            super.setChanged();
            InterfaceBlockEntity.this.setChanged();
        }
    };

    private final SimpleContainer bufferInventory = new SimpleContainer(9) {
        @Override
        public void setChanged() {
            super.setChanged();
            InterfaceBlockEntity.this.setChanged();
        }
    };

    private ResourceNetwork network;
    private int tickCount = 0;

    public InterfaceBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.INTERFACE.get(), pos, state);
    }

    public SimpleContainer getFilterInventory() {
        return filterInventory;
    }

    public SimpleContainer getBufferInventory() {
        return bufferInventory;
    }

    @Override
    public Level getLevel() {
        return super.getLevel();
    }

    @Override
    public BlockPos getBlockPos() {
        return this.worldPosition;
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

    public void serverTick() {
        if (level == null || level.isClientSide()) return;
        if (network == null || !network.isActive()) return;

        tickCount++;
        if (tickCount % 5 != 0) return;

        for (int i = 0; i < 9; i++) {
            ItemStack filter = filterInventory.getItem(i);
            ItemStack buffer = bufferInventory.getItem(i);

            if (filter.isEmpty()) {
                // No filter configured: push any buffer items into network
                if (!buffer.isEmpty()) {
                    ItemStack remainder = network.insertItem(buffer, false);
                    bufferInventory.setItem(i, remainder);
                }
            } else {
                // Filter configured
                if (!buffer.isEmpty() && !ItemStack.isSameItemSameComponents(filter, buffer)) {
                    // Buffer has wrong item: push it into network
                    ItemStack remainder = network.insertItem(buffer, false);
                    bufferInventory.setItem(i, remainder);
                } else {
                    int currentCount = buffer.isEmpty() ? 0 : buffer.getCount();
                    int desiredCount = filter.getCount();

                    if (currentCount < desiredCount) {
                        int needed = desiredCount - currentCount;
                        ItemStack extracted = network.extractItem(filter, needed, false);
                        if (!extracted.isEmpty()) {
                            if (buffer.isEmpty()) {
                                bufferInventory.setItem(i, extracted);
                            } else {
                                buffer.grow(extracted.getCount());
                                bufferInventory.setItem(i, buffer);
                            }
                        }
                    } else if (currentCount > desiredCount) {
                        int excess = currentCount - desiredCount;
                        ItemStack toReturn = buffer.copyWithCount(excess);
                        ItemStack remainder = network.insertItem(toReturn, false);
                        int returned = excess - remainder.getCount();
                        if (returned > 0) {
                            buffer.shrink(returned);
                            bufferInventory.setItem(i, buffer);
                        }
                    }
                }
            }
        }
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.simple_resource_network.interface");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new InterfaceMenu(containerId, playerInventory, this);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        for (int i = 0; i < filterInventory.getContainerSize(); i++) {
            ItemStack stack = filterInventory.getItem(i);
            if (!stack.isEmpty()) {
                output.store("Filter_" + i, ItemStack.CODEC, stack);
            }
        }
        for (int i = 0; i < bufferInventory.getContainerSize(); i++) {
            ItemStack stack = bufferInventory.getItem(i);
            if (!stack.isEmpty()) {
                output.store("Buffer_" + i, ItemStack.CODEC, stack);
            }
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        for (int i = 0; i < filterInventory.getContainerSize(); i++) {
            ItemStack stack = input.read("Filter_" + i, ItemStack.CODEC).orElse(ItemStack.EMPTY);
            filterInventory.setItem(i, stack);
        }
        for (int i = 0; i < bufferInventory.getContainerSize(); i++) {
            ItemStack stack = input.read("Buffer_" + i, ItemStack.CODEC).orElse(ItemStack.EMPTY);
            bufferInventory.setItem(i, stack);
        }
    }
}
