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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

/**
 * Quantum Capsule (Квантовая капсула — Stage V): handheld spatial relocator that cuts a 3×3×3..9×9×9 region of world
 * blocks WITH full BlockEntity NBT (chests, machines, spawners, End Portal frames), stores it compressed inside the
 * item, supports fullscreen GPU 3D inspection on [W] hold in any inventory, and deploys it cleanly rotated in the
 * world.
 */
public final class QuantumCapsuleItem extends Item {
    private static final int NEARBY_CONTROLLER_RADIUS_SQ = 32 * 32;

    public QuantumCapsuleItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public ItemStack getDefaultInstance() {
        ItemStack stack = super.getDefaultInstance();
        stack.set(CapsuleFeature.CAPSULE_DATA.get(), QuantumCapsuleData.FRESH);
        return stack;
    }

    public static QuantumCapsuleData getData(ItemStack stack) {
        return stack.getOrDefault(CapsuleFeature.CAPSULE_DATA.get(), QuantumCapsuleData.FRESH);
    }

    public static void setData(ItemStack stack, QuantumCapsuleData data) {
        stack.set(CapsuleFeature.CAPSULE_DATA.get(), data == null ? QuantumCapsuleData.FRESH : data);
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
        return data.hasContent() || data.storedEnergy() < QuantumCapsuleMath.MAX_STORED_ENERGY;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        QuantumCapsuleData data = getData(stack);
        return Math.round(13.0f * data.storedEnergy() / QuantumCapsuleMath.MAX_STORED_ENERGY);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return getData(stack).hasContent() ? 0xFFA855F7 : 0xFF4BE5FF;
    }

    /** Passively tops up the capsule's internal FE buffer from a linked Wireless Terminal or nearby SRN Controller. */
    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity entity, @Nullable EquipmentSlot slot) {
        if (!(entity instanceof ServerPlayer player)) {
            return;
        }
        if ((level.getGameTime() + player.getId()) % 20L != 0L) {
            return;
        }
        QuantumCapsuleData data = getData(stack);
        int missing = QuantumCapsuleMath.MAX_STORED_ENERGY - data.storedEnergy();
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
            setData(stack, data.withStoredEnergy(data.storedEnergy() + pulled));
        }
    }

    /** Right-clicking in air cycles capture cube size (empty) or 90° deployment rotation (filled). */
    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        QuantumCapsuleData data = getData(stack);
        if (!data.hasContent()) {
            int nextSize = QuantumCapsuleMath.nextSize(data.captureSize());
            setData(stack, data.withCaptureSize(nextSize));
            level.playSound(
                    null, player.blockPosition(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.5f, 1.3f);
            player.sendOverlayMessage(
                    Component.literal("Область захвата: " + nextSize + "×" + nextSize + "×" + nextSize)
                            .withStyle(ChatFormatting.AQUA));
        } else {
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
     * Shift+Right-Click on a block captures the previewed region (when empty) or deploys the stored structure (when
     * filled). Non-sneaking clicks pass through cleanly so players can interact with chests/controllers normally.
     */
    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null || !player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        Level level = context.getLevel();
        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.SUCCESS;
        }

        ItemStack stack = context.getItemInHand();
        QuantumCapsuleData data = getData(stack);
        BlockPos hit = context.getClickedPos();
        Direction face = context.getClickedFace();

        if (!data.hasContent()) {
            int size = data.captureSize();
            int[] org = QuantumCapsuleMath.computeCaptureOrigin(hit.getX(), hit.getY(), hit.getZ(), size);
            BlockPos origin = new BlockPos(org[0], org[1], org[2]);

            ControllerBlockEntity controller = findReachableController(serverLevel, player);
            int extraFe =
                    (controller != null && controller.getNetwork().isActive())
                            ? controller.getEnergyStorage().extractEnergy(QuantumCapsuleMath.MAX_STORED_ENERGY, true)
                            : 0;

            QuantumCapsuleSerializer.CaptureResult res =
                    QuantumCapsuleSerializer.captureRegion(
                            serverLevel,
                            origin,
                            size,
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
                serverLevel.playSound(null, hit, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.85f, 1.15f);
                serverLevel.playSound(null, hit, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.7f, 1.4f);
                player.sendOverlayMessage(Component.literal(res.message()).withStyle(ChatFormatting.AQUA));
            } else {
                serverLevel.playSound(null, hit, SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.55f, 1.0f);
                player.sendOverlayMessage(Component.literal(res.message()).withStyle(ChatFormatting.RED));
            }
            return InteractionResult.SUCCESS;
        } else {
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

            QuantumCapsuleSerializer.DeployResult res =
                    QuantumCapsuleSerializer.deployRegion(serverLevel, origin, data);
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
    }

    /** Finds a linked Wireless Terminal's Controller or an active Controller within 32 blocks of the player. */
    public static @Nullable ControllerBlockEntity findReachableController(ServerLevel level, Player player) {
        MinecraftServer server = level.getServer();
        // 1. Check linked Wireless Terminal anywhere in player's inventory (offhand + 36 slots)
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
        // 2. Check loaded SRN Controllers within 32 blocks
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
        if (!data.hasContent()) {
            int s = data.captureSize();
            tooltipAdder.accept(
                    Component.literal("Состояние: ")
                            .withStyle(ChatFormatting.GRAY)
                            .append(
                                    Component.literal("Пустая (" + s + "×" + s + "×" + s + ")")
                                            .withStyle(ChatFormatting.AQUA)));
            tooltipAdder.accept(
                    Component.literal(
                                    "Заряд: "
                                            + formatFe(data.storedEnergy())
                                            + " / "
                                            + formatFe(QuantumCapsuleMath.MAX_STORED_ENERGY)
                                            + " FE")
                            .withStyle(ChatFormatting.GOLD));
            tooltipAdder.accept(
                    Component.literal("ПКМ: размер · Shift+ПКМ по блоку: вырезать область")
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
