package io.github.c_like_900.simpleresourcenetwork.init;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.block.CableBlock;
import io.github.c_like_900.simpleresourcenetwork.block.ControllerBlock;
import io.github.c_like_900.simpleresourcenetwork.block.GridBlock;
import io.github.c_like_900.simpleresourcenetwork.block.StorageBusBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Registry for all Simple Resource Network blocks.
 */
public class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(SimpleResourceNetwork.MODID);

    public static final DeferredBlock<ControllerBlock> CONTROLLER = BLOCKS.register(
            "controller",
            () -> new ControllerBlock(BlockBehaviour.Properties.of()
                    .strength(3.5f)
                    .sound(SoundType.NETHERITE_BLOCK))
    );

    public static final DeferredBlock<CableBlock> CABLE = BLOCKS.register(
            "cable",
            () -> new CableBlock(BlockBehaviour.Properties.of()
                    .strength(1.5f)
                    .sound(SoundType.COPPER)
                    .noOcclusion())
    );

    public static final DeferredBlock<StorageBusBlock> STORAGE_BUS = BLOCKS.register(
            "storage_bus",
            () -> new StorageBusBlock(BlockBehaviour.Properties.of()
                    .strength(2.0f)
                    .sound(SoundType.METAL)
                    .noOcclusion())
    );

    public static final DeferredBlock<GridBlock> GRID = BLOCKS.register(
            "grid",
            () -> new GridBlock(BlockBehaviour.Properties.of()
                    .strength(3.0f)
                    .sound(SoundType.METAL))
    );
}
