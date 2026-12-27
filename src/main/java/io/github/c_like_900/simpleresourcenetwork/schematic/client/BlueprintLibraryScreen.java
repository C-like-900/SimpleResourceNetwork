package io.github.c_like_900.simpleresourcenetwork.schematic.client;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.schematic.BlueprintItem;
import io.github.c_like_900.simpleresourcenetwork.schematic.ScannerSelectionData;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicNbtCodec;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicPayloads;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicStorage;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import org.jetbrains.annotations.Nullable;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Unified, clean 2-tab Blueprint Studio screen:
 *
 * <ul>
 *   <li><b>Сохранить область:</b> name &amp; save the active 3D selection on a Blank Blueprint directly into a written
 *       Blueprint + local {@code .minecraft/schematics/<name>.nbt}.
 *   <li><b>Файлы .nbt:</b> browse, search, open folder, delete, or load any local Create/vanilla-compatible {@code
 *       .nbt} file directly onto a Blueprint or into a Matter Projector (pushed as a screen layer so the Projector
 *       container menu stays open on the server!).
 * </ul>
 */
public final class BlueprintLibraryScreen extends Screen {
    private static final int WIDTH = 296;
    private static final int HEIGHT = 216;
    private static final int KEY_ENTER = 257;
    private static final int KEY_KP_ENTER = 335;

    private static final int LIST_X = 12;
    private static final int LIST_Y = 70;
    private static final int LIST_W = 272;
    private static final int LIST_H = 100;
    private static final int ROW_H = 20;
    private static final int VISIBLE_ROWS = 5;

    private static final int BG = 0xFF20242B;
    private static final int PANEL = 0xFF151920;
    private static final int BORDER = 0xFF425060;
    private static final int CYAN = 0xFF48E5FF;
    private static final int TEXT = 0xFFE6EDF5;
    private static final int MUTED = 0xFF8E9EAE;

    private ScannerSelectionData selection;
    private final boolean targetProjector;
    private final BlockPos projectorPos;
    private final boolean pushedLayer;

    private boolean saveTab;
    private boolean captureFluids;
    private String draftName;

    private List<SchematicStorage.LocalFileEntry> allFiles = List.of();
    private List<SchematicStorage.LocalFileEntry> filtered = List.of();
    private @Nullable SchematicStorage.LocalFileEntry selected;
    private int scrollOffset;
    private String searchQuery = "";
    private String statusText = "";
    private int statusColor = MUTED;
    private boolean uploading;

    private EditBox nameBox;
    private EditBox searchBox;
    private DarkButton saveButton;
    private DarkButton loadButton;
    private DarkButton deleteButton;

    private int left;
    private int top;

    public BlueprintLibraryScreen(
            ScannerSelectionData selection, boolean targetProjector, BlockPos projectorPos, boolean pushedLayer) {
        super(Component.literal("Чертёж"));
        this.selection = selection == null ? ScannerSelectionData.EMPTY : selection;
        this.targetProjector = targetProjector;
        this.projectorPos = projectorPos == null ? BlockPos.ZERO : projectorPos;
        this.pushedLayer = pushedLayer;
        this.captureFluids = this.selection.captureFluids();
        this.saveTab = !targetProjector && this.selection.isComplete();
        this.draftName =
                this.selection.isComplete()
                        ? "постройка_"
                                + this.selection.sizeX()
                                + "x"
                                + this.selection.sizeY()
                                + "x"
                                + this.selection.sizeZ()
                        : "постройка";
    }

    @Override
    protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        nameBox = null;
        searchBox = null;
        saveButton = null;
        loadButton = null;
        deleteButton = null;

        // Top mode tabs are rendered cleanly with cyan active highlight in extractBackground/extractRenderState

