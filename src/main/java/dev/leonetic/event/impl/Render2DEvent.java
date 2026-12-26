package dev.leonetic.event.impl;

import dev.leonetic.event.Event;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public class Render2DEvent extends Event {
   private final GuiGraphicsExtractor graphics;
   private final float delta;

   public Render2DEvent(GuiGraphicsExtractor graphics, float delta) {
      this.graphics = graphics;
      this.delta = delta;
   }

   public GuiGraphicsExtractor getGraphics() {
      return this.graphics;
   }

   public float getDelta() {
      return this.delta;
   }
}
