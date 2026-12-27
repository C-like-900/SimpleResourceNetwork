package io.github.c_like_900.simpleresourcenetwork.schematic.client;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicStorage;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

import org.jetbrains.annotations.Nullable;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Local `.minecraft/schematics/*.nbt` file browser opened directly from Blank/Written Blueprint or Matter Projector (no
 * redundant Schematic Table block required). Supports search, SHA-256 fast-bind/chunked upload, opening the folder, and
 * deleting files.
 */
public final class SchematicFilePickerScreen extends Screen {
    private static final int WIDTH = 336;
    private static final int HEIGHT = 236;
    private static final int LIST_X = 12;
    private static final int LIST_Y = 50;
    private static final int LIST_W = 312;
    private static final int LIST_H = 132;
    private static final int ROW_H = 22;
    private static final int VISIBLE_ROWS = 6;

    private final boolean targetProjector;
    private final BlockPos projectorPos;
    private final @Nullable Screen returnScreen;

    private List<SchematicStorage.LocalFileEntry> allFiles = List.of();
    private List<SchematicStorage.LocalFileEntry> filtered = List.of();
    private @Nullable SchematicStorage.LocalFileEntry selected;
    private int scrollOffset;
    private String statusText = "Выберите .nbt файл из локальной папки schematics/";
    private int statusColor = 0xFF9BAAB8;
    private boolean uploading;

    private EditBox searchBox;
    private DarkButton loadButton;
    private DarkButton deleteButton;
    private int left;
    private int top;

    public SchematicFilePickerScreen(boolean targetProjector, BlockPos projectorPos, @Nullable Screen returnScreen) {
        super(Component.literal("Выбор чертежа (.nbt)"));
        this.targetProjector = targetProjector;
        this.projectorPos = projectorPos == null ? BlockPos.ZERO : projectorPos;
        this.returnScreen = returnScreen;
    }

    @Override
    protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;

        searchBox =
                addRenderableWidget(
                        new EditBox(font, left + 12, top + 27, 214, 17, Component.literal("Поиск чертежей")));
        searchBox.setMaxLength(48);
        searchBox.setHint(Component.literal("Поиск по имени файла..."));
        searchBox.setResponder(
                q -> {
                    scrollOffset = 0;
                    applyFilter();
                });

        addRenderableWidget(
                DarkButton.builder(Component.literal("Обновить"), b -> refreshList())
                        .bounds(left + 230, top + 27, 52, 17)
                        .build());
        addRenderableWidget(
                DarkButton.builder(Component.literal("Папка"), b -> openSchematicsFolder())
                        .bounds(left + 284, top + 27, 40, 17)
                        .build());

        loadButton =
                addRenderableWidget(
                        DarkButton.builder(Component.literal("Записать чертёж"), b -> startUpload())
                                .bounds(left + 12, top + 206, 128, 18)
                                .build());
        deleteButton =
                addRenderableWidget(
                        DarkButton.builder(Component.literal("Удалить файл"), b -> deleteSelected())
                                .bounds(left + 146, top + 206, 94, 18)
                                .build());
        addRenderableWidget(
                DarkButton.builder(Component.literal("Закрыть"), b -> onClose())
                        .bounds(left + 246, top + 206, 78, 18)
                        .build());

