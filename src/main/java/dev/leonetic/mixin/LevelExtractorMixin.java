package dev.leonetic.mixin;

import dev.leonetic.event.impl.render.RenderFeatureEvent;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.WorldBorderRenderer;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.client.renderer.state.level.WorldBorderRenderState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelExtractor.class)
public class LevelExtractorMixin {
   @Inject(method = "extractBlockDestroyAnimation", at = @At("HEAD"), cancellable = true)
   private void homovore$blockBreakOverlay(CallbackInfo ci) {
      if (RenderFeatureEvent.isSuppressed(RenderFeatureEvent.Feature.BLOCK_BREAK_OVERLAY)) {
         ci.cancel();
      }
   }

   @Redirect(
      method = "extract",
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/renderer/WeatherEffectRenderer;extractRenderState(Lnet/minecraft/client/multiplayer/ClientLevel;FLnet/minecraft/world/phys/Vec3;Lnet/minecraft/client/renderer/state/level/WeatherRenderState;)V"
      )
   )
   private void homovore$weather(WeatherEffectRenderer renderer, ClientLevel level, float partialTick, Vec3 cameraPos, WeatherRenderState state) {
      if (RenderFeatureEvent.isSuppressed(RenderFeatureEvent.Feature.WEATHER)) {
         state.intensity = 0.0F;
      } else {
         renderer.extractRenderState(level, partialTick, cameraPos, state);
      }
   }

   @Redirect(
      method = "extract",
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/renderer/WorldBorderRenderer;extract(Lnet/minecraft/world/level/border/WorldBorder;FLnet/minecraft/world/phys/Vec3;DLnet/minecraft/client/renderer/state/level/WorldBorderRenderState;)V"
      )
   )
   private void homovore$worldBorder(
      WorldBorderRenderer renderer, WorldBorder border, float partialTick, Vec3 cameraPos, double renderDistance, WorldBorderRenderState state
   ) {
      if (RenderFeatureEvent.isSuppressed(RenderFeatureEvent.Feature.WORLD_BORDER)) {
         state.alpha = 0.0;
      } else {
         renderer.extract(border, partialTick, cameraPos, renderDistance, state);
      }
   }
}
