package inventionmod.player;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** The extra keys. In a text, {key1} becomes the key that the player chose for it, such as V. */
public class KeyNames {
	public static final int KEY_COUNT = 3;
	private static final Pattern PLACEHOLDER = Pattern.compile("\\{key([1-" + KEY_COUNT + "])}");

	public static String settingName(int key) {
		return "key.inventionmod.key" + key;
	}

	public static MutableComponent fillIn(String text) {
		MutableComponent result = Component.empty();
		Matcher matcher = PLACEHOLDER.matcher(text);
		int start = 0;
		while (matcher.find()) {
			result.append(text.substring(start, matcher.start()));
			result.append(Component.keybind(settingName(Integer.parseInt(matcher.group(1)))));
			start = matcher.end();
		}
		return result.append(text.substring(start));
	}
}
