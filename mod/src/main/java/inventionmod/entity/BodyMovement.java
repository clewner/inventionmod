package inventionmod.entity;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.WalkAnimationState;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Turns a 3D body the way it walks, points its head at something, and counts its steps. */
public class BodyMovement {
	private static final double SLOWEST_WALK = 0.02;
	private static final float FASTEST_TURN = 20;
	private static final float FASTEST_HEAD_TURN = 15;
	private static final float FARTHEST_HEAD_TURN = 60;
	private static final float FARTHEST_HEAD_TILT = 45;
	private static final double SEES_PLAYERS_WITHIN = 8;
	private static final int TICKS_TO_KEEP_LOOKING = 20;

	private final InventedEntity entity;
	private final WalkAnimationState steps = new WalkAnimationState();
	private @Nullable Vec3 lookTarget;
	private int lookTicksLeft;
	private float oldHeadTurn;
	private float headTurn;
	private float oldHeadTilt;
	private float headTilt;

	BodyMovement(InventedEntity entity) {
		this.entity = entity;
	}

	/** The script wants the head to point here. Without that, it looks at a player who is near. */
	public void lookAt(Vec3 target) {
		lookTarget = target;
		lookTicksLeft = TICKS_TO_KEEP_LOOKING;
	}

	void turnOnServer() {
		Vec3 target = findLookTarget();
		Vec3 eyes = entity.position().add(0, entity.getBbHeight() * 0.8, 0);
		Vec3 view = target == null ? null : target.subtract(eyes);
		float wantedHeadYaw = view == null ? entity.getYRot() : yawOf(view);

		Vec3 velocity = entity.getDeltaMovement();
		if (velocity.horizontalDistance() > SLOWEST_WALK) {
			turnBody(yawOf(velocity));
		} else if (Math.abs(Mth.wrapDegrees(wantedHeadYaw - entity.getYRot())) > FARTHEST_HEAD_TURN) {
			turnBody(wantedHeadYaw);
		}

		float turn = Mth.wrapDegrees(wantedHeadYaw - entity.getYRot());
		float tilt = view == null ? 0 : (float) (-Math.atan2(view.y, view.horizontalDistance()) * Mth.RAD_TO_DEG);
		entity.setHead(
				moveTowards(entity.headTurn(), Math.clamp(turn, -FARTHEST_HEAD_TURN, FARTHEST_HEAD_TURN), FASTEST_HEAD_TURN),
				moveTowards(entity.headTilt(), Math.clamp(tilt, -FARTHEST_HEAD_TILT, FARTHEST_HEAD_TILT), FASTEST_HEAD_TURN));
	}

	private @Nullable Vec3 findLookTarget() {
		if (lookTicksLeft > 0) {
			lookTicksLeft--;
			return lookTarget;
		}
		Player player = entity.level().getNearestPlayer(entity, SEES_PLAYERS_WITHIN);
		return player == null ? null : player.getEyePosition();
	}

	private void turnBody(float wantedYaw) {
		float difference = Mth.wrapDegrees(wantedYaw - entity.getYRot());
		entity.setYRot(entity.getYRot() + Math.clamp(difference, -FASTEST_TURN, FASTEST_TURN));
	}

	private static float yawOf(Vec3 direction) {
		return (float) (Math.atan2(-direction.x, direction.z) * Mth.RAD_TO_DEG);
	}

	private static float moveTowards(float current, float wanted, float mostChange) {
		return current + Math.clamp(wanted - current, -mostChange, mostChange);
	}

	void followOnClient() {
		oldHeadTurn = headTurn;
		oldHeadTilt = headTilt;
		headTurn = Mth.lerp(0.5F, headTurn, entity.headTurn());
		headTilt = Mth.lerp(0.5F, headTilt, entity.headTilt());

		double walked = entity.position().subtract(entity.xo, entity.yo, entity.zo).horizontalDistance();
		steps.update((float) Math.min(walked * 4, 1), 0.4F, 1);
	}

	public float headTurn(float partialTick) {
		return Mth.lerp(partialTick, oldHeadTurn, headTurn);
	}

	public float headTilt(float partialTick) {
		return Mth.lerp(partialTick, oldHeadTilt, headTilt);
	}

	public WalkAnimationState steps() {
		return steps;
	}
}
