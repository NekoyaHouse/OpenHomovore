package dev.leonetic.feature.module.impl;

import dev.leonetic.event.impl.PlaySoundEvent;
import dev.leonetic.event.system.Subscribe;
import dev.leonetic.feature.module.Category;
import dev.leonetic.feature.module.Module;
import dev.leonetic.feature.setting.SoundSetting;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

public class SoundBlockerModule extends Module {
   public final SoundSetting sounds = this.register(new SoundSetting("Sounds"));

   public SoundBlockerModule() {
      super("SoundBlocker", Category.RENDER, "Silences the sounds you pick.");
      this.sounds.describe("The sounds to silence.");
      this.sounds.onChange(this::stopBlocked);
   }

   @Override
   public void onEnable() {
      this.stopBlocked();
   }

   @Subscribe
   public void onPlaySound(PlaySoundEvent event) {
      if (this.isBlocked(event.getIdentifier())) {
         event.cancel();
      }
   }

   private boolean isBlocked(Identifier identifier) {
      SoundEvent sound = (SoundEvent)BuiltInRegistries.SOUND_EVENT.getValue(identifier);
      return sound != null && this.sounds.contains(sound);
   }

   private void stopBlocked() {
      if (this.isEnabled()) {
         SoundManager soundManager = mc.getSoundManager();
         if (soundManager != null) {
            for (SoundEvent sound : this.sounds.getValue()) {
               soundManager.stop(sound.location(), null);
            }
         }
      }
   }
}
