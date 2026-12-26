package dev.leonetic.mixin;

import dev.leonetic.event.impl.render.RenderFeatureEvent;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ClientLevel.class)
public class ClientLevelMixin {
   @Redirect(
      method = "animateTick",
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/multiplayer/ClientLevel;doAnimateTick(IIIILnet/minecraft/util/RandomSource;Lnet/minecraft/world/level/block/Block;Lnet/minecraft/core/BlockPos$MutableBlockPos;)V"
      )
   )
   private void homovore$barrierInvisibility(ClientLevel level, int x, int y, int z, int radius, RandomSource random, Block heldBlock, MutableBlockPos pos) {
      if (RenderFeatureEvent.isSuppressed(RenderFeatureEvent.Feature.BARRIER_INVISIBILITY)) {
         heldBlock = Blocks.BARRIER;
      }

      level.doAnimateTick(x, y, z, radius, random, heldBlock, pos);
   }
}
