package dev.leonetic.mixin;

import dev.leonetic.event.impl.render.RenderFeatureEvent;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.client.multiplayer.chat.GuiMessage.Line;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(targets = "net.minecraft.client.gui.components.ChatComponent$1")
public class ChatLineConsumerMixin {
   @Redirect(
      method = "accept",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/chat/GuiMessage$Line;tag()Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;")
   )
   private GuiMessageTag homovore$messageSignatureIndicator(Line line) {
      return RenderFeatureEvent.isSuppressed(RenderFeatureEvent.Feature.MESSAGE_SIGNATURE_INDICATOR) ? null : line.tag();
   }
}
