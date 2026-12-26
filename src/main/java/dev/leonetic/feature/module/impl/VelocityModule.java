package dev.leonetic.feature.module.impl;

import dev.leonetic.Homovore2;
import dev.leonetic.Homovore2Client;
import dev.leonetic.feature.module.Category;
import dev.leonetic.feature.module.Module;
import dev.leonetic.feature.setting.Setting;
import dev.leonetic.manager.RotationManager;
import dev.leonetic.mixin.ClientInputAccessor;
import dev.leonetic.util.network.NetworkThreadExecutor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.Direction.AxisDirection;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

public final class VelocityModule extends Module {
   private static final Direction[] PUSH_DIRECTIONS = new Direction[]{Direction.WEST, Direction.EAST, Direction.NORTH, Direction.SOUTH};
   private static final double GRIM_PUSH_BUDGET = 0.145;
   public final Setting<VelocityModule.Mode> mode = this.mode("Mode", VelocityModule.Mode.NORMAL);
   public final Setting<Boolean> phaseOnly = this.bool("PhaseOnly", true);
   public final Setting<Boolean> knockback = this.bool("Knockback", true);
   public final Setting<Boolean> explosions = this.bool("Explosions", false);
   public final Setting<Boolean> entityPush = this.bool("EntityPush", true);
   public final Setting<Boolean> blockPush = this.bool("BlockPush", true);
   private Vec3 counterDirection = Vec3.ZERO;
   private int counterTicks;
   private boolean staticCancelVelocity;

   public VelocityModule() {
      super("No Velocity", Category.MOVEMENT, "Cancels knockback, explosions, and entity/block push.");
   }

   @Override
   public void onEnable() {
      this.clearCounter();
      this.staticCancelVelocity = false;
   }

   @Override
   public void onDisable() {
      this.sendStaticCorrection();
      this.clearCounter();
      this.staticCancelVelocity = false;
   }

