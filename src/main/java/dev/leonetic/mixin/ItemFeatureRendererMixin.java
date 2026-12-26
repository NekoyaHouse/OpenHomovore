package dev.leonetic.mixin;

import dev.leonetic.event.impl.render.RenderFeatureEvent;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer.Submit;
import net.minecraft.client.renderer.item.ItemStackRenderState.FoilType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ItemFeatureRenderer.class)
public class ItemFeatureRendererMixin {
   @Redirect(
      method = "prepareFoilSubmit",
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/renderer/feature/ItemFeatureRenderer$Submit;foilType()Lnet/minecraft/client/renderer/item/ItemStackRenderState$FoilType;"
      )
   )
   private FoilType homovore$enchantmentGlint(Submit submit) {
      return RenderFeatureEvent.isSuppressed(RenderFeatureEvent.Feature.ENCHANTMENT_GLINT) ? FoilType.NONE : submit.foilType();
   }
}
