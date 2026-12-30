package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.autocraft.AutocraftTreeLayout;
import io.github.c_like_900.simpleresourcenetwork.autocraft.PinCraftHudPayload;
import io.github.c_like_900.simpleresourcenetwork.autocraft.client.AutocraftHudOverlay;
import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.client.gui.WirelessTerminalTabs;
import io.github.c_like_900.simpleresourcenetwork.filter.TerminalSearch;
import io.github.c_like_900.simpleresourcenetwork.menu.AutocraftTerminalMenu;
import io.github.c_like_900.simpleresourcenetwork.network.payload.ActiveCraftRecord;
import io.github.c_like_900.simpleresourcenetwork.network.payload.CancelCraftPayload;
import io.github.c_like_900.simpleresourcenetwork.network.payload.CraftResourceRecord;
import io.github.c_like_900.simpleresourcenetwork.network.payload.UpdateStockKeepRulePayload;
import io.github.c_like_900.simpleresourcenetwork.stock.StockKeepEntryView;
import io.github.c_like_900.simpleresourcenetwork.stock.StockKeepRule;
import io.github.c_like_900.simpleresourcenetwork.topology.client.NetworkWaypointRenderer;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import org.jetbrains.annotations.Nullable;

import java.util.*;

/**
 * Screen for the Autocraft Terminal (Монитор автокрафта) with two integrated pages:
 *
 * <ul>
 *   <li><b>Заказы</b> — live active/queued crafting orders, sub-steps, and taken resources.
 *   <li><b>Автозапас</b> — per-item automatic stock-keeping ({@code Мин / Макс}) unlocked via the Controller's
 *       Autocraft branch.
 * </ul>
 */
public class AutocraftTerminalScreen extends AbstractContainerScreen<AutocraftTerminalMenu> {

    private static final int COLOR_PANEL = 0xFF2A2A2E;
    private static final int COLOR_PANEL_BORDER = 0xFF4A4A52;
    private static final int COLOR_SUBPANEL = 0xFF141417;
    private static final int COLOR_SUBPANEL_BORDER = 0xFF35353C;
    private static final int COLOR_HEADING = 0xFFFFAA00;
    private static final int COLOR_PROGRESS_TEXT = 0xFFFFCC33;
    private static final int COLOR_SCROLL_TRACK = 0xFF101012;
    private static final int COLOR_SCROLL_THUMB = 0xFF666675;
    private static final int COLOR_ROW_HOVER = 0xFF222228;
    private static final int COLOR_ROW_EVEN = 0xFF17171C;
    private static final int COLOR_ROW_ODD = 0xFF141418;

    private static final int ORDER_ROW_HEIGHT = 22;
    private static final int DETAIL_ROW_HEIGHT = 19;
    private static final int STOCK_ROW_HEIGHT = 25;

    private static final int SCREEN_WIDTH = 310;
    private static final int SCREEN_HEIGHT = 224;

    private static final int VISIBLE_ORDERS = 8;
    private static final int VISIBLE_STEPS = 9;
    private static final int VISIBLE_RESOURCES = 9;
    private static final int VISIBLE_STOCK_ROWS = 7;

    private static final int KEY_ESCAPE = 256;
    private static final int KEY_ENTER = 257;
    private static final int KEY_KP_ENTER = 335;

    private boolean stockPage;
    private boolean treeView;
    private float treePanX;
    private float treePanY;
    private float treeZoom = 1.0f;
    private boolean draggingTree;
    private double treeDragStartX;
    private double treeDragStartY;
    private boolean treeDidDrag;
    private int orderScrollOffset = 0;
    private int craftsScrollOffset = 0;
    private int resourcesScrollOffset = 0;
    private int selectedJobId = -1;

    // Stock Keeper page state
    private int stockScrollOffset = 0;
    private boolean onlyActiveRules = false;
    private ItemStack selectedStockItem = ItemStack.EMPTY;
    private boolean draftEnabled = false;
    private boolean draftDirty = false;
    private EditBox stockSearchBox;
    private EditBox minAmountBox;
    private EditBox maxAmountBox;
    private DarkButton stockToggleButton;
    private DarkButton stockSaveButton;
    private DarkButton stockResetButton;
    private final List<DarkButton> stockStepperButtons = new ArrayList<>();

