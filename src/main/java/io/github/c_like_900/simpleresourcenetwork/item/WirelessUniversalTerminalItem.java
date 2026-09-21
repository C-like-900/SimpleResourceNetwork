package io.github.c_like_900.simpleresourcenetwork.item;

import io.github.c_like_900.simpleresourcenetwork.blockentity.AutocraftTerminalBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.PatternTerminalBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents;
import io.github.c_like_900.simpleresourcenetwork.menu.AutocraftTerminalMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.CraftingGridMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.GridMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.PatternTerminalMenu;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

/**
 * Wireless Universal Terminal: Master handheld device combining Storage Grid, Crafting Grid,
 * Pattern Encoding Terminal, and Autocraft Monitoring with seamless tab switching.
 */
public class WirelessUniversalTerminalItem extends WirelessTerminalItem {

    public WirelessUniversalTerminalItem(Properties properties) {
        super(properties);
    }

    @Override
    public int getBaseRange() {
        return Integer.MAX_VALUE;
    }

    @Override
    public boolean canCrossDimensions() {
        return true;
    }

    @Override
    protected void openMenuForTerminal(ServerPlayer player, ItemStack stack, BlockPos controllerPos, boolean isUniversal) {
        int mode = stack.getOrDefault(ModDataComponents.TERMINAL_MODE.get(), 0);
        openMode(player, stack, controllerPos, mode);
    }

    public static void openMode(ServerPlayer player, ItemStack stack, BlockPos controllerPos, int mode) {
        NetworkLinkData link = stack.get(ModDataComponents.NETWORK_LINK.get());
        ServerLevel targetLevel = (ServerLevel) player.level();
        if (link != null && link.dimension() != null) {
            Identifier dimId = Identifier.tryParse(link.dimension());
            if (dimId != null) {
                ResourceKey<Level> targetDim = ResourceKey.create(Registries.DIMENSION, dimId);
                MinecraftServer server = player.level().getServer();
                if (server != null) {
                    ServerLevel sl = server.getLevel(targetDim);
                    if (sl != null) targetLevel = sl;
                }
            }
        }

        if (targetLevel.getBlockEntity(controllerPos) instanceof ControllerBlockEntity controller) {
            ResourceNetwork network = controller.getNetwork();
            if (network == null || !network.isActive()) {
                player.sendOverlayMessage(Component.literal("§cВ сети нет энергии или контроллер отключен!"));
                return;
            }

            switch (mode) {
                case 1 -> { // Crafting Grid
                    player.openMenu(new MenuProvider() {
                        @Override
                        public Component getDisplayName() {
                            return Component.translatable("gui.simple_resource_network.crafting_grid");
                        }

                        @Override
                        public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
                            CraftingGridMenu menu = new CraftingGridMenu(containerId, inventory, null, controllerPos, true, true);
                            menu.restoreCraftingMatrix(stack);
                            return menu;
                        }
                    }, buf -> {
                        buf.writeBlockPos(controllerPos);
                        buf.writeBoolean(true); // isWireless
                        buf.writeBoolean(true); // isUniversal
                    });
                }
                case 2 -> { // Pattern Terminal
                    PatternTerminalBlockEntity pt = network.getFirstPatternTerminal();
                    if (pt != null) {
                        player.openMenu(new MenuProvider() {
                            @Override
                            public Component getDisplayName() {
                                return Component.translatable("gui.simple_resource_network.pattern_terminal");
                            }

                            @Override
                            public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
                                return new PatternTerminalMenu(containerId, inventory, pt, true, true);
                            }
                        }, buf -> {
                            buf.writeBlockPos(pt.getBlockPos());
                            buf.writeBoolean(true); // isWireless
                            buf.writeBoolean(true); // isUniversal
                        });
                    } else {
                        player.sendOverlayMessage(Component.literal("§cВ сети не найден Стол кодирования шаблонов!"));
                        openMode(player, stack, controllerPos, 0); // fallback to storage grid
                    }
                }
                case 3 -> { // Autocraft Monitor
                    AutocraftTerminalBlockEntity at = network.getFirstAutocraftTerminal();
                    if (at != null) {
                        player.openMenu(new MenuProvider() {
                            @Override
                            public Component getDisplayName() {
                                return Component.translatable("gui.simple_resource_network.autocraft_terminal");
                            }

                            @Override
                            public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
                                return new AutocraftTerminalMenu(containerId, inventory, at, true, true);
                            }
                        }, buf -> {
                            buf.writeBlockPos(at.getBlockPos());
                            buf.writeBoolean(true); // isWireless
                            buf.writeBoolean(true); // isUniversal
                        });
                    } else {
                        player.sendOverlayMessage(Component.literal("§cВ сети не найден Терминал автокрафта!"));
                        openMode(player, stack, controllerPos, 0); // fallback to storage grid
                    }
                }
                default -> { // 0: Storage Grid
                    player.openMenu(new MenuProvider() {
                        @Override
                        public Component getDisplayName() {
                            return Component.translatable("gui.simple_resource_network.grid");
                        }

                        @Override
                        public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
                            return new GridMenu(containerId, inventory, controllerPos, true, true);
                        }
                    }, buf -> {
                        buf.writeBlockPos(controllerPos);
                        buf.writeBoolean(true); // isWireless
                        buf.writeBoolean(true); // isUniversal
                    });
                }
            }
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltipAdder, TooltipFlag flag) {
        super.appendHoverText(stack, context, display, tooltipAdder, flag);
        int mode = stack.getOrDefault(ModDataComponents.TERMINAL_MODE.get(), 0);
        String modeName = switch (mode) {
            case 1 -> "⚒ Верстак";
            case 2 -> "⚙ Шаблоны";
            case 3 -> "📊 Монитор автокрафта";
            default -> "📦 Склад";
        };
        tooltipAdder.accept(Component.literal("§7• Режим: §e" + modeName));
        tooltipAdder.accept(Component.literal("§8  (Вкладки переключения режимов внутри интерфейса)"));
    }
}
