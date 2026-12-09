package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.blockentity.WirelessTransceiverBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.client.gui.HudCardAnchor;
import io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.item.NetworkLinkData;
import io.github.c_like_900.simpleresourcenetwork.item.NetworkLinkerItem;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

import java.util.List;

/** Anchors a fixed-size HUD card above/right of the aimed transceiver's projected center. */
public class TransceiverHudOverlay {

    public static void onRenderGuiPost(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }

        Player player = mc.player;
        ItemStack held = player.getMainHandItem();
        if (!held.is(ModItems.NETWORK_LINKER.get())) {
            held = player.getOffhandItem();
            if (!held.is(ModItems.NETWORK_LINKER.get())) {
                return;
            }
        }

        BlockPos pos = null;
        WirelessTransceiverBlockEntity transceiver = null;
        HitResult hit = mc.hitResult;
        if (hit instanceof BlockHitResult blockHit
                && blockHit.getType() == HitResult.Type.BLOCK
                && mc.level.getBlockEntity(blockHit.getBlockPos())
                        instanceof WirelessTransceiverBlockEntity directTransceiver) {
            pos = blockHit.getBlockPos();
            transceiver = directTransceiver;
        } else {
            NetworkLinkData pending = held.get(ModDataComponents.NETWORK_LINK.get());
            if (pending != null) {
                BlockPos aimedPos =
                        NetworkLinkerItem.findAimedTransceiver(
                                mc.level, player, pending, NetworkLinkerItem.THROUGH_BLOCK_LINK_RANGE);
                if (aimedPos != null
                        && mc.level.getBlockEntity(aimedPos) instanceof WirelessTransceiverBlockEntity aimedRelay) {
                    pos = aimedPos;
                    transceiver = aimedRelay;
                }
            }
        }
        if (pos == null || transceiver == null) {
            return;
        }

