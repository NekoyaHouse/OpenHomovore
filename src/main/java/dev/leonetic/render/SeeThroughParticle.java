package dev.leonetic.render;

import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import net.minecraft.client.particle.SingleQuadParticle.Layer;
import net.minecraft.client.renderer.RenderPipelines;

public final class SeeThroughParticle {
   private static final RenderPipeline PIPELINE = SeeThrough.copy(RenderPipelines.TRANSLUCENT_PARTICLE)
      .withLocation(RenderPipelines.TRANSLUCENT_PARTICLE.getLocation().withSuffix("_seethrough"))
      .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
      .build();
   public static final Layer TRANSLUCENT = new Layer(true, Layer.TRANSLUCENT.textureAtlasLocation(), PIPELINE);

   private SeeThroughParticle() {
   }
}
