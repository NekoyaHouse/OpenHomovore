package dev.leonetic.render;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.leonetic.Homovore2;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostChainConfig;
import net.minecraft.client.renderer.Projection;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.UniformValue;
import net.minecraft.client.renderer.PostChainConfig.InternalTarget;
import net.minecraft.client.renderer.PostChainConfig.Pass;
import net.minecraft.client.renderer.PostChainConfig.TargetInput;
import net.minecraft.client.renderer.UniformValue.FloatUniform;
import net.minecraft.client.renderer.UniformValue.IntUniform;
import net.minecraft.client.renderer.UniformValue.Vec4Uniform;
import net.minecraft.resources.Identifier;
import org.joml.Vector4f;

public final class ChamsChain {
   private static final Identifier SCREENQUAD = Identifier.fromNamespaceAndPath("minecraft", "core/screenquad");
   private static final Identifier BLIT = Identifier.fromNamespaceAndPath("minecraft", "post/blit");
   private static final Identifier DISTANCE_SHADER = Homovore2.id("post/chams_distance");
   private static final Identifier DISTANCE_TARGET = Homovore2.id("chams_distance");
   private static final Identifier COMPOSITE_TARGET = Homovore2.id("chams_composite");
   private static final Identifier CHAIN_NAME = Homovore2.id("chams");
   private static Projection projection;
   private static ProjectionMatrixBuffer projectionMatrixBuffer;
   private static PostChain cached;
   private static ChamsChain.Style cachedStyle;
   private static Set<Identifier> lastTargets = Set.of();
   private static ChamsChain.Style failedStyle;
   private static boolean reportedFailure;

   private ChamsChain() {
   }

   public static PostChain get(Set<Identifier> externalTargets, ChamsChain.Style style) {
      Set<Identifier> targets = Set.copyOf(externalTargets);
      if (cached != null && style.equals(cachedStyle) && targets.equals(lastTargets)) {
         return cached;
      } else if (style.equals(failedStyle) && targets.equals(lastTargets)) {
         return cached;
      } else {
         PostChain rebuilt = build(externalTargets, style);
         if (rebuilt == null) {
            failedStyle = style;
            lastTargets = targets;
            return cached;
         } else {
            PostChain previous = cached;
            cached = rebuilt;
            cachedStyle = style;
            lastTargets = targets;
            failedStyle = null;
            reportedFailure = false;
            retire(previous, null);
            return cached;
         }
      }
   }

   public static void cleanup() {
      if (cached != null || projectionMatrixBuffer != null) {
         PostChain chain = cached;
         ProjectionMatrixBuffer buffer = projectionMatrixBuffer;
         cached = null;
         cachedStyle = null;
         lastTargets = Set.of();
         projection = null;
         projectionMatrixBuffer = null;
         failedStyle = null;
         reportedFailure = false;
         retire(chain, buffer);
      }
   }

   private static PostChain build(Set<Identifier> externalTargets, ChamsChain.Style style) {
      try {
         if (projection == null) {
            projection = new Projection();
            projection.setupOrtho(0.1F, 1000.0F, 1.0F, 1.0F, false);
         }

         if (projectionMatrixBuffer == null) {
            projectionMatrixBuffer = new ProjectionMatrixBuffer("homovore_chams");
         }

         Identifier outline = LevelTargetBundle.ENTITY_OUTLINE_TARGET_ID;
         int reach = style.reach();
         Pass distance = new Pass(
            SCREENQUAD, DISTANCE_SHADER, List.of(new TargetInput("In", outline, false, false)), DISTANCE_TARGET, Map.of("ChamsShape", List.of(integer(reach)))
         );
         Pass composite = new Pass(
            SCREENQUAD,
            style.fill().shader,
            List.of(new TargetInput("In", DISTANCE_TARGET, false, false), new TargetInput("Orig", outline, false, false)),
            COMPOSITE_TARGET,
            Map.of(
               "ChamsStyle",
               List.of(
                  integer(reach),
                  number(style.outlineWidth()),
                  number(style.outlineAlpha()),
                  number(style.glowRadius()),
                  number(style.glowIntensity()),
                  number(style.fillAlpha()),
                  number(style.fillSpeed())
               )
            )
         );
         Pass blit = new Pass(
            SCREENQUAD,
            BLIT,
            List.of(new TargetInput("In", COMPOSITE_TARGET, false, false)),
            outline,
            Map.of("BlitConfig", List.of(new Vec4Uniform(new Vector4f(1.0F))))
         );
         PostChainConfig config = new PostChainConfig(
            Map.of(DISTANCE_TARGET, internalTarget(), COMPOSITE_TARGET, internalTarget()), List.of(distance, composite, blit)
         );
         return PostChain.load(config, Minecraft.getInstance().getTextureManager(), externalTargets, CHAIN_NAME, projection, projectionMatrixBuffer);
      } catch (Exception e) {
         if (!reportedFailure) {
            reportedFailure = true;
            Homovore2.LOGGER.error("Failed to build the chams post chain", e);
         }

         return null;
      }
   }

   private static InternalTarget internalTarget() {
      return new InternalTarget(Optional.empty(), Optional.empty(), false, 0);
   }

   private static UniformValue integer(int value) {
      return new IntUniform(value);
   }

   private static UniformValue number(float value) {
      return new FloatUniform(value);
   }

   private static void retire(PostChain chain, ProjectionMatrixBuffer buffer) {
      if (chain != null || buffer != null) {
         RenderSystem.queueFencedTask(() -> {
            try {
               if (chain != null) {
                  chain.close();
               }
            } finally {
               if (buffer != null) {
                  buffer.close();
               }
            }
         });
      }
   }

   public enum Fill {
      SOLID("post/chams_composite"),
      PHANTOM("post/chams_composite_phantom"),
      TURBULENCE("post/chams_composite_turbulence"),
      TRANS("post/chams_composite_trans");

      private final Identifier shader;

      Fill(String path) {
         this.shader = Homovore2.id(path);
      }
   }

   public record Style(int outlineWidth, float outlineAlpha, int glowRadius, float glowIntensity, float fillAlpha, ChamsChain.Fill fill, float fillSpeed) {
      public int reach() {
         return Math.max(this.outlineWidth, this.glowRadius);
      }

      public boolean isVisible() {
         return this.fillAlpha > 0.0F || this.outlineWidth > 0 && this.outlineAlpha > 0.0F || this.glowRadius > 0 && this.glowIntensity > 0.0F;
      }
   }
}
