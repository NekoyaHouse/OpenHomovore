package dev.leonetic.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.leonetic.render.SeeThrough;
import java.util.List;
import java.util.function.UnaryOperator;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer.CrumblingOverlay;
import net.minecraft.client.renderer.item.ItemStackRenderState.FoilType;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.BakedQuad.MaterialInfo;
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SubmitNodeStorage.class)
public abstract class SubmitNodeStorageMixin {
   @Shadow
   public abstract SubmitNodeCollection order(int var1);

   @Inject(method = "submitModel", at = @At("RETURN"))
   private <S> void homovore$seeThroughModel(
      Model<? super S> model,
      S modelState,
      PoseStack poseStack,
      RenderType renderType,
      int packedLight,
      int overlay,
      int blockPosition,
      TextureAtlasSprite sprite,
      int flags,
      CrumblingOverlay crumbling,
      CallbackInfo ci
   ) {
      if (SeeThrough.active && !SeeThrough.cloning && !SeeThrough.isGlint(renderType)) {
         int sub = SeeThrough.subOrder++;
         SeeThrough.cloning = true;

         try {
            this.order(100000 + sub)
               .submitModel(model, modelState, poseStack, SeeThrough.seed(renderType), packedLight, overlay, blockPosition, sprite, flags, crumbling);
            this.order(200000 + sub)
               .submitModel(model, modelState, poseStack, SeeThrough.color(renderType), packedLight, overlay, blockPosition, sprite, flags, crumbling);
         } finally {
            SeeThrough.cloning = false;
         }
      }
   }

   @Inject(method = "submitItem", at = @At("RETURN"))
   private void homovore$seeThroughItem(
      PoseStack poseStack,
      ItemDisplayContext context,
      int packedLight,
      int overlay,
      int data,
      int[] tints,
      List<BakedQuad> quads,
      FoilType foil,
      CallbackInfo ci
   ) {
      if (SeeThrough.active && !SeeThrough.cloning) {
         int sub = SeeThrough.subOrder++;
         SeeThrough.cloning = true;

         try {
            this.order(100000 + sub).submitItem(poseStack, context, packedLight, overlay, data, tints, homovore$wrap(quads, SeeThrough::seed), FoilType.NONE);
            this.order(200000 + sub).submitItem(poseStack, context, packedLight, overlay, data, tints, homovore$wrap(quads, SeeThrough::color), FoilType.NONE);
         } finally {
            SeeThrough.cloning = false;
         }
      }
   }

   private static List<BakedQuad> homovore$wrap(List<BakedQuad> quads, UnaryOperator<RenderType> wrapper) {
      return quads.stream()
         .map(
            quad -> {
               MaterialInfo material = quad.materialInfo();
               return new BakedQuad(
                  quad.position0(),
                  quad.position1(),
                  quad.position2(),
                  quad.position3(),
                  quad.packedUV0(),
                  quad.packedUV1(),
                  quad.packedUV2(),
                  quad.packedUV3(),
                  quad.direction(),
                  new MaterialInfo(
                     material.sprite(),
                     material.layer(),
                     wrapper.apply(material.itemRenderType()),
                     material.tintIndex(),
                     material.shade(),
                     material.lightEmission()
                  )
               );
            }
         )
         .toList();
   }
}
