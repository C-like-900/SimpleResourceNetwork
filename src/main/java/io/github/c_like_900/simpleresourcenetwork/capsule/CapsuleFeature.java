package io.github.c_like_900.simpleresourcenetwork.capsule;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Common registration for Stage V — 3-tier Quantum Capsules ({@code quantum_capsule_small} 3×3×3, {@code
 * quantum_capsule} 9×9×9, {@code quantum_capsule_large} 15×15×15), compressed {@code quantum_capsule_data} component,
 * and drag-selection C2S sync payload.
 */
public final class CapsuleFeature {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SimpleResourceNetwork.MODID);
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, SimpleResourceNetwork.MODID);

    public static final DeferredItem<QuantumCapsuleItem> CAPSULE_SMALL =
            ITEMS.registerItem(
                    "quantum_capsule_small",
                    props ->
                            new QuantumCapsuleItem(
                                    props,
                                    QuantumCapsuleMath.TIER_SMALL_SIZE,
                                    QuantumCapsuleMath.TIER_SMALL_ENERGY,
                                    QuantumCapsuleMath.TIER_SMALL_FACTORY_ENERGY,
                                    0xFF38D9C0));

    public static final DeferredItem<QuantumCapsuleItem> CAPSULE_ITEM =
            ITEMS.registerItem(
                    "quantum_capsule",
                    props ->
                            new QuantumCapsuleItem(
                                    props,
                                    QuantumCapsuleMath.TIER_MEDIUM_SIZE,
                                    QuantumCapsuleMath.TIER_MEDIUM_ENERGY,
                                    QuantumCapsuleMath.TIER_MEDIUM_FACTORY_ENERGY,
                                    0xFF4BE5FF));

    public static final DeferredItem<QuantumCapsuleItem> CAPSULE_LARGE =
            ITEMS.registerItem(
                    "quantum_capsule_large",
                    props ->
                            new QuantumCapsuleItem(
                                    props,
                                    QuantumCapsuleMath.TIER_LARGE_SIZE,
                                    QuantumCapsuleMath.TIER_LARGE_ENERGY,
                                    QuantumCapsuleMath.TIER_LARGE_FACTORY_ENERGY,
                                    0xFFF5B742));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<QuantumCapsuleData>> CAPSULE_DATA =
            COMPONENTS.register(
                    "quantum_capsule_data",
                    () ->
                            DataComponentType.<QuantumCapsuleData>builder()
                                    .persistent(QuantumCapsuleData.CODEC)
                                    .networkSynchronized(QuantumCapsuleData.STREAM_CODEC)
                                    .build());

    /** C2S payload finalizing a client drag-selected bounding box onto the held empty Quantum Capsule. */
    public record SetSelectionPayload(int handOrdinal, BlockPos pos1, BlockPos pos2, String dimension)
            implements CustomPacketPayload {
        public static final Type<SetSelectionPayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "capsule_set_selection"));

        public static final StreamCodec<RegistryFriendlyByteBuf, SetSelectionPayload> STREAM_CODEC =
                StreamCodec.of(
                        (buf, p) -> {
                            buf.writeVarInt(p.handOrdinal());
                            buf.writeBlockPos(p.pos1());
                            buf.writeBlockPos(p.pos2());
                            buf.writeUtf(p.dimension(), 128);
                        },
                        buf ->
                                new SetSelectionPayload(
                                        buf.readVarInt(), buf.readBlockPos(), buf.readBlockPos(), buf.readUtf(128)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    private CapsuleFeature() {}

    public static void register(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
        COMPONENTS.register(modEventBus);
    }

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        var reg = event.registrar("1");
        reg.playToServer(
                SetSelectionPayload.TYPE, SetSelectionPayload.STREAM_CODEC, CapsuleFeature::handleSetSelection);
    }

    private static void handleSetSelection(SetSelectionPayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(
                () -> {
                    if (!(ctx.player() instanceof ServerPlayer player)) {
                        return;
                    }
                    InteractionHand hand =
                            payload.handOrdinal() == 1 ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
                    QuantumCapsuleItem.applyServerSelection(
                            player, hand, payload.pos1(), payload.pos2(), payload.dimension());
                });
    }
}
