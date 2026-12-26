package inventionmod.window;

import java.util.Map;
import java.util.Objects;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import inventionmod.behavior.Behavior;
import inventionmod.block.InventedBlockEntity;
import inventionmod.entity.InventedEntity;
import inventionmod.invention.Invention;
import inventionmod.invention.InventionLibrary;

/** The thing that a window belongs to: a placed block, an entity or an item that the player holds or wears. */
public record WindowSource(String inventionId, @Nullable ItemStack stack, @Nullable InventedEntity entity,
		@Nullable InventedBlockEntity blockEntity) {
	private static final double FARTHEST_DISTANCE = 8;

	/** Whether the player may have this window open now. */
	boolean isInReach(ServerPlayer player) {
		if (InventionLibrary.SERVER.findById(inventionId) == null || !player.isAlive()) {
			return false;
		}
		if (blockEntity != null) {
			boolean isNear = blockEntity.getBlockPos().closerToCenterThan(player.position(), FARTHEST_DISTANCE);
			return !blockEntity.isRemoved() && blockEntity.getLevel() == player.level() && isNear;
		}
		if (entity != null) {
			return entity.isAlive() && entity.level() == player.level() && entity.distanceTo(player) < FARTHEST_DISTANCE;
		}
		return findSlot(player) != null;
	}

	private @Nullable EquipmentSlot findSlot(ServerPlayer player) {
		for (EquipmentSlot slot : EquipmentSlot.values()) {
			if (stack != null && !stack.isEmpty() && player.getItemBySlot(slot) == stack) {
				return slot;
			}
		}
		return null;
	}

	@Nullable Container storage() {
		Invention invention = InventionLibrary.SERVER.findById(inventionId);
		return invention == null ? null : Storages.find(invention, stack, entity, blockEntity);
	}

	void pressButton(ServerPlayer player, String button, Map<String, String> inputs) {
		Invention invention = Objects.requireNonNull(InventionLibrary.SERVER.findById(inventionId));
		ServerLevel level = player.level();
		Behavior behavior;
		if (blockEntity != null) {
			behavior = Behavior.forBlock(invention, level, blockEntity, player);
		} else if (entity != null) {
			behavior = Behavior.forEntity(invention, level, entity).withTarget(player);
		} else {
			behavior = Behavior.forItem(invention, level, player, stack, Objects.requireNonNull(findSlot(player)));
		}
		behavior.withClicker(player).withButton(button, inputs).run("onButton");
	}

	/** Two items can look the same, so this asks whether it is really the same thing. */
	boolean isSame(WindowSource other) {
		return inventionId.equals(other.inventionId) && stack == other.stack && entity == other.entity && blockEntity == other.blockEntity;
	}
}
