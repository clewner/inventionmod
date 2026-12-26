package inventionmod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import inventionmod.ModContent;
import inventionmod.entity.BodyMovement;
import inventionmod.entity.InventedEntity;
import inventionmod.invention.Invention;

/** Draws an invention's moving things, as a 3D body or a flat picture, with a string to the owner's hand if they have one. */
class InventedEntityRenderer extends EntityRenderer<InventedEntity, InventedEntityRenderer.State> {
	private static final int LINE_PIECES = 16;
	private static final int BRIGHTEST = 15;
	/** Something that was just thrown starts at the player's eyes, where it would fill the whole screen. */
	private static final int HIDDEN_TICKS = 2;
	private static final double HIDDEN_DISTANCE = 3.5;

	static class State extends EntityRenderState {
		@Nullable Identifier texture;
		/** Null when there is no 3D body. */
		InventionBodies.@Nullable Posture posture;
		Invention.@Nullable EntityDefinition definition;
		String inventionId = "";
		String textureId = "";
		/** From the entity to the owner's hand, or null when there is no string. */
		@Nullable Vec3 lineEnd;
		int lineColor;
	}

	InventedEntityRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(InventedEntity entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		double distance = entityRenderDispatcher.camera.position().distanceTo(entity.getPosition(partialTick));
		boolean isHidden = entity.tickCount < HIDDEN_TICKS && distance < HIDDEN_DISTANCE;
		state.texture = isHidden ? null : InventionTextures.find(entity.inventionId(), entity.texture());
		state.lineEnd = null;

		Invention.EntityDefinition definition = entity.definition();
		state.definition = definition;
		state.inventionId = entity.inventionId();
		state.textureId = entity.texture();
		boolean hasBody = definition != null && definition.model != null && !isHidden;
		state.posture = hasBody ? findPosture(entity, partialTick) : null;
		boolean hasLine = definition != null && definition.lineColor != null;
		if (hasLine && entity.level().getEntity(entity.ownerNumber()) instanceof Player owner) {
			Vec3 lineStart = entity.getPosition(partialTick).add(0, state.boundingBoxHeight / 2, 0);
			state.lineEnd = findHand(owner, entity.inventionId(), partialTick).subtract(lineStart);
			state.lineColor = InventionTextures.parseColor(definition.lineColor);
		}
	}

	private static InventionBodies.Posture findPosture(InventedEntity entity, float partialTick) {
		BodyMovement movement = entity.bodyMovement();
		return new InventionBodies.Posture(
				entity.getYRot(partialTick),
				movement.headTurn(partialTick),
				movement.headTilt(partialTick),
				movement.steps().position(partialTick),
				movement.steps().speed(partialTick),
				entity.tickCount + partialTick,
				entity.onGround());
	}

	@Override
	protected float getShadowRadius(State state) {
		return state.posture == null ? 0 : state.boundingBoxWidth * 0.6F;
	}

	/** The same calculation that Minecraft uses for the string of its fishing rod. */
	private Vec3 findHand(Player owner, String inventionId, float partialTick) {
		boolean isInMainHand = inventionId.equals(owner.getMainHandItem().get(ModContent.INVENTION_ID));
		HumanoidArm arm = isInMainHand ? owner.getMainArm() : owner.getMainArm().getOpposite();
		int side = arm == HumanoidArm.RIGHT ? 1 : -1;
		Vec3 eyes = owner.getEyePosition(partialTick);

		boolean isFirstPerson = entityRenderDispatcher.options.getCameraType().isFirstPerson();
		if (isFirstPerson && owner == Minecraft.getInstance().player) {
			float fieldOfView = entityRenderDispatcher.options.fov().get();
			Vec3 handDirection = entityRenderDispatcher.camera.getNearPlane(fieldOfView)
					.getPointOnPlane(side * 0.525F, -0.1F)
					.scale(960.0 / fieldOfView);
			return eyes.add(handDirection);
		}

		float bodyAngle = Mth.lerp(partialTick, owner.yBodyRotO, owner.yBodyRot) * Mth.DEG_TO_RAD;
		double sine = Mth.sin(bodyAngle);
		double cosine = Mth.cos(bodyAngle);
		double sideways = side * 0.35 * owner.getScale();
		double forward = 0.8 * owner.getScale();
		double down = owner.isCrouching() ? 0.64 : 0.45;
		return eyes.add(-cosine * sideways - sine * forward, -down * owner.getScale(), -sine * sideways + cosine * forward);
	}

