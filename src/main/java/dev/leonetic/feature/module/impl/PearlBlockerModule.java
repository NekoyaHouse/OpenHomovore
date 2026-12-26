package dev.leonetic.feature.module.impl;

import dev.leonetic.Homovore2Client;
import dev.leonetic.feature.module.Category;
import dev.leonetic.feature.module.Module;
import dev.leonetic.feature.setting.Setting;
import dev.leonetic.manager.PlacementManager;
import dev.leonetic.render.BlockRender;
import dev.leonetic.util.inventory.InventorySnapshot;
import dev.leonetic.util.inventory.InventoryUtil;
import dev.leonetic.util.network.NetworkThreadExecutor;
import dev.leonetic.util.network.PacketLimiter;
import dev.leonetic.util.world.ExplosionMath;
import dev.leonetic.util.world.PlacementWorldSnapshot;
import java.awt.Color;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public final class PearlBlockerModule extends Module {
   private static final double AIR_DRAG = 0.99;
   private static final double WATER_DRAG = 0.8;
   private static final double WATER_STALL_SPEED = 0.015;
   private static final int HORIZON_TICKS = 60;
   private static final int MIN_LEAD_TICKS = 3;
   private static final int MIN_REMAINING_TICKS = 2;
   private static final int MIN_CRYSTAL_LEAD_TICKS = 2;
   private static final long CRYSTAL_GRACE_MILLIS = 400L;
   private static final long POP_TTL_MILLIS = 1000L;
   private static final double STRAIGHT_UP_PUSH = 0.5;
   private static final double SURVIVE_MARGIN = 1.0;
   private static final PlacementManager.Options OPTIONS = new PlacementManager.Options(true, false, false, false);
   public final Setting<Boolean> crystal = this.bool("Crystal", true)
      .describe("Pops a crystal under a passing pearl so the blast throws it up and away; obsidian is placed whenever the path has nothing to stand one on.");
   public final Setting<Double> maxSelfDamage = this.number("MaxSelfDamage", (double)3.0, (double)0.0, (double)36.0)
      .describe("Never sets off a crystal that would take more than this off us.")
      .visibleWhen(() -> this.crystal.getValue());
   public final Setting<Boolean> render = this.bool("Render", true).page("Render");
   public final Setting<Double> fadeTime = this.number("FadeTime", (double)0.5, (double)0.05, (double)2.0)
      .visibleWhen(() -> this.render.getValue())
      .page("Render");
   public final Setting<Color> sideColor = this.color("SideColor", 255, 0, 0, 44).visibleWhen(() -> this.render.getValue()).page("Render");
   public final Setting<Color> lineColor = this.color("LineColor", 255, 255, 255, 0).visibleWhen(() -> this.render.getValue()).page("Render");
   public final Setting<Double> lineWidth = this.number("LineWidth", (double)1.5, (double)0.1, (double)8.0)
      .visibleWhen(() -> this.render.getValue())
      .page("Render");
   public final Setting<Boolean> throughWalls = this.bool("ThroughWalls", true).visibleWhen(() -> this.render.getValue()).page("Render");
   private final Set<Integer> handled = ConcurrentHashMap.newKeySet();
   private final Map<Integer, Long> crystalClaims = new ConcurrentHashMap<>();
   private final Map<Integer, Long> popped = new ConcurrentHashMap<>();
   private final Map<BlockPos, Long> renderMap = new ConcurrentHashMap<>();

   public PearlBlockerModule() {
      super("PearlBlocker", Category.COMBAT, "Catches enemy pearls by placing obsidian in their flight path.");
   }

   @Override
   public void onEnable() {
      this.clearState();
   }

   @Override
   public void onDisable() {
      this.clearState();
   }

   private void clearState() {
      this.handled.clear();
      this.crystalClaims.clear();
      this.popped.clear();
      this.renderMap.clear();
   }

   @Override
   public void onTick() {
      if (mc.player != null && mc.level != null && NetworkThreadExecutor.isConnected()) {
         long now = System.currentTimeMillis();
         this.expireRenders(now);
         this.expirePops(now);
         this.expireCrystalClaims(now);
         this.forgetGonePearls();
         InventorySnapshot inventory = InventoryUtil.snapshot();
         if (inventory.available() && !inventory.deadOrDying()) {
            List<ThrownEnderpearl> pearls = this.enemyPearls();
            if (!pearls.isEmpty()) {
               if (this.crystal.getValue()) {
                  this.popCrystals(pearls, now);
               }

               boolean useObsidian = InventoryUtil.find(Items.OBSIDIAN, InventoryUtil.HOTBAR_SCOPE).found();
               boolean useCrystal = this.crystal.getValue() && InventoryUtil.find(Items.END_CRYSTAL, InventoryUtil.HOTBAR_SCOPE).found();
               if (useObsidian || useCrystal) {
                  List<PearlBlockerModule.Interception> interceptions = new ArrayList<>();

                  for (ThrownEnderpearl pearl : pearls) {
                     if (!this.handled.contains(pearl.getId())) {
                        PearlBlockerModule.Interception interception = this.findInterception(pearl, useCrystal, useObsidian);
                        if (interception != null) {
                           interceptions.add(interception);
                        }
                     }
                  }

                  if (!interceptions.isEmpty()) {
                     List<PearlBlockerModule.Interception> crystalReady = interceptions.stream()
                        .filter(interceptionx -> interceptionx.crystal() != null)
                        .toList();
                     if (!crystalReady.isEmpty()) {
                        this.answerWithCrystal(
                           crystalReady.stream().min(Comparator.comparingInt(interceptionx -> interceptionx.crystal().arrivalTicks())).orElseThrow(), now
                        );
                     } else {
                        List<PearlBlockerModule.Interception> blocks = new ArrayList<>(
                           interceptions.stream().filter(interceptionx -> interceptionx.pos() != null).toList()
                        );
                        if (!blocks.isEmpty()) {
                           blocks.sort(
                              Comparator.comparingInt(PearlBlockerModule.Interception::remainingTicks)
                                 .reversed()
                                 .thenComparingInt(PearlBlockerModule.Interception::arrivalTicks)
                                 .thenComparingInt(interceptionx -> interceptionx.pearl().tickCount)
                           );
                           this.placeBlock(blocks.getFirst(), now);
                        }
                     }
                  }
               }
            }
         }
      } else {
         this.handled.clear();
         this.crystalClaims.clear();
         this.popped.clear();
      }
   }

   private void placeBlock(PearlBlockerModule.Interception best, long now) {
      int pearlId = best.pearl().getId();
      if (this.handled.add(pearlId)) {
         BlockPos pos = best.pos();
         this.renderMap.put(pos, now);
         Homovore2Client.placements().place(pos, null, Items.OBSIDIAN, OPTIONS).thenAccept(sent -> {
            if (!Boolean.TRUE.equals(sent)) {
               this.handled.remove(pearlId);
               this.renderMap.remove(pos);
            }
         });
      }
   }

   private void answerWithCrystal(PearlBlockerModule.Interception best, long now) {
      int pearlId = best.pearl().getId();
      if (this.handled.add(pearlId)) {
         PearlBlockerModule.CrystalPlan plan = best.crystal();
         BlockPos cell = plan.cell();
         this.renderMap.put(cell, now);
         this.crystalClaims.put(pearlId, now + plan.arrivalTicks() * 50L + 400L);
         BlockHitResult hit = new BlockHitResult(crystalSource(cell), Direction.UP, cell.below(), false);
         Homovore2Client.placements().useItemOn(List.of(hit), Items.END_CRYSTAL, true).thenAccept(sent -> {
            if (sent == null || sent <= 0) {
               this.handled.remove(pearlId);
               this.crystalClaims.remove(pearlId);
               this.renderMap.remove(cell);
            }
         });
      }
   }

   private void popCrystals(List<ThrownEnderpearl> pearls, long now) {
      Vec3 eye = mc.player.getEyePosition();
      double breakReach = 3.0;
      List<Vec3[]> paths = pearls.stream().map(pearl -> path(pearl, 2)).toList();

      for (Entity entity : mc.level.entitiesForRendering()) {
         if (entity instanceof EndCrystal && !entity.isRemoved()) {
            int id = entity.getId();
            if (!this.popped.containsKey(id)) {
               AABB box = entity.getBoundingBox();
               if (!(distanceToBoxSqr(eye, box) > breakReach * breakReach)) {
                  AABB window = upperHalf(box);
                  Vec3 source = new Vec3(entity.getX(), box.minY, entity.getZ());

                  for (Vec3[] path : paths) {
                     Vec3 hit = entryPoint(window, path[0], path[1]);
                     if (hit == null) {
                        hit = entryPoint(window, path[1], path[2]);
                     }

                     if (hit != null && inBlastRange(source, hit) && this.blastsAway(source, hit)) {
                        if (this.survivable(source)) {
                           this.popped.put(id, now);
                           this.renderMap.put(BlockPos.containing(source).below(), now);
                           NetworkThreadExecutor.<Boolean>submit(context -> {
                              if (context.limits().remaining(PacketLimiter.Bucket.GLOBAL) < 2) {
                                 return false;
                              }

                              if (!context.attack(id)) {
                                 return false;
                              }

                              context.swing(InteractionHand.MAIN_HAND);
                              return true;
                           }).thenAccept(sent -> {
                              if (!Boolean.TRUE.equals(sent)) {
                                 this.popped.remove(id);
                              }
                           });
                        }
                        break;
                     }
                  }
               }
            }
         }
      }
   }

   private List<ThrownEnderpearl> enemyPearls() {
      List<ThrownEnderpearl> pearls = new ArrayList<>();

      for (Entity entity : mc.level.entitiesForRendering()) {
         if (entity instanceof ThrownEnderpearl pearl
            && !pearl.isRemoved()
            && this.isEnemyPearl(pearl)
            && (!pearl.isInWater() || !(pearl.getDeltaMovement().length() < 0.015))) {
            pearls.add(pearl);
         }
      }

      return pearls;
   }

   private boolean isEnemyPearl(ThrownEnderpearl pearl) {
      return pearl.getOwner() instanceof Player owner && owner != mc.player && !Homovore2Client.friends().isFriend(owner);
   }

   private PearlBlockerModule.Interception findInterception(ThrownEnderpearl pearl, boolean wantCrystal, boolean wantObsidian) {
      PlacementWorldSnapshot.Snapshot world = PlacementWorldSnapshot.snapshot();
      if (!world.available()) {
         return null;
      }

      Vec3 pos = pearl.position();
      Vec3 velocity = pearl.getDeltaMovement();
      double gravity = pearl.getGravity();
      boolean inWater = pearl.isInWater();
      BlockPos candidate = null;
      int candidateTick = 0;
      PearlBlockerModule.CrystalPlan crystalPlan = null;

      for (int tick = 0; tick < 60; tick++) {
         velocity = step(velocity, gravity, inWater);
         Vec3 next = pos.add(velocity);
         HitResult collision = this.findCollision(pearl, pos, next, tick == 0);
         Vec3 pathEnd = collision.getType() == Type.MISS ? next : collision.getLocation();
         int arrivalTicks = tick + 1;
         if (wantCrystal && crystalPlan == null && arrivalTicks >= 2 && collision.getType() == Type.MISS) {
            BlockPos cell = this.findCrystalCell(world, pos, next);
            if (cell != null) {
               crystalPlan = new PearlBlockerModule.CrystalPlan(cell, arrivalTicks);
            }
         }

         if (wantObsidian && candidate == null && arrivalTicks >= 3) {
            candidate = this.findPlacementCell(world, pos, pathEnd);
            if (candidate != null) {
               candidateTick = arrivalTicks;
            }
         }

         if (collision.getType() != Type.MISS) {
            int remainingTicks = arrivalTicks - candidateTick;
            if (candidate != null && remainingTicks >= 2) {
               return new PearlBlockerModule.Interception(pearl, candidate, candidateTick, remainingTicks, crystalPlan);
            }

            return crystalOnly(pearl, crystalPlan);
         }

         pos = next;
         inWater = mc.level.getFluidState(BlockPos.containing(pos)).is(FluidTags.WATER);
         if (pos.y < mc.level.getMinY() - 5) {
            return crystalOnly(pearl, crystalPlan);
         }
      }

      return crystalOnly(pearl, crystalPlan);
   }

   private static PearlBlockerModule.Interception crystalOnly(ThrownEnderpearl pearl, PearlBlockerModule.CrystalPlan crystalPlan) {
      return crystalPlan == null ? null : new PearlBlockerModule.Interception(pearl, null, 0, 0, crystalPlan);
   }

   private static Vec3 step(Vec3 velocity, double gravity, boolean inWater) {
      double drag = inWater ? 0.8 : 0.99;
      return new Vec3(velocity.x * drag, (velocity.y - gravity) * drag, velocity.z * drag);
   }

   private static Vec3[] path(ThrownEnderpearl pearl, int ticks) {
      Vec3[] points = new Vec3[ticks + 1];
      Vec3 pos = pearl.position();
      Vec3 velocity = pearl.getDeltaMovement();
      double gravity = pearl.getGravity();
      boolean inWater = pearl.isInWater();
      points[0] = pos;

      for (int tick = 1; tick <= ticks; tick++) {
         velocity = step(velocity, gravity, inWater);
         pos = pos.add(velocity);
         points[tick] = pos;
      }

      return points;
   }

   private HitResult findCollision(ThrownEnderpearl pearl, Vec3 from, Vec3 to, boolean includeEntities) {
      BlockHitResult blockHit = mc.level.clip(new ClipContext(from, to, Block.COLLIDER, Fluid.NONE, pearl));
      if (!includeEntities) {
         return blockHit;
      } else {
         AABB box = pearl.getBoundingBox().move(from.subtract(pearl.position()));
         EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(
            mc.level,
            pearl,
            from,
            to,
            box.expandTowards(to.subtract(from)).inflate(1.0),
            entity -> entity != pearl.getOwner() && entity.isAlive() && !entity.isSpectator() && entity.isPickable()
         );
         if (entityHit == null) {
            return blockHit;
         } else {
            return (HitResult)(blockHit.getType() != Type.MISS && !(from.distanceToSqr(entityHit.getLocation()) < from.distanceToSqr(blockHit.getLocation()))
               ? blockHit
               : entityHit);
         }
      }
   }

   private BlockPos findPlacementCell(PlacementWorldSnapshot.Snapshot world, Vec3 from, Vec3 to) {
      return (BlockPos)BlockGetter.traverseBlocks(from, to, this, (module, pos) -> {
         if (!this.fillable(world, pos)) {
            return null;
         } else {
            return !mc.level.getBlockState(pos.below()).getCollisionShape(mc.level, pos.below()).isEmpty() ? null : pos.immutable();
         }
      }, module -> null);
   }

   private boolean free(PlacementWorldSnapshot.Snapshot world, BlockPos pos) {
      return world.known(pos) && world.replaceable(pos) && !world.selfCollision(pos) && !world.entityCollision(pos);
   }

   private boolean fillable(PlacementWorldSnapshot.Snapshot world, BlockPos pos) {
      return !this.free(world, pos) ? false : world.withinPlaceReach(pos);
   }

   private BlockPos findCrystalCell(PlacementWorldSnapshot.Snapshot world, Vec3 from, Vec3 to) {
      return (BlockPos)BlockGetter.traverseBlocks(from, to, this, (module, pos) -> {
         BlockPos cell = pos.below();
         if (this.hasSupport(cell.below()) && this.canHostCrystal(world, cell)) {
            Vec3 source = crystalSource(cell);
            Vec3 hit = entryPoint(upperHalf(crystalBox(cell)), from, to);
            if (hit == null || !inBlastRange(source, hit) || !this.blastsAway(source, hit)) {
               return null;
            } else {
               return !this.survivable(source) ? null : cell.immutable();
            }
         } else {
            return null;
         }
      }, module -> null);
   }

   private boolean hasSupport(BlockPos base) {
      return mc.level.getBlockState(base).is(Blocks.OBSIDIAN) || mc.level.getBlockState(base).is(Blocks.BEDROCK);
   }

   private boolean canHostCrystal(PlacementWorldSnapshot.Snapshot world, BlockPos cell) {
      if (this.free(world, cell) && mc.level.getBlockState(cell).isAir()) {
         if (!mc.level
            .getEntities((Entity)null, new AABB(cell.getX(), cell.getY(), cell.getZ(), cell.getX() + 1.0, cell.getY() + 2.0, cell.getZ() + 1.0))
            .isEmpty()) {
            return false;
         }

         Vec3 eye = mc.player.getEyePosition();
         BlockPos support = cell.below();
         double placeReach = 4.5;
         if (distanceToBoxSqr(eye, new AABB(support.getX(), support.getY(), support.getZ(), support.getX() + 1.0, support.getY() + 1.0, support.getZ() + 1.0))
            > placeReach * placeReach) {
            return false;
         }

         double breakReach = 3.0;
         return distanceToBoxSqr(eye, crystalBox(cell)) <= breakReach * breakReach;
      } else {
         return false;
      }
   }

   private static AABB crystalBox(BlockPos cell) {
      return new AABB(cell.getX() - 0.5, cell.getY(), cell.getZ() - 0.5, cell.getX() + 1.5, cell.getY() + 2.0, cell.getZ() + 1.5);
   }

   private static Vec3 crystalSource(BlockPos cell) {
      return new Vec3(cell.getX() + 0.5, cell.getY(), cell.getZ() + 0.5);
   }

   private static AABB upperHalf(AABB box) {
      return new AABB(box.minX, (box.minY + box.maxY) * 0.5, box.minZ, box.maxX, box.maxY, box.maxZ);
   }

   private static Vec3 entryPoint(AABB box, Vec3 from, Vec3 to) {
      return box.contains(from) ? from : (Vec3)box.clip(from, to).orElse(null);
   }

   private static boolean inBlastRange(Vec3 source, Vec3 point) {
      return source.distanceToSqr(point) <= 144.0;
   }

   private boolean blastsAway(Vec3 source, Vec3 pearl) {
      double pushX = pearl.x - source.x;
      double pushZ = pearl.z - source.z;
      if (pushX * pushX + pushZ * pushZ < 0.25) {
         return true;
      }

      Vec3 self = mc.player.position();
      return pushX * (pearl.x - self.x) + pushZ * (pearl.z - self.z) >= 0.0;
   }

   private boolean survivable(Vec3 source) {
      double damage = ExplosionMath.selfDamage(mc.level, mc.player, source);
      return damage <= this.maxSelfDamage.getValue() && damage + 1.0 < mc.player.getHealth() + mc.player.getAbsorptionAmount();
   }

   private static double distanceToBoxSqr(Vec3 point, AABB box) {
      double dx = Math.max(Math.max(box.minX - point.x, 0.0), point.x - box.maxX);
      double dy = Math.max(Math.max(box.minY - point.y, 0.0), point.y - box.maxY);
      double dz = Math.max(Math.max(box.minZ - point.z, 0.0), point.z - box.maxZ);
      return dx * dx + dy * dy + dz * dz;
   }

   private void forgetGonePearls() {
      this.handled.removeIf(this::gone);
      this.crystalClaims.keySet().removeIf(this::gone);
   }

   private boolean gone(int id) {
      Entity entity = mc.level.getEntity(id);
      return entity == null || entity.isRemoved();
   }

   private void expireCrystalClaims(long now) {
      this.crystalClaims.entrySet().removeIf(entry -> {
         if (now < entry.getValue()) {
            return false;
         }

         this.handled.remove(entry.getKey());
         return true;
      });
   }

   private void expirePops(long now) {
      this.popped.entrySet().removeIf(entry -> now - entry.getValue() > 1000L || this.gone(entry.getKey()));
   }

   private void expireRenders(long now) {
      this.renderMap.values().removeIf(placed -> BlockRender.expired(placed, now, this.fadeTime.getValue()));
   }

   @Override
   public void onRender3D(CameraRenderState camera, float partialTick) {
      if (this.render.getValue() && !this.renderMap.isEmpty()) {
         long now = System.currentTimeMillis();

         for (Entry<BlockPos, Long> entry : this.renderMap.entrySet()) {
            if (!BlockRender.expired(entry.getValue(), now, this.fadeTime.getValue())) {
               BlockRender.cuboid(
                  entry.getKey(),
                  this.lineColor.getValue(),
                  this.sideColor.getValue(),
                  this.lineWidth.getValue().floatValue(),
                  BlockRender.alpha(entry.getValue(), now, this.fadeTime.getValue()),
                  this.throughWalls.getValue()
               );
            }
         }
      }
   }

   private record CrystalPlan(BlockPos cell, int arrivalTicks) {
   }

   private record Interception(ThrownEnderpearl pearl, BlockPos pos, int arrivalTicks, int remainingTicks, PearlBlockerModule.CrystalPlan crystal) {
   }
}
