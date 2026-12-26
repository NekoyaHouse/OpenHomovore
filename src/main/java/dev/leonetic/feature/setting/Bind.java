package dev.leonetic.feature.setting;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import org.lwjgl.glfw.GLFW;

public final class Bind {
   public static final int MOUSE_OFFSET = 1000;
   public static final int NONE = -1;
   private final int key;

   public Bind(int key) {
      this.key = key;
   }

   public static Bind none() {
      return new Bind(-1);
   }

   public static Bind mouse(int button) {
      return new Bind(1000 + button);
   }

   public int getKey() {
      return this.key;
   }

   public boolean isEmpty() {
      return this.key < 0;
   }

   public boolean isMouse() {
      return this.key >= 1000;
   }

   public boolean isDown() {
      if (this.isEmpty()) {
         return false;
      }

      long window = Minecraft.getInstance().getWindow().handle();
      return this.isMouse() ? GLFW.glfwGetMouseButton(window, this.key - 1000) == 1 : GLFW.glfwGetKey(window, this.key) == 1;
   }

   @Override
   public String toString() {
      if (this.isEmpty()) {
         return "None";
      }

      if (this.isMouse()) {
         return "M" + (this.key - 1000 + 1);
      }

      String name = InputConstants.getKey(new KeyEvent(this.key, 0, 0))
         .getName()
         .replace("key.keyboard.", "")
         .replace("key.mouse.", "")
         .replace('.', ' ')
         .trim();
      return name.isEmpty() ? "None" : name.toUpperCase();
   }
}
