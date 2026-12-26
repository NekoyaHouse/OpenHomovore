package dev.leonetic.util.network;

import dev.leonetic.Homovore2;
import dev.leonetic.Homovore2Client;
import dev.leonetic.manager.PlacementManager;
import dev.leonetic.util.inventory.SlotManager;
import dev.leonetic.util.inventory.SwapManager;
import io.netty.channel.EventLoop;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.Connection;
import net.minecraft.network.HashedStack;
import net.minecraft.network.HashedPatchMap.HashGenerator;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

public final class NetworkThreadExecutor {
   private static final long TELEPORT_CONFIRMATION_DEADLINE_NANOS = 200000000L;
   private static final AtomicReference<NetworkThreadExecutor.Session> CURRENT = new AtomicReference<>();

   private NetworkThreadExecutor() {
      throw new AssertionError();
   }

   public static void bind(ClientPacketListener listener) {
      Objects.requireNonNull(listener, "listener");
      NetworkThreadExecutor.Session replacement = new NetworkThreadExecutor.Session(listener);
      NetworkThreadExecutor.Session previous = CURRENT.getAndSet(replacement);
      if (previous != null) {
         previous.close();
      }
   }

   public static void unbind(ClientPacketListener listener) {
      if (listener != null) {
         NetworkThreadExecutor.Session session = CURRENT.get();
         if (session != null && session.connection() == listener.getConnection() && CURRENT.compareAndSet(session, null)) {
            session.close();
         }
      }
   }

   public static boolean isConnected() {
      NetworkThreadExecutor.Session session = CURRENT.get();
      return session != null && session.isOpen();
   }

   public static boolean isNetworkThread() {
      NetworkThreadExecutor.Session session = CURRENT.get();
      return session != null && session.inEventLoop();
   }

   public static boolean isActiveConnection(Connection connection) {
      NetworkThreadExecutor.Session session = CURRENT.get();
      return session != null && session.connection() == connection && session.isOpen();
   }

   public static SlotManager slots() {
      NetworkThreadExecutor.Session session = requireSession();
      return session.slotManager();
   }

   public static SwapManager swaps() {
      NetworkThreadExecutor.Session session = requireSession();
      return session.swapManager();
   }

   public static boolean swapsLatched() {
      NetworkThreadExecutor.Session session = CURRENT.get();
      return session != null && session.isOpen() && session.swapManager().isLatched();
   }

   public static int selectedSlot() {
      NetworkThreadExecutor.Session session = CURRENT.get();
      return session != null && session.isOpen() ? session.slotManager().selectedSlot() : -1;
   }

   public static PacketLimiter limiter() {
      NetworkThreadExecutor.Session session = CURRENT.get();
      return session == null ? null : session.limiter();
   }

   public static long containerClicksObserved() {
      NetworkThreadExecutor.Session session = CURRENT.get();
      return session == null ? 0L : session.limiter().containerClicksObserved();
   }

   public static void reconcileDispatchedClicks(long observedBefore, int applied) {
      NetworkThreadExecutor.Session session = CURRENT.get();
      if (session != null && session.isOpen() && applied > 0) {
         session.submit(context -> {
            context.limits().reconcileDispatchedClicks(observedBefore, applied);
            return null;
         });
      }
   }

   public static CompletableFuture<Void> beginTick() {
      NetworkThreadExecutor.Session session;
      try {
         session = requireSession();
      } catch (RuntimeException exception) {
         return CompletableFuture.failedFuture(exception);
      }

      return session.submit(context -> {
         session.swapManager().beginTick(context);
         return null;
      });
   }

   public static void syncClientSelection(Minecraft client) {
      Objects.requireNonNull(client, "client");
      NetworkThreadExecutor.Session session = CURRENT.get();
      if (session != null && session.isOpen()) {
         session.swapManager().syncClientSelection(client);
      }
   }

   public static CompletableFuture<Void> execute(NetworkAction action) {
      Objects.requireNonNull(action, "action");
      return submit(context -> {
         try {
            action.run(context);
            return null;
         } catch (RuntimeException | Error throwable) {
            throw throwable;
         } catch (Exception exception) {
            throw new NetworkThreadExecutor.NetworkActionException(exception);
         }
      });
   }

