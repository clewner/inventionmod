package inventionmod.code;

import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import inventionmod.block.InventedBlockEntity;
import inventionmod.entity.InventedEntity;

/** One thing that happened to an invention. What does not belong to the event is null. */
public record InventionEvent(
		ServerLevel level,
		/** The player who holds the item or owns the entity. */
		@Nullable Player player,
		/** Whoever holds the item, which can be a mob. */
		@Nullable LivingEntity holder,
		@Nullable ItemStack stack,
		@Nullable InventedEntity entity,
		@Nullable Entity target,
		@Nullable BlockPos position,
		@Nullable BlockState blockState,
		@Nullable Direction face,
		@Nullable InventedBlockEntity blockEntity,
		/** For onKey: 1, 2 or 3. */
		int key,
		/** For onKey: false when the player lets go of the key. */
		boolean isPressed,
		/** For onButton: the id of the button. */
		@Nullable String button,
		/** For onButton: what is written in the window, by the ids of the inputs. */
		Map<String, String> inputs) {
}
