package inventionmod.workshop;

import java.util.ArrayList;
import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.item.ItemStack;

import inventionmod.InventionMod;

/**
 * An invention that a player paid for and is still waiting for. It is saved with the player,
 * so that the payment is not lost when the player leaves in the meantime.
 */
record PaidInvention(String recipeKey, List<List<String>> recipe, String ingredientNames, ItemStack paidItem, int paidLevels) {
	private static final Codec<PaidInvention> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.STRING.fieldOf("recipeKey").forGetter(PaidInvention::recipeKey),
			Codec.STRING.listOf().listOf().fieldOf("recipe").forGetter(PaidInvention::recipe),
			Codec.STRING.fieldOf("ingredientNames").forGetter(PaidInvention::ingredientNames),
			ItemStack.OPTIONAL_CODEC.fieldOf("paidItem").forGetter(PaidInvention::paidItem),
			Codec.INT.fieldOf("paidLevels").forGetter(PaidInvention::paidLevels)
	).apply(instance, PaidInvention::new));

	private static final AttachmentType<List<PaidInvention>> SAVED = AttachmentRegistry.create(
			InventionMod.id("paid_inventions"), builder -> builder.persistent(CODEC.listOf()).copyOnDeath());

	/** Minecraft has to know about the saved list before the first player is loaded. */
	static void register() {
		InventionMod.LOGGER.debug("Saving paid inventions as {}", SAVED.identifier());
	}

	static List<PaidInvention> listOf(ServerPlayer player) {
		return player.getAttachedOrElse(SAVED, List.of());
	}

	void rememberFor(ServerPlayer player) {
		List<PaidInvention> paidInventions = new ArrayList<>(listOf(player));
		paidInventions.add(this);
		player.setAttached(SAVED, List.copyOf(paidInventions));
	}

	void forgetFor(ServerPlayer player) {
		player.setAttached(SAVED, listOf(player).stream().filter(other -> !other.recipeKey.equals(recipeKey)).toList());
	}

	/** Returns whether there was anything to give back. */
	boolean payBack(ServerPlayer player) {
		if (paidItem.isEmpty() && paidLevels == 0) {
			return false;
		}
		player.giveExperienceLevels(paidLevels);
		if (!paidItem.isEmpty()) {
			player.getInventory().placeItemBackInInventory(paidItem.copy(), Prediction.SERVER_ONLY);
		}
		return true;
	}
}
