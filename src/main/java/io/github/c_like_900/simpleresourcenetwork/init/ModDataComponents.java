package io.github.c_like_900.simpleresourcenetwork.init;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Registry for custom item Data Components in 1.21.
 */
public class ModDataComponents {
    public static final DeferredRegister<DataComponentType<?>> DATA_COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, SimpleResourceNetwork.MODID);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<PatternData>> PATTERN_DATA =
            DATA_COMPONENTS.register("pattern_data", () ->
                    DataComponentType.<PatternData>builder()
                            .persistent(PatternData.CODEC)
                            .networkSynchronized(PatternData.STREAM_CODEC)
                            .build()
            );

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<io.github.c_like_900.simpleresourcenetwork.item.NetworkLinkData>> NETWORK_LINK =
            DATA_COMPONENTS.register("network_link", () ->
                    DataComponentType.<io.github.c_like_900.simpleresourcenetwork.item.NetworkLinkData>builder()
                            .persistent(io.github.c_like_900.simpleresourcenetwork.item.NetworkLinkData.CODEC)
                            .networkSynchronized(io.github.c_like_900.simpleresourcenetwork.item.NetworkLinkData.STREAM_CODEC)
                            .build()
            );

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<java.util.List<net.minecraft.world.item.ItemStack>>> CRAFTING_MATRIX =
            DATA_COMPONENTS.register("crafting_matrix", () ->
                    DataComponentType.<java.util.List<net.minecraft.world.item.ItemStack>>builder()
                            .persistent(net.minecraft.world.item.ItemStack.OPTIONAL_CODEC.listOf())
                            .networkSynchronized(net.minecraft.world.item.ItemStack.OPTIONAL_STREAM_CODEC.apply(net.minecraft.network.codec.ByteBufCodecs.list()))
                            .build()
            );

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> TERMINAL_MODE =
            DATA_COMPONENTS.register("terminal_mode", () ->
                    DataComponentType.<Integer>builder()
                            .persistent(com.mojang.serialization.Codec.INT)
                            .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.VAR_INT)
                            .build()
            );
}
