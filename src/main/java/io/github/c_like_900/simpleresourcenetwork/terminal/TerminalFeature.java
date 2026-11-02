package io.github.c_like_900.simpleresourcenetwork.terminal;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class TerminalFeature {
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, SimpleResourceNetwork.MODID);
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<TerminalData>> DATA =
            COMPONENTS.register(
                    "terminal_data",
                    () ->
                            DataComponentType.<TerminalData>builder()
                                    .persistent(TerminalData.CODEC)
                                    .networkSynchronized(TerminalData.STREAM_CODEC)
                                    .build());

    private TerminalFeature() {}

    public static void register(IEventBus bus) {
        COMPONENTS.register(bus);
        NeoForge.EVENT_BUS.addListener(QuantumLink::tick);
    }

    public static TerminalData data(ItemStack stack) {
        return TerminalData.get(stack);
    }
}
