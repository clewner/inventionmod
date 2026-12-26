package inventionmod.window;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;

import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.jspecify.annotations.Nullable;

import inventionmod.invention.Invention;
import inventionmod.player.KeyNames;
import inventionmod.script.ScriptProblem;
import inventionmod.window.WindowPackets.ButtonPress;
import inventionmod.window.WindowPackets.WindowUpdate;

/**
 * Opens and changes the windows of inventions. A new window only opens while its player is clicking on something,
 * so that an invention can never keep a player from playing by opening one again and again.
 */
public class Windows {
	private static @Nullable Player clicker;

	public static void register() {
		PayloadTypeRegistry.clientboundPlay().register(WindowUpdate.TYPE, WindowUpdate.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ButtonPress.TYPE, ButtonPress.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(ButtonPress.TYPE, (press, context) -> pressButton(context.player(), press));
	}

	/** Runs something that this player caused with a click or a key. */
	public static boolean runForClick(@Nullable Player player, BooleanSupplier action) {
		Player oldClicker = clicker;
		clicker = player;
		try {
			return action.getAsBoolean();
		} finally {
			clicker = oldClicker;
		}
	}

	/** Whether this player caused what is happening now with a click or a key. */
	public static boolean isClicking(Player player) {
		return clicker == player;
	}

	/** Returns whether the player sees the window now. */
	public static boolean show(ServerPlayer player, Invention invention, WindowSource source, WindowContent content) {
		content.prepare(invention);
		if (!source.isInReach(player)) {
			return false;
		}
		if (content.storageSlots() > 0 && source.storage() == null) {
			throw new ScriptProblem("There is no storage here. An item only has storage if its maxStackSize is 1.");
		}
		if (isShowing(player, source) && player.containerMenu instanceof InventionWindowMenu menu
				&& menu.storageSlots() == content.storageSlots()) {
			if (!menu.content().toJson().equals(content.toJson())) {
				menu.setContent(content);
				ServerPlayNetworking.send(player, new WindowUpdate(menu.containerId, content));
			}
			return true;
		}
		if (!isClicking(player)) {
			return false;
		}
		player.openMenu(new ExtendedMenuProvider<WindowContent>() {
			@Override
			public WindowContent getScreenOpeningData(ServerPlayer openingPlayer) {
				return content;
			}

			@Override
			public Component getDisplayName() {
				return KeyNames.fillIn(content.title);
			}

			@Override
			public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player openingPlayer) {
				return new InventionWindowMenu(containerId, inventory, content, source.storage(), source);
			}
		});
		return true;
	}

	public static boolean isShowing(ServerPlayer player, WindowSource source) {
		return player.containerMenu instanceof InventionWindowMenu menu && menu.source() != null && menu.source().isSame(source);
	}

	public static void close(ServerPlayer player, WindowSource source) {
		if (isShowing(player, source)) {
			player.closeContainer();
		}
	}

	/** The player's game may say anything, so this only believes what fits the window that is really open. */
	private static void pressButton(ServerPlayer player, ButtonPress press) {
		if (!(player.containerMenu instanceof InventionWindowMenu menu) || menu.containerId != press.containerId()
				|| menu.source() == null || !menu.source().isInReach(player) || !menu.content().has("button", press.button())) {
			return;
		}
		Map<String, String> inputs = new HashMap<>(press.inputs());
		inputs.keySet().removeIf(id -> !menu.content().has("input", id));
		menu.source().pressButton(player, press.button(), inputs);
	}
}
