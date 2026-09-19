package io.github.c_like_900.simpleresourcenetwork.item;

import net.minecraft.world.item.Item;

/**
 * Blank pattern used in the Pattern Terminal to encode recipes.
 */
public class BlankPatternItem extends Item {
    public BlankPatternItem(Properties properties) {
        super(properties.stacksTo(64));
    }
}
