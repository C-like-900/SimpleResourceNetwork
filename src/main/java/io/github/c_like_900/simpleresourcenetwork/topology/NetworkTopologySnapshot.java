package io.github.c_like_900.simpleresourcenetwork.topology;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

import java.util.ArrayList;
import java.util.List;

/**
 * Compact, immutable snapshot of a Resource Network's physical &amp; wireless topology sent on demand from the server
 * to the Controller's Blueprint / 3D Network Map screen. Straight cable runs are pre-collapsed into sparse conduit
 * segments so even large bases transfer in a few kilobytes and render at 144 FPS.
 */
public record NetworkTopologySnapshot(
        int containerId,
        String controllerDimension,
        BlockPos controllerPos,
        boolean networkActive,
        boolean hasConflict,
        int totalFunctionalNodes,
        int totalCables,
        int totalDrainFePerTick,
        int activeCrafts,
        List<String> dimensions,
        List<TopologyNode> nodes,
        List<TopologySegment> segments) {

    public static final int MAX_NODES = 256;
    public static final int MAX_SEGMENTS = 512;
    public static final int MAX_DIMENSIONS = 16;

    // Device categories
    public static final byte CAT_CORE = 0;
    public static final byte CAT_STORAGE = 1;
    public static final byte CAT_CRAFTING = 2;
    public static final byte CAT_BUS = 3;
    public static final byte CAT_MACHINE = 4;
    public static final byte CAT_RELAY = 5;
    public static final byte CAT_INFRA = 6;

    // Device health / runtime status
    public static final byte STATUS_OK = 0;
    public static final byte STATUS_ACTIVE = 1;
    public static final byte STATUS_WARNING = 2;
    public static final byte STATUS_ERROR = 3;

    // Edge kinds
    public static final byte EDGE_CABLE = 0;
    public static final byte EDGE_CRAFTING_CABLE = 1;
    public static final byte EDGE_WIRELESS = 2;
    public static final byte EDGE_DIMENSIONAL = 3;

    public record TopologyNode(
            int id,
            String dimension,
            BlockPos pos,
            String blockId,
            String label,
            byte category,
            int energyPerTick,
            byte status,
            String summary,
            byte visualFlags) {

        public static final byte FACING_NONE = 7;
        public static final byte FLAG_LIT = 0x08;

        public TopologyNode {
            dimension = dimension == null ? "" : dimension;
            pos = pos == null ? BlockPos.ZERO : pos.immutable();
            blockId = blockId == null ? "" : blockId;
            label = label == null ? "" : label;
            energyPerTick = Math.max(0, energyPerTick);
            summary = summary == null ? "" : summary;
        }

        public TopologyNode(
                int id,
                String dimension,
                BlockPos pos,
                String blockId,
                String label,
                byte category,
                int energyPerTick,
                byte status,
                String summary) {
            this(id, dimension, pos, blockId, label, category, energyPerTick, status, summary, FACING_NONE);
        }

        public int facing3DDataValue() {
            return visualFlags & 0x07;
        }

        public boolean isLitVisual() {
            return (visualFlags & FLAG_LIT) != 0;
        }
    }

    public record TopologySegment(String dimension, BlockPos from, BlockPos to, byte kind) {
        public TopologySegment {
            dimension = dimension == null ? "" : dimension;
            from = from == null ? BlockPos.ZERO : from.immutable();
            to = to == null ? BlockPos.ZERO : to.immutable();
        }
    }

    public NetworkTopologySnapshot {
        controllerDimension = controllerDimension == null ? "" : controllerDimension;
        controllerPos = controllerPos == null ? BlockPos.ZERO : controllerPos.immutable();
        dimensions = dimensions == null ? List.of() : List.copyOf(dimensions);
        nodes = nodes == null ? List.of() : List.copyOf(nodes);
        segments = segments == null ? List.of() : List.copyOf(segments);
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, NetworkTopologySnapshot> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public NetworkTopologySnapshot decode(RegistryFriendlyByteBuf buf) {
                    int containerId = buf.readVarInt();
                    String ctrlDim = buf.readUtf(128);
                    BlockPos ctrlPos = buf.readBlockPos();
                    boolean active = buf.readBoolean();
                    boolean conflict = buf.readBoolean();
                    int totalFunc = buf.readVarInt();
                    int totalCables = buf.readVarInt();
                    int totalDrain = buf.readVarInt();
                    int activeCrafts = buf.readVarInt();

                    int dimCount = Math.clamp(buf.readVarInt(), 0, MAX_DIMENSIONS);
                    List<String> dims = new ArrayList<>(dimCount);
                    for (int i = 0; i < dimCount; i++) {
                        dims.add(buf.readUtf(128));
                    }

                    int nodeCount = Math.clamp(buf.readVarInt(), 0, MAX_NODES);
                    List<TopologyNode> nodes = new ArrayList<>(nodeCount);
                    for (int i = 0; i < nodeCount; i++) {
                        int id = buf.readVarInt();
                        int dimIdx = buf.readVarInt();
                        String dim = dimIdx >= 0 && dimIdx < dims.size() ? dims.get(dimIdx) : ctrlDim;
                        BlockPos pos = buf.readBlockPos();
                        String blockId = buf.readUtf(128);
                        String label = buf.readUtf(64);
                        byte category = buf.readByte();
                        int fe = buf.readVarInt();
                        byte status = buf.readByte();
                        String summary = buf.readUtf(96);
                        byte visualFlags = buf.readByte();
                        nodes.add(
                                new TopologyNode(
                                        id, dim, pos, blockId, label, category, fe, status, summary, visualFlags));
                    }

                    int segCount = Math.clamp(buf.readVarInt(), 0, MAX_SEGMENTS);
                    List<TopologySegment> segments = new ArrayList<>(segCount);
                    for (int i = 0; i < segCount; i++) {
                        int dimIdx = buf.readVarInt();
                        String dim = dimIdx >= 0 && dimIdx < dims.size() ? dims.get(dimIdx) : ctrlDim;
                        BlockPos from = buf.readBlockPos();
                        BlockPos to = buf.readBlockPos();
                        byte kind = buf.readByte();
                        segments.add(new TopologySegment(dim, from, to, kind));
                    }

                    return new NetworkTopologySnapshot(
                            containerId,
                            ctrlDim,
                            ctrlPos,
                            active,
                            conflict,
                            totalFunc,
                            totalCables,
                            totalDrain,
                            activeCrafts,
                            dims,
                            nodes,
                            segments);
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, NetworkTopologySnapshot value) {
                    buf.writeVarInt(value.containerId());
                    buf.writeUtf(truncate(value.controllerDimension(), 128), 128);
                    buf.writeBlockPos(value.controllerPos());
                    buf.writeBoolean(value.networkActive());
                    buf.writeBoolean(value.hasConflict());
                    buf.writeVarInt(Math.max(0, value.totalFunctionalNodes()));
                    buf.writeVarInt(Math.max(0, value.totalCables()));
                    buf.writeVarInt(Math.max(0, value.totalDrainFePerTick()));
                    buf.writeVarInt(Math.max(0, value.activeCrafts()));

                    List<String> dims =
                            value.dimensions().size() > MAX_DIMENSIONS
                                    ? value.dimensions().subList(0, MAX_DIMENSIONS)
                                    : value.dimensions();
                    buf.writeVarInt(dims.size());
                    for (String d : dims) {
                        buf.writeUtf(truncate(d, 128), 128);
                    }

                    int nLimit = Math.min(value.nodes().size(), MAX_NODES);
                    buf.writeVarInt(nLimit);
                    for (int i = 0; i < nLimit; i++) {
                        TopologyNode n = value.nodes().get(i);
                        buf.writeVarInt(n.id());
                        buf.writeVarInt(Math.max(0, dims.indexOf(n.dimension())));
                        buf.writeBlockPos(n.pos());
                        buf.writeUtf(truncate(n.blockId(), 128), 128);
                        buf.writeUtf(truncate(n.label(), 64), 64);
                        buf.writeByte(n.category());
                        buf.writeVarInt(Math.max(0, n.energyPerTick()));
                        buf.writeByte(n.status());
                        buf.writeUtf(truncate(n.summary(), 96), 96);
                        buf.writeByte(n.visualFlags());
                    }

                    int sLimit = Math.min(value.segments().size(), MAX_SEGMENTS);
                    buf.writeVarInt(sLimit);
                    for (int i = 0; i < sLimit; i++) {
                        TopologySegment s = value.segments().get(i);
                        buf.writeVarInt(Math.max(0, dims.indexOf(s.dimension())));
                        buf.writeBlockPos(s.from());
                        buf.writeBlockPos(s.to());
                        buf.writeByte(s.kind());
                    }
                }
            };

    public static String categoryLabel(byte category) {
        return switch (category) {
            case CAT_CORE -> "Ядро";
            case CAT_STORAGE -> "Хранилища";
            case CAT_CRAFTING -> "Крафт";
            case CAT_BUS -> "Шины";
            case CAT_MACHINE -> "Машины";
            case CAT_RELAY -> "Связь";
            default -> "Инфраструктура";
        };
    }

    public static int categoryColor(byte category) {
        return switch (category) {
            case CAT_CORE -> 0xFFF2C84B;
            case CAT_STORAGE -> 0xFF48E5FF;
            case CAT_CRAFTING -> 0xFFB884FF;
            case CAT_BUS -> 0xFF62E394;
            case CAT_MACHINE -> 0xFFFF9A4A;
            case CAT_RELAY -> 0xFF49B4FF;
            default -> 0xFF63D9C8;
        };
    }

    public static String statusLabel(byte status) {
        return switch (status) {
            case STATUS_ACTIVE -> "Работает";
            case STATUS_WARNING -> "Ожидание / Пауза";
            case STATUS_ERROR -> "Ошибка / Нет сети";
            default -> "В норме";
        };
    }

    public static int statusColor(byte status) {
        return switch (status) {
            case STATUS_ACTIVE -> 0xFF56F0D8;
            case STATUS_WARNING -> 0xFFF0C256;
            case STATUS_ERROR -> 0xFFFF6E64;
            default -> 0xFF7CE6A2;
        };
    }

    private static String truncate(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max);
    }
}
