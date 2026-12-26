package dev.leonetic.mixin;

import dev.leonetic.event.impl.render.RenderFeatureEvent;
import net.minecraft.client.renderer.fog.environment.MobEffectFogEnvironment;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MobEffectFogEnvironment.class)
public abstract class MobEffectFogEnvironmentMixin {
   @Shadow
   public abstract Holder<MobEffect> getMobEffect();

   @Inject(method = "isApplicable", at = @At("HEAD"), cancellable = true)
   private void homovore$effectFog(CallbackInfoReturnable<Boolean> cir) {
      RenderFeatureEvent.Feature feature = null;
      if (this.getMobEffect() == MobEffects.BLINDNESS) {
         feature = RenderFeatureEvent.Feature.BLINDNESS;
      } else if (this.getMobEffect() == MobEffects.DARKNESS) {
         feature = RenderFeatureEvent.Feature.DARKNESS;
      }

      if (feature != null && RenderFeatureEvent.isSuppressed(feature)) {
         cir.setReturnValue(false);
      }
   }
}
