package io.github.c_like_900.simpleresourcenetwork;

import com.mojang.logging.LogUtils;

import io.github.c_like_900.simpleresourcenetwork.anchor.AnchorChunkLoader;
import io.github.c_like_900.simpleresourcenetwork.anchor.AnchorConfig;
import io.github.c_like_900.simpleresourcenetwork.anchor.AnchorFeature;
import io.github.c_like_900.simpleresourcenetwork.antimatter.AntimatterConfig;
import io.github.c_like_900.simpleresourcenetwork.antimatter.AntimatterFeature;
import io.github.c_like_900.simpleresourcenetwork.autocraft.AutocraftFeature;
import io.github.c_like_900.simpleresourcenetwork.autocraft.AutocraftPinnedTracker;
import io.github.c_like_900.simpleresourcenetwork.automation.AutomationFeature;
import io.github.c_like_900.simpleresourcenetwork.capsule.CapsuleFeature;
import io.github.c_like_900.simpleresourcenetwork.client.ClientModEvents;
import io.github.c_like_900.simpleresourcenetwork.client.DisplayRenderTypes;
import io.github.c_like_900.simpleresourcenetwork.creativeenergy.CreativeEnergyFeature;
import io.github.c_like_900.simpleresourcenetwork.deconstructor.DeconstructorFeature;
import io.github.c_like_900.simpleresourcenetwork.energycell.EnergyCellFeature;
import io.github.c_like_900.simpleresourcenetwork.entangled.EntangledFeature;
import io.github.c_like_900.simpleresourcenetwork.essence.EssenceFeature;
import io.github.c_like_900.simpleresourcenetwork.experience.XpObeliskFeature;
import io.github.c_like_900.simpleresourcenetwork.filter.FilterFeature;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidFeature;
import io.github.c_like_900.simpleresourcenetwork.gas.GasFeature;
import io.github.c_like_900.simpleresourcenetwork.gateway.GatewayFeature;
import io.github.c_like_900.simpleresourcenetwork.generator.GeneratorConfig;
import io.github.c_like_900.simpleresourcenetwork.generator.GeneratorFeature;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlockEntities;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModCreativeTabs;
import io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.init.ModMenuTypes;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorFeature;
import io.github.c_like_900.simpleresourcenetwork.network.payload.ModNetworking;
import io.github.c_like_900.simpleresourcenetwork.patterneditor.PatternEditorFeature;
import io.github.c_like_900.simpleresourcenetwork.pipe.PipeFeature;
import io.github.c_like_900.simpleresourcenetwork.potion.PotionFeature;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentConfig;
import io.github.c_like_900.simpleresourcenetwork.quarry.QuarryFeature;
import io.github.c_like_900.simpleresourcenetwork.redstone.RedstoneFeature;
import io.github.c_like_900.simpleresourcenetwork.relay.RelayConfig;
import io.github.c_like_900.simpleresourcenetwork.relay.RelayFeature;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicFeature;
import io.github.c_like_900.simpleresourcenetwork.spawncontrol.SpawnControlFeature;
import io.github.c_like_900.simpleresourcenetwork.spawncontrol.SpawnControlRegistry;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageFeature;
import io.github.c_like_900.simpleresourcenetwork.telemetry.TelemetryFeature;
import io.github.c_like_900.simpleresourcenetwork.teleport.TeleportFeature;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalConfig;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalFeature;
import io.github.c_like_900.simpleresourcenetwork.terminal.menu.TerminalMenus;
import io.github.c_like_900.simpleresourcenetwork.topology.TopologyFeature;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

import org.slf4j.Logger;

@Mod(SimpleResourceNetwork.MODID)
public class SimpleResourceNetwork {
    public static final String MODID = "simple_resource_network";
    public static final Logger LOGGER = LogUtils.getLogger();

