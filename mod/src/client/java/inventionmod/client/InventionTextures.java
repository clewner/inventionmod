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

import inventionmod.InventionMod;
import inventionmod.invention.Invention;

/** Turns the art of inventions into real textures while the game is running. */
public class InventionTextures {
	public static final int SIZE = 16;
	private static final int OPAQUE = 0xFF000000;
	private static final Map<Identifier, TextureResources> UPLOADED = new HashMap<>();

	public static Identifier find(String inventionId, String textureId) {
		Identifier location = locationOf(inventionId, textureId);
		return UPLOADED.containsKey(location) ? location : MissingTextureAtlasSprite.getLocation();
	}

	private static Identifier locationOf(String inventionId, String textureId) {
		return InventionMod.id("invention/" + inventionId + "/" + textureId);
	}

	public static void upload(Invention invention) {
		TextureManager textureManager = Minecraft.getInstance().getTextureManager();
		for (Invention.Texture texture : invention.definition.textures) {
			Identifier location = locationOf(invention.id, texture.id);
			remove(location);
			try (NativeImage picture = draw(texture)) {
				TextureResources resources = TextureResources.from2dImage(location::toString, picture);
				textureManager.registerProvider(location, new ExternalTextureProvider(resources));
				UPLOADED.put(location, resources);
			}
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

	private static int colorAt(Invention.Texture texture, int x, int y) {
		if (y >= texture.rows.size() || x >= texture.rows.get(y).length()) {
			return 0;
		}
		String symbol = texture.rows.get(y).substring(x, x + 1);
		for (Invention.PaletteEntry entry : texture.palette) {
			if (entry.symbol.equals(symbol)) {
				return parseColor(entry.color);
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
