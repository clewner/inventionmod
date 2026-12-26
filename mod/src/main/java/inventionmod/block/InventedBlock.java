package inventionmod.block;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

import inventionmod.ModContent;
import inventionmod.behavior.Behavior;
import inventionmod.invention.Invention;
import inventionmod.item.InventionStacks;

/** The one block behind all inventions that can be placed. */
public class InventedBlock extends Block implements EntityBlock {
	public InventedBlock(Properties properties) {
		super(properties);
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos position, BlockState state) {
		return new InventedBlockEntity(position, state);
	}

	/** The block's own renderer draws it, because its art is not known when the game starts. */
	@Override
	protected RenderShape getRenderShape(BlockState state) {
		return RenderShape.INVISIBLE;
	}

	@Override
	@SuppressWarnings("unchecked")
	public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		if (level.isClientSide() || type != ModContent.BLOCK_ENTITY) {
			return null;
		}
		return (BlockEntityTicker<T>) (BlockEntityTicker<InventedBlockEntity>) InventedBlockEntity::tick;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos position, Player player, BlockHitResult hit) {
		if (!(level.getBlockEntity(position) instanceof InventedBlockEntity blockEntity)) {
			return InteractionResult.PASS;
		}
		Invention invention = blockEntity.invention();
		if (invention == null || !invention.hasFunction("onBlockUsed")) {
			return InteractionResult.PASS;
		}
		if (level instanceof ServerLevel serverLevel) {
			Behavior.forBlock(invention, serverLevel, blockEntity, player).withClicker(player).run("onBlockUsed");
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	public void stepOn(Level level, BlockPos position, BlockState state, Entity entity) {
		if (level instanceof ServerLevel serverLevel && level.getBlockEntity(position) instanceof InventedBlockEntity blockEntity) {
			Invention invention = blockEntity.invention();
			if (invention != null) {
				Player player = entity instanceof Player steppingPlayer ? steppingPlayer : null;
				Behavior.forBlock(invention, serverLevel, blockEntity, player).withTarget(entity).run("onBlockSteppedOn");
			}
		}
		super.stepOn(level, position, state, entity);
	}

	private static ItemStack makeStack(@Nullable BlockEntity blockEntity) {
		if (blockEntity instanceof InventedBlockEntity inventedBlockEntity) {
			Invention invention = inventedBlockEntity.invention();
			if (invention != null) {
				return InventionStacks.create(invention, 1);
			}
		}
		return ItemStack.EMPTY;
	}

	@Override
	protected List<ItemStack> getDrops(BlockState state, LootParams.Builder parameters) {
		return List.of(makeStack(parameters.getOptionalParameter(LootContextParams.BLOCK_ENTITY)));
	}

	@Override
	protected ItemStack getCloneItemStack(LevelReader level, BlockPos position, BlockState state, boolean includeData) {
		return makeStack(level.getBlockEntity(position));
	}
}
