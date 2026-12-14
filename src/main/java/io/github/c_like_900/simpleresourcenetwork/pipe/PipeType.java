package io.github.c_like_900.simpleresourcenetwork.pipe;

import java.util.ArrayList;
import java.util.List;

/** Eight physical logistic pipe variants: seven single-resource pipes plus the all-channel Universal Pipe. */
public enum PipeType {
    ITEM("item_pipe", "Предметная труба", PipeChannel.ITEM.bit(), PipeChannel.ITEM.color()),
    FLUID("fluid_pipe", "Жидкостная труба", PipeChannel.FLUID.bit(), PipeChannel.FLUID.color()),
    ENERGY("energy_pipe", "Энергетическая труба", PipeChannel.ENERGY.bit(), PipeChannel.ENERGY.color()),
    GAS("gas_pipe", "Газовая труба", PipeChannel.GAS.bit(), PipeChannel.GAS.color()),
    EXPERIENCE("xp_pipe", "Труба опыта", PipeChannel.EXPERIENCE.bit(), PipeChannel.EXPERIENCE.color()),
    SOURCE("source_pipe", "Труба истока", PipeChannel.SOURCE.bit(), PipeChannel.SOURCE.color()),
    SOUL("soul_pipe", "Труба душ", PipeChannel.SOUL.bit(), PipeChannel.SOUL.color()),
    UNIVERSAL("universal_pipe", "Универсальная труба", PipeChannel.ALL_MASK, 0xFFF2C84B);

    private final String blockId;
    private final String displayName;
    private final int channelMask;
    private final int accentColor;
    private final List<PipeChannel> channels;

    PipeType(String blockId, String displayName, int channelMask, int accentColor) {
        this.blockId = blockId;
        this.displayName = displayName;
        this.channelMask = channelMask;
        this.accentColor = accentColor;
        List<PipeChannel> list = new ArrayList<>();
        for (PipeChannel channel : PipeChannel.values()) {
            if ((channelMask & channel.bit()) != 0) {
                list.add(channel);
            }
        }
        this.channels = List.copyOf(list);
    }

    public String blockId() {
        return blockId;
    }

    public String displayName() {
        return displayName;
    }

    public int channelMask() {
        return channelMask;
    }

    public int accentColor() {
        return accentColor;
    }

    public List<PipeChannel> channels() {
        return channels;
    }

    public boolean isUniversal() {
        return this == UNIVERSAL;
    }

    public boolean supports(PipeChannel channel) {
        return channel != null && (channelMask & channel.bit()) != 0;
    }

    /** Two adjacent pipes connect visually and logically iff they share at least one resource channel. */
    public boolean connectsTo(PipeType other) {
        return other != null && (channelMask & other.channelMask) != 0;
    }

    public PipeChannel primaryChannel() {
        return channels.getFirst();
    }

    public static PipeType byOrdinal(int ordinal) {
        PipeType[] all = values();
        return ordinal >= 0 && ordinal < all.length ? all[ordinal] : ITEM;
    }
}
