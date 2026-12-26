package dev.leonetic.mixin;

import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LocalPlayer.class)
public interface LocalPlayerAccessor {
   @Accessor("positionReminder")
   void homovore$setPositionReminder(int var1);

   @Accessor("yRotLast")
   void homovore$setYRotLast(float var1);

   @Accessor("xRotLast")
   void homovore$setXRotLast(float var1);
}
