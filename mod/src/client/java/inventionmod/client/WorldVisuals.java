package inventionmod.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import inventionmod.player.InventionUse;
import inventionmod.visual.VisualPackets.Beam;
import inventionmod.visual.VisualPackets.Outline;

/** Draws the beams of inventions, and remembers which entities have an outline. */
public class WorldVisuals {
	private static final int MOST_BEAMS = 200;
	private static final int MOST_OUTLINES = 64;
	private static final int FADE_TICKS = 4;
	private static final int WHITE = 0xFFFFFF;
	private static final float CORE_WIDTH = 0.35F;

	private static final List<ShownBeam> BEAMS = new ArrayList<>();
	private static final Map<Integer, ShownOutline> OUTLINES = new HashMap<>();

	private static class ShownBeam {
		Beam beam;
		int ticksLeft;
	}

	private static class ShownOutline {
		Outline outline;
		int ticksLeft;
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(Beam.TYPE, (beam, context) -> receive(beam));
		ClientPlayNetworking.registerGlobalReceiver(Outline.TYPE, (outline, context) -> receive(outline));
		ClientTickEvents.END_CLIENT_TICK.register(WorldVisuals::update);
		LevelRenderEvents.COLLECT_SUBMITS.register(WorldVisuals::drawBeams);
	}

	public static void clear() {
		BEAMS.clear();
		OUTLINES.clear();
	}

	private static void receive(Beam beam) {
		if (BEAMS.size() >= MOST_BEAMS) {
			BEAMS.removeFirst();
		}
		ShownBeam shown = new ShownBeam();
		shown.beam = beam;
		shown.ticksLeft = beam.ticks();
		BEAMS.add(shown);
	}

	private static void receive(Outline outline) {
		if (OUTLINES.size() >= MOST_OUTLINES && !OUTLINES.containsKey(outline.entityNumber())) {
			return;
		}
		ShownOutline shown = new ShownOutline();
		shown.outline = outline;
		shown.ticksLeft = outline.ticks();
		OUTLINES.put(outline.entityNumber(), shown);
	}

	private static void update(Minecraft client) {
		if (client.isPaused()) {
			return;
		}
		BEAMS.forEach(shown -> shown.ticksLeft--);
		BEAMS.removeIf(shown -> shown.ticksLeft <= 0);
		OUTLINES.values().forEach(shown -> shown.ticksLeft--);
		OUTLINES.values().removeIf(shown -> shown.ticksLeft <= 0 || !InventionUse.isUsing(client.player, shown.outline.inventionId()));
	}

	/** The color of the outline that an invention shows around this entity, or 0 if there is none. */
	public static int outlineColor(Entity entity) {
		ShownOutline shown = OUTLINES.get(entity.getId());
		return shown == null ? 0 : ARGB.opaque(shown.outline.color());
	}

	public static int beamCount() {
		return BEAMS.size();
	}

	private static void drawBeams(LevelSubmitContext context) {
		if (BEAMS.isEmpty()) {
			return;
		}
		Vec3 camera = context.levelState().cameraRenderState.pos;
		List<ShownBeam> beams = List.copyOf(BEAMS);
		context.submitNodeCollector().submitCustomGeometry(context.poseStack(), RenderTypes.lightning(), (pose, buffer) -> {
			for (ShownBeam shown : beams) {
				float visibility = Math.min(1, (float) shown.ticksLeft / FADE_TICKS);
				Beam beam = shown.beam;
				drawBeam(buffer, pose, camera, beam, beam.width(), 1, ARGB.color(0.5F * visibility, beam.color()));
				// The bright middle is a little closer to the camera, so that it does not flicker.
				drawBeam(buffer, pose, camera, beam, beam.width() * CORE_WIDTH, 0.99, ARGB.color(0.8F * visibility, WHITE));
			}
		});
	}

	/** A flat strip that always turns its wide side to the camera. */
	private static void drawBeam(VertexConsumer buffer, PoseStack.Pose pose, Vec3 camera, Beam beam, float width, double closeness, int color) {
		Vec3 from = beam.from().subtract(camera).scale(closeness);
		Vec3 to = beam.to().subtract(camera).scale(closeness);
		Vec3 side = to.subtract(from).cross(from);
		if (side.lengthSqr() < 1.0E-6) {
			return;
		}
		Vec3 edge = side.normalize().scale(width / 2);
		drawPoint(buffer, pose, from.subtract(edge), color);
		drawPoint(buffer, pose, to.subtract(edge), color);
		drawPoint(buffer, pose, to.add(edge), color);
		drawPoint(buffer, pose, from.add(edge), color);
	}

	private static void drawPoint(VertexConsumer buffer, PoseStack.Pose pose, Vec3 point, int color) {
		buffer.addVertex(pose, (float) point.x, (float) point.y, (float) point.z).setColor(color);
	}
}
