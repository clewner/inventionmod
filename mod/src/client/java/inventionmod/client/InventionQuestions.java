package inventionmod.client;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

import inventionmod.entity.InventedEntity;
import inventionmod.invention.Invention;
import inventionmod.invention.InventionLibrary;
import inventionmod.network.InventionPackets.InventionQuestion;

/** Asks the server about an invention when this player comes across it for the first time. */
public class InventionQuestions {
	private static final Set<String> ASKED_IDS = ConcurrentHashMap.newKeySet();

	/** This can be called while something is being drawn, so the question itself waits until that is done. */
	public static void ask(String inventionId) {
		if (!ASKED_IDS.add(inventionId)) {
			return;
		}
		Minecraft.getInstance().execute(() -> {
			if (ClientPlayNetworking.canSend(InventionQuestion.TYPE)) {
				ClientPlayNetworking.send(new InventionQuestion(inventionId));
			} else {
				ASKED_IDS.remove(inventionId);
			}
		});
	}

	public static void receive(Minecraft client, Invention invention) {
		InventionLibrary.CLIENT.add(invention);
		if (client.level == null) {
			return;
		}
		// Things that were already in view did not know their size yet.
		for (Entity entity : client.level.entitiesForRendering()) {
			if (entity instanceof InventedEntity) {
				entity.refreshDimensions();
			}
		}
	}

	public static void clear() {
		ASKED_IDS.clear();
	}
}
