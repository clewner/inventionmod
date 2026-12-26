package inventionmod.mixin;

import net.minecraft.core.HolderGetter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import inventionmod.item.HiddenDetails;

/** Items on a shelf or in a pot, when a player comes near. */
@Mixin(targets = "net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData$BlockEntityInfo")
abstract class ChunkBlockEntityMixin {
	@Redirect(method = "create", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/entity/BlockEntity;getUpdateTag(Lnet/minecraft/core/HolderGetter$Provider;)Lnet/minecraft/nbt/CompoundTag;"))
	private static CompoundTag hideDetails(BlockEntity blockEntity, HolderGetter.Provider registries) {
		return HiddenDetails.hide(blockEntity.getUpdateTag(registries));
	}
}
