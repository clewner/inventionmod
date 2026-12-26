package inventionmod.entity;

import java.util.List;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LinearInterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import inventionmod.ModContent;
import inventionmod.behavior.Behavior;
import inventionmod.behavior.ScriptData;
import inventionmod.invention.Invention;
import inventionmod.invention.InventionLibrary;
import inventionmod.window.Storages;
import inventionmod.workshop.InventionServer;

/** Anything an invention puts in the world that moves by itself, such as a bobber or a projectile. */
public class InventedEntity extends Entity implements ScriptData.Storage {
	private static final EntityDataAccessor<String> INVENTION_ID =
			SynchedEntityData.defineId(InventedEntity.class, EntityDataSerializers.STRING);
	private static final EntityDataAccessor<String> ENTITY_ID =
			SynchedEntityData.defineId(InventedEntity.class, EntityDataSerializers.STRING);
	private static final EntityDataAccessor<String> TEXTURE =
			SynchedEntityData.defineId(InventedEntity.class, EntityDataSerializers.STRING);
	/** Minecraft's short number for the owner, so that the owner's string can be drawn. 0 is nobody. */
	private static final EntityDataAccessor<Integer> OWNER_NUMBER =
			SynchedEntityData.defineId(InventedEntity.class, EntityDataSerializers.INT);

	private static final EntityDataAccessor<Float> HEAD_TURN =
			SynchedEntityData.defineId(InventedEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> HEAD_TILT =
			SynchedEntityData.defineId(InventedEntity.class, EntityDataSerializers.FLOAT);

	/** How much power the engine has, from 0 to 2. Normal is 1. */
	private static final EntityDataAccessor<Float> DRIVE_POWER =
			SynchedEntityData.defineId(InventedEntity.class, EntityDataSerializers.FLOAT);

	private static final int TICKS_BETWEEN_HITS = 10;

	private @Nullable UUID ownerId;
	private CompoundTag scriptData = new CompoundTag();
	private int age;
	private boolean wasTouchingBlock;
	private @Nullable UUID lastHitId;
	private int lastHitAge;
	private final BodyMovement bodyMovement = new BodyMovement(this);
	private final Driving driving = new Driving(this);
	private final SimpleContainer storage = Storages.create(() -> { });

	public InventedEntity(EntityType<? extends InventedEntity> type, Level level) {
		super(type, level);
	}

	public InventedEntity(ServerLevel level, Invention invention, Invention.EntityDefinition definition, @Nullable Player owner) {
		this(ModContent.ENTITY, level);
		entityData.set(INVENTION_ID, invention.id);
		entityData.set(ENTITY_ID, definition.id);
		entityData.set(TEXTURE, definition.texture);
		ownerId = owner == null ? null : owner.getUUID();
		if (owner != null && definition.drive != null) {
			setYRot(owner.getYRot());
		}
		refreshDimensions();
	}

	public static List<? extends InventedEntity> allIn(ServerLevel level) {
		return level.getEntities(ModContent.ENTITY, entity -> true);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(INVENTION_ID, "");
		builder.define(ENTITY_ID, "");
		builder.define(TEXTURE, "");
		builder.define(OWNER_NUMBER, 0);
		builder.define(HEAD_TURN, 0F);
		builder.define(HEAD_TILT, 0F);
		builder.define(DRIVE_POWER, 1F);
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
		super.onSyncedDataUpdated(accessor);
		if (accessor.equals(ENTITY_ID)) {
			refreshDimensions();
		}
	}

	@Override
	public void startSeenByPlayer(ServerPlayer player) {
		super.startSeenByPlayer(player);
		InventionServer.showEntity(player, inventionId(), entityId());
	}

	@Override
	protected InterpolationHandler createInterpolationHandler() {
		return LinearInterpolationHandler.create(this);
	}

	@Override
	public EntityDimensions getDimensions(Pose pose) {
		Invention.EntityDefinition definition = definition();
		if (definition == null) {
			return super.getDimensions(pose);
		}
		return EntityDimensions.fixed((float) definition.width, (float) definition.height);
	}

	public @Nullable Invention invention() {
		return InventionLibrary.of(level()).findById(inventionId());
	}

	public Invention.@Nullable EntityDefinition definition() {
		Invention invention = invention();
		return invention == null ? null : invention.findEntity(entityId());
	}

	@Override
	public void tick() {
		super.tick();
		if (!(level() instanceof ServerLevel level)) {
			if (isLocalInstanceAuthoritative()) {
				driving.steer();
			}
			bodyMovement.followOnClient();
			return;
		}

		Invention invention = invention();
		Invention.EntityDefinition definition = definition();
		age++;
		if (invention == null || definition == null || isTooOld(definition)) {
			discard();
			return;
		}

		Player owner = findOwner();
		entityData.set(OWNER_NUMBER, owner == null ? 0 : owner.getId());

		boolean isDriven = isClientAuthoritative();
		if (isDriven) {
			driving.followDriver();
		}
		findHitCreature(invention, level);
		if (!isRemoved() && isDriven) {
			noticeTouchedBlock(invention, level, getDeltaMovement());
		} else if (!isRemoved()) {
			moveOneTick(invention, definition, level);
		}
		if (!isRemoved()) {
			Behavior.forEntity(invention, level, this).run("onEntityTick");
		}
		if (!isRemoved() && definition.model != null && !isDriven) {
			bodyMovement.turnOnServer();
		}
		driving.finishTick(isDriven);
	}

	private boolean isTooOld(Invention.EntityDefinition definition) {
		return definition.lifetimeSeconds > 0 && age > definition.lifetimeSeconds * 20;
	}

	private void findHitCreature(Invention invention, ServerLevel level) {
		HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHit);
		if (!(hit instanceof EntityHitResult entityHit)) {
			return;
		}
		Entity target = entityHit.getEntity();
		boolean wasJustHit = target.getUUID().equals(lastHitId) && age - lastHitAge < TICKS_BETWEEN_HITS;
		if (!wasJustHit) {
			lastHitId = target.getUUID();
			lastHitAge = age;
			Behavior.forEntity(invention, level, this).withTarget(target).run("onEntityHitEntity");
		}
	}