   public static void executeNow(NetworkAction action) {
      Objects.requireNonNull(action, "action");
      NetworkThreadExecutor.Session session = requireSession();
      if (!session.inEventLoop()) {
         throw new IllegalStateException("Immediate game action requires the network thread");
      }

      try {
         action.run(session.context());
      } catch (RuntimeException | Error throwable) {
         throw throwable;
      } catch (Exception exception) {
         throw new NetworkThreadExecutor.NetworkActionException(exception);
      }
   }

   public static <T> CompletableFuture<T> submit(Function<NetworkActionContext, T> action) {
      Objects.requireNonNull(action, "action");

      NetworkThreadExecutor.Session session;
      try {
         session = requireSession();
      } catch (RuntimeException exception) {
         return CompletableFuture.failedFuture(exception);
      }

      return session.submit(action);
   }

   public static int reserveSequence() {
      NetworkThreadExecutor.Session session = CURRENT.get();
      return session == null ? -1 : session.nextSequence();
   }

   public static void resetSequence() {
      NetworkThreadExecutor.Session session = CURRENT.get();
      if (session != null) {
         session.resetSequence();
      }
   }

   public static void observeOutbound(Connection connection, Packet<?> packet) {
      NetworkThreadExecutor.Session session = CURRENT.get();
      if (session != null && session.connection() == connection) {
         session.limiter().observeOutbound(packet);
         if (packet instanceof ServerboundSetCarriedItemPacket selected) {
            session.slotManager().observeSelectedSlot(selected.getSlot());
         }

         if (packet instanceof ServerboundAcceptTeleportationPacket accepted) {
            session.observeTeleportAccepted(accepted.getId());
         } else if (packet instanceof ServerboundUseItemPacket use) {
            session.observeSequence(use.getSequence());
         } else if (packet instanceof ServerboundUseItemOnPacket useOn) {
            session.observeSequence(useOn.getSequence());
         } else if (packet instanceof ServerboundPlayerActionPacket playerAction) {
            session.observeSequence(playerAction.getSequence());
         }
      }
   }

   public static void observeInbound(Connection connection, Packet<?> packet) {
      NetworkThreadExecutor.Session session = CURRENT.get();
      if (session != null && session.connection() == connection) {
         observeInbound(session, packet);
      }
   }

   private static void observeInbound(NetworkThreadExecutor.Session session, Packet<?> packet) {
      if (packet instanceof ClientboundBundlePacket bundle) {
         for (Packet<?> nested : bundle.subPackets()) {
            observeInbound(session, nested);
         }
      } else {
         session.limiter().observeInbound(packet);
         if (packet instanceof ClientboundPlayerPositionPacket position) {
            boolean absolute = !position.relatives().contains(Relative.X)
               && !position.relatives().contains(Relative.Y)
               && !position.relatives().contains(Relative.Z);
            session.observeTeleport(position.id(), absolute ? position.change().position() : null);
         } else if (packet instanceof ClientboundSetHeldSlotPacket selected) {
            session.slotManager().observeSelectedSlot(selected.slot());
         }
      }
   }

   public static void initializeSelectedSlot(int slot) {
      NetworkThreadExecutor.Session session = CURRENT.get();
      if (session != null) {
         session.slotManager().initializeSelectedSlot(slot);
      }
   }

   private static NetworkThreadExecutor.Session requireSession() {
      NetworkThreadExecutor.Session session = CURRENT.get();
      if (session != null && session.isOpen()) {
         return session;
      } else {
         throw new IllegalStateException("No active play connection");
      }
   }

   private static final class NetworkActionException extends RuntimeException {
      private NetworkActionException(Exception cause) {
         super(cause);
      }
   }

   public static final class Session {
      private final Connection connection;
      private final EventLoop eventLoop;
      private final HashGenerator hashGenerator;
      private final AtomicBoolean open = new AtomicBoolean(true);
      private final AtomicInteger sequence = new AtomicInteger();
      private int pendingTeleportId = -1;
      private Vec3 pendingTeleportPosition;
      private long pendingTeleportDeadline;
      private final SlotManager slotManager;
      private final SwapManager swapManager;
      private final PlacementManager.SessionState placementManager;
      private final PacketLimiter limiter = new PacketLimiter();
      private final NetworkActionContext context;

