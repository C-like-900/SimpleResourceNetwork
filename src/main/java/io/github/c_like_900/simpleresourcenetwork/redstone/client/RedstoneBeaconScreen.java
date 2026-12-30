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
 * Configuration screen for the Logic Beacon (Логический маяк): 7 operating tabs including Manual/Monitor, Network
 * Resource (all 7 types), Energy Hysteresis %, Autocraft monitor, Player Proximity, and Wireless Radio Bridge
 * (Transmitter &amp; Receiver with AND/OR combinator and hold timer).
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
    private static final int TAB_W = 44;
    private static final int TAB_GAP = 2;
    private static final int[] DELAY_PRESETS = {0, 1, 2, 5, 10};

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
    private String draftSecondaryChannel;
    private int draftRadioOp;
    private int draftDelaySeconds;

    private EditBox channelBox;
    private EditBox secondaryChannelBox;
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
    private DarkButton radioOpBtn;
    private DarkButton radioDelayBtn;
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
        this.draftSecondaryChannel = cfg.secondaryChannel();
        this.draftRadioOp = cfg.radioLogicOp();
        this.draftDelaySeconds = cfg.delaySeconds();
    }

    private LogicBeaconConfig buildDraftConfig() {
        String ch = channelBox != null ? channelBox.getValue() : draftChannel;
        String sec = secondaryChannelBox != null ? secondaryChannelBox.getValue() : draftSecondaryChannel;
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
                draftRadius,
                sec,
                draftRadioOp,
                draftDelaySeconds);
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
        int innerW = imageWidth - 36; // 306 px inside central card

        // Channel input (shared by Manual, Radio Transmitter, Radio Receiver)
        channelBox = new EditBox(font, x + 18, y + 66, innerW, 18, Component.literal("Канал"));
        channelBox.setMaxLength(RedstoneBeaconBlockEntity.MAX_CHANNEL_LENGTH);
        channelBox.setValue(draftChannel);
        channelBox.setHint(Component.literal("Например: Ферма, Двери, Реактор"));
        channelBox.setResponder(v -> draftChannel = v);
        addRenderableWidget(channelBox);

        secondaryChannelBox = new EditBox(font, x + 18 + 158, y + 64, 148, 18, Component.literal("Канал 2"));
        secondaryChannelBox.setMaxLength(RedstoneBeaconBlockEntity.MAX_CHANNEL_LENGTH);
        secondaryChannelBox.setValue(draftSecondaryChannel);
        secondaryChannelBox.setHint(Component.literal("Канал 2 (И / ИЛИ)"));
        secondaryChannelBox.setResponder(v -> draftSecondaryChannel = v);
        addRenderableWidget(secondaryChannelBox);

        manualModeBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("Режим: " + draftManualMode.label()),
                                        b -> {
                                            draftManualMode = draftManualMode.next();
                                            refreshControlVisibility();
                                        })
                                .bounds(x + 18, y + 92, innerW, 20)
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
                                .bounds(x + 18, y + 54, 174, 18)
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
                                .bounds(x + 198, y + 54, 126, 18)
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
                                .bounds(x + 18, y + 102, 190, 18)
                                .build());

        thresholdBox = new EditBox(font, x + 18, y + 124, 190, 18, Component.literal("Порог"));
        thresholdBox.setMaxLength(10);
        thresholdBox.setValue(Long.toString(draftThreshold));
        thresholdBox.setResponder(v -> draftThreshold = parseThreshold(v));
        addRenderableWidget(thresholdBox);

        // Energy hysteresis controls (Min% / Max%)
        minMinusBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("-"), b -> draftMinPercent = Math.max(0, draftMinPercent - 5))
                                .bounds(x + 18, y + 66, 24, 18)
                                .build());
        minPlusBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("+"),
                                        b -> draftMinPercent = Math.min(draftMaxPercent - 5, draftMinPercent + 5))
                                .bounds(x + 138, y + 66, 24, 18)
                                .build());
        maxMinusBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("-"),
                                        b -> draftMaxPercent = Math.max(draftMinPercent + 5, draftMaxPercent - 5))
                                .bounds(x + 178, y + 66, 24, 18)
                                .build());
        maxPlusBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("+"),
                                        b -> draftMaxPercent = Math.min(100, draftMaxPercent + 5))
                                .bounds(x + 300, y + 66, 24, 18)
                                .build());

        // Proximity radius controls
        radMinusBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("-"),
                                        b -> draftRadius = Math.max(LogicBeaconConfig.MIN_RADIUS, draftRadius - 1))
                                .bounds(x + 18, y + 64, 28, 18)
                                .build());
        radPlusBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("+"),
                                        b -> draftRadius = Math.min(LogicBeaconConfig.MAX_RADIUS, draftRadius + 1))
                                .bounds(x + 296, y + 64, 28, 18)
                                .build());

        // Radio Receiver logic & hold-timer buttons
        radioOpBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal(""),
                                        b -> {
                                            draftRadioOp = (draftRadioOp + 1) % 3;
                                            refreshControlVisibility();
                                        })
                                .bounds(x + 18, y + 88, 150, 18)
                                .build());

        radioDelayBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal(""),
                                        b -> {
                                            draftDelaySeconds = nextDelayPreset(draftDelaySeconds);
                                            refreshControlVisibility();
                                        })
                                .bounds(x + 174, y + 88, 150, 18)
                                .build());

        // Shared sub-mode, analog, and inversion toggles
        subModeBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal(""),
                                        b -> {
                                            draftSubMode = draftSubMode == 0 ? 1 : 0;
                                            refreshControlVisibility();
                                        })
                                .bounds(x + 18, y + 96, 180, 18)
                                .build());

        analogBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal(""),
                                        b -> {
                                            draftAnalog = !draftAnalog;
                                            refreshControlVisibility();
                                        })
                                .bounds(x + 18, y + 100, 180, 18)
                                .build());

        invertBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal(""),
                                        b -> {
                                            draftInverted = !draftInverted;
                                            refreshControlVisibility();
                                        })
                                .bounds(x + 214, y + 100, 110, 18)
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
                                .bounds(x + imageWidth - 42, y + 154, 30, 18)
                                .build());

        // Bottom actions
        int halfW = (imageWidth - 32) / 2;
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
                                .bounds(x + 12, y + 180, halfW, 20)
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
                                .bounds(x + 12 + halfW + 8, y + 180, halfW, 20)
                                .build());

        lastStateSerial = menu.getStateSerial();
        refreshControlVisibility();
    }

    private static int nextDelayPreset(int cur) {
        for (int p : DELAY_PRESETS) {
            if (p > cur) {
                return p;
            }
        }
        return 0;
    }

    private void refreshControlVisibility() {
        int x = leftPos;
        int y = topPos;
        int innerW = imageWidth - 36;

        boolean isManual = draftKind == LogicBeaconKind.MANUAL;
        boolean isRes = draftKind == LogicBeaconKind.RESOURCE;
        boolean isEnergy = draftKind == LogicBeaconKind.ENERGY_HYSTERESIS;
        boolean isCraft = draftKind == LogicBeaconKind.AUTOCRAFT;
        boolean isProx = draftKind == LogicBeaconKind.PLAYER_PROXIMITY;
        boolean isRadioTx = draftKind == LogicBeaconKind.RADIO_TRANSMITTER;
        boolean isRadioRx = draftKind == LogicBeaconKind.RADIO_RECEIVER;

        channelBox.visible = isManual || isRadioTx || isRadioRx;
        if (isRadioRx) {
            boolean twoChannels = draftRadioOp != LogicBeaconConfig.RADIO_OP_DIRECT;
            channelBox.setPosition(x + 18, y + 64);
            channelBox.setWidth(twoChannels ? 148 : innerW);
            secondaryChannelBox.visible = twoChannels;
            secondaryChannelBox.setPosition(x + 18 + 158, y + 64);
            secondaryChannelBox.setWidth(148);
        } else {
            channelBox.setPosition(x + 18, y + 66);
            channelBox.setWidth(innerW);
            secondaryChannelBox.visible = false;
        }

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

        radioOpBtn.visible = isRadioRx;
        radioOpBtn.setMessage(Component.literal(LogicBeaconConfig.radioOpLabel(draftRadioOp)));
        radioDelayBtn.visible = isRadioRx;
        radioDelayBtn.setMessage(
                Component.literal(draftDelaySeconds == 0 ? "Удерж.: Выкл" : ("Удерж.: " + draftDelaySeconds + "с")));

        subModeBtn.visible = isCraft || isProx;
        if (isCraft) {
            subModeBtn.setPosition(x + 18, y + 72);
            subModeBtn.setWidth(190);
            subModeBtn.setMessage(
                    Component.literal(
                            draftSubMode == LogicBeaconConfig.CRAFT_STALLED_OR_QUEUED
                                    ? "Триггер: Затор крафта"
                                    : "Триггер: Любой заказ"));
        } else if (isProx) {
            subModeBtn.setPosition(x + 18, y + 92);
            subModeBtn.setWidth(150);
            subModeBtn.setMessage(
                    Component.literal(
                            draftSubMode == LogicBeaconConfig.PROXIMITY_OWNER_ONLY ? "Кто: Владелец" : "Кто: Любой"));
        }

        analogBtn.visible = isEnergy || isProx || isRadioRx;
        if (isEnergy) {
            analogBtn.setPosition(x + 18, y + 100);
            analogBtn.setWidth(190);
            analogBtn.setMessage(Component.literal(draftAnalog ? "Выход: Аналог 0..15" : "Выход: Гистерезис"));
        } else if (isProx) {
            analogBtn.setPosition(x + 174, y + 92);
            analogBtn.setWidth(150);
            analogBtn.setMessage(Component.literal(draftAnalog ? "Выход: Аналог" : "Выход: Цифра"));
        } else if (isRadioRx) {
            analogBtn.setPosition(x + 18, y + 112);
            analogBtn.setWidth(150);
            analogBtn.setMessage(Component.literal(draftAnalog ? "Выход: Аналог 0..15" : "Выход: Цифра"));
        }

        invertBtn.visible = !isManual && !isRadioTx;
        invertBtn.setMessage(Component.literal(draftInverted ? "Инверс: Да" : "Инверс: Нет"));
        if (isRes) {
            invertBtn.setPosition(x + 214, y + 102);
            invertBtn.setWidth(110);
        } else if (isEnergy) {
            invertBtn.setPosition(x + 214, y + 100);
            invertBtn.setWidth(110);
        } else if (isCraft) {
            invertBtn.setPosition(x + 214, y + 72);
            invertBtn.setWidth(110);
        } else if (isProx) {
            invertBtn.setPosition(x + 18, y + 116);
            invertBtn.setWidth(innerW);
        } else if (isRadioRx) {
            invertBtn.setPosition(x + 174, y + 112);
            invertBtn.setWidth(150);
        }

        boolean analogOutput = !isManual && !isCraft && !isRadioTx && draftAnalog;
        strMinusBtn.active = !analogOutput && !isRadioTx;
        strPlusBtn.active = !analogOutput && !isRadioTx;

        int halfW = (imageWidth - 32) / 2;
        testBtn.visible = isManual;
        testBtn.setMessage(Component.literal(testLabel()));
        if (isManual) {
            saveBtn.setPosition(x + 12 + halfW + 8, y + 180);
            saveBtn.setWidth(halfW);
        } else {
            saveBtn.setPosition(x + 12, y + 180);
            saveBtn.setWidth(imageWidth - 24);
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
            if (channelBox != null
                    && !channelBox.isFocused()
                    && (draftKind == LogicBeaconKind.MANUAL
                            || draftKind == LogicBeaconKind.RADIO_TRANSMITTER
                            || draftKind == LogicBeaconKind.RADIO_RECEIVER)) {
                draftChannel = srv.channel();
                channelBox.setValue(srv.channel());
            }
            if (secondaryChannelBox != null
                    && !secondaryChannelBox.isFocused()
                    && draftKind == LogicBeaconKind.RADIO_RECEIVER) {
                draftSecondaryChannel = srv.secondaryChannel();
                secondaryChannelBox.setValue(srv.secondaryChannel());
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
            int tabStartX = leftPos + 11;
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
        int innerW = imageWidth - 36;
        g.fill(x, y, x + imageWidth, y + imageHeight, COLOR_BG);
        g.outline(x, y, imageWidth, imageHeight, COLOR_BORDER);
        g.fill(x + 2, y + 2, x + imageWidth - 2, y + 20, COLOR_HEADER);

        g.text(font, Component.literal("Логический маяк"), x + 10, y + 7, COLOR_ACCENT, false);
        String netText = menu.isNetworkActive() ? "Сеть ✓" : "Нет сети";
        int netColor = menu.isNetworkActive() ? COLOR_GREEN : COLOR_RED_ON;
        g.text(font, Component.literal(netText), x + imageWidth - 10 - font.width(netText), y + 7, netColor, false);

        // 7 segmented logic mode tabs
        LogicBeaconKind[] kinds = LogicBeaconKind.values();
        int tabStartX = x + 11;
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
                        Component.literal(fit("Управление с Монитора или кнопкой «Тест»", innerW)),
                        x + 18,
                        y + 120,
                        COLOR_MUTED,
                        false);
            }
            case RESOURCE -> {
                renderResourceTargetPreview(g, x + 18, y + 76, innerW);
                g.text(
                        font,
                        Component.literal("Порог (" + draftResType.unit() + "):"),
                        x + 214,
                        y + 129,
                        COLOR_MUTED,
                        false);
            }
            case ENERGY_HYSTERESIS -> {
                g.text(font, Component.literal("Вкл при заряде ≤"), x + 18, y + 54, COLOR_GREEN, false);
                g.text(font, Component.literal("Выкл при заряде ≥"), x + 178, y + 54, COLOR_GOLD, false);
                drawValueBox(g, x + 46, y + 66, 88, 18, draftMinPercent + "%", COLOR_GREEN);
                drawValueBox(g, x + 206, y + 66, 90, 18, draftMaxPercent + "%", COLOR_GOLD);
                g.text(
                        font,
                        Component.literal(fit("Гистерезис не даёт генераторам мигать у порога", innerW)),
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
                        Component.literal(fit("Удобно для сигнальной лампы или питания станков", innerW)),
                        x + 18,
                        y + 104,
                        COLOR_MUTED,
                        false);
            }
            case PLAYER_PROXIMITY -> {
                g.text(font, Component.literal("Радиус обнаружения игрока:"), x + 18, y + 52, COLOR_MUTED, false);
                drawValueBox(g, x + 50, y + 64, 242, 18, draftRadius + " блоков", COLOR_ACCENT);
            }
            case RADIO_TRANSMITTER -> {
                g.text(
                        font,
                        Component.literal("Радио-передатчик: имя беспроводного канала"),
                        x + 18,
                        y + 54,
                        COLOR_ACCENT,
                        false);
                g.text(
                        font,
                        Component.literal(fit("Читает входящий редстоун 0..15 и шлёт по всей сети", innerW)),
                        x + 18,
                        y + 96,
                        COLOR_MUTED,
                        false);
                g.text(
                        font,
                        Component.literal(fit("Работает на любом расстоянии и между измерениями", innerW)),
                        x + 18,
                        y + 112,
                        COLOR_MUTED,
                        false);
            }
            case RADIO_RECEIVER -> {
                g.text(
                        font,
                        Component.literal(
                                draftRadioOp == LogicBeaconConfig.RADIO_OP_DIRECT
                                        ? "Радио-приёмник: имя канала"
                                        : "Канал 1                                 Канал 2"),
                        x + 18,
                        y + 52,
                        COLOR_ACCENT,
                        false);
            }
        }

        // Signal strength readout bar between - and + buttons
        boolean isRadioTx = draftKind == LogicBeaconKind.RADIO_TRANSMITTER;
        boolean analogOut =
                draftKind != LogicBeaconKind.MANUAL
                        && draftKind != LogicBeaconKind.AUTOCRAFT
                        && !isRadioTx
                        && draftAnalog;
        int barW = imageWidth - 92;
        g.fill(x + 46, y + 154, x + 46 + barW, y + 172, COLOR_CARD);
        g.outline(x + 46, y + 154, barW, 18, COLOR_CARD_BORDER);
        String strText =
                isRadioTx
                        ? "Режим входа: ретрансляция 0..15"
                        : (analogOut ? "Аналоговый выход: 0..15" : ("Сила сигнала: " + draftStrength + " / 15"));
        g.centeredText(
                font,
                Component.literal(strText),
                x + imageWidth / 2,
                y + 159,
                isRadioTx ? COLOR_GOLD : (analogOut ? COLOR_ACCENT : COLOR_TEXT));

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
        if (menu.getConfig().kind() == LogicBeaconKind.RADIO_TRANSMITTER) {
            String reading = menu.getLiveReading();
            return reading.isEmpty() ? "Радио-передатчик готов" : reading;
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
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {}

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == 256) {
            onClose();
            return true;
        }
        if (channelBox != null && channelBox.visible && channelBox.isFocused()) {
            return channelBox.keyPressed(event);
        }
        if (secondaryChannelBox != null && secondaryChannelBox.visible && secondaryChannelBox.isFocused()) {
            return secondaryChannelBox.keyPressed(event);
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
        if (secondaryChannelBox != null && secondaryChannelBox.visible && secondaryChannelBox.isFocused()) {
            return secondaryChannelBox.charTyped(event);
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
