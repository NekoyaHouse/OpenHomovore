package dev.leonetic.mixin;

import dev.leonetic.feature.module.impl.FixesModule;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
public abstract class PlayerMixin {
   @Inject(
      method = "causeExtraKnockback",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V"),
      cancellable = true
   )
   private void homovore$keepAttackVelocity(CallbackInfo ci) {
      if ((Object)this == Minecraft.getInstance().player) {
         if (FixesModule.cancelsAttackVelocity()) {
            ci.cancel();
         }
      }
   }
}
