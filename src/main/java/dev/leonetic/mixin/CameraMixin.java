package dev.leonetic.mixin;

import dev.leonetic.feature.module.impl.BetterCamModule;
import dev.leonetic.feature.module.impl.BounceModule;
import dev.leonetic.feature.module.impl.FreecamModule;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.At.Shift;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Camera.class)
public abstract class CameraMixin {
   @Shadow
   protected abstract void setPosition(Vec3 var1);

   @Shadow
   protected abstract void setRotation(float var1, float var2);

   @Inject(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;alignWithEntity(F)V", shift = Shift.AFTER))
   private void homovore$freecamPlacement(DeltaTracker deltaTracker, CallbackInfo ci) {
      FreecamModule freecam = FreecamModule.active();
      if (freecam != null) {
         float partialTick = deltaTracker.getGameTimeDeltaPartialTick(false);
         this.setPosition(freecam.getCameraPosition(partialTick));
         this.setRotation(freecam.getCameraYaw(partialTick), freecam.getCameraPitch(partialTick));
      } else {
         BounceModule bounce = BounceModule.freeLooking();
         if (bounce != null) {
            this.setRotation(bounce.getCameraYaw(), bounce.getCameraPitch());
         }
      }
   }

   @Inject(method = "isDetached", at = @At("HEAD"), cancellable = true)
   private void homovore$freecamDetached(CallbackInfoReturnable<Boolean> cir) {
      if (FreecamModule.active() != null) {
         cir.setReturnValue(true);
      }
   }

   @ModifyVariable(method = "getMaxZoom", at = @At("HEAD"), argsOnly = true)
   private float homovore$betterCamDistance(float cameraDist) {
      BetterCamModule betterCam = BetterCamModule.active();
      return betterCam == null ? cameraDist : betterCam.distance();
   }

   @Inject(method = "getMaxZoom", at = @At("HEAD"), cancellable = true)
   private void homovore$betterCamClip(float cameraDist, CallbackInfoReturnable<Float> cir) {
      BetterCamModule betterCam = BetterCamModule.active();
      if (betterCam != null && betterCam.clips()) {
         cir.setReturnValue(betterCam.distance());
      }
   }
}
