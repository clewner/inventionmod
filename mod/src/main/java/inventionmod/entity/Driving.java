package inventionmod.entity;

import java.util.function.Supplier;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import inventionmod.invention.Invention;

/**
 * Moves an entity that a player drives. This happens in the driver's own game, so that steering feels immediate.
 * The game server only checks the movement, as it does for boats.
 */
public class Driving {
	/** The driver's game sets this to the keys that are pressed now. */
	public static Supplier<Input> pressedKeys = () -> Input.EMPTY;

	private static final double BACKWARD_SPEED = 0.4;
	private static final double SIDEWAYS_SPEED = 0.5;
	private static final double CLIMB_SPEED = 0.5;
	private static final double COASTING = 0.5;
	private static final double LEAST_GRAVITY = 0.04;
	private static final double FASTEST_FALL = 3;
	/** Without the right ground, such as a boat on land. */
	private static final double WRONG_PLACE_SPEED = 0.15;

	private final InventedEntity entity;
	private @Nullable Vec3 lastPosition;
	private boolean hasLocalRider;
	private float lastRiderTurn;

	Driving(InventedEntity entity) {
		this.entity = entity;
	}

	/** One tick in the driver's game. */
	void steer() {
		Invention.EntityDefinition definition = entity.definition();
		LivingEntity driver = entity.getControllingPassenger();
		if (definition == null || definition.drive == null || driver == null) {
			return;
		}
		Invention.Drive drive = definition.drive;
		Input keys = pressedKeys.get();
		boolean hasPower = entity.drivePower() > 0;
		turn(drive, driver, keys, hasPower);

		Vec3 velocity = steerLevel(drive, keys);
		double vertical = steerVertical(definition, driver, keys, velocity.y);
		entity.setDeltaMovement(velocity.x, vertical, velocity.z);
		entity.move(MoverType.SELF, entity.getDeltaMovement());
	}

	private void turn(Invention.Drive drive, LivingEntity driver, Input keys, boolean hasPower) {
		float mostTurn = (float) (drive.turnSpeed / 20);
		if (drive.steersWithView) {
			float difference = Mth.wrapDegrees(driver.getYRot() - entity.getYRot());
			entity.setYRot(entity.getYRot() + Math.clamp(difference, -mostTurn, mostTurn));
			return;
		}
		double forwardSpeed = entity.getDeltaMovement().dot(forwardDirection());
		double turnStrength = hasPower ? 1 : 0;
		if (drive.kind.equals("ground")) {
			// Wheels only turn a vehicle that moves, and the other way when it goes backward.
			turnStrength = Math.clamp(forwardSpeed * 20 / 2, -1, 1);
		}
		int side = (keys.right() ? 1 : 0) - (keys.left() ? 1 : 0);
		entity.setYRot(entity.getYRot() + (float) (side * turnStrength * mostTurn));
	}

	private Vec3 forwardDirection() {
		return Vec3.directionFromRotation(0, entity.getYRot());
	}

	/** Speeds up or slows down along the ground. The part of the speed that goes sideways fades, as with tires. */
	private Vec3 steerLevel(Invention.Drive drive, Input keys) {
		Vec3 forward = forwardDirection();
		Vec3 right = new Vec3(-forward.z, 0, forward.x);
		Vec3 velocity = entity.getDeltaMovement();
		double topSpeed = drive.topSpeed / 20 * entity.drivePower() * placeFactor(drive);
		double mostChange = drive.topSpeed / 20 / (drive.secondsToTopSpeed * 20);

		int forwardKeys = (keys.forward() ? 1 : 0) - (keys.backward() ? 1 : 0);
		double wantedForward = topSpeed * (forwardKeys < 0 ? -BACKWARD_SPEED : forwardKeys);
		double forwardSpeed = change(velocity.dot(forward), wantedForward, mostChange);

		int sideKeys = drive.steersWithView ? (keys.right() ? 1 : 0) - (keys.left() ? 1 : 0) : 0;
		double sideSpeed = sideKeys == 0
				? velocity.dot(right) * grip(drive)
				: change(velocity.dot(right), topSpeed * SIDEWAYS_SPEED * sideKeys, mostChange);

		Vec3 level = forward.scale(forwardSpeed).add(right.scale(sideSpeed));
		return new Vec3(level.x, velocity.y, level.z);
	}

