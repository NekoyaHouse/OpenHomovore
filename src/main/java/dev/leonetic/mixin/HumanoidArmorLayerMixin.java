package dev.leonetic.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.leonetic.event.impl.render.RenderFeatureEvent;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidArmorLayer.class)
public class HumanoidArmorLayerMixin {
   @Inject(
      method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/HumanoidRenderState;FF)V",
      at = @At("HEAD"),
      cancellable = true
   )
   private void homovore$armor(
      PoseStack poseStack, SubmitNodeCollector collector, int lightCoords, HumanoidRenderState state, float yRot, float xRot, CallbackInfo ci
   ) {
      if (state instanceof AvatarRenderState && RenderFeatureEvent.isSuppressed(RenderFeatureEvent.Feature.ARMOR)) {
         ci.cancel();
      }
   }
}
