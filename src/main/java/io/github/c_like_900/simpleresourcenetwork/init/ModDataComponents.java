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
}