        var camera = mc.gameRenderer.mainCamera();
        Vec3 center = Vec3.atCenterOf(pos);
        Vec3 relative = center.subtract(camera.position());
        var forward = camera.forwardVector();
        double forwardDistance = relative.x * forward.x() + relative.y * forward.y() + relative.z * forward.z();
        if (!camera.isInitialized() || forwardDistance <= 0.05) {
            return;
        }
        // Use the same current-frame camera projection as vanilla waypoints; no previous-frame render capture.
        Vec3 projected = mc.gameRenderer.projectPointToScreen(center);
        renderOverlay(event.getGuiGraphics(), mc, held, transceiver, pos, projected);
    }

    private static void renderOverlay(
            GuiGraphicsExtractor extractor,
            Minecraft mc,
            ItemStack held,
            WirelessTransceiverBlockEntity transceiver,
            BlockPos pos,
            Vec3 projected) {
        boolean isDimensional = transceiver.isDimensional();
        int accentColor = transceiver.getRelayChannel().color();

        ItemStack iconStack =
                new ItemStack(
                        isDimensional ? ModItems.DIMENSIONAL_TRANSCEIVER.get() : ModItems.WIRELESS_TRANSCEIVER.get());
        Component title =
                transceiver
                        .getDisplayName()
                        .copy()
                        .append(" · " + transceiver.getConnectionCount() + "/" + transceiver.getLinkCapacity());

        List<WirelessTransceiverBlockEntity.TargetLink> targets = transceiver.getTargets();
        boolean hasTarget = !targets.isEmpty();
        WirelessTransceiverBlockEntity.TargetLink target = hasTarget ? targets.get(0) : null;
        int status = transceiver.getConnectionStatus();
        boolean active = transceiver.isNetworkActive();

        // 1. Status row
        Component statusBullet;
        Component statusText;
        int statusColor;

        if (!hasTarget) {
            statusBullet = Component.literal("○ ").withStyle(ChatFormatting.DARK_GRAY);
            statusText = Component.literal("Нет связи").withStyle(ChatFormatting.GRAY);
            statusColor = 0xFFAAAAAA;
        } else {
            statusBullet = Component.literal("● ");
            switch (status) {
                case 1 -> {
                    statusColor = active ? 0xFF55FF55 : 0xFF88CCEE;
                    statusText =
                            Component.literal(active ? "Связь активна" : "Ожидание сети")
                                    .withStyle(active ? ChatFormatting.GREEN : ChatFormatting.AQUA);
                }
                case 2 -> {
                    statusColor = 0xFFFFAA00;
                    statusText = Component.literal("Межмирная связь").withStyle(ChatFormatting.GOLD);
                }
                case 3 -> {
                    statusColor = 0xFFFF6666;
                    statusText =
                            Component.literal("Вне радиуса (" + transceiver.getLinkRange() + " бл.)")
                                    .withStyle(ChatFormatting.RED);
                }
                case 4 -> {
                    statusColor = 0xFFFF8866;
                    statusText = Component.literal("Цель не найдена").withStyle(ChatFormatting.RED);
                }
                default -> {
                    statusColor = 0xFFAAAAAA;
                    statusText = Component.literal("Ожидание подключения").withStyle(ChatFormatting.GRAY);
                }
            }
        }

        // 2. Target coordinates row
        Component coordText;
        if (hasTarget && target != null) {
            coordText =
                    Component.literal(
                                    String.format(
                                            "Цель 1/" + transceiver.getConnectionCount() + ": [%d, %d, %d]",
                                            target.pos().getX(),
                                            target.pos().getY(),
                                            target.pos().getZ()))
                            .withStyle(ChatFormatting.WHITE);
        } else {
            coordText = Component.literal("Цель: Не привязано").withStyle(ChatFormatting.DARK_GRAY);
        }

        // 3. Distance / Dimension row
        Component distText;
        int distColor = 0xFF88CCEE;
        if (hasTarget && target != null) {
            if (!target.dimension().equals(mc.level.dimension())) {
                String dimName = NetworkLinkerRenderer.getDimensionName(target.dimension());
                distColor = NetworkLinkerRenderer.getDimensionColor(target.dimension());
                distText = Component.literal("Мир: " + dimName);
            } else {
                int dist = transceiver.getDistance(target);
                if (dist > transceiver.getLinkRange()) {
                    distColor = 0xFFFFAA00;
                    distText = Component.literal("Дистанция: " + dist + " бл. (Вектор)").withStyle(ChatFormatting.GOLD);
                } else {
                    distColor = 0xFF88CCEE;
                    distText = Component.literal("Дистанция: " + dist + " бл.").withStyle(ChatFormatting.AQUA);
                }
            }
        } else {
            distText =
                    Component.literal("Канал: " + transceiver.getRelayChannel().label())
                            .withStyle(ChatFormatting.DARK_GRAY);
        }

        // 4. Energy drain row
        Component drainText;
        if (hasTarget) {
            int drain = transceiver.getEnergyDrain();
            if (active) {
                drainText = Component.literal("Расход: " + drain + " FE/t").withStyle(ChatFormatting.YELLOW);
            } else {
                drainText = Component.literal("Расход: " + drain + " FE/t (Сеть выкл.)").withStyle(ChatFormatting.GRAY);
            }
        } else {
            drainText = Component.literal("Расход: 0 FE/t").withStyle(ChatFormatting.DARK_GRAY);
        }

        // 5. Interactive hint row
        NetworkLinkData pending = held.get(ModDataComponents.NETWORK_LINK.get());
        Component hintText;
        if (pending != null) {
            if (pos.equals(pending.pos()) && mc.level.dimension().identifier().toString().equals(pending.dimension())) {
                hintText = Component.literal("1-й блок выбран • выберите 2-й").withStyle(ChatFormatting.GOLD);
            } else {
                hintText = Component.literal("ПКМ: связать с 1-м ретранслятором").withStyle(ChatFormatting.YELLOW);
            }
        } else if (hasTarget) {
            hintText = Component.literal("ПКМ: связать • Shift+ПКМ: сброс").withStyle(ChatFormatting.GRAY);
        } else {
            hintText = Component.literal("ПКМ: выбрать для связывания").withStyle(ChatFormatting.GRAY);
        }

        // Layout measurements
        int maxW = mc.font.width(title) + 28;
        maxW = Math.max(maxW, mc.font.width(statusBullet) + mc.font.width(statusText) + 12);
        maxW = Math.max(maxW, mc.font.width(coordText) + 12);
        maxW = Math.max(maxW, mc.font.width(distText) + 12);
        maxW = Math.max(maxW, mc.font.width(drainText) + 12);
        maxW = Math.max(maxW, mc.font.width(hintText) + 12);

        int boxWidth = Math.max(148, maxW + 6);
        int boxHeight = 84;

        var anchor =
                HudCardAnchor.position(
                        projected.x, projected.y, extractor.guiWidth(), extractor.guiHeight(), boxWidth, boxHeight);
        if (anchor == null) {
            return;
        }
        int boxX = anchor.x();
        int boxY = anchor.y();

        // Background panel (Semi-transparent dark tech slate)
        extractor.fill(boxX, boxY, boxX + boxWidth, boxY + boxHeight, 0xEE111217);

        // Header strip
        extractor.fill(boxX + 1, boxY + 1, boxX + boxWidth - 1, boxY + 20, 0x22000000 | (accentColor & 0x00FFFFFF));

        // Border: outer accent + inner highlight
        extractor.outline(boxX, boxY, boxWidth, boxHeight, 0xFF000000 | accentColor);
        extractor.outline(boxX + 1, boxY + 1, boxWidth - 2, boxHeight - 2, 0x33FFFFFF);

        // Header content
        extractor.item(iconStack, boxX + 3, boxY + 2);
        extractor.text(mc.font, title, boxX + 23, boxY + 6, accentColor, false);

        // Header separator
        extractor.fill(boxX + 3, boxY + 21, boxX + boxWidth - 3, boxY + 22, 0x44FFFFFF);

        // Content rows
        int rowX = boxX + 6;
        int curY = boxY + 25;

        // Row 1: Status
        extractor.text(mc.font, statusBullet, rowX, curY, statusColor, false);
        extractor.text(mc.font, statusText, rowX + mc.font.width(statusBullet), curY, statusColor, false);
        curY += 10;

        // Row 2: Coordinates
        extractor.text(mc.font, coordText, rowX, curY, 0xFFE0E0E0, false);
        curY += 10;

        // Row 3: Distance / Dimension
        extractor.text(mc.font, distText, rowX, curY, distColor, false);
        curY += 10;

        // Row 4: Energy Drain
        extractor.text(mc.font, drainText, rowX, curY, 0xFFFFAA00, false);
        curY += 12;

        // Hint separator & text
        extractor.fill(boxX + 4, curY - 2, boxX + boxWidth - 4, curY - 1, 0x22FFFFFF);
        extractor.text(mc.font, hintText, rowX, curY, 0xFF777788, false);
    }
}
