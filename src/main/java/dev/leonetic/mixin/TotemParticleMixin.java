package dev.leonetic.mixin;

import dev.leonetic.feature.module.impl.PopChamsModule;
import dev.leonetic.render.SeeThroughParticle;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SimpleAnimatedParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TotemParticle;
import net.minecraft.client.particle.SingleQuadParticle.Layer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TotemParticle.class)
public abstract class TotemParticleMixin extends SimpleAnimatedParticle {
   private TotemParticleMixin(ClientLevel level, double x, double y, double z, SpriteSet sprites, float gravity) {
      super(level, x, y, z, sprites, gravity);
   }

   @Inject(method = "<init>", at = @At("TAIL"))
   private void homovore$recolour(
      ClientLevel level, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed, SpriteSet sprites, CallbackInfo ci
   ) {
      PopChamsModule module = PopChamsModule.active();
      if (module != null && module.customizesParticles()) {
         boolean pale = this.rCol >= 0.5F && this.gCol >= 0.5F;
         this.setColor(module.particleColor(pale));
         this.quadSize = this.quadSize * module.particleScale();
      }
   }

   public Layer getLayer() {
      PopChamsModule module = PopChamsModule.active();
      return module != null && module.customizesParticles() && module.particlesThroughWalls.getValue() ? SeeThroughParticle.TRANSLUCENT : super.getLayer();
   }
}
