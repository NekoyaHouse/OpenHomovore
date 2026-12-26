package dev.leonetic.mixin;

import java.util.List;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.chat.GuiMessageSource;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ChatComponent.class)
public interface ChatComponentAccessor {
   @Accessor("allMessages")
   List<GuiMessage> homovore$getAllMessages();

   @Invoker("refreshTrimmedMessages")
   void homovore$refreshTrimmedMessages();

   @Invoker("addMessage")
   void homovore$addMessage(Component var1, MessageSignature var2, GuiMessageSource var3, GuiMessageTag var4);
}
