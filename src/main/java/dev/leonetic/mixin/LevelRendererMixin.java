package dev.leonetic.mixin;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import dev.leonetic.Homovore2Client;
import dev.leonetic.event.impl.Render3DEvent;
import dev.leonetic.feature.module.ModuleManager;
import dev.leonetic.feature.module.impl.ChamsModule;
import dev.leonetic.render.ChamsChain;
import java.util.Set;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4fc;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public class LevelRendererMixin {
   @Inject(method = "render", at = @At("HEAD"))
   private void homovore$render3d(
      GraphicsResourceAllocator allocator,
      DeltaTracker deltaTracker,
      boolean renderBlockOutline,
      CameraRenderState camera,
      Matrix4fc frustumMatrix,
      GpuBufferSlice fog,
      Vector4f fogColor,
      boolean renderSky,
      CallbackInfo ci
   ) {
      ModuleManager modules = Homovore2Client.modules();
      if (modules != null) {
         float partialTick = deltaTracker.getGameTimeDeltaPartialTick(true);
         modules.onRender3D(camera, partialTick);
         Homovore2Client.EVENT_BUS.post(new Render3DEvent(camera, partialTick));
      }
   }

   @Redirect(
      method = "render",
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/renderer/ShaderManager;getPostChain(Lnet/minecraft/resources/Identifier;Ljava/util/Set;)Lnet/minecraft/client/renderer/PostChain;"
      )
   )
   private PostChain homovore$chamsChain(ShaderManager shaders, Identifier id, Set<Identifier> externalTargets) {
      ChamsModule module = ChamsModule.active();
      if (module != null) {
         PostChain chams = ChamsChain.get(externalTargets, module.style());
         if (chams != null) {
            return chams;
         }
      } else {
         ChamsChain.cleanup();
      }

      return shaders.getPostChain(id, externalTargets);
   }
}
