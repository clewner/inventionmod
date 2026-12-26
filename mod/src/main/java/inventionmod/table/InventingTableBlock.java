package inventionmod.table;

import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import inventionmod.workshop.InventionServer;

/** The only place where players can invent. */
public class InventingTableBlock extends Block {
	public InventingTableBlock(BlockBehaviour.Properties properties) {
		super(properties);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos position, Player player, BlockHitResult hit) {
		if (!level.isClientSide()) {
			player.openMenu(new Opener(ContainerLevelAccess.create(level, position)));
		}
		return InteractionResult.SUCCESS;
	}

	private record Opener(ContainerLevelAccess access) implements ExtendedMenuProvider<InventingCost> {
		@Override
		public Component getDisplayName() {
			return Component.translatable("block.inventionmod.inventing_table");
		}

		@Override
		public InventingCost getScreenOpeningData(ServerPlayer player) {
			return InventionServer.cost();
		}

		@Override
		public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
			return new InventingMenu(containerId, inventory, InventionServer.cost(), access);
		}
	}
}