	private boolean canHit(Entity target) {
		boolean isOwner = target.getUUID().equals(ownerId);
		return target instanceof LivingEntity && target.isAlive() && !target.isSpectator() && !isOwner && !hasPassenger(target);
	}

	private void moveOneTick(Invention invention, Invention.EntityDefinition definition, ServerLevel level) {
		boolean isFloating = isInWater() && definition.floatsOnWater;
		if (isFloating) {
			Vec3 velocity = getDeltaMovement();
			setDeltaMovement(velocity.x * 0.8, floatSpeed(velocity.y), velocity.z * 0.8);
		} else {
			setDeltaMovement(getDeltaMovement().add(0, -definition.gravity, 0));
		}

		Vec3 velocity = getDeltaMovement();
		move(MoverType.SELF, velocity);
		bounce(velocity, definition.bounciness);
		setDeltaMovement(getDeltaMovement().scale(1 - definition.drag));
		noticeTouchedBlock(invention, level, velocity);
	}

	private void noticeTouchedBlock(Invention invention, ServerLevel level, Vec3 velocity) {
		boolean isTouchingBlock = horizontalCollision || verticalCollision;
		if (isTouchingBlock && !wasTouchingBlock) {
			BlockPos touchedBlock = BlockPos.containing(getBoundingBox().getCenter().add(velocity.normalize()));
			Behavior.forEntity(invention, level, this).withBlock(touchedBlock).run("onEntityHitBlock");
		}
		wasTouchingBlock = isTouchingBlock;
	}

	/** The new vertical speed in water. It pulls the entity gently to just below the surface. */
	double floatSpeed(double speed) {
		double depth = getFluidHeight(FluidTags.WATER) - getBbHeight() * 0.4;
		return speed * 0.7 + Math.clamp(depth * 0.12, -0.05, 0.08);
	}

	/** Moving into a block removes the speed in that direction. This gives a part of it back, the other way. */
	private void bounce(Vec3 oldVelocity, double bounciness) {
		Vec3 newVelocity = getDeltaMovement();
		double x = newVelocity.x;
		double y = newVelocity.y;
		double z = newVelocity.z;
		if (horizontalCollision && x == 0) {
			x = -oldVelocity.x * bounciness;
		}
		if (horizontalCollision && z == 0) {
			z = -oldVelocity.z * bounciness;
		}
		if (verticalCollision && Math.abs(oldVelocity.y) > 0.1) {
			y = -oldVelocity.y * bounciness;
		}
		if (onGround() && bounciness == 0) {
			x = x * 0.6;
			z = z * 0.6;
		}
		setDeltaMovement(x, y, z);
	}

	public Invention.@Nullable Drive drive() {
		Invention.EntityDefinition definition = definition();
		return definition == null ? null : definition.drive;
	}

	public float drivePower() {
		return entityData.get(DRIVE_POWER);
	}

	public void setDrivePower(double power) {
		entityData.set(DRIVE_POWER, (float) Math.clamp(power, 0, 2));
	}

	public SimpleContainer storage() {
		return storage;
	}

	@Override
	public @Nullable LivingEntity getControllingPassenger() {
		return drive() != null && getFirstPassenger() instanceof Player driver ? driver : null;
	}

	@Override
	protected boolean canAddPassenger(Entity passenger) {
		Invention.Drive drive = drive();
		return drive != null && getPassengers().size() < drive.seats.size();
	}

