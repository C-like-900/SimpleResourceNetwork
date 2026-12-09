package io.github.c_like_900.simpleresourcenetwork.network.payload;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentConfig;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentView;
import io.github.c_like_900.simpleresourcenetwork.progression.UpgradeDeviceHub;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public record ControllerSnapshotPayload(
        int containerId,
        int energy,
        int capacity,
        int drain,
        int nodes,
        int status,
        List<DevelopmentView> attributes,
        List<Integer> hubCounts,
        String message)
        implements CustomPacketPayload {
    private static final int MAX_TEXT_LENGTH = 256;
    private static final int MAX_ATTRIBUTE_LEVEL = 5;

    public ControllerSnapshotPayload(
            int containerId,
            int energy,
            int capacity,
            int drain,
            int nodes,
            int status,
            List<DevelopmentView> attributes,
            String message) {
        this(
                containerId,
                energy,
                capacity,
                drain,
                nodes,
                status,
                attributes,
                Collections.nCopies(UpgradeDeviceHub.COUNT, 1),
                message);
    }

    public ControllerSnapshotPayload {
        if (attributes.size() != DevelopmentAttribute.COUNT) {
            throw new IllegalArgumentException("Expected all development attributes");
        }
        if (attributes.stream().anyMatch(view -> view.costs().size() > DevelopmentConfig.MAX_UPGRADE_COST_ENTRIES)) {
            throw new IllegalArgumentException("Too many upgrade costs");
        }
        if (hubCounts.size() != UpgradeDeviceHub.COUNT
                || hubCounts.stream().anyMatch(count -> count == null || count < 0)) {
            throw new IllegalArgumentException("Expected non-negative counts for all upgrade device hubs");
        }
        attributes = List.copyOf(attributes);
        hubCounts = List.copyOf(hubCounts);
    }

    public int hubCount(UpgradeDeviceHub hub) {
        return hub == null ? 0 : hubCounts.get(hub.ordinal());
    }

    public boolean isAttributeDeviceUnlocked(DevelopmentAttribute attribute) {
        return UpgradeDeviceHub.isAttributeUnlocked(attribute, hubCounts);
    }

    public static final Type<ControllerSnapshotPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "controller_snapshot"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ControllerSnapshotPayload> STREAM_CODEC =
            new StreamCodec<>() {
                public ControllerSnapshotPayload decode(RegistryFriendlyByteBuf buffer) {
                    int menuId = buffer.readVarInt();
                    int energy = buffer.readVarInt();
                    int capacity = buffer.readVarInt();
                    int drain = buffer.readVarInt();
                    int nodes = buffer.readVarInt();
                    int status = buffer.readVarInt();
                    int size = buffer.readVarInt();
                    if (size != DevelopmentAttribute.COUNT) {
                        throw new IllegalArgumentException("Expected all development attributes");
                    }
                    List<DevelopmentView> attributeViews = new ArrayList<>();
                    for (int i = 0; i < size; i++) {
                        int level = buffer.readVarInt();
                        int maximum = buffer.readVarInt();
                        if (level < 0 || maximum < level || maximum > MAX_ATTRIBUTE_LEVEL) {
                            throw new IllegalArgumentException("Invalid development level");
                        }
                        String currentEffect = buffer.readUtf(MAX_TEXT_LENGTH);
                        String nextEffect = buffer.readUtf(MAX_TEXT_LENGTH);
                        int costCount = buffer.readVarInt();
                        if (costCount < 0 || costCount > DevelopmentConfig.MAX_UPGRADE_COST_ENTRIES) {
                            throw new IllegalArgumentException("Too many upgrade costs");
                        }
                        List<DevelopmentView.Cost> costEntries = new ArrayList<>();
                        for (int j = 0; j < costCount; j++) {
                            costEntries.add(
                                    new DevelopmentView.Cost(
                                            ItemStack.STREAM_CODEC.decode(buffer),
                                            buffer.readVarInt(),
                                            buffer.readVarInt()));
                        }
                        attributeViews.add(
                                new DevelopmentView(
                                        level,
                                        maximum,
                                        currentEffect,
                                        nextEffect,
                                        costEntries,
                                        buffer.readBoolean(),
                                        buffer.readUtf(MAX_TEXT_LENGTH)));
                    }
                    int hubSize = buffer.readVarInt();
                    if (hubSize != UpgradeDeviceHub.COUNT) {
                        throw new IllegalArgumentException("Expected all upgrade device hubs");
                    }
                    List<Integer> counts = new ArrayList<>(hubSize);
                    for (int i = 0; i < hubSize; i++) {
                        int count = buffer.readVarInt();
                        if (count < 0) {
                            throw new IllegalArgumentException("Negative device hub count");
                        }
                        counts.add(count);
                    }
                    return new ControllerSnapshotPayload(
                            menuId,
                            energy,
                            capacity,
                            drain,
                            nodes,
                            status,
                            List.copyOf(attributeViews),
                            List.copyOf(counts),
                            buffer.readUtf(MAX_TEXT_LENGTH));
                }

                public void encode(RegistryFriendlyByteBuf buffer, ControllerSnapshotPayload payload) {
                    buffer.writeVarInt(payload.containerId);
                    buffer.writeVarInt(payload.energy);
                    buffer.writeVarInt(payload.capacity);
                    buffer.writeVarInt(payload.drain);
                    buffer.writeVarInt(payload.nodes);
                    buffer.writeVarInt(payload.status);
                    buffer.writeVarInt(payload.attributes.size());
                    for (DevelopmentView attributeView : payload.attributes) {
                        buffer.writeVarInt(attributeView.level());
                        buffer.writeVarInt(attributeView.maximum());
                        buffer.writeUtf(attributeView.currentEffect(), MAX_TEXT_LENGTH);
                        buffer.writeUtf(attributeView.nextEffect(), MAX_TEXT_LENGTH);
                        buffer.writeVarInt(attributeView.costs().size());
                        for (DevelopmentView.Cost costEntry : attributeView.costs()) {
                            ItemStack.STREAM_CODEC.encode(buffer, costEntry.item());
                            buffer.writeVarInt(costEntry.required());
                            buffer.writeVarInt(costEntry.available());
                        }
                        buffer.writeBoolean(attributeView.affordable());
                        buffer.writeUtf(attributeView.availability(), MAX_TEXT_LENGTH);
                    }
                    buffer.writeVarInt(payload.hubCounts.size());
                    for (int count : payload.hubCounts) {
                        buffer.writeVarInt(count);
                    }
                    buffer.writeUtf(payload.message, MAX_TEXT_LENGTH);
                }
            };

    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
