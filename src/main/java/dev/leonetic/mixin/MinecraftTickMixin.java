package dev.leonetic.mixin;

import dev.leonetic.Homovore2Client;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.At.Shift;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftTickMixin {
   @Inject(
      method = "tick",
      at = @At(
         value = "FIELD",
         target = "Lnet/minecraft/network/protocol/game/ServerboundClientTickEndPacket;INSTANCE:Lnet/minecraft/network/protocol/game/ServerboundClientTickEndPacket;",
         shift = Shift.BEFORE
      )
   )
   private void homovore$beforeClientTickEnd(CallbackInfo ci) {
      Homovore2Client.beforeClientTickEnd((Minecraft)(Object)this);
   }
}