	@Override
	protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dimensions, float scale) {
		Invention.Drive drive = drive();
		int seatNumber = getPassengers().indexOf(passenger);
		if (drive == null || seatNumber < 0 || seatNumber >= drive.seats.size()) {
			return super.getPassengerAttachmentPoint(passenger, dimensions, scale);
		}
		Invention.Numbers seat = drive.seats.get(seatNumber);
		return new Vec3(seat.x, seat.y, seat.z).scale(1 / 16.0).yRot(-getYRot() * Mth.DEG_TO_RAD);
	}

	@Override
	protected void positionRider(Entity passenger, MoveFunction moveFunction) {
		super.positionRider(passenger, moveFunction);
		driving.turnRider(passenger);
	}

	@Override
	protected void removePassenger(Entity passenger) {
		super.removePassenger(passenger);
		if (passenger instanceof Player player && player.isLocalPlayer()) {
			driving.forgetRider();
		}
	}

	@Override
	public float maxUpStep() {
		Invention.Drive drive = drive();
		return drive == null ? super.maxUpStep() : (float) drive.stepHeight;
	}

	@Override
	public boolean isFlyingVehicle() {
		Invention.Drive drive = drive();
		return drive != null && drive.kind.equals("air");
	}

	@Override
	public boolean causeFallDamage(double distance, float damageFactor, DamageSource source) {
		return !isFlyingVehicle() && super.causeFallDamage(distance, damageFactor, source);
	}

	/** The driver's game knows its own movement best. Only a real push from an invention counts. */
	@Override
	public void lerpMotion(Vec3 movement) {
		if (!isLocalInstanceAuthoritative() || !movement.equals(Vec3.ZERO)) {
			super.lerpMotion(movement);
		}
	}

	/** Only entities that do something with clicks can be clicked, so that the others are never in the way. */
	@Override
	public boolean isPickable() {
		Invention invention = invention();
		boolean reactsToClicks = invention != null && (invention.hasFunction("onEntityUsed") || invention.hasFunction("onEntityHurt"));
		return !isRemoved() && (drive() != null || reactsToClicks);
	}

	@Override
	public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
		Invention invention = invention();
		if (invention == null || hand != InteractionHand.MAIN_HAND) {
			return InteractionResult.PASS;
		}
		if (level() instanceof ServerLevel level) {
			boolean isHandled = Behavior.forEntity(invention, level, this).withTarget(player).withClicker(player).run("onEntityUsed");
			if (!isHandled && drive() != null && !isRemoved()) {
				isHandled = player.startRiding(this);
			}
			return isHandled ? InteractionResult.SUCCESS : InteractionResult.PASS;
		}
		return drive() != null || invention.hasFunction("onEntityUsed") ? InteractionResult.SUCCESS : InteractionResult.PASS;
	}

	@Override
	public void remove(RemovalReason reason) {
		if (reason.shouldDestroy() && !isRemoved() && !level().isClientSide()) {
			Containers.dropContents(level(), this, storage);
		}
		super.remove(reason);
	}

	public String inventionId() {
		return entityData.get(INVENTION_ID);
	}

	public String entityId() {
		return entityData.get(ENTITY_ID);
	}

	public String texture() {
		return entityData.get(TEXTURE);
	}

	public void setTexture(String textureId) {
		entityData.set(TEXTURE, textureId);
	}

	public BodyMovement bodyMovement() {
		return bodyMovement;
	}

	/** Where the head points compared to the body, in degrees. */
	float headTurn() {
		return entityData.get(HEAD_TURN);
	}

	float headTilt() {
		return entityData.get(HEAD_TILT);
	}

	void setHead(float turn, float tilt) {
		entityData.set(HEAD_TURN, turn);
		entityData.set(HEAD_TILT, tilt);
	}

	public int ownerNumber() {
		return entityData.get(OWNER_NUMBER);
	}

	public int age() {
		return age;
	}

	public boolean hasOwner() {
		return ownerId != null;
	}

	public boolean isOwnedBy(Player player) {
		return player.getUUID().equals(ownerId);
	}

	public @Nullable Player findOwner() {
		return ownerId == null ? null : level().getPlayerByUUID(ownerId);
	}

	@Override
	public CompoundTag read() {
		return scriptData;
	}

	@Override
	public void write(CompoundTag data) {
		scriptData = data;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		Invention invention = invention();
		Entity attacker = source.getEntity();
		if (invention == null || attacker == null || isRemoved() || !invention.hasFunction("onEntityHurt")) {
			return false;
		}
		return Behavior.forEntity(invention, level, this).withTarget(attacker).run("onEntityHurt");
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		entityData.set(INVENTION_ID, input.getStringOr("invention", ""));
		entityData.set(ENTITY_ID, input.getStringOr("entity", ""));
		entityData.set(TEXTURE, input.getStringOr("texture", ""));
		ownerId = input.read("owner", UUIDUtil.CODEC).orElse(null);
		scriptData = input.read("data", CompoundTag.CODEC).orElseGet(CompoundTag::new);
		age = input.getIntOr("age", 0);
		setDrivePower(input.getFloatOr("drivePower", 1));
		ContainerHelper.loadAllItems(input, storage.getItems());
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		output.putString("invention", inventionId());
		output.putString("entity", entityId());
		output.putString("texture", texture());
		output.storeNullable("owner", UUIDUtil.CODEC, ownerId);
		output.store("data", CompoundTag.CODEC, scriptData);
		output.putInt("age", age);
		output.putFloat("drivePower", drivePower());
		ContainerHelper.saveAllItems(output, storage.getItems(), false);
	}
}
