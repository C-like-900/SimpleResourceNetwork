package io.github.c_like_900.simpleresourcenetwork.ponder;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE;
import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Visual catalog screen ("Каталог размышлений") listing every block/item with interactive 3D Ponder scenes. */
public final class PonderIndexScreen extends Screen {
    private static final int CARD_SIZE = 32;
    private static final int CARD_GAP = 8;
    private static final int HEADER_HEIGHT = 36;

    private record CardBounds(int x, int y, Item item, ItemStack stack, int accentColor) {}

    private final @Nullable Screen returnScreen;
    private final List<CardBounds> cards = new ArrayList<>();
    private int scrollY;
    private int contentHeight;

    public PonderIndexScreen(@Nullable Screen returnScreen) {
        super(Component.literal("Каталог размышлений"));
        this.returnScreen = returnScreen;
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }

    @Override
    protected void init() {
        super.init();
        addRenderableWidget(
                DarkButton.builder(Component.literal("Назад"), ignored -> onClose())
                        .bounds(width - 66, 9, 54, 18)
                        .build());
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.gui.setScreen(returnScreen);
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fillGradient(0, 0, width, height, 0xE60B0F16, 0xF2121822);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        extractBackground(graphics, mouseX, mouseY, partialTick);

        // Header
        graphics.fill(0, 0, width, HEADER_HEIGHT, 0xDD151A23);
        graphics.fill(0, HEADER_HEIGHT - 1, width, HEADER_HEIGHT, 0xFF3E4A5C);
        graphics.text(font, "Размышления · Simple Resource Network", 14, 8, PonderSceneBuilder.ACCENT_GOLD, false);
        graphics.text(
                font,
                "Нажмите на любой блок, чтобы посмотреть 3D-анимацию его работы (или удерживайте [W] в инвентаре)",
                14,
                21,
                0xFF9FB4C8,
                false);

        int viewTop = HEADER_HEIGHT + 4;
        int viewBottom = height - 8;
        int panelW = Math.min(520, width - 32);
        int panelLeft = (width - panelW) / 2;
        int perRow = Math.max(4, (panelW - 16 + CARD_GAP) / (CARD_SIZE + CARD_GAP));

        cards.clear();
        int cursorY = viewTop + 8 - scrollY;
        graphics.enableScissor(0, viewTop, width, viewBottom);
        try {
            for (PonderRegistry.CatalogGroup group : PonderRegistry.catalogGroups()) {
                graphics.fill(panelLeft, cursorY, panelLeft + panelW, cursorY + 14, 0xBB161D29);
                graphics.fill(panelLeft, cursorY, panelLeft + 3, cursorY + 14, group.accentColor());
                graphics.text(font, group.title(), panelLeft + 8, cursorY + 3, group.accentColor(), false);
                cursorY += 20;

                int col = 0;
                for (Item item : group.items()) {
                    if (!PonderRegistry.hasScenes(item)) {
                        continue;
                    }
                    int cx = panelLeft + 8 + col * (CARD_SIZE + CARD_GAP);
                    int cy = cursorY;
                    ItemStack stack = new ItemStack(item);
                    cards.add(new CardBounds(cx, cy, item, stack, group.accentColor()));

                    boolean hovered =
                            mouseX >= cx
                                    && mouseX < cx + CARD_SIZE
                                    && mouseY >= cy
                                    && mouseY < cy + CARD_SIZE
                                    && mouseY >= viewTop
                                    && mouseY <= viewBottom;
                    graphics.fill(cx, cy, cx + CARD_SIZE, cy + CARD_SIZE, hovered ? 0xFF283446 : 0xFF18202C);
                    graphics.outline(cx, cy, CARD_SIZE, CARD_SIZE, hovered ? 0xFFFFFFFF : group.accentColor());
                    graphics.item(stack, cx + 8, cy + 8);

                    int count = PonderRegistry.scenesFor(item).size();
                    if (count > 1) {
                        String badge = Integer.toString(count);
                        int bw = font.width(badge);
                        graphics.fill(
                                cx + CARD_SIZE - bw - 4,
                                cy + CARD_SIZE - 10,
                                cx + CARD_SIZE - 1,
                                cy + CARD_SIZE - 1,
                                0xCC0C1018);
                        graphics.text(font, badge, cx + CARD_SIZE - bw - 2, cy + CARD_SIZE - 9, 0xFFEAC87E, false);
                    }

                    col++;
                    if (col >= perRow) {
                        col = 0;
                        cursorY += CARD_SIZE + CARD_GAP;
                    }
                }
                if (col > 0) {
                    cursorY += CARD_SIZE + CARD_GAP;
                }
                cursorY += 6;
            }
            contentHeight = cursorY + scrollY - viewTop;
        } finally {
            graphics.disableScissor();
        }
        scrollY = Math.clamp(scrollY, 0, Math.max(0, contentHeight - (viewBottom - viewTop)));

        super.extractRenderState(graphics, mouseX, mouseY, partialTick);

        // Tooltip for hovered card
        if (mouseY >= viewTop && mouseY <= viewBottom) {
            for (CardBounds card : cards) {
                if (mouseX >= card.x()
                        && mouseX < card.x() + CARD_SIZE
                        && mouseY >= card.y()
                        && mouseY < card.y() + CARD_SIZE) {
                    List<PonderScene> list = PonderRegistry.scenesFor(card.item());
                    List<Component> tip = new ArrayList<>();
                    tip.add(card.stack().getHoverName().copy().withStyle(ChatFormatting.AQUA));
                    for (int i = 0; i < list.size(); i++) {
                        tip.add(Component.literal((i + 1) + ". " + list.get(i).title()).withStyle(ChatFormatting.GRAY));
                    }
                    tip.add(
                            Component.literal("Нажмите, чтобы посмотреть размышление")
                                    .withStyle(ChatFormatting.YELLOW));
                    graphics.setTooltipForNextFrame(
                            font, tip.stream().flatMap(l -> font.split(l, 240).stream()).toList(), mouseX, mouseY);
                    break;
                }
            }
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        if (super.mouseClicked(event, twice)) {
            return true;
        }
        if (event.button() == GLFW_MOUSE_BUTTON_LEFT && event.y() >= HEADER_HEIGHT + 4 && event.y() <= height - 8) {
            for (CardBounds card : cards) {
                if (event.x() >= card.x()
                        && event.x() < card.x() + CARD_SIZE
                        && event.y() >= card.y()
                        && event.y() < card.y() + CARD_SIZE) {
                    PonderScreen.openFor(card.item(), this);
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollYDelta) {
        if (scrollYDelta != 0) {
            int maxScroll = Math.max(0, contentHeight - (height - HEADER_HEIGHT - 12));
            scrollY = Math.clamp(scrollY + (scrollYDelta < 0 ? 22 : -22), 0, maxScroll);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollYDelta);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }
}
