package inventionmod.table;

import java.util.HashMap;
import java.util.Map;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** What a player in creative mode chose instead of leaving it to the workshop's dice. The workshop checks the values. */
public record AxisChoices(int weirdness, String impact, int rarity) {
	public static final int ANY_WEIRDNESS = 0;
	public static final String ANY_IMPACT = "";
	public static final int ANY_RARITY = -1;
	public static final String MATERIAL = "material";
	public static final AxisChoices AUTOMATIC = new AxisChoices(ANY_WEIRDNESS, ANY_IMPACT, ANY_RARITY);

	public static final StreamCodec<ByteBuf, AxisChoices> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, AxisChoices::weirdness,
			ByteBufCodecs.stringUtf8(20), AxisChoices::impact,
			ByteBufCodecs.VAR_INT, AxisChoices::rarity,
			AxisChoices::new);

	/** Only what was chosen, in the way the workshop wants it. */
	public Map<String, Object> listChosen() {
		Map<String, Object> chosen = new HashMap<>();
		if (weirdness != ANY_WEIRDNESS) {
			chosen.put("weirdness", weirdness);
		}
		if (!impact.equals(ANY_IMPACT)) {
			chosen.put("impact", impact.equals(MATERIAL) ? MATERIAL : readLevel(impact));
		}
		if (rarity != ANY_RARITY) {
			chosen.put("rarity", rarity);
		}
		return chosen;
	}

	/** A text that is not a number becomes level 0, which the workshop refuses. */
	private static int readLevel(String text) {
		try {
			return Integer.parseInt(text);
		} catch (NumberFormatException problem) {
			return 0;
		}
	}
}
