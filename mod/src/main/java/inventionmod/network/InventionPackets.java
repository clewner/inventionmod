package inventionmod.network;

import com.google.gson.Gson;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import inventionmod.InventionMod;
import inventionmod.invention.Invention;

/** The messages between a player's game and the game server. */
public class InventionPackets {
	private static final Gson GSON = new Gson();

	public static void register() {
		PayloadTypeRegistry.serverboundPlay().register(InventRequest.TYPE, InventRequest.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(InventAnswer.TYPE, InventAnswer.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(InventionInfo.TYPE, InventionInfo.CODEC);
	}

	/** The player pressed Invent. The server looks at the grid itself, so nothing else is needed. */
	public record InventRequest(int containerId) implements CustomPacketPayload {
		public static final Type<InventRequest> TYPE = new Type<>(InventionMod.id("invent_request"));
		public static final StreamCodec<RegistryFriendlyByteBuf, InventRequest> CODEC =
				StreamCodec.composite(ByteBufCodecs.VAR_INT, InventRequest::containerId, InventRequest::new);

		@Override
		public Type<InventRequest> type() {
			return TYPE;
		}
	}

	/** The server is done with the player's request, whether it worked or not. */
	public record InventAnswer(boolean hasWorked) implements CustomPacketPayload {
		public static final Type<InventAnswer> TYPE = new Type<>(InventionMod.id("invent_answer"));
		public static final StreamCodec<RegistryFriendlyByteBuf, InventAnswer> CODEC =
				StreamCodec.composite(ByteBufCodecs.BOOL, InventAnswer::hasWorked, InventAnswer::new);

		@Override
		public Type<InventAnswer> type() {
			return TYPE;
		}
	}

	/** Everything a player's game needs to show one invention. The script stays on the server. */
	public record InventionInfo(String json) implements CustomPacketPayload {
		public static final Type<InventionInfo> TYPE = new Type<>(InventionMod.id("invention_info"));
		public static final StreamCodec<RegistryFriendlyByteBuf, InventionInfo> CODEC =
				StreamCodec.composite(ByteBufCodecs.stringUtf8(200_000), InventionInfo::json, InventionInfo::new);

		public static InventionInfo of(Invention invention) {
			Invention copy = GSON.fromJson(GSON.toJson(invention), Invention.class);
			copy.definition.script = "";
			return new InventionInfo(GSON.toJson(copy));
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
