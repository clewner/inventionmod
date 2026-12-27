package inventionmod.network;

import com.google.gson.Gson;
import io.netty.buffer.ByteBuf;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import inventionmod.InventionMod;
import inventionmod.invention.Invention;
import inventionmod.invention.InventionView;
import inventionmod.table.AxisChoices;

/** The messages between a player's game and the game server. */
public class InventionPackets {
	private static final Gson GSON = new Gson();
	static final StreamCodec<ByteBuf, String> RECIPE_KEY = ByteBufCodecs.stringUtf8(2_000);

	public static void register() {
		PayloadTypeRegistry.serverboundPlay().register(InventRequest.TYPE, InventRequest.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(InventionQuestion.TYPE, InventionQuestion.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(InventAnswer.TYPE, InventAnswer.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(InventionInfo.TYPE, InventionInfo.CODEC);
	}

	/** The player pressed Invent. The server looks at the grid itself, and only repeats the recipe key in its answer. */
	public record InventRequest(int containerId, String recipeKey, AxisChoices choices) implements CustomPacketPayload {
		public static final Type<InventRequest> TYPE = new Type<>(InventionMod.id("invent_request"));
		public static final StreamCodec<RegistryFriendlyByteBuf, InventRequest> CODEC =
				StreamCodec.composite(
						ByteBufCodecs.VAR_INT, InventRequest::containerId,
						RECIPE_KEY, InventRequest::recipeKey,
						AxisChoices.CODEC, InventRequest::choices,
						InventRequest::new);

		@Override
		public Type<InventRequest> type() {
			return TYPE;
		}
	}

	/** The server is done with this recipe, whether it worked or not. */
	public record InventAnswer(String recipeKey) implements CustomPacketPayload {
		public static final Type<InventAnswer> TYPE = new Type<>(InventionMod.id("invent_answer"));
		public static final StreamCodec<RegistryFriendlyByteBuf, InventAnswer> CODEC =
				StreamCodec.composite(RECIPE_KEY, InventAnswer::recipeKey, InventAnswer::new);

		@Override
		public Type<InventAnswer> type() {
			return TYPE;
		}
	}

	/**
	 * The player's game came across an invention that it does not know, and asks what it looks like.
	 * Ids are random, so a game can only ask about things that the player really came across.
	 */
	public record InventionQuestion(String inventionId) implements CustomPacketPayload {
		public static final Type<InventionQuestion> TYPE = new Type<>(InventionMod.id("invention_question"));
		public static final StreamCodec<RegistryFriendlyByteBuf, InventionQuestion> CODEC =
				StreamCodec.composite(ByteBufCodecs.stringUtf8(64), InventionQuestion::inventionId, InventionQuestion::new);

		@Override
		public Type<InventionQuestion> type() {
			return TYPE;
		}
	}

	/** What a player's game needs to show one invention, as far as this player may know it. See InventionView. */
	public record InventionInfo(String json) implements CustomPacketPayload {
		public static final Type<InventionInfo> TYPE = new Type<>(InventionMod.id("invention_info"));
		public static final StreamCodec<RegistryFriendlyByteBuf, InventionInfo> CODEC =
				StreamCodec.composite(ByteBufCodecs.stringUtf8(200_000), InventionInfo::json, InventionInfo::new);

		public static InventionInfo of(Invention invention, InventionView view) {
			return new InventionInfo(GSON.toJson(view.copyVisibleParts(invention)));
		}

		public Invention read() {
			return GSON.fromJson(json, Invention.class);
		}

		@Override
		public Type<InventionInfo> type() {
			return TYPE;
		}
	}
}
