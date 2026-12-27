package io.github.c_like_900.simpleresourcenetwork.schematic;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Payloads synchronizing the Matter Projector UI state, material checklist, and control actions. */
public final class MatterProjectorPayloads {
    private MatterProjectorPayloads() {}

    public record MaterialRow(ItemStack item, int needed, int inNetwork, boolean craftable) {
        public static final StreamCodec<RegistryFriendlyByteBuf, MaterialRow> STREAM_CODEC =
                StreamCodec.of(
                        (buf, r) -> {
                            ItemStack.STREAM_CODEC.encode(buf, r.item().copyWithCount(1));
                            buf.writeVarInt(r.needed());
                            buf.writeVarInt(r.inNetwork());
                            buf.writeBoolean(r.craftable());
                        },
                        buf ->
                                new MaterialRow(
                                        ItemStack.STREAM_CODEC.decode(buf),
                                        buf.readVarInt(),
                                        buf.readVarInt(),
                                        buf.readBoolean()));
    }

    /** S2C rich live snapshot for the open MatterProjectorScreen. */
    public record ProjectorSnapshotPayload(
            int containerId,
            BlockPos projectorPos,
            int statusCode,
            String statusDetail,
            int placedCount,
            int totalCount,
            int replaceMode,
            int buildOrder,
            boolean skipMissing,
            boolean showHologram,
            int speedLevel,
            int rangeLevel,
            int tilingLevel,
            int smartBuildLevel,
            int energyPerBlock,
            int maxRange,
            boolean networkActive,
            BlueprintData blueprint,
            List<MaterialRow> materials)
            implements CustomPacketPayload {
        public static final Type<ProjectorSnapshotPayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "projector_snapshot"));

        public static final StreamCodec<RegistryFriendlyByteBuf, ProjectorSnapshotPayload> STREAM_CODEC =
                StreamCodec.of(
                        (buf, p) -> {
                            buf.writeVarInt(p.containerId());
                            buf.writeBlockPos(p.projectorPos());
                            buf.writeVarInt(p.statusCode());
                            buf.writeUtf(p.statusDetail() == null ? "" : p.statusDetail(), 160);
                            buf.writeVarInt(p.placedCount());
                            buf.writeVarInt(p.totalCount());
                            buf.writeByte(p.replaceMode());
                            buf.writeByte(p.buildOrder());
                            buf.writeBoolean(p.skipMissing());
                            buf.writeBoolean(p.showHologram());
                            buf.writeByte(p.speedLevel());
                            buf.writeByte(p.rangeLevel());
                            buf.writeByte(p.tilingLevel());
                            buf.writeByte(p.smartBuildLevel());
                            buf.writeVarInt(p.energyPerBlock());
                            buf.writeVarInt(p.maxRange());
                            buf.writeBoolean(p.networkActive());
                            BlueprintData.STREAM_CODEC.encode(buf, p.blueprint());
                            int count = Math.min(256, p.materials().size());
                            buf.writeVarInt(count);
                            for (int i = 0; i < count; i++) {
                                MaterialRow.STREAM_CODEC.encode(buf, p.materials().get(i));
                            }
                        },
                        buf -> {
                            int cid = buf.readVarInt();
                            BlockPos pos = buf.readBlockPos();
                            int status = buf.readVarInt();
                            String detail = buf.readUtf(160);
                            int placed = buf.readVarInt();
                            int total = buf.readVarInt();
                            int replace = buf.readByte();
                            int order = buf.readByte();
                            boolean skip = buf.readBoolean();
                            boolean holo = buf.readBoolean();
                            int speed = buf.readByte();
                            int range = buf.readByte();
                            int tiling = buf.readByte();
                            int smart = buf.readByte();
                            int fe = buf.readVarInt();
                            int maxR = buf.readVarInt();
                            boolean netActive = buf.readBoolean();
                            BlueprintData bp = BlueprintData.STREAM_CODEC.decode(buf);
                            int matCount = Math.clamp(buf.readVarInt(), 0, 256);
                            List<MaterialRow> rows = new ArrayList<>(matCount);
                            for (int i = 0; i < matCount; i++) {
                                rows.add(MaterialRow.STREAM_CODEC.decode(buf));
                            }
                            return new ProjectorSnapshotPayload(
                                    cid,
                                    pos,
                                    status,
                                    detail,
                                    placed,
                                    total,
                                    replace,
                                    order,
                                    skip,
                                    holo,
                                    speed,
                                    range,
                                    tiling,
                                    smart,
                                    fe,
                                    maxR,
                                    netActive,
                                    bp,
                                    List.copyOf(rows));
                        });

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** C2S control commands for an open Matter Projector menu. */
    public record ProjectorActionPayload(int containerId, int action, ItemStack extraItem)
            implements CustomPacketPayload {
        public static final int ACTION_START = 0;
        public static final int ACTION_PAUSE = 1;
        public static final int ACTION_STOP = 2;
        public static final int ACTION_CYCLE_REPLACE = 3;
        public static final int ACTION_CYCLE_ORDER = 4;
        public static final int ACTION_TOGGLE_SKIP_MISSING = 5;
        public static final int ACTION_TOGGLE_HOLOGRAM = 6;
        public static final int ACTION_ORDER_ONE_MISSING = 7;
        public static final int ACTION_ORDER_ALL_MISSING = 8;

        public static final Type<ProjectorActionPayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "projector_action"));

        public static final StreamCodec<RegistryFriendlyByteBuf, ProjectorActionPayload> STREAM_CODEC =
                StreamCodec.of(
                        (buf, p) -> {
                            buf.writeVarInt(p.containerId());
                            buf.writeVarInt(p.action());
                            ItemStack.OPTIONAL_STREAM_CODEC.encode(
                                    buf, p.extraItem() == null ? ItemStack.EMPTY : p.extraItem());
                        },
                        buf ->
                                new ProjectorActionPayload(
                                        buf.readVarInt(),
                                        buf.readVarInt(),
                                        ItemStack.OPTIONAL_STREAM_CODEC.decode(buf)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
