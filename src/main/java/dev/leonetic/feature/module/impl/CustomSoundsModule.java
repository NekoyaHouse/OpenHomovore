package dev.leonetic.feature.module.impl;

import dev.leonetic.Homovore2Client;
import dev.leonetic.event.impl.ClickGuiSoundEvent;
import dev.leonetic.event.impl.PlaySoundEvent;
import dev.leonetic.event.impl.network.PacketEvent;
import dev.leonetic.event.system.Subscribe;
import dev.leonetic.feature.module.Category;
import dev.leonetic.feature.module.Module;
import dev.leonetic.feature.setting.ListSetting;
import dev.leonetic.feature.setting.Setting;
import dev.leonetic.util.sound.CustomSoundPlayer;
import dev.leonetic.util.world.VisualRangeTracker;
import it.unimi.dsi.fastutil.ints.IntListIterator;
import java.util.Map;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.phys.Vec3;

public final class CustomSoundsModule extends Module {
   private static final int XP_SPLASH_EVENT = 2002;
   private static final int XP_SPLASH_COLOR = -13083194;
   private static final long REMOVED_CRYSTAL_GRACE_MS = 2000L;
   private static final long POSITION_TRIGGER_GRACE_MS = 2000L;
   private static final double POSITION_MATCH_DISTANCE_SQUARED = 9.0;
   public final ListSetting crystalExplosion = this.sound("Crystal Explosion", "Default", "Combat");
   public final ListSetting totemPop = this.sound("Totem Pop", "Default", "Combat");
   public final ListSetting playerDeath = this.sound("Player Death", "Default", "Combat");
   public final ListSetting xpSplash = this.sound("XP Splash", "Default", "World");
   public final ListSetting visualRange = this.sound("Player Visual Range", "None", "World");
   public final Setting<Boolean> ignoreFriends = this.bool("Ignore Friends", false)
      .describe("Keeps a friend coming into range from playing the visual range sound.")
      .visibleWhen(this::usesVisualRange)
      .page("World");
   public final Setting<Boolean> gearedOnly = this.bool("Geared Only", false)
      .describe("Only plays for players in a full set of diamond or netherite armour.")
      .visibleWhen(this::usesVisualRange)
      .page("World");
   public final ListSetting clickGuiPress = this.sound("ClickGUI Press", "Default", "ClickGUI");
   public final ListSetting clickGuiHover = this.sound("ClickGUI Hover", "None", "ClickGUI");
   private final Map<Integer, CustomSoundsModule.CrystalSnapshot> crystals = new ConcurrentHashMap<>();
   private final ConcurrentLinkedQueue<CustomSoundsModule.LocatedTrigger> crystalExplosions = new ConcurrentLinkedQueue<>();
   private final ConcurrentLinkedQueue<CustomSoundsModule.LocatedTrigger> xpSplashes = new ConcurrentLinkedQueue<>();
   private final VisualRangeTracker visualRangeTracker = new VisualRangeTracker();
   private ClientLevel level;

   public CustomSoundsModule() {
      super("CustomSounds", Category.EXTRA, "Replaces event sounds with OGG, MP3 or WAV files from homovore/sounds.");
      CustomSoundPlayer.rescanFolder();
   }

   private ListSetting sound(String name, String defaultValue, String page) {
      ListSetting setting = this.list(name, defaultValue, CustomSoundPlayer::names).refreshWith(CustomSoundPlayer::rescanFolder);
      setting.page(page);
      setting.describe("Default keeps vanilla audio; None silences it; a file replaces it.");
      return setting;
   }

   @Override
   public void onEnable() {
      this.resetWorldTracking();
      this.seedCurrentWorld();
   }

   @Override
   public void onDisable() {
      this.resetWorldTracking();
   }

   @Subscribe
   public void onPacketReceive(PacketEvent.Receive event) {
      long now = System.currentTimeMillis();
      if (event.getPacket() instanceof ClientboundAddEntityPacket packet && packet.getType() == EntityTypes.END_CRYSTAL) {
         this.crystals.put(packet.getId(), new CustomSoundsModule.CrystalSnapshot(new Vec3(packet.getX(), packet.getY(), packet.getZ()), 0L));
      } else if (!(event.getPacket() instanceof ClientboundRemoveEntitiesPacket packet)) {
         if (event.getPacket() instanceof ClientboundExplodePacket packet) {
            if (this.consumeCrystal(packet.center())) {
               this.crystalExplosions.add(new CustomSoundsModule.LocatedTrigger(packet.center(), now + 2000L));
            }
         } else {
            if (event.getPacket() instanceof ClientboundLevelEventPacket packet && packet.getType() == 2002 && packet.getData() == -13083194) {
               BlockPos pos = packet.getPos();
               this.xpSplashes.add(new CustomSoundsModule.LocatedTrigger(Vec3.atCenterOf(pos), now + 2000L));
            }
         }
      } else {
         IntListIterator var11 = packet.getEntityIds().iterator();

         while (var11.hasNext()) {
            int id = (Integer)var11.next();
            this.crystals.computeIfPresent(id, (ignored, crystal) -> new CustomSoundsModule.CrystalSnapshot(crystal.position(), now));
         }
      }
   }

