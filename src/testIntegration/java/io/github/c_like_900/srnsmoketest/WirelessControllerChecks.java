package io.github.c_like_900.srnsmoketest;

import com.mojang.authlib.GameProfile;

import io.github.c_like_900.simpleresourcenetwork.filter.FilterFeature;
import io.github.c_like_900.simpleresourcenetwork.filter.FilterPackets;
import io.github.c_like_900.simpleresourcenetwork.filter.TerminalFilter;
import io.github.c_like_900.simpleresourcenetwork.filter.TerminalFilterState;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents;
import io.github.c_like_900.simpleresourcenetwork.item.NetworkLinkData;
import io.github.c_like_900.simpleresourcenetwork.item.WirelessTerminalItem;
import io.github.c_like_900.simpleresourcenetwork.menu.ControllerMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.FilterManagerMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.GridMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.WirelessTerminalSession;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentConfig;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalData;
import io.github.c_like_900.simpleresourcenetwork.terminal.menu.TerminalSettingsMenu;
import io.github.c_like_900.simpleresourcenetwork.terminal.menu.TerminalSnapshotPayload;
import io.netty.buffer.Unpooled;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ServerboundContainerButtonClickPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayer;

import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.function.Consumer;

/** Real server menu creation, opening codecs and progression authority; no protocol clients or GUI are launched. */
final class WirelessControllerChecks {
    private final ServerLevel level;
    private int fixtures;
    private int checks;

    private WirelessControllerChecks(ServerLevel level) {
        this.level = level;
    }

    static int run(ServerLevel level) {
        var suite = new WirelessControllerChecks(level);
        suite.remoteProgressionAndReturnTabs();
        suite.remoteFilters();
        suite.sessionSecurity();
        suite.dimensionAccess();
        return suite.checks;
    }

