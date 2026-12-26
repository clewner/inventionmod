package inventionmod.client;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.Direction;
import org.joml.Vector3f;

import inventionmod.invention.Invention;

/** Draws the two shapes of inventions: a flat picture with thick edges, and a full block. */
class InventionShapes {
	private static final float PIXEL = 1F / InventionTextures.SIZE;
	private static final float FRONT = 8.5F * PIXEL;
	private static final float BACK = 7.5F * PIXEL;
	private static final Map<Invention.Texture, List<Face>> FLAT_SHAPES = new WeakHashMap<>();

	/** Four corners, starting at the top left of the picture and going down first. */
	record Face(Direction direction, Vector3f[] corners, float left, float top, float right, float bottom) {
		/** A piece of this face. The first four numbers say which piece, from 0 to 1, and the last two how much texture it shows. */
		Face cut(float pieceLeft, float pieceTop, float pieceRight, float pieceBottom, float textureWidth, float textureHeight) {
			Vector3f[] pieceCorners = {
					pointAt(pieceLeft, pieceTop), pointAt(pieceLeft, pieceBottom),
					pointAt(pieceRight, pieceBottom), pointAt(pieceRight, pieceTop)
			};
			return new Face(direction, pieceCorners, 0, 0, textureWidth, textureHeight);
		}

		private Vector3f pointAt(float across, float down) {
			Vector3f acrossStep = new Vector3f(corners[3]).sub(corners[0]).mul(across);
			Vector3f downStep = new Vector3f(corners[1]).sub(corners[0]).mul(down);
			return new Vector3f(corners[0]).add(acrossStep).add(downStep);
		}
	}

	static void submitFlat(Invention invention, PoseStack poseStack, SubmitNodeCollector collector, int light, int overlay, boolean shimmers) {
		String textureId = invention.definition.itemTexture;
		for (Invention.Texture texture : invention.definition.textures) {
			if (texture.id.equals(textureId)) {
				List<Face> faces = FLAT_SHAPES.computeIfAbsent(texture, InventionShapes::makeFlatShape);
				submit(invention.id, textureId, faces, poseStack, collector, light, overlay, shimmers);
			}
		}
	}

	static void submitBlock(Invention invention, PoseStack poseStack, SubmitNodeCollector collector, int light, int overlay, boolean shimmers) {
		Invention.BlockTextures textures = invention.definition.block;
		if (textures == null) {
			return;
		}
		for (Direction direction : Direction.values()) {
			String textureId = textures.sideTexture;
			if (direction == Direction.UP) {
				textureId = textures.topTexture;
			} else if (direction == Direction.DOWN) {
				textureId = textures.bottomTexture;
			}
			submit(invention.id, textureId, List.of(makeCubeFace(direction)), poseStack, collector, light, overlay, shimmers);
		}
	}

	private static void submit(String inventionId, String textureId, List<Face> faces, PoseStack poseStack,
			SubmitNodeCollector collector, int light, int overlay, boolean shimmers) {
		var texture = InventionTextures.find(inventionId, textureId);
		RenderType renderType = shimmers ? RenderTypes.itemCutoutGlint(texture) : RenderTypes.itemCutout(texture);
		collector.submitCustomGeometry(poseStack, renderType, (pose, buffer) -> {
			for (Face face : faces) {
				drawFace(face, pose, buffer, light, overlay);
			}
		});
	}

	static void drawFace(Face face, PoseStack.Pose pose, VertexConsumer buffer, int light, int overlay) {
		drawCorner(face, 0, face.left, face.top, pose, buffer, light, overlay);
		drawCorner(face, 1, face.left, face.bottom, pose, buffer, light, overlay);
		drawCorner(face, 2, face.right, face.bottom, pose, buffer, light, overlay);
		drawCorner(face, 3, face.right, face.top, pose, buffer, light, overlay);
	}

	private static void drawCorner(Face face, int corner, float textureX, float textureY, PoseStack.Pose pose,
			VertexConsumer buffer, int light, int overlay) {
		Vector3f position = face.corners[corner];
		buffer.addVertex(pose, position.x, position.y, position.z)
				.setColor(-1)
				.setUv(textureX, textureY)
				.setOverlay(overlay)
				.setLight(light)
				.setNormal(pose, face.direction.getStepX(), face.direction.getStepY(), face.direction.getStepZ());
	}

	private static Face makeCubeFace(Direction direction) {
		return makeBoxFace(direction, 0, 0, 0, 1, 1, 1, 0, 0, 1, 1);
	}

	private static List<Face> makeFlatShape(Invention.Texture texture) {
		List<Face> faces = new ArrayList<>();
		faces.add(makeBoxFace(Direction.SOUTH, 0, 0, BACK, 1, 1, FRONT, 0, 0, 1, 1));
		// The back shows the same picture from behind, so its left and right are swapped.
		faces.add(makeBoxFace(Direction.NORTH, 0, 0, BACK, 1, 1, FRONT, 1, 0, 0, 1));

		for (int y = 0; y < InventionTextures.SIZE; y++) {
			for (int x = 0; x < InventionTextures.SIZE; x++) {
				if (InventionTextures.isFilled(texture, x, y)) {
					addEdge(faces, texture, x, y, -1, 0, Direction.WEST);
					addEdge(faces, texture, x, y, 1, 0, Direction.EAST);
					addEdge(faces, texture, x, y, 0, -1, Direction.UP);
					addEdge(faces, texture, x, y, 0, 1, Direction.DOWN);
				}
			}
		}
		return faces;
	}

	/** A pixel gets an edge on each side where the picture stops. */
	private static void addEdge(List<Face> faces, Invention.Texture texture, int x, int y, int stepX, int stepY, Direction direction) {
		if (InventionTextures.isFilled(texture, x + stepX, y + stepY)) {
			return;
		}
		float left = x * PIXEL;
		float top = y * PIXEL;
		faces.add(makeBoxFace(direction, left, 1 - top - PIXEL, BACK, left + PIXEL, 1 - top, FRONT,
				left, top, left + PIXEL, top + PIXEL));
	}

	static Face makeBoxFace(Direction direction, float west, float down, float north, float east, float up, float south,
			float left, float top, float right, float bottom) {
		Vector3f[] corners = switch (direction) {
			case SOUTH -> corners(west, up, south, west, down, south, east, down, south, east, up, south);
			case NORTH -> corners(east, up, north, east, down, north, west, down, north, west, up, north);
			case WEST -> corners(west, up, north, west, down, north, west, down, south, west, up, south);
			case EAST -> corners(east, up, south, east, down, south, east, down, north, east, up, north);
			case UP -> corners(west, up, north, west, up, south, east, up, south, east, up, north);
			case DOWN -> corners(west, down, south, west, down, north, east, down, north, east, down, south);
		};
		return new Face(direction, corners, left, top, right, bottom);
	}

	private static Vector3f[] corners(float... numbers) {
		Vector3f[] corners = new Vector3f[4];
		for (int corner = 0; corner < 4; corner++) {
			corners[corner] = new Vector3f(numbers[corner * 3], numbers[corner * 3 + 1], numbers[corner * 3 + 2]);
		}
		return corners;
	}
}
