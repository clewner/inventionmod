package inventionmod.invented;

import inventionmod.code.*;
import inventionmod.window.WindowContent;
import inventionmod.window.WindowElement;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.phys.Vec3;

/** A box with a window, made with code instead of a script. */
public class Code extends InventionCode {
	@Override
	public boolean onUse(InventionEvent event) {
		showSwitchboard(event);
		return true;
	}

	@Override
	public boolean onButton(InventionEvent event) {
		CompoundTag data = readData(event.stack());
		data.putInt("presses", data.getIntOr("presses", 0) + 1);
		data.putString("label", event.inputs().getOrDefault("label", ""));
		writeData(event.stack(), data);

		Vec3 eyes = event.player().getEyePosition();
		showBeam(event.level(), eyes.add(0, -0.3, 0), eyes.add(event.player().getLookAngle().scale(20)), 0x40ff40, 0.1, 1);
		showSwitchboard(event);
		return true;
	}

	private void showSwitchboard(InventionEvent event) {
		CompoundTag data = readData(event.stack());
		Container storage = storageOf(event);
		int presses = data.getIntOr("presses", 0);
		WindowContent content = new WindowContent("Switchboard")
				.add(WindowElement.text("Presses: " + presses + " " + data.getStringOr("label", "")))
				.add(WindowElement.meter(presses / 10.0, 0x40a0ff, "Power"))
				.add(WindowElement.input("label", "Write a label"))
				.add(WindowElement.row(WindowElement.button("press", "Press"),
						WindowElement.button("off", "Off").disabled(storage.isEmpty())))
				.showStorage();
		showWindow((ServerPlayer) event.player(), event, content);
	}
}
