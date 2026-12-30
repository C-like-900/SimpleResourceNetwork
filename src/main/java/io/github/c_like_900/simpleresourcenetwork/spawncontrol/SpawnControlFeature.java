package io.github.c_like_900.simpleresourcenetwork.spawncontrol;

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
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Set;

/** Common registration for Spawn Suppressor (Подавитель спавна) and Spawner Modulator (Феромонный модулятор). */
public final class SpawnControlFeature {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(SimpleResourceNetwork.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SimpleResourceNetwork.MODID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, SimpleResourceNetwork.MODID);
    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, SimpleResourceNetwork.MODID);

    public static final DeferredBlock<SpawnSuppressorBlock> SUPPRESSOR_BLOCK =
            BLOCKS.registerBlock(
                    "spawn_suppressor",
                    SpawnSuppressorBlock::new,
                    props ->
                            props.strength(3.0f)
                                    .sound(SoundType.METAL)
                                    .pushReaction(PushReaction.BLOCK)
                                    .lightLevel(s -> s.getValue(SpawnSuppressorBlock.ACTIVE) ? 6 : 0));
    public static final DeferredItem<BlockItem> SUPPRESSOR_ITEM = ITEMS.registerSimpleBlockItem(SUPPRESSOR_BLOCK);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SpawnSuppressorBlockEntity>>
            SUPPRESSOR_ENTITY =
                    ENTITIES.register(
                            "spawn_suppressor",
                            () ->
                                    new BlockEntityType<>(
                                            SpawnSuppressorBlockEntity::new, Set.of(SUPPRESSOR_BLOCK.get())));
    public static final DeferredHolder<MenuType<?>, MenuType<SpawnSuppressorMenu>> SUPPRESSOR_MENU =
            MENUS.register("spawn_suppressor", () -> IMenuTypeExtension.create(SpawnSuppressorMenu::new));

    public static final DeferredBlock<SpawnerModulatorBlock> MODULATOR_BLOCK =
            BLOCKS.registerBlock(
                    "spawner_modulator",
                    SpawnerModulatorBlock::new,
                    props ->
                            props.strength(2.5f)
                                    .sound(SoundType.METAL)
                                    .pushReaction(PushReaction.BLOCK)
                                    .noOcclusion()
                                    .lightLevel(s -> s.getValue(SpawnerModulatorBlock.ACTIVE) ? 7 : 0));
    public static final DeferredItem<BlockItem> MODULATOR_ITEM = ITEMS.registerSimpleBlockItem(MODULATOR_BLOCK);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SpawnerModulatorBlockEntity>>
            MODULATOR_ENTITY =
                    ENTITIES.register(
                            "spawner_modulator",
                            () ->
                                    new BlockEntityType<>(
                                            SpawnerModulatorBlockEntity::new, Set.of(MODULATOR_BLOCK.get())));
    public static final DeferredHolder<MenuType<?>, MenuType<SpawnerModulatorMenu>> MODULATOR_MENU =
            MENUS.register("spawner_modulator", () -> IMenuTypeExtension.create(SpawnerModulatorMenu::new));

    public record SuppressorConfigPayload(int containerId, BlockPos pos, SpawnControlMath.SuppressorConfig config)
            implements CustomPacketPayload {
        public static final Type<SuppressorConfigPayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "spawn_suppressor_config"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SuppressorConfigPayload> STREAM_CODEC =
                StreamCodec.of(
                        (buf, p) -> {
                            buf.writeVarInt(p.containerId());
                            buf.writeBlockPos(p.pos());
                            p.config().write(buf);
                        },
                        buf ->
                                new SuppressorConfigPayload(
                                        buf.readVarInt(),
                                        buf.readBlockPos(),
                                        SpawnControlMath.SuppressorConfig.read(buf)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record SuppressorStatePayload(
            int containerId,
            BlockPos pos,
            SpawnControlMath.SuppressorConfig config,
            boolean active,
            boolean networkActive,
            int drainPerTick,
            long blockedCount)
            implements CustomPacketPayload {
        public static final Type<SuppressorStatePayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "spawn_suppressor_state"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SuppressorStatePayload> STREAM_CODEC =
                StreamCodec.of(
                        (buf, p) -> {
                            buf.writeVarInt(p.containerId());
                            buf.writeBlockPos(p.pos());
                            p.config().write(buf);
                            buf.writeBoolean(p.active());
                            buf.writeBoolean(p.networkActive());
                            buf.writeVarInt(p.drainPerTick());
                            buf.writeVarLong(p.blockedCount());
                        },
                        buf ->
                                new SuppressorStatePayload(
                                        buf.readVarInt(),
                                        buf.readBlockPos(),
                                        SpawnControlMath.SuppressorConfig.read(buf),
                                        buf.readBoolean(),
                                        buf.readBoolean(),
                                        buf.readVarInt(),
                                        buf.readVarLong()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record ModulatorConfigPayload(int containerId, BlockPos pos, SpawnControlMath.ModulatorConfig config)
            implements CustomPacketPayload {
        public static final Type<ModulatorConfigPayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "spawner_modulator_config"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ModulatorConfigPayload> STREAM_CODEC =
                StreamCodec.of(
                        (buf, p) -> {
                            buf.writeVarInt(p.containerId());
                            buf.writeBlockPos(p.pos());
                            p.config().write(buf);
                        },
                        buf ->
                                new ModulatorConfigPayload(
                                        buf.readVarInt(),
                                        buf.readBlockPos(),
                                        SpawnControlMath.ModulatorConfig.read(buf)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record ModulatorStatePayload(
            int containerId,
            BlockPos pos,
            SpawnControlMath.ModulatorConfig config,
            boolean spawnerAttached,
            String mobName,
            boolean active,
            boolean networkActive,
            int cooldownTicks,
            int cycleTicks,
            String warningText)
            implements CustomPacketPayload {
        public static final int MAX_STR = 96;
        public static final Type<ModulatorStatePayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "spawner_modulator_state"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ModulatorStatePayload> STREAM_CODEC =
                StreamCodec.of(
                        (buf, p) -> {
                            buf.writeVarInt(p.containerId());
                            buf.writeBlockPos(p.pos());
                            p.config().write(buf);
                            buf.writeBoolean(p.spawnerAttached());
                            buf.writeUtf(p.mobName() == null ? "" : p.mobName(), MAX_STR);
                            buf.writeBoolean(p.active());
                            buf.writeBoolean(p.networkActive());
                            buf.writeVarInt(p.cooldownTicks());
                            buf.writeVarInt(p.cycleTicks());
                            buf.writeUtf(p.warningText() == null ? "" : p.warningText(), MAX_STR);
                        },
                        buf ->
                                new ModulatorStatePayload(
                                        buf.readVarInt(),
                                        buf.readBlockPos(),
                                        SpawnControlMath.ModulatorConfig.read(buf),
                                        buf.readBoolean(),
                                        buf.readUtf(MAX_STR),
                                        buf.readBoolean(),
                                        buf.readBoolean(),
                                        buf.readVarInt(),
                                        buf.readVarInt(),
                                        buf.readUtf(MAX_STR)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    private SpawnControlFeature() {}

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
    }

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToServer(
                SuppressorConfigPayload.TYPE,
                SuppressorConfigPayload.STREAM_CODEC,
                (p, ctx) ->
                        ctx.enqueueWork(
                                () -> {
                                    if (ctx.player() instanceof ServerPlayer sp
                                            && sp.containerMenu instanceof SpawnSuppressorMenu menu
                                            && menu.containerId == p.containerId()
                                            && menu.stillValid(sp)) {
                                        menu.applyConfigFromClient(p, sp);
                                    }
                                }));
        registrar.playToClient(
                SuppressorStatePayload.TYPE,
                SuppressorStatePayload.STREAM_CODEC,
                (p, ctx) ->
                        ctx.enqueueWork(
                                () -> {
                                    if (ctx.player().containerMenu instanceof SpawnSuppressorMenu menu
                                            && menu.containerId == p.containerId()) {
                                        menu.receive(p);
                                    }
                                }));
        registrar.playToServer(
                ModulatorConfigPayload.TYPE,
                ModulatorConfigPayload.STREAM_CODEC,
                (p, ctx) ->
                        ctx.enqueueWork(
                                () -> {
                                    if (ctx.player() instanceof ServerPlayer sp
                                            && sp.containerMenu instanceof SpawnerModulatorMenu menu
                                            && menu.containerId == p.containerId()
                                            && menu.stillValid(sp)) {
                                        menu.applyConfigFromClient(p, sp);
                                    }
                                }));
        registrar.playToClient(
                ModulatorStatePayload.TYPE,
                ModulatorStatePayload.STREAM_CODEC,
                (p, ctx) ->
                        ctx.enqueueWork(
                                () -> {
                                    if (ctx.player().containerMenu instanceof SpawnerModulatorMenu menu
                                            && menu.containerId == p.containerId()) {
                                        menu.receive(p);
                                    }
                                }));
    }
}
