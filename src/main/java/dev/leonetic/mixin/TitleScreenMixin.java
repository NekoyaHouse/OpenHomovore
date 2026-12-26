package dev.leonetic.mixin;

import dev.leonetic.Homovore2;
import dev.leonetic.util.ChatUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TitleScreen.class)
public class TitleScreenMixin {
   private static final int MARGIN = 4;
   private static final int GAP = 3;
   private static final int COLOR = -1;

   @Inject(method = "extractRenderState", at = @At("TAIL"))
   private void homovore$signature(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
      Minecraft mc = Minecraft.getInstance();
      Component logo = ChatUtil.clientName();
      graphics.text(mc.font, logo, 4, 4, -1);
      graphics.text(mc.font, Component.literal(Homovore2.version()), 4 + mc.font.width(logo) + 3, 4, -1);
   }
}
