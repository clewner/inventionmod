package inventionmod.network;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import inventionmod.InventionMod;

/** How rare, weird and important a recipe is. Only players in creative mode can ask, and the server checks that. */
public class AxisPackets {
	public static void register() {
		PayloadTypeRegistry.serverboundPlay().register(AxesQuestion.TYPE, AxesQuestion.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(AxesInfo.TYPE, AxesInfo.CODEC);
	}

	public record AxesQuestion(int containerId, String recipeKey) implements CustomPacketPayload {
		public static final Type<AxesQuestion> TYPE = new Type<>(InventionMod.id("axes_question"));
		public static final StreamCodec<RegistryFriendlyByteBuf, AxesQuestion> CODEC = StreamCodec.composite(
				ByteBufCodecs.VAR_INT, AxesQuestion::containerId,
				InventionPackets.RECIPE_KEY, AxesQuestion::recipeKey,
				AxesQuestion::new);

		@Override
		public Type<AxesQuestion> type() {
			return TYPE;
		}
	}

	/** The rarity is what the formula says. The other three are what the invention was made with. Unknown ones are empty. */
	public record AxesInfo(String recipeKey, String rarity, String usedWeirdness, String usedImpact, String usedRarity)
			implements CustomPacketPayload {
		public static final Type<AxesInfo> TYPE = new Type<>(InventionMod.id("axes_info"));
		public static final StreamCodec<RegistryFriendlyByteBuf, AxesInfo> CODEC = StreamCodec.composite(
				InventionPackets.RECIPE_KEY, AxesInfo::recipeKey,
				ByteBufCodecs.STRING_UTF8, AxesInfo::rarity,
				ByteBufCodecs.STRING_UTF8, AxesInfo::usedWeirdness,
				ByteBufCodecs.STRING_UTF8, AxesInfo::usedImpact,
				ByteBufCodecs.STRING_UTF8, AxesInfo::usedRarity,
				AxesInfo::new);

		public boolean isInvented() {
			return !usedWeirdness.isEmpty();
		}

		@Override
		public Type<AxesInfo> type() {
			return TYPE;
		}
	}
}
