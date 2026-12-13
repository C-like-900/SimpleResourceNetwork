package io.github.c_like_900.simpleresourcenetwork.ponder;

import net.minecraft.world.item.ItemStack;

import java.util.function.Consumer;

/** A single animated 3D tutorial scene ("Размышление") for one or more related blocks/items. */
public final class PonderScene {
    private final String id;
    private final String title;
    private final String subtitle;
    private final ItemStack icon;
    private final int sizeX;
    private final int sizeZ;
    private final Consumer<PonderSceneBuilder> storyboard;
    private PonderTimeline compiled;

    public PonderScene(
            String id,
            String title,
            String subtitle,
            ItemStack icon,
            int sizeX,
            int sizeZ,
            Consumer<PonderSceneBuilder> storyboard) {
        this.id = id;
        this.title = title;
        this.subtitle = subtitle;
        this.icon = icon.copy();
        this.sizeX = sizeX;
        this.sizeZ = sizeZ;
        this.storyboard = storyboard;
    }

    public String id() {
        return id;
    }

    public String title() {
        return title;
    }

    public String subtitle() {
        return subtitle;
    }

    public ItemStack icon() {
        return icon;
    }

    public PonderTimeline timeline() {
        if (compiled == null) {
            PonderSceneBuilder builder = new PonderSceneBuilder(sizeX, sizeZ);
            storyboard.accept(builder);
            compiled = builder.build();
        }
        return compiled;
    }
}
