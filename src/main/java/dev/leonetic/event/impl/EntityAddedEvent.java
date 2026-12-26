package dev.leonetic.event.impl;

import dev.leonetic.event.Event;
import java.util.Objects;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;

public final class EntityAddedEvent extends Event {
   private final ClientboundAddEntityPacket packet;

   public EntityAddedEvent(ClientboundAddEntityPacket packet) {
      this.packet = Objects.requireNonNull(packet, "packet");
   }

   public ClientboundAddEntityPacket getPacket() {
      return this.packet;
   }
}
