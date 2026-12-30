package io.github.c_like_900.simpleresourcenetwork.pipe.client;

import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.compat.MekanismChemicalBridge;
import io.github.c_like_900.simpleresourcenetwork.pipe.PipeChannel;
import io.github.c_like_900.simpleresourcenetwork.pipe.PipeChannelConfig;
import io.github.c_like_900.simpleresourcenetwork.pipe.PipeEndpointMenu;
import io.github.c_like_900.simpleresourcenetwork.pipe.PipeEndpointUpdatePayload;
import io.github.c_like_900.simpleresourcenetwork.pipe.PipeEnergyCalculator;
import io.github.c_like_900.simpleresourcenetwork.pipe.PipeFaceMode;
import io.github.c_like_900.simpleresourcenetwork.pipe.PipeType;
import io.github.c_like_900.simpleresourcenetwork.pipe.WrenchItem;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import java.util.ArrayList;
import java.util.List;

/**
 * Configuration screen opened exclusively by the SRN Wrench on a logistic pipe connector face. Shows channel tabs for
 * the Universal Pipe, mode/routing/redstone/priority controls with Controller progression locks, and 9 ghost filter
 * slots for Items, Fluids, and Gases.
 */
public final class PipeEndpointScreen extends AbstractContainerScreen<PipeEndpointMenu> {
    private static final int BG = 0xFF22252C;
    private static final int PANEL = 0xFF161A21;
    private static final int BORDER = 0xFF4A5566;
    private static final int TEXT = 0xFFE6EDF5;
    private static final int MUTED = 0xFF93A3B5;
    private static final int GOLD = 0xFFF2C84B;
    private static final int CYAN = 0xFF42D6F0;

    private static final int TAB_Y = 23;
    private static final int TAB_H = 16;
    private static final int FILTER_X = 14;
    private static final int FILTER_Y = 96;
    private static final int FILTER_STEP = 18;

    private PipeChannel selectedChannel;
    private DarkButton modeButton;
    private DarkButton routingButton;
    private DarkButton redstoneButton;
    private DarkButton prioMinusButton;
    private DarkButton prioPlusButton;
    private DarkButton blacklistButton;
    private DarkButton nbtButton;
    private DarkButton networkFilterButton;
    private DarkButton clearFilterButton;

