package inventionmod.client;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Input;

import inventionmod.InventionMod;
import inventionmod.entity.Driving;
import inventionmod.player.KeyNames;
import inventionmod.player.KeyPress;

/** The extra keys for inventions. Players can change them in the controls settings, like all other keys. */
public class InventionKeys {
	private static final List<Integer> USUAL_KEYS = List.of(InputConstants.KEY_R, InputConstants.KEY_V, InputConstants.KEY_B);

	private static final List<KeyMapping> KEYS = new ArrayList<>();
	private static final boolean[] IS_PRESSED = new boolean[KeyNames.KEY_COUNT];

	public static void register() {
		KeyMapping.Category category = KeyMapping.Category.register(InventionMod.id("inventions"));
		for (int number = 1; number <= KeyNames.KEY_COUNT; number++) {
			KeyMapping key = new KeyMapping(KeyNames.settingName(number), USUAL_KEYS.get(number - 1), category);
			KEYS.add(KeyMappingHelper.registerKeyMapping(key));
		}
		ClientTickEvents.END_CLIENT_TICK.register(InventionKeys::update);
		Driving.pressedKeys = InventionKeys::movementKeys;
	}

	public static void clear() {
		for (int index = 0; index < IS_PRESSED.length; index++) {
			IS_PRESSED[index] = false;
		}
	}

	private static Input movementKeys() {
		Minecraft client = Minecraft.getInstance();
		return client.player == null ? Input.EMPTY : client.player.input.keyPresses;
	}

	private static void update(Minecraft client) {
		for (int index = 0; index < IS_PRESSED.length; index++) {
			KeyMapping key = KEYS.get(index);
			boolean wasClicked = false;
			while (key.consumeClick()) {
				wasClicked = true;
			}
			if (client.player == null || !ClientPlayNetworking.canSend(KeyPress.TYPE)) {
				continue;
			}
			// A quick press can be over again before the game looks.
			if (wasClicked && !key.isDown() && !IS_PRESSED[index]) {
				send(index, true);
				send(index, false);
			} else if (key.isDown() != IS_PRESSED[index]) {
				IS_PRESSED[index] = key.isDown();
				send(index, key.isDown());
			}
		}
	}

	private static void send(int index, boolean isPressed) {
		ClientPlayNetworking.send(new KeyPress(index + 1, isPressed));
	}
}
