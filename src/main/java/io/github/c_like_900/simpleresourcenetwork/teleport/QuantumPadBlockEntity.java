package io.github.c_like_900.simpleresourcenetwork.teleport;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;

import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 1-to-1 Quantum Teleport Pad (Квантовая плита): links strictly 1:1 with another Quantum Pad via {@code
 * network_linker}, draws FE from its connected SRN Controller, and teleports any player who stands on it for 2 full
 * seconds (40 ticks) cleanly without immediate bounce-back.
 */
public final class QuantumPadBlockEntity extends BlockEntity implements INetworkNode {
    private @Nullable ResourceNetwork network;
    private @Nullable BlockPos linkedPos;
    private String linkedDimension = "";

    private final Map<UUID, Integer> standingTicks = new HashMap<>();
    private final Set<UUID> arrivalImmunity = new HashSet<>();

    public QuantumPadBlockEntity(BlockPos pos, BlockState state) {
        super(TeleportFeature.PAD_ENTITY.get(), pos, state);
    }

    public boolean isLinked() {
        return linkedPos != null && !linkedDimension.isEmpty();
    }

    public @Nullable BlockPos getLinkedPos() {
        return linkedPos;
    }

    public String getLinkedDimension() {
        return linkedDimension;
    }

    public boolean isNetworkActive() {
        return network != null && network.isActive();
    }

    public void markArrived(UUID playerUuid) {
        if (playerUuid != null) {
            arrivalImmunity.add(playerUuid);
            standingTicks.remove(playerUuid);
        }
    }

    /** Establishes a clean bidirectional 1:1 link between two Quantum Pads (unlinking any previous partners). */
    public static void linkPair(QuantumPadBlockEntity a, QuantumPadBlockEntity b) {
        if (a == null || b == null || a == b || a.level == null || b.level == null) {
            return;
        }
        a.unlinkPartner();
        b.unlinkPartner();
        String dimA = a.level.dimension().identifier().toString();
        String dimB = b.level.dimension().identifier().toString();
        a.setDirectLink(b.worldPosition, dimB);
        b.setDirectLink(a.worldPosition, dimA);
    }

    private void setDirectLink(@Nullable BlockPos pos, String dimension) {
        this.linkedPos = pos == null ? null : pos.immutable();
        this.linkedDimension = (pos == null || dimension == null) ? "" : dimension;
        this.standingTicks.clear();
        syncVisualState();
    }

    /** Unlinks this pad and, if its partner is loaded, clears the partner's link too. */
    public boolean unlinkPartner() {
        if (!isLinked()) {
            return false;
        }
        BlockPos oldPos = linkedPos;
        String oldDim = linkedDimension;
        setDirectLink(null, "");
        if (level instanceof ServerLevel sl && oldPos != null && !oldDim.isEmpty()) {
            QuantumPadBlockEntity partner = resolvePad(sl.getServer(), oldPos, oldDim, false);
            if (partner != null
                    && worldPosition.equals(partner.linkedPos)
                    && sl.dimension().identifier().toString().equals(partner.linkedDimension)) {
                partner.setDirectLink(null, "");
            }
        }
        return true;
    }

    public static @Nullable QuantumPadBlockEntity resolvePad(
            @Nullable MinecraftServer server, BlockPos pos, String dimensionId, boolean loadChunk) {
        if (server == null || pos == null || dimensionId == null || dimensionId.isEmpty()) {
            return null;
        }
        Identifier id = Identifier.tryParse(dimensionId);
        if (id == null) {
            return null;
        }
        ServerLevel targetLevel = server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
        if (targetLevel == null) {
            return null;
        }
        if (loadChunk) {
            targetLevel.getChunkAt(pos);
        } else if (!targetLevel.isLoaded(pos)) {
            return null;
        }
        return targetLevel.getBlockEntity(pos) instanceof QuantumPadBlockEntity pad ? pad : null;
    }

    public void serverTick() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        if ((serverLevel.getGameTime() + worldPosition.hashCode()) % 10L == 0L) {
            syncVisualState();
        }
        if (!isLinked() || !isNetworkActive()) {
            if (!standingTicks.isEmpty()) {
                standingTicks.clear();
            }
            return;
        }

        AABB standZone =
                new AABB(
                        worldPosition.getX() + 0.08,
                        worldPosition.getY(),
                        worldPosition.getZ() + 0.08,
                        worldPosition.getX() + 0.92,
                        worldPosition.getY() + 1.15,
                        worldPosition.getZ() + 0.92);
        List<ServerPlayer> players =
                serverLevel.getEntitiesOfClass(ServerPlayer.class, standZone, p -> p.isAlive() && !p.isSpectator());

        Set<UUID> present = new HashSet<>(players.size());
        for (ServerPlayer p : players) {
            present.add(p.getUUID());
        }
        standingTicks.keySet().retainAll(present);
        arrivalImmunity.retainAll(present);

