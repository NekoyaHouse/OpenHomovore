package dev.leonetic.mixin;

import dev.leonetic.Homovore2Client;
import dev.leonetic.event.impl.network.PacketEvent;
import dev.leonetic.util.network.NetworkConnectionAccess;
import dev.leonetic.util.network.NetworkThreadExecutor;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.EventLoop;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Connection.class)
public abstract class ConnectionMixin implements NetworkConnectionAccess {
   @Shadow
   private Channel channel;

   @Unique
   @Override
   public EventLoop homovore$getEventLoop() {
      return this.channel == null ? null : this.channel.eventLoop();
   }

   @Inject(method = "doSendPacket", at = @At("HEAD"), cancellable = true)
   private void homovore$observeOutbound(Packet<?> packet, ChannelFutureListener listener, boolean flush, CallbackInfo ci) {
      Connection connection = (Connection)(Object)this;
      if (NetworkThreadExecutor.isActiveConnection(connection)) {
         if (Homovore2Client.EVENT_BUS.post(new PacketEvent.Send(packet))) {
            ci.cancel();
         } else {
            NetworkThreadExecutor.observeOutbound(connection, packet);
         }
      }
   }

   @Inject(method = "channelRead0", at = @At("HEAD"), cancellable = true)
   private void homovore$observeInbound(ChannelHandlerContext context, Packet<?> packet, CallbackInfo ci) {
      Connection connection = (Connection)(Object)this;
      if (NetworkThreadExecutor.isActiveConnection(connection)) {
         NetworkThreadExecutor.observeInbound(connection, packet);
         if (Homovore2Client.EVENT_BUS.post(new PacketEvent.Receive(packet))) {
            ci.cancel();
         }
      }
   }
}
