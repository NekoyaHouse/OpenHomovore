package dev.leonetic.event.impl;

import dev.leonetic.event.Event;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;

public class TotemPopEvent extends Event {
   private final Player player;
   private final int pops;

   public TotemPopEvent(Player player, int pops) {
      this.player = player;
      this.pops = pops;
   }

   public Player getPlayer() {
      return this.player;
   }

   public int getPops() {
      return this.pops;
   }

   public boolean isSelf() {
      return this.player == Minecraft.getInstance().player;
   }
}