        for (ServerPlayer player : players) {
            UUID id = player.getUUID();
            if (arrivalImmunity.contains(id)) {
                continue;
            }
            int next = standingTicks.getOrDefault(id, 0) + 1;
            standingTicks.put(id, next);

            if (next % 4 == 0 && next < TeleportMath.CHARGE_TICKS) {
                serverLevel.sendParticles(
                        ParticleTypes.PORTAL,
                        worldPosition.getX() + 0.5,
                        worldPosition.getY() + 0.35,
                        worldPosition.getZ() + 0.5,
                        4,
                        0.28,
                        0.25,
                        0.28,
                        0.04);
                player.sendOverlayMessage(
                        Component.literal(TeleportMath.formatChargeBar("Квантовый перенос", next))
                                .withStyle(ChatFormatting.AQUA));
            }
            if (next == 1) {
                serverLevel.playSound(null, worldPosition, SoundEvents.BEACON_AMBIENT, SoundSource.BLOCKS, 0.35f, 1.4f);
            }

            if (next >= TeleportMath.CHARGE_TICKS) {
                standingTicks.remove(id);
                executeTeleport(serverLevel, player);
            }
        }
    }

    /** Executes the 1:1 teleport for a player who finished standing 40 ticks on this pad. Exposed for tests. */
    public boolean executeTeleport(ServerLevel sourceLevel, ServerPlayer player) {
        if (!isLinked() || linkedPos == null || !isNetworkActive()) {
            return false;
        }
        ControllerBlockEntity ctrl = network != null ? network.getController() : null;
        if (ctrl == null || ctrl.isRemoved()) {
            return false;
        }
        QuantumPadBlockEntity partner = resolvePad(sourceLevel.getServer(), linkedPos, linkedDimension, true);
        if (partner == null || !(partner.getLevel() instanceof ServerLevel targetLevel)) {
            player.sendOverlayMessage(
                    Component.literal("Парная квантовая плита не найдена — связь сброшена")
                            .withStyle(ChatFormatting.RED));
            unlinkPartner();
            return false;
        }

        boolean crossDim = !sourceLevel.dimension().equals(targetLevel.dimension());
        double dist = crossDim ? 0.0 : Math.sqrt(worldPosition.distSqr(linkedPos));
        int cost = player.isCreative() ? 0 : TeleportMath.padEnergyCost(dist, crossDim);
        if (cost > 0 && ctrl.getEnergyStorage().getEnergyStored() < cost) {
            player.sendOverlayMessage(
                    Component.literal("Недостаточно энергии сети: нужно " + cost + " FE")
                            .withStyle(ChatFormatting.RED));
            return false;
        }
        if (cost > 0) {
            ctrl.getEnergyStorage().extractEnergy(cost, false);
        }

        partner.markArrived(player.getUUID());
        sourceLevel.playSound(null, worldPosition, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.9f, 1.15f);
        sourceLevel.sendParticles(
                ParticleTypes.PORTAL,
                worldPosition.getX() + 0.5,
                worldPosition.getY() + 0.6,
                worldPosition.getZ() + 0.5,
                18,
                0.35,
                0.5,
                0.35,
                0.08);

        player.teleportTo(
                targetLevel,
                linkedPos.getX() + 0.5,
                linkedPos.getY() + 0.25,
                linkedPos.getZ() + 0.5,
                Set.of(),
                player.getYRot(),
                player.getXRot(),
                false);

        targetLevel.playSound(null, linkedPos, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.9f, 0.95f);
        targetLevel.sendParticles(
                ParticleTypes.PORTAL,
                linkedPos.getX() + 0.5,
                linkedPos.getY() + 0.6,
                linkedPos.getZ() + 0.5,
                20,
                0.35,
                0.5,
                0.35,
                0.08);
        player.sendOverlayMessage(
                Component.literal("Перенос выполнен" + (cost > 0 ? " (-" + cost + " FE)" : ""))
                        .withStyle(ChatFormatting.GREEN));
        return true;
    }

    public int getStandingTicks(UUID playerUuid) {
        return standingTicks.getOrDefault(playerUuid, 0);
    }

    public boolean hasArrivalImmunity(UUID playerUuid) {
        return arrivalImmunity.contains(playerUuid);
    }

    public String describeForTopology() {
        if (!isLinked() || linkedPos == null) {
            return "Не связана (используйте Сетевой связыватель)";
        }
        return "1:1 → " + linkedPos.getX() + ", " + linkedPos.getY() + ", " + linkedPos.getZ();
    }

    private void syncVisualState() {
        setChanged();
        if (level == null || level.isClientSide()) {
            return;
        }
        BlockState st = getBlockState();
        boolean desiredActive = isLinked() && isNetworkActive();
        if (st.hasProperty(QuantumPadBlock.ACTIVE) && st.getValue(QuantumPadBlock.ACTIVE) != desiredActive) {
            level.setBlock(worldPosition, st.setValue(QuantumPadBlock.ACTIVE, desiredActive), Block.UPDATE_ALL);
        } else {
            level.sendBlockUpdated(worldPosition, st, st, Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide()) {
            NetworkGraph.findControllerAndRebuild(level, worldPosition);
        }
    }

    @Override
    public Level getLevel() {
        return super.getLevel();
    }

    @Override
    public BlockPos getBlockPos() {
        return worldPosition;
    }

    @Override
    public @Nullable ResourceNetwork getNetwork() {
        return network;
    }

    @Override
    public void setNetwork(@Nullable ResourceNetwork network) {
        this.network = network;
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putBoolean("HasLink", isLinked());
        if (linkedPos != null) {
            output.putInt("LinkX", linkedPos.getX());
            output.putInt("LinkY", linkedPos.getY());
            output.putInt("LinkZ", linkedPos.getZ());
            output.putString("LinkDim", linkedDimension);
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        if (input.getBooleanOr("HasLink", false)) {
            linkedPos =
                    new BlockPos(input.getIntOr("LinkX", 0), input.getIntOr("LinkY", 0), input.getIntOr("LinkZ", 0));
            linkedDimension = input.getStringOr("LinkDim", "");
            if (linkedDimension.isEmpty()) {
                linkedPos = null;
            }
        } else {
            linkedPos = null;
            linkedDimension = "";
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
