package dev.leonetic.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.leonetic.Homovore2Client;
import dev.leonetic.event.impl.render.RenderFeatureEvent;
import dev.leonetic.feature.module.impl.BounceModule;
import dev.leonetic.feature.module.impl.ChamsModule;
import dev.leonetic.feature.module.impl.VelocityModule;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public class EntityMixin {
   @Inject(method = "getPose", at = @At("HEAD"), cancellable = true)
   private void homovore$bounceStandingPose(CallbackInfoReturnable<Pose> cir) {
      if (this.homovore$isBouncing()) {
         cir.setReturnValue(Pose.STANDING);
      }
   }

   @Inject(method = "isSprinting", at = @At("HEAD"), cancellable = true)
   private void homovore$bounceSprinting(CallbackInfoReturnable<Boolean> cir) {
      if (this.homovore$isBouncing()) {
         cir.setReturnValue(true);
      }
   }

   @Inject(method = "push(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true)
   private void homovore$bouncePush(Entity entity, CallbackInfo ci) {
      if (this.homovore$isBouncing() && entity != (Object)this) {
         ci.cancel();
      }
   }

   @WrapOperation(method = "push(Lnet/minecraft/world/entity/Entity;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;push(DDD)V"))
   private void homovore$velocityEntityPush(Entity pushed, double x, double y, double z, Operation<Void> original) {
      if (pushed == Minecraft.getInstance().player) {
         VelocityModule velocity = Homovore2Client.modules().get(VelocityModule.class);
         if (velocity != null && velocity.shouldCancelEntityPush()) {
            return;
         }
      }

      original.call(new Object[]{pushed, x, y, z});
   }

   private boolean homovore$isBouncing() {
      return (Object)this == Minecraft.getInstance().player && BounceModule.flying() != null;
   }

   @Inject(method = "isInvisibleTo", at = @At("HEAD"), cancellable = true)
   private void homovore$invisibility(CallbackInfoReturnable<Boolean> cir) {
      if (RenderFeatureEvent.isSuppressed(RenderFeatureEvent.Feature.INVISIBILITY)) {
         cir.setReturnValue(false);
      }
   }

   @Inject(method = "isCurrentlyGlowing", at = @At("HEAD"), cancellable = true)
   private void homovore$glowing(CallbackInfoReturnable<Boolean> cir) {
      ChamsModule chams = ChamsModule.active();
      if (chams != null && chams.shades((Entity)(Object)this)) {
         cir.setReturnValue(true);
      } else {
         if (RenderFeatureEvent.isSuppressed(RenderFeatureEvent.Feature.GLOWING)) {
            cir.setReturnValue(false);
         }
      }
   }

   @Inject(method = "getTeamColor", at = @At("HEAD"), cancellable = true)
   private void homovore$teamColor(CallbackInfoReturnable<Integer> cir) {
      ChamsModule chams = ChamsModule.active();
      if (chams != null && chams.shades((Entity)(Object)this)) {
         cir.setReturnValue(chams.colorOf((Entity)(Object)this));
      }
   }
}
