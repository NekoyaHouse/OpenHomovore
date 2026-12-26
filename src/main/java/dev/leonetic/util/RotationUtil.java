package dev.leonetic.util;

import dev.leonetic.manager.RotationManager;
import java.util.Objects;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class RotationUtil {
   private static final double AIM_INSET = 0.0625;
   private static final double EDGE_EPSILON = 1.0E-9;

   private RotationUtil() {
      throw new AssertionError();
   }

   public static Vec3 closestPoint(Vec3 point, AABB box) {
      Objects.requireNonNull(point, "point");
      Objects.requireNonNull(box, "box");
      return new Vec3(Mth.clamp(point.x, box.minX, box.maxX), Mth.clamp(point.y, box.minY, box.maxY), Mth.clamp(point.z, box.minZ, box.maxZ));
   }

   public static double distanceTo(Vec3 point, AABB box) {
      return point.distanceTo(closestPoint(point, box));
   }

   public static Vec3 closestAimPoint(Vec3 eye, AABB box) {
      Vec3 closest = closestPoint(eye, box);
      double x = closest.x;
      double z = closest.z;
      if (Math.abs(x - box.minX) < 1.0E-9) {
         x = Math.min(box.minX + 0.0625, box.maxX - 1.0E-9);
      } else if (Math.abs(x - box.maxX) < 1.0E-9) {
         x = Math.max(box.maxX - 0.0625, box.minX + 1.0E-9);
      }

      if (Math.abs(z - box.minZ) < 1.0E-9) {
         z = Math.min(box.minZ + 0.0625, box.maxZ - 1.0E-9);
      } else if (Math.abs(z - box.maxZ) < 1.0E-9) {
         z = Math.max(box.maxZ - 0.0625, box.minZ + 1.0E-9);
      }

      return new Vec3(x, closest.y, z);
   }

   public static Vec3 closestOrigin(AABB box, Vec3... candidates) {
      Objects.requireNonNull(box, "box");
      Objects.requireNonNull(candidates, "candidates");
      if (candidates.length == 0) {
         throw new IllegalArgumentException("At least one candidate origin is required");
      }

      Vec3 best = Objects.requireNonNull(candidates[0], "candidate");
      double bestDistance = distanceTo(best, box);

      for (int i = 1; i < candidates.length; i++) {
         Vec3 candidate = Objects.requireNonNull(candidates[i], "candidate");
         double distance = distanceTo(candidate, box);
         if (distance < bestDistance) {
            best = candidate;
            bestDistance = distance;
         }
      }

      return best;
   }

   public static RotationManager.Angles anglesTo(Vec3 from, Vec3 to) {
      Objects.requireNonNull(from, "from");
      Objects.requireNonNull(to, "to");
      double dx = to.x - from.x;
      double dy = to.y - from.y;
      double dz = to.z - from.z;
      float yaw = (float)Mth.wrapDegrees(Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
      float pitch = (float)(-Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz))));
      return new RotationManager.Angles(yaw, pitch);
   }

   public static boolean rayIntersects(Vec3 origin, AABB box, double reach, RotationManager.Angles angles) {
      Objects.requireNonNull(origin, "origin");
      Objects.requireNonNull(box, "box");
      Objects.requireNonNull(angles, "angles");
      if (Double.isFinite(reach) && !(reach < 0.0)) {
         Vec3 look = Vec3.directionFromRotation(angles.pitch(), angles.yaw());
         return box.clip(origin, origin.add(look.scale(reach))).isPresent();
      } else {
         throw new IllegalArgumentException("Reach must be finite and non-negative");
      }
   }
}
