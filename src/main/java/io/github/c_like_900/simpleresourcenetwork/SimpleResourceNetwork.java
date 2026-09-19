package io.github.c_like_900.simpleresourcenetwork;

import org.slf4j.Logger;
import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

@Mod(SimpleResourceNetwork.MODID)
public class SimpleResourceNetwork {
    public static final String MODID = "simple_resource_network";
    private static final Logger LOGGER = LogUtils.getLogger();

    public SimpleResourceNetwork(IEventBus modEventBus) {
        modEventBus.addListener(this::commonSetup);
        LOGGER.info("Simple Resource Network initialized!");
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        LOGGER.info("Simple Resource Network common setup complete!");
    }
}
