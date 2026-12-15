package io.github.c_like_900.simpleresourcenetwork.patterneditor;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.fluid.client.FluidVisuals;
import io.github.c_like_900.simpleresourcenetwork.gas.ChemicalResource;
import io.github.c_like_900.simpleresourcenetwork.gas.client.GasVisuals;
import io.github.c_like_900.simpleresourcenetwork.item.PatternResourceEntry;
import io.github.c_like_900.simpleresourcenetwork.menu.PatternTerminalMenu;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.transfer.fluid.FluidResource;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Compact modal for selecting any Fluid or Gas/Chemical and setting its exact millibucket (mB) quantity inside a
 * Processing Pattern slot. Keeps the underlying {@link PatternTerminalMenu} open.
 */
public final class PatternResourceAmountScreen extends Screen {
    private static final int WIDTH = 312;
    private static final int HEIGHT = 236;
    private static final int KEY_ENTER = 257;
    private static final int KEY_KP_ENTER = 335;

    private static final int LIST_X = 12;
    private static final int LIST_Y = 76;
    private static final int LIST_W = 288;
    private static final int LIST_H = 76;
    private static final int ROW_H = 19;
    private static final int VISIBLE_ROWS = 4;

    private record CatalogOption(
            PatternResourceEntry.Kind kind,
            Identifier id,
            String name,
            @Nullable FluidResource fluid,
            @Nullable ChemicalResource gas) {}

    private final PatternTerminalMenu menu;
    private final boolean isOutput;
    private final int slot;
    private final @Nullable PatternResourceEntry initialEntry;

    private final List<CatalogOption> allFluids = new ArrayList<>();
    private final List<CatalogOption> allGases = new ArrayList<>();
    private List<CatalogOption> filtered = List.of();

    private PatternResourceEntry.Kind browseKind;
    private @Nullable CatalogOption selected;
    private int scrollOffset;

    private EditBox searchBox;
    private EditBox amountBox;
    private DarkButton fluidTabButton;
    private DarkButton gasTabButton;
    private DarkButton saveButton;
    private DarkButton clearButton;

    private int left;
    private int top;

    public PatternResourceAmountScreen(PatternTerminalMenu menu, boolean isOutput, int slot) {
        super(Component.literal("Настройка жидкости / газа"));
        this.menu = menu;
        this.isOutput = isOutput;
        this.slot = slot;
        this.initialEntry = isOutput ? menu.getResourceOutput(slot) : menu.getResourceInput(slot);
        this.browseKind = initialEntry != null ? initialEntry.kind() : PatternResourceEntry.Kind.FLUID;
        buildCatalog();
        if (initialEntry != null) {
            this.selected = findOrCreateOption(initialEntry);
        } else if (!allFluids.isEmpty()) {
            this.selected = allFluids.getFirst();
        }
    }

    private void buildCatalog() {
        allFluids.clear();
        allGases.clear();
        for (Fluid fluid : BuiltInRegistries.FLUID) {
            if (fluid == null || fluid == Fluids.EMPTY) {
                continue;
            }
            if (!fluid.isSource(fluid.defaultFluidState())) {
                continue;
            }
            Identifier id = BuiltInRegistries.FLUID.getKey(fluid);
            if (id == null) {
                continue;
            }
            FluidResource res = FluidResource.of(fluid);
            allFluids.add(
                    new CatalogOption(PatternResourceEntry.Kind.FLUID, id, res.getHoverName().getString(), res, null));
        }
        allFluids.sort(
                Comparator.comparingInt((CatalogOption o) -> priorityFluid(o.id()))
                        .thenComparing(CatalogOption::name, String.CASE_INSENSITIVE_ORDER));

        for (ChemicalResource.CatalogEntry entry : ChemicalResource.catalogEntries()) {
            ChemicalResource chem = ChemicalResource.of(entry.id());
            if (!chem.isEmpty()) {
                allGases.add(
                        new CatalogOption(
                                PatternResourceEntry.Kind.GAS,
                                entry.id(),
                                chem.getHoverName().getString(),
                                null,
                                chem));
            }
        }
    }

    private static int priorityFluid(Identifier id) {
        if ("minecraft".equals(id.getNamespace()) && "water".equals(id.getPath())) {
            return 0;
        }
        if ("minecraft".equals(id.getNamespace()) && "lava".equals(id.getPath())) {
            return 1;
        }
        return 2;
    }

