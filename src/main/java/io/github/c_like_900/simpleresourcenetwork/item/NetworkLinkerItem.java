package io.github.c_like_900.simpleresourcenetwork.item;

import io.github.c_like_900.simpleresourcenetwork.block.DimensionalTransceiverBlock;
import io.github.c_like_900.simpleresourcenetwork.block.WirelessTransceiverBlock;
import io.github.c_like_900.simpleresourcenetwork.blockentity.WirelessTransceiverBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents;
import io.github.c_like_900.simpleresourcenetwork.network.FieldWirelessLink;
import io.github.c_like_900.simpleresourcenetwork.network.IFieldWirelessMachine;
import io.github.c_like_900.simpleresourcenetwork.teleport.QuantumPadBlockEntity;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.function.Consumer;

/**
 * Network Linker ("Сетевой связыватель"): Tool used to wirelessly link two Network Transceivers. 1. Right-click on
 * transceiver 1 to select source. 2. Right-click on transceiver 2 to establish bidirectional connection. Range for
 * Wireless Transceivers: range is set by controller development. Shift + Right-Click on a transceiver unlinks it. Shift
 * + Right-Click in air clears selection.
 */
public class NetworkLinkerItem extends Item {
    public static final double THROUGH_BLOCK_LINK_RANGE = 96.0;
    private static final double SNAP_RADIUS = 0.55;
    private static final double SNAP_ANGLE_RAD = Math.toRadians(2.6);

