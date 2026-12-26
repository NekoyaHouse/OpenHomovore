package dev.leonetic.util.world;

import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class AnchorDamageUtil {
   public static final double POWER = 5.0;
   public static final double EFFECT_RADIUS = 10.0;

   private AnchorDamageUtil() {
      throw new AssertionError();
   }

   public static double maxDamage(Level level, Player target, Vec3 source) {
      return damage(level, target, source, 1.0F);
   }

   public static double damage(Level level, Player target, Vec3 source, BlockPos anchorPos) {
      Objects.requireNonNull(level, "level");
      Objects.requireNonNull(target, "target");
      Objects.requireNonNull(source, "source");
      if (target.getAbilities().invulnerable) {
         return 0.0;
      }

      double distanceSquared = target.distanceToSqr(source);
      if (distanceSquared >= 100.0) {
         return 0.0;
      }

      float exposure = anchorPos == null ? ExplosionMath.exposure(level, source, target) : ExplosionMath.exposureIgnoring(level, source, target, anchorPos);
      return damage(level, target, source, exposure);
   }

   private static double damage(Level level, Player target, Vec3 source, float exposure) {
      return ExplosionMath.damage(
         5.0,
         target.distanceToSqr(source),
         exposure,
         target.getArmorValue(),
         target.getAttributeValue(Attributes.ARMOR_TOUGHNESS),
         ExplosionMath.resistanceFactor(target),
         ExplosionMath.protectionPoints(target),
         level.getDifficulty().getId()
      );
   }
}
