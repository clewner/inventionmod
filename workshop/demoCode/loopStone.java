package inventionmod.invented;

import inventionmod.code.*;

/** Never stops, to show that the game stops it. */
public class Code extends InventionCode {
	private int count;

	@Override
	public boolean onUse(InventionEvent event) {
		while (true) {
			count++;
		}
	}
}
