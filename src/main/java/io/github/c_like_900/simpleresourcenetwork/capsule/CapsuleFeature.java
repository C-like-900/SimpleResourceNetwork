package io.github.c_like_900.simpleresourcenetwork.capsule;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Common registration for Stage V — Quantum Capsule ({@code quantum_capsule} item + {@code quantum_capsule_data}
 * compressed spatial DataComponent).
 */
public final class CapsuleFeature {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SimpleResourceNetwork.MODID);
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, SimpleResourceNetwork.MODID);

    public static final DeferredItem<QuantumCapsuleItem> CAPSULE_ITEM =
            ITEMS.registerItem("quantum_capsule", QuantumCapsuleItem::new);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<QuantumCapsuleData>> CAPSULE_DATA =
            COMPONENTS.register(
                    "quantum_capsule_data",
                    () ->
                            DataComponentType.<QuantumCapsuleData>builder()
                                    .persistent(QuantumCapsuleData.CODEC)
                                    .networkSynchronized(QuantumCapsuleData.STREAM_CODEC)
                                    .build());

    private CapsuleFeature() {}

    public static void register(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
        COMPONENTS.register(modEventBus);
    }
}
