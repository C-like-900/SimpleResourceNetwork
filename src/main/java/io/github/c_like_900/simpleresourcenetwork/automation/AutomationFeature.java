package io.github.c_like_900.simpleresourcenetwork.automation;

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

/**
 * Common registration for Stage IX — Automation Trio ({@code tick_accelerator}, {@code block_placer}, {@code
 * block_breaker}).
 */
public final class AutomationFeature {
    public static final int MAX_STR = 96;

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(SimpleResourceNetwork.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SimpleResourceNetwork.MODID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, SimpleResourceNetwork.MODID);
    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, SimpleResourceNetwork.MODID);

    public static final DeferredBlock<TickAcceleratorBlock> TICK_ACCELERATOR_BLOCK =
            BLOCKS.registerBlock(
                    "tick_accelerator",
                    TickAcceleratorBlock::new,
                    props ->
                            props.strength(3.5f)
                                    .sound(SoundType.METAL)
                                    .lightLevel(s -> s.getValue(TickAcceleratorBlock.ACTIVE) ? 9 : 1));

    public static final DeferredItem<BlockItem> TICK_ACCELERATOR_ITEM =
            ITEMS.registerItem(
                    "tick_accelerator",
                    props -> new BlockItem(TICK_ACCELERATOR_BLOCK.get(), props.useBlockDescriptionPrefix()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TickAcceleratorBlockEntity>>
            TICK_ACCELERATOR_BE =
                    ENTITIES.register(
                            "tick_accelerator",
                            () ->
                                    new BlockEntityType<>(
                                            TickAcceleratorBlockEntity::new, Set.of(TICK_ACCELERATOR_BLOCK.get())));

    public static final DeferredHolder<MenuType<?>, MenuType<TickAcceleratorMenu>> TICK_ACCELERATOR_MENU =
            MENUS.register("tick_accelerator", () -> IMenuTypeExtension.create(TickAcceleratorMenu::new));

    public static final DeferredBlock<BlockPlacerBlock> BLOCK_PLACER_BLOCK =
            BLOCKS.registerBlock(
                    "block_placer",
                    BlockPlacerBlock::new,
                    props ->
                            props.strength(3.5f)
                                    .sound(SoundType.METAL)
                                    .lightLevel(s -> s.getValue(BlockPlacerBlock.ACTIVE) ? 6 : 0));

    public static final DeferredItem<BlockItem> BLOCK_PLACER_ITEM =
            ITEMS.registerItem(
                    "block_placer",
                    props -> new BlockItem(BLOCK_PLACER_BLOCK.get(), props.useBlockDescriptionPrefix()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BlockPlacerBlockEntity>> BLOCK_PLACER_BE =
            ENTITIES.register(
                    "block_placer",
                    () -> new BlockEntityType<>(BlockPlacerBlockEntity::new, Set.of(BLOCK_PLACER_BLOCK.get())));

    public static final DeferredHolder<MenuType<?>, MenuType<BlockPlacerMenu>> BLOCK_PLACER_MENU =
            MENUS.register("block_placer", () -> IMenuTypeExtension.create(BlockPlacerMenu::new));

    public static final DeferredBlock<BlockBreakerBlock> BLOCK_BREAKER_BLOCK =
            BLOCKS.registerBlock(
                    "block_breaker",
                    BlockBreakerBlock::new,
                    props ->
                            props.strength(3.5f)
                                    .sound(SoundType.METAL)
                                    .lightLevel(s -> s.getValue(BlockBreakerBlock.ACTIVE) ? 6 : 0));

    public static final DeferredItem<BlockItem> BLOCK_BREAKER_ITEM =
            ITEMS.registerItem(
                    "block_breaker",
                    props -> new BlockItem(BLOCK_BREAKER_BLOCK.get(), props.useBlockDescriptionPrefix()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BlockBreakerBlockEntity>> BLOCK_BREAKER_BE =
            ENTITIES.register(
                    "block_breaker",
                    () -> new BlockEntityType<>(BlockBreakerBlockEntity::new, Set.of(BLOCK_BREAKER_BLOCK.get())));

    public static final DeferredHolder<MenuType<?>, MenuType<BlockBreakerMenu>> BLOCK_BREAKER_MENU =
            MENUS.register("block_breaker", () -> IMenuTypeExtension.create(BlockBreakerMenu::new));

    public record AcceleratorConfigPayload(int containerId, BlockPos pos, AutomationMath.TickAcceleratorConfig config)
            implements CustomPacketPayload {
        public static final Type<AcceleratorConfigPayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "tick_accel_config"));

        public static final StreamCodec<RegistryFriendlyByteBuf, AcceleratorConfigPayload> STREAM_CODEC =
                StreamCodec.of(
                        (buf, p) -> {
                            buf.writeVarInt(p.containerId());
                            buf.writeBlockPos(p.pos());
                            p.config().write(buf);
                        },
                        buf ->
                                new AcceleratorConfigPayload(
                                        buf.readVarInt(),
                                        buf.readBlockPos(),
                                        AutomationMath.TickAcceleratorConfig.read(buf)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record AcceleratorStatePayload(
            int containerId,
            BlockPos pos,
            AutomationMath.TickAcceleratorConfig config,
            boolean active,
            boolean networkActive,
            String targetLabel,
            String statusText)
            implements CustomPacketPayload {
        public static final Type<AcceleratorStatePayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "tick_accel_state"));

        public static final StreamCodec<RegistryFriendlyByteBuf, AcceleratorStatePayload> STREAM_CODEC =
                StreamCodec.of(
                        (buf, p) -> {
                            buf.writeVarInt(p.containerId());
                            buf.writeBlockPos(p.pos());
                            p.config().write(buf);
                            buf.writeBoolean(p.active());
                            buf.writeBoolean(p.networkActive());
                            buf.writeUtf(p.targetLabel(), MAX_STR);
                            buf.writeUtf(p.statusText(), MAX_STR);
                        },
                        buf ->
                                new AcceleratorStatePayload(
                                        buf.readVarInt(),
                                        buf.readBlockPos(),
                                        AutomationMath.TickAcceleratorConfig.read(buf),
                                        buf.readBoolean(),
                                        buf.readBoolean(),
                                        buf.readUtf(MAX_STR),
                                        buf.readUtf(MAX_STR)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record PlacerConfigPayload(int containerId, BlockPos pos, AutomationMath.PlacerConfig config)
            implements CustomPacketPayload {
        public static final Type<PlacerConfigPayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "block_placer_config"));

        public static final StreamCodec<RegistryFriendlyByteBuf, PlacerConfigPayload> STREAM_CODEC =
                StreamCodec.of(
                        (buf, p) -> {
                            buf.writeVarInt(p.containerId());
                            buf.writeBlockPos(p.pos());
                            p.config().write(buf);
                        },
                        buf ->
                                new PlacerConfigPayload(
                                        buf.readVarInt(), buf.readBlockPos(), AutomationMath.PlacerConfig.read(buf)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record PlacerFilterPayload(int containerId, BlockPos pos, ItemStack sample) implements CustomPacketPayload {
        public static final Type<PlacerFilterPayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "block_placer_filter"));

        public static final StreamCodec<RegistryFriendlyByteBuf, PlacerFilterPayload> STREAM_CODEC =
                StreamCodec.of(
                        (buf, p) -> {
                            buf.writeVarInt(p.containerId());
                            buf.writeBlockPos(p.pos());
                            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, p.sample());
                        },
                        buf ->
                                new PlacerFilterPayload(
                                        buf.readVarInt(),
                                        buf.readBlockPos(),
                                        ItemStack.OPTIONAL_STREAM_CODEC.decode(buf)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record PlacerStatePayload(
            int containerId,
            BlockPos pos,
            AutomationMath.PlacerConfig config,
            ItemStack filter,
            boolean active,
            boolean networkActive,
            String statusText)
            implements CustomPacketPayload {
        public static final Type<PlacerStatePayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "block_placer_state"));

        public static final StreamCodec<RegistryFriendlyByteBuf, PlacerStatePayload> STREAM_CODEC =
                StreamCodec.of(
                        (buf, p) -> {
                            buf.writeVarInt(p.containerId());
                            buf.writeBlockPos(p.pos());
                            p.config().write(buf);
                            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, p.filter());
                            buf.writeBoolean(p.active());
                            buf.writeBoolean(p.networkActive());
                            buf.writeUtf(p.statusText(), MAX_STR);
                        },
                        buf ->
                                new PlacerStatePayload(
                                        buf.readVarInt(),
                                        buf.readBlockPos(),
                                        AutomationMath.PlacerConfig.read(buf),
                                        ItemStack.OPTIONAL_STREAM_CODEC.decode(buf),
                                        buf.readBoolean(),
                                        buf.readBoolean(),
                                        buf.readUtf(MAX_STR)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record BreakerConfigPayload(int containerId, BlockPos pos, AutomationMath.BreakerConfig config)
            implements CustomPacketPayload {
        public static final Type<BreakerConfigPayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "block_breaker_config"));

        public static final StreamCodec<RegistryFriendlyByteBuf, BreakerConfigPayload> STREAM_CODEC =
                StreamCodec.of(
                        (buf, p) -> {
                            buf.writeVarInt(p.containerId());
                            buf.writeBlockPos(p.pos());
                            p.config().write(buf);
                        },
                        buf ->
                                new BreakerConfigPayload(
                                        buf.readVarInt(), buf.readBlockPos(), AutomationMath.BreakerConfig.read(buf)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record BreakerFilterPayload(int containerId, BlockPos pos, ItemStack sample) implements CustomPacketPayload {
        public static final Type<BreakerFilterPayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "block_breaker_filter"));

        public static final StreamCodec<RegistryFriendlyByteBuf, BreakerFilterPayload> STREAM_CODEC =
                StreamCodec.of(
                        (buf, p) -> {
                            buf.writeVarInt(p.containerId());
                            buf.writeBlockPos(p.pos());
                            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, p.sample());
                        },
                        buf ->
                                new BreakerFilterPayload(
                                        buf.readVarInt(),
                                        buf.readBlockPos(),
                                        ItemStack.OPTIONAL_STREAM_CODEC.decode(buf)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record BreakerStatePayload(
            int containerId,
            BlockPos pos,
            AutomationMath.BreakerConfig config,
            ItemStack filter,
            boolean active,
            boolean networkActive,
            String statusText)
            implements CustomPacketPayload {
        public static final Type<BreakerStatePayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "block_breaker_state"));

        public static final StreamCodec<RegistryFriendlyByteBuf, BreakerStatePayload> STREAM_CODEC =
                StreamCodec.of(
                        (buf, p) -> {
                            buf.writeVarInt(p.containerId());
                            buf.writeBlockPos(p.pos());
                            p.config().write(buf);
                            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, p.filter());
                            buf.writeBoolean(p.active());
                            buf.writeBoolean(p.networkActive());
                            buf.writeUtf(p.statusText(), MAX_STR);
                        },
                        buf ->
                                new BreakerStatePayload(
                                        buf.readVarInt(),
                                        buf.readBlockPos(),
                                        AutomationMath.BreakerConfig.read(buf),
                                        ItemStack.OPTIONAL_STREAM_CODEC.decode(buf),
                                        buf.readBoolean(),
                                        buf.readBoolean(),
                                        buf.readUtf(MAX_STR)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    private AutomationFeature() {}

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
    }

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        var reg = event.registrar("1");
        reg.playToServer(
                AcceleratorConfigPayload.TYPE,
                AcceleratorConfigPayload.STREAM_CODEC,
                AutomationFeature::handleAccelConfig);
        reg.playToClient(
                AcceleratorStatePayload.TYPE,
                AcceleratorStatePayload.STREAM_CODEC,
                AutomationFeature::handleAccelState);
        reg.playToServer(
                PlacerConfigPayload.TYPE, PlacerConfigPayload.STREAM_CODEC, AutomationFeature::handlePlacerConfig);
        reg.playToServer(
                PlacerFilterPayload.TYPE, PlacerFilterPayload.STREAM_CODEC, AutomationFeature::handlePlacerFilter);
        reg.playToClient(
                PlacerStatePayload.TYPE, PlacerStatePayload.STREAM_CODEC, AutomationFeature::handlePlacerState);
        reg.playToServer(
                BreakerConfigPayload.TYPE, BreakerConfigPayload.STREAM_CODEC, AutomationFeature::handleBreakerConfig);
        reg.playToServer(
                BreakerFilterPayload.TYPE, BreakerFilterPayload.STREAM_CODEC, AutomationFeature::handleBreakerFilter);
        reg.playToClient(
                BreakerStatePayload.TYPE, BreakerStatePayload.STREAM_CODEC, AutomationFeature::handleBreakerState);
    }

    private static void handleAccelConfig(AcceleratorConfigPayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(
                () -> {
                    if (ctx.player() instanceof ServerPlayer sp
                            && sp.containerMenu instanceof TickAcceleratorMenu menu
                            && menu.containerId == payload.containerId()) {
                        menu.handleConfigUpdate(payload.config());
                    }
                });
    }

    private static void handleAccelState(AcceleratorStatePayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(
                () -> {
                    if (ctx.player() != null
                            && ctx.player().containerMenu instanceof TickAcceleratorMenu menu
                            && menu.containerId == payload.containerId()) {
                        menu.applyState(payload);
                    }
                });
    }

    private static void handlePlacerConfig(PlacerConfigPayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(
                () -> {
                    if (ctx.player() instanceof ServerPlayer sp
                            && sp.containerMenu instanceof BlockPlacerMenu menu
                            && menu.containerId == payload.containerId()) {
                        menu.handleConfigUpdate(payload.config());
                    }
                });
    }

    private static void handlePlacerFilter(PlacerFilterPayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(
                () -> {
                    if (ctx.player() instanceof ServerPlayer sp
                            && sp.containerMenu instanceof BlockPlacerMenu menu
                            && menu.containerId == payload.containerId()) {
                        menu.handleFilterUpdate(payload.sample());
                    }
                });
    }

    private static void handlePlacerState(PlacerStatePayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(
                () -> {
                    if (ctx.player() != null
                            && ctx.player().containerMenu instanceof BlockPlacerMenu menu
                            && menu.containerId == payload.containerId()) {
                        menu.applyState(payload);
                    }
                });
    }

    private static void handleBreakerConfig(BreakerConfigPayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(
                () -> {
                    if (ctx.player() instanceof ServerPlayer sp
                            && sp.containerMenu instanceof BlockBreakerMenu menu
                            && menu.containerId == payload.containerId()) {
                        menu.handleConfigUpdate(payload.config());
                    }
                });
    }

    private static void handleBreakerFilter(BreakerFilterPayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(
                () -> {
                    if (ctx.player() instanceof ServerPlayer sp
                            && sp.containerMenu instanceof BlockBreakerMenu menu
                            && menu.containerId == payload.containerId()) {
                        menu.handleFilterUpdate(payload.sample());
                    }
                });
    }

    private static void handleBreakerState(BreakerStatePayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(
                () -> {
                    if (ctx.player() != null
                            && ctx.player().containerMenu instanceof BlockBreakerMenu menu
                            && menu.containerId == payload.containerId()) {
                        menu.applyState(payload);
                    }
                });
    }
}
