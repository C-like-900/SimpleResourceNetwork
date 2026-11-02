package io.github.c_like_900.simpleresourcenetwork.filter;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.menu.FilterManagerMenu;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;

public final class FilterFeature {
    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, SimpleResourceNetwork.MODID);
    public static final DeferredHolder<MenuType<?>, MenuType<FilterManagerMenu>> FILTER_MANAGER =
            MENUS.register("filter_manager", () -> IMenuTypeExtension.create(FilterManagerMenu::new));

    private FilterFeature() {}

    public static void register(IEventBus bus) {
        MENUS.register(bus);
    }

    private static FilterPackets.Snapshot snapshot(int menuId, ControllerBlockEntity controller) {
        String key =
                controller == null || controller.getLevel() == null
                        ? ""
                        : controller.getLevel().dimension().identifier()
                                + "/"
                                + controller.getBlockPos().toShortString();
        return new FilterPackets.Snapshot(
                menuId,
                key,
                controller == null ? 0 : controller.getFilterRevision(),
                controller == null ? List.of() : controller.getTerminalFilters(),
                "");
    }

    public static void writeOpeningData(RegistryFriendlyByteBuf buffer, ControllerBlockEntity controller) {
        FilterOpeningData.write(buffer, snapshot(0, controller));
    }

    public static void readOpeningData(RegistryFriendlyByteBuf buffer, TerminalFilterState state) {
        FilterOpeningData.read(buffer, state);
    }

    /** Called after openMenu assigns the container: large rule sets bypass the 32 KiB opening-data limit. */
    public static void syncOpenedMenu(
            ServerPlayer player, java.util.OptionalInt openedMenu, ControllerBlockEntity controller) {
        if (openedMenu.isPresent()
                && player.containerMenu.containerId == openedMenu.getAsInt()
                && player.containerMenu instanceof FilteredMenu menu) {
            sync(player, player.containerMenu, menu, controller);
        }
    }

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("6");
        registrar.playToClient(
                FilterPackets.Snapshot.TYPE,
                FilterPackets.Snapshot.STREAM_CODEC,
                (packet, context) ->
                        context.enqueueWork(
                                () -> {
                                    if (context.player().containerMenu.containerId == packet.containerId()
                                            && context.player().containerMenu instanceof FilteredMenu menu) {
                                        menu.terminalFilterState()
                                                .update(
                                                        packet.controllerKey(),
                                                        packet.revision(),
                                                        packet.filters(),
                                                        packet.message());
                                    }
                                }));
        registrar.playToServer(
                FilterPackets.Edit.TYPE,
                FilterPackets.Edit.STREAM_CODEC,
                (packet, context) ->
                        context.enqueueWork(
                                () -> {
                                    if (context.player() instanceof ServerPlayer player
                                            && player.containerMenu instanceof FilterManagerMenu menu
                                            && menu.containerId == packet.containerId()
                                            && menu.stillValid(player)) {
                                        menu.handleEdit(player, packet);
                                    }
                                }));
    }

    public static void sync(
            ServerPlayer player, AbstractContainerMenu container, FilteredMenu menu, ControllerBlockEntity controller) {
        if (player.containerMenu != container) {
            return;
        } // The constructor runs before the client opens its menu.
        String key =
                controller == null || controller.getLevel() == null
                        ? ""
                        : controller.getLevel().dimension().identifier()
                                + "/"
                                + controller.getBlockPos().toShortString();
        int revision = controller == null ? 0 : controller.getFilterRevision();
        TerminalFilterState state = menu.terminalFilterState();
        List<TerminalFilter> filters = controller == null ? List.of() : controller.getTerminalFilters();
        if (revision == state.revision() && key.equals(state.controllerKey()) && filters.equals(state.filters())) {
            return;
        }
        state.update(key, revision, filters, "");
        PacketDistributor.sendToPlayer(
                player, new FilterPackets.Snapshot(container.containerId, key, revision, filters, ""));
    }
}
