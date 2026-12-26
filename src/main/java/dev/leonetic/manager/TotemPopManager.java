package dev.leonetic.manager;

import dev.leonetic.Homovore2Client;
import dev.leonetic.event.impl.TickEvent;
import dev.leonetic.event.impl.TotemPopEvent;
import dev.leonetic.event.impl.network.PacketEvent;
import dev.leonetic.event.system.Subscribe;
import dev.leonetic.mixin.ClientboundEntityEventPacketAccessor;
import java.util.HashSet;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.world.entity.player.Player;

public final class TotemPopManager {
   private static final byte TOTEM_POP_EVENT = 35;
   private static final Minecraft mc = Minecraft.getInstance();
   private final Queue<Integer> pending = new ConcurrentLinkedQueue<>();
   private final Map<UUID, Integer> pops = new ConcurrentHashMap<>();
   private final Set<UUID> aliveLastTick = new HashSet<>();
   private ClientLevel level;

   @Subscribe
   public void onPacketReceive(PacketEvent.Receive event) {
      if (event.getPacket() instanceof ClientboundEntityEventPacket packet && packet.getEventId() == 35) {
         this.pending.add(((ClientboundEntityEventPacketAccessor)packet).homovore$getEntityId());
      }
   }

   @Subscribe
   public void onTick(TickEvent.Pre event) {
      if (mc.level != null && mc.player != null) {
         if (mc.level != this.level) {
            this.reset();
            this.level = mc.level;
         }

         this.expire();

         Integer entityId;
         while ((entityId = this.pending.poll()) != null) {
            if (mc.level.getEntity(entityId) instanceof Player player) {
               int count = this.pops.merge(player.getUUID(), 1, Integer::sum);
               Homovore2Client.EVENT_BUS.post(new TotemPopEvent(player, count));
            }
         }
      } else {
         this.reset();
      }
   }

   private void expire() {
      Set<UUID> alive = new HashSet<>();
      Set<UUID> loaded = new HashSet<>();

      for (Player player : mc.level.players()) {
         UUID id = player.getUUID();
         loaded.add(id);
         if (player.isDeadOrDying()) {
            if (this.aliveLastTick.contains(id)) {
               this.pops.remove(id);
            }
         } else {
            alive.add(id);
         }
      }

      this.pops.keySet().retainAll(loaded);
      this.aliveLastTick.clear();
      this.aliveLastTick.addAll(alive);
   }

   public int getPops(UUID player) {
      return this.pops.getOrDefault(player, 0);
   }

   public void reset() {
      this.pending.clear();
      this.pops.clear();
      this.aliveLastTick.clear();
      this.level = null;
   }
}