    public NetworkLinkerItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    /**
     * Finds the wireless/dimensional transceiver closest to the player's crosshair ray (even through solid blocks),
     * excluding the already-selected source transceiver in {@code pending}.
     */
    public static @Nullable BlockPos findAimedTransceiver(
            Level level, Player player, @Nullable NetworkLinkData pending, double maxDistance) {
        if (level == null || player == null || maxDistance <= 0.0) {
            return null;
        }
        BlockPos excludePos =
                pending != null && pending.dimension().equals(level.dimension().identifier().toString())
                        ? pending.pos()
                        : null;
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        Vec3 rayEnd = eye.add(look.scale(maxDistance));

        BlockPos playerPos = player.blockPosition();
        int radius = Math.min(112, (int) Math.ceil(maxDistance));
        int minChunkX = (playerPos.getX() - radius) >> 4;
        int maxChunkX = (playerPos.getX() + radius) >> 4;
        int minChunkZ = (playerPos.getZ() - radius) >> 4;
        int maxChunkZ = (playerPos.getZ() + radius) >> 4;

        BlockPos bestPos = null;
        double bestAngle = Double.MAX_VALUE;
        double bestAlong = Double.MAX_VALUE;

        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                if (!level.hasChunk(cx, cz)) {
                    continue;
                }
                LevelChunk chunk = level.getChunk(cx, cz);
                for (Map.Entry<BlockPos, BlockEntity> entry : chunk.getBlockEntities().entrySet()) {
                    if (!(entry.getValue() instanceof WirelessTransceiverBlockEntity)) {
                        continue;
                    }
                    BlockPos candidatePos = entry.getKey();
                    if (candidatePos.equals(excludePos)) {
                        continue;
                    }
                    Vec3 center = Vec3.atCenterOf(candidatePos);
                    Vec3 toCenter = center.subtract(eye);
                    double along = toCenter.dot(look);
                    if (along <= 0.25 || along > maxDistance) {
                        continue;
                    }
                    Vec3 closest = eye.add(look.scale(along));
                    double perp = closest.distanceTo(center);
                    double angle = Math.atan2(perp, along);
                    boolean directHit = new AABB(candidatePos).clip(eye, rayEnd).isPresent();
                    if (!directHit && perp > SNAP_RADIUS && angle > SNAP_ANGLE_RAD) {
                        continue;
                    }
                    if (angle < bestAngle - 1e-4 || (Math.abs(angle - bestAngle) <= 1e-4 && along < bestAlong)) {
                        bestAngle = angle;
                        bestAlong = along;
                        bestPos = candidatePos;
                    }
                }
            }
        }
        return bestPos;
    }

    private InteractionResult handleQuantumPadLink(
            Level level, Player player, ItemStack stack, BlockPos pos, QuantumPadBlockEntity pad) {
        if (player != null && player.isShiftKeyDown()) {
            if (!level.isClientSide()) {
                if (pad.unlinkPartner()) {
                    player.sendOverlayMessage(
                            Component.literal("Связь квантовой плиты разорвана").withStyle(ChatFormatting.RED));
                    level.playSound(null, pos, SoundEvents.ITEM_BREAK.value(), SoundSource.BLOCKS, 0.8f, 1.0f);
                } else {
                    player.sendOverlayMessage(
                            Component.literal("Эта плита ещё не связана").withStyle(ChatFormatting.YELLOW));
                }
            }
            return InteractionResult.SUCCESS;
        }
        NetworkLinkData pending = stack.get(ModDataComponents.NETWORK_LINK.get());
        String currentDim = level.dimension().identifier().toString();
        if (pending == null) {
            if (!level.isClientSide() && player != null) {
                stack.set(ModDataComponents.NETWORK_LINK.get(), new NetworkLinkData(pos, currentDim));
                level.playSound(null, pos, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 0.6f, 1.4f);
                player.sendOverlayMessage(
                        Component.literal("Квантовая плита 1 выбрана — кликните по второй плите (1:1)")
                                .withStyle(ChatFormatting.AQUA));
            }
            return InteractionResult.SUCCESS;
        }
        if (!level.isClientSide() && player != null) {
            if (pending.pos().equals(pos) && pending.dimension().equals(currentDim)) {
                stack.remove(ModDataComponents.NETWORK_LINK.get());
                player.sendOverlayMessage(Component.literal("Выбор сброшен").withStyle(ChatFormatting.GRAY));
                return InteractionResult.SUCCESS;
            }
            QuantumPadBlockEntity first =
                    QuantumPadBlockEntity.resolvePad(level.getServer(), pending.pos(), pending.dimension(), true);
            stack.remove(ModDataComponents.NETWORK_LINK.get());
            if (first == null) {
                player.sendOverlayMessage(
                        Component.literal("Исходная квантовая плита не найдена — выберите пару заново")
                                .withStyle(ChatFormatting.RED));
                return InteractionResult.SUCCESS;
            }
            QuantumPadBlockEntity.linkPair(first, pad);
            level.playSound(null, pos, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 0.8f, 1.35f);
            player.sendOverlayMessage(
                    Component.literal("Квантовые плиты связаны 1:1! Встаньте на плиту на 2с для переноса")
                            .withStyle(ChatFormatting.GREEN));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        Player player = context.getPlayer();
        ItemStack stack = context.getItemInHand();
        BlockState state = level.getBlockState(pos);

        // 1-to-1 Quantum Pad linking (A <-> B) via Network Linker
        if (level.getBlockEntity(pos) instanceof QuantumPadBlockEntity pad) {
            return handleQuantumPadLink(level, player, stack, pos, pad);
        }

        // 1-click Field Wireless Link on portable field machines (Matter Projector / Spatial Quarry)
        if (level.getBlockEntity(pos) instanceof IFieldWirelessMachine fieldMachine) {
            return handleFieldMachineLink(level, player, stack, pos, fieldMachine);
        }

        if (!(state.getBlock() instanceof WirelessTransceiverBlock
                || state.getBlock() instanceof DimensionalTransceiverBlock)) {
            if (player != null && !player.isShiftKeyDown()) {
                NetworkLinkData pending = stack.get(ModDataComponents.NETWORK_LINK.get());
                if (pending != null) {
                    BlockPos aimedPos = findAimedTransceiver(level, player, pending, THROUGH_BLOCK_LINK_RANGE);
                    if (aimedPos != null
                            && level.getBlockEntity(aimedPos) instanceof WirelessTransceiverBlockEntity aimed) {
                        return linkOrUnlink(level, player, stack, pending, aimedPos, aimed);
                    }
                }
            }
            return super.useOn(context);
        }

        BlockEntity targetEntity = level.getBlockEntity(pos);
        if (!(targetEntity instanceof WirelessTransceiverBlockEntity transceiver)) {
            return super.useOn(context);
        }

        // Shift + Right-Click on transceiver -> UNLINK ALL
        if (player != null && player.isShiftKeyDown()) {
            if (!level.isClientSide()) {
                int count = transceiver.getConnectionCount();
                if (count > 0) {
                    transceiver.unlinkAll();
                    player.sendOverlayMessage(
                            Component.literal("Все связи ретранслятора разорваны (" + count + ")!")
                                    .withStyle(ChatFormatting.RED));
                    level.playSound(
                            null,
                            pos.getX() + 0.5,
                            pos.getY() + 0.5,
                            pos.getZ() + 0.5,
                            SoundEvents.ITEM_BREAK,
                            SoundSource.BLOCKS,
                            0.9F,
                            1.0F);
                } else {
                    player.sendOverlayMessage(
                            Component.literal("Этот ретранслятор не имеет активных связей.")
                                    .withStyle(ChatFormatting.YELLOW));
                }
            }
            return InteractionResult.SUCCESS;
        }

        // Normal Right-Click on transceiver -> LINKING
        NetworkLinkData pending = stack.get(ModDataComponents.NETWORK_LINK.get());

        if (pending == null) {
            // STEP 1: Select first transceiver
            if (!level.isClientSide() && player != null) {
                String dimension = level.dimension().identifier().toString();
                stack.set(ModDataComponents.NETWORK_LINK.get(), new NetworkLinkData(pos, dimension));
                level.playSound(
                        null,
                        pos.getX() + 0.5,
                        pos.getY() + 0.5,
                        pos.getZ() + 0.5,
                        SoundEvents.SCULK_CLICKING,
                        SoundSource.BLOCKS,
                        1.0F,
                        1.4F);
                player.sendOverlayMessage(
                        Component.literal(
                                        "Выбран 1-й ретранслятор: ["
                                                + pos.getX()
                                                + ", "
                                                + pos.getY()
                                                + ", "
                                                + pos.getZ()
                                                + "]. Выберите 2-й для связи...")
                                .withStyle(ChatFormatting.AQUA));
            }
            return InteractionResult.SUCCESS;
        }
        return linkOrUnlink(level, player, stack, pending, pos, transceiver);
    }

    private InteractionResult linkOrUnlink(
            Level level,
            @Nullable Player player,
            ItemStack stack,
            NetworkLinkData pending,
            BlockPos pos,
            WirelessTransceiverBlockEntity transceiver) {
        // STEP 2: Link to second transceiver
        BlockPos firstPos = pending.pos();
        String firstDimStr = pending.dimension();

        if (pos.equals(firstPos) && level.dimension().identifier().toString().equals(firstDimStr)) {
            if (!level.isClientSide() && player != null) {
                player.sendOverlayMessage(
                        Component.literal("Нельзя связать ретранслятор с самим собой!").withStyle(ChatFormatting.RED));
                level.playSound(
                        null,
                        pos.getX() + 0.5,
                        pos.getY() + 0.5,
                        pos.getZ() + 0.5,
                        SoundEvents.DISPENSER_FAIL,
                        SoundSource.BLOCKS,
                        1.0F,
                        1.0F);
            }
            return InteractionResult.SUCCESS;
        }

        if (!level.isClientSide() && player != null) {
            MinecraftServer server = level.getServer();
            Identifier firstDimId = Identifier.tryParse(firstDimStr);
            ResourceKey<Level> firstDimKey =
                    firstDimId != null ? ResourceKey.create(Registries.DIMENSION, firstDimId) : level.dimension();
            Level firstLevel =
                    firstDimKey.equals(level.dimension())
                            ? level
                            : (server != null ? server.getLevel(firstDimKey) : null);

            if (firstLevel == null || !firstLevel.isLoaded(firstPos)) {
                player.sendOverlayMessage(
                        Component.literal("Первый ретранслятор выгружен или не найден! Сброс выбора.")
                                .withStyle(ChatFormatting.RED));
                stack.remove(ModDataComponents.NETWORK_LINK.get());
                return InteractionResult.SUCCESS;
            }

            BlockEntity firstBe = firstLevel.getBlockEntity(firstPos);
            if (!(firstBe instanceof WirelessTransceiverBlockEntity firstTransceiver)) {
                player.sendOverlayMessage(
                        Component.literal("Первый блок больше не является ретранслятором! Сброс выбора.")
                                .withStyle(ChatFormatting.RED));
                stack.remove(ModDataComponents.NETWORK_LINK.get());
                return InteractionResult.SUCCESS;
            }

            // If already linked together -> TOGGLE DISCONNECT
            if (firstTransceiver.hasTarget(level.dimension(), pos) || transceiver.hasTarget(firstDimKey, firstPos)) {
                firstTransceiver.removeConnection(level.dimension(), pos);
                transceiver.removeConnection(firstDimKey, firstPos);
                stack.remove(ModDataComponents.NETWORK_LINK.get());
                player.sendOverlayMessage(
                        Component.literal("Связь между ретрансляторами разорвана!").withStyle(ChatFormatting.YELLOW));
                level.playSound(
                        null,
                        pos.getX() + 0.5,
                        pos.getY() + 0.5,
                        pos.getZ() + 0.5,
                        SoundEvents.ITEM_BREAK,
                        SoundSource.BLOCKS,
                        0.9F,
                        1.0F);
                return InteractionResult.SUCCESS;
            }

            boolean sameDim = firstLevel.dimension().equals(level.dimension());
            boolean dimensional = firstTransceiver.isDimensional() && transceiver.isDimensional();

            if (!sameDim && !dimensional) {
                player.sendOverlayMessage(
                        Component.literal("Обычные ретрансляторы работают только в одном измерении!")
                                .withStyle(ChatFormatting.RED));
                level.playSound(
                        null,
                        pos.getX() + 0.5,
                        pos.getY() + 0.5,
                        pos.getZ() + 0.5,
                        SoundEvents.DISPENSER_FAIL,
                        SoundSource.BLOCKS,
                        1.0F,
                        0.8F);
                return InteractionResult.SUCCESS;
            }

            double distanceBlocks = sameDim ? Math.sqrt(firstPos.distSqr(pos)) : -1;
            int linkRange = Math.max(firstTransceiver.getLinkRange(), transceiver.getLinkRange());
            if (!dimensional && distanceBlocks > linkRange) {
                player.sendOverlayMessage(
                        Component.literal(
                                        "Слишком далеко! Радиус линии — "
                                                + linkRange
                                                + " блоков (текущая: "
                                                + (int) Math.round(distanceBlocks)
                                                + " бл.)")
                                .withStyle(ChatFormatting.RED));
                level.playSound(
                        null,
                        pos.getX() + 0.5,
                        pos.getY() + 0.5,
                        pos.getZ() + 0.5,
                        SoundEvents.DISPENSER_FAIL,
                        SoundSource.BLOCKS,
                        1.0F,
                        0.8F);
                return InteractionResult.SUCCESS;
            }

            // Reject without changing either endpoint. A new receiver may inherit a pattern channel.
            if (!firstTransceiver.canAddConnection() || !transceiver.canAddConnection()) {
                player.sendOverlayMessage(
                        Component.literal("Нет свободных связей. Развивайте оба ретранслятора: 1 / 2 / 4 / 8.")
                                .withStyle(ChatFormatting.RED));
                return InteractionResult.SUCCESS;
            }
            if (!WirelessTransceiverBlockEntity.channelsCompatible(firstTransceiver, transceiver)) {
                player.sendOverlayMessage(
                        Component.literal("Каналы ретрансляторов различаются: ресурсы / оранжевые / зелёные шаблоны.")
                                .withStyle(ChatFormatting.RED));
                return InteractionResult.SUCCESS;
            }
            if (!WirelessTransceiverBlockEntity.linkBidirectional(firstTransceiver, transceiver)) {
                player.sendOverlayMessage(
                        Component.literal("Связь изменилась. Попробуйте снова.").withStyle(ChatFormatting.RED));
                return InteractionResult.SUCCESS;
            }

            // Clear tool
            stack.remove(ModDataComponents.NETWORK_LINK.get());

            String distMsg = sameDim ? ((int) Math.round(distanceBlocks) + " бл.") : "межмир.";
            player.sendOverlayMessage(
                    Component.literal("Ретрансляторы успешно связаны! (" + distMsg + ")")
                            .withStyle(ChatFormatting.GREEN));
            level.playSound(
                    null,
                    pos.getX() + 0.5,
                    pos.getY() + 0.5,
                    pos.getZ() + 0.5,
                    SoundEvents.SCULK_BLOCK_CHARGE,
                    SoundSource.BLOCKS,
                    1.0F,
                    1.2F);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        NetworkLinkData pending = stack.get(ModDataComponents.NETWORK_LINK.get());
        if (player.isShiftKeyDown()) {
            if (pending != null) {
                stack.remove(ModDataComponents.NETWORK_LINK.get());
                if (!level.isClientSide()) {
                    player.sendOverlayMessage(
                            Component.literal("Выбор ретранслятора сброшен.").withStyle(ChatFormatting.GRAY));
                    level.playSound(
                            null,
                            player.getX(),
                            player.getY(),
                            player.getZ(),
                            SoundEvents.UI_BUTTON_CLICK,
                            SoundSource.PLAYERS,
                            0.6F,
                            1.0F);
                }
                return InteractionResult.SUCCESS;
            }
        } else if (pending != null) {
            BlockPos aimedPos = findAimedTransceiver(level, player, pending, THROUGH_BLOCK_LINK_RANGE);
            if (aimedPos != null && level.getBlockEntity(aimedPos) instanceof WirelessTransceiverBlockEntity aimed) {
                return linkOrUnlink(level, player, stack, pending, aimedPos, aimed);
            }
        }
        return super.use(level, player, hand);
    }

    private InteractionResult handleFieldMachineLink(
            Level level, Player player, ItemStack stack, BlockPos pos, IFieldWirelessMachine fieldMachine) {
        if (player != null && player.isShiftKeyDown()) {
            if (!level.isClientSide()) {
                if (fieldMachine.hasRemoteRelay()) {
                    fieldMachine.setRemoteRelay(null);
                    FieldWirelessLink.unregisterMachine(level, pos);
                    player.sendOverlayMessage(
                            Component.literal("Полевая связь машины отключена").withStyle(ChatFormatting.YELLOW));
                    level.playSound(null, pos, SoundEvents.ITEM_BREAK.value(), SoundSource.BLOCKS, 0.8f, 1.0f);
                } else {
                    player.sendOverlayMessage(
                            Component.literal("У машины нет активной полевой связи").withStyle(ChatFormatting.GRAY));
                }
            }
            return InteractionResult.SUCCESS;
        }
        NetworkLinkData remembered = stack.get(ModDataComponents.REMEMBERED_RELAY.get());
        if (remembered == null) {
            if (!level.isClientSide() && player != null) {
                player.sendOverlayMessage(
                        Component.literal("Сначала запомните ретранслятор (Ctrl+ПКМ по ретранслятору)")
                                .withStyle(ChatFormatting.YELLOW));
            }
            return InteractionResult.SUCCESS;
        }
        if (!level.isClientSide() && player != null) {
            fieldMachine.setRemoteRelay(remembered);
            FieldWirelessLink.Resolution res = FieldWirelessLink.resolve(level, pos, null, remembered);
            if (res.ok()) {
                level.playSound(null, pos, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 0.8f, 1.35f);
                player.sendOverlayMessage(
                        Component.literal("Полевая связь подключена: " + res.label()).withStyle(ChatFormatting.GREEN));
            } else {
                level.playSound(null, pos, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 0.6f, 0.85f);
                player.sendOverlayMessage(
                        Component.literal("Ретранслятор привязан (" + res.error() + ")")
                                .withStyle(ChatFormatting.GOLD));
            }
        }
        return InteractionResult.SUCCESS;
    }

    /** Server-side handler for Ctrl+RMB on a wireless/dimensional transceiver to store permanent relay memory. */
    public static boolean rememberRelayOnServer(Player player, BlockPos relayPos) {
        Level level = player.level();
        if (level.isClientSide() || !level.isLoaded(relayPos)) {
            return false;
        }
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof NetworkLinkerItem)) {
            stack = player.getOffhandItem();
            if (!(stack.getItem() instanceof NetworkLinkerItem)) {
                return false;
            }
        }
        if (!(level.getBlockEntity(relayPos) instanceof WirelessTransceiverBlockEntity relay)) {
            return false;
        }
        String dim = level.dimension().identifier().toString();
        stack.set(ModDataComponents.REMEMBERED_RELAY.get(), new NetworkLinkData(relayPos, dim));
        level.playSound(null, relayPos, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 0.85f, 1.3f);
        String kind = relay.isDimensional() ? "Межпространственный" : "Беспроводной";
        player.sendOverlayMessage(
                Component.literal(
                                "Запомнен "
                                        + kind
                                        + " ретранслятор ["
                                        + relayPos.getX()
                                        + ", "
                                        + relayPos.getY()
                                        + ", "
                                        + relayPos.getZ()
                                        + "] — ПКМ по Проектору/Буру")
                        .withStyle(ChatFormatting.AQUA));
        return true;
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            TooltipContext context,
            TooltipDisplay display,
            Consumer<Component> tooltipAdder,
            TooltipFlag flag) {
        super.appendHoverText(stack, context, display, tooltipAdder, flag);

        NetworkLinkData remembered = stack.get(ModDataComponents.REMEMBERED_RELAY.get());
        if (remembered != null) {
            tooltipAdder.accept(
                    Component.literal(
                                    "Запомненный ретранслятор: ["
                                            + remembered.pos().getX()
                                            + ", "
                                            + remembered.pos().getY()
                                            + ", "
                                            + remembered.pos().getZ()
                                            + "]")
                            .withStyle(ChatFormatting.AQUA));
            tooltipAdder.accept(
                    Component.literal("ПКМ по Проектору материи / Квантовому буру — полевая связь")
                            .withStyle(ChatFormatting.GREEN));
        }

        NetworkLinkData link = stack.get(ModDataComponents.NETWORK_LINK.get());
        if (link != null) {
            tooltipAdder.accept(
                    Component.literal(
                                    "1-й блок: ["
                                            + link.pos().getX()
                                            + ", "
                                            + link.pos().getY()
                                            + ", "
                                            + link.pos().getZ()
                                            + "]")
                            .withStyle(ChatFormatting.GOLD));
            tooltipAdder.accept(Component.literal("Мир: " + link.dimension()).withStyle(ChatFormatting.GRAY));
            tooltipAdder.accept(
                    Component.literal("Нажмите ПКМ по 2-му блоку для связи").withStyle(ChatFormatting.YELLOW));
            tooltipAdder.accept(
                    Component.literal("Shift + ПКМ в воздух для сброса").withStyle(ChatFormatting.DARK_GRAY));
        } else {
            tooltipAdder.accept(
                    Component.literal("Инструмент для беспроводной линковки").withStyle(ChatFormatting.AQUA));
            tooltipAdder.accept(
                    Component.literal("• ПКМ по 1-му, затем по 2-му ретранслятору для связи")
                            .withStyle(ChatFormatting.GRAY));
            tooltipAdder.accept(
                    Component.literal("• Повторный клик связки разрывает соединение")
                            .withStyle(ChatFormatting.DARK_GRAY));
            tooltipAdder.accept(
                    Component.literal("• Связей на блок: 1 → 2 → 4 → 8 (развитие по ПКМ)")
                            .withStyle(ChatFormatting.GOLD));
            tooltipAdder.accept(
                    Component.literal("• Радиус линии: от 16 блоков, развивается в контроллере")
                            .withStyle(ChatFormatting.DARK_AQUA));
            tooltipAdder.accept(
                    Component.literal("• Shift + ПКМ по блоку разрывает все его связи")
                            .withStyle(ChatFormatting.DARK_GRAY));
            tooltipAdder.accept(
                    Component.literal("• Ctrl + ПКМ по ретранслятору — запомнить для полевой связи")
                            .withStyle(ChatFormatting.AQUA));
        }
    }
}
