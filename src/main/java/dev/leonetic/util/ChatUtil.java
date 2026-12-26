package dev.leonetic.util;

import dev.leonetic.Homovore2;
import dev.leonetic.mixin.ChatComponentAccessor;
import java.security.SecureRandom;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessageSource;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MessageSignature;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.FontDescription.Resource;

public final class ChatUtil {
   private static final FontDescription LOGO_FONT = new Resource(Homovore2.id("logo"));
   private static final String LOGO_GLYPH = "\ue000";
   private static final int LOGO_COLOR = 16777215;
   private static final Map<String, MessageSignature> PERSISTENT = new HashMap<>();
   private static final SecureRandom RNG = new SecureRandom();

   private ChatUtil() {
   }

   public static MutableComponent prefix() {
      return Component.empty().append(clientName());
   }

   public static Component clientName() {
      return Component.literal("\ue000").withStyle(Style.EMPTY.withFont(LOGO_FONT)).withColor(16777215);
   }

   public static MutableComponent withPrefix(String format, Object... args) {
      return withPrefix(TextUtil.text(format, args));
   }

   public static MutableComponent withPrefix(Component component) {
      MutableComponent text = prefix();
      if (component != null) {
         text.append(" ").append(component);
      }

      return text;
   }

   public static void send(String format, Object... args) {
      send(TextUtil.text(format, args));
   }

   public static void send(Component component) {
      raw(withPrefix(component));
   }

   public static void raw(Component component) {
      ChatComponent chat = chat();
      if (chat != null) {
         chat.addClientSystemMessage(component);
      }
   }

   public static void sendPersistent(String key, Component component) {
      rawPersistent(key, withPrefix(component));
   }

   public static void rawPersistent(String key, Component component) {
      ChatComponent chat = chat();
      if (chat != null) {
         ChatComponentAccessor accessor = (ChatComponentAccessor)chat;
         MessageSignature previous = PERSISTENT.remove(key);
         if (previous != null && accessor.homovore$getAllMessages().removeIf(line -> previous.equals(line.signature()))) {
            accessor.homovore$refreshTrimmedMessages();
         }

         byte[] bytes = new byte[256];
         RNG.nextBytes(bytes);
         MessageSignature signature = new MessageSignature(bytes);
         accessor.homovore$addMessage(component, signature, GuiMessageSource.SYSTEM_CLIENT, null);
         PERSISTENT.put(key, signature);
      }
   }

   public static void clearPersistent() {
      PERSISTENT.clear();
   }

   private static ChatComponent chat() {
      Minecraft mc = Minecraft.getInstance();
      return mc.gui == null ? null : mc.gui.hud.getChat();
   }
}
