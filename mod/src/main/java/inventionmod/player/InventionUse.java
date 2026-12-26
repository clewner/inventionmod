package inventionmod.player;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

import inventionmod.ModContent;
import inventionmod.entity.InventedEntity;

/** Which inventions a player is using now. Only those may do things on the player's screen. */
public class InventionUse {
	/** Whether the player has the item in a hand, wears it, or rides one of its entities. */
	public static boolean isUsing(@Nullable Player player, String inventionId) {
		return player != null && (isHoldingOrWearing(player, inventionId) || isRiding(player, inventionId));
	}

	public static boolean isRiding(Player player, String inventionId) {
		return player.getVehicle() instanceof InventedEntity vehicle && vehicle.inventionId().equals(inventionId);
	}

	private static boolean isHoldingOrWearing(Player player, String inventionId) {
		for (EquipmentSlot slot : EquipmentSlot.values()) {
			if (inventionId.equals(player.getItemBySlot(slot).get(ModContent.INVENTION_ID))) {
				return true;
			}
		}
		return false;
	}
}
