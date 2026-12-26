package dev.leonetic.mixin;

import dev.leonetic.feature.module.impl.FreecamModule;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftPickMixin {
   private static final double FREECAM_REACH = 256.0;

   @Inject(method = "pick", at = @At("HEAD"), cancellable = true)
   private void homovore$freecamPick(float partialTick, CallbackInfo ci) {
      Minecraft client = (Minecraft)(Object)this;
      FreecamModule freecam = FreecamModule.active();
      if (freecam != null && client.level != null && client.player != null) {
         Vec3 start = freecam.getCameraPosition(partialTick);
         Vec3 end = start.add(Vec3.directionFromRotation(freecam.getCameraPitch(partialTick), freecam.getCameraYaw(partialTick)).scale(256.0));
         client.hitResult = client.level.clip(new ClipContext(start, end, Block.OUTLINE, Fluid.NONE, client.player));
         client.crosshairPickEntity = null;
         ci.cancel();
      }
   }
}
