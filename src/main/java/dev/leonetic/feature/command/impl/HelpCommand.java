package dev.leonetic.feature.command.impl;

import com.google.common.collect.Iterables;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.context.ParsedCommandNode;
import com.mojang.brigadier.tree.CommandNode;
import dev.leonetic.feature.command.Command;
import dev.leonetic.feature.command.CommandManager;
import dev.leonetic.feature.command.argument.CommandArgumentType;
import dev.leonetic.feature.command.argument.NumberArgumentType;
import dev.leonetic.util.ChatUtil;
import dev.leonetic.util.TextUtil;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.ClickEvent.SuggestCommand;

public class HelpCommand extends Command {
   private static final int PER_PAGE = 5;

   public HelpCommand() {
      super("help", "commands", "cmds", "h");
      this.setDescription("Lists every command, or the usages of one");
   }

   @Override
   public void createArgumentBuilder(LiteralArgumentBuilder<CommandManager> builder) {
      ((LiteralArgumentBuilder)((LiteralArgumentBuilder)builder.executes(ctx -> this.listCommands((CommandManager)ctx.getSource(), 1)))
            .then(
               argument("page", NumberArgumentType.number(Integer.class))
                  .executes(ctx -> this.listCommands((CommandManager)ctx.getSource(), NumberArgumentType.get(Integer.class, ctx, "page")))
            ))
         .then(argument("command", CommandArgumentType.command()).executes(this::describe));
   }

   private int describe(CommandContext<CommandManager> ctx) {
      CommandManager manager = (CommandManager)ctx.getSource();
      Command command = CommandArgumentType.getCommand(ctx, "command");
      MutableComponent text = ChatUtil.withPrefix("Usages for {green}%s{reset}:", command.getName());
      text.append(Component.literal("\n  " + command.getDescription()).withStyle(ChatFormatting.DARK_GRAY));
      ParseResults<CommandManager> parse = manager.getDispatcher().parse(command.getName(), manager);
      List<? extends ParsedCommandNode<CommandManager>> nodes = parse.getContext().getNodes();
      if (nodes.isEmpty()) {
         text.append(Component.literal("\n  No usages available").withStyle(ChatFormatting.DARK_GRAY));
      } else {
         CommandNode<CommandManager> node = ((ParsedCommandNode)Iterables.getLast(nodes)).getNode();
         Map<CommandNode<CommandManager>, String> usages = manager.getDispatcher().getSmartUsage(node, manager);
         if (usages.isEmpty()) {
            text.append(usage(manager, command.getName(), ""));
         } else {
            for (String usage : usages.values()) {
               text.append(usage(manager, command.getName(), usage));
            }
         }
      }

      ChatUtil.raw(text);
      return this.success();
   }

   private int listCommands(CommandManager manager, int page) {
      List<Command> commands = manager.getCommands().stream().filter(Command::isShown).toList();
      int pages = Math.max(1, (int)Math.ceil(commands.size() / 5.0));
      int index = Math.clamp(page, 1, pages);
      List<Command> shown = commands.subList((index - 1) * 5, Math.min(commands.size(), index * 5));
      MutableComponent text = ChatUtil.withPrefix("Commands ({green}%d{reset}):", commands.size());

      for (Command command : shown) {
         text.append(Component.literal("\n  " + String.join(", ", command.getAliases())).withStyle(ChatFormatting.GRAY));
         text.append(Component.literal("\n    " + command.getDescription()).withStyle(ChatFormatting.DARK_GRAY));
      }

      text.append(Component.literal("\n"));
      text.append(footer(manager, index, pages));
      ChatUtil.raw(text);
      return this.success();
   }

   private static Component usage(CommandManager manager, String name, String usage) {
      String line = (manager.getPrefix() + name + " " + usage).stripTrailing();
      return Component.literal("\n  " + line).withStyle(ChatFormatting.GRAY).withStyle(style -> style.withClickEvent(new SuggestCommand(line)));
   }

   private static Component footer(CommandManager manager, int index, int pages) {
      String base = manager.getPrefix() + "help ";
      MutableComponent text = ChatUtil.prefix().append(" ");
      if (index > 1) {
         text.append(arrow(" < ", base + (index - 1)));
      }

      text.append(TextUtil.text("{gray}Page {reset}%d{gray}/{reset}%d", index, pages));
      if (index < pages) {
         text.append(arrow(" > ", base + (index + 1)));
      }

      return text;
   }

   private static Component arrow(String label, String command) {
      return Component.literal(label).withStyle(ChatFormatting.GRAY).withStyle(style -> style.withClickEvent(new SuggestCommand(command)));
   }
}
