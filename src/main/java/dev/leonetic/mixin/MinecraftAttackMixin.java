package dev.leonetic.mixin;

import dev.leonetic.Homovore2Client;
import dev.leonetic.event.impl.BlockAttackEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class MinecraftAttackMixin {
   @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
   private void homovore$onStartAttack(CallbackInfoReturnable<Boolean> cir) {
      Minecraft client = (Minecraft)(Object)this;
      if (client.hitResult instanceof BlockHitResult hit) {
         BlockAttackEvent var5 = new BlockAttackEvent(hit.getBlockPos(), hit.getDirection(), true);
         if (Homovore2Client.EVENT_BUS.post(var5)) {
            cir.setReturnValue(true);
         }
      }
   }

   @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
   private void homovore$onContinueAttack(boolean attacking, CallbackInfo ci) {
      if (attacking) {
         Minecraft client = (Minecraft)(Object)this;
         if (client.hitResult instanceof BlockHitResult hit) {
            if (Homovore2Client.EVENT_BUS.post(new BlockAttackEvent(hit.getBlockPos(), hit.getDirection(), false))) {
               ci.cancel();
            }
         }
      }
   }
}
