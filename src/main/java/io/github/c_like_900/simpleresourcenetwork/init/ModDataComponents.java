package io.github.c_like_900.simpleresourcenetwork.init;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.item.NetworkLinkData;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.progression.ControllerData;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Registry for custom item Data Components in 1.21. */
public class ModDataComponents {
    public static final DeferredRegister<DataComponentType<?>> DATA_COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, SimpleResourceNetwork.MODID);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ControllerData>> CONTROLLER_DATA =
            DATA_COMPONENTS.register(
                    "controller_data",
                    () ->
                            DataComponentType.<ControllerData>builder()
                                    .persistent(ControllerData.CODEC)
                                    .networkSynchronized(ControllerData.STREAM_CODEC)
                                    .build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<PatternData>> PATTERN_DATA =
            DATA_COMPONENTS.register(
                    "pattern_data",
                    () ->
                            DataComponentType.<PatternData>builder()
                                    .persistent(PatternData.CODEC)
                                    .networkSynchronized(PatternData.STREAM_CODEC)
                                    .build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<NetworkLinkData>> NETWORK_LINK =
            DATA_COMPONENTS.register(
                    "network_link",
                    () ->
                            DataComponentType.<NetworkLinkData>builder()
                                    .persistent(NetworkLinkData.CODEC)
                                    .networkSynchronized(NetworkLinkData.STREAM_CODEC)
                                    .build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<NetworkLinkData>> REMEMBERED_RELAY =
            DATA_COMPONENTS.register(
                    "remembered_relay",
                    () ->
                            DataComponentType.<NetworkLinkData>builder()
                                    .persistent(NetworkLinkData.CODEC)
                                    .networkSynchronized(NetworkLinkData.STREAM_CODEC)
                                    .build());
}
