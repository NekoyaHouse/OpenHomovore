package dev.leonetic.feature.module.impl;

import dev.leonetic.Homovore2Client;
import dev.leonetic.feature.module.Category;
import dev.leonetic.feature.module.Module;
import dev.leonetic.feature.setting.Setting;
import dev.leonetic.mixin.ClientInputAccessor;
import net.minecraft.client.CameraType;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

public final class FreecamModule extends Module {
   private static final double STOP_EPSILON = 1.0E-4;
   private static final float TURN_SCALE = 0.15F;
   public final Setting<Double> speed = this.number("Speed", (double)1.0, (double)0.1, (double)3.0);
   public final Setting<Boolean> smooth = this.bool("Smooth", true);
   public final Setting<Double> acceleration = this.number("Acceleration", (double)0.35, (double)0.05, (double)1.0);
   public final Setting<Double> friction = this.number("Friction", (double)0.2, (double)0.02, (double)1.0);
   private CameraType previousCameraType;
   private Vec3 position;
   private Vec3 previousPosition;
   private Vec3 velocity = Vec3.ZERO;
   private float yaw;
   private float previousYaw;
   private float pitch;
   private float previousPitch;

   public FreecamModule() {
      super("Freecam", Category.RENDER, "Detaches the camera from the player while leaving the player in place.");
      this.acceleration.visibleWhen(this.smooth::getValue);
      this.friction.visibleWhen(this.smooth::getValue);
   }

   @Override
   public void onEnable() {
      if (mc.player != null && mc.level != null) {
         this.previousCameraType = mc.options.getCameraType();
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         this.position = this.previousPosition = mc.gameRenderer.mainCamera().position();
         this.velocity = Vec3.ZERO;
         this.yaw = this.previousYaw = mc.player.getYRot();
         this.pitch = this.previousPitch = mc.player.getXRot();
      } else {
         this.setEnabled(false);
      }
   }

   @Override
   public void onDisable() {
      if (this.previousCameraType != null) {
         mc.options.setCameraType(this.previousCameraType);
      }

      this.previousCameraType = null;
      this.position = null;
      this.previousPosition = null;
      this.velocity = Vec3.ZERO;
   }

   @Override
   public void onTick() {
      if (this.position != null && mc.player != null && mc.level != null) {
         double forward = axis(mc.options.keyUp.isDown(), mc.options.keyDown.isDown());
         double strafe = axis(mc.options.keyLeft.isDown(), mc.options.keyRight.isDown());
         double vertical = axis(mc.options.keyJump.isDown(), mc.options.keyShift.isDown());
         double yawRadians = Math.toRadians(this.yaw);
         Vec3 wish = new Vec3(
            strafe * Math.cos(yawRadians) - forward * Math.sin(yawRadians), vertical, forward * Math.cos(yawRadians) + strafe * Math.sin(yawRadians)
         );
         if (wish.lengthSqr() > 0.0) {
            wish = wish.normalize();
         }

         double maxSpeed = this.speed.getValue();
         if (this.smooth.getValue()) {
            this.velocity = this.applyFriction(this.velocity);
            this.velocity = this.accelerate(this.velocity, wish, maxSpeed);
         } else {
            this.velocity = wish.scale(maxSpeed);
         }

         this.previousPosition = this.position;
         this.previousYaw = this.yaw;
         this.previousPitch = this.pitch;
         this.position = this.position.add(this.velocity);
      } else {
         this.setEnabled(false);
      }
   }

   public static void suppressPlayerInput(LocalPlayer player) {
      if (active() != null) {
         player.input.keyPresses = Input.EMPTY;
         ((ClientInputAccessor)player.input).homovore$setMoveVector(Vec2.ZERO);
      }
   }

   private Vec3 applyFriction(Vec3 current) {
      double length = current.length();
      if (length < 1.0E-4) {
         return Vec3.ZERO;
      }

      double drop = Math.max(length, this.speed.getValue() * 0.25) * this.friction.getValue();
      return current.scale(Math.max(0.0, length - drop) / length);
   }

   private Vec3 accelerate(Vec3 current, Vec3 wish, double maxSpeed) {
      if (wish.lengthSqr() == 0.0) {
         return current;
      }

      double addSpeed = maxSpeed - current.dot(wish);
      return addSpeed <= 0.0 ? current : current.add(wish.scale(Math.min(this.acceleration.getValue() * maxSpeed, addSpeed)));
   }

   public void turnCamera(double yawDelta, double pitchDelta) {
      this.previousYaw = this.yaw;
      this.previousPitch = this.pitch;
      this.yaw += (float)yawDelta * 0.15F;
      this.pitch = Mth.clamp(this.pitch + (float)pitchDelta * 0.15F, -90.0F, 90.0F);
   }

   public Vec3 getCameraPosition(float partialTick) {
      return new Vec3(
         Mth.lerp(partialTick, this.previousPosition.x, this.position.x),
         Mth.lerp(partialTick, this.previousPosition.y, this.position.y),
         Mth.lerp(partialTick, this.previousPosition.z, this.position.z)
      );
   }

   public float getCameraYaw(float partialTick) {
      return Mth.lerp(partialTick, this.previousYaw, this.yaw);
   }

   public float getCameraPitch(float partialTick) {
      return Mth.lerp(partialTick, this.previousPitch, this.pitch);
   }

   public static FreecamModule active() {
      FreecamModule freecam = Homovore2Client.modules() == null ? null : Homovore2Client.modules().get(FreecamModule.class);
      return freecam != null && freecam.isEnabled() && freecam.position != null ? freecam : null;
   }

   private static int axis(boolean positive, boolean negative) {
      return positive == negative ? 0 : (positive ? 1 : -1);
   }
}
