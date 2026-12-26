package dev.leonetic.mixin;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.suggestion.Suggestions;
import dev.leonetic.Homovore2Client;
import dev.leonetic.feature.command.CommandManager;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.CommandSuggestions.SuggestionsList;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CommandSuggestions.class)
public abstract class CommandSuggestionsMixin {
   @Shadow
   @Final
   private Screen screen;
   @Shadow
   @Final
   private EditBox input;
   @Shadow
   private ParseResults<ClientSuggestionProvider> currentParse;
   @Shadow
   private CompletableFuture<Suggestions> pendingSuggestions;
   @Shadow
   private SuggestionsList suggestions;
   @Shadow
   private boolean currentParseIsCommand;
   @Shadow
   private boolean currentParseIsMessage;
   @Shadow
   private boolean keepSuggestions;

   @Shadow
   protected abstract void updateUsageInfo(ParseResults<ClientSuggestionProvider> var1, Suggestions var2);

   @Inject(method = "updateCommandInfo", at = @At("RETURN"))
   private void homovore$suggestCommands(CallbackInfo ci) {
      if (this.screen instanceof ChatScreen) {
         CommandManager commands = Homovore2Client.commands();
         if (commands != null) {
            String text = this.input.getValue();
            if (commands.isCommand(text)) {
               StringReader reader = new StringReader(text);
               reader.setCursor(commands.getPrefix().length());
               CommandDispatcher<CommandManager> dispatcher = commands.getDispatcher();
               ParseResults<CommandManager> parse = dispatcher.parse(reader, commands);
               this.currentParse = (ParseResults<ClientSuggestionProvider>)(ParseResults<?>)parse;
               this.currentParseIsCommand = false;
               this.currentParseIsMessage = false;
               if (this.suggestions == null || !this.keepSuggestions) {
                  CompletableFuture<Suggestions> pending = dispatcher.getCompletionSuggestions(parse, this.input.getCursorPosition());
                  this.pendingSuggestions = pending;
                  pending.thenAccept(result -> {
                     if (this.pendingSuggestions == pending) {
                        this.updateUsageInfo(this.currentParse, result);
                     }
                  });
               }
            }
         }
      }
   }
}
