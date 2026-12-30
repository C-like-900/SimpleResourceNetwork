package io.github.c_like_900.simpleresourcenetwork.redstone.client;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.redstone.LogicBeaconConfig;
import io.github.c_like_900.simpleresourcenetwork.redstone.LogicBeaconKind;
import io.github.c_like_900.simpleresourcenetwork.redstone.LogicBeaconResourceType;
import io.github.c_like_900.simpleresourcenetwork.redstone.RedstoneBeaconActionPayload;
import io.github.c_like_900.simpleresourcenetwork.redstone.RedstoneBeaconBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.redstone.RedstoneBeaconMenu;
import io.github.c_like_900.simpleresourcenetwork.redstone.RedstoneBeaconMode;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/**
 * Configuration screen for the Logic Beacon (Логический маяк): switch cleanly between Manual/Monitor, Network Resource
 * (all 7 types), Energy Hysteresis %, Autocraft monitor, and Player Proximity sensor.
 */
public final class RedstoneBeaconScreen extends AbstractContainerScreen<RedstoneBeaconMenu> {
    private static final int COLOR_BG = 0xFF171B22;
    private static final int COLOR_HEADER = 0xFF10151D;
    private static final int COLOR_BORDER = 0xFF425464;
    private static final int COLOR_CARD = 0xFF1E242E;
    private static final int COLOR_CARD_BORDER = 0xFF334150;
    private static final int COLOR_TEXT = 0xFFE8EFF6;
    private static final int COLOR_MUTED = 0xFF8C9EAE;
    private static final int COLOR_ACCENT = 0xFF4BE5FF;
    private static final int COLOR_RED_ON = 0xFFFF665E;
    private static final int COLOR_GREEN = 0xFF56E394;
    private static final int COLOR_GOLD = 0xFFF2C84B;

    private static final int TAB_Y = 24;
    private static final int TAB_H = 18;
    private static final int TAB_W = 52;
    private static final int TAB_GAP = 3;

    private LogicBeaconKind draftKind;
    private String draftChannel;
    private RedstoneBeaconMode draftManualMode;
    private int draftStrength;
    private LogicBeaconResourceType draftResType;
    private String draftTargetId;
    private long draftThreshold;
    private int draftCompareOp;
    private boolean draftAnalog;
    private boolean draftInverted;
    private int draftMinPercent;
    private int draftMaxPercent;
    private int draftSubMode;
    private int draftRadius;

    private EditBox channelBox;
    private EditBox thresholdBox;
    private DarkButton manualModeBtn;
    private DarkButton resTypeBtn;
    private DarkButton pickHandBtn;
    private DarkButton resOpBtn;
    private DarkButton minMinusBtn;
    private DarkButton minPlusBtn;
    private DarkButton maxMinusBtn;
    private DarkButton maxPlusBtn;
    private DarkButton radMinusBtn;
    private DarkButton radPlusBtn;
    private DarkButton subModeBtn;
    private DarkButton analogBtn;
    private DarkButton invertBtn;
    private DarkButton strMinusBtn;
    private DarkButton strPlusBtn;
    private DarkButton testBtn;
    private DarkButton saveBtn;

    private int lastStateSerial = -1;
    private String feedback = "";

