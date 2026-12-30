package io.github.c_like_900.simpleresourcenetwork.spawncontrol.client;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.energycell.EnergyCellFeature;
import io.github.c_like_900.simpleresourcenetwork.spawncontrol.SpawnControlFeature;
import io.github.c_like_900.simpleresourcenetwork.spawncontrol.SpawnControlMath;
import io.github.c_like_900.simpleresourcenetwork.spawncontrol.SpawnerModulatorMenu;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/**
 * Configuration screen for the Pheromone Spawner Modulator (Феромонный модулятор спавнера): every spawn modifier
 * clearly displays its live network consumable cost per cycle.
 */
public final class SpawnerModulatorScreen extends AbstractContainerScreen<SpawnerModulatorMenu> {
    private static final int BG = 0xFF171B22;
    private static final int HEADER = 0xFF10151D;
    private static final int BORDER = 0xFF47576A;
    private static final int CARD = 0xFF1E242E;
    private static final int CYAN = 0xFF4BE5FF;
    private static final int GREEN = 0xFF56E394;
    private static final int GOLD = 0xFFF2C84B;
    private static final int RED = 0xFFFF665E;
    private static final int TEXT = 0xFFE8EFF6;
    private static final int MUTED = 0xFF8C9EAE;

    private int speedLevel;
    private int extraMobs;
    private boolean ignoreConditions;
    private boolean noAi;
    private boolean weakened;
    private boolean silent;
    private int redstoneMode;

    private DarkButton speedBtn;
    private DarkButton packBtn;
    private DarkButton ignoreBtn;
    private DarkButton noAiBtn;
    private DarkButton weakBtn;
    private DarkButton silentBtn;
    private DarkButton rsBtn;

    private final ItemStack sugarIcon = new ItemStack(Items.SUGAR);
    private final ItemStack fleshIcon = new ItemStack(Items.ROTTEN_FLESH);
    private final ItemStack redstoneIcon = new ItemStack(Items.REDSTONE);
    private final ItemStack pearlIcon = new ItemStack(Items.ENDER_PEARL);
    private final ItemStack spiderEyeIcon = new ItemStack(Items.SPIDER_EYE);
    private final ItemStack silentIcon = new ItemStack(EnergyCellFeature.ITEM.get());

    public SpawnerModulatorScreen(SpawnerModulatorMenu menu, Inventory inv, Component title) {
        super(menu, inv, title, SpawnerModulatorMenu.WIDTH, SpawnerModulatorMenu.HEIGHT);
        loadDraft(menu.getConfig());
    }

    private void loadDraft(SpawnControlMath.ModulatorConfig c) {
        this.speedLevel = c.speedLevel();
        this.extraMobs = c.extraMobs();
        this.ignoreConditions = c.ignoreConditions();
        this.noAi = c.noAi();
        this.weakened = c.weakened();
        this.silent = c.silent();
        this.redstoneMode = c.redstoneMode();
    }

    private SpawnControlMath.ModulatorConfig currentDraft() {
        return new SpawnControlMath.ModulatorConfig(
                speedLevel, extraMobs, ignoreConditions, noAi, weakened, silent, redstoneMode);
    }

    private void pushConfig() {
        ClientPacketDistributor.sendToServer(
                new SpawnControlFeature.ModulatorConfigPayload(menu.containerId, menu.getPos(), currentDraft()));
        refreshLabels();
    }

