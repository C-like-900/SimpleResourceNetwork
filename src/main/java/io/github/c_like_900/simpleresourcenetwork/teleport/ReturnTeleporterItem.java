package io.github.c_like_900.simpleresourcenetwork.teleport;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.capsule.QuantumCapsuleItem;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Handheld FE-powered Return Teleporter (Возвратный телепорт):
 *
 * <ul>
 *   <li><b>Shift+RMB on a Quantum Pad:</b> binds this teleporter to that single home pad (1:1 recall, Factorio-style)
 *       and tops up its internal FE buffer from the pad's network!
 *   <li><b>Shift+RMB on a Controller:</b> recharges internal FE buffer directly from network energy.
 *   <li><b>Hold RMB for 2 seconds anywhere in the world:</b> teleports the player back to the bound Quantum Pad using
 *       internal FE charge.
 * </ul>
 */
public final class ReturnTeleporterItem extends Item {
    private static final int USE_DURATION_TICKS = 72_000;

    public ReturnTeleporterItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public ItemStack getDefaultInstance() {
        ItemStack stack = super.getDefaultInstance();
        stack.set(TeleportFeature.RETURN_DATA.get(), ReturnTeleporterData.FRESH);
        return stack;
    }

    public static ReturnTeleporterData getData(ItemStack stack) {
        return stack.getOrDefault(TeleportFeature.RETURN_DATA.get(), ReturnTeleporterData.FRESH);
    }

    public static void setData(ItemStack stack, ReturnTeleporterData data) {
        stack.set(TeleportFeature.RETURN_DATA.get(), data == null ? ReturnTeleporterData.FRESH : data);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return getData(stack).bound();
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return true;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.clamp(Math.round(13.0f * getData(stack).storedEnergy() / TeleportMath.RETURN_MAX_ENERGY), 0, 13);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return getData(stack).bound() ? 0xFF4BE5FF : 0xFFF2C84B;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return USE_DURATION_TICKS;
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) {
        return ItemUseAnimation.BOW;
    }

