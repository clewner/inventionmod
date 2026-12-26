package inventionmod.visual;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

import inventionmod.InventionMod;

/** Things that a player's game draws in the world for a short time. */
public class VisualPackets {
	public static void register() {
		PayloadTypeRegistry.clientboundPlay().register(Beam.TYPE, Beam.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Outline.TYPE, Outline.CODEC);
	}

	/** A glowing line between two places, such as a laser. Everyone near can see it. */
	public record Beam(Vec3 from, Vec3 to, int color, float width, int ticks) implements CustomPacketPayload {
		public static final Type<Beam> TYPE = new Type<>(InventionMod.id("beam"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Beam> CODEC = StreamCodec.composite(
				Vec3.STREAM_CODEC, Beam::from,
				Vec3.STREAM_CODEC, Beam::to,
				ByteBufCodecs.INT, Beam::color,
				ByteBufCodecs.FLOAT, Beam::width,
				ByteBufCodecs.VAR_INT, Beam::ticks,
				Beam::new);

		@Override
		public Type<Beam> type() {
			return TYPE;
		}
	}

	/** Shows the outline of an entity through walls, to one player, as long as that player uses the invention. */
	public record Outline(String inventionId, int entityNumber, int color, int ticks) implements CustomPacketPayload {
		public static final Type<Outline> TYPE = new Type<>(InventionMod.id("outline"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Outline> CODEC = StreamCodec.composite(
				ByteBufCodecs.stringUtf8(64), Outline::inventionId,
				ByteBufCodecs.VAR_INT, Outline::entityNumber,
				ByteBufCodecs.INT, Outline::color,
				ByteBufCodecs.VAR_INT, Outline::ticks,
				Outline::new);

		@Override
		public Type<Outline> type() {
			return TYPE;
		}
	}
}
