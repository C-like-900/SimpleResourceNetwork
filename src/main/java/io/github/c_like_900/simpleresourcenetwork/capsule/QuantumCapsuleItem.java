package io.github.c_like_900.simpleresourcenetwork.capsule;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents;
import io.github.c_like_900.simpleresourcenetwork.item.NetworkLinkData;
import io.github.c_like_900.simpleresourcenetwork.item.WirelessTerminalItem;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

/**
 * Tiered Quantum Capsule (3×3×3 / 9×9×9 / 15×15×15):
 *
 * <ul>
 *   <li><b>Empty — Hold RMB on first block &amp; drag gaze (block or open air) → release RMB:</b> stretches a live
 *       clamped 3D bounding frame up to {@code maxSide×maxSide×maxSide} and locks the selection on release.
 *   <li><b>Empty — Shift+RMB (block or air):</b> captures every allowed block + BlockEntity NBT inside the locked frame
 *       into the capsule.
 *   <li><b>Filled — RMB in air:</b> rotates deployment {@code 0°/90°/180°/270°}.
 *   <li><b>Filled — Shift+RMB on block:</b> deploys cleanly with collision verification and empties the capsule.
 *   <li><b>Inventory — Hold [W]:</b> opens the fullscreen GPU 3D preview screen.
 * </ul>
 */
public final class QuantumCapsuleItem extends Item {
    private static final int NEARBY_CONTROLLER_RADIUS_SQ = 32 * 32;
    private static final int USE_DURATION_TICKS = 72_000;

    private final int maxSide;
    private final int maxEnergy;
    private final int factoryEnergy;
    private final int accentColor;

    public QuantumCapsuleItem(Properties properties, int maxSide, int maxEnergy, int factoryEnergy, int accentColor) {
        super(properties.stacksTo(1));
        this.maxSide = Math.clamp(maxSide, 1, QuantumCapsuleMath.MAX_SIZE);
        this.maxEnergy =
                Math.clamp(maxEnergy, QuantumCapsuleMath.MIN_CAPTURE_ENERGY, QuantumCapsuleMath.MAX_STORED_ENERGY);
        this.factoryEnergy = Math.clamp(factoryEnergy, 0, this.maxEnergy);
        this.accentColor = accentColor;
    }

    public int getMaxSide() {
        return maxSide;
    }

    public int getMaxEnergy() {
        return maxEnergy;
    }

    public int getAccentColor() {
        return accentColor;
    }

    @Override
    public ItemStack getDefaultInstance() {
        ItemStack stack = super.getDefaultInstance();
        stack.set(CapsuleFeature.CAPSULE_DATA.get(), QuantumCapsuleData.fresh(factoryEnergy));
        return stack;
    }

    public static QuantumCapsuleData getData(ItemStack stack) {
        if (stack.getItem() instanceof QuantumCapsuleItem item) {
            return stack.getOrDefault(CapsuleFeature.CAPSULE_DATA.get(), QuantumCapsuleData.fresh(item.factoryEnergy));
        }
        return stack.getOrDefault(CapsuleFeature.CAPSULE_DATA.get(), QuantumCapsuleData.FRESH);
    }

    public static void setData(ItemStack stack, QuantumCapsuleData data) {
        QuantumCapsuleData fallback =
                stack.getItem() instanceof QuantumCapsuleItem item
                        ? QuantumCapsuleData.fresh(item.factoryEnergy)
                        : QuantumCapsuleData.FRESH;
        stack.set(CapsuleFeature.CAPSULE_DATA.get(), data == null ? fallback : data);
    }

    public static boolean isFilled(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof QuantumCapsuleItem && getData(stack).hasContent();
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return getData(stack).hasContent();
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        QuantumCapsuleData data = getData(stack);
        return data.hasContent() || data.storedEnergy() < maxEnergy;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        QuantumCapsuleData data = getData(stack);
        return Math.clamp(Math.round(13.0f * data.storedEnergy() / Math.max(1, maxEnergy)), 0, 13);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return getData(stack).hasContent() ? 0xFFA855F7 : accentColor;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return USE_DURATION_TICKS;
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) {
        return ItemUseAnimation.NONE;
    }

