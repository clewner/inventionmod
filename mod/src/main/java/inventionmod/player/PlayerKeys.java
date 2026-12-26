package inventionmod.player;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.ItemStack;

import inventionmod.behavior.Behavior;
import inventionmod.entity.InventedEntity;
import inventionmod.invention.Invention;
import inventionmod.invention.InventionLibrary;
import inventionmod.script.ScriptProblem;

/** Knows which keys each player is pressing, and tells the inventions that the player uses. */
public class PlayerKeys {
	private static final int MOST_PRESSES_PER_SECOND = 20;

	private static final Map<UUID, Set<Integer>> PRESSED_KEYS = new HashMap<>();
	private static final Map<UUID, PressCounter> COUNTERS = new HashMap<>();

	private static class PressCounter {
		int startTick;
		int count;
	}

	public static void register() {
		PayloadTypeRegistry.serverboundPlay().register(KeyPress.TYPE, KeyPress.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(KeyPress.TYPE, (press, context) -> receive(context.player(), press));
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			PRESSED_KEYS.remove(handler.player.getUUID());
			COUNTERS.remove(handler.player.getUUID());
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			PRESSED_KEYS.clear();
			COUNTERS.clear();
		});
	}

	private static void receive(ServerPlayer player, KeyPress press) {
		if (press.key() < 1 || press.key() > KeyNames.KEY_COUNT) {
			return;
		}
		Set<Integer> pressedKeys = PRESSED_KEYS.computeIfAbsent(player.getUUID(), playerId -> new HashSet<>());
		boolean isNew = press.isPressed() ? pressedKeys.add(press.key()) : pressedKeys.remove(press.key());
		if (isNew && !player.isSpectator() && !isTooFast(player)) {
			tellInventions(player, press);
		}
	}

	private static boolean isTooFast(ServerPlayer player) {
		PressCounter counter = COUNTERS.computeIfAbsent(player.getUUID(), playerId -> new PressCounter());
		int now = player.level().getServer().getTickCount();
		if (now - counter.startTick >= 20) {
			counter.startTick = now;
			counter.count = 0;
		}
		counter.count++;
		return counter.count > MOST_PRESSES_PER_SECOND;
	}

	/** What the player rides comes first, then the hands, then what the player wears. Each invention hears it once. */
	private static void tellInventions(ServerPlayer player, KeyPress press) {
		Set<String> toldIds = new HashSet<>();
		if (player.getRootVehicle() instanceof InventedEntity vehicle) {
			Invention invention = vehicle.invention();
			if (invention != null && invention.hasFunction("onKey")) {
				toldIds.add(invention.id);
				Behavior.forEntity(invention, player.level(), vehicle).withTarget(player)
						.withClicker(player).withKey(press).run("onKey");
			}
		}
		for (EquipmentSlot slot : EquipmentSlot.values()) {
			ItemStack stack = player.getItemBySlot(slot);
			Invention invention = InventionLibrary.SERVER.findByItem(stack);
			if (invention != null && invention.hasFunction("onKey") && toldIds.add(invention.id)) {
				Behavior.forItem(invention, player.level(), player, stack, slot)
						.withClicker(player).withKey(press).run("onKey");
			}
		}
	}

	/** Whether the player is pressing a key now: forward, backward, left, right, jump, sneak, sprint or key1 to key3. */
	public static boolean isPressing(ServerPlayer player, String name) {
		Input input = player.getLastClientInput();
		return switch (name) {
			case "forward" -> input.forward();
			case "backward" -> input.backward();
			case "left" -> input.left();
			case "right" -> input.right();
			case "jump" -> input.jump();
			case "sneak" -> input.shift();
			case "sprint" -> input.sprint();
			case "key1", "key2", "key3" ->
					PRESSED_KEYS.getOrDefault(player.getUUID(), Set.of()).contains(name.charAt(3) - '0');
			default -> throw new ScriptProblem("There is no key '" + name
					+ "'. The names are forward, backward, left, right, jump, sneak, sprint, key1, key2 and key3.");
		};
	}
}