    public PipeEndpointScreen(PipeEndpointMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, PipeEndpointMenu.WIDTH, PipeEndpointMenu.HEIGHT);
        PipeType type = menu.getPipeType();
        this.selectedChannel = type.primaryChannel();
        if (type.isUniversal()) {
            int mask = menu.getSupportedChannelMask();
            for (PipeChannel ch : type.channels()) {
                if ((mask & ch.bit()) != 0) {
                    this.selectedChannel = ch;
                    break;
                }
            }
        }
    }

    @Override
    protected void init() {
        super.init();
        if (!menu.getPipeType().supports(selectedChannel)) {
            selectedChannel = menu.getPipeType().primaryChannel();
        }
        modeButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("Режим"),
                                        ignored -> sendAction(PipeEndpointUpdatePayload.ACTION_CYCLE_MODE, 0))
                                .bounds(leftPos + 8, topPos + 44, 104, 18)
                                .build());
        routingButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("Маршрут"),
                                        ignored -> sendAction(PipeEndpointUpdatePayload.ACTION_CYCLE_ROUTING, 0))
                                .bounds(leftPos + 116, topPos + 44, 104, 18)
                                .build());
        redstoneButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("Редстоун"),
                                        ignored -> sendAction(PipeEndpointUpdatePayload.ACTION_CYCLE_REDSTONE, 0))
                                .bounds(leftPos + 8, topPos + 66, 104, 18)
                                .build());
        prioMinusButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("−"),
                                        ignored -> sendAction(PipeEndpointUpdatePayload.ACTION_DELTA_PRIORITY, -1))
                                .bounds(leftPos + 116, topPos + 66, 18, 18)
                                .build());
        prioPlusButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("+"),
                                        ignored -> sendAction(PipeEndpointUpdatePayload.ACTION_DELTA_PRIORITY, 1))
                                .bounds(leftPos + 202, topPos + 66, 18, 18)
                                .build());

        clearFilterButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("Сброс"),
                                        ignored -> sendAction(PipeEndpointUpdatePayload.ACTION_CLEAR_FILTER, 0))
                                .bounds(leftPos + 180, topPos + FILTER_Y, 36, 18)
                                .build());
        blacklistButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("Белый"),
                                        ignored -> sendAction(PipeEndpointUpdatePayload.ACTION_TOGGLE_BLACKLIST, 0))
                                .bounds(leftPos + 14, topPos + 119, 64, 18)
                                .build());
        nbtButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("NBT"),
                                        ignored ->
                                                sendAction(PipeEndpointUpdatePayload.ACTION_TOGGLE_MATCH_COMPONENTS, 0))
                                .bounds(leftPos + 81, topPos + 119, 52, 18)
                                .build());
        networkFilterButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("Сеть"),
                                        ignored -> sendAction(PipeEndpointUpdatePayload.ACTION_CYCLE_NETWORK_FILTER, 0))
                                .bounds(leftPos + 136, topPos + 119, 80, 18)
                                .build());

        refreshWidgets();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (!menu.getPipeType().supports(selectedChannel)) {
            selectedChannel = menu.getPipeType().primaryChannel();
        }
        refreshWidgets();
    }

    private void refreshWidgets() {
        if (modeButton == null) {
            return;
        }
        PipeChannelConfig cfg = menu.getChannelConfig(selectedChannel);
        boolean smart = menu.isSmartUnlocked();
        boolean hasFilter = selectedChannel.supportsFilter();
        boolean isItem = selectedChannel == PipeChannel.ITEM;

        modeButton.setMessage(Component.literal(cfg.mode().label()));
        routingButton.setMessage(Component.literal(cfg.routing().label()));
        routingButton.active = cfg.mode().isActiveDriver();
        redstoneButton.setMessage(Component.literal("RS: " + cfg.redstone().label()));
        redstoneButton.active = cfg.mode().isActiveDriver();

        prioMinusButton.active = smart && cfg.priority() > PipeChannelConfig.MIN_PRIORITY;
        prioPlusButton.active = smart && cfg.priority() < PipeChannelConfig.MAX_PRIORITY;

        clearFilterButton.visible = hasFilter;
        blacklistButton.visible = hasFilter;
        blacklistButton.setMessage(Component.literal(cfg.blacklist() ? "Чёрный" : "Белый"));

        nbtButton.visible = isItem;
        nbtButton.setMessage(Component.literal(cfg.matchComponents() ? "NBT:Вкл" : "NBT:Выкл"));

        networkFilterButton.visible = isItem;
        networkFilterButton.active = smart && menu.isSyncedActive();
        String nfLabel = smart ? fit("Сет:" + menu.getNetworkFilterLabel(cfg.networkFilterId()), 74) : "🔒 Сет. фильтр";
        networkFilterButton.setMessage(Component.literal(nfLabel));
    }

    private void sendAction(int action, int arg) {
        ClientPacketDistributor.sendToServer(
                new PipeEndpointUpdatePayload(
                        menu.containerId, selectedChannel.ordinal(), action, arg, ItemStack.EMPTY, ""));
    }

    private void sendFilterSlotClick(int slot) {
        ClientPacketDistributor.sendToServer(
                new PipeEndpointUpdatePayload(
                        menu.containerId,
                        selectedChannel.ordinal(),
                        PipeEndpointUpdatePayload.ACTION_CLICK_FILTER_SLOT,
                        slot,
                        menu.getCarried().copyWithCount(1),
                        ""));
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fillGradient(0, 0, width, height, 0xC0101218, 0xD0101218);
        int x = leftPos;
        int y = topPos;
        graphics.fill(x, y, x + imageWidth, y + imageHeight, BG);
        graphics.outline(x, y, imageWidth, imageHeight, BORDER);
        // Header bar
        graphics.fill(x + 2, y + 2, x + imageWidth - 2, y + 20, PANEL);

        // Channel tab bar (Universal) or channel badge bar (Specialized)
        PipeType type = menu.getPipeType();
        int supportedMask = menu.getSupportedChannelMask();
        if (type.isUniversal()) {
            int tabW = 30;
            for (int i = 0; i < PipeChannel.COUNT; i++) {
                PipeChannel ch = PipeChannel.values()[i];
                int tx = x + 8 + i * (tabW + 1);
                int ty = y + TAB_Y;
                boolean selected = ch == selectedChannel;
                boolean supported = (supportedMask & ch.bit()) != 0;
                PipeFaceMode chMode = menu.getChannelConfig(ch).mode();
                int fillCol = selected ? 0xFF283242 : 0xFF141820;
                int borderCol = selected ? ch.color() : supported ? 0xFF3A4658 : 0xFF262D39;
                graphics.fill(tx, ty, tx + tabW, ty + TAB_H, fillCol);
                graphics.outline(tx, ty, tabW, TAB_H, borderCol);
                // Small corner status dot for channels currently set to EXTRACT (orange) or PULL (cyan)
                if (chMode.isActiveDriver()) {
                    graphics.fill(tx + tabW - 4, ty + 2, tx + tabW - 2, ty + 4, chMode.color());
                }
            }
        } else {
            graphics.fill(x + 8, y + TAB_Y, x + imageWidth - 8, y + TAB_Y + TAB_H, PANEL);
            graphics.outline(x + 8, y + TAB_Y, imageWidth - 16, TAB_H, selectedChannel.color());
            graphics.fill(x + 9, y + TAB_Y + 1, x + 12, y + TAB_Y + TAB_H - 1, selectedChannel.color());
        }

        // Priority display box between - and +
        graphics.fill(x + 135, y + 66, x + 201, y + 84, PANEL);
        graphics.outline(x + 135, y + 66, 66, 18, menu.isSmartUnlocked() ? BORDER : 0xFF343B46);

        // Filter / Info panel
        graphics.fill(x + 8, y + 90, x + imageWidth - 8, y + 144, PANEL);
        graphics.outline(x + 8, y + 90, imageWidth - 16, 54, BORDER);

        if (selectedChannel.supportsFilter()) {
            PipeChannelConfig cfg = menu.getChannelConfig(selectedChannel);
            for (int i = 0; i < PipeChannelConfig.FILTER_SLOTS; i++) {
                int sx = x + FILTER_X + i * FILTER_STEP;
                int sy = y + FILTER_Y;
                boolean hover = mouseX >= sx && mouseX < sx + 18 && mouseY >= sy && mouseY < sy + 18;
                graphics.fill(sx, sy, sx + 18, sy + 18, hover ? 0xFF2B3545 : 0xFF10141B);
                graphics.outline(sx, sy, 18, 18, hover ? selectedChannel.color() : 0xFF3F4C5E);
                if (selectedChannel == PipeChannel.ITEM) {
                    ItemStack ghost = cfg.itemFilterSlot(i);
                    if (!ghost.isEmpty()) {
                        graphics.item(ghost, sx + 1, sy + 1);
                    }
                } else {
                    String resId = cfg.resourceFilterSlot(i);
                    if (!resId.isEmpty()) {
                        drawResourceFilterIcon(graphics, selectedChannel, resId, sx + 1, sy + 1);
                    }
                }
            }
        }

        // Player inventory slots
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int sx = x + PipeEndpointMenu.PLAYER_X + col * 18 - 1;
                int sy = y + PipeEndpointMenu.PLAYER_Y + row * 18 - 1;
                graphics.fill(sx, sy, sx + 18, sy + 18, 0xFF12161D);
                graphics.outline(sx, sy, 18, 18, BORDER);
            }
        }
        for (int col = 0; col < 9; col++) {
            int sx = x + PipeEndpointMenu.PLAYER_X + col * 18 - 1;
            int sy = y + PipeEndpointMenu.HOTBAR_Y - 1;
            graphics.fill(sx, sy, sx + 18, sy + 18, 0xFF12161D);
            graphics.outline(sx, sy, 18, 18, BORDER);
        }
    }

    private void drawResourceFilterIcon(
            GuiGraphicsExtractor graphics, PipeChannel channel, String resId, int x, int y) {
        if (channel == PipeChannel.FLUID) {
            Identifier id = Identifier.tryParse(resId);
            Fluid fluid = id == null ? Fluids.EMPTY : BuiltInRegistries.FLUID.getValue(id);
            if (fluid != null && fluid != Fluids.EMPTY && fluid.getBucket() != Items.AIR) {
                graphics.item(new ItemStack(fluid.getBucket()), x, y);
                return;
            }
            graphics.fill(x + 2, y + 2, x + 14, y + 14, PipeChannel.FLUID.color());
            return;
        }
        // Gas swatch with deterministic tint
        int hash = resId.hashCode();
        int r = 80 + (Math.abs(hash) % 150);
        int g = 140 + (Math.abs(hash >> 8) % 100);
        int b = 120 + (Math.abs(hash >> 16) % 120);
        int color = 0xFF000000 | (r << 16) | (g << 8) | b;
        graphics.fill(x + 2, y + 2, x + 14, y + 14, color);
        graphics.outline(x + 2, y + 2, 12, 12, 0xFFFFFFFF);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        PipeType type = menu.getPipeType();
        String syncBadge = menu.isSyncedActive() ? "Сеть ✓" : "Автономно";
        int syncColor = menu.isSyncedActive() ? CYAN : MUTED;
        int syncW = font.width(syncBadge);
        int maxTitleW = Math.max(80, imageWidth - 16 - syncW - 6);
        String titleStr = fit(type.displayName() + " · " + WrenchItem.directionLabel(menu.getFace()), maxTitleW);
        graphics.text(font, titleStr, 8, 7, TEXT, false);
        graphics.text(font, syncBadge, imageWidth - syncW - 8, 7, syncColor, false);

        int supportedMask = menu.getSupportedChannelMask();
        if (type.isUniversal()) {
            int tabW = 30;
            for (int i = 0; i < PipeChannel.COUNT; i++) {
                PipeChannel ch = PipeChannel.values()[i];
                int tx = 8 + i * (tabW + 1);
                boolean selected = ch == selectedChannel;
                boolean supported = (supportedMask & ch.bit()) != 0;
                int col = selected ? ch.color() : supported ? 0xFFAAB8C8 : 0xFF667282;
                graphics.centeredText(font, Component.literal(ch.shortLabel()), tx + tabW / 2, TAB_Y + 4, col);
            }
        } else {
            boolean supported = (supportedMask & selectedChannel.bit()) != 0;
            graphics.text(font, "Канал: " + selectedChannel.label(), 16, TAB_Y + 4, selectedChannel.color(), false);
            String supText = supported ? "Блок готов" : "Нет блока";
            graphics.text(
                    font,
                    supText,
                    imageWidth - font.width(supText) - 12,
                    TAB_Y + 4,
                    supported ? 0xFF6BE896 : MUTED,
                    false);
        }

        // Priority text
        PipeChannelConfig cfg = menu.getChannelConfig(selectedChannel);
        String prioText =
                menu.isSmartUnlocked()
                        ? ("Пр: " + (cfg.priority() > 0 ? "+" + cfg.priority() : cfg.priority()))
                        : "🔒 Приор.";
        graphics.centeredText(font, Component.literal(prioText), 168, 71, menu.isSmartUnlocked() ? GOLD : MUTED);

        // Info panel for non-filterable channels (Energy, XP, Source, Soul)
        if (!selectedChannel.supportsFilter()) {
            long rate = PipeEnergyCalculator.transferAmount(selectedChannel, menu.getThroughputLevel());
            int interval = PipeEnergyCalculator.intervalTicks(menu.getSpeedLevel());
            graphics.text(
                    font,
                    selectedChannel.label() + " — прямой канал без фильтра",
                    14,
                    97,
                    selectedChannel.color(),
                    false);
            graphics.text(font, "Поток: до " + formatLong(rate) + " раз в " + interval + " т.", 14, 111, TEXT, false);
            String tip =
                    menu.isPullUnlocked()
                            ? "Режимы: Извлечение и Втягивание."
                            : "Откройте «Режим втягивания» в Контроллере.";
            graphics.text(font, fit(tip, 200), 14, 126, MUTED, false);
        } else if (selectedChannel != PipeChannel.ITEM) {
            graphics.text(font, "Клик ведром/баллоном", 84, 124, MUTED, false);
        }

        // Bottom live status strip above inventory
        int interval = PipeEnergyCalculator.intervalTicks(menu.getSpeedLevel());
        long amount = PipeEnergyCalculator.transferAmount(selectedChannel, menu.getThroughputLevel());
        String footer =
                "Шаг: "
                        + interval
                        + "т · Объём: "
                        + formatLong(amount)
                        + (menu.isSyncedActive() ? " · " + menu.getBranchDrainPerTick() + " FE/т" : " · 0 FE/т");
        graphics.text(font, fit(footer, 212), 8, 149, menu.isSyncedActive() ? GOLD : MUTED, false);
    }

    @Override
    protected void extractTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        super.extractTooltip(graphics, mouseX, mouseY);
        int rx = mouseX - leftPos;
        int ry = mouseY - topPos;

        // Channel tabs tooltip (Universal)
        if (menu.getPipeType().isUniversal() && ry >= TAB_Y && ry < TAB_Y + TAB_H) {
            int tabW = 30;
            for (int i = 0; i < PipeChannel.COUNT; i++) {
                int tx = 8 + i * (tabW + 1);
                if (rx >= tx && rx < tx + tabW) {
                    PipeChannel ch = PipeChannel.values()[i];
                    boolean supported = (menu.getSupportedChannelMask() & ch.bit()) != 0;
                    PipeChannelConfig cfg = menu.getChannelConfig(ch);
                    List<Component> lines = new ArrayList<>();
                    lines.add(Component.literal(ch.label()).withColor(ch.color()));
                    lines.add(Component.literal("Режим: " + cfg.mode().label()).withStyle(ChatFormatting.GRAY));
                    lines.add(
                            Component.literal(
                                            supported
                                                    ? "Соседний блок поддерживает этот канал"
                                                    : "Соседний блок не поддерживает этот канал")
                                    .withStyle(supported ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY));
                    showTooltip(graphics, lines, mouseX, mouseY);
                    return;
                }
            }
        }

        // Mode button tooltip (explains locked Pull mode!)
        if (rx >= 8 && rx < 112 && ry >= 44 && ry < 62) {
            List<Component> lines = new ArrayList<>();
            lines.add(Component.literal("Режим торца").withStyle(ChatFormatting.AQUA));
            lines.add(
                    Component.literal("• Пассивный — принимает при чужом Извлечении и отдаёт при Втягивании")
                            .withStyle(ChatFormatting.GRAY));
            lines.add(
                    Component.literal("• Извлечение — выталкивает ресурс из этого блока")
                            .withStyle(ChatFormatting.GOLD));
            lines.add(
                    Component.literal(
                                    menu.isPullUnlocked()
                                            ? "• Втягивание — забирает ресурсы со всех контейнеров ветки"
                                            : "🔒 Втягивание — откройте в древе развития Контроллера и коснитесь"
                                                    + " кабелем")
                            .withStyle(menu.isPullUnlocked() ? ChatFormatting.AQUA : ChatFormatting.YELLOW));
            showTooltip(graphics, lines, mouseX, mouseY);
            return;
        }

        // Priority tooltip
        if (rx >= 116 && rx < 220 && ry >= 66 && ry < 84 && !menu.isSmartUnlocked()) {
            showTooltip(
                    graphics,
                    List.of(
                            Component.literal("Приоритеты (-10..+10)").withStyle(ChatFormatting.GOLD),
                            Component.literal("🔒 Откройте «Умная логистика» в Контроллере и коснитесь Сетевого кабеля")
                                    .withStyle(ChatFormatting.YELLOW)),
                    mouseX,
                    mouseY);
            return;
        }

        // Network filter tooltip
        if (selectedChannel == PipeChannel.ITEM && rx >= 136 && rx < 216 && ry >= 119 && ry < 137) {
            List<Component> lines = new ArrayList<>();
            lines.add(Component.literal("Умный фильтр сети (TerminalFilter)").withStyle(ChatFormatting.AQUA));
            if (!menu.isSmartUnlocked()) {
                lines.add(
                        Component.literal("🔒 Откройте «Умная логистика» в Контроллере и коснитесь Сетевого кабеля")
                                .withStyle(ChatFormatting.YELLOW));
            } else if (menu.getNetworkFilters().isEmpty()) {
                lines.add(Component.literal("Создайте фильтры в Контроллере/Терминале").withStyle(ChatFormatting.GRAY));
            } else {
                lines.add(Component.literal("Нажмите, чтобы переключить фильтр сети").withStyle(ChatFormatting.GRAY));
            }
            showTooltip(graphics, lines, mouseX, mouseY);
            return;
        }

        // Filter slots tooltip
        if (selectedChannel.supportsFilter() && ry >= FILTER_Y && ry < FILTER_Y + 18) {
            for (int i = 0; i < PipeChannelConfig.FILTER_SLOTS; i++) {
                int sx = FILTER_X + i * FILTER_STEP;
                if (rx >= sx && rx < sx + 18) {
                    PipeChannelConfig cfg = menu.getChannelConfig(selectedChannel);
                    List<Component> lines = new ArrayList<>();
                    if (selectedChannel == PipeChannel.ITEM) {
                        ItemStack ghost = cfg.itemFilterSlot(i);
                        if (!ghost.isEmpty()) {
                            lines.add(ghost.getHoverName().copy().withStyle(ChatFormatting.AQUA));
                            lines.add(Component.literal("Клик пустой рукой — очистить").withStyle(ChatFormatting.GRAY));
                        } else {
                            lines.add(Component.literal("Слот фильтра предметов").withStyle(ChatFormatting.GRAY));
                            lines.add(
                                    Component.literal("Клик предметом на курсоре — задать")
                                            .withStyle(ChatFormatting.DARK_GRAY));
                        }
                    } else {
                        String idStr = cfg.resourceFilterSlot(i);
                        if (!idStr.isEmpty()) {
                            lines.add(
                                    resolveResourceName(selectedChannel, idStr).copy().withStyle(ChatFormatting.AQUA));
                            lines.add(Component.literal(idStr).withStyle(ChatFormatting.DARK_GRAY));
                            lines.add(Component.literal("Клик пустой рукой — очистить").withStyle(ChatFormatting.GRAY));
                        } else {
                            lines.add(
                                    Component.literal(
                                                    selectedChannel == PipeChannel.FLUID
                                                            ? "Клик ведром/ёмкостью жидкости — задать фильтр"
                                                            : "Клик баллоном газа — задать фильтр")
                                            .withStyle(ChatFormatting.GRAY));
                        }
                    }
                    showTooltip(graphics, lines, mouseX, mouseY);
                    return;
                }
            }
        }
    }

    public PipeChannel getSelectedChannel() {
        return selectedChannel;
    }

    public int getFilterSlotX(int slot) {
        return leftPos + FILTER_X + slot * FILTER_STEP;
    }

    public int getFilterSlotY() {
        return topPos + FILTER_Y;
    }

    /** Public helper for JEI ghost-drop integration onto the active pipe filter channel. */
    public void applyJeiGhostFilter(int slot, ItemStack ghostStack, String resourceId) {
        ClientPacketDistributor.sendToServer(
                new PipeEndpointUpdatePayload(
                        menu.containerId,
                        selectedChannel.ordinal(),
                        PipeEndpointUpdatePayload.ACTION_CLICK_FILTER_SLOT,
                        slot,
                        ghostStack == null ? ItemStack.EMPTY : ghostStack.copyWithCount(1),
                        resourceId == null ? "" : resourceId));
    }

    private static Component resolveResourceName(PipeChannel channel, String idStr) {
        Identifier id = Identifier.tryParse(idStr);
        if (id != null && channel == PipeChannel.FLUID) {
            Fluid fluid = BuiltInRegistries.FLUID.getValue(id);
            if (fluid != null && fluid != Fluids.EMPTY) {
                return fluid.getFluidType().getDescription();
            }
        }
        if (id != null && channel == PipeChannel.GAS) {
            Component name = MekanismChemicalBridge.getDisplayName(id);
            if (name != null) {
                return name;
            }
        }
        return Component.literal(idStr);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        if (event.button() == GLFW_MOUSE_BUTTON_LEFT) {
            double rx = event.x() - leftPos;
            double ry = event.y() - topPos;

            // Universal channel tabs click
            if (menu.getPipeType().isUniversal() && ry >= TAB_Y && ry < TAB_Y + TAB_H) {
                int tabW = 30;
                for (int i = 0; i < PipeChannel.COUNT; i++) {
                    int tx = 8 + i * (tabW + 1);
                    if (rx >= tx && rx < tx + tabW) {
                        selectedChannel = PipeChannel.values()[i];
                        refreshWidgets();
                        return true;
                    }
                }
            }

            // Ghost filter slot click
            if (selectedChannel.supportsFilter() && ry >= FILTER_Y && ry < FILTER_Y + 18) {
                for (int i = 0; i < PipeChannelConfig.FILTER_SLOTS; i++) {
                    int sx = FILTER_X + i * FILTER_STEP;
                    if (rx >= sx && rx < sx + 18) {
                        sendFilterSlotClick(i);
                        return true;
                    }
                }
            }
        }
        return super.mouseClicked(event, twice);
    }

    private void showTooltip(GuiGraphicsExtractor graphics, List<Component> lines, int mouseX, int mouseY) {
        graphics.setTooltipForNextFrame(
                font, lines.stream().flatMap(line -> font.split(line, 230).stream()).toList(), mouseX, mouseY);
    }

    private String fit(String value, int maxWidth) {
        if (font.width(value) <= maxWidth) {
            return value;
        }
        return font.plainSubstrByWidth(value, Math.max(0, maxWidth - font.width("…"))) + "…";
    }

    private static String formatLong(long value) {
        if (value >= 1_000_000L) {
            return String.format("%.1fM", value / 1_000_000.0);
        }
        if (value >= 10_000L) {
            return (value / 1_000L) + "k";
        }
        return Long.toString(value);
    }
}