	@Override
	public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		if (state.posture != null && state.definition != null) {
			InventionBodies.submit(state.inventionId, state.definition, state.textureId, state.posture,
					poseStack, collector, state.lightCoords);
		}
		poseStack.pushPose();
		poseStack.translate(0, state.boundingBoxHeight / 2, 0);
		if (state.lineEnd != null) {
			submitLine(state.lineEnd, state.lineColor, poseStack, collector);
		}
		if (state.texture != null && state.posture == null) {
			poseStack.rotate(camera.orientation);
			poseStack.scale(state.boundingBoxWidth, state.boundingBoxHeight, 1);
			collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(state.texture), (pose, buffer) -> {
				drawCorner(buffer, pose, state.lightCoords, -0.5F, -0.5F, 0, 1);
				drawCorner(buffer, pose, state.lightCoords, 0.5F, -0.5F, 1, 1);
				drawCorner(buffer, pose, state.lightCoords, 0.5F, 0.5F, 1, 0);
				drawCorner(buffer, pose, state.lightCoords, -0.5F, 0.5F, 0, 0);
			});
		}
		poseStack.popPose();
		super.submit(state, poseStack, collector, camera);
	}

	private static void drawCorner(VertexConsumer buffer, PoseStack.Pose pose, int light, float x, float y, int textureX, int textureY) {
		buffer.addVertex(pose, x, y, 0)
				.setColor(-1)
				.setUv(textureX, textureY)
				.setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(light)
				.setNormal(pose, 0, 1, 0);
	}

	private static void submitLine(Vec3 end, int color, PoseStack poseStack, SubmitNodeCollector collector) {
		float width = Minecraft.getInstance().gameRenderer.gameRenderState().windowRenderState.appropriateLineWidth;
		collector.submitCustomGeometry(poseStack, RenderTypes.lines(), (pose, buffer) -> {
			for (int piece = 0; piece < LINE_PIECES; piece++) {
				Vec3 from = pointOnLine(end, (double) piece / LINE_PIECES);
				Vec3 to = pointOnLine(end, (double) (piece + 1) / LINE_PIECES);
				Vec3 direction = to.subtract(from).normalize();
				drawLinePoint(buffer, pose, from, direction, color, width);
				drawLinePoint(buffer, pose, to, direction, color, width);
			}
		});
	}

	/** The string hangs down a little in the middle. */
	private static Vec3 pointOnLine(Vec3 end, double part) {
		return new Vec3(end.x * part, end.y * (part * part + part) / 2, end.z * part);
	}

	private static void drawLinePoint(VertexConsumer buffer, PoseStack.Pose pose, Vec3 point, Vec3 direction, int color, float width) {
		buffer.addVertex(pose, (float) point.x, (float) point.y, (float) point.z)
				.setColor(color)
				.setNormal(pose, (float) direction.x, (float) direction.y, (float) direction.z)
				.setLineWidth(width);
	}

	@Override
	protected int getBlockLightLevel(InventedEntity entity, BlockPos position) {
		Invention.EntityDefinition definition = entity.definition();
		boolean isGlowing = definition != null && definition.glowsInTheDark;
		return isGlowing ? BRIGHTEST : super.getBlockLightLevel(entity, position);
	}

	/** The string can be in view while the entity is not. */
	@Override
	protected boolean affectedByCulling(InventedEntity entity) {
		Invention.EntityDefinition definition = entity.definition();
		return definition == null || definition.lineColor == null;
	}
}