    public SimpleResourceNetwork(IEventBus modEventBus, net.neoforged.fml.ModContainer modContainer) {
        modContainer.registerConfig(
                net.neoforged.fml.config.ModConfig.Type.SERVER,
                DevelopmentConfig.SPEC,
                "simple_resource_network-development.toml");
        modContainer.registerConfig(
                net.neoforged.fml.config.ModConfig.Type.SERVER,
                GeneratorConfig.SPEC,
                "simple_resource_network-synthesis.toml");
        modContainer.registerConfig(
                net.neoforged.fml.config.ModConfig.Type.SERVER,
                AntimatterConfig.SPEC,
                "simple_resource_network-antimatter.toml");
        modContainer.registerConfig(
                net.neoforged.fml.config.ModConfig.Type.SERVER,
                TerminalConfig.SPEC,
                "simple_resource_network-terminal.toml");
        ModBlocks.BLOCKS.register(modEventBus);
        modContainer.registerConfig(
                net.neoforged.fml.config.ModConfig.Type.SERVER, RelayConfig.SPEC, "simple_resource_network-relay.toml");
        modContainer.registerConfig(
                net.neoforged.fml.config.ModConfig.Type.SERVER,
                AnchorConfig.SPEC,
                "simple_resource_network-anchor.toml");
        ModItems.ITEMS.register(modEventBus);
        ModDataComponents.DATA_COMPONENTS.register(modEventBus);
        ModBlockEntities.BLOCK_ENTITIES.register(modEventBus);
        ModMenuTypes.MENUS.register(modEventBus);
        ModCreativeTabs.CREATIVE_MODE_TABS.register(modEventBus);
        FilterFeature.register(modEventBus);
        MonitorFeature.register(modEventBus);
        GeneratorFeature.register(modEventBus);
        AntimatterFeature.register(modEventBus);
        CreativeEnergyFeature.register(modEventBus);
        BulkStorageFeature.register(modEventBus);
        TerminalFeature.register(modEventBus);
        TerminalMenus.register(modEventBus);
        RelayFeature.register(modEventBus);
        EntangledFeature.register(modEventBus);
        GatewayFeature.register(modEventBus);
        FluidFeature.register(modEventBus);
        GasFeature.register(modEventBus);
        EnergyCellFeature.register(modEventBus);
        XpObeliskFeature.register(modEventBus);
        EssenceFeature.register(modEventBus);
        AnchorFeature.register(modEventBus);
        PipeFeature.register(modEventBus);
        SchematicFeature.register(modEventBus);
        RedstoneFeature.register(modEventBus);
        DeconstructorFeature.register(modEventBus);
        SpawnControlFeature.register(modEventBus);
        CapsuleFeature.register(modEventBus);
        TeleportFeature.register(modEventBus);
        PotionFeature.register(modEventBus);
        AutomationFeature.register(modEventBus);
        QuarryFeature.register(modEventBus);

        if (net.neoforged.fml.loading.FMLEnvironment.getDist().isClient()) {
            modEventBus.addListener(ClientModEvents::registerScreens);
            modEventBus.addListener(ClientModEvents::registerRenderers);
            modEventBus.addListener(DisplayRenderTypes::register);
            io.github.c_like_900.simpleresourcenetwork.ponder.PonderClientHooks.registerModListeners(modEventBus);
            io.github.c_like_900.simpleresourcenetwork.topology.client.TopologyClient.registerModListeners(modEventBus);
            io.github.c_like_900.simpleresourcenetwork.capsule.client.CapsuleClient.registerModListeners(modEventBus);
        }
        modEventBus.addListener(ModNetworking::registerPayloads);
        modEventBus.addListener(FilterFeature::registerPayloads);
        modEventBus.addListener(MonitorFeature::registerPayloads);
        modEventBus.addListener(TerminalMenus::registerPayloads);
        modEventBus.addListener(PatternEditorFeature::registerPayloads);
        modEventBus.addListener(FluidFeature::registerPayloads);
        modEventBus.addListener(GasFeature::registerPayloads);
        modEventBus.addListener(EnergyCellFeature::registerPayloads);
        modEventBus.addListener(XpObeliskFeature::registerPayloads);
        modEventBus.addListener(EssenceFeature::registerPayloads);
        modEventBus.addListener(AnchorFeature::registerPayloads);
        modEventBus.addListener(PipeFeature::registerPayloads);
        modEventBus.addListener(SchematicFeature::registerPayloads);
        modEventBus.addListener(RedstoneFeature::registerPayloads);
        modEventBus.addListener(DeconstructorFeature::registerPayloads);
        modEventBus.addListener(TopologyFeature::registerPayloads);
        modEventBus.addListener(TelemetryFeature::registerPayloads);
        modEventBus.addListener(AutocraftFeature::registerPayloads);
        modEventBus.addListener(SpawnControlFeature::registerPayloads);
        modEventBus.addListener(CapsuleFeature::registerPayloads);
        modEventBus.addListener(PotionFeature::registerPayloads);
        modEventBus.addListener(AutomationFeature::registerPayloads);
        modEventBus.addListener(QuarryFeature::registerPayloads);
        modEventBus.addListener(AnchorFeature::registerTicketControllers);
        AnchorChunkLoader.registerEvents();
        AutocraftPinnedTracker.registerEvents();
        SpawnControlRegistry.registerEvents();
        modEventBus.addListener(this::registerCapabilities);
        modEventBus.addListener(DevelopmentConfig::onConfigLoading);
        modEventBus.addListener(TerminalConfig::onConfigLoading);
        modEventBus.addListener(this::commonSetup);
        LOGGER.info("Simple Resource Network initialized with all registries!");
    }

