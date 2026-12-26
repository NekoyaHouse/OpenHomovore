package dev.leonetic.mixin;

import dev.leonetic.event.impl.render.RenderFeatureEvent;
import dev.leonetic.feature.module.impl.BounceModule;
import dev.leonetic.feature.module.impl.NoClimbModule;
import dev.leonetic.feature.module.impl.NoJumpDelayModule;
import dev.leonetic.feature.module.impl.ViewModelModule;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public class LivingEntityMixin {
   @Shadow
   private int noJumpDelay;

   @Shadow
   private int getCurrentSwingDuration() {
      throw new AssertionError();
   }

   @Inject(method = "spawnItemParticles", at = @At("HEAD"), cancellable = true)
   private void homovore$eatingParticles(ItemStack stack, int count, CallbackInfo ci) {
      if (stack.getComponents().has(DataComponents.FOOD) && RenderFeatureEvent.isSuppressed(RenderFeatureEvent.Feature.EATING_PARTICLES)) {
         ci.cancel();
      }
   }

   @Inject(method = "getCurrentSwingDuration", at = @At("RETURN"), cancellable = true)
   private void homovore$swingSpeed(CallbackInfoReturnable<Integer> cir) {
      ViewModelModule module = this.homovore$viewModel();
      if (module != null) {
         cir.setReturnValue(Math.max(1, (int)Math.round(((Integer)cir.getReturnValue()).intValue() / module.swingSpeed.getValue())));
      }
   }

   @Redirect(
      method = "swing(Lnet/minecraft/world/InteractionHand;Z)V",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getCurrentSwingDuration()I")
   )
   private int homovore$swingDelay(LivingEntity instance) {
      ViewModelModule module = this.homovore$viewModel();
      return module == null ? this.getCurrentSwingDuration() : module.swingDelay.getValue() * 2;
   }

   @Redirect(
      method = "handleRelativeFrictionAndCalculateMovement",
      at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/LivingEntity;horizontalCollision:Z", opcode = 180)
   )
   private boolean homovore$noScaffoldClimb(LivingEntity instance) {
      if (!instance.horizontalCollision) {
         return false;
      } else {
         return instance instanceof LocalPlayer && NoClimbModule.isActive() ? !instance.getInBlockState().is(Blocks.SCAFFOLDING) : true;
      }
   }

   @Redirect(method = "aiStep", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/LivingEntity;noJumpDelay:I", opcode = 180))
   private int homovore$noJumpDelay(LivingEntity instance) {
      return !(instance instanceof LocalPlayer) || !NoJumpDelayModule.isActive() && BounceModule.flying() == null ? this.noJumpDelay : 0;
   }

   @Inject(method = "isFallFlying", at = @At("HEAD"), cancellable = true)
   private void homovore$bounceGlide(CallbackInfoReturnable<Boolean> cir) {
      if ((Object)this instanceof LocalPlayer && BounceModule.isSpoofingGlideNow()) {
         cir.setReturnValue(true);
      }
   }

   private ViewModelModule homovore$viewModel() {
      return !((Object)this instanceof LocalPlayer) ? null : ViewModelModule.active();
   }
}
