package dev.leonetic.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font.DisplayMode;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector.CustomGeometryRenderer;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState.LeashState;
import net.minecraft.client.renderer.entity.state.EntityRenderState.ShadowPiece;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer.CrumblingOverlay;
import net.minecraft.client.renderer.gizmos.DrawableGizmoPrimitives.Group;
import net.minecraft.client.renderer.item.ItemStackRenderState.FoilType;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoProperties;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;

public final class Wireframe {
   private static final Minecraft mc = Minecraft.getInstance();
   private static final int NO_TINT = -1;

   private Wireframe() {
   }

   public static Wireframe.Capture capture(Entity entity, float partialTick) {
      try {
         EntityRenderState state = mc.getEntityRenderDispatcher().extractEntity(entity, partialTick);
         CameraRenderState camera = new CameraRenderState();
         camera.pos = Vec3.ZERO;
         camera.blockPos = BlockPos.ZERO;
         camera.orientation = new Quaternionf();
         camera.initialized = true;
         Wireframe.Collector collector = new Wireframe.Collector();
         mc.getEntityRenderDispatcher().submit(state, camera, 0.0, 0.0, 0.0, new PoseStack(), collector);
         return new Wireframe.Capture(collector.consumer.quads, collector.held);
      } catch (Throwable throwable) {
         return Wireframe.Capture.EMPTY;
      }
   }

   public static void draw(List<Vec3[]> quads, Vec3 pos, GizmoStyle style, boolean throughWalls) {
      for (Vec3[] quad : quads) {
         GizmoProperties gizmo = Gizmos.rect(quad[0].add(pos), quad[1].add(pos), quad[2].add(pos), quad[3].add(pos), style);
         if (throughWalls) {
            gizmo.setAlwaysOnTop();
         }
      }
   }

   private static final class Bounds {
      private static final float WAFER = 0.08F;
      private static final float EPSILON = 1.0E-4F;
      private final float[] min = new float[]{Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};
      private final float[] max = new float[]{-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
      private final int flatAxis;

      static Wireframe.Bounds of(List<BakedQuad> quads) {
         return new Wireframe.Bounds(quads);
      }

      private Bounds(List<BakedQuad> quads) {
         for (BakedQuad quad : quads) {
            for (int index = 0; index < 4; index++) {
               Vector3fc corner = quad.position(index);

               for (int axis = 0; axis < 3; axis++) {
                  float value = axis(corner, axis);
                  this.min[axis] = Math.min(this.min[axis], value);
                  this.max[axis] = Math.max(this.max[axis], value);
               }
            }
         }

         int thinnest = 0;

         for (int axis = 1; axis < 3; axis++) {
            if (this.max[axis] - this.min[axis] < this.max[thinnest] - this.min[thinnest]) {
               thinnest = axis;
            }
         }

         this.flatAxis = this.max[thinnest] - this.min[thinnest] <= 0.08F ? thinnest : -1;
      }

      boolean isSpritePlane(BakedQuad quad) {
         if (this.flatAxis < 0) {
            return false;
         }

         for (int axis = 0; axis < 3; axis++) {
            if (axis != this.flatAxis) {
               float low = Float.MAX_VALUE;
               float high = -Float.MAX_VALUE;

               for (int index = 0; index < 4; index++) {
                  float value = axis(quad.position(index), axis);
                  low = Math.min(low, value);
                  high = Math.max(high, value);
               }

               if (low - this.min[axis] > 1.0E-4F || this.max[axis] - high > 1.0E-4F) {
                  return false;
               }
            }
         }

         return true;
      }

      private static float axis(Vector3fc corner, int axis) {
         return axis == 0 ? corner.x() : (axis == 1 ? corner.y() : corner.z());
      }
   }

   public record Capture(List<Vec3[]> body, List<Vec3[]> held) {
      public static final Wireframe.Capture EMPTY = new Wireframe.Capture(List.of(), List.of());

      public boolean isEmpty() {
         return this.body.isEmpty() && this.held.isEmpty();
      }
   }

   private static final class Collector implements SubmitNodeCollector {
      private final Wireframe.Consumer consumer = new Wireframe.Consumer();
      private final List<Vec3[]> held = new ArrayList<>();

      public OrderedSubmitNodeCollector order(int order) {
         return this;
      }

      public <S> void submitModel(
         Model<? super S> model,
         S modelState,
         PoseStack poseStack,
         RenderType renderType,
         int packedLight,
         int overlay,
         int blockPosition,
         TextureAtlasSprite sprite,
         int flags,
         CrumblingOverlay crumbling
      ) {
         if (model instanceof HumanoidModel<?> humanoid) {
            this.renderInnerLayer(humanoid, poseStack, packedLight, overlay);
         } else {
            model.renderToBuffer(poseStack, this.consumer, packedLight, overlay, -1);
         }
      }

