package inventionmod.table;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** What one invention costs. The server decides this, and tells the player's game when the table opens. */
public record InventingCost(Item item, int itemCount, int levels) {
	public static final StreamCodec<RegistryFriendlyByteBuf, InventingCost> CODEC = StreamCodec.composite(
			ByteBufCodecs.registry(Registries.ITEM), InventingCost::item,
			ByteBufCodecs.VAR_INT, InventingCost::itemCount,
			ByteBufCodecs.VAR_INT, InventingCost::levels,
			InventingCost::new);

	public boolean canBePaid(Player player, ItemStack payment) {
		if (player.hasInfiniteMaterials()) {
			return true;
		}
		boolean hasItems = itemCount == 0 || (payment.is(item) && payment.getCount() >= itemCount);
		return hasItems && player.experienceLevel >= levels;
	}
}
