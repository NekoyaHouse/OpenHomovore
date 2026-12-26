package dev.leonetic.feature.module.impl;

import dev.leonetic.Homovore2Client;
import dev.leonetic.event.impl.PlayerInputEvent;
import dev.leonetic.event.system.Subscribe;
import dev.leonetic.feature.module.Category;
import dev.leonetic.feature.module.Module;
import dev.leonetic.feature.module.ModuleManager;
import dev.leonetic.feature.setting.Setting;
import dev.leonetic.mixin.ClientInputAccessor;
import dev.leonetic.util.BaritoneSupport;
import dev.leonetic.util.ChatUtil;
import dev.leonetic.util.inventory.InventorySnapshot;
import dev.leonetic.util.inventory.InventoryUtil;
import dev.leonetic.util.inventory.Result;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket.Action;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

public final class BounceModule extends Module {
   public final Setting<Boolean> lockYaw = this.bool("SnapYaw", true);
   public final Setting<Boolean> freeLook = this.bool("FreeLook", true);
   public final Setting<Boolean> obstaclePasser = this.bool("ObstaclePasser", true);
   public final Setting<Boolean> debug = this.bool("Debug", false);
   private static final float PITCH = 89.5F;
   private static final float MOUSE_SENSITIVITY = 0.15F;
   private static final double REALIGN_DISTANCE = 10.0;
   private static final double MAX_REALIGN_DISTANCE = 80.0;
   private static final double STAGING_ARRIVAL_DISTANCE_SQ = 500.0;
   private static final double SPAWN_GUARD_DISTANCE_SQ = 10000.0;
   private static final double PROGRESS_DISTANCE_SQ = 25.0;
   private static final int STUCK_TICKS = 50;
   private boolean gliding;
   private float travelYaw;
   private int travelY;
   private Vec3 travelOrigin = Vec3.ZERO;
   private float cameraYaw;
   private float cameraPitch;
   private boolean paused;
   private BlockPos stagingGoal;
   private Vec3 lastProgressPos = Vec3.ZERO;
   private int stuckTicks;
   private boolean woreElytraOnEnable;
   private boolean weEquipped;
   private int stowedSlot = -1;

   public BounceModule() {
      super("ElytraBounce", Category.MOVEMENT, "Elytra bounce travel.");
      this.obstaclePasser.onChange(this::warnWithoutBaritone);
   }

   private void warnWithoutBaritone() {
      if (this.obstaclePasser.getValue() && !BaritoneSupport.isAvailable()) {
         ChatUtil.send("{red}ObstaclePasser does nothing without Baritone installed.");
      }
   }