    private void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("Wireless controller: " + message);
        }
    }

    private TerminalCheckFixture fixture() {
        return new TerminalCheckFixture(
                level, new BlockPos(14_000 + fixtures++ * 32, 130, 14_000), "WirelessControllerStock");
    }

    private MenuPlayer player(TerminalCheckFixture fixture) {
        var player = new MenuPlayer(level);
        player.setGameMode(GameType.SURVIVAL);
        player.setPos(fixture.pos.getX() + 20.5, fixture.pos.getY(), fixture.pos.getZ() + .5);
        player.setItemInHand(InteractionHand.MAIN_HAND, fixture.terminal(TerminalData.FRESH));
        return player;
    }

    private ControllerMenu open(TerminalCheckFixture fixture, MenuPlayer player) {
        var item = (WirelessTerminalItem) player.getMainHandItem().getItem();
        item.openMode(
                player, player.getMainHandItem(), fixture.level, fixture.pos, WirelessTerminalSession.CONTROLLER_MODE);
        if (!(player.containerMenu instanceof ControllerMenu menu)) {
            throw new AssertionError("Expected remote controller menu");
        }
        menu.broadcastChanges();
        return menu;
    }

    private static int tab(int mode) {
        return ControllerMenu.WIRELESS_MODE_BUTTON_BASE + mode;
    }

    private void remoteProgressionAndReturnTabs() {
        var fixture = fixture();
        var player = player(fixture);
        var terminal = player.getMainHandItem();
        var item = (WirelessTerminalItem) terminal.getItem();
        item.openMode(player, terminal, level, fixture.pos, 0);
        var resources = (GridMenu) player.containerMenu;
        resources.setCarried(new ItemStack(Items.DIAMOND, 3));
        player.click(resources.containerId, 105);
        check(
                player.containerMenu instanceof ControllerMenu,
                "new controller tab opens from resources for a fresh wireless controller");
        var menu = (ControllerMenu) player.containerMenu;
        menu.broadcastChanges();
        check(
                menu.isWireless()
                        && menu.getBlockEntity() == fixture.controller
                        && menu.stillValid(player)
                        && !new ControllerMenu(91, player.getInventory(), fixture.controller).stillValid(player),
                "remote mode uses the actual bound controller while ordinary physical access still requires proximity");
        check(
                menu.getSnapshot() != null
                        && menu.getSnapshot().attributes().size() == DevelopmentAttribute.COUNT
                        && player.openingData.equals(TerminalData.FRESH)
                        && player.openingBytes < 1024,
                "real controller progression snapshot and compact terminal capabilities arrive through server opening"
                        + " data");
        check(
                player.getInventory().countItem(Items.DIAMOND) == 3 && menu.getCarried().isEmpty(),
                "switching to the slotless controller returns exactly the real resource cursor to the owner");
        var attribute = DevelopmentAttribute.ENERGY_EFFICIENCY;
        fixture.stock(DevelopmentConfig.cost(attribute, 1));
        int total = fixture.storage.getTotalStored();
        player.click(menu.containerId + 1, attribute.ordinal());
        check(
                fixture.controller.getDevelopmentLevel(attribute) == 0 && fixture.storage.getTotalStored() == total,
                "the actual vanilla handler rejects a forged remote controller container id before payment");
        player.click(menu.containerId, attribute.ordinal());
        check(
                fixture.controller.getDevelopmentLevel(attribute) == 1
                        && fixture.storage.getTotalStored() == 0
                        && TerminalData.get(terminal).equals(TerminalData.FRESH),
                "remote survival purchase spends actual network resources and upgrades the controller rather than the"
                        + " item");
        player.click(menu.containerId, attribute.ordinal());
        check(
                fixture.controller.getDevelopmentLevel(attribute) == 1 && fixture.storage.getTotalStored() == 0,
                "replaying the remote purchase cannot add a level or pay twice");
        check(
                !menu.clickMenuButton(player, tab(1)) && player.containerMenu == menu,
                "return tabs retain terminal feature locks instead of authorizing an unpurchased pattern mode");
        player.click(menu.containerId, tab(3));
        check(
                player.containerMenu instanceof TerminalSettingsMenu
                        && !((TerminalSettingsMenu) player.containerMenu).isQuantumPage(),
                "controller return tabs use their separate action range and preserve development mode3");
        check(
                !menu.clickMenuButton(player, attribute.ordinal() + ControllerMenu.UPGRADE_STRIDE),
                "the old remote controller menu loses authority after changing tabs");
        var settings = (TerminalSettingsMenu) player.containerMenu;
        check(
                settings.clickMenuButton(player, 105) && player.containerMenu instanceof ControllerMenu,
                "terminal development can return to the actual bound controller with mode5");
        menu = (ControllerMenu) player.containerMenu;
        check(
                menu.clickMenuButton(player, tab(4)) && ((TerminalSettingsMenu) player.containerMenu).isQuantumPage(),
                "controller return tabs preserve quantum mode4");
        ((TerminalSettingsMenu) player.containerMenu).clickMenuButton(player, 105);
        menu = (ControllerMenu) player.containerMenu;
        check(
                menu.clickMenuButton(player, tab(0)) && player.containerMenu instanceof GridMenu,
                "controller can return to the resource grid without closing the wireless workflow");
        check(!((GridMenu) player.containerMenu).clickMenuButton(player, 106), "unknown mode106 remains rejected");
        player.containerMenu = player.inventoryMenu;
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.OFF_HAND, terminal);
        item.openMode(player, terminal, level, fixture.pos, WirelessTerminalSession.CONTROLLER_MODE);
        check(
                player.containerMenu instanceof ControllerMenu offhand && offhand.stillValid(player),
                "controller mode captures and authorizes a terminal held in the offhand");
        var offhand = (ControllerMenu) player.containerMenu;
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.MAIN_HAND, terminal);
        check(!offhand.stillValid(player), "moving an offhand terminal into the other hand invalidates its session");
        player.containerMenu = player.inventoryMenu;
    }

    private void remoteFilters() {
        var fixture = fixture();
        var player = player(fixture);
        var controllerMenu = open(fixture, player);
        check(
                controllerMenu.clickMenuButton(player, ControllerMenu.FILTERS_BUTTON)
                        && player.containerMenu instanceof FilterManagerMenu,
                "actual controller filter manager also opens remotely through the same captured session");
        var filters = (FilterManagerMenu) player.containerMenu;
        var filter =
                new TerminalFilter(UUID.randomUUID().toString(), "Remote iron", "minecraft:iron_ingot", 0, List.of());
        filters.handleEdit(
                player,
                new FilterPackets.Edit(
                        filters.containerId,
                        fixture.controller.getFilterRevision(),
                        FilterPackets.Edit.UPSERT,
                        filter.id(),
                        filter,
                        0));
        check(
                filters.isWireless()
                        && filters.stillValid(player)
                        && fixture.controller.getTerminalFilters().size() == 1,
                "remote filter edits update the actual bound controller categories");
        ItemStack original = player.getMainHandItem();
        player.setItemInHand(InteractionHand.MAIN_HAND, original.copy());
        int revision = fixture.controller.getFilterRevision();
        filters.handleEdit(
                player,
                new FilterPackets.Edit(filters.containerId, revision, FilterPackets.Edit.DELETE, filter.id(), null, 0));
        check(
                !filters.stillValid(player) && fixture.controller.getFilterRevision() == revision,
                "NBT-identical replacement immediately revokes a remote filter editor");
        player.setItemInHand(InteractionHand.MAIN_HAND, original);
        check(
                filters.clickMenuButton(player, 105) && player.containerMenu instanceof ControllerMenu,
                "remote filter manager can return to the controller tab");
        player.containerMenu = player.inventoryMenu;
    }

    private void sessionSecurity() {
        var fixture = fixture();
        var player = player(fixture);
        var menu = open(fixture, player);
        var terminal = player.getMainHandItem();
        var attribute = DevelopmentAttribute.ENERGY_EFFICIENCY;
        fixture.stock(DevelopmentConfig.cost(attribute, 1));
        var stranger = new MenuPlayer(level);
        stranger.setPos(player.getX(), player.getY(), player.getZ());
        stranger.setItemInHand(InteractionHand.MAIN_HAND, terminal.copy());
        stranger.containerMenu = menu;
        check(
                !menu.stillValid(stranger) && !menu.clickMenuButton(stranger, attribute.ordinal()),
                "another server player cannot borrow a remote controller menu even with copied terminal NBT");
        player.setItemInHand(InteractionHand.MAIN_HAND, terminal.copy());
        check(
                !menu.stillValid(player) && !menu.clickMenuButton(player, attribute.ordinal()),
                "replacing the captured held item invalidates remote progression authority");
        player.setItemInHand(InteractionHand.MAIN_HAND, terminal);
        player.getInventory().setItem(9, terminal);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        check(!menu.stillValid(player), "moving the terminal away from its original hand revokes the controller mode");
        player.getInventory().setItem(9, ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.MAIN_HAND, terminal);
        var originalLink = terminal.get(ModDataComponents.NETWORK_LINK.get());
        terminal.set(
                ModDataComponents.NETWORK_LINK.get(),
                new NetworkLinkData(fixture.pos.east(), level.dimension().identifier().toString()));
        check(!menu.stillValid(player), "rebinding the held item invalidates the remote controller's captured link");
        terminal.set(ModDataComponents.NETWORK_LINK.get(), originalLink);
        player.setPos(
                fixture.pos.getX() + fixture.controller.getWirelessTerminalRange() + 2.5,
                fixture.pos.getY(),
                fixture.pos.getZ() + .5);
        check(
                !menu.stillValid(player) && !menu.clickMenuButton(player, attribute.ordinal()),
                "moving beyond current wireless range rejects pending progression actions");
        player.setPos(fixture.pos.getX() + 20.5, fixture.pos.getY(), fixture.pos.getZ() + .5);
        player.setGameMode(GameType.SPECTATOR);
        check(!menu.stillValid(player), "spectator mode revokes remote controller access");
        player.setGameMode(GameType.SURVIVAL);
        player.setHealth(0);
        check(
                !menu.stillValid(player) && !menu.clickMenuButton(player, attribute.ordinal()),
                "dead players cannot spend resources through a retained remote controller menu");
        player.setHealth(player.getMaxHealth());
        fixture.controller.getNetwork().setActive(false);
        check(!menu.stillValid(player), "an inactive bound network revokes remote controller access");
        fixture.controller.getNetwork().setActive(true);
        var other = fixture();
        var session = WirelessTerminalSession.capture(player, level, fixture.pos, terminal);
        var forged = new ControllerMenu(93, player.getInventory(), other.controller, session);
        player.containerMenu = forged;
        check(
                !forged.stillValid(player) && !forged.clickMenuButton(player, attribute.ordinal()),
                "a valid session for one network cannot authorize another controller at any coordinates");
        check(
                fixture.controller.getDevelopmentLevel(attribute) == 0
                        && fixture.storage.getTotalStored()
                                == DevelopmentConfig.cost(attribute, 1).stream().mapToInt(ItemStack::getCount).sum(),
                "all rejected remote mutations preserve the original controller level and every payment item");
        player.containerMenu = player.inventoryMenu;
        check(
                !menu.clickMenuButton(player, attribute.ordinal()),
                "menu closure rejects retained remote actions as on disconnect");
        player.containerMenu = menu;
        level.setBlock(fixture.pos, Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(fixture.pos, ModBlocks.CONTROLLER.get().defaultBlockState(), 3);
        check(
                !menu.stillValid(player) && !menu.clickMenuButton(player, attribute.ordinal()),
                "a replacement controller at identical bound coordinates cannot inherit the old menu's authority");
        player.containerMenu = player.inventoryMenu;
        stranger.containerMenu = stranger.inventoryMenu;
    }

    private void dimensionAccess() {
        var fixture = fixture();
        ServerLevel nether = level.getServer().getLevel(Level.NETHER);
        if (nether == null) {
            throw new AssertionError("Expected dedicated-server Nether fixture");
        }
        var player = new MenuPlayer(nether);
        player.setItemInHand(InteractionHand.MAIN_HAND, fixture.terminal(TerminalData.FRESH));
        var item = (WirelessTerminalItem) player.getMainHandItem().getItem();
        item.openMode(player, player.getMainHandItem(), level, fixture.pos, WirelessTerminalSession.CONTROLLER_MODE);
        check(
                player.containerMenu == player.inventoryMenu,
                "cross-dimensional controller access requires the network's actual dimensional transceiver");
        level.setBlock(fixture.pos.west(), ModBlocks.DIMENSIONAL_TRANSCEIVER.get().defaultBlockState(), 3);
        NetworkGraph.rebuildNetwork(level, fixture.pos, fixture.controller.getNetwork());
        fixture.controller.getNetwork().setActive(true);
        item.openMode(player, player.getMainHandItem(), level, fixture.pos, WirelessTerminalSession.CONTROLLER_MODE);
        check(
                player.containerMenu instanceof ControllerMenu menu
                        && menu.stillValid(player)
                        && menu.getBlockEntity() == fixture.controller,
                "a real dimensional transceiver authorizes the original controller GUI from another dimension");
        var attribute = DevelopmentAttribute.ENERGY_EFFICIENCY;
        fixture.stock(DevelopmentConfig.cost(attribute, 1));
        ((ControllerMenu) player.containerMenu).clickMenuButton(player, attribute.ordinal());
        check(
                fixture.controller.getDevelopmentLevel(attribute) == 1 && fixture.storage.getTotalStored() == 0,
                "cross-dimensional progression still pays the bound network's actual upgrade resources");
        player.containerMenu = player.inventoryMenu;
    }

    /** Applies vanilla close/create ordering and parses real opening bytes while replacing only the socket. */
    private static final class MenuPlayer extends FakePlayer {
        private final ServerGamePacketListenerImpl vanillaHandler;
        private int nextId = 300;
        private TerminalData openingData;
        private int openingBytes;

        MenuPlayer(ServerLevel level) {
            super(level, new GameProfile(UUID.randomUUID(), "RemoteControllerUser"));
            var socketless = connection;
            vanillaHandler =
                    new ServerGamePacketListenerImpl(
                            level.getServer(),
                            connection.getConnection(),
                            this,
                            CommonListenerCookie.createInitial(getGameProfile(), false));
            // The real handler installs itself during construction. Keep FakePlayer's inert outbound transport.
            connection = socketless;
        }

        void click(int containerId, int button) {
            var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), level().registryAccess());
            try {
                ServerboundContainerButtonClickPacket.STREAM_CODEC.encode(
                        buffer, new ServerboundContainerButtonClickPacket(containerId, button));
                var decoded = ServerboundContainerButtonClickPacket.STREAM_CODEC.decode(buffer);
                if (buffer.isReadable()) {
                    throw new AssertionError("Trailing vanilla menu button bytes");
                }
                vanillaHandler.handleContainerButtonClick(decoded);
            } finally {
                buffer.release();
            }
        }

        @Override
        public boolean hasDisconnected() {
            return false;
        }

        @Override
        public OptionalInt openMenu(MenuProvider provider, Consumer<RegistryFriendlyByteBuf> writer) {
            if (containerMenu != inventoryMenu) {
                containerMenu.removed(this);
            }
            containerMenu = provider.createMenu(++nextId, getInventory(), this);
            var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), level().registryAccess());
            try {
                writer.accept(buffer);
                openingBytes = buffer.writerIndex();
                if (containerMenu instanceof TerminalSettingsMenu) {
                    buffer.readBoolean();
                    buffer.readBoolean();
                    openingData = TerminalSnapshotPayload.read(buffer).data();
                } else {
                    buffer.readBlockPos();
                    if (containerMenu instanceof FilterManagerMenu) {
                        FilterFeature.readOpeningData(buffer, new TerminalFilterState());
                    }
                    if (!buffer.readBoolean()) {
                        throw new AssertionError("Missing wireless opening flag");
                    }
                    if (containerMenu instanceof GridMenu) {
                        FilterFeature.readOpeningData(buffer, new TerminalFilterState());
                    }
                    openingData = TerminalData.STREAM_CODEC.decode(buffer);
                }
                if (buffer.isReadable()) {
                    throw new AssertionError("Trailing wireless controller opening bytes");
                }
            } finally {
                buffer.release();
            }
            return OptionalInt.of(nextId);
        }
    }
}
