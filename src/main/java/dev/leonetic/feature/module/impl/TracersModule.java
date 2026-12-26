package dev.leonetic.feature.module.impl;

import dev.leonetic.feature.module.Category;
import dev.leonetic.feature.module.Module;
import dev.leonetic.feature.setting.EntityDataSetting;
import dev.leonetic.feature.setting.Setting;
import dev.leonetic.feature.setting.SettingGroup;
import java.awt.Color;
import java.util.List;
import net.minecraft.client.CameraType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.phys.Vec3;

public class TracersModule extends Module {
   private static final double START_DISTANCE = 0.1;
   public final EntityDataSetting<TracersModule.TracerData> entities = this.register(
      new EntityDataSetting<>("Entities", TracersModule.TracerData::new, List.of(EntityTypes.PLAYER))
   );
   public final Setting<TracersModule.Target> target = this.mode("Target", TracersModule.Target.BODY);
   public final Setting<Double> range = this.number("Range", (double)1024.0, (double)0.0, (double)1024.0).describe("Maximum distance in blocks.");
   public final Setting<Boolean> invisible = this.bool("Invisible", true).describe("Includes invisible entities.");
   public final Setting<Boolean> self = this.bool("Self", false).describe("Draws to your own player while using a third-person camera.");

   public TracersModule() {
      super("Tracers", Category.RENDER, "Draws lines to selected entity types.");
   }

   public TracersModule.TracerData getTracer(EntityType<?> type) {
      return this.entities.contains(type) ? this.entities.get(type) : null;
   }

   @Override
   public void onRender3D(CameraRenderState camera, float partialTick) {
      if (mc.level != null && mc.player != null) {
         Vec3 start = camera.pos.add(Vec3.directionFromRotation(camera.xRot, camera.yRot).scale(0.1));
         double rangeSquared = this.range.getValue() * this.range.getValue();

         for (Entity entity : mc.level.entitiesForRendering()) {
            TracersModule.TracerData tracer = this.getTracer(entity.getType());
            if (tracer != null && this.shouldDraw(entity, camera.pos, rangeSquared)) {
               Vec3 feet = entity.getPosition(partialTick);
               double height = entity.getBbHeight();

               double landing = switch ((TracersModule.Target)this.target.getValue()) {
                  case FEET -> 0.0;
                  case BODY -> height / 2.0;
                  case HEAD -> height;
               };
               int color = tracer.color.getValue().getRGB();
               float width = tracer.width.getValue().floatValue();
               Gizmos.line(start, feet.add(0.0, landing, 0.0), color, width).setAlwaysOnTop();
               if (tracer.stem.getValue()) {
                  Gizmos.line(feet, feet.add(0.0, height, 0.0), color, width).setAlwaysOnTop();
               }
            }
         }
      }
   }

   private boolean shouldDraw(Entity entity, Vec3 cameraPosition, double rangeSquared) {
      if (entity.distanceToSqr(cameraPosition) > rangeSquared) {
         return false;
      } else {
         return entity == mc.player
            ? this.self.getValue() && mc.options.getCameraType() != CameraType.FIRST_PERSON
            : this.invisible.getValue() || !entity.isInvisible();
      }
   }

   public enum Target {
      FEET,
      BODY,
      HEAD;
   }

   public static class TracerData extends SettingGroup {
      public final Setting<Color> color = this.register(new Setting<>("Color", new Color(255, 255, 255, 160)));
      public final Setting<Boolean> stem = this.register(new Setting<>("Stem", true));
      public final Setting<Double> width = this.register(new Setting<>("Width", 3.0, 0.1, 16.0));
   }
}