    private CatalogOption findOrCreateOption(PatternResourceEntry entry) {
        List<CatalogOption> source = entry.kind() == PatternResourceEntry.Kind.FLUID ? allFluids : allGases;
        for (CatalogOption option : source) {
            if (option.id().equals(entry.resourceId())) {
                return option;
            }
        }
        return new CatalogOption(
                entry.kind(),
                entry.resourceId(),
                entry.displayName(),
                entry.toFluidResource(),
                entry.toChemicalResource());
    }

    @Override
    protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;

        fluidTabButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("Жидкости"),
                                        btn -> {
                                            browseKind = PatternResourceEntry.Kind.FLUID;
                                            scrollOffset = 0;
                                            rebuildFiltered();
                                        })
                                .bounds(left + 12, top + 56, 72, 16)
                                .build());
        gasTabButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("Газы"),
                                        btn -> {
                                            browseKind = PatternResourceEntry.Kind.GAS;
                                            scrollOffset = 0;
                                            rebuildFiltered();
                                        })
                                .bounds(left + 88, top + 56, 54, 16)
                                .build());

        searchBox =
                addRenderableWidget(
                        new EditBox(font, left + 148, top + 56, 152, 16, Component.literal("Поиск ресурса")));
        searchBox.setMaxLength(48);
        searchBox.setHint(Component.literal("Поиск..."));
        searchBox.setResponder(
                q -> {
                    scrollOffset = 0;
                    rebuildFiltered();
                });

        amountBox =
                addRenderableWidget(new EditBox(font, left + 80, top + 158, 80, 18, Component.literal("Объём в mB")));
        amountBox.setMaxLength(7);
        long startAmount = initialEntry != null ? initialEntry.amount() : PatternResourceEntry.DEFAULT_BUCKET_AMOUNT;
        amountBox.setValue(Long.toString(startAmount));
        amountBox.setResponder(v -> updateButtons());

        presetButton("100", 164, 32, 100L);
        presetButton("250", 198, 32, 250L);
        presetButton("1 B", 232, 32, 1_000L);
        presetButton("10 B", 266, 34, 10_000L);

        saveButton =
                addRenderableWidget(
                        DarkButton.builder(Component.literal("Применить"), btn -> apply())
                                .bounds(left + 12, top + 206, 112, 18)
                                .build());
        clearButton =
                addRenderableWidget(
                        DarkButton.builder(Component.literal("Очистить"), btn -> clearSlot())
                                .bounds(left + 130, top + 206, 82, 18)
                                .build());
        addRenderableWidget(
                DarkButton.builder(Component.literal("Отмена"), btn -> onClose())
                        .bounds(left + 218, top + 206, 82, 18)
                        .build());

        rebuildFiltered();
        setInitialFocus(amountBox);
        updateButtons();
    }

    private void presetButton(String label, int relX, int w, long value) {
        addRenderableWidget(
                DarkButton.builder(
                                Component.literal(label),
                                btn -> {
                                    amountBox.setValue(Long.toString(value));
                                    updateButtons();
                                })
                        .bounds(left + relX, top + 158, w, 18)
                        .build());
    }

    private void rebuildFiltered() {
        List<CatalogOption> source = browseKind == PatternResourceEntry.Kind.FLUID ? allFluids : allGases;
        String query = searchBox == null ? "" : searchBox.getValue().trim().toLowerCase(Locale.ROOT);
        if (query.isEmpty()) {
            filtered = List.copyOf(source);
        } else {
            List<CatalogOption> matches = new ArrayList<>();
            for (CatalogOption option : source) {
                if (option.name().toLowerCase(Locale.ROOT).contains(query)
                        || option.id().toString().toLowerCase(Locale.ROOT).contains(query)) {
                    matches.add(option);
                }
            }
            filtered = List.copyOf(matches);
        }
        int maxScroll = Math.max(0, filtered.size() - VISIBLE_ROWS);
        scrollOffset = Math.clamp(scrollOffset, 0, maxScroll);
        updateButtons();
    }

    private long parsedAmount() {
        if (amountBox == null || amountBox.getValue().isBlank()) {
            return -1L;
        }
        try {
            return Long.parseLong(amountBox.getValue().trim());
        } catch (NumberFormatException ignored) {
            return -1L;
        }
    }

    private void updateButtons() {
        if (fluidTabButton != null) {
            fluidTabButton.active = browseKind != PatternResourceEntry.Kind.FLUID;
            gasTabButton.active = browseKind != PatternResourceEntry.Kind.GAS;
        }
        if (saveButton != null) {
            long val = parsedAmount();
            saveButton.active =
                    menu.isProcessingMode()
                            && selected != null
                            && val >= PatternResourceEntry.MIN_AMOUNT
                            && val <= PatternResourceEntry.MAX_AMOUNT;
        }
        if (clearButton != null) {
            clearButton.active = initialEntry != null && menu.isProcessingMode();
        }
    }

    private void apply() {
        updateButtons();
        if (saveButton == null || !saveButton.active || selected == null) {
            return;
        }
        ClientPacketDistributor.sendToServer(
                new PatternResourceEditPayload(
                        menu.containerId,
                        isOutput,
                        slot,
                        PatternResourceEditPayload.ACTION_SET_EXACT,
                        selected.kind().key(),
                        selected.id().toString(),
                        parsedAmount()));
        onClose();
    }

    private void clearSlot() {
        ClientPacketDistributor.sendToServer(
                new PatternResourceEditPayload(
                        menu.containerId, isOutput, slot, PatternResourceEditPayload.ACTION_CLEAR, "", "", 0L));
        onClose();
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (amountBox != null && amountBox.isFocused()) {
            int cp = event.codepoint();
            if (!Character.isDigit(cp)) {
                return false;
            }
        }
        return super.charTyped(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == KEY_ENTER || event.key() == KEY_KP_ENTER) {
            apply();
            return true;
        }
        return super.keyPressed(event);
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
                && event.x() >= left + LIST_X
                && event.x() < left + LIST_X + LIST_W
                && event.y() >= top + LIST_Y
                && event.y() < top + LIST_Y + LIST_H) {
            int row = (int) ((event.y() - (top + LIST_Y)) / ROW_H);
            int idx = scrollOffset + row;
            if (idx >= 0 && idx < filtered.size()) {
                selected = filtered.get(idx);
                updateButtons();
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public void tick() {
        if (minecraft == null || minecraft.player == null || minecraft.player.containerMenu != menu) {
            if (minecraft != null) {
                minecraft.gui.setScreen(null);
            }
            return;
        }
        updateButtons();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, width, height, 0xC0101010);
        graphics.fill(left, top, left + WIDTH, top + HEIGHT, 0xFF25272D);
        graphics.outline(left, top, WIDTH, HEIGHT, 0xFF5FB8C0);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        String titleText = (isOutput ? "Выход · Жидкость / Газ · слот " : "Вход · Жидкость / Газ · слот ") + (slot + 1);
        graphics.text(
                font, Component.literal(titleText), left + 12, top + 10, isOutput ? 0xFF8ACCB9 : 0xFFE7BD6A, false);

        // Selected resource preview card
        int cardX = left + 12;
        int cardY = top + 25;
        int cardW = 288;
        int cardH = 26;
        graphics.fill(cardX, cardY, cardX + cardW, cardY + cardH, 0xFF171B22);
        graphics.outline(
                cardX,
                cardY,
                cardW,
                cardH,
                selected == null
                        ? 0xFF424D58
                        : selected.kind() == PatternResourceEntry.Kind.FLUID ? 0xFF46B8D6 : 0xFF4EC79A);
        if (selected != null) {
            renderSwatch(graphics, cardX + 4, cardY + 4, 18, 18, selected);
            String kindTag = selected.kind() == PatternResourceEntry.Kind.FLUID ? "Жидкость" : "Газ";
            int nameColor = selected.kind() == PatternResourceEntry.Kind.FLUID ? 0xFF7BD4F0 : 0xFF7BE8BE;
            String titleLine = font.plainSubstrByWidth(selected.name() + " · " + kindTag, cardW - 32);
            graphics.text(font, Component.literal(titleLine), cardX + 27, cardY + 4, nameColor, false);
            long amountVal = parsedAmount();
            String previewAmount =
                    amountVal >= PatternResourceEntry.MIN_AMOUNT && amountVal <= PatternResourceEntry.MAX_AMOUNT
                            ? new PatternResourceEntry(selected.kind(), selected.id(), amountVal).formatAmount()
                                    + " ("
                                    + amountVal
                                    + " mB)"
                            : "Укажите объём 1–1 000 000 mB";
            graphics.text(
                    font,
                    Component.literal(font.plainSubstrByWidth(previewAmount, cardW - 32)),
                    cardX + 27,
                    cardY + 14,
                    0xFFB4C2CF,
                    false);
        } else {
            graphics.text(
                    font, Component.literal("Выберите жидкость или газ ниже"), cardX + 8, cardY + 9, 0xFF8E9CA8, false);
        }

        // Scrollable catalog list
        int lx = left + LIST_X;
        int ly = top + LIST_Y;
        graphics.fill(lx, ly, lx + LIST_W, ly + LIST_H, 0xFF14181F);
        graphics.outline(lx, ly, LIST_W, LIST_H, 0xFF3B4652);

        if (filtered.isEmpty()) {
            graphics.text(font, Component.literal("Ничего не найдено"), lx + 8, ly + 32, 0xFF8A96A3, false);
        } else {
            boolean hasScroll = filtered.size() > VISIBLE_ROWS;
            int contentW = hasScroll ? LIST_W - 8 : LIST_W - 2;
            for (int r = 0; r < VISIBLE_ROWS; r++) {
                int idx = scrollOffset + r;
                if (idx >= filtered.size()) {
                    break;
                }
                CatalogOption opt = filtered.get(idx);
                int ry = ly + r * ROW_H;
                boolean isSel = selected != null && selected.kind() == opt.kind() && selected.id().equals(opt.id());
                boolean hovered = mouseX >= lx + 1 && mouseX < lx + contentW && mouseY >= ry && mouseY < ry + ROW_H;
                int bg = isSel ? 0xFF243844 : hovered ? 0xFF1F2731 : (r % 2 == 0 ? 0xFF151920 : 0xFF181C24);
                graphics.fill(lx + 1, ry + 1, lx + contentW, ry + ROW_H - 1, bg);
                if (isSel) {
                    graphics.outline(
                            lx + 1,
                            ry + 1,
                            contentW - 1,
                            ROW_H - 2,
                            opt.kind() == PatternResourceEntry.Kind.FLUID ? 0xFF46B8D6 : 0xFF4EC79A);
                }
                renderSwatch(graphics, lx + 4, ry + 3, 13, 13, opt);
                String idShort = opt.id().toString();
                int idW = font.width(idShort);
                int maxNameW = Math.max(60, contentW - 28 - Math.min(idW, 110));
                String nameTrim = font.plainSubstrByWidth(opt.name(), maxNameW);
                graphics.text(font, Component.literal(nameTrim), lx + 21, ry + 5, 0xFFE6ECF2, false);
                String idTrim = font.plainSubstrByWidth(idShort, 106);
                graphics.text(
                        font,
                        Component.literal(idTrim),
                        lx + contentW - 4 - font.width(idTrim),
                        ry + 5,
                        0xFF6E7D8C,
                        false);
            }
            if (hasScroll) {
                int barX = lx + LIST_W - 6;
                graphics.fill(barX, ly + 2, barX + 4, ly + LIST_H - 2, 0xFF232B34);
                int maxScroll = filtered.size() - VISIBLE_ROWS;
                int thumbH = Math.max(14, (LIST_H - 4) * VISIBLE_ROWS / filtered.size());
                int thumbY = ly + 2 + ((LIST_H - 4 - thumbH) * scrollOffset / maxScroll);
                graphics.fill(barX, thumbY, barX + 4, thumbY + thumbH, 0xFF6E98A8);
            }
        }

        // Amount label and hint
        graphics.text(font, Component.literal("Объём (mB):"), left + 12, top + 163, 0xFFD1D8E0, false);
        graphics.text(
                font,
                Component.literal("1 B = 1 000 mB · также можно кликнуть ведром или баллоном"),
                left + 12,
                top + 185,
                0xFF8C9BA8,
                false);

        super.extractRenderState(graphics, mouseX, mouseY, delta);
    }

    private static void renderSwatch(GuiGraphicsExtractor graphics, int x, int y, int w, int h, CatalogOption opt) {
        if (opt.kind() == PatternResourceEntry.Kind.FLUID && opt.fluid() != null) {
            TextureAtlasSprite sprite = FluidVisuals.stillSprite(opt.fluid());
            if (sprite != null) {
                graphics.blitSprite(
                        RenderPipelines.GUI_TEXTURED, sprite, x, y, w, h, FluidVisuals.tintColor(opt.fluid()));
            } else {
                graphics.fill(x, y, x + w, y + h, FluidVisuals.accentColor(opt.fluid()));
            }
        } else if (opt.gas() != null) {
            GasVisuals.renderGasFill(graphics, x, y, w, h, opt.gas());
        } else {
            graphics.fill(x, y, x + w, y + h, 0xFF4EC79A);
        }
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.gui.popScreenLayer();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
