package inventionmod.mixin;

import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import inventionmod.item.HiddenDetails;

/** Item names in chat, such as in "was slain by", show the whole item to everyone who points at them. */
@Mixin(ItemStack.class)
abstract class ItemStackMixin {
	@ModifyArg(method = "*", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStackTemplate;fromNonEmptyStack(Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/item/ItemStackTemplate;"), allow = 1)
	private ItemStack hideDetails(ItemStack stack) {
		return HiddenDetails.hide(stack);
	}
}