    private void registerCapabilities(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(
                net.neoforged.neoforge.capabilities.Capabilities.Item.BLOCK,
                ModBlockEntities.CRAFTER.get(),
                (crafterBe, side) -> net.neoforged.neoforge.transfer.item.VanillaContainerWrapper.of(crafterBe));
        event.registerBlockEntity(
                net.neoforged.neoforge.capabilities.Capabilities.Fluid.BLOCK,
                ModBlockEntities.CRAFTER.get(),
                io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity::getFluidReturnHandler);
        io.github.c_like_900.simpleresourcenetwork.compat.MekanismChemicalBridge.registerBlockCapability(
                event,
                ModBlockEntities.CRAFTER.get(),
                io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity::getChemicalReturnHandler);
        event.registerBlockEntity(
                net.neoforged.neoforge.capabilities.Capabilities.Item.BLOCK,
                ModBlockEntities.INTERFACE.get(),
                (interfaceBe, side) ->
                        net.neoforged.neoforge.transfer.item.VanillaContainerWrapper.of(
                                interfaceBe.getBufferInventory()));
        event.registerBlockEntity(
                net.neoforged.neoforge.capabilities.Capabilities.Fluid.BLOCK,
                ModBlockEntities.INTERFACE.get(),
                io.github.c_like_900.simpleresourcenetwork.blockentity.InterfaceBlockEntity::getFluidHandler);
        event.registerBlockEntity(
                net.neoforged.neoforge.capabilities.Capabilities.Energy.BLOCK,
                ModBlockEntities.INTERFACE.get(),
                io.github.c_like_900.simpleresourcenetwork.blockentity.InterfaceBlockEntity::getEnergyHandler);
        io.github.c_like_900.simpleresourcenetwork.compat.MekanismChemicalBridge.registerBlockCapability(
                event,
                ModBlockEntities.INTERFACE.get(),
                io.github.c_like_900.simpleresourcenetwork.blockentity.InterfaceBlockEntity::getChemicalHandler);
        event.registerBlockEntity(
                net.neoforged.neoforge.capabilities.Capabilities.Item.BLOCK,
                ModBlockEntities.STORAGE_DRAWER.get(),
                (drawerBe, side) -> drawerBe.getItemHandler());
        event.registerBlockEntity(
                net.neoforged.neoforge.capabilities.Capabilities.Energy.BLOCK,
                ModBlockEntities.CONTROLLER.get(),
                (controllerBe, side) -> controllerBe.getEnergyStorage());
        GeneratorFeature.registerCapabilities(event);
        AntimatterFeature.registerCapabilities(event);
        CreativeEnergyFeature.registerCapabilities(event);
        BulkStorageFeature.registerCapabilities(event);
        EntangledFeature.registerCapabilities(event);
        GatewayFeature.registerCapabilities(event);
        FluidFeature.registerCapabilities(event);
        GasFeature.registerCapabilities(event);
        EnergyCellFeature.registerCapabilities(event);
        DeconstructorFeature.registerCapabilities(event);
        event.registerBlockEntity(
                net.neoforged.neoforge.capabilities.Capabilities.Fluid.BLOCK,
                PotionFeature.BLOCK_ENTITY.get(),
                (diffuserBe, side) -> diffuserBe.getFluidReceiver());
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        LOGGER.info("Simple Resource Network common setup complete!");
    }
}
