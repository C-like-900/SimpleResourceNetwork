package io.github.c_like_900.simpleresourcenetwork.network;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.WirelessTransceiverBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.item.NetworkLinkData;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import org.jetbrains.annotations.Nullable;

import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Resolves network connectivity and balanced FE tax for portable field machines (Matter Projector &amp; Spatial
 * Quarry): wired cables always run at ×1 FE with zero cap; remembered-relay field links obey the home relay's dimension
 * &amp; range limits, apply a ×2 (same-dim) or ×3 (cross-dim) energy tax, and enforce a per-network active
 * field-machine cap (base 2, up to 6 with Relay Connections upgrades).
 */
public final class FieldWirelessLink {
    public static final int BASE_FIELD_MACHINE_CAP = 2;
    public static final int MAX_FIELD_MACHINE_CAP = 6;

    /** Maps controller key ("dim|posLong") -> ordered set of bound remote field-machine keys. */
    private static final Map<String, Set<String>> ACTIVE_MACHINES = new ConcurrentHashMap<>();

    public record Resolution(
            @Nullable ResourceNetwork network,
            @Nullable ControllerBlockEntity controller,
            int energyTaxMultiplier,
            boolean remote,
            boolean crossDimensional,
            String label,
            String error) {
        public boolean ok() {
            return network != null && controller != null && network.isActive();
        }
    }

    private FieldWirelessLink() {}

    /** Maximum concurrent remote field machines allowed per controller (2 base -> 6 maxed). */
    public static int maxFieldMachines(int relayConnectionsLevel) {
        return Math.clamp(
                BASE_FIELD_MACHINE_CAP + Math.max(0, relayConnectionsLevel),
                BASE_FIELD_MACHINE_CAP,
                MAX_FIELD_MACHINE_CAP);
    }

    /** Balanced FE multiplier for field operation (×1 wired, ×2 same-dim wireless, ×3 cross-dim wireless). */
    public static int energyTaxMultiplier(boolean remote, boolean sameDimension) {
        if (!remote) {
            return 1;
        }
        return sameDimension ? 2 : 3;
    }

    public static void unregisterMachine(@Nullable Level level, BlockPos pos) {
        if (level == null || level.isClientSide()) {
            return;
        }
        String key = machineKey(level, pos);
        for (Set<String> set : ACTIVE_MACHINES.values()) {
            synchronized (set) {
                set.remove(key);
            }
        }
    }