    @Override
    protected void init() {
        super.init();
        int x = leftPos;
        int y = topPos;

        speedBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.empty(),
                                        b -> {
                                            speedLevel = (speedLevel + 1) % (SpawnControlMath.MAX_SPEED_LEVEL + 1);
                                            pushConfig();
                                        })
                                .bounds(x + 12, y + 54, 146, 18)
                                .build());

        packBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.empty(),
                                        b -> {
                                            extraMobs = (extraMobs + 1) % (SpawnControlMath.MAX_EXTRA_MOBS + 1);
                                            pushConfig();
                                        })
                                .bounds(x + 12, y + 76, 146, 18)
                                .build());

        ignoreBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.empty(),
                                        b -> {
                                            ignoreConditions = !ignoreConditions;
                                            pushConfig();
                                        })
                                .bounds(x + 12, y + 98, 146, 18)
                                .build());

        noAiBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.empty(),
                                        b -> {
                                            noAi = !noAi;
                                            pushConfig();
                                        })
                                .bounds(x + 12, y + 120, 146, 18)
                                .build());

        weakBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.empty(),
                                        b -> {
                                            weakened = !weakened;
                                            pushConfig();
                                        })
                                .bounds(x + 12, y + 142, 146, 18)
                                .build());

        silentBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.empty(),
                                        b -> {
                                            silent = !silent;
                                            pushConfig();
                                        })
                                .bounds(x + 12, y + 164, 146, 18)
                                .build());

        rsBtn =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.empty(),
                                        b -> {
                                            redstoneMode = (redstoneMode + 1) % 3;
                                            pushConfig();
                                        })
                                .bounds(x + 12, y + 188, imageWidth - 24, 18)
                                .build());

        refreshLabels();
    }

    private void refreshLabels() {
        if (speedBtn == null) {
            return;
        }
        int intervalSec = Math.max(1, Math.round(SpawnControlMath.cycleIntervalTicks(speedLevel) / 20.0f));
        speedBtn.setMessage(Component.literal("Скорость: Ур." + speedLevel + " (~" + intervalSec + "с)"));
        packBtn.setMessage(Component.literal("Стая: " + SpawnControlMath.totalMobsPerCycle(extraMobs) + " моб./цикл"));
        ignoreBtn.setMessage(Component.literal(ignoreConditions ? "Игнор условий: ВКЛ" : "Игнор условий: ВЫКЛ"));
        noAiBtn.setMessage(Component.literal(noAi ? "Без ИИ (NoAI): ВКЛ" : "Без ИИ (NoAI): ВЫКЛ"));
        weakBtn.setMessage(Component.literal(weakened ? "Ослабление (1❤): ВКЛ" : "Ослабление (1❤): ВЫКЛ"));
        silentBtn.setMessage(Component.literal(silent ? "Тихий спавн: ВКЛ" : "Тихий спавн: ВЫКЛ"));
        rsBtn.setMessage(Component.literal("Редстоун: " + SpawnControlMath.redstoneLabel(redstoneMode)));
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        g.fillGradient(0, 0, width, height, 0xB80E1218, 0xCC0E1218);
        int x = leftPos;
        int y = topPos;
        g.fill(x, y, x + imageWidth, y + imageHeight, BG);
        g.outline(x, y, imageWidth, imageHeight, BORDER);
        g.fill(x + 2, y + 2, x + imageWidth - 2, y + 20, HEADER);

        g.text(font, Component.literal("Феромонный модулятор"), x + 10, y + 7, GREEN, false);
        String net = menu.isNetworkActive() ? "Сеть ✓" : "Нет сети";
        g.text(
                font,
                Component.literal(net),
                x + imageWidth - 10 - font.width(net),
                y + 7,
                menu.isNetworkActive() ? GREEN : RED,
                false);

        // Attached spawner info banner + countdown bar
        g.fill(x + 12, y + 24, x + imageWidth - 12, y + 48, CARD);
        g.outline(x + 12, y + 24, imageWidth - 24, 24, 0xFF334150);
        String mobTitle =
                !menu.isSpawnerAttached()
                        ? "Установите вплотную к спавнеру!"
                        : ("Рассадник: " + (menu.getMobName().isEmpty() ? "Пусто" : menu.getMobName()));
        g.text(font, Component.literal(mobTitle), x + 18, y + 29, menu.isSpawnerAttached() ? CYAN : RED, false);

        var cfg = currentDraft();
        String feStr = SpawnControlMath.cycleEnergyCost(cfg) + " FE/цикл";
        g.text(font, Component.literal(feStr), x + imageWidth - 18 - font.width(feStr), y + 29, GOLD, false);

        // Cycle progress bar
        int barX = x + 18;
        int barY = y + 41;
        int barW = imageWidth - 36;
        g.fill(barX, barY, barX + barW, barY + 3, 0xFF121821);
        float pct =
                menu.isActive()
                        ? Math.clamp(
                                1.0f - (menu.getCooldownTicks() / (float) Math.max(1, menu.getCycleTicks())), 0f, 1f)
                        : 0f;
        int fillW = Math.round(barW * pct);
        if (fillW > 0) {
            g.fill(barX, barY, barX + fillW, barY + 3, GREEN);
        }

        // Right-column consumable resource icons & costs — ALWAYS visible so players know what each toggle requires!
        int iconX = x + 162;
        int costX = x + 182;
        drawCostRow(
                g,
                sugarIcon,
                iconX,
                costX,
                y + 55,
                speedLevel > 0 ? ("Сахар ×" + speedLevel) : "Сахар ×1..3",
                speedLevel > 0 ? GOLD : MUTED);
        drawCostRow(
                g,
                fleshIcon,
                iconX,
                costX,
                y + 77,
                extraMobs > 0 ? ("Гнил. плоть ×" + (extraMobs * 2)) : "Гнил. плоть ×2/моб",
                extraMobs > 0 ? GOLD : MUTED);
        drawCostRow(g, redstoneIcon, iconX, costX, y + 99, "Кр. пыль ×2 + 60 FE", ignoreConditions ? GOLD : MUTED);
        int plannedXp = SpawnControlMath.NO_AI_XP_PER_MOB * SpawnControlMath.totalMobsPerCycle(extraMobs);
        drawCostRow(g, pearlIcon, iconX, costX, y + 121, plannedXp + " XP / Жемчуг", noAi ? CYAN : MUTED);
        drawCostRow(g, spiderEyeIcon, iconX, costX, y + 143, "Паучий глаз ×1", weakened ? GOLD : MUTED);
        drawCostRow(g, silentIcon, iconX, costX, y + 165, "+40 FE / цикл", silent ? GOLD : MUTED);

        // Bottom status/warning footer
        String footer =
                !menu.getWarningText().isEmpty()
                        ? menu.getWarningText()
                        : (menu.isActive() ? "Модулятор активен · цикл идёт" : "Ожидание активации");
        int fCol = !menu.getWarningText().isEmpty() ? RED : (menu.isActive() ? GREEN : MUTED);
        g.text(font, Component.literal(footer), x + 12, y + 213, fCol, false);
    }

    private void drawCostRow(
            GuiGraphicsExtractor g, ItemStack icon, int iconX, int textX, int rowY, String text, int color) {
        g.item(icon, iconX, rowY);
        g.text(font, Component.literal(text), textX, rowY + 4, color, false);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor g, int mouseX, int mouseY) {}
}
