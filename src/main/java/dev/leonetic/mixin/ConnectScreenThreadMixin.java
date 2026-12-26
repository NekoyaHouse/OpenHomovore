package dev.leonetic.mixin;

import dev.leonetic.util.network.EndpointOptimizer;
import java.util.Optional;
import net.minecraft.client.multiplayer.resolver.ResolvedServerAddress;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.multiplayer.resolver.ServerNameResolver;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(targets = "net.minecraft.client.gui.screens.ConnectScreen$1")
public abstract class ConnectScreenThreadMixin {
   @Redirect(
      method = "run",
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/multiplayer/resolver/ServerNameResolver;resolveAddress(Lnet/minecraft/client/multiplayer/resolver/ServerAddress;)Ljava/util/Optional;"
      )
   )
   private Optional<ResolvedServerAddress> homovore$optimizeEndpoint(ServerNameResolver resolver, ServerAddress requested) {
      return EndpointOptimizer.resolve(resolver, requested);
   }
}
