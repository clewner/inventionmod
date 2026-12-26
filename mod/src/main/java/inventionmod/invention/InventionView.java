package inventionmod.invention;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * What one player may know about one invention. At first that is only what the item looks like.
 * It grows when the player gets the item, and when the things it makes appear near the player.
 */
public class InventionView {
	/** The player's game needs to know which clicks do something, but only for items that the player has. */
	private static final Set<String> CLICK_FUNCTIONS = Set.of("onUse", "onUseOnEntity");
	private static final String BLOCK_CLICK_FUNCTION = "onBlockUsed";
	private static final Set<String> ENTITY_CLICK_FUNCTIONS = Set.of("onEntityUsed", "onEntityHurt");

	private boolean isOwned;
	private final Set<String> seenEntityIds = new HashSet<>();

	/** Returns whether this is new. */
	public boolean noticeOwned() {
		boolean isNew = !isOwned;
		isOwned = true;
		return isNew;
	}

	/** Returns whether this is new. */
	public boolean noticeEntity(String entityId) {
		return seenEntityIds.add(entityId);
	}

	/** Copies only the parts that the player may know. Name, description, script and recipe are never among them. */
	public Invention copyVisibleParts(Invention invention) {
		Invention copy = new Invention();
		copy.id = invention.id;
		copy.revision = invention.revision;
		copy.definition.itemTexture = invention.definition.itemTexture;
		copy.definition.block = invention.definition.block;
		copy.definition.entities = invention.definition.entities.stream()
				.filter(entity -> seenEntityIds.contains(entity.id))
				.map(InventionView::copyLook).toList();

		Set<String> hiddenTextures = findHiddenTextures(invention);
		copy.definition.textures = invention.definition.textures.stream()
				.filter(texture -> !hiddenTextures.contains(texture.id)).toList();

		if (isOwned) {
			copy.definition.overlays = invention.definition.overlays;
		}
		Set<String> functionNames = new HashSet<>(invention.scriptFunctions);
		functionNames.addAll(invention.codeFunctions);
		for (String functionName : functionNames) {
			boolean isItemClick = isOwned && CLICK_FUNCTIONS.contains(functionName);
			boolean isBlockClick = invention.definition.block != null && functionName.equals(BLOCK_CLICK_FUNCTION);
			boolean isEntityClick = !seenEntityIds.isEmpty() && ENTITY_CLICK_FUNCTIONS.contains(functionName);
			if (isItemClick || isBlockClick || isEntityClick) {
				copy.scriptFunctions.add(functionName);
			}
		}
		return copy;
	}

	private static Invention.EntityDefinition copyLook(Invention.EntityDefinition entity) {
		Invention.EntityDefinition look = new Invention.EntityDefinition();
		look.id = entity.id;
		look.texture = entity.texture;
		look.width = entity.width;
		look.height = entity.height;
		look.glowsInTheDark = entity.glowsInTheDark;
		look.lineColor = entity.lineColor;
		look.model = entity.model;
		look.drive = entity.drive;
		if (entity.drive != null) {
			// The driver's own game moves it, so that game has to know how it moves.
			look.gravity = entity.gravity;
			look.drag = entity.drag;
			look.bounciness = entity.bounciness;
			look.floatsOnWater = entity.floatsOnWater;
		}
		return look;
	}

	private Set<String> findHiddenTextures(Invention invention) {
		Set<String> visible = new HashSet<>();
		visible.add(invention.definition.itemTexture);
		Invention.BlockTextures block = invention.definition.block;
		if (block != null) {
			visible.addAll(List.of(block.topTexture, block.sideTexture, block.bottomTexture));
		}

		Set<String> usedByUnseenEntities = new HashSet<>();
		for (Invention.EntityDefinition entity : invention.definition.entities) {
			boolean isSeen = seenEntityIds.contains(entity.id);
			addTexturesOf(entity, isSeen ? visible : usedByUnseenEntities);
		}

		Set<String> hidden = new HashSet<>();
		for (Invention.Texture texture : invention.definition.textures) {
			// A texture without a fixed place is one that the script can swap in, once there is an entity to swap it on.
			boolean canBeSwappedIn = !seenEntityIds.isEmpty() && !usedByUnseenEntities.contains(texture.id);
			if (!visible.contains(texture.id) && !canBeSwappedIn) {
				hidden.add(texture.id);
			}
		}
		return hidden;
	}

	private static void addTexturesOf(Invention.EntityDefinition entity, Set<String> textureIds) {
		textureIds.add(entity.texture);
		if (entity.model == null) {
			return;
		}
		for (Invention.BodyPart part : entity.model.parts) {
			textureIds.add(part.texture);
			part.faceTextures.forEach(faceTexture -> textureIds.add(faceTexture.texture));
		}
	}
}
