package inventionmod.mixin;

import java.util.List;

import com.mojang.datafixers.util.Pair;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import inventionmod.item.HiddenDetails;

/** What others hold and wear. A player's own items arrive in a different message, with all details. */
@Mixin(ClientboundSetEquipmentPacket.class)
abstract class EquipmentPacketMixin {
	@ModifyVariable(method = "<init>(ILjava/util/List;)V", at = @At(value = "INVOKE", target = "Ljava/lang/Object;<init>()V", shift = At.Shift.AFTER), argsOnly = true)
	private List<Pair<EquipmentSlot, ItemStack>> hideDetails(List<Pair<EquipmentSlot, ItemStack>> slots) {
		return slots.stream().map(entry -> entry.mapSecond(HiddenDetails::hide)).toList();
	}
}
