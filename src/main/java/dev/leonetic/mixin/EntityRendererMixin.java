package dev.leonetic.mixin;

import dev.leonetic.Homovore2Client;
import dev.leonetic.event.impl.render.RenderEntityEvent;
import dev.leonetic.event.impl.render.RenderFeatureEvent;
import dev.leonetic.render.EntityRenderStateAccess;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderer.class)
public class EntityRendererMixin {
   @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
   private void homovore$shouldRender(Entity entity, Frustum frustum, double camX, double camY, double camZ, CallbackInfoReturnable<Boolean> cir) {
      if (Homovore2Client.EVENT_BUS.post(new RenderEntityEvent(entity))) {
         cir.setReturnValue(false);
      }
   }

   @Inject(
      method = "createRenderState(Lnet/minecraft/world/entity/Entity;F)Lnet/minecraft/client/renderer/entity/state/EntityRenderState;",
      at = @At("RETURN")
   )
   private void homovore$rememberEntity(Entity entity, float partialTick, CallbackInfoReturnable<EntityRenderState> cir) {
      ((EntityRenderStateAccess)cir.getReturnValue()).homovore$setEntity(entity);
   }

   @Inject(method = "getNameTag", at = @At("HEAD"), cancellable = true)
   private void homovore$nametags(CallbackInfoReturnable<Component> cir) {
      if (RenderFeatureEvent.isSuppressed(RenderFeatureEvent.Feature.NAMETAGS)) {
         cir.setReturnValue(null);
      }
   }
}
