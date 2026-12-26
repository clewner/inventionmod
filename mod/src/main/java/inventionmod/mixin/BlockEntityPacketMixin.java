package inventionmod.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import inventionmod.item.HiddenDetails;

/** Items on a shelf or in a pot, when the block changes. */
@Mixin(ClientboundBlockEntityDataPacket.class)
abstract class BlockEntityPacketMixin {
	@ModifyVariable(method = "<init>", at = @At(value = "INVOKE", target = "Ljava/lang/Object;<init>()V", shift = At.Shift.AFTER), argsOnly = true)
	private CompoundTag hideDetails(CompoundTag tag) {
		return HiddenDetails.hide(tag);
	}
}