    /** Computes the live second selection corner from the player's gaze (targeting either a block or open air). */
    public static BlockPos computeAimedSecondCorner(
            Player player, Level level, BlockPos anchorPos, int maxSide, float partialTick) {
        Vec3 eye = player.getEyePosition(partialTick);
        Vec3 look = player.getLookAngle();
        double reach = maxSide + 8.0;
        Vec3 end = eye.add(look.scale(reach));
        BlockHitResult hit =
                level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));

        BlockPos raw;
        if (hit.getType() == HitResult.Type.BLOCK) {
            raw = hit.getBlockPos();
        } else {
            double distToAnchor = eye.distanceTo(Vec3.atCenterOf(anchorPos));
            double airDist = QuantumCapsuleMath.computeAirDragDistance(distToAnchor, maxSide);
            Vec3 airPt = eye.add(look.scale(airDist));
            raw = BlockPos.containing(airPt);
        }
        int[] clamped =
                QuantumCapsuleMath.clampSecondCorner(
                        anchorPos.getX(),
                        anchorPos.getY(),
                        anchorPos.getZ(),
                        raw.getX(),
                        raw.getY(),
                        raw.getZ(),
                        maxSide);
        return new BlockPos(clamped[0], clamped[1], clamped[2]);
    }

    /** Passively recharges the capsule from a linked Wireless Terminal or nearby SRN Controller. */
    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity entity, @Nullable EquipmentSlot slot) {
        if (!(entity instanceof ServerPlayer player)) {
            return;
        }
        if ((level.getGameTime() + player.getId()) % 20L != 0L) {
            return;
        }
        QuantumCapsuleData data = getData(stack);
        int missing = maxEnergy - data.storedEnergy();
        if (missing <= 0) {
            return;
        }
        ControllerBlockEntity controller = findReachableController(level, player);
        if (controller == null || !controller.getNetwork().isActive()) {
            return;
        }
        int want = Math.min(missing, QuantumCapsuleMath.PASSIVE_RECHARGE_PER_SECOND);
        int pulled = controller.getEnergyStorage().extractEnergy(want, false);
        if (pulled > 0) {
            setData(stack, data.withStoredEnergy(Math.min(maxEnergy, data.storedEnergy() + pulled)));
        }
    }

    /**
     * Right-clicking in air:
     *
     * <ul>
     *   <li>Empty + Shift: confirms &amp; captures the locked selection into the capsule!
     *   <li>Filled (no Shift): cycles 90° deployment rotation.
     * </ul>
     */
    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        QuantumCapsuleData data = getData(stack);

        if (!data.hasContent()) {
            if (player.isShiftKeyDown()) {
                if (level instanceof ServerLevel serverLevel) {
                    executeLockedCapture(serverLevel, player, stack, data);
                }
                return InteractionResult.SUCCESS;
            }
            if (!level.isClientSide()) {
                player.sendOverlayMessage(
                        Component.literal(
                                        "Зажмите ПКМ на первом блоке и потяните границу (до "
                                                + maxSide
                                                + "×"
                                                + maxSide
                                                + "×"
                                                + maxSide
                                                + ")")
                                .withStyle(ChatFormatting.AQUA));
            }
            return InteractionResult.PASS;
        }

        // Filled capsule: RMB rotates deployment 90°
        if (!level.isClientSide()) {
            int nextRot = QuantumCapsuleMath.normalizeRotation(data.rotationSteps() + 1);
            setData(stack, data.withRotationSteps(nextRot));
            level.playSound(
                    null,
                    player.blockPosition(),
                    SoundEvents.UI_BUTTON_CLICK.value(),
                    SoundSource.PLAYERS,
                    0.5f,
                    1.45f);
            player.sendOverlayMessage(
                    Component.literal("Поворот высадки: " + QuantumCapsuleMath.rotationDegrees(nextRot) + "°")
                            .withStyle(ChatFormatting.GREEN));
        }
        return InteractionResult.SUCCESS;
    }

    /**
     * Right-clicking a block:
     *
     * <ul>
     *   <li>Empty + no Shift: anchors Corner 1 and begins hold-RMB drag-selection!
     *   <li>Empty + Shift: confirms &amp; captures the locked selection!
     *   <li>Filled + Shift: deploys the stored build at the clicked position!
     * </ul>
     */
    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null) {
            return InteractionResult.PASS;
        }
        Level level = context.getLevel();
        InteractionHand hand = context.getHand();
        ItemStack stack = context.getItemInHand();
        QuantumCapsuleData data = getData(stack);
        BlockPos hit = context.getClickedPos();
        Direction face = context.getClickedFace();

        if (!data.hasContent()) {
            if (player.isShiftKeyDown()) {
                if (level instanceof ServerLevel serverLevel) {
                    executeLockedCapture(serverLevel, player, stack, data);
                }
                return InteractionResult.SUCCESS;
            }
            // Start hold-RMB drag selection from Corner 1!
            String dim = level.dimension().identifier().toString();
            if (level.isClientSide()) {
                CapsuleClientBridge.startDrag(hand, hit, maxSide, dim);
            } else {
                setData(stack, data.withSelection(hit, hit, dim));
                level.playSound(null, hit, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, 0.45f, 1.25f);
            }
            player.startUsingItem(hand);
            return InteractionResult.CONSUME;
        }

        // Filled capsule: require Shift+RMB to deploy safely
        if (!player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.SUCCESS;
        }

        int rotSteps = data.rotationSteps();
        int rotSX = QuantumCapsuleMath.rotatedSizeX(data.sizeX(), data.sizeZ(), rotSteps);
        int rotSZ = QuantumCapsuleMath.rotatedSizeZ(data.sizeX(), data.sizeZ(), rotSteps);
        int[] org =
                QuantumCapsuleMath.computeDeployOrigin(
                        hit.getX(),
                        hit.getY(),
                        hit.getZ(),
                        face.getStepX(),
                        face.getStepY(),
                        face.getStepZ(),
                        rotSX,
                        data.sizeY(),
                        rotSZ);
        BlockPos origin = new BlockPos(org[0], org[1], org[2]);

        QuantumCapsuleSerializer.DeployResult res = QuantumCapsuleSerializer.deployRegion(serverLevel, origin, data);
        if (res.success()) {
            setData(stack, data.cleared());
            serverLevel.playSound(null, origin, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.85f, 0.92f);
            serverLevel.playSound(null, origin, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.55f, 1.35f);
            player.sendOverlayMessage(Component.literal(res.message()).withStyle(ChatFormatting.GREEN));
        } else {
            serverLevel.playSound(null, origin, SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.55f, 1.0f);
            player.sendOverlayMessage(Component.literal(res.message()).withStyle(ChatFormatting.RED));
        }
        return InteractionResult.SUCCESS;
    }

    /** Finalizes the drag-selected bounding box when the player releases RMB. */
    @Override
    public boolean releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        if (!(entity instanceof Player player)) {
            return false;
        }
        QuantumCapsuleData data = getData(stack);
        if (data.hasContent()) {
            return false;
        }
        InteractionHand hand = player.getOffhandItem() == stack ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        if (level.isClientSide()) {
            CapsuleClientBridge.finishDragAndConsume(hand);
            return true;
        }
        // Server fallback computation (also immediately refined by client's exact SetSelectionPayload)
        if (data.hasSelection()) {
            String dim = level.dimension().identifier().toString();
            if (dim.equals(data.selDimension())) {
                BlockPos p2 = computeAimedSecondCorner(player, level, data.selPos1(), maxSide, 1.0f);
                applyServerSelection(player, hand, data.selPos1(), p2, dim);
            }
        }
        return true;
    }

    /** Server-side validated lock of the drag-selected bounding box. */
    public static void applyServerSelection(
            Player player, InteractionHand hand, BlockPos pos1, BlockPos pos2, String dimension) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(stack.getItem() instanceof QuantumCapsuleItem item)) {
            return;
        }
        QuantumCapsuleData data = getData(stack);
        if (data.hasContent()) {
            return;
        }
        String actualDim = player.level().dimension().identifier().toString();
        if (!actualDim.equals(dimension)) {
            return;
        }
        int[] clamped =
                QuantumCapsuleMath.clampSecondCorner(
                        pos1.getX(), pos1.getY(), pos1.getZ(), pos2.getX(), pos2.getY(), pos2.getZ(), item.maxSide);
        BlockPos safeP2 = new BlockPos(clamped[0], clamped[1], clamped[2]);
        QuantumCapsuleData updated = data.withSelection(pos1, safeP2, actualDim);
        setData(stack, updated);
        if (player instanceof ServerPlayer sp) {
            sp.inventoryMenu.broadcastChanges();
        }
        player.level().playSound(null, safeP2, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.55f, 1.35f);
        player.sendOverlayMessage(
                Component.literal(
                                "Выделено: "
                                        + updated.selSizeX()
                                        + "×"
                                        + updated.selSizeY()
                                        + "×"
                                        + updated.selSizeZ()
                                        + " · Shift+ПКМ — забрать в капсулу")
                        .withStyle(ChatFormatting.GOLD));
    }

    private void executeLockedCapture(
            ServerLevel serverLevel, Player player, ItemStack stack, QuantumCapsuleData data) {
        String currentDim = serverLevel.dimension().identifier().toString();
        if (!data.hasSelection() || !currentDim.equals(data.selDimension())) {
            serverLevel.playSound(
                    null, player.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.5f, 1.0f);
            player.sendOverlayMessage(
                    Component.literal(
                                    "Сначала зажмите ПКМ на первом блоке и потяните границу (до "
                                            + maxSide
                                            + "×"
                                            + maxSide
                                            + "×"
                                            + maxSide
                                            + ")")
                            .withStyle(ChatFormatting.YELLOW));
            return;
        }

        BlockPos p1 = data.selMin();
        BlockPos p2 = data.selMax();
        ControllerBlockEntity controller = findReachableController(serverLevel, player);
        int extraFe =
                (controller != null && controller.getNetwork().isActive())
                        ? controller.getEnergyStorage().extractEnergy(maxEnergy, true)
                        : 0;

        QuantumCapsuleSerializer.CaptureResult res =
                QuantumCapsuleSerializer.captureBounds(
                        serverLevel,
                        p1,
                        p2,
                        maxSide,
                        maxEnergy,
                        data,
                        player.isCreative(),
                        extraFe,
                        needed -> {
                            if (controller != null) {
                                controller.getEnergyStorage().extractEnergy(needed, false);
                            }
                        });

        if (res.success() && res.data() != null) {
            setData(stack, res.data());
            serverLevel.playSound(null, p1, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.85f, 1.15f);
            serverLevel.playSound(null, p1, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.7f, 1.4f);
            player.sendOverlayMessage(Component.literal(res.message()).withStyle(ChatFormatting.AQUA));
        } else {
            serverLevel.playSound(null, p1, SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.55f, 1.0f);
            player.sendOverlayMessage(Component.literal(res.message()).withStyle(ChatFormatting.RED));
        }
    }

    /** Finds a linked Wireless Terminal's Controller or an active Controller within 32 blocks of the player. */
    public static @Nullable ControllerBlockEntity findReachableController(ServerLevel level, Player player) {
        MinecraftServer server = level.getServer();
        ItemStack off = player.getOffhandItem();
        ControllerBlockEntity linked = resolveTerminalController(server, off);
        if (linked != null) {
            return linked;
        }
        for (int i = 0; i < 36; i++) {
            linked = resolveTerminalController(server, player.getInventory().getItem(i));
            if (linked != null) {
                return linked;
            }
        }
        ChunkPos center = ChunkPos.containing(player.blockPosition());
        BlockPos playerPos = player.blockPosition();
        ControllerBlockEntity best = null;
        double bestDist = NEARBY_CONTROLLER_RADIUS_SQ;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(center.x() + dx, center.z() + dz);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (be instanceof ControllerBlockEntity ctrl && ctrl.getNetwork().isActive()) {
                        double d = ctrl.getBlockPos().distSqr(playerPos);
                        if (d <= bestDist) {
                            bestDist = d;
                            best = ctrl;
                        }
                    }
                }
            }
        }
        return best;
    }

    private static @Nullable ControllerBlockEntity resolveTerminalController(
            @Nullable MinecraftServer server, ItemStack stack) {
        if (server == null || stack.isEmpty() || !(stack.getItem() instanceof WirelessTerminalItem)) {
            return null;
        }
        NetworkLinkData link = stack.get(ModDataComponents.NETWORK_LINK.get());
        if (link == null || link.dimension().isEmpty()) {
            return null;
        }
        Identifier dimId = Identifier.tryParse(link.dimension());
        if (dimId == null) {
            return null;
        }
        ServerLevel targetLevel = server.getLevel(ResourceKey.create(Registries.DIMENSION, dimId));
        if (targetLevel == null || !targetLevel.isLoaded(link.pos())) {
            return null;
        }
        return targetLevel.getBlockEntity(link.pos()) instanceof ControllerBlockEntity ctrl
                        && ctrl.getNetwork().isActive()
                ? ctrl
                : null;
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            TooltipContext context,
            TooltipDisplay tooltipDisplay,
            Consumer<Component> tooltipAdder,
            TooltipFlag flag) {
        QuantumCapsuleData data = getData(stack);
        tooltipAdder.accept(
                Component.literal("Предел объёма: ")
                        .withStyle(ChatFormatting.GRAY)
                        .append(
                                Component.literal(maxSide + "×" + maxSide + "×" + maxSide)
                                        .withStyle(ChatFormatting.AQUA)));
        if (!data.hasContent()) {
            if (data.hasSelection()) {
                tooltipAdder.accept(
                        Component.literal("Выделена зона: ")
                                .withStyle(ChatFormatting.GOLD)
                                .append(
                                        Component.literal(
                                                        data.selSizeX() + "×" + data.selSizeY() + "×" + data.selSizeZ())
                                                .withStyle(ChatFormatting.YELLOW)));
            }
            tooltipAdder.accept(
                    Component.literal("Заряд: " + formatFe(data.storedEnergy()) + " / " + formatFe(maxEnergy) + " FE")
                            .withStyle(ChatFormatting.GOLD));
            tooltipAdder.accept(
                    Component.literal("Зажать ПКМ: растянуть границу · Shift+ПКМ: забрать")
                            .withStyle(ChatFormatting.DARK_GRAY));
        } else {
            tooltipAdder.accept(
                    Component.literal("Заполнена: ")
                            .withStyle(ChatFormatting.LIGHT_PURPLE)
                            .append(
                                    Component.literal(
                                                    data.sizeX()
                                                            + "×"
                                                            + data.sizeY()
                                                            + "×"
                                                            + data.sizeZ()
                                                            + " · "
                                                            + data.blockCount()
                                                            + " бл."
                                                            + (data.blockEntityCount() > 0
                                                                    ? " · " + data.blockEntityCount() + " BE"
                                                                    : ""))
                                            .withStyle(ChatFormatting.AQUA)));
            if (!data.summary().isEmpty()) {
                String[] parts = data.summary().split(";");
                for (String part : parts) {
                    int eq = part.indexOf('=');
                    if (eq <= 0) {
                        continue;
                    }
                    String blockId = part.substring(0, eq);
                    String cnt = part.substring(eq + 1);
                    Identifier id = Identifier.tryParse(blockId);
                    Block b = id != null ? BuiltInRegistries.BLOCK.getValue(id) : Blocks.AIR;
                    Component name = (b != null && b != Blocks.AIR) ? b.getName() : Component.literal(blockId);
                    tooltipAdder.accept(
                            Component.literal("  • ")
                                    .withStyle(ChatFormatting.DARK_GRAY)
                                    .append(name.copy().withStyle(ChatFormatting.GRAY))
                                    .append(Component.literal(" ×" + cnt).withStyle(ChatFormatting.WHITE)));
                }
            }
            tooltipAdder.accept(
                    Component.literal(
                                    "Поворот: "
                                            + QuantumCapsuleMath.rotationDegrees(data.rotationSteps())
                                            + "° · ПКМ: повернуть · Shift+ПКМ: развернуть")
                            .withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    private static String formatFe(int fe) {
        if (fe >= 1_000_000) {
            return String.format(java.util.Locale.ROOT, "%.1fM", fe / 1_000_000.0);
        }
        if (fe >= 1_000) {
            return String.format(java.util.Locale.ROOT, "%.0fk", fe / 1_000.0);
        }
        return Integer.toString(fe);
    }
}
