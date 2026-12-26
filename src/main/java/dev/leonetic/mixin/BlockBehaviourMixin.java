package dev.leonetic.mixin;

import dev.leonetic.event.impl.render.RenderFeatureEvent;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockBehaviour.class)
public class BlockBehaviourMixin {
   @Inject(method = "getSeed", at = @At("HEAD"), cancellable = true)
   private void homovore$textureRotations(CallbackInfoReturnable<Long> cir) {
      if (RenderFeatureEvent.isSuppressed(RenderFeatureEvent.Feature.TEXTURE_ROTATIONS)) {
         cir.setReturnValue(0L);
      }
   }
}
