package io.github.c_like_900.simpleresourcenetwork.potion;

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

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Common registration for Stage VIII — Alchemical Potion Diffuser ({@code potion_diffuser}). */
public final class PotionFeature {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(SimpleResourceNetwork.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SimpleResourceNetwork.MODID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, SimpleResourceNetwork.MODID);
    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, SimpleResourceNetwork.MODID);

    public static final DeferredBlock<PotionDiffuserBlock> BLOCK =
            BLOCKS.registerBlock(
                    "potion_diffuser",
                    PotionDiffuserBlock::new,
                    props ->
                            props.strength(3.5f)
                                    .sound(SoundType.METAL)
                                    .lightLevel(s -> s.getValue(PotionDiffuserBlock.ACTIVE) ? 9 : 2));

    public static final DeferredItem<BlockItem> ITEM =
            ITEMS.registerItem(
                    "potion_diffuser", props -> new BlockItem(BLOCK.get(), props.useBlockDescriptionPrefix()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PotionDiffuserBlockEntity>> BLOCK_ENTITY =
            ENTITIES.register(
                    "potion_diffuser",
                    () -> new BlockEntityType<>(PotionDiffuserBlockEntity::new, Set.of(BLOCK.get())));

    public static final DeferredHolder<MenuType<?>, MenuType<PotionDiffuserMenu>> MENU =
            MENUS.register("potion_diffuser", () -> IMenuTypeExtension.create(PotionDiffuserMenu::new));

    public record DiffuserConfigPayload(int containerId, BlockPos pos, PotionDiffuserMath.DiffuserConfig config)
            implements CustomPacketPayload {
        public static final Type<DiffuserConfigPayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "potion_diffuser_config"));

        public static final StreamCodec<RegistryFriendlyByteBuf, DiffuserConfigPayload> STREAM_CODEC =
                StreamCodec.of(
                        (buf, p) -> {
                            buf.writeVarInt(p.containerId());
                            buf.writeBlockPos(p.pos());
                            p.config().write(buf);
                        },
                        buf ->
                                new DiffuserConfigPayload(
                                        buf.readVarInt(),
                                        buf.readBlockPos(),
                                        PotionDiffuserMath.DiffuserConfig.read(buf)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record DiffuserFilterPayload(int containerId, BlockPos pos, int slot, ItemStack sample)
            implements CustomPacketPayload {
        public static final Type<DiffuserFilterPayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "potion_diffuser_filter"));

        public static final StreamCodec<RegistryFriendlyByteBuf, DiffuserFilterPayload> STREAM_CODEC =
                StreamCodec.of(
                        (buf, p) -> {
                            buf.writeVarInt(p.containerId());
                            buf.writeBlockPos(p.pos());
                            buf.writeVarInt(p.slot());
                            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, p.sample());
                        },
                        buf ->
                                new DiffuserFilterPayload(
                                        buf.readVarInt(),
                                        buf.readBlockPos(),
                                        buf.readVarInt(),
                                        ItemStack.OPTIONAL_STREAM_CODEC.decode(buf)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record DiffuserStatePayload(
            int containerId,
            BlockPos pos,
            PotionDiffuserMath.DiffuserConfig config,
            boolean active,
            boolean networkActive,
            String statusText,
            List<ItemStack> templates,
            int[] charges)
            implements CustomPacketPayload {
        public static final int MAX_STR = 96;
        public static final Type<DiffuserStatePayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "potion_diffuser_state"));

        public static final StreamCodec<RegistryFriendlyByteBuf, DiffuserStatePayload> STREAM_CODEC =
                StreamCodec.of(
                        (buf, p) -> {
                            buf.writeVarInt(p.containerId());
                            buf.writeBlockPos(p.pos());
                            p.config().write(buf);
                            buf.writeBoolean(p.active());
                            buf.writeBoolean(p.networkActive());
                            buf.writeUtf(p.statusText(), MAX_STR);
                            for (int i = 0; i < PotionDiffuserMath.CHANNEL_COUNT; i++) {
                                ItemStack st = i < p.templates().size() ? p.templates().get(i) : ItemStack.EMPTY;
                                ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, st);
                                buf.writeVarInt(i < p.charges().length ? p.charges()[i] : 0);
                            }
                        },
                        buf -> {
                            int cid = buf.readVarInt();
                            BlockPos bp = buf.readBlockPos();
                            var cfg = PotionDiffuserMath.DiffuserConfig.read(buf);
                            boolean act = buf.readBoolean();
                            boolean net = buf.readBoolean();
                            String status = buf.readUtf(MAX_STR);
                            List<ItemStack> tpls = new ArrayList<>(PotionDiffuserMath.CHANNEL_COUNT);
                            int[] ch = new int[PotionDiffuserMath.CHANNEL_COUNT];
                            for (int i = 0; i < PotionDiffuserMath.CHANNEL_COUNT; i++) {
                                tpls.add(ItemStack.OPTIONAL_STREAM_CODEC.decode(buf));
                                ch[i] = buf.readVarInt();
                            }
                            return new DiffuserStatePayload(cid, bp, cfg, act, net, status, tpls, ch);
                        });

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    private PotionFeature() {}

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
    }

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        var reg = event.registrar("1");
        reg.playToServer(DiffuserConfigPayload.TYPE, DiffuserConfigPayload.STREAM_CODEC, PotionFeature::handleConfig);
        reg.playToServer(DiffuserFilterPayload.TYPE, DiffuserFilterPayload.STREAM_CODEC, PotionFeature::handleFilter);
        reg.playToClient(DiffuserStatePayload.TYPE, DiffuserStatePayload.STREAM_CODEC, PotionFeature::handleState);
    }

    private static void handleConfig(DiffuserConfigPayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(
                () -> {
                    if (ctx.player() instanceof ServerPlayer sp
                            && sp.containerMenu instanceof PotionDiffuserMenu menu
                            && menu.containerId == payload.containerId()) {
                        menu.handleConfigUpdate(payload.config());
                    }
                });
    }

    private static void handleFilter(DiffuserFilterPayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(
                () -> {
                    if (ctx.player() instanceof ServerPlayer sp
                            && sp.containerMenu instanceof PotionDiffuserMenu menu
                            && menu.containerId == payload.containerId()) {
                        menu.handleChannelFilter(payload.slot(), payload.sample());
                    }
                });
    }

    private static void handleState(DiffuserStatePayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(
                () -> {
                    if (ctx.player() != null
                            && ctx.player().containerMenu instanceof PotionDiffuserMenu menu
                            && menu.containerId == payload.containerId()) {
                        menu.applyState(payload);
                    }
                });
    }
}
