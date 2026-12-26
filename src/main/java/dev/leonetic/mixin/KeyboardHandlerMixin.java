package dev.leonetic.mixin;

import dev.leonetic.Homovore2Client;
import dev.leonetic.event.impl.BindPressEvent;
import dev.leonetic.util.input.InputTimes;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
public class KeyboardHandlerMixin {
   @Inject(method = "keyPress", at = @At("HEAD"))
   private void homovore$stampPress(long handle, int action, KeyEvent event, CallbackInfo ci) {
      if (action == 1) {
         InputTimes.pressed(event.key());
         Homovore2Client.EVENT_BUS.post(new BindPressEvent(event.key()));
      }
   }
}
