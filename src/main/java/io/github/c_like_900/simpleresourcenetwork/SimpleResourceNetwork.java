package io.github.c_like_900.simpleresourcenetwork;

import io.github.c_like_900.simpleresourcenetwork.client.ClientModEvents;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlockEntities;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModCreativeTabs;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.init.ModMenuTypes;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

@Mod(SimpleResourceNetwork.MODID)
public class SimpleResourceNetwork {
    public static final String MODID = "simple_resource_network";
    public static final Logger LOGGER = LogUtils.getLogger();

    public SimpleResourceNetwork(IEventBus modEventBus, net.neoforged.fml.ModContainer modContainer) {
        modContainer.registerConfig(net.neoforged.fml.config.ModConfig.Type.SERVER,
                io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentConfig.SPEC,
                "simple_resource_network-development.toml");
        ModBlocks.BLOCKS.register(modEventBus);
        ModItems.ITEMS.register(modEventBus);
        io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents.DATA_COMPONENTS.register(modEventBus);
        ModBlockEntities.BLOCK_ENTITIES.register(modEventBus);
        ModMenuTypes.MENUS.register(modEventBus);
        ModCreativeTabs.CREATIVE_MODE_TABS.register(modEventBus);
        io.github.c_like_900.simpleresourcenetwork.filter.FilterFeature.register(modEventBus);
        io.github.c_like_900.simpleresourcenetwork.monitor.MonitorFeature.register(modEventBus);

        if (net.neoforged.fml.loading.FMLEnvironment.getDist().isClient()) {
            modEventBus.addListener(ClientModEvents::registerScreens);
            modEventBus.addListener(ClientModEvents::registerRenderers);
            modEventBus.addListener(io.github.c_like_900.simpleresourcenetwork.client.DisplayRenderTypes::register);
        }
        modEventBus.addListener(io.github.c_like_900.simpleresourcenetwork.network.payload.ModNetworking::registerPayloads);
        modEventBus.addListener(io.github.c_like_900.simpleresourcenetwork.filter.FilterFeature::registerPayloads);
        modEventBus.addListener(io.github.c_like_900.simpleresourcenetwork.monitor.MonitorFeature::registerPayloads);
        modEventBus.addListener(this::registerCapabilities);
        modEventBus.addListener(this::commonSetup);
        LOGGER.info("Simple Resource Network initialized with all registries!");
    }

    private void registerCapabilities(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(
                net.neoforged.neoforge.capabilities.Capabilities.Item.BLOCK,
                ModBlockEntities.CRAFTER.get(),
                (crafterBe, side) -> net.neoforged.neoforge.transfer.item.VanillaContainerWrapper.of(crafterBe)
        );
        event.registerBlockEntity(
                net.neoforged.neoforge.capabilities.Capabilities.Item.BLOCK,
                ModBlockEntities.INTERFACE.get(),
                (interfaceBe, side) -> net.neoforged.neoforge.transfer.item.VanillaContainerWrapper.of(interfaceBe.getBufferInventory())
        );
        event.registerBlockEntity(
                net.neoforged.neoforge.capabilities.Capabilities.Item.BLOCK,
                ModBlockEntities.STORAGE_DRAWER.get(),
                (drawerBe, side) -> drawerBe.getItemHandler()
        );
        event.registerBlockEntity(
                net.neoforged.neoforge.capabilities.Capabilities.Energy.BLOCK,
                ModBlockEntities.CONTROLLER.get(),
                (controllerBe, side) -> controllerBe.getEnergyStorage()
        );
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        LOGGER.info("Simple Resource Network common setup complete!");
    }
}
