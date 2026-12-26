package dev.leonetic.mixin;

import dev.leonetic.Homovore2Client;
import dev.leonetic.event.impl.EntityAddedEvent;
import dev.leonetic.feature.module.impl.NoRotateModule;
import dev.leonetic.feature.module.impl.VelocityModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
   @Unique
   private Vec3 homovore$preExplosionVelocity;
   @Unique
   private float homovore$preTeleportYaw;
   @Unique
   private float homovore$preTeleportPitch;

   @Inject(method = "handleAddEntity", at = @At("TAIL"))
   private void homovore$entityAdded(ClientboundAddEntityPacket packet, CallbackInfo ci) {
      Minecraft client = Minecraft.getInstance();
      if (client.isSameThread()) {
         Homovore2Client.EVENT_BUS.post(new EntityAddedEvent(packet));
      }
   }

   @Inject(method = "handleMovePlayer", at = @At("HEAD"))
   private void homovore$saveRotation(ClientboundPlayerPositionPacket packet, CallbackInfo ci) {
      Minecraft client = Minecraft.getInstance();
      if (client.isSameThread() && client.player != null) {
         this.homovore$preTeleportYaw = client.player.getYRot();
         this.homovore$preTeleportPitch = client.player.getXRot();
      }
   }

   @Inject(method = "handleMovePlayer", at = @At("TAIL"))
   private void homovore$restoreRotation(ClientboundPlayerPositionPacket packet, CallbackInfo ci) {
      Minecraft client = Minecraft.getInstance();
      if (client.isSameThread() && client.player != null) {
         if (NoRotateModule.isActive()) {
            client.player.setYRot(this.homovore$preTeleportYaw);
            client.player.setXRot(this.homovore$preTeleportPitch);
         }
      }
   }

   @Inject(method = "handleSetEntityMotion", at = @At("HEAD"), cancellable = true)
   private void homovore$adjustKnockback(ClientboundSetEntityMotionPacket packet, CallbackInfo ci) {
      Minecraft client = Minecraft.getInstance();
      if (client.isSameThread() && client.player != null) {
         if (packet.id() == client.player.getId()) {
            VelocityModule velocity = Homovore2Client.modules().get(VelocityModule.class);
            if (velocity != null) {
               Vec3 adjusted = velocity.adjustGrimKnockback(packet.movement());
               if (adjusted != null) {
                  client.player.lerpMotion(adjusted);
                  ci.cancel();
               } else if (velocity.shouldCancelKnockback()) {
                  ci.cancel();
               }
            }
         }
      }
   }

   @Inject(method = "handleExplosion", at = @At("HEAD"))
   private void homovore$saveExplosionVelocity(ClientboundExplodePacket packet, CallbackInfo ci) {
      Minecraft client = Minecraft.getInstance();
      if (client.isSameThread() && client.player != null) {
         VelocityModule velocity = Homovore2Client.modules().get(VelocityModule.class);
         if (velocity != null && velocity.shouldCancelExplosion()) {
            this.homovore$preExplosionVelocity = client.player.getDeltaMovement();
         }
      }
   }

   @Inject(method = "handleExplosion", at = @At("TAIL"))
   private void homovore$restoreExplosionVelocity(ClientboundExplodePacket packet, CallbackInfo ci) {
      Vec3 before = this.homovore$preExplosionVelocity;
      this.homovore$preExplosionVelocity = null;
      if (before != null) {
         Minecraft client = Minecraft.getInstance();
         if (client.player != null) {
            client.player.setDeltaMovement(before);
         }
      }
   }
}
