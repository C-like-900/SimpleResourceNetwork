package io.github.c_like_900.simpleresourcenetwork.network.payload;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.menu.ControllerMenu;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentView;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import java.util.ArrayList;
import java.util.List;

public record ControllerSnapshotPayload(int containerId, int energy, int capacity, int drain, int nodes,
                                        int status, List<DevelopmentView> attributes, String message) implements CustomPacketPayload {
    public ControllerSnapshotPayload {
        if(attributes.size()!=DevelopmentAttribute.COUNT) throw new IllegalArgumentException("Expected all development attributes");
        attributes=List.copyOf(attributes);
    }
    public static final Type<ControllerSnapshotPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID,"controller_snapshot"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ControllerSnapshotPayload> STREAM_CODEC = new StreamCodec<>() {
        public ControllerSnapshotPayload decode(RegistryFriendlyByteBuf b) {
            int menu = b.readVarInt(), energy = b.readVarInt(), capacity = b.readVarInt(), drain = b.readVarInt(), nodes = b.readVarInt(), status = b.readVarInt();
            int size = b.readVarInt();
            if (size != DevelopmentAttribute.COUNT) throw new IllegalArgumentException("Expected all development attributes");
            List<DevelopmentView> branches = new ArrayList<>();
            for (int i=0;i<size;i++) {
                int level = b.readVarInt(), maximum = b.readVarInt();
                if (level < 0 || maximum < level || maximum > 5) throw new IllegalArgumentException("Invalid development level");
                String current = b.readUtf(256), next = b.readUtf(256);
                int costs = b.readVarInt();
                if (costs < 0 || costs > 4) throw new IllegalArgumentException("Too many upgrade costs");
                List<DevelopmentView.Cost> entries = new ArrayList<>();
                for (int j=0;j<costs;j++) entries.add(new DevelopmentView.Cost(ItemStack.STREAM_CODEC.decode(b), b.readVarInt(), b.readVarInt()));
                branches.add(new DevelopmentView(level,maximum,current,next,entries,b.readBoolean(),b.readUtf(256)));
            }
            return new ControllerSnapshotPayload(menu,energy,capacity,drain,nodes,status,List.copyOf(branches),b.readUtf(256));
        }
        public void encode(RegistryFriendlyByteBuf b, ControllerSnapshotPayload p) {
            b.writeVarInt(p.containerId); b.writeVarInt(p.energy); b.writeVarInt(p.capacity);
            b.writeVarInt(p.drain); b.writeVarInt(p.nodes); b.writeVarInt(p.status); b.writeVarInt(p.attributes.size());
            for (DevelopmentView v:p.attributes) {
                b.writeVarInt(v.level()); b.writeVarInt(v.maximum()); b.writeUtf(v.currentEffect(),256); b.writeUtf(v.nextEffect(),256);
                b.writeVarInt(v.costs().size());
                for (DevelopmentView.Cost c:v.costs()) {
                    ItemStack.STREAM_CODEC.encode(b,c.item()); b.writeVarInt(c.required()); b.writeVarInt(c.available());
                }
                b.writeBoolean(v.affordable()); b.writeUtf(v.availability(),256);
            }
            b.writeUtf(p.message,256);
        }
    };
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
