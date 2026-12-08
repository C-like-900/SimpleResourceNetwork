package io.github.c_like_900.simpleresourcenetwork.network.payload;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkPoolType;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.transfer.fluid.FluidResource;

import java.util.ArrayList;
import java.util.List;

/** Server -> client snapshot of network fluids and pooled resources (energy, XP, source, souls) for GridMenu. */
public record SyncNetworkResourcesPayload(
        int containerId, List<ResourceNetwork.FluidEntry> fluids, List<ResourceNetwork.PoolSummary> pools)
        implements CustomPacketPayload {
    public static final int MAX_FLUID_ENTRIES = 512;
    public static final int MAX_POOL_ENTRIES = 16;

    public static final Type<SyncNetworkResourcesPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "sync_network_resources"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SyncNetworkResourcesPayload> STREAM_CODEC =
            StreamCodec.of(SyncNetworkResourcesPayload::write, SyncNetworkResourcesPayload::read);

    public SyncNetworkResourcesPayload {
        fluids = fluids == null ? List.of() : List.copyOf(fluids);
        pools = pools == null ? List.of() : List.copyOf(pools);
    }

    private static void write(RegistryFriendlyByteBuf buf, SyncNetworkResourcesPayload payload) {
        buf.writeVarInt(payload.containerId());
        int fluidCount = Math.min(payload.fluids().size(), MAX_FLUID_ENTRIES);
        buf.writeVarInt(fluidCount);
        for (int i = 0; i < fluidCount; i++) {
            ResourceNetwork.FluidEntry entry = payload.fluids().get(i);
            FluidResource.STREAM_CODEC.encode(buf, entry.resource());
            buf.writeVarLong(Math.max(0L, entry.amount()));
        }
        int poolCount = Math.min(payload.pools().size(), MAX_POOL_ENTRIES);
        buf.writeVarInt(poolCount);
        for (int i = 0; i < poolCount; i++) {
            ResourceNetwork.PoolSummary pool = payload.pools().get(i);
            buf.writeVarInt(pool.type().ordinal());
            buf.writeVarLong(Math.max(0L, pool.stored()));
            buf.writeVarLong(Math.max(0L, pool.capacity()));
            buf.writeLong(pool.netRatePerTick());
            buf.writeVarInt(Math.max(0, pool.nodeCount()));
        }
    }

    private static SyncNetworkResourcesPayload read(RegistryFriendlyByteBuf buf) {
        int containerId = buf.readVarInt();
        int fluidCount = Math.clamp(buf.readVarInt(), 0, MAX_FLUID_ENTRIES);
        List<ResourceNetwork.FluidEntry> fluids = new ArrayList<>(fluidCount);
        for (int i = 0; i < fluidCount; i++) {
            FluidResource resource = FluidResource.STREAM_CODEC.decode(buf);
            long amount = Math.max(0L, buf.readVarLong());
            if (!resource.isEmpty() && amount > 0L) {
                fluids.add(new ResourceNetwork.FluidEntry(resource, amount));
            }
        }
        int poolCount = Math.clamp(buf.readVarInt(), 0, MAX_POOL_ENTRIES);
        NetworkPoolType[] types = NetworkPoolType.values();
        List<ResourceNetwork.PoolSummary> pools = new ArrayList<>(poolCount);
        for (int i = 0; i < poolCount; i++) {
            int ordinal = buf.readVarInt();
            NetworkPoolType type = ordinal >= 0 && ordinal < types.length ? types[ordinal] : NetworkPoolType.ENERGY;
            long stored = Math.max(0L, buf.readVarLong());
            long capacity = Math.max(0L, buf.readVarLong());
            long netRate = buf.readLong();
            int nodeCount = Math.max(0, buf.readVarInt());
            pools.add(new ResourceNetwork.PoolSummary(type, stored, capacity, netRate, nodeCount));
        }
        return new SyncNetworkResourcesPayload(containerId, fluids, pools);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