	private double change(double speed, double wantedSpeed, double mostChange) {
		boolean isBraking = speed * wantedSpeed < 0;
		boolean isCoasting = wantedSpeed == 0;
		double strength = isBraking ? 2 : isCoasting ? COASTING : 1;
		return speed + Math.clamp(wantedSpeed - speed, -mostChange * strength, mostChange * strength);
	}

	private double placeFactor(Invention.Drive drive) {
		boolean isRightPlace = switch (drive.kind) {
			case "water" -> entity.isInWater();
			case "ground" -> !entity.isInWater();
			default -> true;
		};
		return isRightPlace ? 1 : WRONG_PLACE_SPEED;
	}

	private static double grip(Invention.Drive drive) {
		return switch (drive.kind) {
			case "ground" -> 0.5;
			case "water" -> 0.85;
			default -> 0.9;
		};
	}

	private double steerVertical(Invention.EntityDefinition definition, LivingEntity driver, Input keys, double speed) {
		Invention.Drive drive = definition.drive;
		double gravity = Math.max(definition.gravity, LEAST_GRAVITY);
		if (drive.kind.equals("air") && entity.drivePower() > 0) {
			return steerFlight(drive, driver, keys, speed);
		}
		boolean floats = definition.floatsOnWater || drive.kind.equals("water");
		if (entity.isInWater() && floats) {
			return entity.floatSpeed(speed);
		}
		if (keys.jump() && entity.onGround() && drive.jumpHeight > 0) {
			return Math.sqrt(2 * gravity * drive.jumpHeight);
		}
		return Math.max(speed - gravity, -FASTEST_FALL);
	}

	/** Jump goes up and sprint goes down. If it steers with the view, looking up or down does that too. */
	private double steerFlight(Invention.Drive drive, LivingEntity driver, Input keys, double speed) {
		double topSpeed = drive.topSpeed / 20 * entity.drivePower() * CLIMB_SPEED;
		double wanted = ((keys.jump() ? 1 : 0) - (keys.sprint() ? 1 : 0)) * topSpeed;
		if (drive.steersWithView && keys.forward() && wanted == 0) {
			wanted = driver.getLookAngle().y * topSpeed * 2;
		}
		return Mth.lerp(0.25, speed, wanted);
	}

	/** In the game server, the driver's game moves the entity, and this only works out how fast that was. */
	void followDriver() {
		boolean wasPushed = entity.syncVelocity;
		if (!wasPushed) {
			entity.setDeltaMovement(lastPosition == null ? Vec3.ZERO : entity.position().subtract(lastPosition));
		}
	}

	/** Leaves no speed behind, because the driver's game would be told about it, unless an invention pushed the entity. */
	void finishTick(boolean isDriven) {
		lastPosition = entity.position();
		if (isDriven && !entity.syncVelocity) {
			entity.setDeltaMovement(Vec3.ZERO);
		}
	}

	/** Turns the view of a player who sits on something that turns by itself. */
	void turnRider(Entity passenger) {
		Invention.Drive drive = entity.drive();
		if (!(passenger instanceof Player player) || !player.isLocalPlayer() || drive == null || drive.steersWithView) {
			return;
		}
		if (hasLocalRider) {
			player.setYRot(player.getYRot() + Mth.wrapDegrees(entity.getYRot() - lastRiderTurn));
		} else {
			// Whoever gets on looks to the front.
			player.setYRot(player.getYRot() + Mth.wrapDegrees(entity.getYRot() - player.getYRot()));
		}
		hasLocalRider = true;
		lastRiderTurn = entity.getYRot();
	}

	void forgetRider() {
		hasLocalRider = false;
	}
}
