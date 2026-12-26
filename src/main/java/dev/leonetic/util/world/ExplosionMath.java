package dev.leonetic.util.world;

import it.unimi.dsi.fastutil.objects.Object2IntMap.Entry;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class ExplosionMath {
   public static final double CRYSTAL_POWER = 6.0;
   public static final double EFFECT_RADIUS = 12.0;
   public static final double NO_POP_MARGIN = 1.0;
   private static final float WEAKEST_RAY = 4.2F;
   private static final double RAY_STEP = 0.3F;
   private static final float RAY_DECAY = 0.22500001F;
   private static final double WEAKEST_RAY_REACH = 5.600000031789136;
   private static final EquipmentSlot[] ARMOR_SLOTS = new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

   private ExplosionMath() {
      throw new AssertionError();
   }

   public static double damage(double distanceSquared, double exposure, double armor, double toughness, double resistance, int protection, int difficulty) {
      return damage(6.0, distanceSquared, exposure, armor, toughness, resistance, protection, difficulty);
   }

   public static double damage(
      double power, double distanceSquared, double exposure, double armor, double toughness, double resistance, int protection, int difficulty
   ) {
      double effectRadius = power * 2.0;
      if (!(power <= 0.0) && !(distanceSquared >= effectRadius * effectRadius)) {
         double impact = (1.0 - Math.sqrt(distanceSquared) / effectRadius) * exposure;
         if (impact <= 0.0) {
            return 0.0;
         }

         double raw = (impact * impact + impact) * (7.0 * power) + 1.0;

         raw = switch (difficulty) {
            case 0 -> 0.0;
            case 1 -> Math.min(raw * 0.5 + 1.0, raw);
            default -> raw;
            case 3 -> raw * 1.5;
         };
         double divisor = 2.0 + toughness * 0.25;
         double blocked = clamp(armor - raw / divisor, armor * 0.2, 20.0);
         raw *= 1.0 - blocked / 25.0;
         raw *= clamp(resistance, 0.0, 1.0);
         raw *= 1.0 - clamp(protection, 0.0, 20.0) / 25.0;
         return Math.max(0.0, raw);
      } else {
         return 0.0;
      }
   }

   public static boolean destroysBlock(Level level, Vec3 source, BlockPos target) {
      Objects.requireNonNull(level, "level");
      Objects.requireNonNull(source, "source");
      Objects.requireNonNull(target, "target");
      double dx = target.getX() + 0.5 - source.x;
      double dy = target.getY() + 0.5 - source.y;
      double dz = target.getZ() + 0.5 - source.z;
      double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
      if (length > 5.600000031789136) {
         return false;
      }

      if (length < 1.0E-7) {
         return true;
      }

      dx /= length;
      dy /= length;
      dz /= length;
      double x = source.x;
      double y = source.y;
      double z = source.z;
      float strength = 4.2F;
      MutableBlockPos cursor = new MutableBlockPos();

      while (strength > 0.0F) {
         cursor.set(Mth.floor(x), Mth.floor(y), Mth.floor(z));
         if (!level.isInWorldBounds(cursor)) {
            return false;
         }

         BlockState state = level.getBlockState(cursor);
         FluidState fluid = level.getFluidState(cursor);
         if (!state.isAir() || !fluid.isEmpty()) {
            float resistance = Math.max(state.getBlock().getExplosionResistance(), fluid.getExplosionResistance());
            strength -= (resistance + 0.3F) * 0.3F;
         }

         if (strength > 0.0F && cursor.equals(target)) {
            return true;
         }

         x += dx * 0.3F;
         y += dy * 0.3F;
         z += dz * 0.3F;
         strength -= 0.22500001F;
      }

      return false;
   }

   public static boolean safeForSelf(double selfDamage, double maxSelfDamage, double health, boolean invulnerable) {
      return invulnerable || selfDamage <= maxSelfDamage && selfDamage + 1.0 < health;
   }

   public static double selfDamage(Level level, Player player, Vec3 source) {
      Objects.requireNonNull(level, "level");
      Objects.requireNonNull(player, "player");
      Objects.requireNonNull(source, "source");
      return player.getAbilities().invulnerable
         ? 0.0
         : damage(
            player.distanceToSqr(source),
            exposure(level, source, player),
            player.getArmorValue(),
            player.getAttributeValue(Attributes.ARMOR_TOUGHNESS),
            resistanceFactor(player),
            protectionPoints(player),
            level.getDifficulty().getId()
         );
   }

   public static float resistanceFactor(LivingEntity entity) {
      MobEffectInstance resistance = Objects.requireNonNull(entity, "entity").getEffect(MobEffects.RESISTANCE);
      return resistance == null ? 1.0F : Math.max(0.0F, 1.0F - 0.2F * (resistance.getAmplifier() + 1));
   }

   public static int protectionPoints(Player player) {
      int points = 0;

      for (EquipmentSlot slot : ARMOR_SLOTS) {
         ItemStack stack = Objects.requireNonNull(player, "player").getItemBySlot(slot);
         if (!stack.isEmpty()) {
            for (Entry<Holder<Enchantment>> enchantment : stack.getEnchantments().entrySet()) {
               int level = enchantment.getIntValue();
               if (((Holder)enchantment.getKey()).is(Enchantments.PROTECTION)) {
                  points += level;
               } else if (((Holder)enchantment.getKey()).is(Enchantments.BLAST_PROTECTION)) {
                  points += level * 2;
               }
            }
         }
      }

      return Math.min(points, 20);
   }

   public static float exposure(Level level, Vec3 source, Entity entity) {
      return exposure(level, source, entity, null, null);
   }

   public static float exposureIgnoring(Level level, Vec3 source, Entity entity, BlockPos ignored) {
      return exposure(level, source, entity, ignored, null);
   }

   private static float exposure(Level level, Vec3 source, Entity entity, BlockPos ignored, BlockPos phantom) {
      AABB box = Objects.requireNonNull(entity, "entity").getBoundingBox();
      double stepX = 1.0 / (box.getXsize() * 2.0 + 1.0);
      double stepY = 1.0 / (box.getYsize() * 2.0 + 1.0);
      double stepZ = 1.0 / (box.getZsize() * 2.0 + 1.0);
      if (!(stepX < 0.0) && !(stepY < 0.0) && !(stepZ < 0.0)) {
         CollisionContext collision = CollisionContext.of(entity);
         ExplosionMath.ExposureRayContext ray = new ExplosionMath.ExposureRayContext(level, source, collision, ignored, phantom);
         double offsetX = (1.0 - Math.floor(1.0 / stepX) * stepX) * 0.5;
         double offsetZ = (1.0 - Math.floor(1.0 / stepZ) * stepZ) * 0.5;
         int visible = 0;
         int total = 0;

         for (double fx = 0.0; fx <= 1.0; fx += stepX) {
            for (double fy = 0.0; fy <= 1.0; fy += stepY) {
               for (double fz = 0.0; fz <= 1.0; fz += stepZ) {
                  Vec3 point = new Vec3(
                     Mth.lerp(fx, box.minX, box.maxX) + offsetX, Mth.lerp(fy, box.minY, box.maxY), Mth.lerp(fz, box.minZ, box.maxZ) + offsetZ
                  );
                  ray.start = point;
                  if (!(Boolean)BlockGetter.traverseBlocks(point, source, ray, ExplosionMath::clipExposureBlock, ExplosionMath::exposureRayMiss)) {
                     visible++;
                  }

                  total++;
               }
            }
         }

         return total == 0 ? 0.0F : (float)visible / total;
      } else {
         return 0.0F;
      }
   }

   public static float exposure(Level level, Vec3 source, Entity entity, BlockPos phantom) {
      return exposure(level, source, entity, null, phantom);
   }

   private static Boolean clipExposureBlock(ExplosionMath.ExposureRayContext ray, BlockPos pos) {
      VoxelShape shape = pos.equals(ray.ignored)
         ? Shapes.empty()
         : (pos.equals(ray.phantom) ? Shapes.block() : ray.level.getBlockState(pos).getCollisionShape(ray.level, pos, ray.collision));
      return shape.clip(ray.start, ray.source, pos) != null ? Boolean.TRUE : null;
   }

   private static Boolean exposureRayMiss(ExplosionMath.ExposureRayContext ignored) {
      return Boolean.FALSE;
   }

   private static double clamp(double value, double min, double max) {
      return Math.max(min, Math.min(max, value));
   }

   private static final class ExposureRayContext {
      private final Level level;
      private final Vec3 source;
      private final CollisionContext collision;
      private final BlockPos ignored;
      private final BlockPos phantom;
      private Vec3 start;

      private ExposureRayContext(Level level, Vec3 source, CollisionContext collision, BlockPos ignored, BlockPos phantom) {
         this.level = level;
         this.source = source;
         this.collision = collision;
         this.ignored = ignored;
         this.phantom = phantom;
      }
   }
}
