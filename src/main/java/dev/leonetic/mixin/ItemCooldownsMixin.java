package dev.leonetic.mixin;

import dev.leonetic.feature.module.impl.FixesModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemCooldowns;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ItemCooldowns.class)
public abstract class ItemCooldownsMixin {
   @ModifyVariable(method = "addCooldown(Lnet/minecraft/resources/Identifier;I)V", at = @At("HEAD"), argsOnly = true, ordinal = 0)
   private int homovore$syncCooldownToTps(int ticks) {
      LocalPlayer player = Minecraft.getInstance().player;
      return player != null && player.getCooldowns() == (Object)this ? FixesModule.syncCooldown(ticks) : ticks;
   }
}