   @Subscribe(priority = 1000)
   public void onPlaySound(PlaySoundEvent event) {
      Identifier sound = event.getIdentifier();
      if (sound.equals(SoundEvents.TOTEM_USE.location())) {
         this.replace(event, this.totemPop);
      } else if (sound.equals(SoundEvents.PLAYER_DEATH.location())) {
         this.replace(event, this.playerDeath);
      } else if (sound.equals(((SoundEvent)SoundEvents.GENERIC_EXPLODE.value()).location()) && this.consumeLocated(this.crystalExplosions, event.getSound())) {
         this.replace(event, this.crystalExplosion);
      } else if (sound.equals(SoundEvents.SPLASH_POTION_BREAK.location()) && this.consumeLocated(this.xpSplashes, event.getSound())) {
         this.replace(event, this.xpSplash);
      }
   }

   @Subscribe(priority = 1000)
   public void onClickGuiSound(ClickGuiSoundEvent event) {
      ListSetting setting = event.getType() == ClickGuiSoundEvent.Type.PRESS ? this.clickGuiPress : this.clickGuiHover;
      String selection = setting.getValue();
      boolean custom = CustomSoundPlayer.isCustom(selection);
      if (event.getType() == ClickGuiSoundEvent.Type.PRESS && (CustomSoundPlayer.isNone(selection) || custom)) {
         event.cancel();
      }

      if (custom) {
         CustomSoundPlayer.play(selection, SoundSource.MASTER);
      }
   }

   @Override
   public void onTick() {
      long now = System.currentTimeMillis();
      this.crystals.entrySet().removeIf(entry -> entry.getValue().removedAt() > 0L && now - entry.getValue().removedAt() > 2000L);
      this.crystalExplosions.removeIf(trigger -> trigger.expiresAt() < now);
      this.xpSplashes.removeIf(trigger -> trigger.expiresAt() < now);
      if (mc.level == null || mc.player == null) {
         this.resetWorldTracking();
      } else if (mc.level != this.level) {
         this.resetWorldTracking();
         this.seedCurrentWorld();
      } else if (!this.usesVisualRange()) {
         if (!this.visualRangeTracker.isEmpty()) {
            this.visualRangeTracker.forget();
         }
      } else {
         this.visualRangeTracker
            .tick(
               this.gearedOnly.getValue(),
               player -> !this.ignoreFriends.getValue() || !Homovore2Client.friends().isFriend(player),
               player -> CustomSoundPlayer.play(this.visualRange.getValue(), SoundSource.PLAYERS)
            );
      }
   }

   private void replace(PlaySoundEvent event, ListSetting setting) {
      String selection = setting.getValue();
      if (!CustomSoundPlayer.isDefault(selection)) {
         boolean custom = CustomSoundPlayer.isCustom(selection);
         if (CustomSoundPlayer.isNone(selection) || custom) {
            event.cancel();
         }

         if (custom) {
            CustomSoundPlayer.play(selection, event.getSound());
         }
      }
   }

   private boolean consumeCrystal(Vec3 center) {
      Integer nearestId = null;
      CustomSoundsModule.CrystalSnapshot nearest = null;
      double nearestDistance = 9.0;

      for (Entry<Integer, CustomSoundsModule.CrystalSnapshot> entry : this.crystals.entrySet()) {
         double distance = entry.getValue().position().distanceToSqr(center);
         if (distance <= nearestDistance) {
            nearestDistance = distance;
            nearestId = entry.getKey();
            nearest = entry.getValue();
         }
      }

      return nearestId != null && this.crystals.remove(nearestId, nearest);
   }

   private boolean consumeLocated(ConcurrentLinkedQueue<CustomSoundsModule.LocatedTrigger> triggers, SoundInstance sound) {
      long now = System.currentTimeMillis();
      Vec3 position = new Vec3(sound.getX(), sound.getY(), sound.getZ());

      for (CustomSoundsModule.LocatedTrigger trigger : triggers) {
         if (trigger.expiresAt() < now) {
            triggers.remove(trigger);
         } else if (trigger.position().distanceToSqr(position) <= 9.0 && triggers.remove(trigger)) {
            return true;
         }
      }

      return false;
   }

   private void seedCurrentWorld() {
      this.level = mc.level;
      if (this.level != null && mc.player != null) {
         for (Entity entity : this.level.entitiesForRendering()) {
            if (entity.getType() == EntityTypes.END_CRYSTAL) {
               this.crystals.put(entity.getId(), new CustomSoundsModule.CrystalSnapshot(entity.position(), 0L));
            }
         }
      }
   }

   private void resetWorldTracking() {
      this.crystals.clear();
      this.crystalExplosions.clear();
      this.xpSplashes.clear();
      this.visualRangeTracker.forget();
      this.level = null;
   }

   private boolean usesVisualRange() {
      return CustomSoundPlayer.isCustom(this.visualRange.getValue());
   }

   @Override
   public boolean isPersonal() {
      return true;
   }

   private record CrystalSnapshot(Vec3 position, long removedAt) {
   }

   private record LocatedTrigger(Vec3 position, long expiresAt) {
   }
}
