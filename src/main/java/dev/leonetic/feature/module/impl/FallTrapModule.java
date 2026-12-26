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
import dev.leonetic.util.world.PlacementWorldSnapshot;
import java.awt.Color;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class FallTrapModule extends Module {
   private static final double TARGET_RANGE = 8.0;
   private static final double REACH = 5.0;
   private static final double MAX_SAMPLE_SPEED = 8.0;
   private static final double MAX_HORIZONTAL_SPEED = 0.1;
   private static final double MAX_FALL_SPEED = 0.35;
   private static final double MAX_RISE_SPEED = 0.05;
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
   private final Set<BlockPos> wanted = new LinkedHashSet<>(16);
   private final Set<BlockPos> owned = new HashSet<>(16);
   private final Map<BlockPos, Long> renderMap = new HashMap<>();
   private final Map<UUID, Vec3> velocities = new HashMap<>();
   private final Map<UUID, Vec3> previousPositions = new HashMap<>();

   public FallTrapModule() {
      super("FallTrap", Category.COMBAT, "Air-places obsidian under players digging down so they cannot get below ground.");
   }

   @Override
   public void onEnable() {
      this.resetTracking();
   }

   @Override
   public void onDisable() {
      this.releaseAll();
      this.resetTracking();
      this.renderMap.clear();
   }

   @Override
   public void onTick() {
      if (mc.player != null && mc.level != null && mc.gui.screen() == null && NetworkThreadExecutor.isConnected()) {
         InventorySnapshot inventory = InventoryUtil.snapshot();
         if (inventory.available() && !inventory.deadOrDying() && InventoryUtil.find(Items.OBSIDIAN, InventoryUtil.HOTBAR_SCOPE).found()) {
            List<Player> nearby = this.playersInRange();
            this.trackVelocities(nearby);
            this.plan(nearby, inventory.eyePosition());
            this.releaseUnwanted();
            if (!this.wanted.isEmpty()) {
               this.submit();
            }
         } else {
            this.releaseAll();
         }
      } else {
         this.releaseAll();
         this.resetTracking();
      }
   }

   @Override
   public void onRender3D(CameraRenderState camera, float partialTick) {
      if (!this.render.getValue()) {
         this.renderMap.clear();
      } else {
         long now = System.currentTimeMillis();

         for (BlockPos pos : this.wanted) {
            this.renderMap.put(pos, now);
         }

         this.renderMap
            .entrySet()
            .removeIf(
               entry -> {
                  if (BlockRender.expired(entry.getValue(), now, this.fadeTime.getValue())) {
                     return true;
                  }

                  BlockRender.cuboid(
                     entry.getKey(),
                     this.lineColor.getValue(),
                     this.sideColor.getValue(),
                     this.lineWidth.getValue().floatValue(),
                     BlockRender.alpha(entry.getValue(), now, this.fadeTime.getValue()),
                     this.throughWalls.getValue()
                  );
                  return false;
               }
            );
      }
   }

   private void plan(List<Player> nearby, Vec3 eye) {
      this.wanted.clear();
      PlacementWorldSnapshot.Snapshot world = PlacementWorldSnapshot.snapshot();

      for (Player target : nearby) {
         if (this.eligible(target)) {
            Vec3 feet = target.position();
            double halfWidth = target.getBbWidth() * 0.5;
            int minX = Mth.floor(feet.x - halfWidth);
            int maxX = Mth.floor(feet.x + halfWidth - 1.0E-6);
            int minZ = Mth.floor(feet.z - halfWidth);
            int maxZ = Mth.floor(feet.z + halfWidth - 1.0E-6);
            int y = Mth.floor(feet.y) - 1;

            for (int x = minX; x <= maxX; x++) {
               for (int z = minZ; z <= maxZ; z++) {
                  BlockPos pos = new BlockPos(x, y, z);
                  BlockState state = mc.level.getBlockState(pos);
                  if (state.canBeReplaced() && this.withinReach(eye, pos) && this.placeable(world, pos)) {
                     this.wanted.add(pos);
                  }
               }
            }
         }
      }
   }

   private boolean eligible(Player target) {
      if (!target.onGround() && !target.isFallFlying() && !target.isPassenger()) {
         Vec3 velocity = this.velocities.get(target.getUUID());
         if (velocity == null) {
            return false;
         } else {
            return !(Math.abs(velocity.x) > 0.1) && !(Math.abs(velocity.z) > 0.1) ? velocity.y >= -0.35 && velocity.y <= 0.05 : false;
         }
      } else {
         return false;
      }
   }

   private void trackVelocities(List<Player> nearby) {
      Set<UUID> live = new HashSet<>(nearby.size());

      for (Player player : nearby) {
         UUID id = player.getUUID();
         live.add(id);
         Vec3 position = player.position();
         Vec3 previous = this.previousPositions.put(id, position);
         if (previous != null) {
            Vec3 raw = position.subtract(previous);
            if (raw.length() > 8.0) {
               this.velocities.remove(id);
            } else {
               Vec3 filtered = this.velocities.get(id);
               this.velocities.put(id, filtered == null ? raw : filtered.scale(0.55).add(raw.scale(0.45)));
            }
         }
      }

      this.previousPositions.keySet().retainAll(live);
      this.velocities.keySet().retainAll(live);
   }

   private void resetTracking() {
      this.previousPositions.clear();
      this.velocities.clear();
   }

   private void submit() {
      PlacementManager.Options options = new PlacementManager.Options(true, false, true, false);

      for (BlockPos pos : this.wanted) {
         this.owned.add(pos);
         Homovore2Client.placements().enqueue(pos, null, Items.OBSIDIAN, options);
      }

      Homovore2Client.placements().flush();
   }

   private void releaseUnwanted() {
      Set<BlockPos> stale = new HashSet<>(this.owned);
      stale.removeAll(this.wanted);
      if (!stale.isEmpty()) {
         Homovore2Client.placements().dequeueIf(stale::contains);
         this.owned.removeAll(stale);
      }
   }

   private void releaseAll() {
      if (!this.owned.isEmpty()) {
         Set<BlockPos> released = Set.copyOf(this.owned);
         Homovore2Client.placements().dequeueIf(released::contains);
         this.owned.clear();
      }

      this.wanted.clear();
   }

   private boolean withinReach(Vec3 eye, BlockPos pos) {
      AABB box = new AABB(pos);
      double dx = Math.max(Math.max(box.minX - eye.x, eye.x - box.maxX), 0.0);
      double dy = Math.max(Math.max(box.minY - eye.y, eye.y - box.maxY), 0.0);
      double dz = Math.max(Math.max(box.minZ - eye.z, eye.z - box.maxZ), 0.0);
      return dx * dx + dy * dy + dz * dz <= 25.0;
   }

   private boolean placeable(PlacementWorldSnapshot.Snapshot world, BlockPos pos) {
      if (mc.level.isOutsideBuildHeight(pos)) {
         return false;
      } else {
         return mc.player.getBoundingBox().intersects(new AABB(pos)) ? false : !world.available() || !world.known(pos) || !world.entityCollision(pos);
      }
   }

   private List<Player> playersInRange() {
      double maxSq = 64.0;
      List<Player> players = new ArrayList<>();

      for (Player player : mc.level.players()) {
         if (player != mc.player
            && player.isAlive()
            && !player.isSpectator()
            && !Homovore2Client.friends().isFriend(player)
            && !(mc.player.distanceToSqr(player) > maxSq)) {
            players.add(player);
         }
      }

      players.sort(Comparator.comparingDouble(mc.player::distanceToSqr));
      return players;
   }
}