   public boolean shouldCancelKnockback() {
      if (this.isEnabled() && this.knockback.getValue()) {
         if (this.mode.getValue() == VelocityModule.Mode.NORMAL) {
            return this.phaseConditionMet();
         } else if (this.mode.getValue() == VelocityModule.Mode.STATIC && this.staticConditionMet()) {
            this.staticCancelVelocity = true;
            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   public Vec3 adjustGrimKnockback(Vec3 movement) {
      if (!this.isEnabled() || !this.knockback.getValue() || this.mode.getValue() != VelocityModule.Mode.GRIM) {
         return null;
      }

      if (!this.phaseConditionMet()) {
         return null;
      }

      double horizontal = Math.hypot(movement.x, movement.z);
      if (horizontal > 1.0E-6) {
         this.counterDirection = new Vec3(movement.x / horizontal, 0.0, movement.z / horizontal);
         this.counterTicks = 6;
      } else {
         this.clearCounter();
      }

      if (!this.blockPush.getValue()) {
         return null;
      }

      Vec3 budget = this.suffocationPushBudget();
      double x = reduceTowardZero(movement.x, budget.x);
      double z = reduceTowardZero(movement.z, budget.z);
      return x == movement.x && z == movement.z ? null : new Vec3(x, movement.y, z);
   }

   public void applyGrimCounterInput(LocalPlayer player) {
      if (this.staticCancelVelocity) {
         this.sendStaticCorrection();
         this.staticCancelVelocity = false;
      }

      if (this.counterTicks > 0 && this.isEnabled() && this.mode.getValue() == VelocityModule.Mode.GRIM && this.phaseConditionMet()) {
         Vec3 movement = player.getDeltaMovement();
         double horizontalSq = movement.x * movement.x + movement.z * movement.z;
         if (!(horizontalSq < 9.0E-6) && !(movement.x * this.counterDirection.x + movement.z * this.counterDirection.z <= 0.0)) {
            double radians = Math.toRadians(player.getYRot());
            double sin = Math.sin(radians);
            double cos = Math.cos(radians);
            int bestSideways = 0;
            int bestForward = 0;
            double bestDot = Double.MAX_VALUE;

            for (int sideways = -1; sideways <= 1; sideways++) {
               for (int forward = -1; forward <= 1; forward++) {
                  if (sideways != 0 || forward != 0) {
                     double length = Math.hypot(sideways, forward);
                     double worldX = (sideways * cos - forward * sin) / length;
                     double worldZ = (forward * cos + sideways * sin) / length;
                     double dot = worldX * movement.x + worldZ * movement.z;
                     if (!(dot >= bestDot)) {
                        bestDot = dot;
                        bestSideways = sideways;
                        bestForward = forward;
                     }
                  }
               }
            }

            Input current = player.input.keyPresses;
            player.input.keyPresses = new Input(
               bestForward > 0, bestForward < 0, bestSideways > 0, bestSideways < 0, false, current.shift(), current.sprint() && bestForward > 0
            );
            ((ClientInputAccessor)player.input).homovore$setMoveVector(new Vec2(bestSideways, bestForward).normalized());
            this.counterTicks--;
         } else {
            this.clearCounter();
         }
      } else {
         this.clearCounter();
      }
   }

   public boolean shouldCancelEntityPush() {
      return this.isEnabled() && this.entityPush.getValue();
   }

   public boolean shouldCancelBlockPush() {
      return this.isEnabled() && this.blockPush.getValue() && this.phaseConditionMet();
   }

   public boolean shouldCancelExplosion() {
      if (this.isEnabled() && this.explosions.getValue()) {
         if (this.mode.getValue() == VelocityModule.Mode.NORMAL) {
            return this.phaseConditionMet();
         } else if (this.mode.getValue() == VelocityModule.Mode.STATIC && this.staticConditionMet()) {
            this.staticCancelVelocity = true;
            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   public boolean phaseConditionMet() {
      if (!this.phaseOnly.getValue()) {
         return true;
      } else {
         return mc.player != null && mc.level != null ? mc.level.getBlockCollisions(mc.player, mc.player.getBoundingBox()).iterator().hasNext() : false;
      }
   }

   private boolean staticConditionMet() {
      return this.phaseConditionMet() && mc.player != null && !mc.player.isFallFlying()
         ? !mc.options.keyUp.isDown() && !mc.options.keyDown.isDown() && !mc.options.keyLeft.isDown() && !mc.options.keyRight.isDown()
         : false;
   }

   private void sendStaticCorrection() {
      if (this.staticCancelVelocity && mc.player != null && NetworkThreadExecutor.isConnected()) {
         Vec3 position = mc.player.position();
         boolean onGround = mc.player.onGround();
         boolean horizontalCollision = mc.player.horizontalCollision;
         BlockPos digPos = mc.player.isVisuallyCrawling() ? mc.player.blockPosition() : mc.player.blockPosition().above();
         RotationManager.Angles rotation = Homovore2Client.rotations().movementRotation();
         if (rotation == null) {
            rotation = Homovore2Client.rotations().serverRotation();
         }

         RotationManager.Angles correctionRotation = rotation;
         NetworkThreadExecutor.execute(context -> {
            context.send(new PosRot(position.x, position.y, position.z, correctionRotation.yaw(), correctionRotation.pitch(), onGround, horizontalCollision));
            context.send(new ServerboundPlayerActionPacket(Action.STOP_DESTROY_BLOCK, digPos, Direction.DOWN, context.nextSequence()));
            context.limits().recordBreak(digPos, Direction.DOWN);
         }).exceptionally(throwable -> {
            Homovore2.LOGGER.debug("Velocity correction failed", throwable);
            return null;
         });
      }
   }

   private Vec3 suffocationPushBudget() {
      LocalPlayer player = mc.player;
      AABB bounds = player.getBoundingBox();
      double sample = player.getBbWidth() * 0.35;
      double xBudget = 0.0;
      double zBudget = 0.0;

      for (int xSign : new int[]{-1, 1}) {
         for (int zSign : new int[]{-1, 1}) {
            Direction direction = this.closestOpenDirection(player.getX() + sample * xSign, player.getZ() + sample * zSign, bounds);
            if (direction != null) {
               if (direction.getAxis() == Axis.X) {
                  xBudget += 0.145;
               } else {
                  zBudget += 0.145;
               }
            }
         }
      }

      return new Vec3(xBudget, 0.0, zBudget);
   }

   private Direction closestOpenDirection(double x, double z, AABB bounds) {
      BlockPos pos = BlockPos.containing(x, mc.player.getY(), z);
      if (!this.suffocatesAt(pos, bounds)) {
         return null;
      }

      double relativeX = x - pos.getX();
      double relativeZ = z - pos.getZ();
      Direction closest = null;
      double closestDistance = Double.MAX_VALUE;

      for (Direction direction : PUSH_DIRECTIONS) {
         double relative = direction.getAxis() == Axis.X ? relativeX : relativeZ;
         double distance = direction.getAxisDirection() == AxisDirection.POSITIVE ? 1.0 - relative : relative;
         if (!(distance >= closestDistance) && !this.suffocatesAt(pos.relative(direction), bounds)) {
            closestDistance = distance;
            closest = direction;
         }
      }

      return closest;
   }

   private boolean suffocatesAt(BlockPos pos, AABB bounds) {
      AABB column = new AABB(pos.getX(), bounds.minY, pos.getZ(), pos.getX() + 1.0, bounds.maxY, pos.getZ() + 1.0).deflate(1.0E-7);
      return mc.level.collidesWithSuffocatingBlock(mc.player, column);
   }

   private static double reduceTowardZero(double value, double amount) {
      return Math.copySign(Math.max(0.0, Math.abs(value) - amount), value);
   }

   private void clearCounter() {
      this.counterDirection = Vec3.ZERO;
      this.counterTicks = 0;
   }

   public enum Mode {
      NORMAL,
      GRIM,
      STATIC;
   }
}
