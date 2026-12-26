package dev.leonetic.util;

import baritone.api.BaritoneAPI;
import baritone.api.IBaritone;
import baritone.api.pathing.goals.GoalBlock;
import baritone.api.process.IBaritoneProcess;
import baritone.api.process.PathingCommand;
import baritone.api.process.PathingCommandType;
import net.minecraft.core.BlockPos;

final class BaritoneBridge {
   private static BaritoneBridge.PauseProcess pauseProcess;

   private BaritoneBridge() {
   }

   static void setPaused(boolean paused) {
      if (pauseProcess == null) {
         if (!paused) {
            return;
         }

         pauseProcess = new BaritoneBridge.PauseProcess();
         BaritoneAPI.getProvider().getPrimaryBaritone().getPathingControlManager().registerProcess(pauseProcess);
      }

      pauseProcess.paused = paused;
   }

   static boolean isPaused() {
      return pauseProcess != null && pauseProcess.paused;
   }

   static boolean isPathing() {
      IBaritone baritone = BaritoneAPI.getProvider().getPrimaryBaritone();
      return baritone.getCustomGoalProcess().getGoal() != null || baritone.getPathingBehavior().isPathing();
   }

   static void pathTo(BlockPos pos) {
      BaritoneAPI.getProvider().getPrimaryBaritone().getCustomGoalProcess().setGoalAndPath(new GoalBlock(pos));
   }

   static void clearGoal() {
      IBaritone baritone = BaritoneAPI.getProvider().getPrimaryBaritone();
      if (baritone.getElytraProcess().currentDestination() == null) {
         baritone.getCustomGoalProcess().setGoal(null);
         baritone.getPathingBehavior().cancelEverything();
      }
   }

   private static final class PauseProcess implements IBaritoneProcess {
      private boolean paused;

      public boolean isActive() {
         return this.paused;
      }

      public PathingCommand onTick(boolean calcFailed, boolean isSafeToCancel) {
         BaritoneAPI.getProvider().getPrimaryBaritone().getInputOverrideHandler().clearAllKeys();
         return new PathingCommand(null, PathingCommandType.REQUEST_PAUSE);
      }

      public boolean isTemporary() {
         return true;
      }

      public void onLostControl() {
      }

      public double priority() {
         return 0.0;
      }

      public String displayName0() {
         return "Homovore";
      }
   }
}
