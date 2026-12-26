package dev.leonetic.mixin;

import dev.leonetic.util.network.NetworkThreadExecutor;
import net.minecraft.client.multiplayer.prediction.BlockStatePredictionHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockStatePredictionHandler.class)
public abstract class BlockStatePredictionHandlerMixin {
   @Shadow
   private int currentSequenceNr;

   @Inject(method = "<init>", at = @At("RETURN"))
   private void homovore$restartSessionSequence(CallbackInfo ci) {
      NetworkThreadExecutor.resetSequence();
   }

   @Inject(method = "startPredicting", at = @At("HEAD"))
   private void homovore$shareSessionSequence(CallbackInfoReturnable<BlockStatePredictionHandler> cir) {
      int reserved = NetworkThreadExecutor.reserveSequence();
      if (reserved > 0) {
         this.currentSequenceNr = reserved - 1;
      }
   }
}
