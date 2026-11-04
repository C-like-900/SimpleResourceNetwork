package io.github.c_like_900.simpleresourcenetwork.processing;

import com.mojang.authlib.GameProfile;

import io.github.c_like_900.simpleresourcenetwork.item.PatternStep;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.util.TriState;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.VanillaContainerWrapper;
import net.neoforged.neoforge.transfer.item.WorldlyContainerWrapper;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Executes game interactions on the server. No desktop input or client-side state is involved. */
public final class ProcessingInteractions {
    public record Outcome(int delivered, List<ItemStack> returned, boolean failed) {}

    private static final ThreadLocal<Boolean> INTERACTING = ThreadLocal.withInitial(() -> false);

    private ProcessingInteractions() {}

    public static ResourceHandler<ItemResource> inventory(ProcessingEndpoint endpoint) {
        var level = endpoint.level();
        if (!level.isLoaded(endpoint.targetPos()) || !level.isLoaded(endpoint.providerPos())) {
            return null;
        }
        var handler = level.getCapability(Capabilities.Item.BLOCK, endpoint.targetPos(), endpoint.targetFace());
        if (handler != null) {
            return handler;
        }
        BlockEntity entity = level.getBlockEntity(endpoint.targetPos());
        if (entity instanceof WorldlyContainer container) {
            return new WorldlyContainerWrapper(container, endpoint.targetFace());
        }
        return entity instanceof Container container ? VanillaContainerWrapper.of(container) : null;
    }

    /** An auto-routed click must not remove the already-filled contents of an earlier pedestal. */
    public static boolean canAcceptClick(ProcessingEndpoint endpoint, ItemStack offered) {
        if (!endpoint.level().isLoaded(endpoint.providerPos()) || !endpoint.level().isLoaded(endpoint.targetPos())) {
            return false;
        }
        var handler = inventory(endpoint);
        if (handler == null) {
            return true;
        }
        try (Transaction transaction = Transaction.openRoot()) {
            ItemResource resource = ItemResource.of(offered);
            for (int slot = 0; slot < handler.size(); slot++) {
                if (handler.insert(slot, resource, 1, transaction) > 0) {
                    return true;
                }
            }
        }
        return false;
    }

    public static Outcome insert(ProcessingEndpoint endpoint, ItemStack offered) {
        int accepted = 0;
        boolean committing = false;
        try {
            var handler = inventory(endpoint);
            if (handler == null) {
                return new Outcome(0, List.of(offered), false);
            }
            try (Transaction transaction = Transaction.openRoot()) {
                ItemResource resource = ItemResource.of(offered);
                for (int slot = 0; slot < handler.size() && accepted < offered.getCount(); slot++) {
                    int inserted = handler.insert(slot, resource, offered.getCount() - accepted, transaction);
                    if (inserted < 0 || inserted > offered.getCount() - accepted) {
                        throw new IllegalStateException("Invalid processing destination insertion");
                    }
                    accepted += inserted;
                }
                if (accepted > 0) {
                    // Root-commit callbacks run after ownership changes. A failed callback must not duplicate input.
                    committing = true;
                    transaction.commit();
                }
            }
        } catch (RuntimeException invalidDestination) {
            if (committing) {
                return new Outcome(
                        accepted,
                        accepted == offered.getCount()
                                ? List.of()
                                : List.of(offered.copyWithCount(offered.getCount() - accepted)),
                        true);
            }
            return new Outcome(0, List.of(offered), true);
        }
        return new Outcome(
                accepted,
                accepted == offered.getCount()
                        ? List.of()
                        : List.of(offered.copyWithCount(offered.getCount() - accepted)),
                false);
    }

