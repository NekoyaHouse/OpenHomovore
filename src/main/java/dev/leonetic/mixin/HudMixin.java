package dev.leonetic.mixin;

import dev.leonetic.Homovore2Client;
import dev.leonetic.event.impl.Render2DEvent;
import dev.leonetic.event.impl.render.RenderFeatureEvent;
import dev.leonetic.feature.module.ModuleManager;
import dev.leonetic.render.font.FontEngine;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
public abstract class HudMixin {
   @Shadow
   protected abstract void extractTextureOverlay(GuiGraphicsExtractor var1, Identifier var2, float var3);

   @Inject(method = "extractRenderState", at = @At("TAIL"))
   private void homovore$render2d(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
      ModuleManager modules = Homovore2Client.modules();
      if (modules != null) {
         float partialTick = deltaTracker.getGameTimeDeltaPartialTick(true);
         modules.onRender2D(graphics, partialTick);
         Homovore2Client.EVENT_BUS.post(new Render2DEvent(graphics, partialTick));
         FontEngine.flush();
      }
   }

   @Inject(method = "extractPortalOverlay", at = @At("HEAD"), cancellable = true)
   private void homovore$portalOverlay(CallbackInfo ci) {
      homovore$cancelIfSuppressed(RenderFeatureEvent.Feature.PORTAL_OVERLAY, ci);
   }

   @Inject(method = "extractSpyglassOverlay", at = @At("HEAD"), cancellable = true)
   private void homovore$spyglassOverlay(CallbackInfo ci) {
      homovore$cancelIfSuppressed(RenderFeatureEvent.Feature.SPYGLASS_OVERLAY, ci);
   }

   @Inject(method = "extractConfusionOverlay", at = @At("HEAD"), cancellable = true)
   private void homovore$nausea(CallbackInfo ci) {
      homovore$cancelIfSuppressed(RenderFeatureEvent.Feature.NAUSEA, ci);
   }

   @Inject(method = "extractVignette", at = @At("HEAD"), cancellable = true)
   private void homovore$vignette(CallbackInfo ci) {
      homovore$cancelIfSuppressed(RenderFeatureEvent.Feature.VIGNETTE, ci);
   }

   @Inject(method = "extractEffects", at = @At("HEAD"), cancellable = true)
   private void homovore$potionIcons(CallbackInfo ci) {
      homovore$cancelIfSuppressed(RenderFeatureEvent.Feature.POTION_ICONS, ci);
   }

   @Inject(method = "extractCrosshair", at = @At("HEAD"), cancellable = true)
   private void homovore$crosshair(CallbackInfo ci) {
      homovore$cancelIfSuppressed(RenderFeatureEvent.Feature.CROSSHAIR, ci);
   }

   @Inject(method = "extractTitle", at = @At("HEAD"), cancellable = true)
   private void homovore$title(CallbackInfo ci) {
      homovore$cancelIfSuppressed(RenderFeatureEvent.Feature.TITLE, ci);
   }

   @Inject(method = "extractSelectedItemName", at = @At("HEAD"), cancellable = true)
   private void homovore$heldItemName(CallbackInfo ci) {
      homovore$cancelIfSuppressed(RenderFeatureEvent.Feature.HELD_ITEM_NAME, ci);
   }

   @Inject(method = {"extractScoreboardSidebar", "displayScoreboardSidebar"}, at = @At("HEAD"), cancellable = true)
   private void homovore$scoreboard(CallbackInfo ci) {
      homovore$cancelIfSuppressed(RenderFeatureEvent.Feature.SCOREBOARD, ci);
   }

   @Redirect(
      method = "extractCameraOverlays",
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/gui/Hud;extractTextureOverlay(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/resources/Identifier;F)V",
         ordinal = 0
      )
   )
   private void homovore$pumpkinOverlay(Hud hud, GuiGraphicsExtractor graphics, Identifier texture, float alpha) {
      if (!RenderFeatureEvent.isSuppressed(RenderFeatureEvent.Feature.PUMPKIN_OVERLAY)) {
         this.extractTextureOverlay(graphics, texture, alpha);
      }
   }

   @Redirect(
      method = "extractCameraOverlays",
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/gui/Hud;extractTextureOverlay(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/resources/Identifier;F)V",
         ordinal = 1
      )
   )
   private void homovore$powderedSnowOverlay(Hud hud, GuiGraphicsExtractor graphics, Identifier texture, float alpha) {
      if (!RenderFeatureEvent.isSuppressed(RenderFeatureEvent.Feature.POWDERED_SNOW_OVERLAY)) {
         this.extractTextureOverlay(graphics, texture, alpha);
      }
   }

   private static void homovore$cancelIfSuppressed(RenderFeatureEvent.Feature feature, CallbackInfo ci) {
      if (RenderFeatureEvent.isSuppressed(feature)) {
         ci.cancel();
      }
   }
}
