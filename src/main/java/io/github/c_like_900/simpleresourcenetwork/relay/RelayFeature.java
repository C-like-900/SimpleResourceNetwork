package io.github.c_like_900.simpleresourcenetwork.relay;

import com.mojang.serialization.Codec;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class RelayFeature {
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, SimpleResourceNetwork.MODID);
    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, SimpleResourceNetwork.MODID);
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> LEVEL =
            COMPONENTS.register(
                    "relay_level",
                    () ->
                            DataComponentType.<Integer>builder()
                                    .persistent(Codec.intRange(0, RelayProgression.MAX_LEVEL))
                                    .networkSynchronized(ByteBufCodecs.VAR_INT)
                                    .build());
    public static final DeferredHolder<MenuType<?>, MenuType<RelayMenu>> MENU =
            MENUS.register("relay", () -> IMenuTypeExtension.create(RelayMenu::new));

    private RelayFeature() {}

    public static void register(IEventBus bus) {
        COMPONENTS.register(bus);
        MENUS.register(bus);
    }
}