      private Session(ClientPacketListener listener) {
         Objects.requireNonNull(listener, "listener");
         this.connection = Objects.requireNonNull(listener.getConnection(), "connection");
         this.hashGenerator = Objects.requireNonNull(listener.decoratedHashOpsGenenerator(), "component hash generator");
         if (this.connection instanceof NetworkConnectionAccess access) {
            this.eventLoop = Objects.requireNonNull(access.homovore$getEventLoop(), "connection event loop");
            this.slotManager = new SlotManager(this);
            this.swapManager = new SwapManager(this, this.slotManager);
            this.placementManager = Homovore2Client.placements().createSessionState();
            this.context = new NetworkActionContext(this);
         } else {
            throw new IllegalStateException("Connection mixin was not applied");
         }
      }

      public Connection connection() {
         return this.connection;
      }

      public SlotManager slotManager() {
         return this.slotManager;
      }

      public SwapManager swapManager() {
         return this.swapManager;
      }

      public PlacementManager.SessionState placementManager() {
         return this.placementManager;
      }

      public PacketLimiter limiter() {
         return this.limiter;
      }

      NetworkActionContext context() {
         return this.context;
      }

      public boolean inEventLoop() {
         return this.eventLoop.inEventLoop();
      }

      public boolean isOpen() {
         return this.open.get() && this.connection.isConnected();
      }

      boolean awaitingPositionConfirmation() {
         if (this.pendingTeleportId < 0) {
            return false;
         } else if (System.nanoTime() >= this.pendingTeleportDeadline) {
            this.clearPendingTeleport();
            return false;
         } else {
            return true;
         }
      }

      Vec3 pendingTeleportPosition() {
         return this.pendingTeleportPosition;
      }

      public void ensureOpen() {
         if (!this.isOpen() || NetworkThreadExecutor.CURRENT.get() != this) {
            throw new IllegalStateException("The play connection changed while an action was pending");
         }
      }

      int nextSequence() {
         return this.sequence.incrementAndGet();
      }

      HashedStack hashStack(ItemStack stack) {
         Objects.requireNonNull(stack, "stack");
         return stack.isEmpty() ? HashedStack.EMPTY : HashedStack.create(stack, this.hashGenerator);
      }

      void resetSequence() {
         this.sequence.set(0);
      }

      void observeSequence(int seen) {
         this.sequence.accumulateAndGet(seen, Math::max);
      }

      void observeTeleport(int id, Vec3 absolutePosition) {
         this.pendingTeleportId = id;
         this.pendingTeleportPosition = absolutePosition;
         this.pendingTeleportDeadline = System.nanoTime() + 200000000L;
      }

      void observeTeleportAccepted(int id) {
         if (this.pendingTeleportId == id) {
            this.clearPendingTeleport();
         }
      }

      private void clearPendingTeleport() {
         this.pendingTeleportId = -1;
         this.pendingTeleportPosition = null;
         this.pendingTeleportDeadline = 0L;
      }

      public <T> CompletableFuture<T> submit(Function<NetworkActionContext, T> action) {
         CompletableFuture<T> future = new CompletableFuture<>();
         Runnable task = () -> {
            try {
               this.ensureOpen();
               future.complete(action.apply(this.context));
            } catch (Throwable throwable) {
               future.completeExceptionally(throwable);
            }
         };
         if (this.inEventLoop()) {
            task.run();
         } else {
            try {
               this.eventLoop.execute(task);
            } catch (RuntimeException exception) {
               future.completeExceptionally(exception);
            }
         }

         return future;
      }

      void schedule(NetworkAction action, long delayNanos) {
         Objects.requireNonNull(action, "action");
         this.eventLoop.schedule(() -> {
            try {
               if (!this.isOpen() || NetworkThreadExecutor.CURRENT.get() != this) {
                  return;
               }

               action.run(this.context);
            } catch (Throwable throwable) {
               Homovore2.LOGGER.error("Scheduled network action failed", throwable);
            }
         }, Math.max(0L, delayNanos), TimeUnit.NANOSECONDS);
      }

      void close() {
         this.open.set(false);
      }
   }
}
