package inventionmod.workshop;

import java.util.List;
import java.util.function.Consumer;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.crafting.CraftingInput;
import org.jspecify.annotations.Nullable;

import inventionmod.invention.RecipeShape;
import inventionmod.network.AxisPackets.AxesInfo;
import inventionmod.network.AxisPackets.AxesQuestion;
import inventionmod.table.InventingMenu;
import inventionmod.workshop.WorkshopConnection.AxesAnswer;

/** Shows players in creative mode how rare, weird and important recipes are. Nobody in survival gets to know that. */
class CreativeAxes {
	static void register() {
		ServerPlayNetworking.registerGlobalReceiver(AxesQuestion.TYPE, (question, context) -> answer(context.player(), question));
	}

	private static void answer(ServerPlayer player, AxesQuestion question) {
		boolean isSameMenu = player.containerMenu.containerId == question.containerId();
		if (!player.isCreative() || !isSameMenu || !(player.containerMenu instanceof InventingMenu menu)) {
			return;
		}
		CraftingInput input = menu.craftSlots.asCraftInput();
		if (!input.isEmpty() && RecipeShape.makeKey(input).equals(question.recipeKey())) {
			ask(player, question.recipeKey(), RecipeShape.readRows(input), info -> { });
		}
	}

	/** The invention is ready, so the inventor hears what it was made with. */
	static void tellInventor(ServerPlayer player, String recipeKey, List<List<String>> recipe) {
		if (!player.isCreative()) {
			return;
		}
		ask(player, recipeKey, recipe, info -> {
			if (info.isInvented()) {
				player.sendSystemMessage(Component.translatable("inventionmod.axes.used",
						info.usedWeirdness(), info.usedImpact(), info.usedRarity()));
			}
		});
	}

	private static void ask(ServerPlayer player, String recipeKey, List<List<String>> recipe, Consumer<AxesInfo> listener) {
		MinecraftServer server = player.level().getServer();
		InventionServer.workshop().findAxes(recipe).whenCompleteAsync((answer, problem) -> {
			// The player may have left or gone to survival in the meantime.
			boolean mayKnow = !player.hasDisconnected() && player.isCreative();
			if (problem == null && answer != null && mayKnow) {
				AxesInfo info = makeInfo(recipeKey, answer);
				ServerPlayNetworking.send(player, info);
				listener.accept(info);
			}
		}, server);
	}

	private static AxesInfo makeInfo(String recipeKey, AxesAnswer answer) {
		if (answer.used == null) {
			return new AxesInfo(recipeKey, write(answer.rarity), "", "", "");
		}
		return new AxesInfo(recipeKey, write(answer.rarity), String.valueOf(answer.used.weirdness), answer.used.impact,
				write(answer.used.rarity));
	}

	private static String write(@Nullable Double number) {
		return number == null ? "" : String.valueOf(number);
	}
}
