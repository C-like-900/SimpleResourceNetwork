package io.github.c_like_900.simpleresourcenetwork.schematic.client;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.schematic.ScannerSelectionData;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicNbtCodec;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicPayloads;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicStorage;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import java.util.Locale;

/** Modal for naming and saving a Blueprint Scanner selection to `.minecraft/schematics/<name>.nbt`. */
public final class ScannerSaveScreen extends Screen {
    private static final int WIDTH = 304;
    private static final int HEIGHT = 186;
    private static final int KEY_ENTER = 257;
    private static final int KEY_KP_ENTER = 335;

    private final ScannerSelectionData selection;
    private boolean captureFluids;
    private boolean writeToBlankBlueprint = true;

    private EditBox nameBox;
    private DarkButton fluidButton;
    private DarkButton autoBindButton;
    private DarkButton saveButton;
    private int left;
    private int top;

    public ScannerSaveScreen(ScannerSelectionData selection) {
        super(Component.literal("Сохранить чертёж (.nbt)"));
        this.selection = selection;
        this.captureFluids = selection.captureFluids();
    }

    @Override
    protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;

        nameBox =
                addRenderableWidget(
                        new EditBox(font, left + 14, top + 64, WIDTH - 28, 18, Component.literal("Имя файла чертежа")));
        nameBox.setMaxLength(48);
        nameBox.setHint(Component.literal("Например: стена_базы_v1"));
        nameBox.setValue("модуль_" + selection.sizeX() + "x" + selection.sizeY() + "x" + selection.sizeZ());
        nameBox.setResponder(s -> updateState());

        fluidButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        toggleLabel("Захват жидкостей", captureFluids),
                                        b -> {
                                            captureFluids = !captureFluids;
                                            b.setMessage(toggleLabel("Захват жидкостей", captureFluids));
                                        })
                                .bounds(left + 14, top + 104, 134, 18)
                                .build());

        autoBindButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        toggleLabel("На Пустой чертёж", writeToBlankBlueprint),
                                        b -> {
                                            writeToBlankBlueprint = !writeToBlankBlueprint;
                                            b.setMessage(toggleLabel("На Пустой чертёж", writeToBlankBlueprint));
                                        })
                                .bounds(left + 156, top + 104, 134, 18)
                                .build());

        saveButton =
                addRenderableWidget(
                        DarkButton.builder(Component.literal("Сохранить .nbt"), b -> saveNow())
                                .bounds(left + 14, top + 154, 114, 18)
                                .build());
        addRenderableWidget(
                DarkButton.builder(Component.literal("Сброс области"), b -> clearSelection())
                        .bounds(left + 134, top + 154, 82, 18)
                        .build());
        addRenderableWidget(
                DarkButton.builder(Component.literal("Отмена"), b -> onClose())
                        .bounds(left + 222, top + 154, 68, 18)
                        .build());

        setInitialFocus(nameBox);
        updateState();
    }

    private static Component toggleLabel(String title, boolean on) {
        return Component.literal(title + ": " + (on ? "Да" : "Нет"));
    }

    private String safeName() {
        return nameBox == null ? "" : SchematicNbtCodec.sanitizeFileName(nameBox.getValue());
    }

    private void updateState() {
        if (saveButton != null) {
            saveButton.active = selection.fitsCaptureLimits() && !safeName().isEmpty();
        }
    }

    private void saveNow() {
        updateState();
        if (saveButton == null || !saveButton.active) {
            return;
        }
        ClientPacketDistributor.sendToServer(
                new SchematicPayloads.ScannerCaptureRequestPayload(safeName(), captureFluids, writeToBlankBlueprint));
        onClose();
    }

    private void clearSelection() {
        ClientPacketDistributor.sendToServer(
                new SchematicPayloads.ScannerActionPayload(
                        SchematicPayloads.ScannerActionPayload.ACTION_CLEAR, BlockPos.ZERO, 0, 0, false));
        onClose();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == KEY_ENTER || event.key() == KEY_KP_ENTER) {
            saveNow();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, width, height, 0xB8101014);
        graphics.fill(left, top, left + WIDTH, top + HEIGHT, 0xFF21252C);
        graphics.outline(left, top, WIDTH, HEIGHT, 0xFF48C4D8);
        graphics.fill(left + 2, top + 2, left + WIDTH - 2, top + 22, 0xFF171B22);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.text(
                font, Component.literal("Сканер чертежей · Сохранить .nbt"), left + 12, top + 8, 0xFF6CE4F5, false);

        String dims =
                String.format(
                        Locale.ROOT,
                        "Область: %d×%d×%d (%,d бл.) · %s → %s",
                        selection.sizeX(),
                        selection.sizeY(),
                        selection.sizeZ(),
                        selection.volume(),
                        selection.minPos().toShortString(),
                        selection.maxPos().toShortString());
        graphics.text(
                font,
                Component.literal(font.plainSubstrByWidth(dims, WIDTH - 24)),
                left + 14,
                top + 30,
                selection.fitsCaptureLimits() ? 0xFFB8E2EA : 0xFFFF6655,
                false);

        graphics.text(
                font, Component.literal("Имя файла (в папке schematics/):"), left + 14, top + 51, 0xFFD0D8E0, false);

        String safe = safeName();
        String hint;
        int hintColor;
        if (!selection.fitsCaptureLimits()) {
            hint = "Область превышает лимит сканирования (128 по оси / 524 288 бл.)";
            hintColor = 0xFFFF6655;
        } else if (safe.isEmpty()) {
            hint = "Введите название (буквы, цифры, пробел, _ или -)";
            hintColor = 0xFFFFAA55;
        } else if (SchematicStorage.localSchematicExists(safe)) {
            hint = "Внимание: файл «" + safe + ".nbt» уже существует и будет перезаписан";
            hintColor = 0xFFFFCC55;
        } else {
            hint = "Будет сохранён: schematics/" + safe + ".nbt (совместимо с Create)";
            hintColor = 0xFF7BE8B0;
        }
        graphics.text(
                font,
                Component.literal(font.plainSubstrByWidth(hint, WIDTH - 28)),
                left + 14,
                top + 88,
                hintColor,
                false);

        graphics.text(
                font,
                Component.literal("Если в инвентаре есть Пустой чертёж — он запишется сразу."),
                left + 14,
                top + 132,
                0xFF8C9AA8,
                false);

        super.extractRenderState(graphics, mouseX, mouseY, delta);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
