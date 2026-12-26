package inventionmod.visual;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import inventionmod.player.InventionUse;
import inventionmod.visual.VisualPackets.Beam;
import inventionmod.visual.VisualPackets.Outline;

/** Sends beams and outlines to the players who should see them. */
public class Visuals {
	private static final double SEEN_WITHIN = 96;
	private static final double LONGEST_BEAM = 128;
	private static final double LONGEST_BEAM_SECONDS = 10;
	private static final double LONGEST_OUTLINE_SECONDS = 30;

	public static void showBeam(ServerLevel level, Vec3 from, Vec3 to, int color, double width, double seconds) {
		Vec3 way = to.subtract(from);
		Vec3 end = way.length() > LONGEST_BEAM ? from.add(way.normalize().scale(LONGEST_BEAM)) : to;
		Beam beam = new Beam(from, end, color & 0xFFFFFF, (float) Math.clamp(width, 0.01, 2), toTicks(seconds, LONGEST_BEAM_SECONDS));
		for (ServerPlayer player : level.players()) {
			boolean isNear = player.position().closerThan(from, SEEN_WITHIN) || player.position().closerThan(end, SEEN_WITHIN);
			if (isNear) {
				ServerPlayNetworking.send(player, beam);
			}
		}
	}

	/** Returns false if the player is not using the invention. */
	public static boolean showOutline(ServerPlayer player, String inventionId, Entity target, int color, double seconds) {
		if (!InventionUse.isUsing(player, inventionId)) {
			return false;
		}
		ServerPlayNetworking.send(player, new Outline(inventionId, target.getId(), color & 0xFFFFFF, toTicks(seconds, LONGEST_OUTLINE_SECONDS)));
		return true;
	}

	private static int toTicks(double seconds, double most) {
		return Math.max(1, (int) (Math.clamp(seconds, 0, most) * 20));
	}
}
