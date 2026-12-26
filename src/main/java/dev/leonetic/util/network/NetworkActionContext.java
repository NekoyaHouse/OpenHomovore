package dev.leonetic.util.network;

import dev.leonetic.manager.PlacementManager;
import dev.leonetic.util.inventory.InventorySnapshot;
import dev.leonetic.util.inventory.InventoryUtil;
import dev.leonetic.util.inventory.SlotManager;
import dev.leonetic.util.inventory.SwapManager;
import dev.leonetic.util.world.PlacementWorldSnapshot;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.Connection;
import net.minecraft.network.HashedStack;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class NetworkActionContext {
   private final NetworkThreadExecutor.Session session;
   private int lastUseSequence = -1;

   NetworkActionContext(NetworkThreadExecutor.Session session) {
      this.session = session;
   }

   public Connection connection() {
      return this.session.connection();
   }

   public SlotManager slots() {
      return this.session.slotManager();
   }

   public SwapManager swaps() {
      return this.session.swapManager();
   }

   public PlacementManager.SessionState placements() {
      return this.session.placementManager();
   }

   public PacketLimiter limits() {
      return this.session.limiter();
   }

   public int nextSequence() {
      this.requireNetworkThread();
      return this.session.nextSequence();
   }

   public void schedule(NetworkAction action, long delayNanos) {
      this.requireNetworkThread();
      this.session.schedule(Objects.requireNonNull(action, "action"), delayNanos);
   }

   public boolean awaitingPositionConfirmation() {
      this.requireNetworkThread();
      return this.session.awaitingPositionConfirmation();
   }

   public int lastUseSequence() {
      this.requireNetworkThread();
      return this.lastUseSequence;
   }

   public HashedStack hashStack(ItemStack stack) {
      this.requireNetworkThread();
      this.session.ensureOpen();
      return this.session.hashStack(Objects.requireNonNull(stack, "stack"));
   }

   public void send(Packet<?> packet) {
      this.requireNetworkThread();
      this.session.ensureOpen();
      this.connection().send(Objects.requireNonNull(packet, "packet"));
   }

   public boolean swing(InteractionHand hand) {
      Objects.requireNonNull(hand, "hand");
      if (!this.limits().canSend(PacketLimiter.Bucket.GLOBAL)) {
         return false;
      }

      this.send(new ServerboundSwingPacket(hand));
      return true;
   }

   public boolean useItem(InteractionHand hand, float yaw, float pitch) {
      return this.useItem(hand, yaw, pitch, null);
   }

   public boolean useItem(InteractionHand hand, float yaw, float pitch, Object owner) {
      Objects.requireNonNull(hand, "hand");
      if (!this.limits().canSend(PacketLimiter.Bucket.USE_ITEM, 1, owner)) {
         return false;
      }

      int sequence = this.nextSequence();
      this.lastUseSequence = sequence;
      this.send(new ServerboundUseItemPacket(hand, sequence, yaw, pitch));
      return true;
   }

   public boolean useItem(InteractionHand hand) {
      InventorySnapshot snapshot = InventoryUtil.snapshot();
      return this.useItem(hand, snapshot.yaw(), snapshot.pitch());
   }

   public boolean useItemOn(InteractionHand hand, BlockHitResult hit) {
      Objects.requireNonNull(hand, "hand");
      Objects.requireNonNull(hit, "hit");
      if (this.correctionWouldInvalidate(hit)) {
         return false;
      }

      if (!this.limits().canSend(PacketLimiter.Bucket.USE_ITEM)) {
         return false;
      }

      this.sendUseItemOn(hand, hit);
      return true;
   }

   public boolean place(InteractionHand hand, BlockHitResult hit, boolean swing) {
      Objects.requireNonNull(hand, "hand");
      Objects.requireNonNull(hit, "hit");
      if (this.correctionWouldInvalidate(hit)) {
         return false;
      }

      if (!this.limits().canSend(PacketLimiter.Bucket.USE_ITEM)) {
         return false;
      }

      if (swing && this.limits().remaining(PacketLimiter.Bucket.GLOBAL) < 2) {
         return false;
      }

      this.sendUseItemOn(hand, hit);
      if (swing) {
         this.send(new ServerboundSwingPacket(hand));
      }

      return true;
   }

   public boolean placeBurst(InteractionHand hand, BlockHitResult hit, boolean swing) {
      return this.placeBurst(hand, hit, swing, false);
   }

   public boolean placeBurst(InteractionHand hand, BlockHitResult hit, boolean swing, boolean extendedReach) {
      Objects.requireNonNull(hand, "hand");
      Objects.requireNonNull(hit, "hit");
      if (this.correctionWouldInvalidate(hit)) {
         return false;
      }

      if (!validPlacementHit(hit, extendedReach)) {
         return false;
      }

      if (!this.limits().canSend(PacketLimiter.Bucket.USE_ITEM)) {
         return false;
      }

      if (swing && this.limits().remaining(PacketLimiter.Bucket.GLOBAL) < 2) {
         return false;
      }

      this.sendUseItemOn(hand, hit);
      if (swing) {
         this.send(new ServerboundSwingPacket(hand));
      }

      return true;
   }

   public boolean attack(int entityId) {
      if (!this.limits().canSend(PacketLimiter.Bucket.GLOBAL)) {
         return false;
      }

      if (!this.limits().canAttack(entityId)) {
         return false;
      }

      this.send(new ServerboundAttackPacket(entityId));
      this.limits().recordInteract(entityId, false, null);
      return true;
   }

   public boolean interact(int entityId, InteractionHand hand, Vec3 location, boolean secondaryAction) {
      Objects.requireNonNull(hand, "hand");
      Objects.requireNonNull(location, "location");
      if (!this.limits().canSend(PacketLimiter.Bucket.GLOBAL)) {
         return false;
      }

      if (!this.limits().canInteract(entityId, secondaryAction, location)) {
         return false;
      }

      this.send(new ServerboundInteractPacket(entityId, hand, location, secondaryAction));
      this.limits().recordInteract(entityId, secondaryAction, location);
      return true;
   }

   public boolean playerAction(Action action, BlockPos pos, Direction direction) {
      Objects.requireNonNull(action, "action");
      Objects.requireNonNull(pos, "pos");
      Objects.requireNonNull(direction, "direction");
      PacketLimiter.Bucket bucket = action == Action.SWAP_ITEM_WITH_OFFHAND ? PacketLimiter.Bucket.OFFHAND : PacketLimiter.Bucket.GLOBAL;
      if (!this.limits().canSend(bucket)) {
         return false;
      }

      if (isDig(action) && !this.limits().canBreak(pos, direction)) {
         return false;
      }

      this.sendPlayerAction(action, pos, direction);
      return true;
   }

   public boolean breakBlock(BlockPos pos, Direction direction, boolean swing) {
      Objects.requireNonNull(pos, "pos");
      Objects.requireNonNull(direction, "direction");
      if (this.limits().remaining(PacketLimiter.Bucket.GLOBAL) < (swing ? 3 : 2)) {
         return false;
      }

      if (!this.limits().canBreak(pos, direction)) {
         return false;
      }

      this.sendPlayerAction(Action.START_DESTROY_BLOCK, pos, direction);
      this.sendPlayerAction(Action.STOP_DESTROY_BLOCK, pos, direction);
      if (swing) {
         this.send(new ServerboundSwingPacket(InteractionHand.MAIN_HAND));
      }

      return true;
   }

   public boolean startInstantBreak(BlockPos pos, Direction direction, boolean swing) {
      Objects.requireNonNull(pos, "pos");
      Objects.requireNonNull(direction, "direction");
      int cost = swing ? 2 : 1;
      if (this.limits().remaining(PacketLimiter.Bucket.GLOBAL) < cost) {
         return false;
      }

      if (!this.limits().canBreak(pos, direction)) {
         return false;
      }

      this.sendPlayerAction(Action.START_DESTROY_BLOCK, pos, direction);
      if (swing) {
         this.send(new ServerboundSwingPacket(InteractionHand.MAIN_HAND));
      }

      return true;
   }

   public boolean startGrimBreak(BlockPos target, Direction targetDirection, BlockPos decoy, Direction decoyDirection, boolean swing) {
      Objects.requireNonNull(decoy, "decoy");
      Objects.requireNonNull(target, "target");
      Objects.requireNonNull(targetDirection, "targetDirection");
      Objects.requireNonNull(decoyDirection, "decoyDirection");
      if (decoy.equals(target)) {
         return false;
      }

      int cost = swing ? 3 : 2;
      if (this.limits().remaining(PacketLimiter.Bucket.GLOBAL) < cost) {
         return false;
      }

      if (!this.limits().canBreak(target, targetDirection)) {
         return false;
      }

      this.sendPlayerAction(Action.START_DESTROY_BLOCK, target, targetDirection);
      this.sendPlayerActionUntracked(Action.START_DESTROY_BLOCK, decoy, decoyDirection);
      if (swing) {
         this.send(new ServerboundSwingPacket(InteractionHand.MAIN_HAND));
      }

      return true;
   }

   public boolean releaseUsingItem() {
      return this.playerAction(Action.RELEASE_USE_ITEM, BlockPos.ZERO, Direction.DOWN);
   }

   public void requireNetworkThread() {
      if (!this.session.inEventLoop()) {
         throw new IllegalStateException("Game action must run on the active connection's network thread");
      }
   }

   private void sendUseItemOn(InteractionHand hand, BlockHitResult hit) {
      int sequence = this.nextSequence();
      this.lastUseSequence = sequence;
      this.send(new ServerboundUseItemOnPacket(hand, hit, sequence));
   }

   private boolean correctionWouldInvalidate(BlockHitResult hit) {
      if (!this.session.awaitingPositionConfirmation()) {
         return false;
      }

      Vec3 target = this.session.pendingTeleportPosition();
      if (target == null) {
         return true;
      }

      PlacementWorldSnapshot.Snapshot world = PlacementWorldSnapshot.snapshot();
      if (!world.available()) {
         return true;
      }

      BlockPos clicked = hit.getBlockPos();
      double eyeY = target.y + (world.eyeY() - world.feetY());
      double dx = Math.max(Math.max(clicked.getX() - target.x, target.x - (clicked.getX() + 1.0)), 0.0);
      double dy = Math.max(Math.max(clicked.getY() - eyeY, eyeY - (clicked.getY() + 1.0)), 0.0);
      double dz = Math.max(Math.max(clicked.getZ() - target.z, target.z - (clicked.getZ() + 1.0)), 0.0);
      double reach = 4.5;
      return dx * dx + dy * dy + dz * dz > reach * reach;
   }

   private static boolean validPlacementHit(BlockHitResult hit, boolean extendedReach) {
      PlacementWorldSnapshot.Snapshot world = PlacementWorldSnapshot.snapshot();
      BlockPos clicked = hit.getBlockPos();
      Vec3 location = hit.getLocation();
      if (world.available() && world.known(clicked)) {
         double offsetX = Math.abs(location.x - (clicked.getX() + 0.5));
         double offsetY = Math.abs(location.y - (clicked.getY() + 0.5));
         double offsetZ = Math.abs(location.z - (clicked.getZ() + 0.5));
         if (!Double.isFinite(location.x)
            || !Double.isFinite(location.y)
            || !Double.isFinite(location.z)
            || offsetX > 1.0000001
            || offsetY > 1.0000001
            || offsetZ > 1.0000001) {
            return false;
         } else {
            return extendedReach ? true : world.withinPlaceReach(clicked);
         }
      } else {
         return false;
      }
   }

   private void sendPlayerAction(Action action, BlockPos pos, Direction direction) {
      BlockPos immutable = pos.immutable();
      this.send(new ServerboundPlayerActionPacket(action, immutable, direction, this.nextSequence()));
      if (isDig(action)) {
         this.limits().recordBreak(immutable, direction);
      }
   }

   private void sendPlayerActionUntracked(Action action, BlockPos pos, Direction direction) {
      this.send(new ServerboundPlayerActionPacket(action, pos.immutable(), direction, this.nextSequence()));
   }

   private static boolean isDig(Action action) {
      return action == Action.START_DESTROY_BLOCK || action == Action.STOP_DESTROY_BLOCK;
   }
}