    public static Outcome click(ProcessingEndpoint endpoint, ItemStack offered, PatternStep step) {
        var level = endpoint.level();
        if (INTERACTING.get()
                || !level.getServer().isSameThread()
                || !level.isLoaded(endpoint.targetPos())
                || !level.isLoaded(endpoint.providerPos())) {
            return new Outcome(0, List.of(offered), false);
        }
        var emitter = level.getBlockEntity(endpoint.providerPos());
        UUID owner = emitter instanceof ProcessingEmitter provider ? provider.processingOwner() : null;
        if (owner == null || owner.equals(new UUID(0, 0))) {
            owner =
                    UUID.nameUUIDFromBytes(
                            (level.dimension().identifier() + ":" + endpoint.providerPos().asLong())
                                    .getBytes(StandardCharsets.UTF_8));
        }
        var actor = FakePlayerFactory.get(level, new GameProfile(owner, "[SRN]"));
        // Keep cached fake-player state private to this short action; returned buckets/tools remain owned items.
        List<ItemStack> previous = new ArrayList<>();
        for (int slot = 0; slot < actor.getInventory().getContainerSize(); slot++) {
            previous.add(actor.getInventory().getItem(slot).copy());
        }
        int selected = actor.getInventory().getSelectedSlot();
        boolean wasSneaking = actor.isShiftKeyDown();
        var position = actor.position();
        ItemStack previousCarried = actor.inventoryMenu.getCarried().copy();
        var beforeState = level.getBlockState(endpoint.targetPos());
        BlockEntity target = level.getBlockEntity(endpoint.targetPos());
        CompoundTag beforeData = target == null ? null : target.saveCustomOnly(level.registryAccess());
        boolean failed = false;
        boolean changed = false;
        List<ItemStack> returned = new ArrayList<>();
        INTERACTING.set(true);
        try {
            actor.getInventory().clearContent();
            actor.inventoryMenu.setCarried(ItemStack.EMPTY);
            actor.getInventory().setSelectedSlot(0);
            actor.setItemInHand(InteractionHand.MAIN_HAND, offered.copy());
            actor.setShiftKeyDown(step.sneaking());
            Vec3 hit =
                    Vec3.atCenterOf(endpoint.targetPos())
                            .add(Vec3.atLowerCornerOf(endpoint.targetFace().getUnitVec3i()).scale(.501));
            actor.setPos(hit.add(Vec3.atLowerCornerOf(endpoint.targetFace().getUnitVec3i()).scale(.75)));
            if (step.mode() == PatternStep.Mode.RIGHT_CLICK) {
                actor.gameMode.useItemOn(
                        actor,
                        level,
                        actor.getMainHandItem(),
                        InteractionHand.MAIN_HAND,
                        new BlockHitResult(hit, endpoint.targetFace(), endpoint.targetPos(), false));
            } else {
                var event =
                        CommonHooks.onLeftClickBlock(
                                actor,
                                endpoint.targetPos(),
                                endpoint.targetFace(),
                                ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK);
                if (!event.isCanceled() && event.getUseBlock() != TriState.FALSE) {
                    beforeState.attack(level, endpoint.targetPos(), actor);
                }
            }
            BlockEntity after = level.getBlockEntity(endpoint.targetPos());
            changed =
                    !beforeState.equals(level.getBlockState(endpoint.targetPos()))
                            || (beforeData != null
                                    && after != null
                                    && !beforeData.equals(after.saveCustomOnly(level.registryAccess())));
        } catch (RuntimeException failedInteraction) {
            // World interactions cannot be rolled back generically. Halt the job rather than retry an unknown effect.
            failed = true;
        } finally {
            // Close opened inventories before collecting their returned cursor/crafting items.
            try {
                if (actor.containerMenu != actor.inventoryMenu) {
                    actor.closeContainer();
                }
            } catch (RuntimeException failedCloseHook) {
                failed = true;
            }
            ItemStack carried = actor.containerMenu.getCarried();
            if (!carried.isEmpty()) {
                returned.add(carried.copy());
            }
            actor.containerMenu.setCarried(ItemStack.EMPTY);
            for (int slot = 0; slot < actor.getInventory().getContainerSize(); slot++) {
                ItemStack stack = actor.getInventory().getItem(slot);
                if (!stack.isEmpty()) {
                    returned.add(stack.copy());
                }
            }
            actor.containerMenu = actor.inventoryMenu;
            actor.inventoryMenu.setCarried(previousCarried);
            actor.getInventory().clearContent();
            for (int slot = 0; slot < previous.size(); slot++) {
                actor.getInventory().setItem(slot, previous.get(slot));
            }
            actor.getInventory().setSelectedSlot(selected);
            actor.setShiftKeyDown(wasSneaking);
            actor.setPos(position);
            INTERACTING.set(false);
        }
        int remaining =
                returned.stream()
                        .filter(stack -> ItemStack.isSameItemSameComponents(stack, offered))
                        .mapToInt(ItemStack::getCount)
                        .sum();
        changed |= returned.size() != 1 || remaining != offered.getCount();
        int consumed = Math.clamp(offered.getCount() - remaining, 0, offered.getCount());
        return new Outcome(consumed > 0 ? consumed : changed ? offered.getCount() : 0, List.copyOf(returned), failed);
    }

    public static void pulse(ProcessingEndpoint endpoint) {
        if (endpoint.level().isLoaded(endpoint.providerPos())
                && endpoint.level().getBlockEntity(endpoint.providerPos()) instanceof ProcessingEmitter emitter) {
            emitter.pulseForProcessing();
        }
    }
}
