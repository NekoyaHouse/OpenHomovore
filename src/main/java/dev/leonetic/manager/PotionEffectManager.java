package dev.leonetic.manager;

import dev.leonetic.event.impl.TickEvent;
import dev.leonetic.event.system.Subscribe;
import dev.leonetic.util.world.EffectParticles;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;

public final class PotionEffectManager {
   private static final Minecraft mc = Minecraft.getInstance();
   private static final long TURTLE_DURATION_MS = 20000L;
   private static final long STRENGTH_DURATION_MS = 90000L;
   private final Map<UUID, PotionEffectManager.Timers> timers = new HashMap<>();
   private final Map<UUID, List<PotionEffectManager.Icon>> icons = new HashMap<>();

   @Subscribe
   public void onTick(TickEvent.Pre event) {
      if (mc.level == null) {
         this.reset();
      } else {
         long now = System.currentTimeMillis();
         this.icons.clear();

         for (Player player : mc.level.players()) {
            if (!player.isAlive()) {
               this.timers.remove(player.getUUID());
            } else {
               List<PotionEffectManager.Icon> built = this.build(player, now);
               if (!built.isEmpty()) {
                  this.icons.put(player.getUUID(), built);
               }
            }
         }

         this.timers.keySet().removeIf(uuid -> mc.level.getPlayerByUUID(uuid) == null);
      }
   }

   public List<PotionEffectManager.Icon> icons(Player player) {
      return this.icons.getOrDefault(player.getUUID(), List.of());
   }

   public void reset() {
      this.timers.clear();
      this.icons.clear();
   }

   private List<PotionEffectManager.Icon> build(Player player, long now) {
      MobEffectInstance resistance = player.getEffect(MobEffects.RESISTANCE);
      MobEffectInstance slowness = player.getEffect(MobEffects.SLOWNESS);
      MobEffectInstance strength = player.getEffect(MobEffects.STRENGTH);
      boolean hasResistance = resistance != null || EffectParticles.hasResistance(player);
      boolean hasSlowness = slowness != null || EffectParticles.hasSlowness(player);
      boolean hasStrength = strength != null || EffectParticles.hasStrength(player);
      boolean turtle = hasResistance && hasSlowness;
      PotionEffectManager.Timers playerTimers = this.timers.computeIfAbsent(player.getUUID(), uuid -> new PotionEffectManager.Timers());
      String turtleLeft = this.remaining(playerTimers, PotionEffectManager.Tracked.TURTLE, turtle, now, shorter(resistance, slowness));
      String strengthLeft = this.remaining(playerTimers, PotionEffectManager.Tracked.STRENGTH, hasStrength, now, strength);
      List<PotionEffectManager.Icon> built = new ArrayList<>(2);
      if (turtleLeft != null) {
         built.add(new PotionEffectManager.Icon(PotionEffectManager.Tracked.TURTLE.stack(), turtleLeft));
      }

      if (strengthLeft != null) {
         built.add(new PotionEffectManager.Icon(PotionEffectManager.Tracked.STRENGTH.stack(), strengthLeft));
      }

      return built;
   }

   private String remaining(PotionEffectManager.Timers playerTimers, PotionEffectManager.Tracked tracked, boolean present, long now, MobEffectInstance known) {
      if (!present) {
         playerTimers.startedAt[tracked.ordinal()] = 0L;
         return null;
      }

      if (known != null) {
         playerTimers.startedAt[tracked.ordinal()] = 0L;
         return MobEffectUtil.formatDuration(known, 1.0F, mc.level.tickRateManager().tickrate()).getString();
      }

      long startedAt = playerTimers.startedAt[tracked.ordinal()];
      if (startedAt == 0L || now - startedAt >= tracked.assumedMs) {
         startedAt = now;
         playerTimers.startedAt[tracked.ordinal()] = startedAt;
      }

      long remainingMs = tracked.assumedMs - (now - startedAt);
      long seconds = (remainingMs + 999L) / 1000L;
      return seconds / 60L + ":" + (seconds % 60L < 10L ? "0" : "") + seconds % 60L;
   }

   private static MobEffectInstance shorter(MobEffectInstance first, MobEffectInstance second) {
      if (first != null && second != null) {
         return first.getDuration() <= second.getDuration() ? first : second;
      } else {
         return null;
      }
   }

   public record Icon(ItemStack stack, String duration) {
   }

   private static final class Timers {
      private final long[] startedAt = new long[PotionEffectManager.Tracked.values().length];
   }

   private enum Tracked {
      TURTLE(() -> PotionContents.createItemStack(Items.SPLASH_POTION, Potions.TURTLE_MASTER), 20000L),
      STRENGTH(() -> PotionContents.createItemStack(Items.SPLASH_POTION, Potions.STRENGTH), 90000L);

      private final Supplier<ItemStack> icon;
      private final long assumedMs;
      private ItemStack stack;

      Tracked(Supplier<ItemStack> icon, long assumedMs) {
         this.icon = icon;
         this.assumedMs = assumedMs;
      }

      private ItemStack stack() {
         if (this.stack == null) {
            this.stack = this.icon.get();
         }

         return this.stack;
      }
   }
}
