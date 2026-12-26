package dev.leonetic.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.leonetic.feature.module.impl.ViewModelModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemInHandRenderer.class)
public class ItemInHandRendererMixin {
   @Shadow
   private float mainHandHeight;
   @Shadow
   private float oMainHandHeight;
   @Shadow
   private float offHandHeight;
   @Shadow
   private float oOffHandHeight;
   @Unique
   private boolean homovore$pushedPose;
   @Unique
   private float homovore$savedXBob;
   @Unique
   private float homovore$savedXBobO;
   @Unique
   private float homovore$savedYBob;
   @Unique
   private float homovore$savedYBobO;
   @Unique
   private boolean homovore$swayFrozen;

   @Inject(method = "submitHandsWithItems", at = @At("HEAD"))
   private void homovore$freezeSway(
      float partialTick, PoseStack poseStack, SubmitNodeCollector collector, LocalPlayer renderedPlayer, int light, CallbackInfo ci
   ) {
      this.homovore$swayFrozen = false;
      if (ViewModelModule.isActive(module -> module.noSway.getValue())) {
         LocalPlayer player = Minecraft.getInstance().player;
         if (player != null) {
            this.homovore$savedXBob = player.xBob;
            this.homovore$savedXBobO = player.xBobO;
            this.homovore$savedYBob = player.yBob;
            this.homovore$savedYBobO = player.yBobO;
            this.homovore$swayFrozen = true;
            float xRot = player.getXRot();
            float yRot = player.getYRot();
            player.xBob = xRot;
            player.xBobO = xRot;
            player.yBob = yRot;
            player.yBobO = yRot;
         }
      }
   }

   @Inject(method = "submitHandsWithItems", at = @At("RETURN"))
   private void homovore$restoreSway(
      float partialTick, PoseStack poseStack, SubmitNodeCollector collector, LocalPlayer renderedPlayer, int light, CallbackInfo ci
   ) {
      if (this.homovore$swayFrozen) {
         this.homovore$swayFrozen = false;
         LocalPlayer player = Minecraft.getInstance().player;
         if (player != null) {
            player.xBob = this.homovore$savedXBob;
            player.xBobO = this.homovore$savedXBobO;
            player.yBob = this.homovore$savedYBob;
            player.yBobO = this.homovore$savedYBobO;
         }
      }
   }

   @Inject(method = "shouldInstantlyReplaceVisibleItem", at = @At("HEAD"), cancellable = true)
   private void homovore$instantSwap(ItemStack visibleStack, ItemStack currentStack, CallbackInfoReturnable<Boolean> cir) {
      if (ViewModelModule.isActive(module -> module.noSwapAnimation.getValue())) {
         cir.setReturnValue(true);
      }
   }

   @Inject(method = "tick", at = @At("TAIL"))
   private void homovore$pinHandHeights(CallbackInfo ci) {
      if (ViewModelModule.isActive(module -> module.oldAnimation.getValue())) {
         this.mainHandHeight = 1.0F;
         this.oMainHandHeight = 1.0F;
         this.offHandHeight = 1.0F;
         this.oOffHandHeight = 1.0F;
      }
   }

   @Inject(method = "submitArmWithItem", at = @At("HEAD"))
   private void homovore$applyTransform(
      AbstractClientPlayer player,
      float partialTick,
      float interpolatedPitch,
      InteractionHand hand,
      float swingProgress,
      ItemStack stack,
      float equipProgress,
      PoseStack poseStack,
      SubmitNodeCollector collector,
      int light,
      CallbackInfo ci
   ) {
      this.homovore$pushedPose = false;
      ViewModelModule module = ViewModelModule.active();
      if (module != null) {
         HumanoidArm arm = hand == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
         float sign = arm == HumanoidArm.RIGHT ? 1.0F : -1.0F;
         this.homovore$pushedPose = true;
         poseStack.pushPose();
         poseStack.translate(module.posX.getValue() * sign, module.posY.getValue(), module.posZ.getValue());
         float scale = module.scale.getValue().floatValue();
         poseStack.translate(0.56 * sign, -0.52, -0.72);
         poseStack.scale(scale, scale, scale);
         poseStack.translate(-0.56 * sign, 0.52, 0.72);
      }
   }

   @Inject(method = "submitArmWithItem", at = @At("RETURN"))
   private void homovore$popTransform(
      AbstractClientPlayer player,
      float partialTick,
      float interpolatedPitch,
      InteractionHand hand,
      float swingProgress,
      ItemStack stack,
      float equipProgress,
      PoseStack poseStack,
      SubmitNodeCollector collector,
      int light,
      CallbackInfo ci
   ) {
      if (this.homovore$pushedPose) {
         this.homovore$pushedPose = false;
         poseStack.popPose();
      }
   }
}
