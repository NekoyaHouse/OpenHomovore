package dev.leonetic.gui;

import dev.leonetic.Homovore2Client;
import dev.leonetic.config.ConfigCode;
import dev.leonetic.feature.command.impl.ConfigCommand;
import dev.leonetic.feature.module.Category;
import dev.leonetic.feature.module.Module;
import dev.leonetic.feature.module.impl.ClickGuiModule;
import dev.leonetic.gui.component.TextBox;
import dev.leonetic.render.Anim;
import dev.leonetic.render.Render2D;
import dev.leonetic.render.font.FontEngine;
import java.awt.Color;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public class ClickGuiScreen extends Screen {
   private static final long FADE_DURATION = 150L;
   private static ClickGuiScreen instance;
   private static Color colorClipboard;
   private final List<Panel> panels = new ArrayList<>();
   private float alpha;
   private long openTime;
   private boolean closing;
   private long closeTime;
   private long captureTime;

   private ClickGuiScreen() {
      super(Component.literal("Homovore"));
      this.buildPanels();
   }

   public static ClickGuiScreen get() {
      if (instance == null) {
         instance = new ClickGuiScreen();
      }

      return instance;
   }

   private void buildPanels() {
      this.panels.clear();
      int spacing = 115;
      int x = 6 - spacing;

      for (Category category : Category.values()) {
         List<Module> modules = new ArrayList<>(Homovore2Client.modules().byCategory(category));
         if (!modules.isEmpty()) {
            modules.sort(Comparator.comparing(Module::getName));
            Panel panel = new Panel(category, modules, x += spacing, 6);
            ClickGuiConfig.apply(panel);
            this.panels.add(panel);
         }
      }
   }

   protected void init() {
      this.openTime = System.currentTimeMillis();
      this.closing = false;
      this.alpha = 0.0F;
      SearchOverlay.reset();
      GuiNavigator.reset();
   }

   public void onClose() {
      if (!this.closing) {
         this.closing = true;
         this.closeTime = System.currentTimeMillis();
         SearchOverlay.close();
         GuiNavigator.reset();
         Homovore2Client.config().save();
      }
   }

   public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
      Anim.beginFrame();
      long now = System.currentTimeMillis();
      if (!this.closing) {
         this.alpha = Math.min(1.0F, (float)(now - this.openTime) / 150.0F);
      } else {
         this.alpha = Math.max(0.0F, 1.0F - (float)(now - this.closeTime) / 150.0F);
         if (this.alpha <= 0.0F) {
            this.minecraft.gui.setScreen(null);
            return;
         }
      }

      Render2D.alpha = this.alpha;
      Render2D.fill(graphics, 0.0F, 0.0F, graphics.guiWidth(), graphics.guiHeight(), Theme.SCREEN_DIM);
      float scale = getScale();
      int scaledMouseX = (int)(mouseX / scale);
      int scaledMouseY = (int)(mouseY / scale);
      TextBox.routeMouseMoved(scaledMouseX);
      graphics.pose().pushMatrix();
      graphics.pose().scale(scale, scale);
      this.panels.forEach(panel -> panel.render(graphics, scaledMouseX, scaledMouseY, delta));
      graphics.pose().popMatrix();
      SearchOverlay.render(graphics, graphics.guiWidth(), graphics.guiHeight());
      Render2D.alpha = 1.0F;
      FontEngine.flush();
   }

   public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
   }

   public static float getScale() {
      return 1.0F;
   }

   public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
      if (this.closing) {
         return true;
      }

      int mouseX = (int)(event.x() / getScale());
      int mouseY = (int)(event.y() / getScale());
      if (TextBox.routeMouseClicked(mouseX, mouseY, event.button(), doubled)) {
         return true;
      }

      if (this.panels.stream().noneMatch(panel -> panel.isOverHeader(mouseX, mouseY) || panel.isOverBody(mouseX, mouseY))) {
         TextBox.blurActive();
      }

      this.panels.forEach(panel -> panel.mouseClicked(mouseX, mouseY, event.button()));
      return true;
   }

   public boolean mouseReleased(MouseButtonEvent event) {
      if (this.closing) {
         return true;
      }

      int mouseX = (int)(event.x() / getScale());
      int mouseY = (int)(event.y() / getScale());
      TextBox.routeMouseReleased();
      this.panels.forEach(panel -> panel.mouseReleased(mouseX, mouseY, event.button()));
      return true;
   }

   public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
      if (this.closing) {
         return true;
      }

      int x = (int)(mouseX / getScale());
      int y = (int)(mouseY / getScale());

      for (Panel panel : this.panels) {
         if (panel.isOverBody(x, y)) {
            panel.scroll(x, y, vertical);
            return true;
         }
      }

      return true;
   }

   public boolean keyPressed(KeyEvent event) {
      if (this.closing) {
         return true;
      }

      int key = event.input();
      if (this.panels.stream().anyMatch(Panel::isCapturingKey)) {
         this.captureTime = System.currentTimeMillis();
         this.panels.forEach(panel -> panel.keyPressed(key));
         return true;
      }

      if (key != 70 || !event.hasControlDown() && !event.hasControlDownWithQuirk()) {
         if (TextBox.hasActiveFocus()) {
            TextBox.routeKeyPressed(event);
            return true;
         }

         if (GuiNavigator.handleKey(key)) {
            return true;
         }

         if (event.isPaste() && this.panels.stream().noneMatch(Panel::isCapturingKey)) {
            String clipboard = this.minecraft.keyboardHandler.getClipboard();
            if (ConfigCode.looksLikeCode(clipboard)) {
               ConfigCommand.importCode(clipboard);
               return true;
            }
         }

         ClickGuiModule module = Homovore2Client.modules().get(ClickGuiModule.class);
         if (key == module.keybind.getValue().getKey() && System.currentTimeMillis() - this.openTime > 50L) {
            this.onClose();
            return true;
         } else {
            this.panels.forEach(panel -> panel.keyPressed(key));
            return super.keyPressed(event);
         }
      } else {
         SearchOverlay.toggle();
         return true;
      }
   }

   public boolean charTyped(CharacterEvent event) {
      if (this.closing) {
         return true;
      } else if (System.currentTimeMillis() - this.captureTime < 80L) {
         return true;
      } else if (SearchOverlay.swallowToggleChar(event.codepointAsString())) {
         return true;
      } else if (TextBox.hasActiveFocus()) {
         TextBox.routeKeyTyped(event.codepointAsString());
         return true;
      } else {
         this.panels.forEach(panel -> panel.keyTyped(event.codepointAsString(), 0));
         return super.charTyped(event);
      }
   }

   public boolean isPauseScreen() {
      return false;
   }

   public void removed() {
      TextBox.unfocusAll();
      SearchOverlay.reset();
   }

   public List<Panel> getPanels() {
      return this.panels;
   }

   public static List<Panel> livePanels() {
      return instance == null ? List.of() : instance.panels;
   }

   public static boolean isDraggingPanel() {
      return instance != null && instance.panels.stream().anyMatch(Panel::isDragging);
   }

   public static Color getColorClipboard() {
      return colorClipboard;
   }

   public static void setColorClipboard(Color color) {
      colorClipboard = color;
   }
}
