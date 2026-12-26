package dev.leonetic.mixin;

import dev.leonetic.Homovore2Client;
import dev.leonetic.feature.module.ModuleManager;
import dev.leonetic.feature.module.impl.TablistModule;
import dev.leonetic.render.PlayerBadges;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerTabOverlay.class)
public class PlayerTabOverlayMixin {
   @Shadow
   @Final
   private static Comparator<PlayerInfo> PLAYER_COMPARATOR;
   @Unique
   private static final long homovore$MAX_ROWS = 80L;

   @Inject(method = "getNameForDisplay", at = @At("RETURN"), cancellable = true)
   private void homovore$badge(PlayerInfo info, CallbackInfoReturnable<Component> cir) {
      Component name = (Component)cir.getReturnValue();
      PlayerBadges.Badge badge = PlayerBadges.get(info.getProfile().id(), info.getProfile().name());
      if (badge != null) {
         name = PlayerBadges.decorate(name, badge);
      }

      TablistModule tablist = homovore$tablist();
      if (tablist != null) {
         name = tablist.decorate(info, name);
      }

      if (name != cir.getReturnValue()) {
         cir.setReturnValue(name);
      }
   }

   @Inject(method = "getPlayerInfos", at = @At("HEAD"), cancellable = true)
   private void homovore$filter(CallbackInfoReturnable<List<PlayerInfo>> cir) {
      TablistModule tablist = homovore$tablist();
      if (tablist != null) {
         ClientPacketListener connection = Minecraft.getInstance().getConnection();
         if (connection != null) {
            List<PlayerInfo> sorted = connection.getListedOnlinePlayers().stream().sorted(PLAYER_COMPARATOR).toList();
            List<PlayerInfo> shown = tablist.filter(sorted);
            cir.setReturnValue(shown.size() > 80L ? shown.subList(0, 80) : shown);
         }
      }
   }

   private static TablistModule homovore$tablist() {
      ModuleManager modules = Homovore2Client.modules();
      if (modules == null) {
         return null;
      }

      TablistModule tablist = modules.get(TablistModule.class);
      return tablist != null && tablist.isEnabled() ? tablist : null;
   }
}
