package inventionmod.code;

import java.util.Collection;
import java.util.List;
import java.util.stream.Stream;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;

import inventionmod.invention.Invention;
import inventionmod.invention.InventionLibrary;
import inventionmod.workshop.InventionServer;

/** The command /inventions, for whoever opened the world and for the operators of a server. */
public class InventionCommands {
	private interface Action {
		void run(CommandSourceStack source, Invention invention);
	}

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, context, environment) -> dispatcher.register(
				Commands.literal("inventions")
						.then(Commands.literal("list").executes(ifAllowed(InventionCommands::list)))
						.then(Commands.literal("backup").executes(ifAllowed(InventionCommands::makeBackup)))
						.then(Commands.literal("remove").then(name(false, InventionCommands::remove)))
						.then(Commands.literal("restore").then(name(true, InventionCommands::restore)))
						.then(Commands.literal("code")
								.then(Commands.literal("on")
										.executes(ifAllowed(command -> switchAll(command, true)))
										.then(name(false, (source, invention) -> switchOne(source, invention, true))))
								.then(Commands.literal("off")
										.executes(ifAllowed(command -> switchAll(command, false)))
										.then(name(false, (source, invention) -> switchOne(source, invention, false)))))));
	}

	/** Everyone sees the command, but it only works for those who may use it. */
	private static Command<CommandSourceStack> ifAllowed(Command<CommandSourceStack> action) {
		return command -> {
			if (!mayUse(command.getSource())) {
				command.getSource().sendFailure(Component.translatable("inventionmod.command.not_allowed"));
				return 0;
			}
			return action.run(command);
		};
	}

	private static boolean mayUse(CommandSourceStack source) {
		boolean isOwner = source.getPlayer() != null && CodeSwitch.isOwner(source.getServer(), source.getPlayer());
		return isOwner || source.permissions().hasPermission(Permissions.COMMANDS_ADMIN);
	}

	private static RequiredArgumentBuilder<CommandSourceStack, String> name(boolean isRemoved, Action action) {
		return Commands.argument("name", StringArgument.greedyString())
				.suggests(SuggestionProviders.serverOnly((server, command, builder) -> {
					boolean isAllowed = command.getSource().entity() instanceof ServerPlayer player
							&& CodeSwitch.isOwner(server, player);
					Stream<String> names = inventions(isRemoved).stream().map(invention -> invention.definition.name);
					return SuggestionContext.suggest(isAllowed ? names : Stream.empty(), builder);
				}))
				.executes(ifAllowed(command -> {
					String name = StringArgument.getString(command, "name");
					List<Invention> found = inventions(isRemoved).stream()
							.filter(invention -> invention.definition.name.equalsIgnoreCase(name)).toList();
					if (found.isEmpty()) {
						command.getSource().sendFailure(Component.translatable("inventionmod.command.unknown", name));
					}
					found.forEach(invention -> action.run(command.getSource(), invention));
					return found.size();
				}));
	}

	private static Collection<Invention> inventions(boolean isRemoved) {
		return isRemoved ? InventionServer.listRemoved() : InventionLibrary.SERVER.all();
	}

	private static void answer(CommandSourceStack source, String key, Object... details) {
		source.sendSuccess(() -> Component.translatable("inventionmod.command." + key, details), true);
	}

	private static int list(CommandContext<CommandSourceStack> command) {
		CommandSourceStack source = command.getSource();
		Component whyOff = CodeSwitch.whyOff();
		if (whyOff != null) {
			source.sendSystemMessage(whyOff);
		}
		Collection<Invention> inventions = InventionLibrary.SERVER.all();
		for (Invention invention : inventions) {
			String state = "script";
			if (invention.hasCode()) {
				state = CodeRunner.listRunning().contains(invention.id) ? "code_running" : "code_not_running";
			}
			source.sendSystemMessage(Component.translatable("inventionmod.list." + state, invention.definition.name));
		}
		source.sendSystemMessage(Component.translatable("inventionmod.list.count", inventions.size()));
		return inventions.size();
	}

	private static int makeBackup(CommandContext<CommandSourceStack> command) {
		WorldBackup.makeNow(command.getSource().getServer());
		return 1;
	}

	private static void remove(CommandSourceStack source, Invention invention) {
		InventionServer.remove(source.getServer(), invention);
		answer(source, "removed", invention.definition.name);
	}

	private static void restore(CommandSourceStack source, Invention invention) {
		InventionServer.restore(source.getServer(), invention);
		answer(source, "restored", invention.definition.name);
	}

	private static int switchAll(CommandContext<CommandSourceStack> command, boolean isOn) {
		CodeSwitch.switchAll(isOn);
		answer(command.getSource(), isOn ? "all_on" : "all_off");
		return 1;
	}

	private static void switchOne(CommandSourceStack source, Invention invention, boolean isOn) {
		CodeSwitch.switchOne(invention, isOn);
		answer(source, isOn ? "one_on" : "one_off", invention.definition.name);
	}
}
