package io.github.c_like_900.simpleresourcenetwork.spawncontrol.client;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.spawncontrol.SpawnControlFeature;
import io.github.c_like_900.simpleresourcenetwork.spawncontrol.SpawnControlMath;
import io.github.c_like_900.simpleresourcenetwork.spawncontrol.SpawnSuppressorMenu;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/** Configuration screen for the Spawn Suppressor (Подавитель спавна). */
public final class SpawnSuppressorScreen extends AbstractContainerScreen<SpawnSuppressorMenu> {
    private static final int BG = 0xFF171B22;
    private static final int HEADER = 0xFF10151D;
    private static final int BORDER = 0xFF47576A;
    private static final int CARD = 0xFF1E242E;
    private static final int CYAN = 0xFF4BE5FF;
    private static final int VIOLET = 0xFFC084FC;
    private static final int GREEN = 0xFF56E394;
    private static final int RED = 0xFFFF665E;
    private static final int GOLD = 0xFFF2C84B;
    private static final int TEXT = 0xFFE8EFF6;
    private static final int MUTED = 0xFF8C9EAE;

    private int draftRadius;
    private int draftFilter;
    private int draftRs;
    private boolean draftBounds;
    private DarkButton filterBtn;
    private DarkButton rsBtn;
    private DarkButton boundsBtn;

    public SpawnSuppressorScreen(SpawnSuppressorMenu menu, Inventory inv, Component title) {
        super(menu, inv, title, SpawnSuppressorMenu.WIDTH, SpawnSuppressorMenu.HEIGHT);
        loadDraft(menu.getConfig());
    }

    private void loadDraft(SpawnControlMath.SuppressorConfig c) {
        this.draftRadius = c.radius();
        this.draftFilter = c.filterMode();
        this.draftRs = c.redstoneMode();
        this.draftBounds = c.showBounds();
    }

    private void pushConfig() {
        var cfg = new SpawnControlMath.SuppressorConfig(draftRadius, draftFilter, draftRs, draftBounds);
        ClientPacketDistributor.sendToServer(
                new SpawnControlFeature.SuppressorConfigPayload(menu.containerId, menu.getPos(), cfg));
    }

    @Override
    protected void init() {
        super.init();
        int x = leftPos;
        int y = topPos;

        addRenderableWidget(
                DarkButton.builder(
                                Component.literal("-8"),
                                b -> {
                                    draftRadius = Math.max(SpawnControlMath.MIN_SUPPRESSOR_RADIUS, draftRadius - 8);
                                    pushConfig();
                                })
                        .bounds(x + 12, y + 34, 34, 20)
                        .build());
        addRenderableWidget(
                DarkButton.builder(
                                Component.literal("+8"),
                                b -> {
                                    draftRadius = Math.min(SpawnControlMath.MAX_SUPPRESSOR_RADIUS, draftRadius + 8);
                                    pushConfig();
                                })
                        .bounds(x + 230, y + 34, 34, 20)
                        .build());

        filterBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("Фильтр: " + SpawnControlMath.filterLabel(draftFilter)),
                                        b -> {
                                            draftFilter = (draftFilter + 1) % 3;
                                            filterBtn.setMessage(
                                                    Component.literal(
                                                            "Фильтр: " + SpawnControlMath.filterLabel(draftFilter)));
                                            pushConfig();
                                        })
                                .bounds(x + 12, y + 62, 252, 20)
                                .build());

        rsBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("Редстоун: " + SpawnControlMath.redstoneLabel(draftRs)),
                                        b -> {
                                            draftRs = (draftRs + 1) % 3;
                                            rsBtn.setMessage(
                                                    Component.literal(
                                                            "Редстоун: " + SpawnControlMath.redstoneLabel(draftRs)));
                                            pushConfig();
                                        })
                                .bounds(x + 12, y + 88, 252, 20)
                                .build());

        boundsBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal(draftBounds ? "Граница зоны: ВКЛ" : "Граница зоны: ВЫКЛ"),
                                        b -> {
                                            draftBounds = !draftBounds;
                                            boundsBtn.setMessage(
                                                    Component.literal(
                                                            draftBounds ? "Граница зоны: ВКЛ" : "Граница зоны: ВЫКЛ"));
                                            pushConfig();
                                        })
                                .bounds(x + 12, y + 114, 252, 20)
                                .build());
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        g.fillGradient(0, 0, width, height, 0xB80E1218, 0xCC0E1218);
        int x = leftPos;
        int y = topPos;
        g.fill(x, y, x + imageWidth, y + imageHeight, BG);
        g.outline(x, y, imageWidth, imageHeight, BORDER);
        g.fill(x + 2, y + 2, x + imageWidth - 2, y + 20, HEADER);

        g.text(font, Component.literal("Подавитель спавна"), x + 10, y + 7, VIOLET, false);
        String net = menu.isNetworkActive() ? "Сеть ✓" : "Нет сети";
        g.text(
                font,
                Component.literal(net),
                x + imageWidth - 10 - font.width(net),
                y + 7,
                menu.isNetworkActive() ? GREEN : RED,
                false);

        // Radius readout between -8 / +8
        g.fill(x + 50, y + 34, x + 226, y + 54, CARD);
        g.outline(x + 50, y + 34, 176, 20, 0xFF334150);
        g.centeredText(font, Component.literal("Радиус: " + draftRadius + " блоков"), x + 138, y + 40, CYAN);

        // Telemetry footer card
        g.fill(x + 12, y + 142, x + imageWidth - 12, y + 176, CARD);
        g.outline(x + 12, y + 142, imageWidth - 24, 34, 0xFF334150);
        int drain = SpawnControlMath.suppressorDrainPerTick(draftRadius);
        String line1 = (menu.isActive() ? "Активен (без света)" : "Приостановлен") + " · " + drain + " FE/т";
        g.text(font, Component.literal(line1), x + 18, y + 148, menu.isActive() ? GREEN : GOLD, false);
        g.text(
                font,
                Component.literal("Подавлено естественных спавнов: " + menu.getBlockedCount()),
                x + 18,
                y + 161,
                MUTED,
                false);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor g, int mouseX, int mouseY) {}
}
