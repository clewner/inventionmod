package inventionmod.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import org.jspecify.annotations.Nullable;

import inventionmod.InventionMod;
import inventionmod.invention.Invention;

/** Turns the art of inventions into real textures while the game is running. */
public class InventionTextures {
	public static final int SIZE = 16;
	private static final int OVERLAY_SIZE = 32;
	private static final int OPAQUE = 0xFF000000;
	private static final Map<Identifier, TextureResources> UPLOADED = new HashMap<>();

	public static Identifier find(String inventionId, String textureId) {
		Identifier location = locationOf(inventionId, textureId);
		return UPLOADED.containsKey(location) ? location : MissingTextureAtlasSprite.getLocation();
	}

	/** The picture of an overlay, or null if this game does not have it. */
	public static @Nullable Identifier findOverlay(String inventionId, String overlayId) {
		Identifier location = locationOfOverlay(inventionId, overlayId);
		return UPLOADED.containsKey(location) ? location : null;
	}

	private static Identifier locationOfOverlay(String inventionId, String overlayId) {
		return InventionMod.id("overlay/" + inventionId + "/" + overlayId);
	}

	private static Identifier locationOf(String inventionId, String textureId) {
		return InventionMod.id("invention/" + inventionId + "/" + textureId);
	}

	public static void upload(Invention invention) {
		for (Invention.Texture texture : invention.definition.textures) {
			upload(locationOf(invention.id, texture.id), draw(texture));
		}
		for (Invention.Overlay overlay : invention.definition.overlays) {
			upload(locationOfOverlay(invention.id, overlay.id), drawOverlay(overlay));
		}
	}

	private static void upload(Identifier location, NativeImage picture) {
		remove(location);
		try (picture) {
			TextureResources resources = TextureResources.from2dImage(location::toString, picture);
			TextureManager textureManager = Minecraft.getInstance().getTextureManager();
			textureManager.registerProvider(location, new ExternalTextureProvider(resources));
			UPLOADED.put(location, resources);
		}
	}

	private static NativeImage draw(Invention.Texture texture) {
		NativeImage picture = new NativeImage(SIZE, SIZE, true);
		for (int y = 0; y < SIZE; y++) {
			for (int x = 0; x < SIZE; x++) {
				picture.setPixel(x, y, colorAt(texture, x, y));
			}
		}
		return picture;
	}

	private static NativeImage drawOverlay(Invention.Overlay overlay) {
		int size = overlay.isMirrored ? OVERLAY_SIZE * 2 : OVERLAY_SIZE;
		NativeImage picture = new NativeImage(size, size, true);
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				// The second half counts back, which mirrors the first half.
				int column = x < OVERLAY_SIZE ? x : size - 1 - x;
				int row = y < OVERLAY_SIZE ? y : size - 1 - y;
				picture.setPixel(x, y, colorAt(overlay.palette, overlay.rows, column, row));
			}
		}
		return picture;
	}

	public static int cornerColor(Invention.Overlay overlay) {
		return colorAt(overlay.palette, overlay.rows, 0, 0);
	}

	private static int colorAt(Invention.Texture texture, int x, int y) {
		return colorAt(texture.palette, texture.rows, x, y);
	}

	private static int colorAt(List<Invention.PaletteEntry> palette, List<String> rows, int x, int y) {
		if (y >= rows.size() || x >= rows.get(y).length()) {
			return 0;
		}
		String symbol = rows.get(y).substring(x, x + 1);
		for (Invention.PaletteEntry entry : palette) {
			if (entry.symbol.equals(symbol)) {
				return ARGB.color((float) entry.opacity, parseColor(entry.color));
			}
		}
		return 0;
	}

	/** Reads a color such as #a1b2c3. */
	public static int parseColor(String color) {
		return OPAQUE | Integer.parseInt(color.substring(1), 16);
	}

	public static boolean isFilled(Invention.Texture texture, int x, int y) {
		boolean isInside = x >= 0 && x < SIZE && y >= 0 && y < SIZE;
		return isInside && colorAt(texture, x, y) != 0;
	}

	private static void remove(Identifier location) {
		TextureResources resources = UPLOADED.remove(location);
		if (resources != null) {
			Minecraft.getInstance().getTextureManager().release(location);
			resources.close();
		}
	}

	public static void removeAll() {
		List<Identifier> locations = new ArrayList<>(UPLOADED.keySet());
		locations.forEach(InventionTextures::remove);
	}
}
