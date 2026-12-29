package io.github.c_like_900.simpleresourcenetwork.redstone.client;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.redstone.RedstoneBeaconActionPayload;
import io.github.c_like_900.simpleresourcenetwork.redstone.RedstoneBeaconBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.redstone.RedstoneBeaconMenu;
import io.github.c_like_900.simpleresourcenetwork.redstone.RedstoneBeaconMode;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/** Configuration screen for a Redstone Beacon: channel name, Toggle/Pulse mode, signal strength, and live test. */
public final class RedstoneBeaconScreen extends AbstractContainerScreen<RedstoneBeaconMenu> {
    private static final int COLOR_BG = 0xFF191D23;
    private static final int COLOR_HEADER = 0xFF12161C;
    private static final int COLOR_BORDER = 0xFF455360;
    private static final int COLOR_CARD = 0xFF21262E;
    private static final int COLOR_TEXT = 0xFFE6EDF3;
    private static final int COLOR_MUTED = 0xFF8E9DAA;
    private static final int COLOR_ACCENT = 0xFF6CD6E0;
    private static final int COLOR_RED_ON = 0xFFFF6E6E;
    private static final int COLOR_GREEN = 0xFF4FE0A4;

    private EditBox channelBox;
    private DarkButton modeButton;
    private DarkButton testButton;
    private DarkButton saveButton;
    private RedstoneBeaconMode draftMode;
    private int draftStrength;
    private int lastStateSerial = -1;
    private String feedback = "";

    public RedstoneBeaconScreen(RedstoneBeaconMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, RedstoneBeaconMenu.WIDTH, RedstoneBeaconMenu.HEIGHT);
        this.draftMode = menu.getMode();
        this.draftStrength = menu.getStrength();
    }

    @Override
    protected void init() {
        super.init();
        int x = leftPos;
        int y = topPos;

        channelBox = new EditBox(font, x + 12, y + 38, 240, 18, Component.literal("Канал"));
        channelBox.setMaxLength(RedstoneBeaconBlockEntity.MAX_CHANNEL_LENGTH);
        channelBox.setValue(menu.getChannel());
        channelBox.setHint(Component.literal("Например: Ферма, Двери, Реактор"));
        addRenderableWidget(channelBox);

        modeButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("Режим: " + draftMode.label()),
                                        btn -> {
                                            draftMode = draftMode.next();
                                            modeButton.setMessage(Component.literal("Режим: " + draftMode.label()));
                                        })
                                .bounds(x + 12, y + 64, 240, 20)
                                .build());

        addRenderableWidget(
                DarkButton.builder(
                                Component.literal("-"),
                                btn ->
                                        draftStrength =
                                                Math.max(RedstoneBeaconBlockEntity.MIN_STRENGTH, draftStrength - 1))
                        .bounds(x + 12, y + 90, 32, 20)
                        .build());

        addRenderableWidget(
                DarkButton.builder(
                                Component.literal("+"),
                                btn ->
                                        draftStrength =
                                                Math.min(RedstoneBeaconBlockEntity.MAX_STRENGTH, draftStrength + 1))
                        .bounds(x + 220, y + 90, 32, 20)
                        .build());

        testButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal(testLabel()),
                                        btn ->
                                                ClientPacketDistributor.sendToServer(
                                                        new RedstoneBeaconActionPayload(
                                                                menu.containerId,
                                                                menu.getBeaconPos(),
                                                                RedstoneBeaconActionPayload.ACTION_TOGGLE,
                                                                channelBox.getValue(),
                                                                draftMode.id(),
                                                                draftStrength)))
                                .bounds(x + 12, y + 124, 116, 20)
                                .build());

        saveButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("Сохранить"),
                                        btn -> {
                                            ClientPacketDistributor.sendToServer(
                                                    new RedstoneBeaconActionPayload(
                                                            menu.containerId,
                                                            menu.getBeaconPos(),
                                                            RedstoneBeaconActionPayload.ACTION_SAVE,
                                                            channelBox.getValue(),
                                                            draftMode.id(),
                                                            draftStrength));
                                            feedback = "Сохранено";
                                        })
                                .bounds(x + 136, y + 124, 116, 20)
                                .build());
        lastStateSerial = menu.getStateSerial();
    }

    private String testLabel() {
        return menu.isActive() ? "Тест: ВКЛ" : "Тест: ВЫКЛ";
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (lastStateSerial != menu.getStateSerial()) {
            lastStateSerial = menu.getStateSerial();
            draftMode = menu.getMode();
            draftStrength = menu.getStrength();
            if (channelBox != null && !channelBox.isFocused()) {
                channelBox.setValue(menu.getChannel());
            }
            if (modeButton != null) {
                modeButton.setMessage(Component.literal("Режим: " + draftMode.label()));
            }
            if (testButton != null) {
                testButton.setMessage(Component.literal(testLabel()));
            }
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fillGradient(0, 0, width, height, 0xB8101218, 0xCC101218);
        int x = leftPos;
        int y = topPos;
        graphics.fill(x, y, x + imageWidth, y + imageHeight, COLOR_BG);
        graphics.outline(x, y, imageWidth, imageHeight, COLOR_BORDER);
        graphics.fill(x + 2, y + 2, x + imageWidth - 2, y + 20, COLOR_HEADER);

        graphics.text(font, Component.literal("Редстоун-маячок"), x + 10, y + 7, COLOR_ACCENT, false);
        String netText = menu.isNetworkActive() ? "Сеть ✓" : "Нет сети";
        int netColor = menu.isNetworkActive() ? COLOR_GREEN : COLOR_RED_ON;
        graphics.text(
                font, Component.literal(netText), x + imageWidth - 10 - font.width(netText), y + 7, netColor, false);

        graphics.text(
                font,
                Component.literal("Название канала (для кнопки на Мониторе)"),
                x + 12,
                y + 26,
                COLOR_MUTED,
                false);

        // Signal strength readout bar between - and + buttons
        graphics.fill(x + 48, y + 90, x + 216, y + 110, COLOR_CARD);
        graphics.outline(x + 48, y + 90, 168, 20, 0xFF394652);
        String strText = "Сила сигнала: " + draftStrength + " / 15";
        graphics.text(
                font, Component.literal(strText), x + 48 + (168 - font.width(strText)) / 2, y + 96, COLOR_TEXT, false);

        // Status footer
        String footer =
                !feedback.isEmpty()
                        ? feedback
                        : (menu.isActive()
                                ? "Выход активен (сила " + menu.getStrength() + ")"
                                : "Ожидание команды от Монитора");
        int footerColor = !feedback.isEmpty() ? COLOR_GREEN : (menu.isActive() ? COLOR_RED_ON : COLOR_MUTED);
        graphics.text(font, Component.literal(footer), x + 12, y + 149, footerColor, false);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        // Rendered inside extractBackground for consistent alignment.
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (channelBox != null && channelBox.isFocused()) {
            if (event.key() == 256) {
                onClose();
                return true;
            }
            return channelBox.keyPressed(event);
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (channelBox != null && channelBox.isFocused()) {
            return channelBox.charTyped(event);
        }
        return super.charTyped(event);
    }
}
