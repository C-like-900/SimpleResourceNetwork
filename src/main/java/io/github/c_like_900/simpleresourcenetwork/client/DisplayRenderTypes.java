package io.github.c_like_900.simpleresourcenetwork.client;

import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;

/** Opaque display surfaces must write depth, unlike translucent debug geometry. */
public final class DisplayRenderTypes {
    private static final RenderPipeline PIPELINE =
            RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
                    .withLocation(
                            Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "pipeline/display_surface"))
                    .withColorTargetState(ColorTargetState.DEFAULT)
                    .withDepthStencilState(DepthStencilState.DEFAULT)
                    .build();
    public static final RenderType SURFACE =
            RenderType.create("srn_display_surface", RenderSetup.builder(PIPELINE).createRenderSetup());

    private DisplayRenderTypes() {}

    public static void register(RegisterRenderPipelinesEvent event) {
        event.registerPipeline(PIPELINE);
    }
}