        if (saveTab) {
            initSaveTab();
        } else {
            initFilesTab();
        }
    }

    private void initSaveTab() {
        if (selection.isComplete()) {
            nameBox =
                    addRenderableWidget(
                            new EditBox(font, left + 12, top + 84, WIDTH - 24, 18, Component.literal("Имя чертежа")));
            nameBox.setMaxLength(48);
            nameBox.setHint(Component.literal("Например: стена_базы"));
            nameBox.setValue(draftName);
            nameBox.setResponder(
                    val -> {
                        draftName = val;
                        updateSaveButton();
                    });

            addRenderableWidget(
                    DarkButton.builder(
                                    Component.literal("Жидкости: " + (captureFluids ? "Да" : "Нет")),
                                    b -> {
                                        captureFluids = !captureFluids;
                                        b.setMessage(Component.literal("Жидкости: " + (captureFluids ? "Да" : "Нет")));
                                    })
                            .bounds(left + 12, top + 126, 132, 18)
                            .build());

            addRenderableWidget(
                    DarkButton.builder(Component.literal("Сбросить область"), b -> clearSelection())
                            .bounds(left + 152, top + 126, 132, 18)
                            .build());

            saveButton =
                    addRenderableWidget(
                            DarkButton.builder(Component.literal("Сохранить в чертёж"), b -> saveNow())
                                    .bounds(left + 12, top + 186, 184, 20)
                                    .build());
            addRenderableWidget(
                    DarkButton.builder(Component.literal("Закрыть"), b -> onClose())
                            .bounds(left + 204, top + 186, 80, 20)
                            .build());

            setInitialFocus(nameBox);
            updateSaveButton();
        } else {
            if (selection.hasPos1() || selection.hasPos2()) {
                addRenderableWidget(
                        DarkButton.builder(Component.literal("Сбросить выделение"), b -> clearSelection())
                                .bounds(left + 12, top + 186, 146, 20)
                                .build());
            }
            addRenderableWidget(
                    DarkButton.builder(Component.literal("Закрыть"), b -> onClose())
                            .bounds(left + WIDTH - 92, top + 186, 80, 20)
                            .build());
        }
    }

    private void initFilesTab() {
        int searchY = targetProjector ? top + 26 : top + 47;
        searchBox =
                addRenderableWidget(
                        new EditBox(font, left + 12, searchY, 174, 17, Component.literal("Поиск файлов .nbt")));
        searchBox.setMaxLength(48);
        searchBox.setHint(Component.literal("Поиск..."));
        searchBox.setValue(searchQuery);
        searchBox.setResponder(
                q -> {
                    searchQuery = q;
                    scrollOffset = 0;
                    applyFilter();
                });

        addRenderableWidget(
                DarkButton.builder(Component.literal("Обновить"), b -> refreshList())
                        .bounds(left + 190, searchY, 50, 17)
                        .build());
        addRenderableWidget(
                DarkButton.builder(Component.literal("Папка"), b -> openSchematicsFolder())
                        .bounds(left + 244, searchY, 40, 17)
                        .build());

        loadButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal(
                                                targetProjector ? "Загрузить в проектор" : "Загрузить в чертёж"),
                                        b -> startUpload())
                                .bounds(left + 12, top + 188, 126, 18)
                                .build());
        deleteButton =
                addRenderableWidget(
                        DarkButton.builder(Component.literal("Удалить"), b -> deleteSelected())
                                .bounds(left + 144, top + 188, 66, 18)
                                .build());
        addRenderableWidget(
                DarkButton.builder(Component.literal("Закрыть"), b -> onClose())
                        .bounds(left + 216, top + 188, 68, 18)
                        .build());

        refreshList();
    }

    private String safeName() {
        return SchematicNbtCodec.sanitizeFileName(nameBox != null ? nameBox.getValue() : draftName);
    }

    private void updateSaveButton() {
        if (saveButton != null) {
            saveButton.active = selection.fitsCaptureLimits() && !safeName().isEmpty();
        }
    }

    private void saveNow() {
        updateSaveButton();
        if (saveButton == null || !saveButton.active) {
            return;
        }
        String name = safeName();
        ClientPacketDistributor.sendToServer(
                new SchematicPayloads.ScannerCaptureRequestPayload(name, captureFluids, true));
        SchematicHudOverlay.showToast("Чертёж «" + name + "» сохранён!", 0xFF66E896);
        onClose();
    }

    private void clearSelection() {
        selection = ScannerSelectionData.EMPTY;
        if (minecraft != null && minecraft.player != null) {
            ItemStack blank = BlueprintItem.findHeldBlank(minecraft.player);
            if (!blank.isEmpty()) {
                BlueprintItem.setSelection(blank, ScannerSelectionData.EMPTY);
            }
        }
        ClientPacketDistributor.sendToServer(
                new SchematicPayloads.ScannerActionPayload(
                        SchematicPayloads.ScannerActionPayload.ACTION_CLEAR, BlockPos.ZERO, 0, 0, false));
        SchematicHudOverlay.showToast("Выделение очищено", 0xFFEAC256);
        rebuildWidgets();
    }

    private void refreshList() {
        allFiles = SchematicStorage.listLocalSchematics();
        applyFilter();
        if (selected != null) {
            String prev = selected.baseName();
            selected = filtered.stream().filter(f -> f.baseName().equals(prev)).findFirst().orElse(null);
        }
        if (selected == null && !filtered.isEmpty()) {
            selected = filtered.getFirst();
        }
        updateFileButtons();
    }

    private void applyFilter() {
        String q = searchQuery.trim().toLowerCase(Locale.ROOT);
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
        updateFileButtons();
    }

    private void updateFileButtons() {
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
            statusText = "Ошибка открытия папки: " + e.getMessage();
            statusColor = 0xFFFF7A6B;
        }
    }

    private void deleteSelected() {
        if (selected == null || uploading) {
            return;
        }
        String name = selected.baseName();
        if (SchematicStorage.deleteLocalSchematic(name)) {
            statusText = "Файл «" + name + ".nbt» удалён";
            statusColor = 0xFFEAC256;
            selected = null;
            refreshList();
        }
    }

    private void startUpload() {
        if (selected == null || uploading) {
            return;
        }
        uploading = true;
        updateFileButtons();
        statusText = "Загрузка «" + selected.baseName() + ".nbt»...";
        statusColor = CYAN;
        SchematicClientSync.beginLocalUpload(
                selected.baseName(),
                targetProjector,
                projectorPos,
                msg -> {
                    if (msg.startsWith("OK:")) {
                        uploading = false;
                        SchematicHudOverlay.showToast(msg.substring(3), 0xFF66E896);
                        onClose();
                    } else if (msg.startsWith("ERR:")) {
                        uploading = false;
                        statusText = msg.substring(4);
                        statusColor = 0xFFFF7A6B;
                        updateFileButtons();
                    } else {
                        statusText = msg;
                        statusColor = CYAN;
                    }
                });
    }

    private int listTop() {
        return top + (targetProjector ? 48 : LIST_Y);
    }

    private int listHeight() {
        return targetProjector ? 120 : LIST_H;
    }

    private int visibleRows() {
        return targetProjector ? 6 : VISIBLE_ROWS;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (saveTab && selection.isComplete() && (event.key() == KEY_ENTER || event.key() == KEY_KP_ENTER)) {
            saveNow();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (!saveTab) {
            int ly = listTop();
            int lh = listHeight();
            if (mouseX >= left + LIST_X && mouseX < left + LIST_X + LIST_W && mouseY >= ly && mouseY < ly + lh) {
                int maxScroll = Math.max(0, filtered.size() - visibleRows());
                if (maxScroll > 0) {
                    int delta = scrollY < 0 ? 1 : -1;
                    scrollOffset = Math.clamp(scrollOffset + delta, 0, maxScroll);
                    return true;
                }
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0 && !targetProjector) {
            if (event.y() >= top + 25 && event.y() < top + 42) {
                if (event.x() >= left + 12 && event.x() < left + 146) {
                    if (!saveTab) {
                        saveTab = true;
                        rebuildWidgets();
                    }
                    return true;
                }
                if (event.x() >= left + 150 && event.x() < left + 284) {
                    if (saveTab) {
                        saveTab = false;
                        rebuildWidgets();
                    }
                    return true;
                }
            }
        }
        if (!saveTab && event.button() == 0 && !uploading) {
            int ly = listTop();
            int lh = listHeight();
            if (event.x() >= left + LIST_X
                    && event.x() < left + LIST_X + LIST_W
                    && event.y() >= ly
                    && event.y() < ly + lh) {
                int row = (int) ((event.y() - ly) / ROW_H);
                int idx = scrollOffset + row;
                if (idx >= 0 && idx < filtered.size()) {
                    selected = filtered.get(idx);
                    updateFileButtons();
                    if (doubleClick) {
                        startUpload();
                    }
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, width, height, 0xB8101216);
        graphics.fill(left, top, left + WIDTH, top + HEIGHT, BG);
        graphics.outline(left, top, WIDTH, HEIGHT, 0xFF48C4D8);
        graphics.fill(left + 1, top + 1, left + WIDTH - 1, top + 20, 0xFF151921);

        if (!targetProjector) {
            drawTab(graphics, left + 12, top + 25, 134, 17, saveTab, mouseX, mouseY);
            drawTab(graphics, left + 150, top + 25, 134, 17, !saveTab, mouseX, mouseY);
        }
    }

    private static void drawTab(
            GuiGraphicsExtractor g, int x, int y, int w, int h, boolean active, int mouseX, int mouseY) {
        boolean hover = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
        int bg = active ? 0xFF1E3240 : (hover ? 0xFF262D38 : 0xFF171B22);
        int border = active ? CYAN : (hover ? 0xFF6B8599 : BORDER);
        g.fill(x, y, x + w, y + h, bg);
        g.outline(x, y, w, h, border);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        String titleStr = targetProjector ? "Файлы чертежей (.nbt)" : "Пустой чертёж";
        graphics.text(font, Component.literal(titleStr), left + 12, top + 6, CYAN, false);

        if (!targetProjector) {
            String saveLabel = selection.isComplete() ? "● Сохранить область" : "Создать схему";
            graphics.centeredText(
                    font, Component.literal(saveLabel), left + 12 + 67, top + 30, saveTab ? 0xFFFFFFFF : MUTED);
            graphics.centeredText(
                    font,
                    Component.literal("Библиотека .nbt"),
                    left + 150 + 67,
                    top + 30,
                    !saveTab ? 0xFFFFFFFF : MUTED);
        }

        if (saveTab) {
            renderSaveTabContent(graphics);
        } else {
            renderFilesTabContent(graphics, mouseX, mouseY);
        }

        super.extractRenderState(graphics, mouseX, mouseY, delta);
    }

    private void renderSaveTabContent(GuiGraphicsExtractor graphics) {
        if (selection.isComplete()) {
            // Selection summary box
            graphics.fill(left + 12, top + 48, left + WIDTH - 12, top + 68, PANEL);
            graphics.outline(left + 12, top + 48, WIDTH - 24, 20, selection.fitsCaptureLimits() ? BORDER : 0xFFFF6655);
            String dims =
                    String.format(
                            Locale.ROOT,
                            "Выделено: %d×%d×%d (%,d бл.)",
                            selection.sizeX(),
                            selection.sizeY(),
                            selection.sizeZ(),
                            selection.volume());
            graphics.text(
                    font,
                    Component.literal(dims),
                    left + 18,
                    top + 54,
                    selection.fitsCaptureLimits() ? 0xFFB8ECFA : 0xFFFF7A6B,
                    false);

            graphics.text(font, Component.literal("Название чертежа:"), left + 12, top + 73, TEXT, false);

            String safe = safeName();
            String hint;
            int hintColor;
            if (!selection.fitsCaptureLimits()) {
                hint = "Превышен лимит (макс. 128 по оси / 524 288 бл.)";
                hintColor = 0xFFFF7A6B;
            } else if (safe.isEmpty()) {
                hint = "Введите название (буквы, цифры, пробел, _ или -)";
                hintColor = 0xFFEAC256;
            } else if (SchematicStorage.localSchematicExists(safe)) {
                hint = "Файл «" + safe + ".nbt» уже есть и будет обновлён";
                hintColor = 0xFFEAC256;
            } else {
                hint = "Сохранится в schematics/" + safe + ".nbt";
                hintColor = 0xFF66E896;
            }
            graphics.text(
                    font,
                    Component.literal(font.plainSubstrByWidth(hint, WIDTH - 24)),
                    left + 12,
                    top + 107,
                    hintColor,
                    false);

            graphics.text(
                    font,
                    Component.literal("Чертёж в руке сразу станет готовым к установке."),
                    left + 12,
                    top + 156,
                    MUTED,
                    false);
        } else {
            graphics.fill(left + 12, top + 52, left + WIDTH - 12, top + 166, PANEL);
            graphics.outline(left + 12, top + 52, WIDTH - 24, 114, BORDER);
            graphics.text(font, Component.literal("Как скопировать постройку:"), left + 22, top + 64, CYAN, false);
            graphics.text(
                    font,
                    Component.literal("1. ЛКМ по первому углу постройки (блок не сломается)"),
                    left + 22,
                    top + 84,
                    TEXT,
                    false);
            graphics.text(
                    font, Component.literal("2. ПКМ по противоположному углу"), left + 22, top + 102, TEXT, false);
            graphics.text(
                    font,
                    Component.literal("3. Ctrl + Колесо мыши — точно подвинуть грань"),
                    left + 22,
                    top + 120,
                    MUTED,
                    false);
            graphics.text(
                    font,
                    Component.literal("4. ПКМ в воздух — сохранить схему в этот чертёж"),
                    left + 22,
                    top + 138,
                    0xFFEAC256,
                    false);
        }
    }

    private void renderFilesTabContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int lx = left + LIST_X;
        int ly = listTop();
        int lh = listHeight();
        int vis = visibleRows();
        graphics.fill(lx, ly, lx + LIST_W, ly + lh, PANEL);
        graphics.outline(lx, ly, LIST_W, lh, BORDER);

        if (filtered.isEmpty()) {
            graphics.centeredText(
                    font,
                    Component.literal("В папке schematics/ пока нет файлов .nbt"),
                    lx + LIST_W / 2,
                    ly + lh / 2 - 10,
                    MUTED);
            graphics.centeredText(
                    font,
                    Component.literal("Выделите постройку Пустым чертежом (ЛКМ / ПКМ)"),
                    lx + LIST_W / 2,
                    ly + lh / 2 + 4,
                    0xFF6CE4F5);
        } else {
            boolean hasScroll = filtered.size() > vis;
            int contentW = hasScroll ? LIST_W - 7 : LIST_W - 2;
            for (int r = 0; r < vis; r++) {
                int idx = scrollOffset + r;
                if (idx >= filtered.size()) {
                    break;
                }
                SchematicStorage.LocalFileEntry entry = filtered.get(idx);
                int ry = ly + r * ROW_H;
                boolean isSel = selected != null && selected.baseName().equals(entry.baseName());
                boolean hovered = mouseX >= lx + 1 && mouseX < lx + contentW && mouseY >= ry && mouseY < ry + ROW_H;
                int bg = isSel ? 0xFF213A48 : hovered ? 0xFF1B2430 : (r % 2 == 0 ? 0xFF14181F : 0xFF181D25);
                graphics.fill(lx + 1, ry + 1, lx + contentW, ry + ROW_H - 1, bg);
                if (isSel) {
                    graphics.outline(lx + 1, ry + 1, contentW - 1, ROW_H - 2, CYAN);
                }
                String name = font.plainSubstrByWidth(entry.baseName() + ".nbt", contentW - 68);
                graphics.text(font, Component.literal(name), lx + 8, ry + 6, isSel ? 0xFFFFFFFF : TEXT, false);
                String kb = String.format(Locale.ROOT, "%.1f КБ", entry.sizeBytes() / 1024.0);
                graphics.text(font, Component.literal(kb), lx + contentW - 6 - font.width(kb), ry + 6, MUTED, false);
            }
            if (hasScroll) {
                int barX = lx + LIST_W - 5;
                graphics.fill(barX, ly + 2, barX + 3, ly + lh - 2, 0xFF202833);
                int maxScroll = filtered.size() - vis;
                int thumbH = Math.max(16, (lh - 4) * vis / filtered.size());
                int thumbY = ly + 2 + ((lh - 4 - thumbH) * scrollOffset / maxScroll);
                graphics.fill(barX, thumbY, barX + 3, thumbY + thumbH, CYAN);
            }
        }

        if (!statusText.isEmpty()) {
            graphics.text(
                    font,
                    Component.literal(font.plainSubstrByWidth(statusText, WIDTH - 24)),
                    left + 12,
                    top + 174,
                    statusColor,
                    false);
        }
    }

    @Override
    public void onClose() {
        if (minecraft == null) {
            return;
        }
        if (pushedLayer) {
            minecraft.gui.popScreenLayer();
        } else {
            minecraft.gui.setScreen(null);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
