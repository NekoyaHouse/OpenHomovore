package dev.leonetic.feature.module.impl;

import dev.leonetic.Homovore2Client;
import dev.leonetic.feature.module.Category;
import dev.leonetic.feature.module.Module;
import dev.leonetic.feature.setting.Setting;
import dev.leonetic.manager.BreakManager;
import java.awt.Color;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoProperties;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

public final class BreakIndicatorsModule extends Module {
   public final Setting<Boolean> self = this.bool("Self", true).describe("Also draws the blocks you are breaking yourself.");
   public final Setting<Boolean> second = this.bool("Second", true).describe("Draws the other block of a player mining two at once.");
   public final Setting<Color> lineColor = this.color("LineColor", 255, 0, 0, 255);
   public final Setting<Color> sideColor = this.color("SideColor", 198, 176, 12, 0);
   public final Setting<Double> lineWidth = this.number("LineWidth", (double)3.0, (double)0.5, (double)5.0);
   public final Setting<Boolean> throughWalls = this.bool("ThroughWalls", true);

   public BreakIndicatorsModule() {
      super("BreakIndicators", Category.RENDER, "Highlights the blocks players are breaking.");
   }

   @Override
   public void onRender3D(CameraRenderState camera, float partialTick) {
      if (mc.level != null) {
         BreakManager breaks = Homovore2Client.breaks();
         breaks.forEachStarted(this::renderBox);
         if (this.second.getValue()) {
            breaks.forEachSecond(this::renderBox);
         }
      }
   }

   private void renderBox(BlockPos pos, int minerId) {
      if (this.shown(minerId)) {
         GizmoProperties gizmo = Gizmos.cuboid(
            new AABB(pos),
            GizmoStyle.strokeAndFill(this.lineColor.getValue().getRGB(), this.lineWidth.getValue().floatValue(), this.sideColor.getValue().getRGB()),
            false
         );
         if (this.throughWalls.getValue()) {
            gizmo.setAlwaysOnTop();
         }
      }
   }

   private boolean shown(int id) {
      return !(mc.level.getEntity(id) instanceof Player player) ? false : this.self.getValue() || player != mc.player;
   }
}