    public RedstoneBeaconScreen(RedstoneBeaconMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, RedstoneBeaconMenu.WIDTH, RedstoneBeaconMenu.HEIGHT);
        loadFromConfig(menu.getConfig());
    }

    private void loadFromConfig(LogicBeaconConfig cfg) {
        this.draftKind = cfg.kind();
        this.draftChannel = cfg.channel();
        this.draftManualMode = cfg.manualMode();
        this.draftStrength = cfg.strength();
        this.draftResType = cfg.resourceType();
        this.draftTargetId = cfg.targetId();
        this.draftThreshold = cfg.threshold();
        this.draftCompareOp = cfg.compareOp();
        this.draftAnalog = cfg.analog();
        this.draftInverted = cfg.inverted();
        this.draftMinPercent = cfg.minPercent();
        this.draftMaxPercent = cfg.maxPercent();
        this.draftSubMode = cfg.subMode();
        this.draftRadius = cfg.radius();
    }

    private LogicBeaconConfig buildDraftConfig() {
        String ch = channelBox != null ? channelBox.getValue() : draftChannel;
        long thresh = parseThreshold(thresholdBox != null ? thresholdBox.getValue() : Long.toString(draftThreshold));
        return new LogicBeaconConfig(
                ch,
                draftManualMode,
                draftStrength,
                draftKind,
                draftResType,
                draftTargetId,
                thresh,
                draftCompareOp,
                draftAnalog,
                draftInverted,
                draftMinPercent,
                draftMaxPercent,
                draftSubMode,
                draftRadius);
    }

    private static long parseThreshold(String raw) {
        if (raw == null || raw.isBlank()) {
            return 1L;
        }
        try {
            long parsed = Long.parseLong(raw.strip());
            return Math.clamp(parsed, LogicBeaconConfig.MIN_THRESHOLD, LogicBeaconConfig.MAX_THRESHOLD);
        } catch (NumberFormatException ignored) {
            return 64L;
        }
    }

    @Override
    protected void init() {
        super.init();
        int x = leftPos;
        int y = topPos;

        // Manual mode controls
        channelBox = new EditBox(font, x + 18, y + 66, 260, 18, Component.literal("Канал"));
        channelBox.setMaxLength(RedstoneBeaconBlockEntity.MAX_CHANNEL_LENGTH);
        channelBox.setValue(draftChannel);
        channelBox.setHint(Component.literal("Например: Ферма, Двери, Реактор"));
        channelBox.setResponder(v -> draftChannel = v);
        addRenderableWidget(channelBox);

        manualModeBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("Режим: " + draftManualMode.label()),
                                        b -> {
                                            draftManualMode = draftManualMode.next();
                                            refreshControlVisibility();
                                        })
                                .bounds(x + 18, y + 92, 260, 20)
                                .build());

        // Resource mode controls
        resTypeBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("Тип: " + draftResType.label()),
                                        b -> {
                                            draftResType = draftResType.next();
                                            refreshControlVisibility();
                                        })
                                .bounds(x + 18, y + 54, 146, 18)
                                .build());

        pickHandBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("Взять из руки"),
                                        b -> {
                                            ClientPacketDistributor.sendToServer(
                                                    new RedstoneBeaconActionPayload(
                                                            menu.containerId,
                                                            menu.getBeaconPos(),
                                                            RedstoneBeaconActionPayload.ACTION_PICK_FROM_HAND,
                                                            buildDraftConfig()));
                                            feedback = "Ресурс взят из руки";
                                        })
                                .bounds(x + 170, y + 54, 108, 18)
                                .build());

        resOpBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal(resourceOpLabel()),
                                        b -> {
                                            if (!draftAnalog && draftCompareOp == LogicBeaconConfig.OP_LESS) {
                                                draftCompareOp = LogicBeaconConfig.OP_AT_LEAST;
                                            } else if (!draftAnalog) {
                                                draftAnalog = true;
                                            } else {
                                                draftAnalog = false;
                                                draftCompareOp = LogicBeaconConfig.OP_LESS;
                                            }
                                            refreshControlVisibility();
                                        })
                                .bounds(x + 18, y + 102, 160, 18)
                                .build());

        thresholdBox = new EditBox(font, x + 18, y + 124, 160, 18, Component.literal("Порог"));
        thresholdBox.setMaxLength(10);
        thresholdBox.setValue(Long.toString(draftThreshold));
        thresholdBox.setResponder(v -> draftThreshold = parseThreshold(v));
        addRenderableWidget(thresholdBox);

        // Energy hysteresis controls (Min% / Max%)
        minMinusBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("-"), b -> draftMinPercent = Math.max(0, draftMinPercent - 5))
                                .bounds(x + 18, y + 66, 22, 18)
                                .build());
        minPlusBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("+"),
                                        b -> draftMinPercent = Math.min(draftMaxPercent - 5, draftMinPercent + 5))
                                .bounds(x + 120, y + 66, 22, 18)
                                .build());
        maxMinusBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("-"),
                                        b -> draftMaxPercent = Math.max(draftMinPercent + 5, draftMaxPercent - 5))
                                .bounds(x + 154, y + 66, 22, 18)
                                .build());
        maxPlusBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("+"),
                                        b -> draftMaxPercent = Math.min(100, draftMaxPercent + 5))
                                .bounds(x + 256, y + 66, 22, 18)
                                .build());

        // Proximity radius controls
        radMinusBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("-"),
                                        b -> draftRadius = Math.max(LogicBeaconConfig.MIN_RADIUS, draftRadius - 1))
                                .bounds(x + 18, y + 64, 26, 18)
                                .build());
        radPlusBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("+"),
                                        b -> draftRadius = Math.min(LogicBeaconConfig.MAX_RADIUS, draftRadius + 1))
                                .bounds(x + 252, y + 64, 26, 18)
                                .build());

        // Shared sub-mode, analog, and inversion toggles (repositioned per active mode)
        subModeBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal(""),
                                        b -> {
                                            draftSubMode = draftSubMode == 0 ? 1 : 0;
                                            refreshControlVisibility();
                                        })
                                .bounds(x + 18, y + 96, 160, 18)
                                .build());

        analogBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal(""),
                                        b -> {
                                            draftAnalog = !draftAnalog;
                                            refreshControlVisibility();
                                        })
                                .bounds(x + 18, y + 100, 160, 18)
                                .build());

        invertBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal(""),
                                        b -> {
                                            draftInverted = !draftInverted;
                                            refreshControlVisibility();
                                        })
                                .bounds(x + 184, y + 100, 94, 18)
                                .build());

        // Common signal strength stepper
        strMinusBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("-"),
                                        b ->
                                                draftStrength =
                                                        Math.max(
                                                                RedstoneBeaconBlockEntity.MIN_STRENGTH,
                                                                draftStrength - 1))
                                .bounds(x + 12, y + 154, 30, 18)
                                .build());

        strPlusBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("+"),
                                        b ->
                                                draftStrength =
                                                        Math.min(
                                                                RedstoneBeaconBlockEntity.MAX_STRENGTH,
                                                                draftStrength + 1))
                                .bounds(x + 254, y + 154, 30, 18)
                                .build());

        // Bottom actions
        testBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal(testLabel()),
                                        b ->
                                                ClientPacketDistributor.sendToServer(
                                                        new RedstoneBeaconActionPayload(
                                                                menu.containerId,
                                                                menu.getBeaconPos(),
                                                                RedstoneBeaconActionPayload.ACTION_TOGGLE,
                                                                buildDraftConfig())))
                                .bounds(x + 12, y + 180, 132, 20)
                                .build());

        saveBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("Сохранить"),
                                        b -> {
                                            ClientPacketDistributor.sendToServer(
                                                    new RedstoneBeaconActionPayload(
                                                            menu.containerId,
                                                            menu.getBeaconPos(),
                                                            RedstoneBeaconActionPayload.ACTION_SAVE,
                                                            buildDraftConfig()));
                                            feedback = "Сохранено";
                                        })
                                .bounds(x + 152, y + 180, 132, 20)
                                .build());

        lastStateSerial = menu.getStateSerial();
        refreshControlVisibility();
    }

    private void refreshControlVisibility() {
        int x = leftPos;
        int y = topPos;

        boolean isManual = draftKind == LogicBeaconKind.MANUAL;
        boolean isRes = draftKind == LogicBeaconKind.RESOURCE;
        boolean isEnergy = draftKind == LogicBeaconKind.ENERGY_HYSTERESIS;
        boolean isCraft = draftKind == LogicBeaconKind.AUTOCRAFT;
        boolean isProx = draftKind == LogicBeaconKind.PLAYER_PROXIMITY;

        channelBox.visible = isManual;
        manualModeBtn.visible = isManual;
        manualModeBtn.setMessage(Component.literal("Режим: " + draftManualMode.label()));

        resTypeBtn.visible = isRes;
        resTypeBtn.setMessage(Component.literal("Тип: " + draftResType.label()));
        pickHandBtn.visible = isRes && draftResType.needsTargetId();
        resOpBtn.visible = isRes;
        resOpBtn.setMessage(Component.literal(resourceOpLabel()));
        thresholdBox.visible = isRes;

        minMinusBtn.visible = isEnergy;
        minPlusBtn.visible = isEnergy;
        maxMinusBtn.visible = isEnergy;
        maxPlusBtn.visible = isEnergy;

        radMinusBtn.visible = isProx;
        radPlusBtn.visible = isProx;

        subModeBtn.visible = isCraft || isProx;
        if (isCraft) {
            subModeBtn.setPosition(x + 18, y + 72);
            subModeBtn.setWidth(160);
            subModeBtn.setMessage(
                    Component.literal(
                            draftSubMode == LogicBeaconConfig.CRAFT_STALLED_OR_QUEUED
                                    ? "Триггер: Затор крафта"
                                    : "Триггер: Любой заказ"));
        } else if (isProx) {
            subModeBtn.setPosition(x + 18, y + 92);
            subModeBtn.setWidth(128);
            subModeBtn.setMessage(
                    Component.literal(
                            draftSubMode == LogicBeaconConfig.PROXIMITY_OWNER_ONLY ? "Кто: Владелец" : "Кто: Любой"));
        }

        analogBtn.visible = isEnergy || isProx;
        if (isEnergy) {
            analogBtn.setPosition(x + 18, y + 100);
            analogBtn.setWidth(160);
            analogBtn.setMessage(Component.literal(draftAnalog ? "Выход: Аналог 0..15" : "Выход: Гистерезис"));
        } else if (isProx) {
            analogBtn.setPosition(x + 150, y + 92);
            analogBtn.setWidth(128);
            analogBtn.setMessage(Component.literal(draftAnalog ? "Выход: Аналог" : "Выход: Цифра"));
        }

        invertBtn.visible = !isManual;
        invertBtn.setMessage(Component.literal(draftInverted ? "Инверс: Да" : "Инверс: Нет"));
        if (isRes) {
            invertBtn.setPosition(x + 184, y + 102);
            invertBtn.setWidth(94);
        } else if (isEnergy) {
            invertBtn.setPosition(x + 184, y + 100);
            invertBtn.setWidth(94);
        } else if (isCraft) {
            invertBtn.setPosition(x + 184, y + 72);
            invertBtn.setWidth(94);
        } else if (isProx) {
            invertBtn.setPosition(x + 18, y + 116);
            invertBtn.setWidth(260);
        }

        boolean analogOutput = !isManual && !isCraft && draftAnalog;
        strMinusBtn.active = !analogOutput;
        strPlusBtn.active = !analogOutput;

        testBtn.visible = isManual;
        testBtn.setMessage(Component.literal(testLabel()));
        if (isManual) {
            saveBtn.setPosition(x + 152, y + 180);
            saveBtn.setWidth(132);
        } else {
            saveBtn.setPosition(x + 12, y + 180);
            saveBtn.setWidth(272);
        }
    }

    private String resourceOpLabel() {
        if (draftAnalog) {
            return "Условие: Аналог 0..15";
        }
        return draftCompareOp == LogicBeaconConfig.OP_AT_LEAST ? "Условие: ≥ Порога" : "Условие: < Порога";
    }

    private String testLabel() {
        return menu.isActive() ? "Тест: ВКЛ" : "Тест: ВЫКЛ";
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (lastStateSerial != menu.getStateSerial()) {
            lastStateSerial = menu.getStateSerial();
            LogicBeaconConfig srv = menu.getConfig();
            if (draftKind == srv.kind()) {
                draftTargetId = srv.targetId();
                draftResType = srv.resourceType();
            }
            if (channelBox != null && !channelBox.isFocused() && draftKind == LogicBeaconKind.MANUAL) {
                draftChannel = srv.channel();
                channelBox.setValue(srv.channel());
            }
            if (testBtn != null) {
                testBtn.setMessage(Component.literal(testLabel()));
            }
            refreshControlVisibility();
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0) {
            double mx = event.x();
            double my = event.y();
            int tabStartX = leftPos + 12;
            int tabStartY = topPos + TAB_Y;
            if (my >= tabStartY && my < tabStartY + TAB_H) {
                LogicBeaconKind[] kinds = LogicBeaconKind.values();
                for (int i = 0; i < kinds.length; i++) {
                    int tx = tabStartX + i * (TAB_W + TAB_GAP);
                    if (mx >= tx && mx < tx + TAB_W) {
                        if (draftKind != kinds[i]) {
                            draftKind = kinds[i];
                            feedback = "";
                            refreshControlVisibility();
                        }
                        return true;
                    }
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        g.fillGradient(0, 0, width, height, 0xB80E1218, 0xCC0E1218);
        int x = leftPos;
        int y = topPos;
        g.fill(x, y, x + imageWidth, y + imageHeight, COLOR_BG);
        g.outline(x, y, imageWidth, imageHeight, COLOR_BORDER);
        g.fill(x + 2, y + 2, x + imageWidth - 2, y + 20, COLOR_HEADER);

        g.text(font, Component.literal("Логический маяк"), x + 10, y + 7, COLOR_ACCENT, false);
        String netText = menu.isNetworkActive() ? "Сеть ✓" : "Нет сети";
        int netColor = menu.isNetworkActive() ? COLOR_GREEN : COLOR_RED_ON;
        g.text(font, Component.literal(netText), x + imageWidth - 10 - font.width(netText), y + 7, netColor, false);

        // 5 segmented logic mode tabs
        LogicBeaconKind[] kinds = LogicBeaconKind.values();
        int tabStartX = x + 12;
        for (int i = 0; i < kinds.length; i++) {
            int tx = tabStartX + i * (TAB_W + TAB_GAP);
            int ty = y + TAB_Y;
            boolean activeTab = draftKind == kinds[i];
            boolean hover = mouseX >= tx && mouseX < tx + TAB_W && mouseY >= ty && mouseY < ty + TAB_H;
            int bg = activeTab ? 0xFF1A3648 : (hover ? 0xFF212C38 : 0xFF141922);
            int br = activeTab ? COLOR_ACCENT : (hover ? 0xFF56708A : COLOR_CARD_BORDER);
            g.fill(tx, ty, tx + TAB_W, ty + TAB_H, bg);
            g.outline(tx, ty, TAB_W, TAB_H, br);
            if (activeTab) {
                g.fill(tx + 1, ty + TAB_H - 2, tx + TAB_W - 1, ty + TAB_H - 1, COLOR_ACCENT);
            }
            g.centeredText(
                    font,
                    Component.literal(kinds[i].shortLabel()),
                    tx + TAB_W / 2,
                    ty + 5,
                    activeTab ? 0xFFFFFFFF : COLOR_MUTED);
        }

        // Central configuration card
        g.fill(x + 12, y + 46, x + imageWidth - 12, y + 148, COLOR_CARD);
        g.outline(x + 12, y + 46, imageWidth - 24, 102, COLOR_CARD_BORDER);

        switch (draftKind) {
            case MANUAL -> {
                g.text(
                        font,
                        Component.literal("Название канала (для кнопки на Мониторе)"),
                        x + 18,
                        y + 54,
                        COLOR_MUTED,
                        false);
                g.text(
                        font,
                        Component.literal(fit("Управление с Монитора или кнопкой «Тест»", 260)),
                        x + 18,
                        y + 120,
                        COLOR_MUTED,
                        false);
            }
            case RESOURCE -> {
                renderResourceTargetPreview(g, x + 18, y + 76, 260);
                g.text(
                        font,
                        Component.literal("Порог (" + draftResType.unit() + "):"),
                        x + 184,
                        y + 129,
                        COLOR_MUTED,
                        false);
            }
            case ENERGY_HYSTERESIS -> {
                g.text(font, Component.literal("Вкл при заряде ≤"), x + 18, y + 54, COLOR_GREEN, false);
                g.text(font, Component.literal("Выкл при заряде ≥"), x + 154, y + 54, COLOR_GOLD, false);
                drawValueBox(g, x + 44, y + 66, 72, 18, draftMinPercent + "%", COLOR_GREEN);
                drawValueBox(g, x + 180, y + 66, 72, 18, draftMaxPercent + "%", COLOR_GOLD);
                g.text(
                        font,
                        Component.literal(fit("Гистерезис не даёт генераторам мигать у порога", 260)),
                        x + 18,
                        y + 126,
                        COLOR_MUTED,
                        false);
            }
            case AUTOCRAFT -> {
                g.text(
                        font,
                        Component.literal("Сигнал по состоянию заказов автокрафта сети"),
                        x + 18,
                        y + 56,
                        COLOR_MUTED,
                        false);
                g.text(
                        font,
                        Component.literal(fit("Удобно для сигнальной лампы или питания станков", 260)),
                        x + 18,
                        y + 104,
                        COLOR_MUTED,
                        false);
            }
            case PLAYER_PROXIMITY -> {
                g.text(font, Component.literal("Радиус обнаружения игрока:"), x + 18, y + 52, COLOR_MUTED, false);
                drawValueBox(g, x + 48, y + 64, 200, 18, draftRadius + " блоков", COLOR_ACCENT);
            }
        }

        // Signal strength readout bar between - and + buttons
        boolean analogOut =
                draftKind != LogicBeaconKind.MANUAL && draftKind != LogicBeaconKind.AUTOCRAFT && draftAnalog;
        g.fill(x + 46, y + 154, x + 250, y + 172, COLOR_CARD);
        g.outline(x + 46, y + 154, 204, 18, COLOR_CARD_BORDER);
        String strText = analogOut ? "Аналоговый выход: 0..15" : ("Сила сигнала: " + draftStrength + " / 15");
        g.centeredText(font, Component.literal(strText), x + 148, y + 159, analogOut ? COLOR_ACCENT : COLOR_TEXT);

        // Live telemetry footer
        String footer = buildFooterText();
        int footerColor =
                !feedback.isEmpty() ? COLOR_GREEN : (menu.getEffectiveSignal() > 0 ? COLOR_RED_ON : COLOR_MUTED);
        g.text(font, Component.literal(fit(footer, imageWidth - 24)), x + 12, y + 207, footerColor, false);
    }

    private void renderResourceTargetPreview(GuiGraphicsExtractor g, int x, int y, int w) {
        g.fill(x, y, x + w, y + 20, 0xFF131821);
        g.outline(x, y, w, 20, 0xFF2D3B4A);
        if (!draftResType.needsTargetId()) {
            g.text(
                    font,
                    Component.literal("Общий запас сети: " + draftResType.label() + " (" + draftResType.unit() + ")"),
                    x + 6,
                    y + 6,
                    COLOR_GOLD,
                    false);
            return;
        }
        ItemStack preview = resolvePreviewIcon();
        g.item(preview, x + 3, y + 2);
        String name = resolveTargetDisplayName(preview);
        g.text(font, Component.literal(fit(name, w - 26)), x + 22, y + 6, COLOR_TEXT, false);
    }

    private ItemStack resolvePreviewIcon() {
        Identifier id = Identifier.tryParse(draftTargetId);
        if (draftResType == LogicBeaconResourceType.ITEM && id != null && BuiltInRegistries.ITEM.containsKey(id)) {
            Item item = BuiltInRegistries.ITEM.getValue(id);
            if (item != null && item != Items.AIR) {
                return new ItemStack(item);
            }
        }
        if (draftResType == LogicBeaconResourceType.FLUID && id != null && BuiltInRegistries.FLUID.containsKey(id)) {
            Fluid fluid = BuiltInRegistries.FLUID.getValue(id);
            if (fluid != null && fluid != Fluids.EMPTY && fluid.getBucket() != Items.AIR) {
                return new ItemStack(fluid.getBucket());
            }
            return new ItemStack(Items.WATER_BUCKET);
        }
        return new ItemStack(Items.GLASS_BOTTLE);
    }

    private String resolveTargetDisplayName(ItemStack preview) {
        if (draftResType == LogicBeaconResourceType.ITEM
                && !preview.isEmpty()
                && preview.getItem() != Items.GLASS_BOTTLE) {
            return preview.getHoverName().getString();
        }
        if (draftTargetId == null || draftTargetId.isEmpty()) {
            return "Не выбран (нажмите «Взять из руки»)";
        }
        return draftTargetId;
    }

    private void drawValueBox(GuiGraphicsExtractor g, int x, int y, int w, int h, String text, int color) {
        g.fill(x, y, x + w, y + h, 0xFF131821);
        g.outline(x, y, w, h, 0xFF2F3E4E);
        g.centeredText(font, Component.literal(text), x + w / 2, y + (h - 8) / 2, color);
    }

    private String buildFooterText() {
        if (!feedback.isEmpty()) {
            return feedback;
        }
        String sigPart = "Выход: " + menu.getEffectiveSignal() + "/15";
        if (menu.getConfig().kind() == LogicBeaconKind.MANUAL) {
            return menu.getEffectiveSignal() > 0 ? sigPart + " (активен)" : "Ожидание команды (выход 0)";
        }
        String reading = menu.getLiveReading();
        return reading.isEmpty() ? sigPart : (reading + " · " + sigPart);
    }

    private String fit(String value, int maxW) {
        if (value == null) {
            return "";
        }
        if (font.width(value) <= maxW) {
            return value;
        }
        return font.plainSubstrByWidth(value, Math.max(0, maxW - font.width("…"))) + "…";
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        // Rendered inside extractBackground for consistent alignment.
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == 256) {
            onClose();
            return true;
        }
        if (channelBox != null && channelBox.visible && channelBox.isFocused()) {
            return channelBox.keyPressed(event);
        }
        if (thresholdBox != null && thresholdBox.visible && thresholdBox.isFocused()) {
            return thresholdBox.keyPressed(event);
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (channelBox != null && channelBox.visible && channelBox.isFocused()) {
            return channelBox.charTyped(event);
        }
        if (thresholdBox != null && thresholdBox.visible && thresholdBox.isFocused()) {
            if (!Character.isDigit(event.codepoint())) {
                return true;
            }
            return thresholdBox.charTyped(event);
        }
        return super.charTyped(event);
    }
}
