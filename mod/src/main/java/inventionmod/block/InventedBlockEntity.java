package inventionmod.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

import inventionmod.ModContent;
import inventionmod.behavior.Behavior;
import inventionmod.behavior.ScriptData;
import inventionmod.invention.Invention;
import inventionmod.invention.InventionLibrary;
import inventionmod.window.Storages;

/** Remembers which invention a placed block is, and what its script stored on it. */
public class InventedBlockEntity extends BlockEntity implements ScriptData.Storage {
	private static final int TICKS_PER_SECOND = 20;

	private String inventionId = "";
	private CompoundTag scriptData = new CompoundTag();
	private final SimpleContainer storage = Storages.create(this::setChanged);

	public InventedBlockEntity(BlockPos position, BlockState state) {
		super(ModContent.BLOCK_ENTITY, position, state);
	}

	public static void tick(Level level, BlockPos position, BlockState state, InventedBlockEntity blockEntity) {
		boolean isItsTurn = (level.getGameTime() + position.asLong()) % TICKS_PER_SECOND == 0;
		Invention invention = blockEntity.invention();
		if (isItsTurn && invention != null && level instanceof ServerLevel serverLevel) {
			Behavior.forBlock(invention, serverLevel, blockEntity, null).run("onBlockTick");
		}
	}

	public @Nullable Invention invention() {
		return level == null ? null : InventionLibrary.of(level).findById(inventionId);
	}

	public void setInventionId(String inventionId) {
		this.inventionId = inventionId;
		setChanged();
		if (level != null) {
			level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL);
		}
	}

	public SimpleContainer storage() {
		return storage;
	}

	@Override
	public void preRemoveSideEffects(BlockPos position, BlockState state) {
		super.preRemoveSideEffects(position, state);
		if (level != null) {
			Containers.dropContents(level, position, storage);
		}
	}

	@Override
	public CompoundTag read() {
		return scriptData;
	}

	@Override
	public void write(CompoundTag data) {
		scriptData = data;
		setChanged();
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		inventionId = input.getStringOr("invention", "");
		scriptData = input.read("data", CompoundTag.CODEC).orElseGet(CompoundTag::new);
		ContainerHelper.loadAllItems(input, storage.getItems());
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.putString("invention", inventionId);
		output.store("data", CompoundTag.CODEC, scriptData);
		ContainerHelper.saveAllItems(output, storage.getItems(), false);
	}

	@Override
	public CompoundTag getUpdateTag(HolderGetter.Provider registries) {
		// What the script remembers stays on the server.
		CompoundTag tag = new CompoundTag();
		tag.putString("invention", inventionId);
		return tag;
	}

	@Override
	public Packet<ClientGamePacketListener> getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}
}
