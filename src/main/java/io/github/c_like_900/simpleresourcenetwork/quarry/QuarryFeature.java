package io.github.c_like_900.simpleresourcenetwork.quarry;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Set;

/** Common registration for Stage X — Clean Spatial Quarry ({@code spatial_quarry}). */
public final class QuarryFeature {
    public static final int MAX_STR = 96;
    public static final int ACTION_TOGGLE_RUN = 1;
    public static final int ACTION_RESET = 2;

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(SimpleResourceNetwork.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SimpleResourceNetwork.MODID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, SimpleResourceNetwork.MODID);
    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, SimpleResourceNetwork.MODID);

    public static final DeferredBlock<SpatialQuarryBlock> BLOCK =
            BLOCKS.registerBlock(
                    "spatial_quarry",
                    SpatialQuarryBlock::new,
                    props ->
                            props.strength(4.0f)
                                    .sound(SoundType.METAL)
                                    .lightLevel(s -> s.getValue(SpatialQuarryBlock.ACTIVE) ? 10 : 2));

    public static final DeferredItem<BlockItem> ITEM =
            ITEMS.registerItem(
                    "spatial_quarry", props -> new BlockItem(BLOCK.get(), props.useBlockDescriptionPrefix()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SpatialQuarryBlockEntity>> BLOCK_ENTITY =
            ENTITIES.register(
                    "spatial_quarry", () -> new BlockEntityType<>(SpatialQuarryBlockEntity::new, Set.of(BLOCK.get())));

    public static final DeferredHolder<MenuType<?>, MenuType<SpatialQuarryMenu>> MENU =
            MENUS.register("spatial_quarry", () -> IMenuTypeExtension.create(SpatialQuarryMenu::new));

    public record QuarryConfigPayload(int containerId, BlockPos pos, SpatialQuarryMath.QuarryConfig config)
            implements CustomPacketPayload {
        public static final Type<QuarryConfigPayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "spatial_quarry_config"));

        public static final StreamCodec<RegistryFriendlyByteBuf, QuarryConfigPayload> STREAM_CODEC =
                StreamCodec.of(
                        (buf, p) -> {
                            buf.writeVarInt(p.containerId());
                            buf.writeBlockPos(p.pos());
                            p.config().write(buf);
                        },
                        buf ->
                                new QuarryConfigPayload(
                                        buf.readVarInt(),
                                        buf.readBlockPos(),
                                        SpatialQuarryMath.QuarryConfig.read(buf)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record QuarryFilterPayload(int containerId, BlockPos pos, ItemStack sample) implements CustomPacketPayload {
        public static final Type<QuarryFilterPayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "spatial_quarry_filter"));

        public static final StreamCodec<RegistryFriendlyByteBuf, QuarryFilterPayload> STREAM_CODEC =
                StreamCodec.of(
                        (buf, p) -> {
                            buf.writeVarInt(p.containerId());
                            buf.writeBlockPos(p.pos());
                            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, p.sample());
                        },
                        buf ->
                                new QuarryFilterPayload(
                                        buf.readVarInt(),
                                        buf.readBlockPos(),
                                        ItemStack.OPTIONAL_STREAM_CODEC.decode(buf)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record QuarryActionPayload(int containerId, BlockPos pos, int action) implements CustomPacketPayload {
        public static final Type<QuarryActionPayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "spatial_quarry_action"));

        public static final StreamCodec<RegistryFriendlyByteBuf, QuarryActionPayload> STREAM_CODEC =
                StreamCodec.of(
                        (buf, p) -> {
                            buf.writeVarInt(p.containerId());
                            buf.writeBlockPos(p.pos());
                            buf.writeVarInt(p.action());
                        },
                        buf -> new QuarryActionPayload(buf.readVarInt(), buf.readBlockPos(), buf.readVarInt()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record QuarryStatePayload(
            int containerId,
            BlockPos pos,
            SpatialQuarryMath.QuarryConfig config,
            ItemStack filter,
            boolean running,
            boolean connected,
            int scanY,
            long minedCount,
            int energyTax,
            String connectionLabel,
            String statusText)
            implements CustomPacketPayload {
        public static final Type<QuarryStatePayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "spatial_quarry_state"));

        public static final StreamCodec<RegistryFriendlyByteBuf, QuarryStatePayload> STREAM_CODEC =
                StreamCodec.of(
                        (buf, p) -> {
                            buf.writeVarInt(p.containerId());
                            buf.writeBlockPos(p.pos());
                            p.config().write(buf);
                            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, p.filter());
                            buf.writeBoolean(p.running());
                            buf.writeBoolean(p.connected());
                            buf.writeVarInt(p.scanY());
                            buf.writeVarLong(p.minedCount());
                            buf.writeVarInt(p.energyTax());
                            buf.writeUtf(p.connectionLabel(), MAX_STR);
                            buf.writeUtf(p.statusText(), MAX_STR);
                        },
                        buf ->
                                new QuarryStatePayload(
                                        buf.readVarInt(),
                                        buf.readBlockPos(),
                                        SpatialQuarryMath.QuarryConfig.read(buf),
                                        ItemStack.OPTIONAL_STREAM_CODEC.decode(buf),
                                        buf.readBoolean(),
                                        buf.readBoolean(),
                                        buf.readVarInt(),
                                        buf.readVarLong(),
                                        buf.readVarInt(),
                                        buf.readUtf(MAX_STR),
                                        buf.readUtf(MAX_STR)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    private QuarryFeature() {}

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
    }

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        var reg = event.registrar("1");
        reg.playToServer(QuarryConfigPayload.TYPE, QuarryConfigPayload.STREAM_CODEC, QuarryFeature::handleConfig);
        reg.playToServer(QuarryFilterPayload.TYPE, QuarryFilterPayload.STREAM_CODEC, QuarryFeature::handleFilter);
        reg.playToServer(QuarryActionPayload.TYPE, QuarryActionPayload.STREAM_CODEC, QuarryFeature::handleAction);
        reg.playToClient(QuarryStatePayload.TYPE, QuarryStatePayload.STREAM_CODEC, QuarryFeature::handleState);
    }

    private static void handleConfig(QuarryConfigPayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(
                () -> {
                    if (ctx.player() instanceof ServerPlayer sp
                            && sp.containerMenu instanceof SpatialQuarryMenu menu
                            && menu.containerId == payload.containerId()) {
                        menu.handleConfigUpdate(payload.config());
                    }
                });
    }

    private static void handleFilter(QuarryFilterPayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(
                () -> {
                    if (ctx.player() instanceof ServerPlayer sp
                            && sp.containerMenu instanceof SpatialQuarryMenu menu
                            && menu.containerId == payload.containerId()) {
                        menu.handleFilterUpdate(payload.sample());
                    }
                });
    }

    private static void handleAction(QuarryActionPayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(
                () -> {
                    if (ctx.player() instanceof ServerPlayer sp
                            && sp.containerMenu instanceof SpatialQuarryMenu menu
                            && menu.containerId == payload.containerId()) {
                        menu.handleAction(payload.action());
                    }
                });
    }

    private static void handleState(QuarryStatePayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(
                () -> {
                    if (ctx.player() != null
                            && ctx.player().containerMenu instanceof SpatialQuarryMenu menu
                            && menu.containerId == payload.containerId()) {
                        menu.applyState(payload);
                    }
                });
    }
}
