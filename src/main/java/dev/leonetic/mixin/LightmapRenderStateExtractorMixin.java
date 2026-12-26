package dev.leonetic.mixin;

import dev.leonetic.Homovore2Client;
import dev.leonetic.feature.module.impl.FullbrightModule;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LightmapRenderStateExtractor.class)
public class LightmapRenderStateExtractorMixin {
   @Inject(method = "extract", at = @At("TAIL"))
   private void homovore$fullbright(LightmapRenderState state, float partialTick, CallbackInfo ci) {
      if (Homovore2Client.modules() != null) {
         FullbrightModule fullbright = Homovore2Client.modules().get(FullbrightModule.class);
         if (fullbright != null && fullbright.isEnabled()) {
            switch ((FullbrightModule.Mode)fullbright.mode.getValue()) {
               case GAMMA:
                  state.ambientColor = LightmapRenderStateExtractor.WHITE;
                  state.darknessEffectScale = 0.0F;
                  state.bossOverlayWorldDarkening = 0.0F;
                  break;
               case NIGHT_VISION:
                  state.nightVisionEffectIntensity = 1.0F;
                  state.darknessEffectScale = 0.0F;
            }
         }
      }
   }
}
