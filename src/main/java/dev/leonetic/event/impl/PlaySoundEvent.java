package dev.leonetic.event.impl;

import dev.leonetic.event.Event;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;

public class PlaySoundEvent extends Event {
   private final SoundInstance sound;

   public PlaySoundEvent(SoundInstance sound) {
      this.sound = sound;
   }

   public SoundInstance getSound() {
      return this.sound;
   }

   public Identifier getIdentifier() {
      return this.sound.getIdentifier();
   }
}