    public record ItemKey(ItemStack stack) {
        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }
            if (o == null || getClass() != o.getClass()) {
                return false;
            }
            ItemKey itemKey = (ItemKey) o;
            return ItemStack.isSameItemSameComponents(stack, itemKey.stack);
        }

        @Override
        public int hashCode() {
            return ItemStack.hashItemAndComponents(stack);
        }
    }

    public static class JobGroup {
        public final int jobId;
        public final ItemStack rootOutput;
        public final int rootTotal;
        public final int rootRemaining;
        public final BlockPos primaryCrafterPos;
        public final List<ActiveCraftRecord> steps = new ArrayList<>();

        public JobGroup(int jobId, ItemStack rootOutput, int rootTotal, int rootRemaining, BlockPos primaryCrafterPos) {
            this.jobId = jobId;
            this.rootOutput = rootOutput;
            this.rootTotal = rootTotal;
            this.rootRemaining = rootRemaining;
            this.primaryCrafterPos = primaryCrafterPos;
        }
    }

    public static class AggregatedStep {
        public final ItemStack item;
        public final BlockPos crafterPos;
        public int remaining;
        public int total;
        public int status;
        public int progress;
        public int speedDelay;
        public boolean isSubCraft;

        public AggregatedStep(
                ItemStack item,
                BlockPos crafterPos,
                int remaining,
                int total,
                int status,
                int progress,
                int speedDelay,
                boolean isSubCraft) {
            this.item = item;
            this.crafterPos = crafterPos;
            this.remaining = remaining;
            this.total = total;
            this.status = status;
            this.progress = progress;
            this.speedDelay = speedDelay;
            this.isSubCraft = isSubCraft;
        }
    }

    public AutocraftTerminalScreen(AutocraftTerminalMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, Component.literal("Монитор автокрафта"), SCREEN_WIDTH, SCREEN_HEIGHT);
        this.stockPage = menu.isInitialStockPage();
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top) {
        return super.hasClickedOutside(mouseX, mouseY, left, top)
                && (!menu.isWireless()
                        || !WirelessTerminalTabs.containsColumn(mouseX, mouseY, left + imageWidth, top, imageHeight));
    }

    @Override
    protected void init() {
        ScreenHelper.setImageHeight(this, SCREEN_HEIGHT);
        super.init();
        if (menu.isWireless()) {
            leftPos = WirelessTerminalTabs.centeredLeft(width, imageWidth);
            WirelessTerminalTabs.add(
                    b -> addRenderableWidget(b),
                    menu.containerId,
                    leftPos + imageWidth,
                    topPos,
                    imageHeight,
                    2,
                    menu.getTerminalData());
        }

        stockStepperButtons.clear();

        // Stock Keeper search box (inside Left Panel)
        stockSearchBox =
                addRenderableWidget(
                        new EditBox(
                                this.font, leftPos + 10, topPos + 22, 142, 12, Component.literal("Поиск шаблонов")));
        stockSearchBox.setMaxLength(64);
        stockSearchBox.setBordered(true);
        stockSearchBox.setHint(Component.literal("Поиск…"));
        stockSearchBox.setResponder(text -> stockScrollOffset = 0);

        // Min & Max numeric boxes (inside Right Editor Panel)
        minAmountBox =
                addRenderableWidget(
                        new EditBox(this.font, leftPos + 232, topPos + 74, 65, 13, Component.literal("Мин")));
        minAmountBox.setMaxLength(7);
        minAmountBox.setResponder(text -> draftDirty = true);

        maxAmountBox =
                addRenderableWidget(
                        new EditBox(this.font, leftPos + 232, topPos + 111, 65, 13, Component.literal("Макс")));
        maxAmountBox.setMaxLength(7);
        maxAmountBox.setResponder(text -> draftDirty = true);

        int[] deltas = {-64, -16, 16, 64};
        String[] labels = {"-64", "-16", "+16", "+64"};
        for (int i = 0; i < deltas.length; i++) {
            int delta = deltas[i];
            DarkButton minStep =
                    addRenderableWidget(
                            DarkButton.builder(
                                            Component.literal(labels[i]),
                                            b -> adjustBoxValue(minAmountBox, delta, true))
                                    .bounds(leftPos + 164 + i * 34, topPos + 90, 32, 13)
                                    .build());
            stockStepperButtons.add(minStep);

            DarkButton maxStep =
                    addRenderableWidget(
                            DarkButton.builder(
                                            Component.literal(labels[i]),
                                            b -> adjustBoxValue(maxAmountBox, delta, false))
                                    .bounds(leftPos + 164 + i * 34, topPos + 127, 32, 13)
                                    .build());
            stockStepperButtons.add(maxStep);
        }

        stockToggleButton =
                addRenderableWidget(
                        DarkButton.builder(Component.literal("Автозапас: ВЫКЛ"), b -> toggleAndSaveSelectedRule())
                                .bounds(leftPos + 164, topPos + 168, 134, 16)
                                .build());

        stockSaveButton =
                addRenderableWidget(
                        DarkButton.builder(Component.literal("Сохранить"), b -> saveSelectedRule(draftEnabled))
                                .bounds(leftPos + 164, topPos + 189, 82, 18)
                                .build());
        stockSaveButton.setTooltip(
                Tooltip.create(Component.literal("Применить заданные пороги Мин и Макс для выбранного предмета")));

        stockResetButton =
                addRenderableWidget(
                        DarkButton.builder(Component.literal("Сброс"), b -> removeSelectedRule())
                                .bounds(leftPos + 249, topPos + 189, 49, 18)
                                .build());
        stockResetButton.setTooltip(Tooltip.create(Component.literal("Удалить правило автозапаса для этого предмета")));

        updateStockWidgetsVisibility();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (stockPage) {
            syncSelectedEntryFromServer();
        }
        updateStockWidgetsVisibility();
    }

    private void updateStockWidgetsVisibility() {
        boolean showStock = stockPage && menu.isStockKeeperUnlocked();
        List<StockKeepEntryView> entries = showStock ? filteredStockEntries() : List.of();
        StockKeepEntryView selected = showStock ? resolveSelectedStockEntry(entries) : null;
        boolean showEditor = showStock && selected != null;

        if (stockSearchBox != null) {
            stockSearchBox.visible = showStock;
            stockSearchBox.active = showStock;
            if (!showStock) {
                stockSearchBox.setFocused(false);
            }
        }
        if (minAmountBox != null) {
            minAmountBox.visible = showEditor;
            minAmountBox.active = showEditor;
            if (!showEditor) {
                minAmountBox.setFocused(false);
            }
        }
        if (maxAmountBox != null) {
            maxAmountBox.visible = showEditor;
            maxAmountBox.active = showEditor;
            if (!showEditor) {
                maxAmountBox.setFocused(false);
            }
        }
        for (DarkButton btn : stockStepperButtons) {
            btn.visible = showEditor;
            btn.active = showEditor;
        }
        if (stockToggleButton != null) {
            stockToggleButton.visible = showEditor;
            stockToggleButton.active = showEditor;
            stockToggleButton.setMessage(
                    Component.literal(draftEnabled ? "Автозапас: ВКЛ" : "Автозапас: ВЫКЛ")
                            .withStyle(draftEnabled ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        }
        if (stockSaveButton != null) {
            stockSaveButton.visible = showEditor;
            stockSaveButton.active = showEditor && parseBox(maxAmountBox, 0) > 0;
        }
        if (stockResetButton != null) {
            stockResetButton.visible = showEditor;
            stockResetButton.active = showEditor && selected != null && selected.isConfigured();
        }
    }

    private void adjustBoxValue(EditBox box, int delta, boolean isMin) {
        int current = parseBox(box, 0);
        int updated = Math.clamp(current + delta, isMin ? 0 : 1, StockKeepRule.MAX_AMOUNT);
        box.setValue(Integer.toString(updated));
        if (isMin) {
            int max = parseBox(maxAmountBox, 0);
            if (max < Math.max(1, updated)) {
                maxAmountBox.setValue(Integer.toString(Math.max(1, updated)));
            }
        } else {
            int min = parseBox(minAmountBox, 0);
            if (min > updated) {
                minAmountBox.setValue(Integer.toString(updated));
            }
        }
        draftDirty = true;
    }

    private void toggleAndSaveSelectedRule() {
        StockKeepEntryView selected = resolveSelectedStockEntry(filteredStockEntries());
        if (selected == null) {
            return;
        }
        boolean nextEnabled = !draftEnabled;
        int min = parseBox(minAmountBox, 0);
        int max = parseBox(maxAmountBox, 0);
        if (nextEnabled && max <= 0) {
            min = 64;
            max = 128;
            minAmountBox.setValue(Integer.toString(min));
            maxAmountBox.setValue(Integer.toString(max));
        }
        draftEnabled = nextEnabled;
        saveSelectedRule(nextEnabled);
    }

    private void saveSelectedRule(boolean enabled) {
        StockKeepEntryView selected = resolveSelectedStockEntry(filteredStockEntries());
        if (selected == null) {
            return;
        }
        int min = Math.clamp(parseBox(minAmountBox, 0), 0, StockKeepRule.MAX_AMOUNT);
        int max = Math.clamp(parseBox(maxAmountBox, Math.max(1, min)), Math.max(1, min), StockKeepRule.MAX_AMOUNT);
        minAmountBox.setValue(Integer.toString(min));
        maxAmountBox.setValue(Integer.toString(max));
        draftEnabled = enabled;
        draftDirty = false;
        ClientPacketDistributor.sendToServer(
                new UpdateStockKeepRulePayload(menu.containerId, selected.item(), min, max, enabled, false));
        playClickSound(1.1F);
    }

    private void removeSelectedRule() {
        StockKeepEntryView selected = resolveSelectedStockEntry(filteredStockEntries());
        if (selected == null) {
            return;
        }
        draftEnabled = false;
        draftDirty = false;
        minAmountBox.setValue("0");
        maxAmountBox.setValue("0");
        ClientPacketDistributor.sendToServer(
                new UpdateStockKeepRulePayload(menu.containerId, selected.item(), 0, 1, false, true));
        playClickSound(0.9F);
    }

    private static int parseBox(@Nullable EditBox box, int fallback) {
        if (box == null) {
            return fallback;
        }
        String raw = box.getValue().trim();
        if (raw.isEmpty()) {
            return fallback;
        }
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private List<StockKeepEntryView> filteredStockEntries() {
        List<StockKeepEntryView> all = menu.getStockEntries();
        String query = stockSearchBox != null ? stockSearchBox.getValue().trim() : "";
        List<StockKeepEntryView> out = new ArrayList<>(all.size());
        for (StockKeepEntryView entry : all) {
            if (onlyActiveRules && !entry.enabled()) {
                continue;
            }
            if (!query.isEmpty() && !TerminalSearch.matches(entry.item(), query)) {
                continue;
            }
            out.add(entry);
        }
        return out;
    }

    private @Nullable StockKeepEntryView resolveSelectedStockEntry(List<StockKeepEntryView> entries) {
        if (entries.isEmpty()) {
            return null;
        }
        if (!selectedStockItem.isEmpty()) {
            for (StockKeepEntryView entry : entries) {
                if (ItemStack.isSameItemSameComponents(entry.item(), selectedStockItem)) {
                    return entry;
                }
            }
        }
        StockKeepEntryView first = entries.getFirst();
        selectStockEntry(first);
        return first;
    }

    private void selectStockEntry(StockKeepEntryView entry) {
        selectedStockItem = entry.item().copyWithCount(1);
        draftEnabled = entry.enabled();
        draftDirty = false;
        if (minAmountBox != null) {
            minAmountBox.setValue(Integer.toString(entry.isConfigured() ? entry.minAmount() : 64));
        }
        if (maxAmountBox != null) {
            maxAmountBox.setValue(Integer.toString(entry.isConfigured() ? entry.maxAmount() : 128));
        }
    }

    private void syncSelectedEntryFromServer() {
        if (draftDirty || selectedStockItem.isEmpty()) {
            return;
        }
        for (StockKeepEntryView entry : menu.getStockEntries()) {
            if (ItemStack.isSameItemSameComponents(entry.item(), selectedStockItem)) {
                draftEnabled = entry.enabled();
                if (minAmountBox != null && !minAmountBox.isFocused()) {
                    minAmountBox.setValue(Integer.toString(entry.isConfigured() ? entry.minAmount() : 64));
                }
                if (maxAmountBox != null && !maxAmountBox.isFocused()) {
                    maxAmountBox.setValue(Integer.toString(entry.isConfigured() ? entry.maxAmount() : 128));
                }
                return;
            }
        }
    }

    private void playClickSound(float pitch) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, pitch));
    }

    private List<JobGroup> groupJobs(List<ActiveCraftRecord> records) {
        Map<Integer, JobGroup> map = new LinkedHashMap<>();
        for (ActiveCraftRecord record : records) {
            JobGroup group =
                    map.computeIfAbsent(
                            record.jobId(),
                            id ->
                                    new JobGroup(
                                            id,
                                            record.rootOutput(),
                                            record.rootTotal(),
                                            record.rootRemaining(),
                                            record.crafterPos()));
            group.steps.add(record);
        }
        return new ArrayList<>(map.values());
    }

    private JobGroup getSelectedGroup(List<JobGroup> groups) {
        if (groups.isEmpty()) {
            selectedJobId = -1;
            return null;
        }
        for (JobGroup group : groups) {
            if (group.jobId == selectedJobId) {
                return group;
            }
        }
        JobGroup first = groups.get(0);
        selectedJobId = first.jobId;
        craftsScrollOffset = 0;
        resourcesScrollOffset = 0;
        return first;
    }

    private List<AggregatedStep> aggregateSteps(JobGroup group) {
        if (group == null) {
            return Collections.emptyList();
        }
        Map<ItemKey, AggregatedStep> stepMap = new LinkedHashMap<>();
        for (ActiveCraftRecord record : group.steps) {
            ItemKey key = new ItemKey(record.currentStepOutput());
            int remaining = record.isSubCraft() ? record.stepRemaining() : record.rootRemaining();
            int total = record.isSubCraft() ? record.stepTotal() : record.rootTotal();
            AggregatedStep aggregatedStep = stepMap.get(key);
            if (aggregatedStep == null) {
                stepMap.put(
                        key,
                        new AggregatedStep(
                                record.currentStepOutput().copy(),
                                record.crafterPos(),
                                remaining,
                                total,
                                record.status(),
                                record.progress(),
                                record.speedDelay(),
                                record.isSubCraft()));
            } else {
                aggregatedStep.remaining += remaining;
                aggregatedStep.total += total;
                if (record.status() == ActiveCraftRecord.STATUS_ACTIVE) {
                    aggregatedStep.status = ActiveCraftRecord.STATUS_ACTIVE;
                    aggregatedStep.progress = record.progress();
                    aggregatedStep.speedDelay = record.speedDelay();
                } else if (aggregatedStep.status != ActiveCraftRecord.STATUS_ACTIVE
                        && record.status() == ActiveCraftRecord.STATUS_PROCESSING_MACHINE) {
                    aggregatedStep.status = ActiveCraftRecord.STATUS_PROCESSING_MACHINE;
                } else if (aggregatedStep.status == ActiveCraftRecord.STATUS_QUEUED
                        && record.status() == ActiveCraftRecord.STATUS_WAITING_RESOURCES) {
                    aggregatedStep.status = ActiveCraftRecord.STATUS_WAITING_RESOURCES;
                }
            }
        }

        List<AggregatedStep> sortedSteps = new ArrayList<>(stepMap.values());
        sortedSteps.sort(
                (first, second) -> {
                    boolean firstIsRoot = ItemStack.isSameItemSameComponents(first.item, group.rootOutput);
                    boolean secondIsRoot = ItemStack.isSameItemSameComponents(second.item, group.rootOutput);
                    if (firstIsRoot && !secondIsRoot) {
                        return -1;
                    }
                    if (!firstIsRoot && secondIsRoot) {
                        return 1;
                    }
                    return Integer.compare(stepStatusPriority(first.status), stepStatusPriority(second.status));
                });
        return sortedSteps;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        EditBox focused = focusedEditBox();
        if (focused != null) {
            if (event.key() == KEY_ESCAPE) {
                focused.setFocused(false);
                return true;
            }
            if ((event.key() == KEY_ENTER || event.key() == KEY_KP_ENTER) && focused != stockSearchBox) {
                saveSelectedRule(draftEnabled);
                focused.setFocused(false);
                return true;
            }
            focused.keyPressed(event);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        EditBox focused = focusedEditBox();
        if (focused != null) {
            if ((focused == minAmountBox || focused == maxAmountBox) && !Character.isDigit(event.codepoint())) {
                return true;
            }
            return focused.charTyped(event);
        }
        return super.charTyped(event);
    }

    private @Nullable EditBox focusedEditBox() {
        if (stockSearchBox != null && stockSearchBox.visible && stockSearchBox.isFocused()) {
            return stockSearchBox;
        }
        if (minAmountBox != null && minAmountBox.visible && minAmountBox.isFocused()) {
            return minAmountBox;
        }
        if (maxAmountBox != null && maxAmountBox.visible && maxAmountBox.isFocused()) {
            return maxAmountBox;
        }
        return null;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int relX = (int) (mouseX - this.leftPos);
        int relY = (int) (mouseY - this.topPos);

        if (stockPage) {
            if (menu.isStockKeeperUnlocked() && relX >= 7 && relX <= 155 && relY >= 36 && relY <= 217) {
                int max = Math.max(0, filteredStockEntries().size() - VISIBLE_STOCK_ROWS);
                if (scrollY > 0) {
                    stockScrollOffset = Math.max(0, stockScrollOffset - 1);
                    return true;
                } else if (scrollY < 0) {
                    stockScrollOffset = Math.min(max, stockScrollOffset + 1);
                    return true;
                }
            }
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }

        if (relY >= 19 && relY <= 220) {
            List<JobGroup> groups = groupJobs(this.menu.getActiveJobs());
            JobGroup selected = getSelectedGroup(groups);

            if (relX >= 7 && relX <= 123) {
                int max = Math.max(0, groups.size() - VISIBLE_ORDERS);
                if (scrollY > 0) {
                    orderScrollOffset = Math.max(0, orderScrollOffset - 1);
                    return true;
                } else if (scrollY < 0) {
                    orderScrollOffset = Math.min(max, orderScrollOffset + 1);
                    return true;
                }
            }

            if (treeView && relX >= 126 && relX <= 305 && selected != null) {
                float factor = scrollY > 0 ? 1.12f : (1.0f / 1.12f);
                treeZoom = Math.clamp(treeZoom * factor, 0.60f, 1.60f);
                return true;
            }

            if (relX >= 126 && relX <= 214 && selected != null) {
                List<AggregatedStep> steps = aggregateSteps(selected);
                int max = Math.max(0, steps.size() - VISIBLE_STEPS);
                if (scrollY > 0) {
                    craftsScrollOffset = Math.max(0, craftsScrollOffset - 1);
                    return true;
                } else if (scrollY < 0) {
                    craftsScrollOffset = Math.min(max, craftsScrollOffset + 1);
                    return true;
                }
            }

            if (relX >= 215 && relX <= 305 && selected != null) {
                List<CraftResourceRecord> resource = this.menu.getResourcesForJob(selected.jobId);
                int max = Math.max(0, resource.size() - VISIBLE_RESOURCES);
                if (scrollY > 0) {
                    resourcesScrollOffset = Math.max(0, resourcesScrollOffset - 1);
                    return true;
                } else if (scrollY < 0) {
                    resourcesScrollOffset = Math.min(max, resourcesScrollOffset + 1);
                    return true;
                }
            }
        }

        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();

        if (event.button() == 0) {
            int x = this.leftPos;
            int y = this.topPos;

            // Back to Grid button when opened from stationary GridBlock
            if (menu.hasReturnGrid() && inside(mouseX, mouseY, x + 6, y + 4, 16, 12)) {
                if (minecraft != null && minecraft.gameMode != null) {
                    minecraft.gameMode.handleInventoryButtonClick(
                            menu.containerId, AutocraftTerminalMenu.RETURN_TO_GRID_BUTTON);
                }
                playClickSound(1.0F);
                return true;
            }

            int tabStartX = menu.hasReturnGrid() ? x + 24 : x + 7;
            // Tab 0: Заказы
            if (inside(mouseX, mouseY, tabStartX, y + 4, 72, 12)) {
                if (stockPage) {
                    stockPage = false;
                    updateStockWidgetsVisibility();
                    playClickSound(1.05F);
                }
                return true;
            }
            // Tab 1: Автозапас
            if (inside(mouseX, mouseY, tabStartX + 74, y + 4, 92, 12)) {
                if (!stockPage) {
                    stockPage = true;
                    updateStockWidgetsVisibility();
                    playClickSound(1.05F);
                }
                return true;
            }

            if (stockPage) {
                // Header active-only filter toggle
                if (menu.isStockKeeperUnlocked() && inside(mouseX, mouseY, x + 239, y + 4, 64, 12)) {
                    onlyActiveRules = !onlyActiveRules;
                    stockScrollOffset = 0;
                    playClickSound(1.0F);
                    return true;
                }

                // Stock list row selection
                if (menu.isStockKeeperUnlocked()) {
                    List<StockKeepEntryView> entries = filteredStockEntries();
                    int maxScroll = Math.max(0, entries.size() - VISIBLE_STOCK_ROWS);
                    int firstIndex = Math.min(stockScrollOffset, maxScroll);
                    int listY = y + 37;
                    for (int i = 0; i < VISIBLE_STOCK_ROWS; i++) {
                        int idx = firstIndex + i;
                        if (idx >= entries.size()) {
                            break;
                        }
                        int rowX = x + 9;
                        int rowY = listY + i * STOCK_ROW_HEIGHT;
                        int rowW = 144 - (maxScroll > 0 ? 5 : 0);
                        if (inside(mouseX, mouseY, rowX, rowY, rowW, STOCK_ROW_HEIGHT - 1)) {
                            selectStockEntry(entries.get(idx));
                            updateStockWidgetsVisibility();
                            playClickSound(1.15F);
                            return true;
                        }
                    }
                }

                return super.mouseClicked(event, doubleClick);
            }

            // Orders Tab: Top Bar Cancel All Button
            if (inside(mouseX, mouseY, x + 226, y + 4, 76, 12)) {
                ClientPacketDistributor.sendToServer(new CancelCraftPayload(menu.containerId, -1, BlockPos.ZERO));
                playClickSound(1.0F);
                return true;
            }

            // Orders Tab: Right header view toggle (Список | Дерево) & HUD Pin button (★)
            List<JobGroup> groups = groupJobs(this.menu.getActiveJobs());
            JobGroup curSelected = getSelectedGroup(groups);
            if (curSelected != null && inside(mouseX, mouseY, x + 216, y + 20, 34, 11)) {
                treeView = false;
                playClickSound(1.05F);
                return true;
            }
            if (curSelected != null && inside(mouseX, mouseY, x + 251, y + 20, 34, 11)) {
                treeView = true;
                treePanX = 0f;
                treePanY = 0f;
                treeZoom = 1.0f;
                playClickSound(1.05F);
                return true;
            }
            if (curSelected != null && inside(mouseX, mouseY, x + 286, y + 20, 15, 11)) {
                boolean nextPin = !AutocraftHudOverlay.isPinned(curSelected.jobId);
                ClientPacketDistributor.sendToServer(
                        new PinCraftHudPayload(menu.containerId, curSelected.jobId, nextPin));
                playClickSound(nextPin ? 1.25F : 0.9F);
                return true;
            }

            // Orders Tab: Interactive Dependency Tree drag start
            if (treeView && curSelected != null && inside(mouseX, mouseY, x + 128, y + 33, 173, 182)) {
                draggingTree = true;
                treeDragStartX = mouseX;
                treeDragStartY = mouseY;
                treeDidDrag = false;
                return true;
            }

            // Orders Tab: Left Window row selection & Cancel button
            int orderListY = y + 33;
            int maxOrderScroll = Math.max(0, groups.size() - VISIBLE_ORDERS);
            int firstOrderIndex = Math.min(orderScrollOffset, maxOrderScroll);

            for (int i = 0; i < VISIBLE_ORDERS; i++) {
                int index = firstOrderIndex + i;
                if (index >= groups.size()) {
                    break;
                }
                JobGroup group = groups.get(index);
                int rowY = orderListY + i * ORDER_ROW_HEIGHT;
                int rowX = x + 9;
                int rowWidth = 105;
                int rowHeight = 21;

                if (inside(mouseX, mouseY, rowX, rowY, rowWidth, rowHeight)) {
                    int cancelButtonWidth = 13;
                    int cancelButtonHeight = 15;
                    int cancelButtonX = rowX + rowWidth - cancelButtonWidth - 2;
                    int cancelButtonY = rowY + 3;

                    if (inside(mouseX, mouseY, cancelButtonX, cancelButtonY, cancelButtonWidth, cancelButtonHeight)) {
                        ClientPacketDistributor.sendToServer(
                                new CancelCraftPayload(menu.containerId, group.jobId, group.primaryCrafterPos));
                        playClickSound(1.0F);
                        return true;
                    }

                    if (selectedJobId != group.jobId) {
                        selectedJobId = group.jobId;
                        craftsScrollOffset = 0;
                        resourcesScrollOffset = 0;
                        treePanX = 0f;
                        treePanY = 0f;
                        treeZoom = 1.0f;
                        playClickSound(1.2F);
                    }
                    return true;
                }
            }
        }

        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (draggingTree && event.button() == 0) {
            if (!treeDidDrag && Math.hypot(event.x() - treeDragStartX, event.y() - treeDragStartY) > 3.0) {
                treeDidDrag = true;
            }
            treePanX += (float) (deltaX / Math.max(0.5f, treeZoom));
            treePanY += (float) (deltaY / Math.max(0.5f, treeZoom));
            return true;
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (draggingTree && event.button() == 0) {
            draggingTree = false;
            if (!treeDidDrag && treeView && !stockPage) {
                List<JobGroup> groups = groupJobs(this.menu.getActiveJobs());
                JobGroup selected = getSelectedGroup(groups);
                if (selected != null) {
                    handleTreeNodeClick(event.x(), event.y(), selected);
                }
            }
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        extractor.fillGradient(0, 0, this.width, this.height, 0xC0101010, 0xD0101010);
        int x = this.leftPos;
        int y = this.topPos;

        // Main industrial container panel (310 x 224)
        extractor.fill(x, y, x + this.imageWidth, y + this.imageHeight, COLOR_PANEL);
        extractor.outline(x, y, this.imageWidth, this.imageHeight, COLOR_PANEL_BORDER);
        extractor.outline(x + 1, y + 1, this.imageWidth - 2, this.imageHeight - 2, 0xFF18181A);

        // Header bar
        extractor.fill(x + 5, y + 3, x + 305, y + 17, 0xFF202024);
        extractor.outline(x + 5, y + 3, 300, 14, 0xFF3E3E44);

        List<JobGroup> groups = groupJobs(this.menu.getActiveJobs());
        long activeRulesCount = menu.getStockEntries().stream().filter(StockKeepEntryView::enabled).count();

        drawHeaderControls(extractor, mouseX, mouseY, x, y, groups.size(), (int) activeRulesCount);

        if (stockPage) {
            drawStockKeeperPage(extractor, mouseX, mouseY, x, y);
        } else {
            JobGroup selected = getSelectedGroup(groups);
            drawOrders(extractor, mouseX, mouseY, x, y, groups);
            drawJobDetails(extractor, mouseX, mouseY, x, y, selected);
        }
    }

    private void drawHeaderControls(
            GuiGraphicsExtractor extractor, int mouseX, int mouseY, int x, int y, int jobCount, int activeRulesCount) {
        if (menu.hasReturnGrid()) {
            int bx = x + 6;
            int by = y + 4;
            boolean hover = inside(mouseX, mouseY, bx, by, 16, 12);
            extractor.fill(bx, by, bx + 16, by + 12, hover ? 0xFF3A4452 : 0xFF262C36);
            extractor.outline(bx, by, 16, 12, hover ? 0xFF88CCEE : 0xFF4C5766);
            extractor.text(font, Component.literal("←"), bx + 5, by + 2, 0xFFEAEFF5, false);
            if (hover) {
                extractor.setTooltipForNextFrame(
                        font, Component.literal("Вернуться в терминал ресурсов"), mouseX, mouseY);
            }
        }

        int tabStartX = menu.hasReturnGrid() ? x + 24 : x + 7;
        // Tab 0: Заказы
        drawPageTab(
                extractor, mouseX, mouseY, tabStartX, y + 4, 72, 12, "Заказы (" + jobCount + ")", !stockPage, false);
        // Tab 1: Автозапас
        boolean unlocked = menu.isStockKeeperUnlocked();
        String stockTitle = unlocked ? "Автозапас (" + activeRulesCount + ")" : "Автозапас [×]";
        drawPageTab(extractor, mouseX, mouseY, tabStartX + 74, y + 4, 92, 12, stockTitle, stockPage, !unlocked);

        if (!stockPage) {
            int cancelAllX = x + 226;
            int cancelAllY = y + 4;
            int cancelAllWidth = 76;
            int cancelAllHeight = 12;
            boolean cancelAllHover = inside(mouseX, mouseY, cancelAllX, cancelAllY, cancelAllWidth, cancelAllHeight);
            extractor.fill(
                    cancelAllX,
                    cancelAllY,
                    cancelAllX + cancelAllWidth,
                    cancelAllY + cancelAllHeight,
                    cancelAllHover ? 0xFF8A1E1E : 0xFF5A1515);
            extractor.outline(
                    cancelAllX, cancelAllY, cancelAllWidth, cancelAllHeight, cancelAllHover ? 0xFFFF4444 : 0xFF9E2A2B);
            int cancelAllTextWidth = this.font.width("Отменить все");
            extractor.text(
                    this.font,
                    Component.literal("Отменить все"),
                    cancelAllX + (cancelAllWidth - cancelAllTextWidth) / 2,
                    cancelAllY + 2,
                    0xFFFFFFFF,
                    false);
        } else if (unlocked) {
            int fx = x + 239;
            int fy = y + 4;
            int fw = 64;
            int fh = 12;
            boolean hover = inside(mouseX, mouseY, fx, fy, fw, fh);
            extractor.fill(
                    fx,
                    fy,
                    fx + fw,
                    fy + fh,
                    onlyActiveRules ? (hover ? 0xFF23523B : 0xFF1A3E2D) : (hover ? 0xFF323640 : 0xFF23262E));
            extractor.outline(fx, fy, fw, fh, onlyActiveRules ? 0xFF4CD68A : (hover ? 0xFF6B7787 : 0xFF454C57));
            String label = onlyActiveRules ? "Активные" : "Все шабл.";
            int tw = font.width(label);
            extractor.text(
                    font,
                    Component.literal(label),
                    fx + (fw - tw) / 2,
                    fy + 2,
                    onlyActiveRules ? 0xFF8FF5B8 : 0xFFD0D8E0,
                    false);
        }
    }

    private void drawPageTab(
            GuiGraphicsExtractor extractor,
            int mouseX,
            int mouseY,
            int tx,
            int ty,
            int tw,
            int th,
            String label,
            boolean active,
            boolean locked) {
        boolean hover = inside(mouseX, mouseY, tx, ty, tw, th);
        int bg = active ? 0xFF303A48 : (hover ? 0xFF282D36 : 0xFF1A1D22);
        int border = active ? 0xFFE5B85C : (hover ? 0xFF637082 : 0xFF39404A);
        int textColor = locked ? 0xFFAA8866 : (active ? 0xFFFFD87A : 0xFFBAC4D0);
        extractor.fill(tx, ty, tx + tw, ty + th, bg);
        extractor.outline(tx, ty, tw, th, border);
        int w = font.width(label);
        extractor.text(font, Component.literal(label), tx + (tw - w) / 2, ty + 2, textColor, false);
    }

    private void drawStockKeeperPage(GuiGraphicsExtractor extractor, int mouseX, int mouseY, int x, int y) {
        if (!menu.isStockKeeperUnlocked()) {
            int bx = x + 7;
            int by = y + 19;
            int bw = 296;
            int bh = 198;
            extractor.fill(bx, by, bx + bw, by + bh, COLOR_SUBPANEL);
            extractor.outline(bx, by, bw, bh, COLOR_SUBPANEL_BORDER);

            int cx = bx + bw / 2;
            int cy = by + bh / 2;
            // Draw crisp industrial padlock icon
            extractor.outline(cx - 8, cy - 48, 16, 12, 0xFFB8C4D4);
            extractor.fill(cx - 12, cy - 38, cx + 12, cy - 20, 0xFFD98A54);
            extractor.outline(cx - 12, cy - 38, 24, 18, 0xFFFFD088);
            extractor.fill(cx - 2, cy - 32, cx + 2, cy - 25, 0xFF1C1F26);

            drawCentered(extractor, "Улучшение «Автозапас» не открыто", cx, cy - 10, 0xFFFFC866);
            drawCentered(extractor, "Откройте узел «Автозапас» в древе развития Контроллера,", cx, cy + 8, 0xFFC5CFD9);
            drawCentered(
                    extractor,
                    "чтобы автоматически поддерживать запас предметов (Мин / Макс).",
                    cx,
                    cy + 20,
                    0xFF98A6B5);
            drawCentered(extractor, "Ветка: Поставщик шаблонов → Автозапас", cx, cy + 38, 0xFF5CE0F0);
            String crafterHint =
                    menu.hasConnectedCrafter()
                            ? "Поставщик шаблонов подключён к сети ✓"
                            : "Сначала подключите Поставщик шаблонов к сети";
            drawCentered(extractor, crafterHint, cx, cy + 54, menu.hasConnectedCrafter() ? 0xFF66E299 : 0xFFE5867E);
            return;
        }

        // LEFT PANEL: Scrollable craftable item list (x+7..x+155, y+19..y+217)
        int leftX = x + 7;
        int leftY = y + 19;
        int leftW = 148;
        int leftH = 198;
        extractor.fill(leftX, leftY, leftX + leftW, leftY + leftH, COLOR_SUBPANEL);
        extractor.outline(leftX, leftY, leftW, leftH, COLOR_SUBPANEL_BORDER);

        List<StockKeepEntryView> entries = filteredStockEntries();
        StockKeepEntryView selected = resolveSelectedStockEntry(entries);

        int listY = y + 37;
        if (entries.isEmpty()) {
            String emptyMsg = onlyActiveRules ? "Нет активных правил" : "Нет шаблонов автокрафта";
            drawCentered(extractor, emptyMsg, leftX + leftW / 2, leftY + leftH / 2, 0xFF7D8896);
        } else {
            int maxScroll = Math.max(0, entries.size() - VISIBLE_STOCK_ROWS);
            stockScrollOffset = Math.clamp(stockScrollOffset, 0, maxScroll);
            int firstIndex = stockScrollOffset;
            int rowW = 144 - (maxScroll > 0 ? 5 : 0);

            for (int i = 0; i < VISIBLE_STOCK_ROWS; i++) {
                int idx = firstIndex + i;
                if (idx >= entries.size()) {
                    break;
                }
                StockKeepEntryView entry = entries.get(idx);
                int rowX = x + 9;
                int rowY = listY + i * STOCK_ROW_HEIGHT;
                int rowH = STOCK_ROW_HEIGHT - 1;
                boolean isSelected =
                        selected != null && ItemStack.isSameItemSameComponents(entry.item(), selected.item());
                boolean hover = inside(mouseX, mouseY, rowX, rowY, rowW, rowH);

                int bg = isSelected ? 0xFF283645 : (hover ? 0xFF22252D : (i % 2 == 0 ? 0xFF181A20 : 0xFF15171C));
                int border =
                        isSelected ? 0xFF56D8EC : (entry.enabled() ? 0xFF2E6B4B : (hover ? 0xFF4F5968 : 0xFF2A2E37));
                extractor.fill(rowX, rowY, rowX + rowW, rowY + rowH, bg);
                extractor.outline(rowX, rowY, rowW, rowH, border);

                // Status left stripe
                int stripeColor =
                        !entry.hasPattern()
                                ? 0xFFD95B5B
                                : entry.enabled()
                                        ? (entry.inFlight() > 0
                                                ? 0xFF4CE0F5
                                                : (entry.stored() < entry.minAmount() ? 0xFFF2AA42 : 0xFF4CD682))
                                        : (entry.isConfigured() ? 0xFF6B7482 : 0xFF2B303A);
                extractor.fill(rowX + 1, rowY + 1, rowX + 3, rowY + rowH - 1, stripeColor);

                extractor.item(entry.item(), rowX + 4, rowY + 4);

                String rawName = entry.item().getHoverName().getString();
                String badge =
                        entry.enabled()
                                ? compactNum(entry.minAmount()) + "→" + compactNum(entry.maxAmount())
                                : (entry.isConfigured() ? "выкл" : "");
                int badgeW = badge.isEmpty() ? 0 : font.width(badge) + 4;
                String name = font.plainSubstrByWidth(rawName, Math.max(24, rowW - 26 - badgeW));
                if (!name.equals(rawName)) {
                    name += "…";
                }
                extractor.text(
                        font,
                        Component.literal(name),
                        rowX + 22,
                        rowY + 3,
                        isSelected ? 0xFFFFE18C : 0xFFEAEFF5,
                        false);

                if (!badge.isEmpty()) {
                    extractor.text(
                            font,
                            Component.literal(badge),
                            rowX + rowW - badgeW + 1,
                            rowY + 3,
                            entry.enabled() ? 0xFF7AF0A8 : 0xFF8892A0,
                            false);
                }

                String stockText = "В сети: " + compactNum(entry.stored());
                extractor.text(font, Component.literal(stockText), rowX + 22, rowY + 13, 0xFF9BA8B8, false);
                if (entry.inFlight() > 0) {
                    String flightText = " +" + compactNum(entry.inFlight());
                    extractor.text(
                            font,
                            Component.literal(flightText),
                            rowX + 22 + font.width(stockText),
                            rowY + 13,
                            0xFF56DCF0,
                            false);
                }

                if (hover && inside(mouseX, mouseY, rowX + 4, rowY + 4, 16, 16)) {
                    extractor.setTooltipForNextFrame(font, entry.item(), mouseX, mouseY);
                }
            }

            if (maxScroll > 0) {
                int sbX = leftX + leftW - 4;
                int sbY = listY;
                int sbH = VISIBLE_STOCK_ROWS * STOCK_ROW_HEIGHT - 2;
                extractor.fill(sbX, sbY, sbX + 3, sbY + sbH, COLOR_SCROLL_TRACK);
                int thumbH = Math.max(14, sbH * VISIBLE_STOCK_ROWS / entries.size());
                int thumbY = sbY + (int) ((float) firstIndex / maxScroll * (sbH - thumbH));
                extractor.fill(sbX, thumbY, sbX + 3, thumbY + thumbH, COLOR_SCROLL_THUMB);
            }
        }

        // RIGHT PANEL: Rule editor (x+158..x+303, y+19..y+217)
        int rightX = x + 158;
        int rightY = y + 19;
        int rightW = 145;
        int rightH = 198;
        extractor.fill(rightX, rightY, rightX + rightW, rightY + rightH, COLOR_SUBPANEL);
        extractor.outline(rightX, rightY, rightW, rightH, COLOR_SUBPANEL_BORDER);

        extractor.fill(rightX + 1, rightY + 1, rightX + rightW - 1, rightY + 13, 0xFF1C1C21);
        extractor.text(font, Component.literal("Настройка запаса"), rightX + 6, rightY + 3, COLOR_HEADING, false);

        if (selected == null) {
            drawCentered(extractor, "Выберите предмет слева", rightX + rightW / 2, rightY + rightH / 2 - 6, 0xFF7D8896);
            drawCentered(extractor, "или добавьте шаблоны", rightX + rightW / 2, rightY + rightH / 2 + 6, 0xFF66707D);
            return;
        }

        // Item summary card
        extractor.item(selected.item(), rightX + 6, rightY + 18);
        String fullName = selected.item().getHoverName().getString();
        String itemTitle = font.plainSubstrByWidth(fullName, rightW - 30);
        if (!itemTitle.equals(fullName)) {
            itemTitle += "…";
        }
        extractor.text(font, Component.literal(itemTitle), rightX + 26, rightY + 18, 0xFFFFFFFF, false);

        String telemetry =
                "В сети: "
                        + compactNum(selected.stored())
                        + (selected.inFlight() > 0 ? " (⚒ +" + compactNum(selected.inFlight()) + ")" : "");
        extractor.text(font, Component.literal(telemetry), rightX + 26, rightY + 29, 0xFFB5C4D4, false);

        int parsedMin = parseBox(minAmountBox, 0);
        String statusText;
        int statusColor;
        if (!selected.hasPattern()) {
            statusText = "Нет активного шаблона";
            statusColor = 0xFFEB7B78;
        } else if (!draftEnabled) {
            statusText = "Статус: Выключено";
            statusColor = 0xFF8C97A4;
        } else if (selected.inFlight() > 0) {
            statusText = "Статус: Идёт докрафт";
            statusColor = 0xFF56DCF0;
        } else if (selected.stored() < parsedMin) {
            statusText = "Статус: Ожидает дозаказ";
            statusColor = 0xFFF2B34B;
        } else {
            statusText = "Статус: Запас в норме ✓";
            statusColor = 0xFF6AE89C;
        }
        extractor.text(font, Component.literal(statusText), rightX + 6, rightY + 41, statusColor, false);
        extractor.fill(rightX + 5, rightY + 51, rightX + rightW - 5, rightY + 52, 0xFF2E3540);

        // Min & Max labels
        extractor.text(font, Component.literal("Мин (порог):"), rightX + 6, y + 77, 0xFFD4DEE8, false);
        extractor.text(font, Component.literal("Макс (цель):"), rightX + 6, y + 114, 0xFFD4DEE8, false);

        extractor.text(font, Component.literal("Если < Мин → крафт до Макс"), rightX + 6, y + 148, 0xFF8D9DAE, false);
        if (draftDirty) {
            extractor.text(font, Component.literal("• Нажмите «Сохранить»"), rightX + 6, y + 158, 0xFFFFCF66, false);
        }

        if (inside(mouseX, mouseY, rightX + 6, rightY + 18, 16, 16)) {
            extractor.setTooltipForNextFrame(font, selected.item(), mouseX, mouseY);
        }
    }

    private void drawCentered(GuiGraphicsExtractor extractor, String text, int cx, int y, int color) {
        int tw = font.width(text);
        extractor.text(font, Component.literal(text), cx - tw / 2, y, color, false);
    }

    private static String compactNum(int value) {
        if (value < 1_000) {
            return Integer.toString(value);
        }
        if (value < 1_000_000) {
            String formatted = String.format(Locale.ROOT, "%.1fk", value / 1000.0);
            return formatted.endsWith(".0k") ? (value / 1000) + "k" : formatted;
        }
        String formatted = String.format(Locale.ROOT, "%.1fM", value / 1_000_000.0);
        return formatted.endsWith(".0M") ? (value / 1_000_000) + "M" : formatted;
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
        // Header tabs and labels are drawn in extractBackground.
    }

    private void drawOrders(
            GuiGraphicsExtractor extractor, int mouseX, int mouseY, int x, int y, List<JobGroup> groups) {
        int orderBoxX = x + 7;
        int orderBoxY = y + 19;
        int orderBoxWidth = 115;
        int orderBoxHeight = 198;
        extractor.fill(orderBoxX, orderBoxY, orderBoxX + orderBoxWidth, orderBoxY + orderBoxHeight, COLOR_SUBPANEL);
        extractor.outline(orderBoxX, orderBoxY, orderBoxWidth, orderBoxHeight, COLOR_SUBPANEL_BORDER);

        extractor.fill(orderBoxX + 1, orderBoxY + 1, orderBoxX + orderBoxWidth - 1, orderBoxY + 13, 0xFF1C1C21);
        extractor.text(
                this.font,
                Component.literal("Заказы (" + groups.size() + ")").withStyle(ChatFormatting.GOLD),
                orderBoxX + 5,
                orderBoxY + 3,
                COLOR_HEADING,
                false);

        int orderListY = orderBoxY + 14;
        if (groups.isEmpty()) {
            int centerY = orderBoxY + orderBoxHeight / 2;
            int emptyTextWidth = this.font.width("Нет заказов");
            extractor.text(
                    this.font,
                    Component.literal("Нет заказов").withStyle(ChatFormatting.GRAY),
                    orderBoxX + (orderBoxWidth - emptyTextWidth) / 2,
                    centerY - 4,
                    0xFF777777,
                    false);
        } else {
            int maxOrderScroll = Math.max(0, groups.size() - VISIBLE_ORDERS);
            int firstOrderIndex = Math.min(orderScrollOffset, maxOrderScroll);

            for (int i = 0; i < VISIBLE_ORDERS; i++) {
                int index = firstOrderIndex + i;
                if (index >= groups.size()) {
                    break;
                }
                JobGroup group = groups.get(index);
                int rowY = orderListY + i * ORDER_ROW_HEIGHT;
                int rowX = orderBoxX + 2;
                int rowWidth = orderBoxWidth - 4 - (maxOrderScroll > 0 ? 5 : 0);
                int rowHeight = 21;

                boolean selectedRow = (group.jobId == selectedJobId);
                boolean isRowHover = inside(mouseX, mouseY, rowX, rowY, rowWidth, rowHeight);

                int rowBackground;
                int rowBorder;
                if (selectedRow) {
                    rowBackground = 0xFF2A3644;
                    rowBorder = 0xFF00E5FF;
                } else {
                    rowBackground = isRowHover ? 0xFF222227 : 0xFF1A1A1E;
                    rowBorder = isRowHover ? 0xFF555566 : 0xFF2E2E35;
                }

                extractor.fill(rowX, rowY, rowX + rowWidth, rowY + rowHeight, rowBackground);
                extractor.outline(rowX, rowY, rowWidth, rowHeight, rowBorder);

                extractor.item(group.rootOutput, rowX + 3, rowY + 2);

                int rootDone = Math.max(0, group.rootTotal - group.rootRemaining);
                String progressText = rootDone + "/" + group.rootTotal;
                String hoverName = group.rootOutput.getHoverName().getString();

                int cancelButtonWidth = 12;
                int cancelButtonHeight = 15;
                int cancelButtonX = rowX + rowWidth - cancelButtonWidth - 2;
                int cancelButtonY = rowY + 3;

                int maxTextWidth = (cancelButtonX - 2) - (rowX + 22);
                String truncatedName = this.font.plainSubstrByWidth(hoverName, Math.max(10, maxTextWidth - 4));
                if (!truncatedName.equals(hoverName)) {
                    truncatedName += "…";
                }

                extractor.text(this.font, Component.literal(truncatedName), rowX + 22, rowY + 2, 0xFFFFFFFF, false);
                extractor.text(
                        this.font,
                        Component.literal(progressText).withStyle(ChatFormatting.YELLOW),
                        rowX + 22,
                        rowY + 11,
                        COLOR_PROGRESS_TEXT,
                        false);

                boolean cancelButtonHovered =
                        inside(mouseX, mouseY, cancelButtonX, cancelButtonY, cancelButtonWidth, cancelButtonHeight);
                extractor.fill(
                        cancelButtonX,
                        cancelButtonY,
                        cancelButtonX + cancelButtonWidth,
                        cancelButtonY + cancelButtonHeight,
                        cancelButtonHovered ? 0xFF8A1E1E : 0xFF4A1818);
                extractor.outline(
                        cancelButtonX,
                        cancelButtonY,
                        cancelButtonWidth,
                        cancelButtonHeight,
                        cancelButtonHovered ? 0xFFFF4444 : 0xFF7A2020);
                extractor.text(
                        this.font,
                        Component.literal("✕"),
                        cancelButtonX + 3,
                        cancelButtonY + 3,
                        cancelButtonHovered ? 0xFFFFFFFF : 0xFFFFAAAA,
                        false);

                if (isRowHover && mouseX >= rowX + 2 && mouseX <= rowX + 20) {
                    extractor.setTooltipForNextFrame(this.font, group.rootOutput, mouseX, mouseY);
                }
            }

            if (maxOrderScroll > 0) {
                int scrollbarX = orderBoxX + orderBoxWidth - 4;
                int scrollbarY = orderListY;
                int scrollbarWidth = 3;
                int scrollbarHeight = orderBoxHeight - 18;
                extractor.fill(
                        scrollbarX,
                        scrollbarY,
                        scrollbarX + scrollbarWidth,
                        scrollbarY + scrollbarHeight,
                        COLOR_SCROLL_TRACK);
                int thumbHeight = Math.max(14, scrollbarHeight * VISIBLE_ORDERS / groups.size());
                int thumbY =
                        scrollbarY + (int) ((float) firstOrderIndex / maxOrderScroll * (scrollbarHeight - thumbHeight));
                extractor.fill(
                        scrollbarX, thumbY, scrollbarX + scrollbarWidth, thumbY + thumbHeight, COLOR_SCROLL_THUMB);
            }
        }
    }

    private void drawJobDetails(
            GuiGraphicsExtractor extractor, int mouseX, int mouseY, int x, int y, JobGroup selected) {
        int detailBoxX = x + 126;
        int detailBoxY = y + 19;
        int detailBoxWidth = 177;
        int detailBoxHeight = 198;
        extractor.fill(
                detailBoxX, detailBoxY, detailBoxX + detailBoxWidth, detailBoxY + detailBoxHeight, COLOR_SUBPANEL);
        extractor.outline(detailBoxX, detailBoxY, detailBoxWidth, detailBoxHeight, COLOR_SUBPANEL_BORDER);

        extractor.fill(detailBoxX + 1, detailBoxY + 1, detailBoxX + detailBoxWidth - 1, detailBoxY + 13, 0xFF1C1C21);
        String rightHeaderTitle = "Детали заказа";
        if (selected != null) {
            String fullTitle = selected.rootOutput.getHoverName().getString();
            rightHeaderTitle = this.font.plainSubstrByWidth(fullTitle, 82);
            if (!rightHeaderTitle.equals(fullTitle)) {
                rightHeaderTitle += "…";
            }
        }
        extractor.text(
                this.font,
                Component.literal(rightHeaderTitle).withStyle(ChatFormatting.GOLD),
                detailBoxX + 5,
                detailBoxY + 3,
                COLOR_HEADING,
                false);

        if (selected != null) {
            // Segmented view switcher: Список | Дерево + HUD pin star
            drawSmallToggle(extractor, x + 216, y + 20, 34, 11, "Спис.", !treeView, mouseX, mouseY, 0xFF4BE5FF);
            drawSmallToggle(extractor, x + 251, y + 20, 34, 11, "Дер.", treeView, mouseX, mouseY, 0xFF4BE5FF);
            boolean pinned = AutocraftHudOverlay.isPinned(selected.jobId);
            drawSmallToggle(extractor, x + 286, y + 20, 15, 11, pinned ? "★" : "☆", pinned, mouseX, mouseY, 0xFFF2C84B);
            if (inside(mouseX, mouseY, x + 286, y + 20, 15, 11)) {
                extractor.setTooltipForNextFrame(
                        font,
                        Component.literal(
                                pinned ? "Убрать прогресс с экрана (HUD)" : "Закрепить прогресс на экране (HUD)"),
                        mouseX,
                        mouseY);
            }
        }

        if (selected == null) {
            int centerY = detailBoxY + detailBoxHeight / 2;
            int emptyTextWidth = this.font.width("Выберите заказ слева");
            extractor.text(
                    this.font,
                    Component.literal("Выберите заказ слева").withStyle(ChatFormatting.GRAY),
                    detailBoxX + (detailBoxWidth - emptyTextWidth) / 2,
                    centerY - 4,
                    0xFF777777,
                    false);
        } else if (treeView) {
            drawDependencyTree(
                    extractor,
                    mouseX,
                    mouseY,
                    detailBoxX + 2,
                    detailBoxY + 14,
                    detailBoxWidth - 4,
                    detailBoxHeight - 16,
                    selected);
        } else {
            int craftsX = detailBoxX + 2;
            int craftsY = detailBoxY + 14;
            int craftsWidth = 86;
            int craftsHeight = detailBoxHeight - 16;
            extractor.fill(craftsX, craftsY, craftsX + craftsWidth, craftsY + craftsHeight, 0xFF111114);
            extractor.outline(craftsX, craftsY, craftsWidth, craftsHeight, 0xFF2A2A30);

            extractor.fill(craftsX + 1, craftsY + 1, craftsX + craftsWidth - 1, craftsY + 10, 0xFF18181D);
            extractor.text(
                    this.font,
                    Component.literal("Крафты").withStyle(ChatFormatting.AQUA),
                    craftsX + 4,
                    craftsY + 2,
                    0xFF88CCEE,
                    false);

            List<AggregatedStep> steps = aggregateSteps(selected);
            int craftsListY = craftsY + 11;
            int maxCraftsScroll = Math.max(0, steps.size() - VISIBLE_STEPS);
            int firstCraftIndex = Math.min(craftsScrollOffset, maxCraftsScroll);

            for (int i = 0; i < VISIBLE_STEPS; i++) {
                int index = firstCraftIndex + i;
                if (index >= steps.size()) {
                    break;
                }
                AggregatedStep step = steps.get(index);
                int rowY = craftsListY + i * DETAIL_ROW_HEIGHT;
                int rowX = craftsX + 2;
                int rowWidth = craftsWidth - 4 - (maxCraftsScroll > 0 ? 4 : 0);
                int rowHeight = 18;

                boolean hover = inside(mouseX, mouseY, rowX, rowY, rowWidth, rowHeight);
                int rowBackground = detailRowBackground(hover, i);
                extractor.fill(rowX, rowY, rowX + rowWidth, rowY + rowHeight, rowBackground);

                extractor.item(step.item, rowX + 1, rowY + 1);

                int stepDone = Math.max(0, step.total - step.remaining);
                String countText = stepDone + "/" + step.total;
                extractor.text(
                        this.font,
                        Component.literal(countText).withStyle(ChatFormatting.YELLOW),
                        rowX + 19,
                        rowY + 1,
                        COLOR_PROGRESS_TEXT,
                        false);

                Component statusText;
                int statusColor;
                if (step.status == ActiveCraftRecord.STATUS_ACTIVE) {
                    statusText = Component.literal("Крафт");
                    statusColor = 0xFF55FF55;
                } else if (step.status == ActiveCraftRecord.STATUS_PROCESSING_MACHINE) {
                    statusText = Component.literal("Печь");
                    statusColor = 0xFF00E5FF;
                } else if (step.status == ActiveCraftRecord.STATUS_WAITING_RESOURCES) {
                    statusText = Component.literal("Ресурсы");
                    statusColor = 0xFFFF5555;
                } else if (step.status == ActiveCraftRecord.STATUS_WAITING_MACHINE) {
                    statusText = Component.literal("Сборщик");
                    statusColor = 0xFFFF9800;
                } else if (step.status == ActiveCraftRecord.STATUS_WAITING_RETURN) {
                    statusText = Component.literal("Возврат");
                    statusColor = 0xFF00E5FF;
                } else {
                    statusText = Component.literal("Очередь");
                    statusColor = 0xFF888888;
                }
                extractor.text(this.font, statusText, rowX + 19, rowY + 9, statusColor, false);

                if (hover && mouseX >= rowX + 1 && mouseX <= rowX + 17) {
                    extractor.setTooltipForNextFrame(this.font, step.item, mouseX, mouseY);
                }
            }

            if (maxCraftsScroll > 0) {
                int scrollbarX = craftsX + craftsWidth - 4;
                int scrollbarY = craftsListY;
                int scrollbarWidth = 3;
                int scrollbarHeight = craftsHeight - 12;
                extractor.fill(
                        scrollbarX,
                        scrollbarY,
                        scrollbarX + scrollbarWidth,
                        scrollbarY + scrollbarHeight,
                        COLOR_SCROLL_TRACK);
                int thumbHeight = Math.max(12, scrollbarHeight * VISIBLE_STEPS / steps.size());
                int thumbY =
                        scrollbarY
                                + (int) ((float) firstCraftIndex / maxCraftsScroll * (scrollbarHeight - thumbHeight));
                extractor.fill(
                        scrollbarX, thumbY, scrollbarX + scrollbarWidth, thumbY + thumbHeight, COLOR_SCROLL_THUMB);
            }

            extractor.fill(detailBoxX + 89, craftsY, detailBoxX + 90, craftsY + craftsHeight, COLOR_SUBPANEL_BORDER);
            int resourcesX = detailBoxX + 91;
            int resourcesY = detailBoxY + 14;
            int resourcesWidth = 84;
            int resourcesHeight = detailBoxHeight - 16;
            extractor.fill(
                    resourcesX, resourcesY, resourcesX + resourcesWidth, resourcesY + resourcesHeight, 0xFF111114);
            extractor.outline(resourcesX, resourcesY, resourcesWidth, resourcesHeight, 0xFF2A2A30);

            extractor.fill(
                    resourcesX + 1, resourcesY + 1, resourcesX + resourcesWidth - 1, resourcesY + 10, 0xFF18181D);
            extractor.text(
                    this.font,
                    Component.literal("Из системы").withStyle(ChatFormatting.RED),
                    resourcesX + 4,
                    resourcesY + 2,
                    0xFFFFAA88,
                    false);

            List<CraftResourceRecord> resources = this.menu.getResourcesForJob(selected.jobId);
            int resourcesListY = resourcesY + 11;
            if (resources.isEmpty()) {
                int centerY = resourcesY + resourcesHeight / 2;
                int emptyTextWidth = this.font.width("0 ресурсов");
                extractor.text(
                        this.font,
                        Component.literal("0 ресурсов").withStyle(ChatFormatting.DARK_GRAY),
                        resourcesX + (resourcesWidth - emptyTextWidth) / 2,
                        centerY - 4,
                        0xFF666666,
                        false);
            } else {
                int maxResScroll = Math.max(0, resources.size() - VISIBLE_RESOURCES);
                int firstResourceIndex = Math.min(resourcesScrollOffset, maxResScroll);

                for (int i = 0; i < VISIBLE_RESOURCES; i++) {
                    int index = firstResourceIndex + i;
                    if (index >= resources.size()) {
                        break;
                    }
                    CraftResourceRecord resource = resources.get(index);
                    int rowY = resourcesListY + i * DETAIL_ROW_HEIGHT;
                    int rowX = resourcesX + 2;
                    int rowWidth = resourcesWidth - 4 - (maxResScroll > 0 ? 4 : 0);
                    int rowHeight = 18;

                    boolean hover = inside(mouseX, mouseY, rowX, rowY, rowWidth, rowHeight);
                    int rowBackground = detailRowBackground(hover, i);
                    extractor.fill(rowX, rowY, rowX + rowWidth, rowY + rowHeight, rowBackground);

                    extractor.item(resource.item(), rowX + 1, rowY + 1);

                    String takenText = "×" + resource.count();
                    extractor.text(
                            this.font,
                            Component.literal(takenText).withStyle(ChatFormatting.WHITE),
                            rowX + 19,
                            rowY + 5,
                            0xFFFFFFFF,
                            false);

                    if (hover && mouseX >= rowX + 1 && mouseX <= rowX + 17) {
                        extractor.setTooltipForNextFrame(this.font, resource.item(), mouseX, mouseY);
                    }
                }

                if (maxResScroll > 0) {
                    int scrollbarX = resourcesX + resourcesWidth - 4;
                    int scrollbarY = resourcesListY;
                    int scrollbarWidth = 3;
                    int scrollbarHeight = resourcesHeight - 12;
                    extractor.fill(
                            scrollbarX,
                            scrollbarY,
                            scrollbarX + scrollbarWidth,
                            scrollbarY + scrollbarHeight,
                            COLOR_SCROLL_TRACK);
                    int thumbHeight = Math.max(12, scrollbarHeight * VISIBLE_RESOURCES / resources.size());
                    int thumbY =
                            scrollbarY
                                    + (int)
                                            ((float) firstResourceIndex
                                                    / maxResScroll
                                                    * (scrollbarHeight - thumbHeight));
                    extractor.fill(
                            scrollbarX, thumbY, scrollbarX + scrollbarWidth, thumbY + thumbHeight, COLOR_SCROLL_THUMB);
                }
            }
        }
    }

    private static int detailRowBackground(boolean hovered, int rowIndex) {
        if (hovered) {
            return COLOR_ROW_HOVER;
        }
        return rowIndex % 2 == 0 ? COLOR_ROW_EVEN : COLOR_ROW_ODD;
    }

    private static int stepStatusPriority(int status) {
        return switch (status) {
            case ActiveCraftRecord.STATUS_ACTIVE -> 0;
            case ActiveCraftRecord.STATUS_PROCESSING_MACHINE -> 1;
            case ActiveCraftRecord.STATUS_WAITING_RESOURCES -> 2;
            default -> 3;
        };
    }

    private void drawSmallToggle(
            GuiGraphicsExtractor g,
            int x,
            int y,
            int w,
            int h,
            String label,
            boolean active,
            int mx,
            int my,
            int accent) {
        boolean hover = inside(mx, my, x, y, w, h);
        int bg = active ? 0xFF1B3646 : (hover ? 0xFF2B313C : 0xFF161920);
        int br = active ? accent : (hover ? 0xFF5D6B7D : 0xFF343B46);
        g.fill(x, y, x + w, y + h, bg);
        g.outline(x, y, w, h, br);
        int tw = font.width(label);
        g.text(font, Component.literal(label), x + (w - tw) / 2, y + 2, active ? accent : 0xFFBAC4D0, false);
    }

    private record TreeNodePayload(
            ItemStack item,
            String subtitle,
            int statusColor,
            String statusLabel,
            @Nullable BlockPos crafterPos,
            float progressRatio) {}

    private record BuiltTree(AutocraftTreeLayout.Graph graph, Map<Integer, TreeNodePayload> payloads) {}

    private BuiltTree buildTreeForJob(JobGroup selected) {
        List<AggregatedStep> steps = aggregateSteps(selected);
        List<CraftResourceRecord> resources = menu.getResourcesForJob(selected.jobId);

        List<AutocraftTreeLayout.NodeInput> roots = new ArrayList<>();
        List<AutocraftTreeLayout.NodeInput> subs = new ArrayList<>();
        List<AutocraftTreeLayout.NodeInput> resInputs = new ArrayList<>();
        Map<Integer, TreeNodePayload> payloads = new HashMap<>();

        int nextId = 0;
        int rootDone = Math.max(0, selected.rootTotal - selected.rootRemaining);
        float rootRatio = selected.rootTotal > 0 ? Math.clamp((float) rootDone / selected.rootTotal, 0f, 1f) : 0f;
        int rootStatus = steps.isEmpty() ? ActiveCraftRecord.STATUS_ACTIVE : steps.getFirst().status;
        int rootId = nextId++;
        roots.add(new AutocraftTreeLayout.NodeInput(rootId, AutocraftTreeLayout.TIER_ROOT, rootStatus));
        payloads.put(
                rootId,
                new TreeNodePayload(
                        selected.rootOutput,
                        rootDone + "/" + selected.rootTotal,
                        statusColorOf(rootStatus),
                        statusTextOf(rootStatus),
                        selected.primaryCrafterPos,
                        rootRatio));

        for (AggregatedStep step : steps) {
            if (!step.isSubCraft && ItemStack.isSameItemSameComponents(step.item, selected.rootOutput)) {
                continue;
            }
            int sid = nextId++;
            int done = Math.max(0, step.total - step.remaining);
            float ratio = step.total > 0 ? Math.clamp((float) done / step.total, 0f, 1f) : 0f;
            subs.add(new AutocraftTreeLayout.NodeInput(sid, AutocraftTreeLayout.TIER_SUBCRAFT, step.status));
            payloads.put(
                    sid,
                    new TreeNodePayload(
                            step.item,
                            done + "/" + step.total,
                            statusColorOf(step.status),
                            statusTextOf(step.status),
                            step.crafterPos,
                            ratio));
        }

        for (CraftResourceRecord res : resources) {
            int rid = nextId++;
            resInputs.add(new AutocraftTreeLayout.NodeInput(rid, AutocraftTreeLayout.TIER_RESOURCE, 0));
            payloads.put(
                    rid, new TreeNodePayload(res.item(), "×" + res.count(), 0xFF6B859E, "Взято из сети", null, 1.0f));
        }

        return new BuiltTree(AutocraftTreeLayout.compute(roots, subs, resInputs), payloads);
    }

    private void drawDependencyTree(
            GuiGraphicsExtractor g, int mouseX, int mouseY, int vx, int vy, int vw, int vh, JobGroup selected) {
        g.fill(vx, vy, vx + vw, vy + vh, 0xFF0E131B);
        g.outline(vx, vy, vw, vh, 0xFF283545);

        BuiltTree built = buildTreeForJob(selected);
        AutocraftTreeLayout.Graph graph = built.graph();
        float originX = vx + vw * 0.5f + treePanX * treeZoom;
        float originY = vy + 18f + treePanY * treeZoom;

        g.enableScissor(vx + 1, vy + 1, vx + vw - 1, vy + vh - 1);
        // 1. Orthogonal connector pipes between tiers
        for (AutocraftTreeLayout.Edge edge : graph.edges()) {
            var parent = graph.nodes().get(edge.parentIndex());
            var child = graph.nodes().get(edge.childIndex());
            int px = Math.round(originX + parent.centerX() * treeZoom);
            int py = Math.round(originY + parent.bottomY() * treeZoom);
            int cx = Math.round(originX + child.centerX() * treeZoom);
            int cy = Math.round(originY + child.topY() * treeZoom);
            int midY = (py + cy) / 2;
            TreeNodePayload childData = built.payloads().get(child.id());
            int lineCol = childData != null ? ((childData.statusColor() & 0x00FFFFFF) | 0xBB000000) : 0xAA4BE5FF;

            g.fill(px - 1, Math.min(py, midY), px + 1, Math.max(py, midY) + 1, lineCol);
            g.fill(Math.min(px, cx), midY - 1, Math.max(px, cx) + 1, midY + 1, lineCol);
            g.fill(cx - 1, Math.min(midY, cy), cx + 1, Math.max(midY, cy) + 1, lineCol);
        }

        // 2. Tree nodes with real icons, progress fill bar, and crisp status border
        TreeNodePayload hoveredPayload = null;
        for (AutocraftTreeLayout.PlacedNode node : graph.nodes()) {
            TreeNodePayload data = built.payloads().get(node.id());
            if (data == null) {
                continue;
            }
            int nx = Math.round(originX + node.x() * treeZoom);
            int ny = Math.round(originY + node.y() * treeZoom);
            int nw = Math.max(24, Math.round(node.w() * treeZoom));
            int nh = Math.max(18, Math.round(node.h() * treeZoom));
            boolean hover = inside(mouseX, mouseY, vx, vy, vw, vh) && inside(mouseX, mouseY, nx, ny, nw, nh);
            if (hover) {
                hoveredPayload = data;
            }
            int bg = hover ? 0xFF213142 : 0xFF151C26;
            g.fill(nx, ny, nx + nw, ny + nh, bg);
            g.outline(nx, ny, nw, nh, hover ? 0xFFFFFFFF : data.statusColor());
            // Mini progress bar at bottom of node
            int barW = Math.max(0, Math.round((nw - 2) * data.progressRatio()));
            if (barW > 0) {
                g.fill(nx + 1, ny + nh - 3, nx + 1 + barW, ny + nh - 1, data.statusColor());
            }
            g.item(data.item(), nx + 2, ny + Math.max(1, (nh - 18) / 2));
            if (nw >= 40) {
                String sub = font.plainSubstrByWidth(data.subtitle(), nw - 22);
                g.text(font, Component.literal(sub), nx + 20, ny + Math.max(3, (nh - 12) / 2), 0xFFEAF0F7, false);
            }
        }
        g.disableScissor();

        String hint = "Тяни ЛКМ · Колесо: зум · Клик: маяк";
        int hw = font.width(hint);
        if (hw + 6 < vw) {
            g.text(font, Component.literal(hint), vx + vw - hw - 4, vy + vh - 10, 0xAA889CAE, false);
        }

        if (hoveredPayload != null) {
            List<Component> lines = new ArrayList<>();
            lines.add(hoveredPayload.item().getHoverName().copy().withStyle(ChatFormatting.WHITE));
            lines.add(
                    Component.literal(hoveredPayload.statusLabel() + " · " + hoveredPayload.subtitle())
                            .withStyle(ChatFormatting.GOLD));
            if (hoveredPayload.crafterPos() != null && !hoveredPayload.crafterPos().equals(BlockPos.ZERO)) {
                BlockPos cp = hoveredPayload.crafterPos();
                lines.add(
                        Component.literal("Поставщик: " + cp.getX() + ", " + cp.getY() + ", " + cp.getZ())
                                .withStyle(ChatFormatting.AQUA));
                lines.add(Component.literal("ЛКМ — подсветить блок в мире").withStyle(ChatFormatting.GRAY));
            }
            g.setTooltipForNextFrame(
                    font, lines.stream().flatMap(c -> font.split(c, 200).stream()).toList(), mouseX, mouseY);
        }
    }

    private void handleTreeNodeClick(double mouseX, double mouseY, JobGroup selected) {
        int vx = leftPos + 128;
        int vy = topPos + 33;
        int vw = 173;
        int vh = 182;
        if (!inside(mouseX, mouseY, vx, vy, vw, vh)) {
            return;
        }
        BuiltTree built = buildTreeForJob(selected);
        float originX = vx + vw * 0.5f + treePanX * treeZoom;
        float originY = vy + 18f + treePanY * treeZoom;
        for (AutocraftTreeLayout.PlacedNode node : built.graph().nodes()) {
            int nx = Math.round(originX + node.x() * treeZoom);
            int ny = Math.round(originY + node.y() * treeZoom);
            int nw = Math.max(24, Math.round(node.w() * treeZoom));
            int nh = Math.max(18, Math.round(node.h() * treeZoom));
            if (inside(mouseX, mouseY, nx, ny, nw, nh)) {
                TreeNodePayload data = built.payloads().get(node.id());
                if (data != null
                        && data.crafterPos() != null
                        && !data.crafterPos().equals(BlockPos.ZERO)
                        && minecraft != null
                        && minecraft.level != null) {
                    NetworkWaypointRenderer.highlight(
                            data.crafterPos(),
                            minecraft.level.dimension().identifier().toString(),
                            "Поставщик: " + data.item().getHoverName().getString(),
                            data.statusColor());
                    playClickSound(1.2F);
                    onClose();
                }
                return;
            }
        }
    }

    private static int statusColorOf(int status) {
        return switch (status) {
            case ActiveCraftRecord.STATUS_ACTIVE -> 0xFF56E394;
            case ActiveCraftRecord.STATUS_PROCESSING_MACHINE, ActiveCraftRecord.STATUS_WAITING_RETURN -> 0xFF4BE5FF;
            case ActiveCraftRecord.STATUS_WAITING_RESOURCES -> 0xFFFF665E;
            case ActiveCraftRecord.STATUS_WAITING_MACHINE -> 0xFFF2AA42;
            default -> 0xFF8C9EAE;
        };
    }

    private static String statusTextOf(int status) {
        return switch (status) {
            case ActiveCraftRecord.STATUS_ACTIVE -> "Крафтится";
            case ActiveCraftRecord.STATUS_PROCESSING_MACHINE -> "В механизме";
            case ActiveCraftRecord.STATUS_WAITING_RESOURCES -> "Ждёт ресурсы";
            case ActiveCraftRecord.STATUS_WAITING_MACHINE -> "Ждёт станок";
            case ActiveCraftRecord.STATUS_WAITING_RETURN -> "Ждёт возврат";
            default -> "В очереди";
        };
    }
}
