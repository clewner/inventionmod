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

	private static final int TICKS_BETWEEN_HITS = 10;

	private @Nullable UUID ownerId;
	private CompoundTag scriptData = new CompoundTag();
	private int age;
	private boolean wasTouchingBlock;
	private @Nullable UUID lastHitId;
	private int lastHitAge;
	private final BodyMovement bodyMovement = new BodyMovement(this);

	public InventedEntity(EntityType<? extends InventedEntity> type, Level level) {
		super(type, level);
	}

	public InventedEntity(ServerLevel level, Invention invention, Invention.EntityDefinition definition, @Nullable Player owner) {
		this(ModContent.ENTITY, level);
		entityData.set(INVENTION_ID, invention.id);
		entityData.set(ENTITY_ID, definition.id);
		entityData.set(TEXTURE, definition.texture);
		ownerId = owner == null ? null : owner.getUUID();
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
			bodyMovement.followOnClient();
			return;
		}

		Invention invention = invention();
		Invention.EntityDefinition definition = definition();
		age++;
		if (invention == null || definition == null || age > definition.lifetimeSeconds * 20) {
			discard();
			return;
		}

		Player owner = findOwner();
		entityData.set(OWNER_NUMBER, owner == null ? 0 : owner.getId());

		findHitCreature(invention, level);
		if (!isRemoved()) {
			moveOneTick(invention, definition, level);
		}
		if (!isRemoved()) {
			Behavior.forEntity(invention, level, this).run("onEntityTick");
		}
		if (!isRemoved() && definition.model != null) {
			bodyMovement.turnOnServer();
		}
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
		return target instanceof LivingEntity && target.isAlive() && !target.isSpectator() && !isOwner;
	}

	private void moveOneTick(Invention invention, Invention.EntityDefinition definition, ServerLevel level) {
		boolean isFloating = isInWater() && definition.floatsOnWater;
		if (isFloating) {
			// Pulls the entity gently to just below the surface.
			double depth = getFluidHeight(net.minecraft.tags.FluidTags.WATER) - getBbHeight() * 0.4;
			setDeltaMovement(getDeltaMovement().multiply(0.8, 0.7, 0.8).add(0, Math.clamp(depth * 0.12, -0.05, 0.08), 0));
		} else {
			setDeltaMovement(getDeltaMovement().add(0, -definition.gravity, 0));
		}

		Vec3 velocity = getDeltaMovement();
		move(MoverType.SELF, velocity);
		bounce(velocity, definition.bounciness);
		setDeltaMovement(getDeltaMovement().scale(1 - definition.drag));

		boolean isTouchingBlock = horizontalCollision || verticalCollision;
		if (isTouchingBlock && !wasTouchingBlock) {
			BlockPos touchedBlock = BlockPos.containing(getBoundingBox().getCenter().add(velocity.normalize()));
			Behavior.forEntity(invention, level, this).withBlock(touchedBlock).run("onEntityHitBlock");
		}
		wasTouchingBlock = isTouchingBlock;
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
		return false;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		entityData.set(INVENTION_ID, input.getStringOr("invention", ""));
		entityData.set(ENTITY_ID, input.getStringOr("entity", ""));
		entityData.set(TEXTURE, input.getStringOr("texture", ""));
		ownerId = input.read("owner", UUIDUtil.CODEC).orElse(null);
		scriptData = input.read("data", CompoundTag.CODEC).orElseGet(CompoundTag::new);
		age = input.getIntOr("age", 0);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		output.putString("invention", inventionId());
		output.putString("entity", entityId());
		output.putString("texture", texture());
		output.storeNullable("owner", UUIDUtil.CODEC, ownerId);
		output.store("data", CompoundTag.CODEC, scriptData);
		output.putInt("age", age);
	}
}