    public static Resolution resolve(
            @Nullable Level machineLevel,
            BlockPos machinePos,
            @Nullable ResourceNetwork wiredNetwork,
            @Nullable NetworkLinkData remoteRelay) {
        if (wiredNetwork != null && wiredNetwork.isActive()) {
            ControllerBlockEntity ctrl = wiredNetwork.getController();
            if (ctrl != null && !ctrl.isRemoved()) {
                return new Resolution(wiredNetwork, ctrl, 1, false, false, "Кабель (×1 FE)", "");
            }
        }
        if (remoteRelay == null || !(machineLevel instanceof ServerLevel serverMachineLevel)) {
            return new Resolution(null, null, 1, false, false, "Нет сети", "Нет подключения к сети");
        }

        MinecraftServer server = serverMachineLevel.getServer();
        Identifier dimId = Identifier.tryParse(remoteRelay.dimension());
        if (dimId == null) {
            return new Resolution(null, null, 1, true, false, "Ошибка связи", "Некорректное измерение ретранслятора");
        }
        ResourceKey<Level> relayDimKey = ResourceKey.create(Registries.DIMENSION, dimId);
        ServerLevel relayLevel = server.getLevel(relayDimKey);
        if (relayLevel == null || !relayLevel.isLoaded(remoteRelay.pos())) {
            return new Resolution(
                    null,
                    null,
                    1,
                    true,
                    false,
                    "Ретранслятор выгружен",
                    "Домашний ретранслятор выгружен (нужен Якорь)");
        }

        BlockEntity relayBe = relayLevel.getBlockEntity(remoteRelay.pos());
        if (!(relayBe instanceof WirelessTransceiverBlockEntity relay) || relay.isRemoved()) {
            return new Resolution(
                    null, null, 1, true, false, "Ретранслятор удалён", "Запомненный ретранслятор не найден");
        }

        boolean sameDim = relayLevel.dimension().equals(serverMachineLevel.dimension());
        boolean dimensional = relay.isDimensional();
        if (!sameDim && !dimensional) {
            return new Resolution(
                    null,
                    null,
                    1,
                    true,
                    true,
                    "Нужен межмир. ретранслятор",
                    "Обычный ретранслятор работает только в своём измерении");
        }
        if (sameDim && !dimensional) {
            double dist = Math.sqrt(relay.getBlockPos().distSqr(machinePos));
            int range = relay.getLinkRange();
            if (dist > range) {
                return new Resolution(
                        null,
                        null,
                        1,
                        true,
                        false,
                        "Вне радиуса",
                        "Вне радиуса ретранслятора (" + (int) Math.round(dist) + " / " + range + " бл.)");
            }
        }

        ResourceNetwork relayNet = relay.getNetwork();
        if (relayNet == null) {
            relayNet = relay.getDevelopmentNetwork();
        }
        if (relayNet == null || !relayNet.isActive()) {
            return new Resolution(null, null, 1, true, !sameDim, "Сеть без питания", "Домашняя сеть неактивна");
        }
        ControllerBlockEntity ctrl = relayNet.getController();
        if (ctrl == null || ctrl.isRemoved()) {
            return new Resolution(null, null, 1, true, !sameDim, "Нет контроллера", "Контроллер сети недоступен");
        }

        int cap = maxFieldMachines(ctrl.getDevelopmentLevel(DevelopmentAttribute.RELAY_CONNECTIONS));
        if (!claimFieldSlot(server, ctrl, serverMachineLevel, machinePos, cap)) {
            return new Resolution(
                    null,
                    null,
                    1,
                    true,
                    !sameDim,
                    "Лимит полевых машин",
                    "Превышен лимит полевых машин сети (" + cap + "/" + cap + ")");
        }

        int tax = energyTaxMultiplier(true, sameDim);
        String label = sameDim ? "Полевая (×2 FE)" : "Межмир. (×3 FE)";
        return new Resolution(relayNet, ctrl, tax, true, !sameDim, label, "");
    }

    private static boolean claimFieldSlot(
            MinecraftServer server,
            ControllerBlockEntity ctrl,
            ServerLevel machineLevel,
            BlockPos machinePos,
            int cap) {
        if (ctrl.getLevel() == null) {
            return false;
        }
        String ctrlKey = machineKey(ctrl.getLevel(), ctrl.getBlockPos());
        String mKey = machineKey(machineLevel, machinePos);
        Set<String> set = ACTIVE_MACHINES.computeIfAbsent(ctrlKey, ignored -> new LinkedHashSet<>());
        synchronized (set) {
            if (set.contains(mKey)) {
                return true;
            }
            // Prune stale/removed/unloaded machines before checking cap
            Iterator<String> it = set.iterator();
            while (it.hasNext()) {
                String existing = it.next();
                if (!isMachineStillValid(server, existing)) {
                    it.remove();
                }
            }
            if (set.size() >= cap) {
                return false;
            }
            set.add(mKey);
            return true;
        }
    }

    private static boolean isMachineStillValid(MinecraftServer server, String key) {
        int sep = key.indexOf('|');
        if (sep <= 0) {
            return false;
        }
        Identifier dimId = Identifier.tryParse(key.substring(0, sep));
        if (dimId == null) {
            return false;
        }
        ServerLevel lvl = server.getLevel(ResourceKey.create(Registries.DIMENSION, dimId));
        if (lvl == null) {
            return false;
        }
        long posLong;
        try {
            posLong = Long.parseLong(key.substring(sep + 1));
        } catch (NumberFormatException e) {
            return false;
        }
        BlockPos pos = BlockPos.of(posLong);
        if (!lvl.isLoaded(pos)) {
            return false;
        }
        BlockEntity be = lvl.getBlockEntity(pos);
        return be instanceof IFieldWirelessMachine fm && !be.isRemoved() && fm.hasRemoteRelay();
    }

    private static String machineKey(Level level, BlockPos pos) {
        return level.dimension().identifier() + "|" + pos.asLong();
    }
}
