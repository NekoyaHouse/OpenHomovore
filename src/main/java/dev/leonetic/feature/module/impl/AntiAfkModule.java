package dev.leonetic.feature.module.impl;

import dev.leonetic.Homovore2Client;
import dev.leonetic.feature.module.Category;
import dev.leonetic.feature.module.Module;
import dev.leonetic.feature.setting.Setting;
import dev.leonetic.manager.RotationManager;
import dev.leonetic.util.InteractionUtil;
import dev.leonetic.util.network.NetworkThreadExecutor;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;

public final class AntiAfkModule extends Module {
   private static final long IDLE_NANOS = TimeUnit.MINUTES.toNanos(1L);
   private static final long SWING_NANOS = TimeUnit.SECONDS.toNanos(10L);
   private static final float SPIN_DEGREES_PER_TICK = 6.0F;
   private static final float ROTATION_EPSILON = 0.01F;
   private static final int ROTATION_PRIORITY = Integer.MIN_VALUE;
   public final Setting<Boolean> spin = this.bool("Spin", true).describe("Spin your player while Anti Afk is active.");
   private long lastActivityNanos;
   private long lastSwingNanos;
   private boolean afk;
   private boolean wasFocused;
   private boolean observingPlayer;
   private boolean spinning;
   private float expectedYaw;
   private float expectedPitch;
   private float spinYaw;
   private double mouseX;
   private double mouseY;

   public AntiAfkModule() {
      super("AntiAfk", Category.SAFETY, "Swings periodically after focus is lost or you are idle for one minute.");
   }

   @Override
   public void onEnable() {
      long now = System.nanoTime();
      this.lastActivityNanos = now;
      this.lastSwingNanos = now;
      this.afk = false;
      this.wasFocused = true;
      this.observingPlayer = false;
      this.spinning = false;
      this.mouseX = Double.NaN;
      this.mouseY = Double.NaN;
   }

   @Override
   public void onDisable() {
      this.afk = false;
      this.observingPlayer = false;
      this.spinning = false;
   }

   @Override
   public void onTick() {
      long now = System.nanoTime();
      boolean focused = mc.isWindowActive();
      LocalPlayer player = mc.player;
      if (player == null) {
         this.lastActivityNanos = now;
         this.lastSwingNanos = now;
         this.afk = false;
         this.wasFocused = focused;
         this.observingPlayer = false;
         this.spinning = false;
         this.rememberMouse();
      } else {
         boolean focusRegained = focused && !this.wasFocused;
         boolean cameraMoved = this.observingPlayer
            && (Math.abs(Mth.wrapDegrees(player.getYRot() - this.expectedYaw)) > 0.01F || Math.abs(player.getXRot() - this.expectedPitch) > 0.01F);
         boolean mouseMoved = !Double.isNaN(this.mouseX) && (mc.mouseHandler.xpos() != this.mouseX || mc.mouseHandler.ypos() != this.mouseY);
         if (focused && (focusRegained || cameraMoved || mouseMoved || this.hasGameplayInput())) {
            this.lastActivityNanos = now;
         }

         boolean nowAfk = !focused || now - this.lastActivityNanos >= IDLE_NANOS;
         if (nowAfk && !this.afk) {
            this.lastSwingNanos = now - SWING_NANOS;
         }

         this.afk = nowAfk;
         if (this.afk && now - this.lastSwingNanos >= SWING_NANOS) {
            this.lastSwingNanos = now;
            player.swing(InteractionHand.MAIN_HAND, false);
            if (NetworkThreadExecutor.isConnected()) {
               InteractionUtil.swing(InteractionHand.MAIN_HAND);
            }
         }

         if (this.afk && this.spin.getValue() && NetworkThreadExecutor.isConnected()) {
            if (!this.spinning) {
               this.spinYaw = Homovore2Client.rotations().serverRotation().yaw();
               this.spinning = true;
            }

            this.spinYaw = Mth.wrapDegrees(this.spinYaw + 6.0F);
            Homovore2Client.rotations().motion(new RotationManager.Angles(this.spinYaw, player.getXRot()), Integer.MIN_VALUE, null);
         } else {
            this.spinning = false;
         }

         this.expectedYaw = player.getYRot();
         this.expectedPitch = player.getXRot();
         this.observingPlayer = true;
         this.wasFocused = focused;
         this.rememberMouse();
      }
   }

   private boolean hasGameplayInput() {
      if (!mc.options.keyUp.isDown()
         && !mc.options.keyDown.isDown()
         && !mc.options.keyLeft.isDown()
         && !mc.options.keyRight.isDown()
         && !mc.options.keyJump.isDown()
         && !mc.options.keyShift.isDown()
         && !mc.options.keySprint.isDown()
         && !mc.options.keyAttack.isDown()
         && !mc.options.keyUse.isDown()
         && !mc.options.keyPickItem.isDown()
         && !mc.options.keyDrop.isDown()
         && !mc.options.keySwapOffhand.isDown()) {
         for (KeyMapping hotbarKey : mc.options.keyHotbarSlots) {
            if (hotbarKey.isDown()) {
               return true;
            }
         }

         return false;
      } else {
         return true;
      }
   }

   private void rememberMouse() {
      this.mouseX = mc.mouseHandler.xpos();
      this.mouseY = mc.mouseHandler.ypos();
   }
}