        refreshList();
    }

    private void refreshList() {
        allFiles = SchematicStorage.listLocalSchematics();
        applyFilter();
        if (selected != null) {
            String prevName = selected.baseName();
            selected = filtered.stream().filter(f -> f.baseName().equals(prevName)).findFirst().orElse(null);
        }
        if (selected == null && !filtered.isEmpty()) {
            selected = filtered.getFirst();
        }
        updateButtons();
    }

    private void applyFilter() {
        String q = searchBox == null ? "" : searchBox.getValue().trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) {
            filtered = List.copyOf(allFiles);
        } else {
            List<SchematicStorage.LocalFileEntry> out = new ArrayList<>();
            for (SchematicStorage.LocalFileEntry entry : allFiles) {
                if (entry.baseName().toLowerCase(Locale.ROOT).contains(q)) {
                    out.add(entry);
                }
            }
            filtered = List.copyOf(out);
        }
        int maxScroll = Math.max(0, filtered.size() - VISIBLE_ROWS);
        scrollOffset = Math.clamp(scrollOffset, 0, maxScroll);
        updateButtons();
    }

    private void updateButtons() {
        if (loadButton != null) {
            loadButton.active = !uploading && selected != null;
        }
        if (deleteButton != null) {
            deleteButton.active = !uploading && selected != null;
        }
    }

    private void openSchematicsFolder() {
        try {
            var dir = SchematicStorage.localSchematicsDir();
            Files.createDirectories(dir);
            Util.getPlatform().openPath(dir);
        } catch (Exception e) {
            statusText = "Не удалось открыть папку: " + e.getMessage();
            statusColor = 0xFFFF6655;
        }
    }

    private void deleteSelected() {
        if (selected == null || uploading) {
            return;
        }
        String name = selected.baseName();
        if (SchematicStorage.deleteLocalSchematic(name)) {
            statusText = "Файл «" + name + ".nbt» удалён";
            statusColor = 0xFFE7BD6A;
            selected = null;
            refreshList();
        }
    }

    private void startUpload() {
        if (selected == null || uploading) {
            return;
        }
        uploading = true;
        updateButtons();
        statusText = "Загрузка «" + selected.baseName() + ".nbt»...";
        statusColor = 0xFF6CE4F5;
        SchematicClientSync.beginLocalUpload(
                selected.baseName(),
                targetProjector,
                projectorPos,
                msg -> {
                    if (msg.startsWith("OK:")) {
                        uploading = false;
                        statusText = msg.substring(3);
                        statusColor = 0xFF7BE8B0;
                        onClose();
                    } else if (msg.startsWith("ERR:")) {
                        uploading = false;
                        statusText = msg.substring(4);
                        statusColor = 0xFFFF6655;
                        updateButtons();
                    } else {
                        statusText = msg;
                        statusColor = 0xFF6CE4F5;
                    }
                });
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX >= left + LIST_X
                && mouseX < left + LIST_X + LIST_W
                && mouseY >= top + LIST_Y
                && mouseY < top + LIST_Y + LIST_H) {
            int maxScroll = Math.max(0, filtered.size() - VISIBLE_ROWS);
            if (maxScroll > 0) {
                int delta = scrollY < 0 ? 1 : -1;
                scrollOffset = Math.clamp(scrollOffset + delta, 0, maxScroll);
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0
                && !uploading
                && event.x() >= left + LIST_X
                && event.x() < left + LIST_X + LIST_W
                && event.y() >= top + LIST_Y
                && event.y() < top + LIST_Y + LIST_H) {
            int row = (int) ((event.y() - (top + LIST_Y)) / ROW_H);
            int idx = scrollOffset + row;
            if (idx >= 0 && idx < filtered.size()) {
                selected = filtered.get(idx);
                updateButtons();
                if (doubleClick) {
                    startUpload();
                }
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, width, height, 0xB8101014);
        graphics.fill(left, top, left + WIDTH, top + HEIGHT, 0xFF21252C);
        graphics.outline(left, top, WIDTH, HEIGHT, 0xFF48C4D8);
        graphics.fill(left + 2, top + 2, left + WIDTH - 2, top + 21, 0xFF171B22);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.text(
                font, Component.literal("Локальные чертежи · schematics/*.nbt"), left + 12, top + 7, 0xFF6CE4F5, false);

        int lx = left + LIST_X;
        int ly = top + LIST_Y;
        graphics.fill(lx, ly, lx + LIST_W, ly + LIST_H, 0xFF14181F);
        graphics.outline(lx, ly, LIST_W, LIST_H, 0xFF3A4652);

        if (filtered.isEmpty()) {
            graphics.text(
                    font,
                    Component.literal("Нет файлов .nbt — сохраните область Сканером чертежей"),
                    lx + 10,
                    ly + 56,
                    0xFF8C9AA8,
                    false);
        } else {
            boolean hasScroll = filtered.size() > VISIBLE_ROWS;
            int contentW = hasScroll ? LIST_W - 8 : LIST_W - 2;
            for (int r = 0; r < VISIBLE_ROWS; r++) {
                int idx = scrollOffset + r;
                if (idx >= filtered.size()) {
                    break;
                }
                SchematicStorage.LocalFileEntry entry = filtered.get(idx);
                int ry = ly + r * ROW_H;
                boolean isSel = selected != null && selected.baseName().equals(entry.baseName());
                boolean hovered = mouseX >= lx + 1 && mouseX < lx + contentW && mouseY >= ry && mouseY < ry + ROW_H;
                int bg = isSel ? 0xFF223946 : hovered ? 0xFF1C242E : (r % 2 == 0 ? 0xFF151920 : 0xFF181D25);
                graphics.fill(lx + 1, ry + 1, lx + contentW, ry + ROW_H - 1, bg);
                if (isSel) {
                    graphics.outline(lx + 1, ry + 1, contentW - 1, ROW_H - 2, 0xFF48E5FF);
                }
                String name = font.plainSubstrByWidth(entry.baseName() + ".nbt", contentW - 76);
                graphics.text(font, Component.literal(name), lx + 8, ry + 7, isSel ? 0xFFFFFFFF : 0xFFD8E0E8, false);
                String kb = String.format(Locale.ROOT, "%.1f КБ", entry.sizeBytes() / 1024.0);
                graphics.text(
                        font, Component.literal(kb), lx + contentW - 6 - font.width(kb), ry + 7, 0xFF7FA6B4, false);
            }
            if (hasScroll) {
                int barX = lx + LIST_W - 6;
                graphics.fill(barX, ly + 2, barX + 4, ly + LIST_H - 2, 0xFF222A33);
                int maxScroll = filtered.size() - VISIBLE_ROWS;
                int thumbH = Math.max(16, (LIST_H - 4) * VISIBLE_ROWS / filtered.size());
                int thumbY = ly + 2 + ((LIST_H - 4 - thumbH) * scrollOffset / maxScroll);
                graphics.fill(barX, thumbY, barX + 4, thumbY + thumbH, 0xFF5FA8BC);
            }
        }

        graphics.text(
                font,
                Component.literal(font.plainSubstrByWidth(statusText, WIDTH - 24)),
                left + 12,
                top + 189,
                statusColor,
                false);

        super.extractRenderState(graphics, mouseX, mouseY, delta);
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.gui.setScreen(returnScreen);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
