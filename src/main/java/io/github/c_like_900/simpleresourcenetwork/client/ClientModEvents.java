package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.anchor.client.AnchorClient;
import io.github.c_like_900.simpleresourcenetwork.antimatter.client.AntimatterClient;
import io.github.c_like_900.simpleresourcenetwork.autocraft.client.AutocraftHudOverlay;
import io.github.c_like_900.simpleresourcenetwork.automation.client.AutomationClient;
import io.github.c_like_900.simpleresourcenetwork.capsule.client.CapsuleClient;
import io.github.c_like_900.simpleresourcenetwork.deconstructor.client.DeconstructorClient;
import io.github.c_like_900.simpleresourcenetwork.energycell.client.EnergyCellClient;
import io.github.c_like_900.simpleresourcenetwork.entangled.client.EntangledClient;
import io.github.c_like_900.simpleresourcenetwork.essence.client.EssenceClient;
import io.github.c_like_900.simpleresourcenetwork.experience.client.XpObeliskClient;
import io.github.c_like_900.simpleresourcenetwork.fluid.client.FluidClient;
import io.github.c_like_900.simpleresourcenetwork.gas.client.GasClient;
import io.github.c_like_900.simpleresourcenetwork.generator.client.GeneratorClient;
import io.github.c_like_900.simpleresourcenetwork.init.ModMenuTypes;
import io.github.c_like_900.simpleresourcenetwork.pipe.client.PipeClient;
import io.github.c_like_900.simpleresourcenetwork.potion.client.PotionClient;
import io.github.c_like_900.simpleresourcenetwork.quarry.client.QuarryClient;
import io.github.c_like_900.simpleresourcenetwork.redstone.client.RedstoneClient;
import io.github.c_like_900.simpleresourcenetwork.relay.RelayFeature;
import io.github.c_like_900.simpleresourcenetwork.relay.RelayScreen;
import io.github.c_like_900.simpleresourcenetwork.schematic.client.SchematicClient;
import io.github.c_like_900.simpleresourcenetwork.spawncontrol.client.SpawnControlClient;
import io.github.c_like_900.simpleresourcenetwork.storage.client.StorageClient;
import io.github.c_like_900.simpleresourcenetwork.telemetry.TelemetryClientBridge;
import io.github.c_like_900.simpleresourcenetwork.telemetry.client.NetworkTelemetryScreen;
import io.github.c_like_900.simpleresourcenetwork.terminal.client.TerminalClient;
import io.github.c_like_900.simpleresourcenetwork.topology.client.TopologyClient;

import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/** Client event handler for registering menu screens. */
public class ClientModEvents {
    public static void registerScreens(RegisterMenuScreensEvent event) {
        io.github.c_like_900.simpleresourcenetwork.filter.FilterClientFeature.registerScreens(event);
        io.github.c_like_900.simpleresourcenetwork.monitor.MonitorClient.registerScreens(event);
        GeneratorClient.registerScreens(event);
        AntimatterClient.registerScreens(event);
        StorageClient.registerScreens(event);
        FluidClient.registerScreens(event);
        GasClient.registerScreens(event);
        EnergyCellClient.registerScreens(event);
        XpObeliskClient.registerScreens(event);
        EssenceClient.registerScreens(event);
        TerminalClient.registerScreens(event);
        EntangledClient.registerScreens(event);
        AnchorClient.registerScreens(event);
        PipeClient.registerScreens(event);
        SchematicClient.registerScreens(event);
        RedstoneClient.registerScreens(event);
        DeconstructorClient.registerScreens(event);
        SpawnControlClient.registerScreens(event);
        PotionClient.registerScreens(event);
        AutomationClient.registerScreens(event);
        QuarryClient.registerScreens(event);
        CapsuleClient.register();
        TopologyClient.register();
        TelemetryClientBridge.install(NetworkTelemetryScreen::receiveSnapshot);
        AutocraftHudOverlay.register();
        event.register(RelayFeature.MENU.get(), RelayScreen::new);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(NetworkBlockPickClient::onPickBlock);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(PipeClient::onInteractionKey);
        event.register(ModMenuTypes.GRID_MENU.get(), GridScreen::new);
        event.register(ModMenuTypes.CONTROLLER_MENU.get(), ControllerScreen::new);
        event.register(ModMenuTypes.STORAGE_BUS_MENU.get(), StorageBusScreen::new);
        event.register(ModMenuTypes.IMPORT_BUS_MENU.get(), ImportBusScreen::new);
        event.register(ModMenuTypes.EXPORT_BUS_MENU.get(), ExportBusScreen::new);
        event.register(ModMenuTypes.PATTERN_TERMINAL_MENU.get(), PatternTerminalScreen::new);
        event.register(ModMenuTypes.CRAFTER_MENU.get(), CrafterScreen::new);
        event.register(ModMenuTypes.AUTOCRAFT_TERMINAL_MENU.get(), AutocraftTerminalScreen::new);
        event.register(ModMenuTypes.INTERFACE_MENU.get(), InterfaceScreen::new);
        event.register(ModMenuTypes.PATTERN_STORAGE_MENU.get(), PatternStorageScreen::new);

        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(NetworkLinkerRenderer::onSubmitCustomGeometry);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(NetworkLinkerRenderer::onClientTick);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(TransceiverHudOverlay::onRenderGuiPost);
    }

    public static void registerRenderers(
            net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers event) {
        io.github.c_like_900.simpleresourcenetwork.monitor.MonitorClient.registerRenderers(event);
        GeneratorClient.registerRenderers(event);
        FluidClient.registerRenderers(event);
        GasClient.registerRenderers(event);
        XpObeliskClient.registerRenderers(event);
        PipeClient.registerRenderers(event);
        event.registerBlockEntityRenderer(
                io.github.c_like_900.simpleresourcenetwork.init.ModBlockEntities.STORAGE_DRAWER.get(),
                StorageDrawerRenderer::new);
    }
}
