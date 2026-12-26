package inventionmod.mixin;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import inventionmod.item.HiddenDetails;

/** Items that lie on the ground, hang in a frame or fly through the air. */
@Mixin(SynchedEntityData.DataValue.class)
abstract class EntityDataValueMixin {
	@ModifyVariable(method = "create", at = @At("HEAD"), argsOnly = true)
	private static Object hideDetails(Object value) {
		return value instanceof ItemStack stack ? HiddenDetails.hide(stack) : value;
	}
}
