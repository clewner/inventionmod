package inventionmod.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;

import inventionmod.invention.Invention;

/** Draws 3D bodies out of boxes, and moves their legs, heads and wings in the same way as Minecraft's own mobs. */
class InventionBodies {
	private static final float PIXEL = 1F / InventionTextures.SIZE;
	/** Each box is a tiny bit bigger than the one before, so that sides in the same place do not flicker. */
	private static final float GROWTH = 0.004F;
	private static final float STEP_LENGTH = 0.6662F;
	private static final float STEP_SWING = 1.4F;
	private static final float FLAP_IN_AIR = 0.7F;
	private static final float FLAP_ON_GROUND = 0.08F;

	private static final Map<Invention.BodyModel, List<Part>> PARTS = new WeakHashMap<>();

	/** How the body stands at this moment. The angles are in degrees. */
	record Posture(float bodyYaw, float headTurn, float headTilt, float stepPosition, float stepSpeed, float age, boolean isOnGround) {
	}

	/** One box, with the parts it hangs on, from the outermost to itself. */
	private record Part(List<Invention.BodyPart> chain, Map<String, List<InventionShapes.Face>> facesByTexture) {
	}

	/** The script can swap the entity's main texture, and then every part that uses it changes along. */
	static void submit(String inventionId, Invention.EntityDefinition definition, String currentTexture, Posture posture,
			PoseStack poseStack, SubmitNodeCollector collector, int light) {
		poseStack.pushPose();
		poseStack.rotate(new Quaternionf().rotationY(-posture.bodyYaw * Mth.DEG_TO_RAD));
		for (Part part : PARTS.computeIfAbsent(definition.model, InventionBodies::makeParts)) {
			poseStack.pushPose();
			for (Invention.BodyPart link : part.chain) {
				turn(poseStack, link, posture);
			}
			part.facesByTexture.forEach((textureId, faces) -> {
				String shownTexture = textureId.equals(definition.texture) ? currentTexture : textureId;
				var renderType = RenderTypes.entityCutout(InventionTextures.find(inventionId, shownTexture));
				collector.submitCustomGeometry(poseStack, renderType, (pose, buffer) -> {
					for (InventionShapes.Face face : faces) {
						InventionShapes.drawFace(face, pose, buffer, light, OverlayTexture.NO_OVERLAY);
					}
				});
			});
			poseStack.popPose();
		}
		poseStack.popPose();
	}

	private static void turn(PoseStack poseStack, Invention.BodyPart part, Posture posture) {
		float swing = Mth.cos(posture.stepPosition * STEP_LENGTH) * STEP_SWING * posture.stepSpeed;
		float flap = Mth.sin(posture.age * 0.8F) * (posture.isOnGround ? FLAP_ON_GROUND : FLAP_IN_AIR);
		Quaternionf motion = new Quaternionf();
		switch (part.motion) {
			case "look" -> motion.rotationYXZ(-posture.headTurn * Mth.DEG_TO_RAD, posture.headTilt * Mth.DEG_TO_RAD, 0);
			case "swingA" -> motion.rotationX(swing);
			case "swingB" -> motion.rotationX(-swing);
			case "flapLeft" -> motion.rotationZ(flap);
			case "flapRight" -> motion.rotationZ(-flap);
			case "wag" -> motion.rotationY(Mth.sin(posture.age * 0.25F) * 0.25F);
			case "roll" -> motion.rotationX(posture.stepPosition);
			case "spin" -> motion.rotationY(posture.age * 0.6F);
			default -> { }
		}
		Quaternionf tilt = new Quaternionf().rotationZYX(
				part.tilt.z * Mth.DEG_TO_RAD, part.tilt.y * Mth.DEG_TO_RAD, part.tilt.x * Mth.DEG_TO_RAD);
		poseStack.rotateAround(motion.mul(tilt), part.pivot.x * PIXEL, part.pivot.y * PIXEL, part.pivot.z * PIXEL);
	}

	private static List<Part> makeParts(Invention.BodyModel model) {
		List<Part> parts = new ArrayList<>();
		for (Invention.BodyPart part : model.parts) {
			float growth = parts.size() * GROWTH;
			parts.add(new Part(findChain(model, part), makeFaces(part, growth)));
		}
		return parts;
	}

	private static List<Invention.BodyPart> findChain(Invention.BodyModel model, Invention.BodyPart part) {
		List<Invention.BodyPart> chain = new ArrayList<>();
		Invention.BodyPart link = part;
		while (link != null && !chain.contains(link)) {
			chain.addFirst(link);
			link = findPart(model, link.parent);
		}
		return chain;
	}

	private static Invention.BodyPart findPart(Invention.BodyModel model, String id) {
		for (Invention.BodyPart part : model.parts) {
			if (part.id.equals(id)) {
				return part;
			}
		}
		return null;
	}

	private static Map<String, List<InventionShapes.Face>> makeFaces(Invention.BodyPart part, float growth) {
		Map<String, List<InventionShapes.Face>> facesByTexture = new HashMap<>();
		addSide(facesByTexture, part, growth, "front", Direction.SOUTH);
		addSide(facesByTexture, part, growth, "back", Direction.NORTH);
		addSide(facesByTexture, part, growth, "left", Direction.EAST);
		addSide(facesByTexture, part, growth, "right", Direction.WEST);
		addSide(facesByTexture, part, growth, "top", Direction.UP);
		addSide(facesByTexture, part, growth, "bottom", Direction.DOWN);
		return facesByTexture;
	}

	private static void addSide(Map<String, List<InventionShapes.Face>> facesByTexture, Invention.BodyPart part, float growth,
			String side, Direction direction) {
		String textureId = part.texture;
		for (Invention.FaceTexture faceTexture : part.faceTextures) {
			if (faceTexture.side.equals(side)) {
				textureId = faceTexture.texture;
			}
		}

		float width = direction.getAxis() == Direction.Axis.X ? part.size.z : part.size.x;
		float height = direction.getAxis() == Direction.Axis.Y ? part.size.z : part.size.y;
		InventionShapes.Face wholeSide = InventionShapes.makeBoxFace(direction,
				(part.from.x - growth) * PIXEL, (part.from.y - growth) * PIXEL, (part.from.z - growth) * PIXEL,
				(part.from.x + part.size.x + growth) * PIXEL,
				(part.from.y + part.size.y + growth) * PIXEL,
				(part.from.z + part.size.z + growth) * PIXEL,
				0, 0, 1, 1);

		// One pixel of the texture is one pixel of the body. A side larger than the texture repeats it.
		List<InventionShapes.Face> faces = facesByTexture.computeIfAbsent(textureId, id -> new ArrayList<>());
		for (float top = 0; top < height; top += InventionTextures.SIZE) {
			for (float left = 0; left < width; left += InventionTextures.SIZE) {
				float right = Math.min(left + InventionTextures.SIZE, width);
				float bottom = Math.min(top + InventionTextures.SIZE, height);
				faces.add(wholeSide.cut(left / width, top / height, right / width, bottom / height,
						(right - left) * PIXEL, (bottom - top) * PIXEL));
			}
		}
	}
}