    /** Passively recharges FE from a linked Wireless Terminal or nearby SRN Controller. */
    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity entity, @Nullable EquipmentSlot slot) {
        if (!(entity instanceof ServerPlayer player)) {
            return;
        }
        if ((level.getGameTime() + player.getId()) % 20L != 0L) {
            return;
        }
        ReturnTeleporterData data = getData(stack);
        int missing = TeleportMath.RETURN_MAX_ENERGY - data.storedEnergy();
        if (missing <= 0) {
            return;
        }
        ControllerBlockEntity ctrl = QuantumCapsuleItem.findReachableController(level, player);
        if (ctrl == null || !ctrl.getNetwork().isActive()) {
            return;
        }
        int pulled =
                ctrl.getEnergyStorage()
                        .extractEnergy(Math.min(missing, TeleportMath.RETURN_PASSIVE_RECHARGE_PER_SEC), false);
        if (pulled > 0) {
            setData(stack, data.withEnergy(data.storedEnergy() + pulled));
        }
    }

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
        BlockPos pos = context.getClickedPos();
        BlockEntity be = serverLevel.getBlockEntity(pos);
        ReturnTeleporterData data = getData(stack);

        if (be instanceof QuantumPadBlockEntity pad) {
            String dim = serverLevel.dimension().identifier().toString();
            ReturnTeleporterData updated = data.withBinding(pos, dim);
            int charged =
                    rechargeFromController(updated, pad.getNetwork() != null ? pad.getNetwork().getController() : null);
            updated = updated.withEnergy(updated.storedEnergy() + charged);
            setData(stack, updated);
            serverLevel.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8f, 1.35f);
            player.sendOverlayMessage(
                    Component.literal(
                                    "Привязан к плите ("
                                            + pos.getX()
                                            + ", "
                                            + pos.getY()
                                            + ", "
                                            + pos.getZ()
                                            + ")"
                                            + (charged > 0 ? " · +" + formatFe(charged) + " FE" : ""))
                            .withStyle(ChatFormatting.AQUA));
            return InteractionResult.SUCCESS;
        }
        if (be instanceof ControllerBlockEntity ctrl) {
            int charged = rechargeFromController(data, ctrl);
            if (charged > 0) {
                setData(stack, data.withEnergy(data.storedEnergy() + charged));
                serverLevel.playSound(null, pos, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.6f, 1.3f);
                player.sendOverlayMessage(
                        Component.literal("Заряжено +" + formatFe(charged) + " FE").withStyle(ChatFormatting.GOLD));
            } else {
                player.sendOverlayMessage(
                        Component.literal("Телепорт уже полностью заряжен").withStyle(ChatFormatting.GRAY));
            }
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    private static int rechargeFromController(ReturnTeleporterData data, @Nullable ControllerBlockEntity ctrl) {
        if (ctrl == null || ctrl.isRemoved()) {
            return 0;
        }
        int missing = TeleportMath.RETURN_MAX_ENERGY - data.storedEnergy();
        if (missing <= 0) {
            return 0;
        }
        return ctrl.getEnergyStorage().extractEnergy(missing, false);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        ReturnTeleporterData data = getData(stack);
        if (!data.bound()) {
            if (!level.isClientSide()) {
                player.sendOverlayMessage(
                        Component.literal("Сначала привяжите Shift+ПКМ по Квантовой плите на базе")
                                .withStyle(ChatFormatting.YELLOW));
            }
            return InteractionResult.FAIL;
        }
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remainingUseDuration) {
        if (!(level instanceof ServerLevel serverLevel) || !(entity instanceof ServerPlayer player)) {
            return;
        }
        int elapsed = USE_DURATION_TICKS - remainingUseDuration;
        if (elapsed % 4 == 0 && elapsed < TeleportMath.CHARGE_TICKS) {
            serverLevel.sendParticles(
                    ParticleTypes.PORTAL, player.getX(), player.getY() + 1.0, player.getZ(), 5, 0.35, 0.5, 0.35, 0.05);
            player.sendOverlayMessage(
                    Component.literal(TeleportMath.formatChargeBar("Возврат на базу", elapsed))
                            .withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        if (elapsed >= TeleportMath.CHARGE_TICKS) {
            player.stopUsingItem();
            executeReturnTeleport(serverLevel, player, stack);
        }
    }

    /** Executes the FE-powered return recall back to the bound Quantum Pad. Exposed for server tests. */
    public static boolean executeReturnTeleport(ServerLevel sourceLevel, ServerPlayer player, ItemStack stack) {
        ReturnTeleporterData data = getData(stack);
        if (!data.bound()) {
            return false;
        }
        BlockPos dstPos = data.targetPos();
        QuantumPadBlockEntity pad =
                QuantumPadBlockEntity.resolvePad(sourceLevel.getServer(), dstPos, data.targetDimension(), true);
        if (pad == null || !(pad.getLevel() instanceof ServerLevel targetLevel)) {
            player.sendOverlayMessage(
                    Component.literal("Привязанная квантовая плита была сломана или недоступна")
                            .withStyle(ChatFormatting.RED));
            return false;
        }

        boolean crossDim = !sourceLevel.dimension().equals(targetLevel.dimension());
        double dist = crossDim ? 0.0 : Math.sqrt(player.blockPosition().distSqr(dstPos));
        int cost = player.isCreative() ? 0 : TeleportMath.returnEnergyCost(dist, crossDim);
        if (cost > 0 && data.storedEnergy() < cost) {
            player.sendOverlayMessage(
                    Component.literal(
                                    "Недостаточно заряда: нужно "
                                            + formatFe(cost)
                                            + " FE (есть "
                                            + formatFe(data.storedEnergy())
                                            + " FE)")
                            .withStyle(ChatFormatting.RED));
            return false;
        }
        if (cost > 0) {
            setData(stack, data.withEnergy(data.storedEnergy() - cost));
        }

        pad.markArrived(player.getUUID());
        sourceLevel.playSound(
                null, player.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.9f, 1.1f);
        player.teleportTo(
                targetLevel,
                dstPos.getX() + 0.5,
                dstPos.getY() + 0.25,
                dstPos.getZ() + 0.5,
                Set.of(),
                player.getYRot(),
                player.getXRot(),
                false);
        targetLevel.playSound(null, dstPos, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.9f, 0.95f);
        targetLevel.sendParticles(
                ParticleTypes.PORTAL,
                dstPos.getX() + 0.5,
                dstPos.getY() + 0.7,
                dstPos.getZ() + 0.5,
                24,
                0.4,
                0.6,
                0.4,
                0.1);
        player.sendOverlayMessage(
                Component.literal("Возврат выполнен" + (cost > 0 ? " (-" + formatFe(cost) + " FE)" : ""))
                        .withStyle(ChatFormatting.GREEN));
        return true;
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            TooltipContext context,
            TooltipDisplay tooltipDisplay,
            Consumer<Component> tooltipAdder,
            TooltipFlag flag) {
        ReturnTeleporterData data = getData(stack);
        tooltipAdder.accept(
                Component.literal(
                                "Заряд: "
                                        + formatFe(data.storedEnergy())
                                        + " / "
                                        + formatFe(TeleportMath.RETURN_MAX_ENERGY)
                                        + " FE")
                        .withStyle(ChatFormatting.GOLD));
        if (data.bound()) {
            BlockPos p = data.targetPos();
            tooltipAdder.accept(
                    Component.literal("Точка возврата: ")
                            .withStyle(ChatFormatting.GRAY)
                            .append(
                                    Component.literal(p.getX() + ", " + p.getY() + ", " + p.getZ())
                                            .withStyle(ChatFormatting.AQUA)));
            tooltipAdder.accept(
                    Component.literal("Удерживайте ПКМ 2с — возврат на плиту").withStyle(ChatFormatting.DARK_GRAY));
        } else {
            tooltipAdder.accept(
                    Component.literal("Shift+ПКМ по Квантовой плите — привязать точку возврата")
                            .withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    private static String formatFe(int fe) {
        if (fe >= 1_000_000) {
            return String.format(Locale.ROOT, "%.1fM", fe / 1_000_000.0);
        }
        if (fe >= 1_000) {
            return String.format(Locale.ROOT, "%.0fk", fe / 1_000.0);
        }
        return Integer.toString(fe);
    }
}