   @Override
   public void onEnable() {
      LocalPlayer player = mc.player;
      this.warnWithoutBaritone();
      this.gliding = false;
      this.paused = false;
      this.stagingGoal = null;
      this.stuckTicks = 0;
      this.woreElytraOnEnable = player != null && player.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA);
      this.weEquipped = false;
      this.stowedSlot = -1;
      if (player != null) {
         if (!this.woreElytraOnEnable) {
            this.equipElytra();
         }

         this.cameraYaw = player.getYRot();
         this.cameraPitch = player.getXRot();
         this.lastProgressPos = player.position();
         this.travelYaw = Math.round(player.getYRot() / 45.0F) * 45.0F;
         this.travelY = player.getBlockY();
         this.travelOrigin = new Vec3(player.getBlockX() + 0.5, 0.0, player.getBlockZ() + 0.5);
      }
   }

   @Override
   public void onDisable() {
      this.stagingGoal = null;
      this.restoreChestplate();
      BaritoneSupport.clearGoal();
   }

   private void equipElytra() {
      Result elytra = InventoryUtil.find(Items.ELYTRA, InventoryUtil.MAIN_INVENTORY_SCOPE);
      if (elytra.found() && InventoryUtil.swapWithEquipment(elytra.slot(), EquipmentSlot.CHEST)) {
         this.stowedSlot = elytra.slot();
         this.weEquipped = true;
      }
   }

   private void restoreChestplate() {
      if (this.weEquipped) {
         this.weEquipped = false;
         if (mc.player != null && mc.player.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA)) {
            int slot = this.restoreSlot();
            this.stowedSlot = -1;
            if (slot >= 0) {
               InventoryUtil.swapWithEquipment(slot, EquipmentSlot.CHEST);
            }
         } else {
            this.stowedSlot = -1;
         }
      }
   }

   private int restoreSlot() {
      InventorySnapshot snapshot = InventoryUtil.snapshot();
      if (!snapshot.available()) {
         return -1;
      }

      if (this.stowedSlot >= 0 && this.stowedSlot < 36) {
         ItemStack stowed = snapshot.item(this.stowedSlot);
         if (stowed.isEmpty() || isChestplate(stowed)) {
            return this.stowedSlot;
         }
      }

      Result chestplate = InventoryUtil.find(BounceModule::isChestplate, InventoryUtil.MAIN_INVENTORY_SCOPE);
      return chestplate.found() ? chestplate.slot() : -1;
   }

   private static boolean isChestplate(ItemStack stack) {
      if (stack.is(Items.ELYTRA)) {
         return false;
      }

      Equippable equippable = (Equippable)stack.get(DataComponents.EQUIPPABLE);
      return equippable != null && equippable.slot() == EquipmentSlot.CHEST;
   }

   public boolean isFlying() {
      return this.isEligible() && !this.paused;
   }

   private boolean isEligible() {
      LocalPlayer player = mc.player;
      return this.isEnabled() && player != null && !player.getAbilities().mayfly && player.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA);
   }

   public boolean isSpoofingGlide() {
      return this.isFlying() && this.gliding;
   }

   @Subscribe
   public void onPlayerInput(PlayerInputEvent event) {
      LocalPlayer player = mc.player;
      if (player != null) {
         if (!this.woreElytraOnEnable && !this.weEquipped && !player.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA)) {
            this.equipElytra();
         }

         if (this.isEligible()) {
            this.updateObstaclePasser(player);
            if (this.paused) {
               this.gliding = false;
            } else {
               Homovore2Client.rotations().lock();
               player.setSprinting(true);
               this.aim(player);
               if (player.onGround()) {
                  player.jumpFromGround();
                  this.gliding = false;
               }

               if (!this.gliding && !player.isFallFlying() && !player.onGround()) {
                  this.gliding = true;
                  player.connection.send(new ServerboundPlayerCommandPacket(player, Action.START_FALL_FLYING));
               }
            }
         }
      }
   }

   private void aim(LocalPlayer player) {
      if (this.lockYaw.getValue()) {
         player.setYRot(this.travelYaw);
         player.setYHeadRot(this.travelYaw);
      }

      player.setXRot(89.5F);
   }

   private void updateObstaclePasser(LocalPlayer player) {
      if (this.obstaclePasser.getValue() && BaritoneSupport.isAvailable()) {
         if (this.stagingGoal != null) {
            if (!(player.blockPosition().distSqr(this.stagingGoal) < 500.0)) {
               this.setPaused(true, "walking to staging goal");
               return;
            }

            this.stagingGoal = null;
            BaritoneSupport.clearGoal();
         }

         if (BaritoneSupport.isPathing()) {
            this.setPaused(true, "Baritone pathing");
         } else {
            this.updateProgress(player);
            String reason = this.offTrackReason(player);
            if (reason == null) {
               this.setPaused(false, "on track");
            } else {
               this.setPaused(true, reason);
               this.stuckTicks = 0;
               this.lastProgressPos = player.position();
               this.pathBackToHighway(player);
            }
         }
      } else {
         this.setPaused(false, "passer off");
      }
   }

   private void setPaused(boolean value, String reason) {
      if (this.paused != value) {
         this.debug((value ? "Handing over to Baritone: " : "Taking the player back: ") + reason);
      }

      this.paused = value;
   }

   private void debug(String message) {
      if (this.debug.getValue()) {
         ChatUtil.send("%s", message);
      }
   }

   private void updateProgress(LocalPlayer player) {
      if (player.position().distanceToSqr(this.lastProgressPos) < 25.0) {
         this.stuckTicks++;
      } else {
         this.stuckTicks = 0;
         this.lastProgressPos = player.position();
      }
   }

   private String offTrackReason(LocalPlayer player) {
      if (player.position().horizontalDistanceSqr() < 10000.0) {
         return null;
      } else if (player.getY() < this.travelY || player.getY() > this.travelY + 2) {
         return "off the highway floor";
      } else if (player.horizontalCollision && !player.minorHorizontalCollision) {
         return "hit something";
      } else {
         return this.stuckTicks > 50 ? "going nowhere" : null;
      }
   }

   private void pathBackToHighway(LocalPlayer player) {
      Level level = player.level();
      Vec3 axis = yawToDirection(this.travelYaw);
      double travelled = player.position().subtract(this.travelOrigin).multiply(1.0, 0.0, 1.0).dot(axis);
      BlockPos furthestLoaded = null;

      for (double ahead = 10.0; ahead <= 80.0; ahead++) {
         Vec3 pos = this.travelOrigin.add(axis.scale(travelled + ahead));
         BlockPos goal = BlockPos.containing(pos.x, this.travelY, pos.z);
         if (!level.isLoaded(goal)) {
            break;
         }

         furthestLoaded = goal;
         if (this.isLandable(level, goal)) {
            this.debug("Goal " + goal.toShortString() + ", " + (int)ahead + " ahead");
            BaritoneSupport.pathTo(goal);
            return;
         }
      }

      if (furthestLoaded != null && player.blockPosition().distSqr(furthestLoaded) > 500.0) {
         this.debug("Staging goal " + furthestLoaded.toShortString());
         this.stagingGoal = furthestLoaded;
         BaritoneSupport.pathTo(furthestLoaded);
      } else {
         this.debug("Nothing to path to; carrying on bouncing");
         this.setPaused(false, "no goal ahead");
      }
   }

   private boolean isLandable(Level level, BlockPos pos) {
      BlockPos below = pos.below();
      return level.getBlockState(pos).isAir()
         && !level.getBlockState(pos).is(Blocks.NETHER_PORTAL)
         && level.getBlockState(below).isFaceSturdy(level, below, Direction.UP);
   }

   private static Vec3 yawToDirection(double yaw) {
      double radians = Math.toRadians(yaw);
      return new Vec3(-Math.sin(radians), 0.0, Math.cos(radians));
   }

   public static void suppressMovementInput(LocalPlayer player) {
      BounceModule bounce = get();
      if (bounce != null && bounce.isFlying()) {
         Input real = player.input.keyPresses;
         player.input.keyPresses = new Input(false, false, false, false, real.jump(), real.shift(), real.sprint());
         ((ClientInputAccessor)player.input).homovore$setMoveVector(Vec2.ZERO);
      }
   }

   public boolean isFreeLooking() {
      return this.isFlying() && this.freeLook.getValue();
   }

   public void turnCamera(double yRotDelta, double xRotDelta) {
      this.cameraYaw += (float)yRotDelta * 0.15F;
      this.cameraPitch = Mth.clamp(this.cameraPitch + (float)xRotDelta * 0.15F, -90.0F, 90.0F);
   }

   public float getCameraYaw() {
      return this.cameraYaw;
   }

   public float getCameraPitch() {
      return this.cameraPitch;
   }

   public static BounceModule get() {
      ModuleManager modules = Homovore2Client.modules();
      return modules == null ? null : modules.get(BounceModule.class);
   }

   public static BounceModule flying() {
      BounceModule bounce = get();
      return bounce != null && bounce.isFlying() ? bounce : null;
   }

   public static BounceModule freeLooking() {
      BounceModule bounce = get();
      return bounce != null && bounce.isFreeLooking() ? bounce : null;
   }

   public static boolean isSpoofingGlideNow() {
      BounceModule bounce = get();
      return bounce != null && bounce.isSpoofingGlide();
   }
}
