package dev.leonetic.feature.module.impl.hud;

import dev.leonetic.feature.module.impl.HudModule;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public abstract class AnchoredElement extends HudElement {
   protected AnchoredElement(String name, boolean defaultEnabled) {
      super(name, defaultEnabled);
   }

   public abstract void render(GuiGraphicsExtractor var1, HudModule var2);
}
