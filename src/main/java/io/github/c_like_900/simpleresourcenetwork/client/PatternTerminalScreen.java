package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.menu.PatternTerminalMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;

/**
 * Screen for the Pattern Terminal (Стол кодирования шаблонов).
 * Supports:
 * - 81 Input Slots (9x9) with vertical scrollbar (in Processing Mode)
 * - 27 Output Slots (3x9) with vertical scrollbar (in Processing Mode)
 * - 3x3 Ghost Crafting Grid + single output (in Crafting Mode)
 * - Compact, harmonious Pattern Station panel on bottom-right
 * - Symmetrical, clean dark UI with zero overlapping text
 */
public class PatternTerminalScreen extends AbstractContainerScreen<PatternTerminalMenu> {
    private DarkButton modeBtn;
    private int inputScrollRow = 0;   // 0..6 (9 total rows - 3 visible)
    private int outputScrollRow = 0;  // 0..6 (9 total rows - 3 visible)
    private boolean isDraggingInputScroll = false;
    private boolean isDraggingOutputScroll = false;
    private boolean lastProcessingMode = false;

    public PatternTerminalScreen(PatternTerminalMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, 268, 188);
        this.inventoryLabelX = 8;
        this.inventoryLabelY = 87;
    }

    @Override
    protected void init() {
        super.init();
        int x = this.leftPos;
        int y = this.topPos;

        this.lastProcessingMode = this.menu.isProcessingMode();

        // Mode button: toggle between Crafting and Processing (in header bar)
        modeBtn = this.addRenderableWidget(DarkButton.builder(getModeText(), b -> sendButton(2))
                .bounds(x + 160, y + 2, 104, 13).build());

        // Button: Encode Pattern (id 0) - directly under pattern slots
        this.addRenderableWidget(DarkButton.builder(Component.literal("Записать"), b -> sendButton(0))
                .bounds(x + 182, y + 127, 74, 20).build());

        // Button: Clear Grid (id 1) - directly under encode button
        this.addRenderableWidget(DarkButton.builder(Component.literal("Очистить"), b -> sendButton(1))
                .bounds(x + 182, y + 153, 74, 20).build());

        if (this.menu.isUniversal()) {
            io.github.c_like_900.simpleresourcenetwork.client.gui.UniversalTerminalTabs.addTabs(
                    this::addRenderableWidget, this.leftPos, this.topPos,
                    io.github.c_like_900.simpleresourcenetwork.client.gui.UniversalTerminalTabs.MODE_PATTERN
            );
        }

        updateSlotPositions();
    }

    private Component getModeText() {
        return this.menu.isProcessingMode() ? Component.literal("⚙ Обработка") : Component.literal("⚒ Верстак");
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        boolean currentMode = this.menu.isProcessingMode();
        if (currentMode != lastProcessingMode) {
            lastProcessingMode = currentMode;
            if (modeBtn != null) {
                modeBtn.setMessage(getModeText());
            }
            updateSlotPositions();
        }
    }

    private void updateSlotPositions() {
        boolean isProcessing = this.menu.isProcessingMode();
        if (isProcessing) {
            // Inputs: 81 slots (0..80) -> 9 columns x 9 rows
            for (int i = 0; i < 81; i++) {
                int row = i / 9;
                int col = i % 9;
                if (row >= inputScrollRow && row < inputScrollRow + 3) {
                    int vRow = row - inputScrollRow;
                    SlotPositioner.setSlotPosition(this.menu.slots.get(i), 8 + col * 18, 22 + vRow * 18);
                } else {
                    SlotPositioner.setSlotPosition(this.menu.slots.get(i), -2000, -2000);
                }
            }

            // Outputs: 27 slots (81..107) -> 3 columns x 9 rows
            for (int i = 0; i < 27; i++) {
                int row = i / 3;
                int col = i % 3;
                if (row >= outputScrollRow && row < outputScrollRow + 3) {
                    int vRow = row - outputScrollRow;
                    SlotPositioner.setSlotPosition(this.menu.slots.get(81 + i), 199 + col * 18, 22 + vRow * 18);
                } else {
                    SlotPositioner.setSlotPosition(this.menu.slots.get(81 + i), -2000, -2000);
                }
            }
        } else {
            // Crafting mode: 3x3 matrix (slots 0..8) centered at x=76, y=22
            for (int i = 0; i < 9; i++) {
                int row = i / 3;
                int col = i % 3;
                SlotPositioner.setSlotPosition(this.menu.slots.get(i), 76 + col * 18, 22 + row * 18);
            }
            // Hide remaining input ghost slots
            for (int i = 9; i < 81; i++) {
                SlotPositioner.setSlotPosition(this.menu.slots.get(i), -2000, -2000);
            }

            // Single craft output: slot 81 placed at x=166, y=40
            SlotPositioner.setSlotPosition(this.menu.slots.get(81), 166, 40);
            // Hide remaining output ghost slots
            for (int i = 1; i < 27; i++) {
                SlotPositioner.setSlotPosition(this.menu.slots.get(81 + i), -2000, -2000);
            }
        }
    }

    private void sendButton(int buttonId) {
        if (this.minecraft != null && this.minecraft.gameMode != null) {
            this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, buttonId);
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (this.menu.isProcessingMode()) {
            int relX = (int) mouseX - this.leftPos;
            int relY = (int) mouseY - this.topPos;

            // Over input slots & scrollbar area (x: 8..180, y: 22..76)
            if (relX >= 8 && relX <= 180 && relY >= 22 && relY <= 76) {
                if (scrollY > 0 && inputScrollRow > 0) {
                    inputScrollRow--;
                    updateSlotPositions();
                    return true;
                } else if (scrollY < 0 && inputScrollRow < 6) {
                    inputScrollRow++;
                    updateSlotPositions();
                    return true;
                }
            }

            // Over output slots & scrollbar area (x: 199..263, y: 22..76)
            if (relX >= 199 && relX <= 263 && relY >= 22 && relY <= 76) {
                if (scrollY > 0 && outputScrollRow > 0) {
                    outputScrollRow--;
                    updateSlotPositions();
                    return true;
                } else if (scrollY < 0 && outputScrollRow < 6) {
                    outputScrollRow++;
                    updateSlotPositions();
                    return true;
                }
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0 && this.menu.isProcessingMode()) {
            double mouseX = event.x();
            double mouseY = event.y();
            int relX = (int) mouseX - this.leftPos;
            int relY = (int) mouseY - this.topPos;

            // Input scrollbar track (x: 172..179, y: 22..76)
            if (relX >= 172 && relX <= 180 && relY >= 22 && relY <= 76) {
                this.isDraggingInputScroll = true;
                float pct = Mth.clamp((float) (relY - 22 - 8) / 38.0f, 0.0f, 1.0f);
                this.inputScrollRow = Math.round(pct * 6);
                updateSlotPositions();
                return true;
            }

            // Output scrollbar track (x: 255..262, y: 22..76)
            if (relX >= 254 && relX <= 263 && relY >= 22 && relY <= 76) {
                this.isDraggingOutputScroll = true;
                float pct = Mth.clamp((float) (relY - 22 - 8) / 38.0f, 0.0f, 1.0f);
                this.outputScrollRow = Math.round(pct * 6);
                updateSlotPositions();
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (this.isDraggingInputScroll) {
            int relY = (int) event.y() - this.topPos;
            float pct = Mth.clamp((float) (relY - 22 - 8) / 38.0f, 0.0f, 1.0f);
            int newRow = Math.round(pct * 6);
            if (newRow != inputScrollRow) {
                inputScrollRow = newRow;
                updateSlotPositions();
            }
            return true;
        }
        if (this.isDraggingOutputScroll) {
            int relY = (int) event.y() - this.topPos;
            float pct = Mth.clamp((float) (relY - 22 - 8) / 38.0f, 0.0f, 1.0f);
            int newRow = Math.round(pct * 6);
            if (newRow != outputScrollRow) {
                outputScrollRow = newRow;
                updateSlotPositions();
            }
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        this.isDraggingInputScroll = false;
        this.isDraggingOutputScroll = false;
        return super.mouseReleased(event);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        extractor.fillGradient(0, 0, this.width, this.height, 0xC0101010, 0xD0101010);
        int x = this.leftPos;
        int y = this.topPos;

        // Dark industrial background panel
        extractor.fill(x, y, x + imageWidth, y + imageHeight, 0xFF242220);
        extractor.outline(x, y, imageWidth, imageHeight, 0xFF886622);
        extractor.outline(x + 1, y + 1, imageWidth - 2, imageHeight - 2, 0xFF181614);

        // Header bar
        extractor.fill(x + 2, y + 2, x + imageWidth - 2, y + 16, 0xFF3D2E14);

        boolean isProcessing = this.menu.isProcessingMode();

        if (isProcessing) {
            // 81 Inputs: 9 columns x 3 visible rows (x=8, y=22)
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    int px = x + 8 + col * 18;
                    int py = y + 22 + row * 18;
                    extractor.fill(px, py, px + 18, py + 18, 0xFF181818);
                    extractor.outline(px, py, 18, 18, 0xFF554422);
                }
            }

            // Input scrollbar track (x=172, y=22, w=7, h=54)
            extractor.fill(x + 172, y + 22, x + 179, y + 76, 0xFF141414);
            extractor.outline(x + 172, y + 22, 7, 54, 0xFF333333);
            int inThumbY = y + 22 + (int) ((inputScrollRow / 6.0f) * 38);
            extractor.fill(x + 173, inThumbY + 1, x + 178, inThumbY + 15, 0xFF886622);
            extractor.outline(x + 173, inThumbY + 1, 5, 14, 0xFFFFAA00);

            // Crafting / Processing Arrow
            extractor.text(this.font, Component.literal("➔"), x + 185, y + 44, 0xFFFFAA00, false);

            // 27 Outputs: 3 columns x 3 visible rows (x=199, y=22)
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 3; col++) {
                    int px = x + 199 + col * 18;
                    int py = y + 22 + row * 18;
                    extractor.fill(px, py, px + 18, py + 18, 0xFF1C1A16);
                    extractor.outline(px, py, 18, 18, 0xFF00E5FF);
                }
            }

            // Output scrollbar track (x=255, y=22, w=7, h=54)
            extractor.fill(x + 255, y + 22, x + 262, y + 76, 0xFF141414);
            extractor.outline(x + 255, y + 22, 7, 54, 0xFF333333);
            int outThumbY = y + 22 + (int) ((outputScrollRow / 6.0f) * 38);
            extractor.fill(x + 256, outThumbY + 1, x + 261, outThumbY + 15, 0xFF008899);
            extractor.outline(x + 256, outThumbY + 1, 5, 14, 0xFF00E5FF);

        } else {
            // Crafting mode: 3x3 Ghost Crafting Grid backdrop centered at x=76, y=22
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 3; col++) {
                    int px = x + 76 + col * 18;
                    int py = y + 22 + row * 18;
                    extractor.fill(px, py, px + 18, py + 18, 0xFF181818);
                    extractor.outline(px, py, 18, 18, 0xFF554422);
                }
            }

            // Crafting Arrow centered
            extractor.text(this.font, Component.literal("➔"), x + 142, y + 44, 0xFFFFAA00, false);

            // Single Output Preview Slot (centered at x=166, y=40)
            extractor.fill(x + 166, y + 40, x + 184, y + 58, 0xFF1C1A16);
            extractor.outline(x + 166, y + 40, 18, 18, 0xFFFFB300);
        }

        // Bottom Right: Pattern Station Panel (x=178, y=95, w=82, h=84)
        extractor.fill(x + 178, y + 95, x + 260, y + 179, 0xFF1D1B19);
        extractor.outline(x + 178, y + 95, 82, 84, 0xFF3D2E14);

        // Blank Pattern Input Slot (box at x=192, y=101)
        extractor.fill(x + 192, y + 101, x + 210, y + 119, 0xFF181818);
        extractor.outline(x + 192, y + 101, 18, 18, 0xFF777777);

        // Arrow between blank and encoded pattern
        extractor.text(this.font, Component.literal("➔"), x + 214, y + 106, 0xFF888888, false);

        // Encoded Pattern Output Slot (box at x=228, y=101)
        extractor.fill(x + 228, y + 101, x + 246, y + 119, 0xFF181818);
        extractor.outline(x + 228, y + 101, 18, 18, 0xFFCC8800);

        // Player Inventory backdrop (3 rows x 9 cols at x=8, y=99)
        int startX = x + 8;
        int startY = y + 99;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int px = startX + col * 18;
                int py = startY + row * 18;
                extractor.fill(px, py, px + 18, py + 18, 0xFF1E1E1E);
                extractor.outline(px, py, 18, 18, 0xFF444444);
            }
        }

        // Hotbar backdrop (1 row x 9 cols at x=8, y=161)
        int hotbarY = y + 161;
        for (int col = 0; col < 9; col++) {
            int px = startX + col * 18;
            extractor.fill(px, hotbarY, px + 18, hotbarY + 18, 0xFF1E1E1E);
            extractor.outline(px, hotbarY, 18, 18, 0xFF555555);
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
        extractor.text(this.font, this.title, 8, 5, 0xFFFFCC33, false);
        extractor.text(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0xFF888888, false);
        extractor.text(this.font, Component.literal("Шаблон"), 180, 87, 0xFFAAAAAA, false);
    }
}