      private void renderInnerLayer(HumanoidModel<?> model, PoseStack poseStack, int light, int overlay) {
         boolean hat = model.hat.visible;
         model.hat.visible = false;
         boolean jacket = false;
         boolean leftSleeve = false;
         boolean rightSleeve = false;
         boolean leftPants = false;
         boolean rightPants = false;
         if (model instanceof PlayerModel player) {
            jacket = player.jacket.visible;
            leftSleeve = player.leftSleeve.visible;
            rightSleeve = player.rightSleeve.visible;
            leftPants = player.leftPants.visible;
            rightPants = player.rightPants.visible;
            player.jacket.visible = false;
            player.leftSleeve.visible = false;
            player.rightSleeve.visible = false;
            player.leftPants.visible = false;
            player.rightPants.visible = false;
         }

         try {
            model.renderToBuffer(poseStack, this.consumer, light, overlay, -1);
         } finally {
            model.hat.visible = hat;
            if (model instanceof PlayerModel player) {
               player.jacket.visible = jacket;
               player.leftSleeve.visible = leftSleeve;
               player.rightSleeve.visible = rightSleeve;
               player.leftPants.visible = leftPants;
               player.rightPants.visible = rightPants;
            }
         }
      }

      public void submitShadow(PoseStack poseStack, float strength, List<ShadowPiece> pieces) {
      }

      public void submitNameTag(PoseStack poseStack, Vec3 pos, int backgroundColor, Component text, boolean behindWalls, int color, CameraRenderState camera) {
      }

      public void submitText(
         PoseStack poseStack,
         float x,
         float y,
         FormattedCharSequence text,
         boolean shadow,
         DisplayMode mode,
         int backgroundColor,
         int color,
         int light,
         int outline
      ) {
      }

      public void submitFlame(PoseStack poseStack, EntityRenderState state, Quaternionf orientation) {
      }

      public void submitLeash(PoseStack poseStack, LeashState leash) {
      }

      public void submitMovingBlock(PoseStack poseStack, MovingBlockRenderState state, int light) {
      }

      public void submitBlockModel(PoseStack poseStack, RenderType renderType, List<BlockStateModelPart> parts, int[] tints, int light, int overlay, int flags) {
      }

      public void submitBreakingBlockModel(PoseStack poseStack, List<BlockStateModelPart> parts, int light) {
      }

      public void submitShapeOutline(PoseStack poseStack, VoxelShape shape, RenderType renderType, int color, float lineWidth, boolean alwaysOnTop) {
      }

      public void submitItem(
         PoseStack poseStack, ItemDisplayContext context, int light, int overlay, int color, int[] tints, List<BakedQuad> quads, FoilType foil
      ) {
         if (!quads.isEmpty()) {
            Matrix4f pose = poseStack.last().pose();
            Vector3f corner = new Vector3f();
            Wireframe.Bounds bounds = Wireframe.Bounds.of(quads);

            for (BakedQuad quad : quads) {
               if (!bounds.isSpritePlane(quad)) {
                  Vec3[] face = new Vec3[4];

                  for (int index = 0; index < 4; index++) {
                     pose.transformPosition(corner.set(quad.position(index)));
                     face[index] = new Vec3(corner.x, corner.y, corner.z);
                  }

                  this.held.add(face);
               }
            }
         }
      }

      public void submitCustomGeometry(PoseStack poseStack, RenderType renderType, CustomGeometryRenderer renderer) {
      }

      public void submitQuadParticleGroup(QuadParticleRenderState particles) {
      }

      public void submitGizmoPrimitives(Group group, CameraRenderState camera, boolean alwaysOnTop) {
      }
   }

   private static final class Consumer implements VertexConsumer {
      private final List<Vec3[]> quads = new ArrayList<>();
      private final Vec3[] pending = new Vec3[4];
      private int count;

      public VertexConsumer addVertex(float x, float y, float z) {
         this.pending[this.count++] = new Vec3(x, y, z);
         if (this.count == 4) {
            this.quads.add(new Vec3[]{this.pending[0], this.pending[1], this.pending[2], this.pending[3]});
            this.count = 0;
         }

         return this;
      }

      public VertexConsumer setColor(int r, int g, int b, int a) {
         return this;
      }

      public VertexConsumer setColor(int color) {
         return this;
      }

      public VertexConsumer setUv(float u, float v) {
         return this;
      }

      public VertexConsumer setUv1(int u, int v) {
         return this;
      }

      public VertexConsumer setUv2(int u, int v) {
         return this;
      }

      public VertexConsumer setNormal(float x, float y, float z) {
         return this;
      }

      public VertexConsumer setLineWidth(float width) {
         return this;
      }
   }
}
