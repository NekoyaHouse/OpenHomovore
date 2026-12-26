package dev.leonetic.render;

import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderPipeline.Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderSetup.RenderSetupBuilder;
import net.minecraft.client.renderer.rendertype.RenderSetup.TextureBinding;

public final class SeeThrough {
   public static final int SEED_ORDER = 100000;
   public static final int COLOR_ORDER = 200000;
   public static boolean active;
   public static boolean cloning;
   public static int subOrder;
   private static final Map<RenderType, RenderType> SEEDS = new ConcurrentHashMap<>();
   private static final Map<RenderType, RenderType> COLORS = new ConcurrentHashMap<>();

   private SeeThrough() {
   }

   public static void begin() {
      active = true;
      subOrder = 0;
   }

   public static void end() {
      active = false;
   }

   public static boolean isGlint(RenderType type) {
      if (type == null) {
         return false;
      }

      String name = type.toString().toLowerCase(Locale.ROOT);
      return name.contains("glint") || name.contains("foil");
   }

   public static RenderType seed(RenderType original) {
      return original == null
         ? null
         : SEEDS.computeIfAbsent(original, type -> clone(type, "_seethrough_seed", CompareOp.LESS_THAN, true, false, Boolean.FALSE));
   }

   public static RenderType color(RenderType original) {
      return original == null
         ? null
         : COLORS.computeIfAbsent(original, type -> clone(type, "_seethrough_color", CompareOp.GREATER_THAN_OR_EQUAL, true, true, null));
   }

   private static RenderType clone(RenderType original, String suffix, CompareOp depthTest, boolean depthWrite, boolean colorWrite, Boolean cull) {
      try {
         RenderSetup setup = original.state;
         RenderSetupBuilder builder = RenderSetup.builder(clonePipeline(original.pipeline(), suffix, depthTest, depthWrite, colorWrite, cull));

         for (Entry<String, TextureBinding> entry : setup.textures.entrySet()) {
            TextureBinding binding = entry.getValue();
            if (binding.sampler() != null) {
               builder.withTexture(entry.getKey(), binding.location(), binding.sampler());
            } else {
               builder.withTexture(entry.getKey(), binding.location());
            }
         }

         if (setup.useLightmap) {
            builder.useLightmap();
         }

         if (setup.useOverlay) {
            builder.useOverlay();
         }

         if (setup.affectsCrumbling) {
            builder.affectsCrumbling();
         }

         if (setup.sortOnUpload) {
            builder.sortOnUpload();
         }

         builder.setLayeringTransform(setup.layeringTransform);
         builder.setOutputTarget(setup.outputTarget);
         builder.setTextureTransform(setup.textureTransform);
         builder.setOutline(setup.outlineProperty);
         return RenderType.create(original + suffix, builder.createRenderSetup());
      } catch (Throwable throwable) {
         return original;
      }
   }

   private static RenderPipeline clonePipeline(
      RenderPipeline original, String suffix, CompareOp depthTest, boolean depthWrite, boolean colorWrite, Boolean cull
   ) {
      DepthStencilState depth = original.getDepthStencilState();
      float biasScale = depth == null ? 0.0F : depth.depthBiasScaleFactor();
      float biasConstant = depth == null ? 0.0F : depth.depthBiasConstant();
      Builder builder = copy(original)
         .withLocation(original.getLocation().withSuffix(suffix))
         .withDepthStencilState(new DepthStencilState(depthTest, depthWrite, biasScale, biasConstant))
         .withCull(cull != null ? cull : original.isCull());
      ColorTargetState[] targets = original.getColorTargetStates();

      for (int index = 0; index < targets.length; index++) {
         ColorTargetState target = targets[index];
         if (target == null) {
            builder.withUnusedColorTargetState(index);
         } else {
            builder.withColorTargetState(index, new ColorTargetState(target.blendFunction(), target.format(), colorWrite ? target.writeMask() : 0));
         }
      }

      return builder.build();
   }

   static Builder copy(RenderPipeline original) {
      Snippet snippet = new Snippet(
         Optional.of(original.getVertexShader()),
         Optional.of(original.getFragmentShader()),
         Optional.of(original.getShaderDefines()),
         Optional.of(original.getBindGroupLayouts()),
         (ColorTargetState[])original.getColorTargetStates().clone(),
         original.getColorTargetStates().length,
         Optional.ofNullable(original.getDepthStencilState()),
         Optional.of(original.getPolygonMode()),
         Optional.of(original.isCull()),
         (VertexFormat[])original.getVertexFormatBindings().clone(),
         Optional.of(original.getPrimitiveTopology())
      );
      return RenderPipeline.builder(new Snippet[]{snippet}).withLocation(original.getLocation());
   }
}
